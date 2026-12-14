package wasthatyou.persistence;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.EnumMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import wasthatyou.mind.domain.Cell;
import static org.junit.jupiter.api.Assertions.*;

/** Test-only rehearsal of the Phase 5 proposal. No importer, writer or cognitive publication. */
class PresenceProjectionTest {
    private static final String DIMENSION = "minecraft:overworld";
    private static final String FILE = "wty_shared_presence_memory.dat";
    private enum Rejected { KIND, DIMENSION, MALFORMED, DUPLICATE }
    private record Projection(List<String> regions, String fingerprint, Map<Rejected, Integer> rejected) {}

    private static String hash(byte[] data) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data));
    }

    private static Projection project(Path copy) throws Exception {
        if (!copy.getFileName().toString().equals(FILE)) throw new IllegalArgumentException("Unrecognized source");
        var data = NbtIo.readCompressed(copy, NbtAccounter.create(1 << 20)).getCompound("data");
        var observations = data.getList("observations", Tag.TAG_COMPOUND);
        if (observations.size() > 512) throw new IllegalArgumentException("Unexpected legacy volume");
        var regions = new TreeSet<String>();
        var rejected = new EnumMap<Rejected, Integer>(Rejected.class);
        for (int i = 0; i < observations.size(); i++) {
            var item = observations.getCompound(i);
            if (!"visited_site".equals(item.getString("kind"))) rejected.merge(Rejected.KIND, 1, Integer::sum);
            else if (!DIMENSION.equals(item.getString("dimension"))) rejected.merge(Rejected.DIMENSION, 1, Integer::sum);
            else if (!item.contains("pos", Tag.TAG_LONG) || !item.contains("count", Tag.TAG_INT)
                    || !item.contains("first", Tag.TAG_LONG) || !item.contains("last", Tag.TAG_LONG)
                    || item.getInt("count") < 1 || item.getInt("count") > 100000
                    || item.getLong("first") < 0 || item.getLong("last") < item.getLong("first"))
                rejected.merge(Rejected.MALFORMED, 1, Integer::sum);
            else {
                var pos = BlockPos.of(item.getLong("pos"));
                var cell = Cell.fromBlock(pos.getX(), pos.getY(), pos.getZ());
                cell.validateRegion(DIMENSION);
                var site = DIMENSION + "/" + cell.x() + "/" + cell.y() + "/" + cell.z();
                if (!regions.add(site)) rejected.merge(Rejected.DUPLICATE, 1, Integer::sum);
            }
        }
        var compact = "presence-visit/v1\n" + String.join("\n", regions);
        return new Projection(List.copyOf(regions), hash(compact.getBytes(StandardCharsets.US_ASCII)), Map.copyOf(rejected));
    }

    private static CompoundTag fixture(String kind, String dimension, int x, long last) {
        var tag = new CompoundTag();
        tag.putString("key", "private-composite-key-" + x);
        tag.putString("player", "private-identity-" + x);
        tag.putString("kind", kind);
        tag.putString("dimension", dimension);
        tag.putLong("pos", BlockPos.asLong(x, 64, -8));
        tag.putInt("count", 1);
        tag.putLong("first", 63);
        tag.putLong("last", last);
        return tag;
    }

    @Test void twoReadsOfADisposableCopyYieldOneRemovableMinimizedRevision(@TempDir Path root) throws Exception {
        var original = root.resolve(FILE);
        var rows = new ListTag();
        rows.add(fixture("visited_site", DIMENSION, 8000, 63));
        rows.add(fixture("visited_site", DIMENSION, 8000, 63));
        rows.getCompound(1).putString("player", "another-private-identity");
        rows.getCompound(1).putString("key", "another-private-key");
        rows.add(fixture("resting", DIMENSION, 16, 63));
        rows.add(fixture("visited_site", "foreign:world", 48, 63));
        rows.add(fixture("visited_site", DIMENSION, 32, 62));
        var data = new CompoundTag();
        data.put("observations", rows);
        var envelope = new CompoundTag();
        envelope.put("data", data);
        NbtIo.writeCompressed(envelope, original);
        var before = hash(Files.readAllBytes(original));
        var clone = Files.createDirectory(root.resolve("clone"));
        var copy = Files.copy(original, clone.resolve(FILE));
        var view = new java.util.HashMap<String, Projection>();
        for (int pass = 0; pass < 2; pass++) {
            var result = project(copy);
            assertEquals(List.of(DIMENSION + "/1000/16/-1"), result.regions());
            assertEquals(Map.of(Rejected.KIND, 1, Rejected.DIMENSION, 1, Rejected.MALFORMED, 1,
                Rejected.DUPLICATE, 1), result.rejected());
            assertFalse(result.toString().contains("private"));
            var previous = view.put(result.fingerprint(), result);
            if (pass == 1) assertEquals(previous, result);
        }
        assertEquals(1, view.size());
        view.clear();
        assertTrue(view.isEmpty());
        assertFalse(Files.exists(clone.resolve("data").resolve(WorldStore.FILE)));
        assertEquals(before, hash(Files.readAllBytes(original)));
        assertEquals(before, hash(Files.readAllBytes(copy)));
        System.out.printf("presence fixture before=%s after=%s%n", before, hash(Files.readAllBytes(copy)));
    }
}
