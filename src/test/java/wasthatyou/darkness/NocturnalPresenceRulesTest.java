package wasthatyou.darkness;
import org.junit.jupiter.api.Test;
import wasthatyou.darkness.events.NocturnalPresenceRules;
import static org.junit.jupiter.api.Assertions.*;
class NocturnalPresenceRulesTest {
    @Test void nightAcrossDays(){
        assertFalse(NocturnalPresenceRules.night(12999));
        assertTrue(NocturnalPresenceRules.night(13000));
        assertTrue(NocturnalPresenceRules.night(46999));
        assertFalse(NocturnalPresenceRules.night(23000));
    }
    @Test void orbitBand(){
        assertFalse(NocturnalPresenceRules.orbitDistance(6.9));
        assertTrue(NocturnalPresenceRules.orbitDistance(10));
        assertFalse(NocturnalPresenceRules.orbitDistance(15.1));
    }
}
