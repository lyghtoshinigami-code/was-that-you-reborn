package wasthatyou.voice;

import java.io.IOException;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/** One player's opt-in word recordings, kept inside the world folder across sessions.
 * The player's directory existing is the opt-in; erasing it revokes it.
 * One raw 16 kHz mono PCM16 file per recording, so nothing is rewritten when a word is added. */
final class WordBank {
    static final int MAX_WORDS = 5000, SAMPLES_PER_WORD = 3;
    private static final int MIN_SAMPLES = 1280, MAX_SAMPLES = 24000;
    private final Path dir;
    WordBank(Path dir) { this.dir = dir; }

    boolean enabled() { return Files.isDirectory(dir); }
    void enable() throws IOException { Files.createDirectories(dir); }

    /** Multiplayer consent is separate from solo saving: others may hear these words. */
    boolean coopMember() { return Files.isRegularFile(dir.resolve("coop.ok")); }
    void coopJoin() throws IOException {
        enable();
        Files.write(dir.resolve("coop.ok"), new byte[0]);
    }

    void erase() throws IOException {
        if (!enabled()) return;
        for (Path file : files()) Files.delete(file);
        Files.delete(dir);
    }

    Set<String> words() throws IOException {
        var result = new TreeSet<String>();
        if (!enabled()) return result;
        for (Path file : files()) {
            String name = file.getFileName().toString();
            if (name.endsWith(".pcm")) result.add(URLDecoder.decode(
                    name.substring(0, name.indexOf('.')), StandardCharsets.UTF_8));
        }
        return result;
    }

    /** Copies each recognized word out of the clip. Returns how many recordings were written. */
    int remember(short[] clip, List<GameVoiceWords.Span> spans) throws IOException {
        if (!enabled() || clip == null || spans == null) return 0;
        var known = words();
        int written = 0;
        for (var span : spans) {
            String word = GameVoiceWords.fragmentWord(span.word());
            int length = span.end() - span.start();
            if (word.isEmpty() || span.start() < 0 || span.end() > clip.length
                    || length < MIN_SAMPLES || length > MAX_SAMPLES) continue;
            if (!known.contains(word) && known.size() >= MAX_WORDS) continue;
            var bytes = ByteBuffer.allocate(length * 2).order(ByteOrder.LITTLE_ENDIAN);
            for (int i = span.start(); i < span.end(); i++) bytes.putShort(clip[i]);
            Path temporary = dir.resolve("write.tmp");
            Files.write(temporary, bytes.array());
            Files.move(temporary, slot(word), StandardCopyOption.REPLACE_EXISTING);
            known.add(word);
            written++;
        }
        return written;
    }

    /** Loads only the requested words, ready for the existing montage code. */
    GameVoiceWords.Index indexFor(Collection<String> wanted) throws IOException {
        var index = new GameVoiceWords.Index();
        if (!enabled()) return index;
        for (String word : new LinkedHashSet<>(wanted)) {
            for (int i = 0; i < SAMPLES_PER_WORD; i++) {
                Path file = file(word, i);
                if (!Files.isRegularFile(file)) continue;
                long size = Files.size(file);
                if (size % 2 != 0 || size < MIN_SAMPLES * 2 || size > MAX_SAMPLES * 2) continue;
                var bytes = ByteBuffer.wrap(Files.readAllBytes(file)).order(ByteOrder.LITTLE_ENDIAN);
                short[] pcm = new short[bytes.remaining() / 2];
                bytes.asShortBuffer().get(pcm);
                index.add(pcm, List.of(new GameVoiceWords.Span(word, 0, pcm.length)));
            }
        }
        return index;
    }

    private Path file(String word, int slot) {
        return dir.resolve(URLEncoder.encode(word, StandardCharsets.UTF_8) + "." + slot + ".pcm");
    }
    /** First free slot, otherwise the oldest recording of this word. */
    private Path slot(String word) throws IOException {
        Path oldest = null;
        for (int i = 0; i < SAMPLES_PER_WORD; i++) {
            Path file = file(word, i);
            if (!Files.exists(file)) return file;
            if (oldest == null || Files.getLastModifiedTime(file).compareTo(Files.getLastModifiedTime(oldest)) < 0)
                oldest = file;
        }
        return oldest;
    }
    private List<Path> files() throws IOException {
        try (var stream = Files.list(dir)) { return stream.toList(); }
    }
}
