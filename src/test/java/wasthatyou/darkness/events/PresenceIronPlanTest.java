package wasthatyou.darkness.events;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class PresenceIronPlanTest {
    @Test void progression(){
        assertEquals(PresenceIronPlan.Task.IRON,PresenceIronPlan.choose(new PresenceIronPlan.Supply(0,0,0,0,8,0,0,0,3,true,false,false,false,false,false,false,false,false)));
        assertEquals(PresenceIronPlan.Task.FURNACE,PresenceIronPlan.choose(new PresenceIronPlan.Supply(8,8,4,0,1,0,0,0,3,true,false,false,false,true,false,false,false,false)));
        assertEquals(PresenceIronPlan.Task.CRAFT,PresenceIronPlan.choose(new PresenceIronPlan.Supply(8,8,4,0,1,2,0,0,3,true,false,false,false,false,false,false,false,false)));
        assertEquals(PresenceIronPlan.Task.SMELT,PresenceIronPlan.choose(new PresenceIronPlan.Supply(8,8,4,0,8,2,3,0,3,true,false,false,true,false,false,false,false,false)));
        assertEquals(PresenceIronPlan.Task.STONE,PresenceIronPlan.choose(new PresenceIronPlan.Supply(8,8,4,0,1,0,0,0,3,true,false,false,false,false,false,false,false,false)));
    }
}
