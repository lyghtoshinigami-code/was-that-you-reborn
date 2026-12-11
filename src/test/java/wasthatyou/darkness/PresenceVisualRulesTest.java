package wasthatyou.darkness;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PresenceVisualRulesTest {
    @Test void vignetteRespondsIndependently(){
        assertEquals(0.0,AtmosphereRules.vignette(12,12,0,0,false),1e-9);
        assertTrue(AtmosphereRules.vignette(0,12,0,0,false)>AtmosphereRules.vignette(6,12,0,0,false));
        assertTrue(AtmosphereRules.vignette(3,12,200,0.9,false)>AtmosphereRules.vignette(3,12,200,0.1,false));
        assertTrue(AtmosphereRules.vignette(3,12,600,0.5,false)>AtmosphereRules.vignette(3,12,100,0.5,false));
        assertTrue(AtmosphereRules.vignette(0,12,800,1,true)<AtmosphereRules.vignette(0,12,800,1,false));
        assertTrue(AtmosphereRules.proximity(1,1)>AtmosphereRules.proximity(8,1));
        assertEquals(0.0,AtmosphereRules.proximity(1,0),1e-9);
    }
    @Test void dissipationRecognizesDimLightAndSafeLight(){
        assertTrue(AtmosphereRules.dissipates(0,4,12,100,false));
        assertTrue(AtmosphereRules.dissipates(7,12,12,600,false));
        assertFalse(AtmosphereRules.dissipates(0,1,12,600,false));
        assertFalse(AtmosphereRules.dissipates(4,4,12,600,false));
        assertFalse(AtmosphereRules.dissipates(0,4,12,0,false));
    }
    @Test void dissipationScalesAndStaysBounded(){
        assertEquals(8,AtmosphereRules.dissipationCount(0,0));
        assertTrue(AtmosphereRules.dissipationCount(600,0.5)>AtmosphereRules.dissipationCount(100,0.5));
        assertEquals(64,AtmosphereRules.dissipationCount(800,1));
        assertEquals(64,AtmosphereRules.dissipationCount(9999,2));
    }
}
