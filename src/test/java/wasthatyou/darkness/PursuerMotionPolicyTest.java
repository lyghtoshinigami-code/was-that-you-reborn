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
        assertTrue(cornerLimit(true,60)<WALK_STEP);
        assertEquals(0,cornerLimit(true,90),0.0001);
    }
    @Test void restoredSpeedLimits(){
        assertEquals(3.5,WALK_STEP*20,0.0001);
        assertEquals(6.8,RUN_STEP*20,0.0001);
        assertEquals(2.0,STALK_STEP*20,0.0001);
    }
    @Test void animationHasSpeedHysteresis(){
        assertFalse(runningVisual(false,true,0.10));
        assertTrue(runningVisual(true,true,0.12));
        assertFalse(runningVisual(false,true,0.12));
        assertFalse(runningVisual(true,false,0.34));
    }
    @Test void speedCapNeverAmplifiesOrCancelsLegalMotion(){
        assertEquals(1,capFactor(0.001,RUN_STEP),0.000001);
        assertEquals(1,capFactor(0.10,RUN_STEP),0.000001);
        assertEquals(RUN_STEP,0.8*capFactor(0.8,RUN_STEP),0.000001);
    }
    @Test void predatoryTurnRequiresRecentSpeedAndBraking(){
        assertTrue(predatoryTurn(1.2f,3,80));
        assertFalse(predatoryTurn(3.6f,1,80));
        assertFalse(predatoryTurn(0.2f,7,90));
        assertFalse(predatoryTurn(1.2f,3,30));
        assertTrue(predatoryTurn(0f,6,-75));
    }
    @Test void nativeNavigationKeepsGaitSpeedOnCorners(){
        assertEquals(RUN_MODIFIER,navigationSpeed(true,false,0),0.00001);
        assertEquals(RUN_MODIFIER,navigationSpeed(true,false,90),0.00001);
        assertEquals(WALK_MODIFIER,navigationSpeed(false,false,60),0.00001);
        assertTrue(navigationSpeed(false,true,0)<navigationSpeed(false,false,0));
    }
    @Test void visibleRouteRefreshesIfTargetMovesFar(){
        assertTrue(keepVisualRoute(0,1));
        assertTrue(keepVisualRoute(2,4));
        assertFalse(keepVisualRoute(2,4.1));
        assertFalse(keepVisualRoute(0,2));
    }
    @Test void directChaseMaintainsGaitUntilArrival(){
        assertEquals(RUN_MODIFIER,directSpeed(true,0,8),0.00001);
        assertEquals(RUN_MODIFIER,directSpeed(true,90,8),0.00001);
        assertEquals(WALK_MODIFIER,directSpeed(false,0,3.1),0.00001);
    }
    @Test void directSteeringTurnsAcrossWrapAndCanResumeAfterBraking(){
        assertEquals(2f,directTurnDelta(179,-179),0.0001f);
        assertEquals(-24f,directTurnDelta(0,-90),0.0001f);
        float yaw=0;
        for(int i=0;i<8;i++)yaw+=directTurnDelta(yaw,180);
        assertEquals(0f,wrap(180-yaw),0.0001f);
        assertEquals(0,steeringSpeed(true,90,6),0.0001);
        assertEquals(RUN_MODIFIER,steeringSpeed(true,0,6),0.0001);
        assertEquals(RUN_MODIFIER,steeringSpeed(true,0,0.5),0.0001);
        assertEquals(RUN_MODIFIER,steeringSpeed(true,60,6),0.0001);
        assertEquals(0,steeringSpeed(true,0,0.01),0.0001);
    }
    @Test void patrolTurnsGraduallyWithoutReversingMomentum(){
        assertEquals(16f,patrolTurnDelta(0,90),0.0001f);
        assertEquals(2f,patrolTurnDelta(179,-179),0.0001f);
        assertEquals(0,patrolSpeed(false,90),0.0001);
        assertEquals(WALK_MODIFIER,patrolSpeed(false,0),0.0001);
        assertEquals(WALK_MODIFIER,patrolSpeed(false,60),0.0001);
        assertTrue(preferPatrolGoal(5,60));
        assertFalse(preferPatrolGoal(5,170));
        assertFalse(preferPatrolGoal(1,0));
    }
    @Test void headApproachesWithoutOvershoot(){
        assertEquals(8f,approach(0,65,8),0.001f);
        assertEquals(2f,approach(0,2,8),0.001f);
    }
}
