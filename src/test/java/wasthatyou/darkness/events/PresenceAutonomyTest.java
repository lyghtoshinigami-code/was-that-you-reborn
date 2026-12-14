package wasthatyou.darkness.events;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static wasthatyou.darkness.events.PresenceKnowledge.*;
import static wasthatyou.darkness.events.PresenceStrategy.Objective;
class PresenceAutonomyTest {
    private PresenceAutonomy.View view(int tier, int armor, int diamonds, boolean home,
          boolean plot,boolean hoe, int seeds, int wheat, boolean urgent, boolean iron, boolean visibleDiamond){
        var stock=new PresenceStrategy.Stock(tier,tier,tier,armor,0,0,8,4,8,4,8);
        return new PresenceAutonomy.View(1000,true,true,urgent,urgent,iron,visibleDiamond,home,home,false,false,true,true,plot,hoe,
            seeds,wheat,0,diamonds,true,true,true,true,2,stock);
    }
    @Test void shelterCanCreateItsOwnMaterialGoal(){
        assertEquals(LOG,PresenceAutonomy.decide(view(2,24,0,false,false,false,0,0,false,false,false),true,true,true).step());
    }
    @Test void farmObtainsRealInputsInOrder(){
        assertEquals(SEEDS,PresenceAutonomy.decide(view(3,24,0,true,true,false,0,0,false,false,false),true,true,true).step());
        assertEquals(STONE_HOE,PresenceAutonomy.decide(view(3,24,0,true,true,false,1,0,false,false,false),true,true,true).step());
        assertEquals(SOW,PresenceAutonomy.decide(view(3,24,0,true,true,true,1,0,false,false,false),true,true,true).step());
    }
    @Test void breadAndUrgencyPreemptOptionalProjects(){
        assertEquals(BREAD,PresenceAutonomy.decide(view(3,24,0,true,true,true,1,3,true,false,false),true,true,true).step());
        assertNull(PresenceAutonomy.decide(view(3,24,0,true,true,true,1,0,true,false,false),true,true,true));
        assertNull(PresenceAutonomy.decide(view(3,24,0,true,true,true,1,0,false,true,false),true,true,true));
    }
    @Test void diamondRequiresTierAndContinuesAfterIron(){
        assertNull(PresenceAutonomy.decide(view(2,24,0,true,false,false,1,0,false,false,true),false,true,true));
        assertEquals(DIAMOND,PresenceAutonomy.decide(view(3,24,0,true,false,false,1,0,false,false,true),false,true,true).step());
        assertEquals(DIAMOND_PICK,PresenceAutonomy.decide(view(3,0,3,true,false,false,1,0,false,false,false),false,true,true).step());
    }
    @Test void completedSupportTaskDoesNotConsumeEveryDecision(){
        var mind=new PresenceAutonomy();
        var base=new PresenceIronPlan.Plan(Objective.IRON_TOOLS,List.of(ORE));
        var view=view(2,24,0,false,false,false,0,0,false,false,false);
        var chosen=mind.propose(view,base);
        mind.start(chosen,chosen.next());mind.finish(1000,true);
        assertSame(base,mind.propose(view,base));
    }
}
