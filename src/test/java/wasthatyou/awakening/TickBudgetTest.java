package wasthatyou.awakening;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class TickBudgetTest {
    @Test void exactNearestRankBoundariesAndFreshPeakAfterWrap() {
        var budget = new TickBudget();
        assertEquals(0, budget.snapshot().samples());
        for (int i = 1; i <= 1200; i++)
            assertFalse(budget.record(i, i <= 12 ? 1_000_001 : i <= 60 ? 1_000_000 : 500_000));
        var first = budget.snapshot();
        assertEquals(600, first.core().p50());
        assertEquals(1140, first.core().p95());
        assertEquals(1188, first.core().p99());
        assertEquals(500_000, first.adapter().p95());
        assertEquals(1_000_000, first.adapter().p99());
        assertEquals(0, first.consecutiveBreaches());
        for (int i = 0; i < 1200; i++) budget.record(0, 3);
        assertEquals(3, budget.snapshot().adapter().peak());
        assertEquals(1_000_001, budget.snapshot().adapter().lifetimePeak());
    }

    @Test void eitherSeriesCanTripAndOneHealthyWindowClearsTheStreak() {
        var budget = new TickBudget();
        for (int i = 0; i < 1200; i++) budget.record(i < 61 ? 500_001 : 0, 0);
        assertEquals(1, budget.snapshot().consecutiveBreaches());
        for (int i = 0; i < 1200; i++) budget.record(0, i < 13 ? 1_000_001 : 0);
        assertEquals(2, budget.snapshot().consecutiveBreaches());
        for (int i = 0; i < 1200; i++) assertFalse(budget.record(0, 0));
        assertEquals(0, budget.snapshot().consecutiveBreaches());
        assertEquals(3, budget.snapshot().windows());
    }
}
