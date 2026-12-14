package wasthatyou.darkness.events;

import java.util.List;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static wasthatyou.darkness.events.PresenceKnowledge.*;
import static wasthatyou.darkness.events.PresencePlayerBrain.Goal;
import static wasthatyou.darkness.events.PresenceStrategy.Objective;
import static wasthatyou.darkness.events.PresenceControl.Owner;
import static wasthatyou.darkness.events.PresenceExperience.Result;

class PresenceCognitionTest {
    private static final String DIM="minecraft:overworld";
    private final PresenceCognition mind=new PresenceCognition();
    private final PresenceExperience history=new PresenceExperience();
    private final PresenceIronPlan.Plan plan=new PresenceIronPlan.Plan(Objective.IRON_TOOLS,List.of(ORE,REFINE,IRON_PICK));
    private final PresenceExperience.Intent intent=new PresenceExperience.Intent(DIM,Objective.IRON_TOOLS,Goal.MINE,ORE);
    private PresenceCognition.Choice choose(int age,boolean permitted,int hunger,boolean tree,boolean wood){
        var stock=new PresenceStrategy.Stock(wood?0:2,1,0,24,0,0,0,0,0,0,8);
        var goal=wood?new PresenceIronPlan.Plan(Objective.STONE_TOOLS,List.of(LOG,BOARDS,TABLE,WOOD_PICK)):plan;
        var view=new PresenceCognition.Perception(age,DIM,stock,goal,permitted,hunger,hunger<17,false,false,
            hunger<17,false,false,false,false,tree,false,false,false,false,false,false,false,false,false,false,false,
            Goal.NONE,false,false);
        return mind.choose(view,history,g->1);
    }
    @Test void missingInputsCauseSurveyRatherThanChoppingForever(){
        assertEquals(Goal.EXPLORE,choose(1,true,20,false,true).goal());
        assertEquals(LOG,choose(2,true,20,true,true).step());
        assertEquals(ORE,choose(3,true,20,true,false).step());
    }
    @Test void urgentCropBeatsSpeculativeIronAndPermissionVetoBeatsBoth(){
        assertEquals(Goal.FOOD,choose(10,true,5,true,false).goal());
        assertEquals(Goal.EXPLORE,choose(11,false,5,true,false).goal());
    }
    @Test void aMineFailureCannotBypassThePlannerCooldown(){
        mind.begin(100,DIM,plan,Goal.MINE,ORE,0,history);
        mind.finish(125,0,false,"watchdog_replan",history);
        mind.brain.finish(125,false);
        assertEquals(Goal.EXPLORE,choose(155,true,20,true,false).goal());
        assertEquals(Goal.MINE,choose(600,true,20,true,false).goal());
        assertEquals(Result.STALLED,history.recent(DIM,1).getFirst().result());
    }
    @Test void aRepeatedSignalRefreshesDecaysAndExpiresWithoutStacking(){
        var dps=mind.dps;dps.begin(1);
        for(int i=0;i<10000;i++)dps.stimulate(PresenceDynamicPriority.Trigger.CAVE,Goal.MINE,30,100);
        for(int tick:new int[]{1,51,101}){
            dps.begin(tick);dps.offer(Goal.MINE,10,"test");dps.rank(Goal.MINE,g->1);
            assertEquals(10+30*(101-tick)/100.0,dps.score(Goal.MINE),.001);
        }
    }
    @Test void aRememberedFailureChangesTheWinningAlternative(){
        var dps=mind.dps;
        for(int i=0;i<2;i++){
            dps.begin(100+i);dps.offer(Goal.MINE,51,"mine");dps.offer(Goal.EXPLORE,50,"survey");
            dps.assess(Goal.MINE,true,0,0,history.feedback(DIM,ORE),false);
            assertEquals(i==0?Goal.MINE:Goal.EXPLORE,dps.rank(Goal.NONE,g->1));
            history.intend(intent);history.finish(Result.BLOCKED,0,60);
        }
    }
    @Test void allCombinationsHaveExactlyOneOwnerAndDuplicateDispatchFails(){
        var control=mind.brain.control();
        for(int mask=0;mask<1024;mask++){
            var inputs=new PresenceControl.Inputs((mask&1)!=0,(mask&2)!=0,(mask&4)!=0,(mask&8)!=0,
                (mask&16)!=0,(mask&32)!=0,(mask&64)!=0,(mask&128)!=0,(mask&256)!=0,(mask&512)!=0);
            var chosen=PresenceControl.select(inputs);
            control.claim(mask,chosen);
            assertEquals(chosen,control.owner());
            if(inputs.guided())assertEquals(Owner.GUIDED,chosen);
            else if(inputs.danger())assertEquals(Owner.SURVIVAL,chosen);
            else if(inputs.returning()&&(mask&127)==0)assertEquals(Owner.RETURN,chosen);
            else if(mask==0)assertEquals(Owner.WORK,chosen);
        }
        assertThrows(IllegalStateException.class,()->control.claim(1023,Owner.WORK));
    }
    @Test void interruptionDoesNotSpendDeadlineOrRecordFailure(){
        mind.begin(20,DIM,plan,Goal.MINE,ORE,0,history);
        mind.brain.suspend(40);mind.brain.suspend(80);
        assertFalse(mind.brain.expired(5000));
        assertEquals(4960,mind.brain.resume(5000));
        assertEquals(0,mind.brain.resume(5001));
        assertEquals(Goal.MINE,mind.brain.goal());assertEquals(intent,history.pending(DIM));
        assertFalse(mind.brain.expired(8579));assertTrue(mind.brain.expired(8580));
        assertTrue(history.recent(DIM,5).isEmpty());
        mind.finish(8580,1,false,"timeout",history);
        assertEquals(Result.PARTIAL,history.recent(DIM,1).getFirst().result());
    }
    @Test void oscillatingDestinationsDoNotManufactureProgress(){
        var watch=new PresenceProgressWatch();
        for(int tick=0;tick<240;tick++)
            assertFalse(watch.stalled(tick,"dig","p"+tick,tick%2,0,0,8,0,120,false));
        assertTrue(watch.stalled(240,"dig","last",0,0,0,8,0,120,false));
        assertFalse(watch.stalled(241,"dig","last",0,0,0,8,0,120,false));
        assertEquals(1,watch.repairs());
    }
    @Test void boundedNbtRoundTripPreservesIntentAndSeparatesDimensions(){
        for(int i=0;i<100000;i++){history.intend(intent);history.finish(Result.STALLED,0,i);}
        history.intend(intent);
        var restored=new PresenceExperience();restored.load(history.save());
        assertEquals(48,restored.recent(DIM,Integer.MAX_VALUE).size());
        assertEquals(99999,restored.recent(DIM,1).getFirst().ticks());
        assertEquals(intent,restored.pending(DIM));
        assertNull(restored.pending("minecraft:the_nether"));
        assertEquals(-12,restored.feedback(DIM,ORE));assertEquals(0,restored.feedback("minecraft:the_nether",ORE));
        assertThrows(UnsupportedOperationException.class,()->restored.recent(DIM,1).clear());
        restored.load(new CompoundTag());assertNull(restored.pending(DIM));assertTrue(restored.recent(DIM,10).isEmpty());
    }
    @Test void incompatibleIntentCannotPoisonOlderObservations(){
        history.intend(intent);history.finish(Result.CONFIRMED,3,60);history.intend(intent);
        var tag=history.save();tag.getCompound("pending").putString("step","UNKNOWN");
        history.load(tag);assertNull(history.pending(DIM));assertEquals(2,history.feedback(DIM,ORE));
    }
}
