package wasthatyou.darkness;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class DarknessRulesTest {
    @Test void darknessWorksUndergroundAndAtNight() {
        assertTrue(DarknessRules.isDark(0,0,6000));
        assertTrue(DarknessRules.isDark(0,15,16000));
        assertFalse(DarknessRules.isDark(0,15,6000));
        assertFalse(DarknessRules.isDark(1,0,16000));
    }
    @Test void onlyEffectiveZeroLightAllowsPresence(){
        for(int light=1;light<=15;light++){
            assertFalse(DarknessRules.isDark(light,0,16000));
            assertFalse(DarknessRules.isDark(0,light,6000));
        }
        assertEquals(0,DarknessRules.effectiveLight(0,15,16000));
        assertEquals(1,DarknessRules.effectiveLight(1,15,16000));
        assertFalse(DarknessRules.isDark(0,15,12500));
    }
    @Test void lateExposureBounds(){
        assertFalse(DarknessRules.lateExposure(499));
        assertTrue(DarknessRules.lateExposure(500));
        assertTrue(DarknessRules.lateExposure(599));
        assertFalse(DarknessRules.lateExposure(600));
    }
    @Test void daylightTransitionsAreContinuous() {
        assertEquals(1.0,DarknessRules.daylight(11000),0.00001);
        assertEquals(0.5,DarknessRules.daylight(12500),0.00001);
        assertEquals(0.0,DarknessRules.daylight(14000),0.00001);
        assertEquals(0.5,DarknessRules.daylight(23000),0.00001);
        assertEquals(DarknessRules.daylight(0),DarknessRules.daylight(24000));
    }
    @Test void lightmapSoftensCavesButPreservesOpenSkyNight() {
        assertEquals(0.065,DarknessRules.lightCap(0,0,6000),0.00001);
        assertTrue(DarknessRules.lightCap(1,0,16000)>Math.pow(1.0/15,0.85));
        assertTrue(DarknessRules.lightCap(0,2,16000)<DarknessRules.lightCap(0,0,16000));
        assertEquals(0.0,DarknessRules.lightCap(0,4,16000),0.00001);
        assertTrue(DarknessRules.isDark(0,0,6000),"visual lift must not reset exposure");
        assertEquals(0.0,DarknessRules.lightCap(0,15,16000));
        assertEquals(1.0,DarknessRules.lightCap(0,15,6000));
        assertTrue(DarknessRules.lightCap(14,0,16000)>0.9);
        assertTrue(DarknessRules.warning(500)>DarknessRules.warning(200));
        assertEquals(5,DarknessRules.stage(599));
        assertEquals(6,DarknessRules.stage(600));
    }
}
