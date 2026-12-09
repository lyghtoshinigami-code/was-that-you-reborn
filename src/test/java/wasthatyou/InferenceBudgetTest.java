package wasthatyou;

import java.time.Duration;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import wasthatyou.InferenceBudget;

import static org.junit.jupiter.api.Assertions.*;

final class InferenceBudgetTest {
    @Test void boundedRecognitionCanWaitAndHoldsExactlyOneLease() throws Exception {
        var budget = new InferenceBudget();
        var qwen = budget.tryAcquire(InferenceBudget.Engine.QWEN);
        assertNotNull(qwen);
        assertTrue(budget.occupied());
        assertNull(budget.tryAcquire(InferenceBudget.Engine.WHISPER));
        try (var worker = Executors.newSingleThreadExecutor()) {
            var deferred = worker.submit(() -> budget.awaitWhisper(Duration.ofMillis(50)));
            assertNull(deferred.get(2, TimeUnit.SECONDS));
            var next = worker.submit(() -> budget.awaitWhisper(Duration.ofSeconds(2)));
            qwen.close();
            try (var whisper = next.get(3, TimeUnit.SECONDS)) {
                assertNotNull(whisper);
                assertEquals(InferenceBudget.Engine.WHISPER, whisper.engine());
                qwen.close();
                assertNull(budget.tryAcquire(InferenceBudget.Engine.QWEN));
            }
        }
        assertFalse(budget.occupied());
    }
}
