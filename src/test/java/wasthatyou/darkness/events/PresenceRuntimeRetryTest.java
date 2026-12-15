package wasthatyou.darkness.events;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PresenceRuntimeRetryTest {
    @Test void firstFaultRetriesWithoutImmediateLoop(){
        var r=new PresenceRuntimeRetry();r.failed(20);
        assertFalse(r.ready(59));assertTrue(r.ready(60));assertTrue(r.pending());
        r.consumeRetry();assertTrue(r.ready(60));assertEquals(1,r.failures());
    }
    @Test void repeatedFaultsUseBoundedBackoff(){
        var r=new PresenceRuntimeRetry();
        r.failed(0);r.consumeRetry();r.failed(40);assertEquals(140,r.retryAt());
        r.consumeRetry();r.failed(140);assertEquals(440,r.retryAt());
        r.consumeRetry();r.failed(440);assertEquals(1040,r.retryAt());
        r.consumeRetry();r.failed(1040);assertEquals(1640,r.retryAt());
    }
    @Test void successfulMilestoneClearsFaultState(){
        var r=new PresenceRuntimeRetry();r.failed(100);r.reset();
        assertTrue(r.ready(100));assertFalse(r.pending());assertEquals(0,r.failures());
    }
}
