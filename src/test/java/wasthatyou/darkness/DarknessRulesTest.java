package wasthatyou.darkness;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class DarknessRulesTest {
    @Test void darknessWorksUndergroundAndAtNight() {
        assertTrue(DarknessRules.isDark(0,0,6000));
        assertTrue(DarknessRules.isDark(0,15,18000));
        assertFalse(DarknessRules.isDark(0,15,6000));
        assertFalse(DarknessRules.isDark(1,0,18000));
    }
    @Test void onlyEffectiveZeroLightAllowsPresence(){
        for(int light=1;light<=15;light++){
            assertFalse(DarknessRules.isDark(light,0,18000));
            assertFalse(DarknessRules.isDark(0,light,6000));
        }
        assertEquals(0,DarknessRules.effectiveLight(0,15,18000));
        assertEquals(1,DarknessRules.effectiveLight(1,15,18000));
        assertFalse(DarknessRules.isDark(0,15,12500));
    }
    @Test void exposureIsConsecutiveAndEndsAtExactly800Ticks() {
        assertEquals(800,DarknessRules.FATAL_TICKS);
        int ticks=0;
        for(int i=0;i<799;i++) ticks=DarknessRules.nextExposure(ticks,true,true);
        assertEquals(799,ticks);
        assertEquals(800,DarknessRules.nextExposure(ticks,true,true));
        assertEquals(0,DarknessRules.nextExposure(ticks,true,false));
        assertEquals(0,DarknessRules.nextExposure(ticks,false,true));
        assertEquals(1,DarknessRules.nextExposure(0,true,true));
        assertEquals(800,DarknessRules.nextExposure(800,true,true));
    }
    @Test void lightRepulsionOnlyDuringFinalTenSeconds() {
        assertFalse(DarknessRules.lightRepelled(599,true,14));
        assertTrue(DarknessRules.lightRepelled(600,true,14));
        assertTrue(DarknessRules.lightRepelled(699,true,14));
        assertTrue(DarknessRules.lightRepelled(700,true,14));
        assertTrue(DarknessRules.lightRepelled(799,true,1));
        assertFalse(DarknessRules.lightRepelled(800,true,14));
        assertFalse(DarknessRules.lightRepelled(750,false,14));
        assertFalse(DarknessRules.lightRepelled(750,true,0));
        assertFalse(DarknessRules.lightRepelled(0,true,14));
        assertEquals(0,DarknessRules.nextExposure(799,true,false));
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
        assertTrue(DarknessRules.lightCap(1,0,18000)>Math.pow(1.0/15,0.85));
        assertTrue(DarknessRules.lightCap(0,2,18000)<DarknessRules.lightCap(0,0,18000));
        assertEquals(0.0,DarknessRules.lightCap(0,4,18000),0.00001);
        assertTrue(DarknessRules.isDark(0,0,6000),"visual lift must not reset exposure");
        assertEquals(0.0,DarknessRules.lightCap(0,15,18000));
        assertEquals(1.0,DarknessRules.lightCap(0,15,6000));
        assertTrue(DarknessRules.lightCap(14,0,18000)>0.9);
        assertTrue(DarknessRules.warning(700)>DarknessRules.warning(200));
        assertEquals(5,DarknessRules.stage(799));
        assertEquals(6,DarknessRules.stage(800));
    }
}
