package wasthatyou.persistence;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import net.minecraft.world.level.storage.DimensionDataStorage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import wasthatyou.awakening.AdminView;
import wasthatyou.awakening.ObserverRuntime;
import wasthatyou.mind.knowledge.Episode;
import wasthatyou.mind.knowledge.EpisodicMemory;
import wasthatyou.persistence.MemoryStorage.State;
import static org.junit.jupiter.api.Assertions.*;

class PersistenceLifecycleTest {
    private static final String A = "minecraft:overworld";
    private static final String B = "minecraft:the_nether";
    @TempDir Path root;

    private static void await(BooleanSupplier ready) throws InterruptedException {
        long until = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (!ready.getAsBoolean()) {
            if (System.nanoTime() >= until) fail("Timed out waiting for archive");
            Thread.sleep(1);
        }
    }

    private static ObserverRuntime enable(MindSavedData storage) throws InterruptedException {
        var runtime = new ObserverRuntime(Set.of(A, B), storage);
        runtime.enable();
        await(() -> {
            if (runtime.state() == ObserverRuntime.State.STARTING) tick(runtime);
            return runtime.state() != ObserverRuntime.State.STARTING;
        });
        return runtime;
    }

    private static void tick(ObserverRuntime runtime) { runtime.endTick(System.nanoTime()); }
    private static void sound(ObserverRuntime runtime, String dimension) {
        runtime.acceptedSound(dimension, 32768.4, 64, -80000.6, System.nanoTime());
        tick(runtime);
    }

    @Test void anUnactivatedOpeningLeavesNoFileOrIdentity() throws Exception {
        var storage = new MindSavedData(root);
        try (var runtime = new ObserverRuntime(Set.of(A), storage)) {
            await(() -> storage.status().state() == State.ABSENT);
            assertEquals(ObserverRuntime.State.OFF, runtime.state());
            assertTrue(AdminView.PERSISTENCE.apply(runtime).toString().contains("ABSENT"));
            assertNull(storage.status().committed());
        }
        assertFalse(Files.exists(root.resolve("data")));
    }

    @Test void realDimensionStorageFlushThenRestartAndRenameRestoresOnlyHistory() throws Exception {
        var source = Files.createDirectory(root.resolve("world"));
        var storage = new MindSavedData(source);
        try (var runtime = enable(storage)) {
            assertTrue(runtime.active());
            sound(runtime, A);
            for (int i = 0; i < 39; i++) tick(runtime);
            sound(runtime, A);
            sound(runtime, B);
            assertTrue(AdminView.EVOLUTION.apply(runtime).toString().contains("promoções nesta abertura 1"));
            var overworld = new DimensionDataStorage(source.resolve("data").toFile(), null, null);
            overworld.set("wty_mind", storage);
            assertTrue(storage.isDirty());
            overworld.save();
            await(() -> storage.status().committed().tick() == 42);
            assertFalse(storage.isDirty());
            assertEquals(1, storage.status().committed().records().size());
            runtime.disable();
            runtime.enable();
            assertEquals(2, runtime.generation());
            assertEquals(0, runtime.summary().ticks());
            assertTrue(AdminView.MEMORY.apply(runtime).toString().contains("com suporte 1"));
            assertEquals(0, runtime.summary().knowledge().live());
            tick(runtime);
        }
        var identity = storage.status().committed().identity();
        var directory = Files.move(source, root.resolve("renamed"));
        var reopened = new MindSavedData(directory);
        try (var runtime = enable(reopened)) {
            assertTrue(runtime.active());
            assertEquals(identity, reopened.status().committed().identity());
            assertNotEquals(storage.status().opening(), reopened.status().opening());
            assertEquals(43, reopened.status().committed().tick());
            for (int i = 0; i < 100; i++) tick(runtime);
            assertEquals(0, runtime.summary().reviews());
            assertEquals(0, runtime.summary().intents());
            assertEquals(0, runtime.summary().knowledge().live());
            assertTrue(runtime.history().isEmpty());
            String view = AdminView.MEMORY.apply(runtime).toString();
            assertTrue(view.contains("restaurados na abertura 1"));
            assertTrue(view.contains("promoções nesta abertura 0"));
            for (var command : Set.of(AdminView.MEMORY, AdminView.EVOLUTION, AdminView.PERSISTENCE)) {
                var output = command.apply(runtime).toString();
                for (var hidden : Set.of(identity.save().toString(), reopened.status().opening().toString(),
                        "32768", "80000", directory.toString(), "overworld", "nether"))
                    assertFalse(output.contains(hidden));
            }
        }
        assertEquals(143, new WorldStore(directory).open().tick());
    }

    @Test void separateWorldIdentitiesAndCrossDimensionReportsDoNotCorroborate() throws Exception {
        var one = new MindSavedData(Files.createDirectory(root.resolve("first")));
        var two = new MindSavedData(Files.createDirectory(root.resolve("second")));
        try (var a = enable(one); var b = enable(two)) {
            assertNotEquals(one.status().committed().identity(), two.status().committed().identity());
            sound(a, A);
            for (int i = 0; i < 39; i++) tick(a);
            sound(a, B);
            sound(b, A);
            assertTrue(AdminView.MEMORY.apply(a).toString().contains("com suporte 0"));
            assertTrue(AdminView.MEMORY.apply(b).toString().contains("com suporte 0"));
            sound(a, A);
            assertTrue(AdminView.MEMORY.apply(a).toString().contains("com suporte 1"));
        }
        assertEquals(1, one.status().committed().records().size());
        assertEquals(0, two.status().committed().records().size());
    }

    @Test void aSlowWriterDoesNotBlockTheOwnerOrQueueUnlimitedSnapshots() throws Exception {
        var initial = new WorldStore(root);
        initial.open();
        initial.save(WorldStoreTest.image(100, 1));
        var entered = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var worker = new ArchiveWorker(new WorldStore(root, point -> {
            if (point != WorldStore.Point.STAGED) return;
            entered.countDown();
            try {
                if (!release.await(5, TimeUnit.SECONDS)) throw new IOException("blocked");
            } catch (InterruptedException stopped) {
                Thread.currentThread().interrupt();
                throw new IOException(stopped);
            }
        }));
        var storage = new MindSavedData(worker);
        try (var runtime = enable(storage)) {
            tick(runtime);
            storage.flush();
            assertTrue(entered.await(5, TimeUnit.SECONDS));
            try {
                for (int i = 0; i < 200; i++) {
                    tick(runtime);
                    storage.flush();
                }
                assertTrue(runtime.active());
                assertEquals(State.SAVING, storage.status().state());
                assertEquals(100, storage.status().committed().tick());
                assertEquals(201, runtime.summary().ticks());
            } finally {
                release.countDown();
            }
            await(() -> storage.status().committed().tick() == 301);
            assertEquals(2, storage.status().saves());
        }
    }

    @Test void faultAfterAdvancingTheClockCannotPublishAPartialRevision() throws Exception {
        var storage = new MindSavedData(root);
        try (var runtime = enable(storage)) {
            tick(runtime);
            assertTrue(storage.isDirty());
            // Valid as an integer, outside the regional storage domain. Failure follows clock advance.
            runtime.acceptedSound(A, 0, 20000, 0, System.nanoTime());
            tick(runtime);
            assertEquals(ObserverRuntime.Fault.CORE, runtime.fault());
            assertFalse(storage.isDirty());
            assertEquals(State.WRITE_FAILED, storage.status().state());
            runtime.enable();
            assertFalse(runtime.active());
        }
        assertEquals(0, new WorldStore(root).open().tick());
    }

    @Test void failedCommitBlocksFurtherMutationAndPreservesThePreviousPrimary() throws Exception {
        var store = new WorldStore(root);
        store.open();
        var previous = WorldStoreTest.image(100, 1);
        store.save(previous);
        var writer = new ArchiveWorker(new WorldStore(root, point -> { throw new IOException("secret-sentinel"); }));
        var storage = new MindSavedData(writer);
        try (var runtime = enable(storage)) {
            sound(runtime, A);
            storage.flush();
            await(() -> storage.status().state() == State.WRITE_FAILED);
            tick(runtime);
            assertEquals(ObserverRuntime.Fault.STORAGE, runtime.fault());
            assertEquals(1, runtime.summary().ticks());
            assertEquals(previous, storage.status().committed());
            assertFalse(AdminView.PERSISTENCE.apply(runtime).toString().contains("secret-sentinel"));
            runtime.enable();
            assertFalse(runtime.active());
        }
        assertEquals(previous, new WorldStore(root).open());
    }

    @Test void damagedAndFutureArchivesBlockCreationEvenAfterExplicitActivation() throws Exception {
        var file = Files.createDirectories(root.resolve("data")).resolve(WorldStore.FILE);
        for (var state : java.util.List.of(State.UNREADABLE, State.INCOMPATIBLE)) {
            byte[] data = state == State.INCOMPATIBLE ? WorldStoreTest.modified(0, 2) : new byte[]{9, 1};
            Files.write(file, data);
            var storage = new MindSavedData(root);
            try (var runtime = enable(storage)) {
                assertEquals(state, storage.status().state());
                assertEquals(ObserverRuntime.Fault.STORAGE, runtime.fault());
                runtime.disable();
                runtime.enable();
                assertFalse(runtime.active());
            }
            assertArrayEquals(data, Files.readAllBytes(file));
        }
    }

    @Test void counterexampleSurvivesRestartButOnlyAFreshLocalObservationCanActivateIt() throws Exception {
        var source = Files.createDirectory(root.resolve("A"));
        var first = new MindSavedData(source);
        try (var runtime = enable(first)) {
            sound(runtime, A);
            for (int i = 0; i < 39; i++) tick(runtime);
            runtime.acceptedSound(A, 128, 64, 128, System.nanoTime());
            tick(runtime);
            for (int i = 0; i < 9; i++) tick(runtime);
            sound(runtime, A);
            assertTrue(AdminView.EPISODES.apply(runtime).toString().contains("teste pendente sim"));
        }
        var committed = new WorldStore(source).open();
        assertEquals(1, committed.episodes().size());
        assertEquals(Episode.Verdict.REFUTED, committed.episodes().getFirst().verdict());
        var second = new MindSavedData(source);
        var other = new MindSavedData(Files.createDirectory(root.resolve("B")));
        try (var runtime = enable(second); var isolated = enable(other)) {
            assertEquals(committed, second.status().committed());
            assertNotEquals(committed.identity(), other.status().committed().identity());
            assertTrue(AdminView.EPISODES.apply(runtime).toString().contains("teste pendente não"));
            assertTrue(AdminView.LEARNING.apply(runtime).toString().contains("refutadas 1"));
            assertTrue(AdminView.LEARNING.apply(isolated).toString().contains("Ainda sem resultados"));
            for (int i = 0; i < 50; i++) tick(runtime);
            assertEquals(0, runtime.summary().reviews());
            assertEquals(0, runtime.summary().knowledge().live());
            sound(runtime, A);
            sound(isolated, A);
            assertTrue(AdminView.PLANNING.apply(runtime).toString().contains("TEST_ALTERNATIVE"));
            assertTrue(AdminView.PLANNING.apply(isolated).toString().contains("EXPLORE"));
            assertFalse(AdminView.REFLECTION.apply(runtime).toString().contains("Intenção de origem"));
        }
        assertEquals(committed.episodes(), new WorldStore(source).open().episodes());
    }

    @Test void prolongedDisposableSaveCyclesKeepOneBoundedHistoryAndMeasureSeparateTickCosts() throws Exception {
        var world = Files.createDirectory(root.resolve("stress"));
        var legacy = Files.writeString(Files.createDirectories(world.resolve("data"))
            .resolve("wty_shared_presence_memory.dat"), "private-legacy-sentinel");
        var digest = java.security.MessageDigest.getInstance("SHA-256");
        byte[] before = digest.digest(Files.readAllBytes(legacy));
        var previous = new WorldStore(world).open();
        final int duration = 24_000;
        var cpu = java.lang.management.ManagementFactory.getThreadMXBean();
        boolean measureCpu = cpu.isCurrentThreadCpuTimeSupported() && cpu.isThreadCpuTimeEnabled();
        for (int pass = 1; pass <= 3; pass++) {
            var storage = new MindSavedData(world);
            long p95 = 0, p99 = 0, adapter95 = 0, adapter99 = 0, breaches = 0, capturePeak = 0;
            long cpuAtPeak = -1;
            try (var runtime = enable(storage)) {
                if (previous != null) assertEquals(previous, storage.status().committed());
                for (int i = 1; i <= duration; i++) {
                    if (i % 50 == 1 || i % 50 == 41) {
                        var x = (i % 50 == 41 && i / 50 % 3 == 0) ? 48 : 8;
                        runtime.acceptedSound(A, x, 64, 128, System.nanoTime());
                    }
                    long cpuStart = measureCpu ? cpu.getCurrentThreadCpuTime() : -1;
                    tick(runtime);
                    if (measureCpu && runtime.peak().tick() == i) cpuAtPeak = cpu.getCurrentThreadCpuTime() - cpuStart;
                    if (i % 1200 == 0) {
                        assertTrue(runtime.active(), runtime.fault().toString());
                        var window = runtime.performance();
                        p95 = Math.max(p95, window.core().p95());
                        p99 = Math.max(p99, window.core().p99());
                        adapter95 = Math.max(adapter95, window.adapter().p95());
                        adapter99 = Math.max(adapter99, window.adapter().p99());
                        if (window.consecutiveBreaches() != 0) breaches++;
                        long started = System.nanoTime();
                        storage.flush();
                        capturePeak = Math.max(capturePeak, System.nanoTime() - started);
                    }
                }
                assertEquals(duration / 25, runtime.summary().reviews());
                assertEquals(0, runtime.dropped());
                assertEquals(0, runtime.summary().knowledge().saturation());
                assertEquals(0, runtime.summary().pending());
                var peak = runtime.peak();
                System.out.printf("autonomy pass=%d ticks=%d reviews=%d livePeak=%d breaches=%d coreNs=%d,%d,%d"
                    + " adapterNs=%d,%d,%d peakTick=%d reviewed=%s enclosingCpuNs=%d flushMaxNs=%d%n",
                    pass, duration, runtime.summary().reviews(), runtime.summary().knowledge().peak(), breaches,
                    p95, p99, peak.nanos(), adapter95, adapter99, runtime.performance().adapter().lifetimePeak(),
                    peak.tick(), peak.reviewed(), cpuAtPeak, capturePeak);
            }
            previous = new WorldStore(world).open();
            assertEquals(storage.status().committed(), previous);
            assertEquals(pass * duration, previous.tick());
            assertEquals(EpisodicMemory.CAPACITY, previous.episodes().size());
            assertEquals(previous.tick() - 50L * EpisodicMemory.CAPACITY + 1, previous.episodes().getFirst().premise());
            assertEquals(previous.tick() - 9, previous.episodes().getLast().closed());
            assertTrue(previous.episodes().stream().allMatch(e -> e.verdict() != Episode.Verdict.INCONCLUSIVE));
            assertArrayEquals(before, digest.digest(Files.readAllBytes(legacy)));
            System.out.printf("autonomy archive tick=%d episodes=%d regions=%d bytes=%d completedWrites=%d%n",
                previous.tick(), previous.episodes().size(), previous.records().size(), storage.status().bytes(),
                storage.status().saves());
        }
    }
}
