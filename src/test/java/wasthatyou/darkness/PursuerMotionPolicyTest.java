package wasthatyou.darkness;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static wasthatyou.darkness.events.PursuerMotionPolicy.*;
class PursuerMotionPolicyTest {
    @Test void turnsAcrossAngleWrapWithoutSpinning(){
        assertEquals(-179f,turn(179,-179,11),0.001f);
        assertEquals(11f,turn(0,90,11),0.001f);
    }
    @Test void brakesBeforeSharpCorners(){
        assertEquals(RUN_STEP,cornerLimit(true,0),0.0001);
        assertTrue(cornerLimit(true,50)<WALK_STEP);
        assertEquals(0,cornerLimit(true,90),0.0001);
    }
    @Test void animationHasSpeedHysteresis(){
        assertFalse(runningVisual(false,true,0.20));
        assertTrue(runningVisual(true,true,0.20));
        assertFalse(runningVisual(true,false,0.34));
    }
    @Test void headApproachesWithoutOvershoot(){
        assertEquals(8f,approach(0,65,8),0.001f);
        assertEquals(2f,approach(0,2,8),0.001f);
    }
}
