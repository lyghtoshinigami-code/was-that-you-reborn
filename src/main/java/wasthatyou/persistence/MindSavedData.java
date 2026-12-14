package wasthatyou.persistence;

import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import wasthatyou.mind.knowledge.RegionalMemory;

/** Overworld save hook. Vanilla's default file writer clears dirty even after an I/O failure. */
public final class MindSavedData extends SavedData implements MemoryStorage {
    private final ArchiveWorker worker;
    private RegionalMemory latest;
    private long completedTick;
    private boolean closed;

    public static MemoryStorage mount(MinecraftServer server, Path root) {
        var storage = new MindSavedData(root);
        try {
            // computeIfAbsent conflates an unreadable archive with a new one. Our worker distinguishes them.
            server.overworld().getDataStorage().set("wty_mind", storage);
            return storage;
        } catch (RuntimeException failure) {
            storage.close();
            throw failure;
        }
    }

    MindSavedData(Path root) { this(new ArchiveWorker(root)); }
    MindSavedData(ArchiveWorker worker) { this.worker = worker; }
    @Override public Status status() { return worker.status(); }
    @Override public void create() { worker.create(); }

    @Override public void dirty(RegionalMemory memory) {
        if (closed || !status().writable()) return;
        if (!memory.identity().equals(status().committed().identity()))
            throw new IllegalArgumentException("Foreign save");
        latest = memory;
        completedTick = memory.tick();
        setDirty();
    }

    @Override public void abortRevision() {
        latest = null;
        setDirty(false);
        worker.abandon();
    }

    @Override public void flush() {
        if (closed || latest == null || !isDirty() || !status().writable()) return;
        if (latest.tick() != completedTick) {
            abortRevision();
            return;
        }
        worker.enqueue(latest.snapshot());
        // Dirty tracks capture. Only a verified disk round trip advances status.committed.
        setDirty(false);
    }

    @Override public void save(File file, HolderLookup.Provider registries) {
        // DimensionDataStorage calls this at the normal save boundary, including /save-all.
        flush();
    }

    @Override public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        var image = latest == null || latest.tick() != completedTick
            ? status().committed() : latest.snapshot();
        if (image == null) throw new IllegalStateException("No validated snapshot");
        try {
            tag.putByteArray(ArchiveCodec.FIELD, ArchiveCodec.payload(image));
            return tag;
        } catch (IOException failure) {
            throw new IllegalStateException("Cannot encode snapshot", failure);
        }
    }

    @Override public void close() {
        if (closed) return;
        try {
            flush();
        } finally {
            closed = true;
            latest = null;
            worker.close();
            if (worker.status().state() == State.WRITE_FAILED)
                System.getLogger("wty.mind").log(System.Logger.Level.WARNING,
                    "THE MIND · gravação não confirmada. Verifique o arquivo antes de reativar.");
        }
    }
}
