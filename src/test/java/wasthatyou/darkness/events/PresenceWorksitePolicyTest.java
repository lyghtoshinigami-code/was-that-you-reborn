package wasthatyou.darkness.events;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class PresenceWorksitePolicyTest {
    @Test void executableLocalRecipeBeatsPassiveDistraction(){
        for(String step:new String[]{"BOARDS","STICKS","SET_TABLE","WOOD_PICK","STONE_PICK","KILN","IRON_PICK"})
            for(String distraction:new String[]{"REST","OBSERVE_MOB","EXPLORE"})
                assertTrue(PresenceWorksitePolicy.localWorkWins(step,distraction,false,false));
        assertFalse(PresenceWorksitePolicy.localWorkWins("WOOD_PICK","REST",true,false));
        assertFalse(PresenceWorksitePolicy.localWorkWins("WOOD_PICK","EXPLORE",false,true));
        assertFalse(PresenceWorksitePolicy.localWorkWins("WOOD_PICK","FOOD",false,false));
        assertFalse(PresenceWorksitePolicy.localWorkWins("ORE","EXPLORE",false,false));
    }
    @Test void woodenPickMaterialsAreReadyBeforeTableIsPlaced(){
        var stock=new PresenceStrategy.Stock(0,0,0,24,0,0,0,2,4,0,0);
        var supply=new PresenceIronPlan.Supply(2,4,0,0,0,0,0,0,3,true,false,true,false,false,false,false,false,false);
        assertEquals(PresenceKnowledge.STICKS,PresenceIronPlan.resolve(stock,supply).next());
        var shortage=new PresenceIronPlan.Supply(2,2,4,0,0,0,0,0,3,true,false,true,false,false,false,false,false,false);
        assertEquals(PresenceKnowledge.BOARDS,PresenceIronPlan.resolve(stock,shortage).next());
        var ready=new PresenceIronPlan.Supply(2,6,4,0,0,0,0,0,3,true,false,true,false,false,false,false,false,false);
        assertEquals(PresenceKnowledge.SET_TABLE,PresenceIronPlan.resolve(stock,ready).next());
        var placed=new PresenceIronPlan.Supply(2,6,4,0,0,0,0,0,3,true,true,false,false,false,false,false,false,false);
        assertEquals(PresenceKnowledge.WOOD_PICK,PresenceIronPlan.resolve(stock,placed).next());
    }
}
