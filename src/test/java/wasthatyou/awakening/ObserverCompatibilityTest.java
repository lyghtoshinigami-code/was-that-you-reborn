package wasthatyou.awakening;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import wasthatyou.darkness.events.PursuerHuntRules;
import wasthatyou.darkness.events.PursuerPerception;
import wasthatyou.darkness.events.PursuerTargetMemory;
import wasthatyou.darkness.events.PursuerTargetMemory.Sense;
import wasthatyou.mind.domain.Context;
import wasthatyou.mind.foundation.SoundObserver;
import static org.junit.jupiter.api.Assertions.*;

/** Differential, synthetic replay of legacy policies. No server, entities, audio, assets or real players. */
class ObserverCompatibilityTest {
    private static final String DIMENSION = "minecraft:overworld";
    private static final int WINDOWS = 3;
    private record Frame(boolean accepted, PursuerTargetMemory.Evidence<Integer> memory, long randomCheckpoint) {}

    @Test void ordinarySoundAndVisualPriorityAgreeWithObservationDisabledAndEnabled() {
        var off = replay(false);
        assertTrue(off.stream().anyMatch(Frame::accepted));
        assertTrue(off.stream().anyMatch(frame -> !frame.accepted()));
        assertEquals(off, replay(true));
        assertEquals(PursuerTargetMemory.RETENTION_TICKS, SoundObserver.SOUND_TTL);
    }

    private static List<Frame> replay(boolean enabled) {
        var legacy = new PursuerTargetMemory<Integer>();
        var frames = new ArrayList<Frame>();
        var random = new Random(47);
        var target = new UUID(0, 5);
        int sounds = 0;
        try (var runtime = new ObserverRuntime(new Context.Identity(new UUID(1, 1)), new UUID(4, 1),
                Set.of(DIMENSION), () -> 0)) {
            if (enabled) runtime.enable();
            for (int tick = 0; tick < WINDOWS * TickBudget.WINDOW; tick++) {
                int position = random.nextInt(79);
                if (tick % 100 == 0) legacy.observe(target, position, tick, Sense.SIGHT);
                boolean heard = PursuerPerception.canHear(tick % 21 != 0, true, position,
                    PursuerHuntRules.hearingRange(true, false)) && legacy.observe(target, position, tick, Sense.SOUND);
                if (heard) {
                    sounds++;
                    runtime.acceptedSound(DIMENSION, position, 0, 0, 0);
                }
                runtime.endTick(0);
                frames.add(new Frame(heard, legacy.current(tick), random.nextLong()));
            }
            if (enabled) assertEquals(sounds, runtime.summary().knowledge().evidence().admitted());
            else assertNull(runtime.summary());
            return frames;
        }
    }

    @Test void measureThreeWindowsWithOneAndFourSyntheticSources() {
        for (int count : List.of(1, 4)) {
            try (var runtime = new ObserverRuntime(new Context.Identity(new UUID(2, 1)), new UUID(3, 1),
                    Set.of(DIMENSION))) {
                runtime.enable();
                for (int window = 1; window <= WINDOWS; window++) {
                    for (int tick = 0; tick < TickBudget.WINDOW; tick++) {
                        if (tick % 10 == 0) {
                            for (int i = 0; i < count; i++) {
                                long start = System.nanoTime();
                                runtime.acceptedSound(DIMENSION, 8 * i, 0, 0, start);
                            }
                        }
                        runtime.endTick(System.nanoTime());
                    }
                    var performance = runtime.performance();
                    var summary = runtime.summary();
                    var metrics = summary.knowledge();
                    System.out.printf("shadow sources=%d window=%d core=%s adapter=%s peakQueue=%d occupied=%d"
                        + " growth=%d peak=%d stale=%d full=%d dropped=%d admitted=%d reviews=%d state=%s%n",
                        count, window, performance.core(), performance.adapter(), summary.peakQueue(),
                        metrics.occupied(), runtime.lastGrowth(), metrics.peak(), metrics.staleMarkers(), metrics.saturation(),
                        runtime.dropped() + metrics.evidence().rejected(), metrics.evidence().admitted(),
                        summary.reviews(), runtime.state());
                    assertEquals(window * TickBudget.WINDOW, summary.ticks());
                    assertEquals(window * 120 * count, metrics.evidence().admitted());
                    assertEquals(window * 120, summary.reviews());
                    assertEquals(0, metrics.saturation());
                    assertEquals(0, runtime.dropped() + metrics.evidence().rejected());
                    assertEquals(40 * count, metrics.occupied());
                    assertEquals(window == 1 ? 40 * count : 0, runtime.lastGrowth());
                }
            }
        }
    }
}
