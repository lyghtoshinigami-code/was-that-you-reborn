package wasthatyou.darkness.events;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PresenceActionRulesTest {
    @Test void miningRespectsHardnessAndTool(){
        assertEquals(60,PresenceActionRules.breakTicks(2,1,true,true,false));
        assertEquals(200,PresenceActionRules.breakTicks(2,1,false,true,false));
        assertEquals(10,PresenceActionRules.breakTicks(2,6,true,true,false));
        assertEquals(1,PresenceActionRules.breakTicks(0,1,true,true,false));
        assertEquals(Integer.MAX_VALUE,PresenceActionRules.breakTicks(-1,1,true,true,false));
    }
    @Test void environmentalPenalties(){
        assertEquals(50,PresenceActionRules.breakTicks(2,6,true,false,false));
        assertEquals(250,PresenceActionRules.breakTicks(2,6,true,false,true));
    }
    @Test void recoveryCannotInterruptStationaryWork(){
        assertFalse(PresenceActionRules.recoveryMayProbe(true,true,false));
        assertFalse(PresenceActionRules.recoveryMayProbe(false,false,false));
        assertFalse(PresenceActionRules.recoveryMayProbe(true,false,true));
        assertTrue(PresenceActionRules.recoveryMayProbe(true,false,false));
    }
    @Test void survivalAndCollectionPrecedeHouse(){
        assertFalse(PresenceActionRules.mayBuild(true,false,false,false));
        assertFalse(PresenceActionRules.mayBuild(false,true,false,false));
        assertFalse(PresenceActionRules.mayBuild(false,false,true,false));
        assertFalse(PresenceActionRules.mayBuild(false,false,false,true));
        assertTrue(PresenceActionRules.mayBuild(false,false,false,false));
    }
    @Test void miningHasAnActualResourceObjective(){
        assertFalse(PresenceActionRules.mineCandidate(true,false,false,true));
        assertTrue(PresenceActionRules.mineCandidate(true,true,false,true));
        assertFalse(PresenceActionRules.mineCandidate(true,true,false,false));
        assertTrue(PresenceActionRules.mineCandidate(false,false,true,true));
        assertFalse(PresenceActionRules.mineCandidate(false,true,false,true));
        assertEquals(12,PresenceActionRules.mineTarget(true,2));
        assertEquals(24,PresenceActionRules.mineTarget(false,20));
        assertEquals(8,PresenceActionRules.MAX_STAIR_STEPS);
    }
    @Test void retriesAreBounded(){
        assertEquals(30,PresenceActionRules.retryDelay(true,5));
        assertEquals(80,PresenceActionRules.retryDelay(false,1));
        assertEquals(400,PresenceActionRules.retryDelay(false,100));
    }
}
