package wasthatyou.persistence;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import wasthatyou.mind.domain.Cell;
import wasthatyou.mind.domain.Context.Identity;
import wasthatyou.mind.knowledge.Episode;
import wasthatyou.mind.perception.Ambience;
import wasthatyou.mind.knowledge.RegionalMemory;
import wasthatyou.mind.knowledge.RegionalMemory.*;
import static org.junit.jupiter.api.Assertions.*;

class WorldStoreTest {
    @TempDir Path world;
    static final Identity ID = new Identity(new UUID(2, 87));

    static Snapshot image(long tick, int count) {
        var records = IntStream.range(0, count).mapToObj(i -> new Fact(
            new Region("minecraft:overworld", new Cell(i, 7, -1)), 10, 60, State.CORROBORATED)).toList();
        return new Snapshot(ID, tick, new Totals(count, 0, 0, 0, 0, 0), records);
    }

    private static String hash(Path file) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(file)));
    }

    private static WorldStore fresh(Path root) throws Exception {
        Files.createDirectories(root);
        var store = new WorldStore(root);
        assertNull(store.open());
        return store;
    }

    private Path primary() { return world.resolve("data").resolve(WorldStore.FILE); }

    @Test void nativeNbtRoundTripAndIdentitySurviveDirectoryRename() throws Exception {
        var root = world.resolve("before");
        var store = fresh(root);
        var data = image(300, 10);
        store.save(data);
        var bytes = Files.readAllBytes(root.resolve("data").resolve(WorldStore.FILE));
        try (var input = new DataInputStream(new ByteArrayInputStream(bytes))) {
            var rootTag = NbtIo.read(input, NbtAccounter.create(ArchiveCodec.MAX_BYTES));
            var tag = rootTag.getCompound("data");
            assertEquals(java.util.Set.of("snapshot"), tag.getAllKeys());
            assertArrayEquals(ArchiveCodec.payload(data), tag.getByteArray("snapshot"));
            assertEquals(-1, input.read());
        }
        var renamed = Files.move(root, world.resolve("after"));
        assertEquals(data, new WorldStore(renamed).open());
        assertEquals(data, ArchiveCodec.decode(ArchiveCodec.encode(data)));
    }

    @Test void preservesEveryLegacyByteAndNeverSerializesThePrivateFixture() throws Exception {
        var data = Files.createDirectories(world.resolve("data"));
        var sentinels = List.of("private-transcript", "operator-name", "voice-pcm",
            "9bb180db-af32-405f-910c-74fc16bc26ff");
        var paths = List.of("wty_shared_presence_memory.dat", "wty_pursuer_adaptation.dat",
            "wty_darkness_history_synthetic.dat", "voice-consent.dat");
        var before = new java.util.LinkedHashMap<Path, String>();
        for (var name : paths) {
            var file = Files.writeString(data.resolve(name), name + String.join(",", sentinels));
            before.put(file, hash(file));
        }
        var store = fresh(world);
        store.save(image(600, 32));
        store.save(image(700, 42));
        assertEquals(42, new WorldStore(world).open().records().size());
        for (var pair : before.entrySet()) {
            var after = hash(pair.getKey());
            assertEquals(pair.getValue(), after);
            System.out.printf("legacy %s before=%s after=%s%n", pair.getKey().getFileName(), pair.getValue(), after);
        }
        for (var name : List.of("wty_mind.dat", "wty_mind.dat.bak")) {
            var raw = new String(Files.readAllBytes(data.resolve(name)), java.nio.charset.StandardCharsets.ISO_8859_1);
            for (var value : sentinels) assertFalse(raw.contains(value));
        }
    }

    @Test void interruptionsExposeOnlyFullyVerifiedOldOrNewRevisions() throws Exception {
        for (var point : WorldStore.Point.values()) {
            var root = world.resolve(point.name());
            var old = image(700, 8);
            var next = image(800, 9);
            fresh(root).save(old);
            var store = new WorldStore(root, at -> {
                if (at == point) throw new IOException("simulated interruption");
            });
            assertEquals(old, store.open());
            assertThrows(IOException.class, () -> store.save(next));
            var recovered = new WorldStore(root);
            assertEquals(point == WorldStore.Point.PUBLISHED ? next : old, recovered.open());
            recovered.save(image(900, 10));
            assertEquals(image(900, 10), new WorldStore(root).open());
        }
    }

    @Test void interruptedFirstCreationIsNeverMistakenForAnEmptySave() throws Exception {
        var interrupted = new WorldStore(world, at -> { throw new IOException("stop"); });
        assertNull(interrupted.open());
        assertThrows(IOException.class, () -> interrupted.save(image(100, 1)));
        assertFalse(Files.exists(primary()));
        assertThrows(IOException.class, () -> new WorldStore(world).open());
    }

    @Test void corruptPrimaryIsPreservedAndVerifiedBackupRestoresInADisposableCopy() throws Exception {
        var store = fresh(world);
        var earlier = image(400, 32);
        store.save(earlier);
        store.save(image(500, 40));
        var backup = primary().resolveSibling("wty_mind.dat.bak");
        var intact = hash(backup);
        var bytes = Files.readAllBytes(primary());
        bytes[bytes.length / 2] ^= 1;
        Files.write(primary(), bytes);
        var damaged = hash(primary());
        var blocked = new WorldStore(world);
        assertThrows(IOException.class, blocked::open);
        assertThrows(IOException.class, () -> blocked.save(image(600, 49)));
        var clone = world.resolve("recovered");
        Files.createDirectories(clone.resolve("data"));
        Files.copy(backup, clone.resolve("data/wty_mind.dat"));
        assertEquals(earlier, new WorldStore(clone).open());
        assertEquals(damaged, hash(primary()));
        assertEquals(intact, hash(backup));
    }

    static byte[] modified(int offset, int value) throws Exception {
        var image = image(300, 1);
        var bytes = ArchiveCodec.encode(image);
        int start = bytes.length - 2 - ArchiveCodec.payload(image).length;
        int end = bytes.length - 2 - 32;
        ByteBuffer.wrap(bytes).putInt(start + offset, value);
        var digest = MessageDigest.getInstance("SHA-256").digest(Arrays.copyOfRange(bytes, start, end));
        System.arraycopy(digest, 0, bytes, end, digest.length);
        return bytes;
    }

    @Test void futureVersionsUnknownPoliciesAndInvalidCountsCannotBeOverwritten() throws Exception {
        Files.createDirectories(world.resolve("data"));
        for (int offset : new int[]{0, 4, 8, 84}) {
            Files.write(primary(), modified(offset, 513));
            var before = hash(primary());
            var store = new WorldStore(world);
            if (offset == 84) assertThrows(IOException.class, store::open);
            else assertThrows(ArchiveCodec.UnsupportedFormat.class, store::open);
            assertThrows(IOException.class, () -> store.save(image(300, 1)));
            assertEquals(before, hash(primary()));
        }
    }

    @Test void refusesTruncationOversizeInvalidRegionsAndExtraPayloads() throws Exception {
        var raw = ArchiveCodec.encode(image(600, 1));
        for (int length = 0; length < raw.length; length++) {
            byte[] shorter = Arrays.copyOf(raw, length);
            assertThrows(IOException.class, () -> ArchiveCodec.decode(shorter));
        }
        assertThrows(IOException.class, () -> ArchiveCodec.decode(Arrays.copyOf(raw, raw.length + 1)));
        assertThrows(IllegalArgumentException.class, () -> image(700, 513));
        assertThrows(IllegalArgumentException.class, () -> new Region("free text", new Cell(0, 0, 0)));
        assertThrows(IllegalArgumentException.class, () -> new Region("test:id", new Cell(0, Integer.MAX_VALUE, 0)));
        Files.createDirectories(world.resolve("data"));
        Files.write(primary(), new byte[ArchiveCodec.MAX_BYTES + 1]);
        assertThrows(IOException.class, () -> new WorldStore(world).open());
    }

    @Test void refusesDuplicateKeysImpossibleTimelinesAndStaleOrForeignWriters() throws Exception {
        var one = image(300, 1);
        var fact = one.records().getFirst();
        assertThrows(IllegalArgumentException.class, () -> new Snapshot(ID, 300, one.totals(), List.of(fact, fact)));
        assertThrows(IllegalArgumentException.class, () -> new Snapshot(ID, 59, one.totals(), List.of(fact)));
        assertThrows(IllegalArgumentException.class,
            () -> new Snapshot(ID, 60 + RegionalMemory.RETENTION, one.totals(), List.of(fact)));
        var store = fresh(world);
        store.save(one);
        var stale = new WorldStore(world);
        stale.open();
        store.save(image(301, 2));
        assertThrows(IOException.class, () -> stale.save(image(302, 3)));
        assertThrows(IOException.class, () -> store.save(one));
        assertThrows(IOException.class, () -> store.save(new RegionalMemory(new Identity(UUID.randomUUID())).snapshot()));
        assertEquals(image(301, 2), new WorldStore(world).open());
    }

    @Test void disputedAndWithdrawnRecordsRemainUnavailableAfterDiskRoundTrip() throws Exception {
        var records = List.of(new Fact(new Region("test:a", new Cell(1, 4, 0)), 4, 70, State.DISPUTED),
            new Fact(new Region("test:b", new Cell(2, 5, 0)), 4, 70, State.WITHDRAWN));
        var snapshot = new Snapshot(ID, 100, new Totals(2, 0, 1, 1, 0, 0), records);
        fresh(world).save(snapshot);
        var restored = new RegionalMemory(new WorldStore(world).open());
        assertEquals(snapshot, restored.snapshot());
        assertEquals(0, restored.active());
        assertEquals(2, restored.totals().invalidated());
    }

    @Test void measureFullRevisionsWithBackupAndReadback() throws Exception {
        var store = fresh(world);
        var timings = new long[100];
        var costs = new long[100];
        var prior = image(100, 512);
        store.save(prior);
        for (int i = 0; i < timings.length; i++) {
            var image = image(101 + i, 512);
            long start = System.nanoTime();
            store.save(image);
            timings[i] = System.nanoTime() - start;
            start = System.nanoTime();
            var loaded = new WorldStore(world).open();
            costs[i] = System.nanoTime() - start;
            assertEquals(image, loaded);
        }
        assertTrue(store.bytes() < ArchiveCodec.MAX_BYTES);
        Arrays.sort(timings);
        Arrays.sort(costs);
        System.out.printf("disk bytes=%d n=100 writeNs=%d,%d,%d,%d readNs=%d,%d,%d,%d%n",
            store.bytes(), timings[49], timings[94], timings[98], timings[99],
            costs[49], costs[94], costs[98], costs[99]);
    }

    @Test void upgradesActualPhaseFiveBytesOnlyOnSaveAndRetainsTheOriginalBackup() throws Exception {
        // Generated by ArchiveCodec.encode(image(300, 1)) compiled at cdd2fd8, before episode support.
        var original = java.util.Base64.getDecoder().decode(
            "CgAACgAEZGF0YQcACHNuYXBzaG90AAAAqQAAAAEAAAAAAAAAAQAAAAAAAAACAAAAAAAAAFcAAAAA"
            + "AAABLAAAAAAAAAABAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAET"
            + "bWluZWNyYWZ0Om92ZXJ3b3JsZAAAAAAAAAAH/////wAAAAAAAAAKAAAAAAAAADwBefaNXdlkRbg7"
            + "/Dw0meLUEoojDTmQKfuBMes+Pz/bPhQAAA==");
        Files.createDirectories(world.resolve("data"));
        Files.write(primary(), original);
        var store = new WorldStore(world);
        var previous = store.open();
        assertEquals(image(300, 1), previous);
        assertArrayEquals(original, Files.readAllBytes(primary()));
        var fact = previous.records().getFirst();
        var item = new Episode(fact.region().dimension(), fact.region().cell(),
            new Ambience(Ambience.Cycle.NIGHT, Ambience.Sky.DIM), 301, 301, 341,
            Episode.Strategy.WATCH_FAMILIAR, Episode.Forecast.SAME_REGION,
            Episode.Observation.DIFFERENT_REGION, Episode.Confidence.CORROBORATED);
        var next = new Snapshot(previous.identity(), 341, previous.totals(), previous.records(), List.of(item));
        store.save(next);
        assertEquals(next, new WorldStore(world).open());
        assertArrayEquals(original, Files.readAllBytes(primary().resolveSibling(WorldStore.FILE + ".bak")));
        assertThrows(ArchiveCodec.UnsupportedFormat.class, () -> ArchiveCodec.decode(modified(4, 2)));
    }

    @Test void episodeEnvelopeRejectsFabricatedTimelinesAndExcessiveOrOverlappingRecords() throws Exception {
        var base = image(300, 0);
        var item = new Episode("minecraft:overworld", new Cell(1, 0, 0), Ambience.UNKNOWN, 1, 2, 42,
            Episode.Strategy.EXPLORE, Episode.Forecast.SAME_REGION,
            Episode.Observation.DIFFERENT_REGION, Episode.Confidence.DIRECT);
        for (var invalid : List.of(List.of(item, item), java.util.Collections.nCopies(257, item)))
            assertThrows(IllegalArgumentException.class, () -> new Snapshot(ID, 300, base.totals(), List.of(), invalid));
        for (long tick : new long[]{40, 42 + RegionalMemory.RETENTION})
            assertThrows(IllegalArgumentException.class, () -> new Snapshot(ID, tick, base.totals(), List.of(), List.of(item)));
        assertThrows(IllegalArgumentException.class, () -> new Episode(item.dimension(), item.region(), item.ambience(),
            1, 2, 41, item.strategy(), item.expected(), item.observed(), item.confidence()));
        assertThrows(IllegalArgumentException.class, () -> new Episode(item.dimension(), item.region(), item.ambience(),
            1, 2, 42, item.strategy(), Episode.Forecast.DIFFERENT_REGION, item.observed(), item.confidence()));
        // A correctly re-signed payload must still respect the episode count bound.
        int episodeCount = ArchiveCodec.payload(image(300, 1)).length - 32 - 4;
        assertThrows(IOException.class, () -> ArchiveCodec.decode(modified(episodeCount, 257)));
    }
}
