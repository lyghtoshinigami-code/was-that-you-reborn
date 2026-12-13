package wasthatyou.awakening;

import java.lang.management.ManagementFactory;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import wasthatyou.mind.domain.Context;
import static org.junit.jupiter.api.Assertions.*;

/** Synthetic distribution matching the supplied totals, not a reconstruction of anyone's world. */
class ObserverPeakTest {
    @Test void correlatePeaksWithWorkInColdAndRepeatedWindows() {
        var cpu = ManagementFactory.getThreadMXBean();
        boolean supported = cpu.isCurrentThreadCpuTimeSupported() && cpu.isThreadCpuTimeEnabled();
        for (int run = 0; run < 3; run++) {
            try (var runtime = new ObserverRuntime(new Context.Identity(new UUID(1, 4)),
                    new UUID(7, run), Set.of("test:probe"))) {
                runtime.enable();
                long cpuAtPeak = -1, wallAtPeak = -1;
                for (int i = 0; i < TickBudget.WINDOW * 4; i++) {
                    int group = i / 340;
                    if (i % 340 == 0 && group < 14) {
                        sample(runtime, group * 16);
                        if (group < 11) sample(runtime, group * 16 + 8);
                        if (group < 7) sample(runtime, group * 16);
                    }
                    long startCpu = supported ? cpu.getCurrentThreadCpuTime() : -1;
                    long start = System.nanoTime();
                    runtime.endTick(start);
                    if (runtime.peak().tick() == i + 1L) {
                        wallAtPeak = System.nanoTime() - start;
                        if (supported) cpuAtPeak = cpu.getCurrentThreadCpuTime() - startCpu;
                    }
                }
                var totals = runtime.summary();
                var knowledge = totals.knowledge();
                assertEquals(32, knowledge.evidence().admitted());
                assertEquals(25, knowledge.accepted());
                assertEquals(7, knowledge.duplicates());
                assertEquals(14, totals.reviews());
                assertEquals(0, knowledge.saturation());
                assertEquals(0, knowledge.evidence().rejected());
                assertEquals(4, runtime.performance().windows());
                assertEquals(runtime.performance().core().lifetimePeak(), runtime.peak().nanos());
                System.out.printf("probe run=%d core=%s enclosingTickNs=%d threadCpuNs=%d%n",
                    run, runtime.peak(), wallAtPeak, cpuAtPeak);
            }
        }
    }

    private static void sample(ObserverRuntime runtime, int block) {
        runtime.acceptedSound("test:probe", block, 0, 0, System.nanoTime());
    }
}
