package wasthatyou.awakening;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;
import wasthatyou.awakening.ObserverRuntime.Fault;
import wasthatyou.awakening.ObserverRuntime.State;
import wasthatyou.mind.domain.Context.Identity;
import wasthatyou.mind.foundation.SoundObserver;
import wasthatyou.mind.knowledge.Knowledge;
import wasthatyou.mind.perception.ObservationInbox;
import static org.junit.jupiter.api.Assertions.*;

class ObserverRuntimeTest {
    private static final String DIMENSION = "test:private_sentinel";
    private static final UUID OPENING = new UUID(100, 70);
    private static final Identity SAVE = new Identity(new UUID(80, 333));

    private static ObserverRuntime create(Identity save, UUID opening) {
        return new ObserverRuntime(save, opening, Set.of(DIMENSION), () -> 0);
    }

    private static void capture(ObserverRuntime runtime) {
        runtime.acceptedSound(DIMENSION, -987654.25, 202, 1234567.95, 0);
    }

    @Test void offByDefaultIdempotentSwitchAndFreshStart() {
        var calls = new AtomicLong();
        var runtime = new ObserverRuntime(SAVE, OPENING, Set.of(DIMENSION), calls::incrementAndGet);
        assertEquals(State.OFF, runtime.state());
        capture(runtime);
        runtime.endTick(0);
        assertEquals(0, calls.get());
        assertNull(runtime.summary());
        runtime.enable();
        capture(runtime);
        runtime.enable();
        assertEquals(1, runtime.generation());
        assertEquals(1, runtime.buffered());
        runtime.endTick(0);
        assertEquals(1, runtime.history().size());
        capture(runtime);
        runtime.disable();
        runtime.disable();
        assertEquals(State.OFF, runtime.state());
        assertNull(runtime.summary());
        assertEquals(0, runtime.buffered());
        assertEquals(0, runtime.performance().samples());
        assertTrue(runtime.history().isEmpty());
        runtime.enable();
        assertEquals(2, runtime.generation());
        assertEquals(0, runtime.summary().knowledge().live());
        runtime.close();
        runtime.close();
        runtime.enable();
        assertEquals(State.CLOSED, runtime.state());
    }

    @Test void separateSavesAndReopeningTheSameSaveCannotExchangeSamples() {
        var other = new Identity(new UUID(100, 99));
        var a = create(SAVE, OPENING);
        try (var b = create(other, OPENING);
             var reopened = create(SAVE, new UUID(100, 71))) {
            a.enable();
            b.enable();
            capture(a);
            a.endTick(0);
            assertEquals(1, a.summary().knowledge().accepted());
            capture(a);
            a.close();
            a.endTick(0);
            capture(a);
            reopened.enable();
            b.endTick(0);
            reopened.endTick(0);
            assertEquals(0, a.buffered());
            assertEquals(0, b.summary().knowledge().accepted());
            assertEquals(0, reopened.summary().knowledge().accepted());
            capture(b);
            b.endTick(0);
            assertFalse(b.history().isEmpty());
            assertTrue(reopened.history().isEmpty());
        }
    }

    @Test void acceptsRegionalCellsOnlyAndRejectsUnboundDimensions() {
        try (var runtime = create(SAVE, OPENING)) {
            runtime.enable();
            runtime.acceptedSound("test:unbound", 0, 0, 0, 0);
            runtime.acceptedSound(DIMENSION, -0.01, -0.1, -0.5, 0);
            runtime.acceptedSound(DIMENSION, -8, -4, -8, 0);
            runtime.acceptedSound(DIMENSION, 0, 0, 0, 0);
            runtime.endTick(0);
            assertEquals(1, runtime.dropped());
            var metrics = runtime.summary().knowledge();
            assertEquals(3, metrics.evidence().admitted());
            assertEquals(2, metrics.live());
            assertEquals(1, metrics.duplicates());
        }
    }

    @Test void foreignCallbacksCannotAdvanceOrTearDownTheServerSession() throws Exception {
        var runtime = create(SAVE, OPENING);
        try {
            runtime.enable();
            var callback = new java.util.concurrent.FutureTask<Void>(() -> {
                capture(runtime);
                runtime.endTick(0);
                runtime.adapterFailure();
                runtime.disable();
                runtime.close();
            }, null);
            Thread.ofPlatform().start(callback);
            callback.get(5, java.util.concurrent.TimeUnit.SECONDS);
            assertTrue(runtime.active());
            assertEquals(0, runtime.buffered());
            assertEquals(0, runtime.summary().ticks());
            capture(runtime);
            runtime.endTick(0);
            assertEquals(1, runtime.summary().knowledge().live());
        } finally {
            runtime.close();
        }
    }

    @Test void setupFailureDoesNotEnablePartialSensing() {
        try (var runtime = new ObserverRuntime(SAVE, OPENING, Set.of("bad dimension"))) {
            runtime.enable();
            assertEquals(State.SUSPENDED, runtime.state());
            assertEquals(Fault.SETUP, runtime.fault());
            capture(runtime);
            assertEquals(0, runtime.buffered());
            assertNull(runtime.summary());
        }
    }

    @Test void failuresSealTheWindowAndRequireAnExplicitRestart() {
        try (var runtime = create(SAVE, OPENING)) {
            runtime.enable();
            capture(runtime);
            runtime.endTick(0);
            capture(runtime);
            runtime.acceptedSound(DIMENSION, Double.NaN, 0, 0, 0);
            assertEquals(State.SUSPENDED, runtime.state());
            assertEquals(Fault.ADAPTER, runtime.fault());
            assertEquals(0, runtime.buffered());
            assertEquals(1, runtime.history().size());
            runtime.endTick(0);
            assertEquals(1, runtime.summary().ticks());
            runtime.enable();
            assertEquals(State.ACTIVE, runtime.state());
            assertEquals(Fault.NONE, runtime.fault());
            assertEquals(0, runtime.summary().ticks());
            assertTrue(runtime.history().isEmpty());
            runtime.adapterFailure();
            assertEquals(State.SUSPENDED, runtime.state());
            runtime.disable();
            assertNull(runtime.summary());
        }
    }

    @Test void throwingTimerNeverLeaksExceptionsToTickOrDiagnostics() {
        try (var runtime = new ObserverRuntime(SAVE, OPENING, Set.of(DIMENSION),
                () -> { throw new IllegalStateException("secret-sentinel"); })) {
            runtime.enable();
            assertDoesNotThrow(() -> runtime.endTick(0));
            assertEquals(Fault.ADAPTER, runtime.fault());
            assertFalse(AdminView.STATUS.apply(runtime).toString().contains("secret-sentinel"));
        }
    }

    @Test void boundsCaptureInboxMemoryAndReviewHistoryUnderPressure() {
        try (var runtime = create(SAVE, OPENING)) {
            runtime.enable();
            for (int tick = 0; tick < 1200; tick++) {
                for (int i = 0; i < 40; i++) runtime.acceptedSound(DIMENSION, i * 8, 0, 0, 0);
                runtime.endTick(0);
            }
            var summary = runtime.summary();
            var metrics = summary.knowledge();
            assertEquals(1200, summary.ticks());
            assertEquals(1200 * 8, runtime.dropped());
            assertEquals(SoundObserver.CAPTURE_LIMIT, runtime.capturePeak());
            assertEquals(ObservationInbox.CAPACITY, summary.peakQueue());
            assertEquals(ObservationInbox.CAPACITY - ObservationInbox.PER_SOURCE, summary.pending());
            assertEquals(1200 * ObservationInbox.PER_SOURCE, metrics.evidence().admitted());
            assertEquals(1200 * 40, metrics.evidence().admitted() + metrics.evidence().rejected()
                + runtime.dropped() + summary.pending());
            assertEquals(Knowledge.Limits.DEFAULT.slots(), metrics.peak());
            assertTrue(metrics.saturation() > 0);
            assertEquals(metrics.occupied(), runtime.lastGrowth());
            assertEquals(SoundObserver.HISTORY, runtime.history().size());
            assertEquals(120, summary.reviews());
            assertEquals(10, AdminView.HISTORY.apply(runtime).size());
            assertEquals(State.ACTIVE, runtime.state());
            System.out.printf("pressure capture=%d dropped=%d pending=%d rejected=%d admitted=%d peak=%d saturation=%d%n",
                runtime.capturePeak(), runtime.dropped(), summary.pending(), metrics.evidence().rejected(),
                metrics.evidence().admitted(), metrics.peak(), metrics.saturation());
        }
    }

    @Test void noLocationDimensionIdentifiersOrAdministratorTextInViews() {
        try (var runtime = create(SAVE, OPENING)) {
            runtime.enable();
            capture(runtime);
            runtime.endTick(0);
            for (var view : AdminView.values()) {
                if (view == AdminView.OFF) continue;
                var report = view.apply(runtime).toString();
                for (String token : new String[]{DIMENSION, "sentinel", SAVE.save().toString(), OPENING.toString(),
                    "987654", "1234567", "Cell[", "position", "Context["}) assertFalse(report.contains(token));
            }
            assertTrue(AdminView.REASONING.apply(runtime).toString().contains("NOT_INTEGRATED"));
            assertTrue(AdminView.STATUS.apply(runtime).toString().contains("ações enviadas 0"));
        }
    }

    @Test void measuresCoreAndAdapterSeparatelyIncludingInputConversion() {
        var clock = new AtomicLong(10);
        try (var runtime = new ObserverRuntime(SAVE, OPENING, Set.of(DIMENSION), () -> clock.getAndAdd(10))) {
            runtime.enable();
            capture(runtime); // 10 ns
            runtime.endTick(15); // 5 ns entry, 10 ns core, 10 ns cleanup
            assertEquals(10, runtime.performance().core().last());
            assertEquals(25, runtime.performance().adapter().last());
            runtime.endTick(60);
            assertEquals(10, runtime.performance().adapter().last());
            assertEquals(25, runtime.performance().adapter().peak());
        }
    }

    @Test void threeConsecutiveSlowWindowsSuspendAndRetainOnlyDiagnostics() {
        var clock = new AtomicLong();
        try (var runtime = new ObserverRuntime(SAVE, OPENING, Set.of(DIMENSION),
                () -> clock.getAndAdd(TickBudget.P95_NS + 1))) {
            runtime.enable();
            for (int i = 1; i <= 3 * TickBudget.WINDOW; i++) {
                assertTrue(runtime.active());
                runtime.endTick(clock.get());
            }
            assertEquals(State.SUSPENDED, runtime.state());
            assertEquals(Fault.BUDGET, runtime.fault());
            assertEquals(3, runtime.performance().consecutiveBreaches());
            assertEquals(3 * TickBudget.WINDOW, runtime.summary().ticks());
            capture(runtime);
            assertEquals(0, runtime.buffered());
            runtime.enable();
            assertTrue(runtime.active());
            assertEquals(0, runtime.performance().windows());
        }
    }
}
