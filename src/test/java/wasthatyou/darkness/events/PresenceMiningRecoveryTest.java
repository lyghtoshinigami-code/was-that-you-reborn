package wasthatyou.darkness.events;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class PresenceMiningRecoveryTest {
    @Test void failedUnproductiveMinesAreNotReused(){
        assertFalse(PresenceMiningRecovery.reuse(0,1,true,3));
        assertFalse(PresenceMiningRecovery.reuse(0,0,false,24));
        assertTrue(PresenceMiningRecovery.reuse(0,0,true,3));
    }
    @Test void confirmedSitesHaveBoundedRetries(){
        assertTrue(PresenceMiningRecovery.reuse(4,1,true,3));
        assertFalse(PresenceMiningRecovery.reuse(4,3,true,3));
        assertTrue(PresenceMiningRecovery.retryTicks(1,0)>PresenceMiningRecovery.retryTicks(1,4));
    }
}
