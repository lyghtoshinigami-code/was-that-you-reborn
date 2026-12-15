package wasthatyou.darkness.events;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class PresenceStationCommitmentTest {
    @Test void noFuelCannotTriggerRepeatedFurnacePlacement(){
        assertFalse(PresenceStationCommitment.canPlace(true,false,true,false));
        assertTrue(PresenceStationCommitment.canPlace(true,false,true,true));
        assertFalse(PresenceStationCommitment.canPlace(true,true,true,true));
    }
    @Test void pendingFoodRetainsFurnaceAcrossFuelGathering(){
        for(String goal:new String[]{"WOOD","EXPLORE","MINE","HUNT"})
            assertFalse(PresenceStationCommitment.canPackForGoal(goal,true));
        assertFalse(PresenceStationCommitment.canPackForGoal("WOOD",false));
        assertTrue(PresenceStationCommitment.canPackForGoal("MINE",false));
    }
}
