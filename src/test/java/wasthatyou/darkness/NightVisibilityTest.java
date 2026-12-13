package wasthatyou.darkness;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class NightVisibilityTest {
    private double floor(int sky,long time,int mode){return NightVisibility.floor(sky,time,0.075,0.008,mode,0.012,0.004);}
    @Test void nightIsVisibleButNotSafe(){
        assertEquals(0.075,floor(15,18000,0),1e-9);
        assertEquals(0.008,floor(0,18000,0),1e-9);
        assertTrue(floor(7,18000,0)<floor(15,18000,0));
        assertEquals(0,DarknessRules.effectiveLight(0,15,18000));
        assertEquals(30 * 20,DarknessRules.FATAL_TICKS);
    }
    @Test void encountersOverrideAmbientAndDaylight(){
        assertEquals(0.012,NightVisibility.cap(0,15,6000,floor(15,6000,1),1),1e-9);
        assertEquals(0.004,NightVisibility.cap(0,15,6000,floor(15,6000,2),2),1e-9);
        assertEquals(1,NightVisibility.cap(15,0,18000,floor(0,18000,0),0),1e-9);
    }
    @Test void deadSilenceDefaultBrighterThanOrdinaryCave(){
        assertTrue(NightVisibility.DEFAULT_SILENCE>NightVisibility.DEFAULT_CAVE);
        assertEquals(0.14,NightVisibility.floor(0,18000,0.075,0.008,2,0.012,NightVisibility.DEFAULT_SILENCE),1e-9);
    }
    @Test void smoothTransitionAndPixelFloor(){
        assertTrue(floor(15,12500,0)>floor(15,11000,0));
        assertTrue(floor(15,12500,0)<floor(15,14000,0));
        assertEquals(19,NightVisibility.channel(0,0,19,19));
        assertEquals(10,NightVisibility.channel(10,20,5,30));
    }
}
