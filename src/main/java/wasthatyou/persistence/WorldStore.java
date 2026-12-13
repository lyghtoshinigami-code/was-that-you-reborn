package wasthatyou.persistence;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Objects;
import wasthatyou.mind.knowledge.RegionalMemory.Snapshot;
import static java.nio.file.LinkOption.NOFOLLOW_LINKS;
import static java.nio.file.StandardCopyOption.*;
import static java.nio.file.StandardOpenOption.*;

/** Single worker per opening. Never opens any legacy data file or follows a link inside data/. */
final class WorldStore {
    static final String FILE = "wty_mind.dat";
    enum Point { STAGED, BACKED_UP, PUBLISHED }
    @FunctionalInterface interface Checkpoint { void at(Point point) throws IOException; }
    private final Path folder, current, backup, stage, copy, lock;
    private final Checkpoint checkpoint;
    private Snapshot baseline;
    private boolean opened;
    private int bytes;

    WorldStore(Path root) { this(root, point -> {}); }

    WorldStore(Path root, Checkpoint checkpoint) {
        folder = root.toAbsolutePath().normalize().resolve("data");
        current = folder.resolve(FILE);
        backup = folder.resolve(FILE + ".bak");
        stage = folder.resolve(FILE + ".next");
        copy = folder.resolve(FILE + ".bak.next");
        lock = folder.resolve(FILE + ".lock");
        this.checkpoint = checkpoint;
    }

    int bytes() { return bytes; }

    private static byte[] read(Path path) throws IOException {
        if (!Files.isRegularFile(path, NOFOLLOW_LINKS)) {
            if (Files.notExists(path, NOFOLLOW_LINKS)) return null;
            throw new IOException("Not a regular file");
        }
        try (var channel = FileChannel.open(path, READ, NOFOLLOW_LINKS)) {
            long length = channel.size();
            if (length < 1 || length > ArchiveCodec.MAX_BYTES) throw new IOException("Invalid size");
            var buffer = ByteBuffer.allocate((int) length);
            while (buffer.hasRemaining())
                if (channel.read(buffer) <= 0) throw new IOException("Short read");
            if (length != channel.size()) throw new IOException("Changed during read");
            return buffer.array();
        }
    }

    private void directory() throws IOException {
        if (!Files.isDirectory(folder, NOFOLLOW_LINKS) && !Files.notExists(folder, NOFOLLOW_LINKS))
            throw new IOException("Invalid save data directory");
    }

    Snapshot open() throws IOException {
        directory();
        byte[] data = read(current);
        if (data == null) {
            for (var fragment : new Path[]{backup, stage, copy, lock})
                if (!Files.notExists(fragment, NOFOLLOW_LINKS)) throw new IOException("Ambiguous missing archive");
        } else {
            baseline = ArchiveCodec.decode(data);
            bytes = data.length;
        }
        opened = true;
        return baseline;
    }

    private static void stage(Path target, byte[] encoded, Snapshot expected) throws IOException {
        if (!Files.notExists(target, NOFOLLOW_LINKS)) {
            // Never truncate an existing link or a foreign inode.
            if (!Files.isRegularFile(target, NOFOLLOW_LINKS)) throw new IOException("Invalid staging file");
            Files.delete(target);
        }
        try (var file = FileChannel.open(target, CREATE_NEW, WRITE, NOFOLLOW_LINKS)) {
            var buffer = ByteBuffer.wrap(encoded);
            while (buffer.hasRemaining()) if (file.write(buffer) <= 0) throw new IOException("Short write");
            file.force(true);
        }
        verify(target, expected);
    }

    private static void verify(Path path, Snapshot expected) throws IOException {
        var data = read(path);
        if (data == null || !ArchiveCodec.decode(data).equals(expected)) throw new IOException("Failed verification");
    }

    void save(Snapshot next) throws IOException {
        if (!opened || baseline != null && (!baseline.identity().equals(next.identity())
                || next.tick() < baseline.tick() || next.tick() == baseline.tick() && !baseline.equals(next)))
            throw new IOException("Invalid writer or revision");
        directory();
        if (Files.notExists(folder, NOFOLLOW_LINKS)) Files.createDirectory(folder);
        try (var handle = FileChannel.open(lock, CREATE, WRITE, NOFOLLOW_LINKS);
             var lease = handle.tryLock()) {
            if (lease == null) throw new IOException("Busy archive");
            var prior = read(current);
            if (!Objects.equals(baseline, prior == null ? null : ArchiveCodec.decode(prior)))
                throw new IOException("Stale writer");
            if (next.equals(baseline)) return;
            if (baseline == null && (!Files.notExists(backup, NOFOLLOW_LINKS)
                    || !Files.notExists(stage, NOFOLLOW_LINKS) || !Files.notExists(copy, NOFOLLOW_LINKS)))
                throw new IOException("Unresolved first write");
            var data = ArchiveCodec.encode(next);
            stage(stage, data, next);
            checkpoint.at(Point.STAGED);
            if (prior != null) {
                byte[] previous = read(backup);
                if (previous != null) {
                    var older = ArchiveCodec.decode(previous);
                    if (!older.identity().equals(baseline.identity()) || older.tick() > baseline.tick())
                        throw new IOException("Conflicting backup");
                }
                stage(copy, prior, baseline);
                Files.move(copy, backup, ATOMIC_MOVE, REPLACE_EXISTING);
                verify(backup, baseline);
            }
            checkpoint.at(Point.BACKED_UP);
            if (Thread.currentThread().isInterrupted()) throw new IOException("Interrupted commit");
            if (!Arrays.equals(prior, read(current))) throw new IOException("Primary changed");
            Files.move(stage, current, ATOMIC_MOVE, REPLACE_EXISTING);
            checkpoint.at(Point.PUBLISHED);
            verify(current, next);
            baseline = next;
            bytes = data.length;
        }
    }
}
