package wasthatyou.darkness.events;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class PresenceStabilityTest {
    @Test void sprintHopIsPredictableAndContextual(){
        assertTrue(PresenceStability.sprintHop(true,true,true,false,true,20,24,1));
        assertFalse(PresenceStability.sprintHop(true,true,true,false,true,20,23,1));
        assertFalse(PresenceStability.sprintHop(true,true,true,true,true,20,100,1));
        assertFalse(PresenceStability.sprintHop(true,true,false,false,true,20,100,1));
        assertFalse(PresenceStability.sprintHop(true,true,true,false,true,6,100,1));
        assertFalse(PresenceStability.sprintHop(true,true,true,false,false,20,100,1));
    }
    @Test void onlyOwnedPortableIdleStationsCanBePacked(){
        assertTrue(PresenceStability.canPack(true,false,true,true,false,true));
        assertFalse(PresenceStability.canPack(false,false,true,true,false,true));
        assertFalse(PresenceStability.canPack(true,true,true,true,false,true));
        assertFalse(PresenceStability.canPack(true,false,true,true,true,true));
        assertFalse(PresenceStability.canPack(true,false,false,true,false,true));
        assertFalse(PresenceStability.canPack(true,false,true,true,false,false));
    }
    @Test void replacementRequiresAbsenceAndNoPickupTransaction(){
        assertTrue(PresenceStability.canReplace(0,false,false));
        assertFalse(PresenceStability.canReplace(1,false,false));
        assertFalse(PresenceStability.canReplace(0,true,false));
        assertFalse(PresenceStability.canReplace(0,false,true));
    }
    @Test void localCraftCooldownDoesNotForceWandering(){
        assertFalse(PresenceStability.surveyForBlockedDependency("TABLE",false));
        assertFalse(PresenceStability.surveyForBlockedDependency("TORCH",false));
        assertTrue(PresenceStability.surveyForBlockedDependency("LOG",false));
        assertTrue(PresenceStability.surveyForBlockedDependency("ORE",false));
        assertFalse(PresenceStability.surveyForBlockedDependency("ORE",true));
    }
}
