package wasthatyou.darkness.events;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static wasthatyou.darkness.events.PresenceKnowledge.*;
import static wasthatyou.darkness.events.PresencePlayerBrain.Goal;
import static wasthatyou.darkness.events.PresenceStrategy.Objective;

class PresenceDurableLearningTest {
    static final String DIM="minecraft:overworld";
    @Test void aggregateSurvivesEvictionAndReload(){
        var memory=new PresenceExperience();
        for(int i=0;i<80;i++){
            memory.intend(new PresenceExperience.Intent(DIM,Objective.IRON_TOOLS,Goal.WOOD,LOG));
            memory.finish(PresenceExperience.Result.CONFIRMED,1,20);
        }
        assertEquals(48,memory.recent(DIM,100).size());
        assertEquals(80,memory.attempts(DIM,LOG));
        var restored=new PresenceExperience();restored.load(memory.save());
        assertEquals(80,restored.attempts(DIM,LOG));
        assertEquals(0,restored.attempts("minecraft:the_nether",LOG));
        restored.load(restored.save());assertEquals(80,restored.attempts(DIM,LOG));
    }
    @Test void projectFailureBackoffPersistsAndIsIndependent(){
        var memory=new PresenceExperience();
        var project=PresenceAutonomy.Project.SHELTER;
        memory.projectFinished(DIM,project,1000,false);
        assertFalse(memory.projectReady(DIM,project,1001));
        assertTrue(memory.projectReady(DIM,PresenceAutonomy.Project.FARM,1001));
        var restored=new PresenceExperience();restored.load(memory.save());
        assertFalse(restored.projectReady(DIM,project,1599));
        assertTrue(restored.projectReady(DIM,project,1600));
        restored.projectFinished(DIM,project,1600,true);
        assertTrue(restored.projectReady(DIM,project,1900));
    }
    @Test void pendingIntentDoesNotTeachSuccessOnReload(){
        var memory=new PresenceExperience();
        memory.intend(new PresenceExperience.Intent(DIM,Objective.IRON_TOOLS,Goal.WOOD,LOG));
        var restored=new PresenceExperience();restored.load(memory.save());
        assertEquals(0,restored.attempts(DIM,LOG));
        assertNotNull(restored.pending(DIM));
    }
}
