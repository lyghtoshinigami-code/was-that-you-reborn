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
}
