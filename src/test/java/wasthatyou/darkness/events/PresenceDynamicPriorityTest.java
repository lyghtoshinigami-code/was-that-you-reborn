package wasthatyou.darkness.events;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static wasthatyou.darkness.events.PresencePlayerBrain.Goal;
class PresenceDynamicPriorityTest {
    @Test void absentCandidatesCannotBeRaised(){
        var p=new PresenceDynamicPriority();p.begin(0);
        p.offer(Goal.EXPLORE,20,"base");p.add(Goal.MINE,100,"unavailable");
        assertEquals(Goal.EXPLORE,p.rank(Goal.NONE,g->1));
    }
    @Test void evidenceReplacesRatherThanAccumulates(){
        var p=new PresenceDynamicPriority();
        for(int i=0;i<3;i++){
            p.begin(i);p.offer(Goal.MINE,40,"base");p.add(Goal.MINE,35,"cave");p.rank(Goal.NONE,g->1);
            assertEquals(75,p.score(Goal.MINE),.1);
        }
    }
    @Test void commitmentAndMargin(){
        var p=new PresenceDynamicPriority();p.started(Goal.EXPLORE,0);p.begin(20);
        p.offer(Goal.EXPLORE,20,"base");p.offer(Goal.MINE,100,"iron");p.rank(Goal.EXPLORE,g->1);
        assertFalse(p.shouldSwitch(Goal.EXPLORE,Goal.MINE,20,true));
        assertFalse(p.shouldSwitch(Goal.EXPLORE,Goal.MINE,100,false));
        assertTrue(p.shouldSwitch(Goal.EXPLORE,Goal.MINE,100,true));
        p.switched(Goal.EXPLORE,Goal.MINE,100);
        assertFalse(p.shouldSwitch(Goal.EXPLORE,Goal.MINE,120,true));
    }
    @Test void failureDecaysAndUrgencyIsBounded(){
        var p=new PresenceDynamicPriority();p.finished(Goal.MINE,0,false);
        p.begin(0);p.offer(Goal.MINE,40,"base");p.rank(Goal.NONE,g->1);
        assertEquals(34,p.score(Goal.MINE),.01);
        p.begin(5000);p.offer(Goal.MINE,40,"base");p.rank(Goal.NONE,g->1);
        assertEquals(58,p.score(Goal.MINE),.01);
    }
}
