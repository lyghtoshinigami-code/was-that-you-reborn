package wasthatyou.darkness;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import wasthatyou.darkness.events.PursuerRoutePolicy;
import static wasthatyou.darkness.events.PursuerRoutePolicy.*;

class PursuerRoutePolicyTest {
    @Test void routeSurvivesSmallDestinationChanges(){
        assertTrue(keepRoute(0,2.25));
        assertTrue(keepRoute(1,100));
        assertFalse(keepRoute(0,2.26));
    }
    @Test void nearbyPursuitDoesNotOscillateBetweenGaits(){
        assertFalse(pursuitRun(false,4.8));
        assertTrue(pursuitRun(true,4.8));
        assertFalse(pursuitRun(true,3.9));
        assertTrue(pursuitRun(false,5.5));
    }
    @Test void failedReplanRetainsOnlyNearbyGoal(){
        assertTrue(keepAfterFailedReplan(9));
        assertFalse(keepAfterFailedReplan(16.01));
        assertFalse(keepAfterFailedReplan(Double.POSITIVE_INFINITY));
    }
    @Test void soundSweepUsesAdjacentPointsAndStableOrigin(){
        assertFalse(newSearchOrigin(9));
        assertTrue(newSearchOrigin(9.01));
        assertEquals(Math.PI/3,sweepAngle(0,1)-sweepAngle(0,0),0.0001);
        assertEquals(2*Math.PI,sweepAngle(0,5),0.0001);
    }
    @Test void uprightListeningUsesDistinctSoundDiscoveriesWithoutCooldown(){
        assertTrue(newStandSound(false,true,0));
        assertFalse(newStandSound(true,true,0));
        assertFalse(newStandSound(true,true,9));
        assertTrue(newStandSound(true,true,9.01));
        assertTrue(newStandSound(true,false,0));
    }
    @Test void ordinaryDropIsSeparateFromFutureDescent(){
        assertTrue(ordinaryDrop(1));
        assertTrue(ordinaryDrop(2));
        assertTrue(ordinaryDrop(3));
        assertFalse(ordinaryDrop(3.01));
        assertFalse(ordinaryDrop(0));
        assertFalse(ordinaryDrop(-2));
    }
    @Test void recoveryPrefersProgressAndAvoidsUnnecessaryListening(){
        assertTrue(localRecoveryScore(2,1,7)>localRecoveryScore(0,0,4));
        assertTrue(localRecoveryScore(0,0,4)>localRecoveryScore(-2,-1,4));
        assertEquals(31,sensoryStandStageTicks(1,true));
        assertEquals(4,sensoryStandStageTicks(2,true));
        assertEquals(24,sensoryStandStageTicks(2,false));
        assertEquals(25,sensoryStandStageTicks(3,true));
    }
    @Test void caveFloorSearchIncludesBothLevelsInDistanceOrder(){
        assertArrayEquals(new int[]{0,-1,1,-2,2,-3},floorOffsets(3,2));
        assertEquals(15,floorOffsets(CAVE_FLOOR_BELOW,CAVE_FLOOR_ABOVE).length);
        assertTrue(caveGoalScore(8,2,1,0)>caveGoalScore(8,2,1,5));
    }
    @Test void edgeRecoveryPrefersShortInwardRoutes(){
        assertTrue(edgeEscapeScore(1,5)>edgeEscapeScore(-1,3));
        assertTrue(edgeEscapeScore(1,3)>edgeEscapeScore(1,7));
        assertTrue(edgeEscapeScore(0,3)>edgeEscapeScore(-1,3));
    }
    @Test void slowMovementStillCountsAsProgress(){
        var progress=new Progress();
        for(int tick=0;tick<=100;tick++)
            assertTrue(progress.sample(tick,1,10-tick*0.025,false)<STALL_TICKS);
    }
    @Test void jitterAndReplanningWithoutProgressDoNotResetStall(){
        var progress=new Progress();
        for(int tick=0;tick<=30;tick++){
            int stall=progress.sample(tick,tick%2,3+(tick%2)*0.01,false);
            assertEquals(tick,stall);
        }
    }
    @Test void advancingNodesAndResumingAfterPauseResetProgress(){
        var progress=new Progress();
        assertEquals(0,progress.sample(0,1,3,false));
        assertEquals(1,progress.sample(1,1,3,false));
        assertEquals(0,progress.sample(2,2,5,true));
        assertEquals(0,progress.sample(100,2,5,false));
        progress.reset();
        assertEquals(0,progress.sample(101,2,5,false));
    }
    @Test void failedNodesExpireAndCacheIsBounded(){
        var failed=new FailedNodes();
        failed.record(1,0);
        assertTrue(failed.contains(1,599));
        assertFalse(failed.contains(1,600));
        for(int i=0;i<20;i++)failed.record(i,601);
        assertEquals(16,failed.size(601));
        assertFalse(failed.contains(0,601));
        assertTrue(failed.contains(19,601));
    }
}
