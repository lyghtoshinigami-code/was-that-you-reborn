package wasthatyou.darkness;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import wasthatyou.darkness.events.PursuerLightRules;
import wasthatyou.darkness.events.PursuerHuntRules;
class PursuerHuntPressureTest {
    @Test void ordinaryHuntCrossesTorchlightButNotHardRepel(){
        int safe=PursuerLightRules.huntTolerance(7,12,false);
        assertEquals(11,safe);
        assertTrue(PursuerLightRules.canMove(0,10,safe,12));
        assertTrue(PursuerLightRules.canAttack(10,10,safe));
        assertFalse(PursuerLightRules.canMove(11,12,safe,12));
        assertTrue(PursuerLightRules.directlyRepelled(12,12));
        assertEquals(7,PursuerLightRules.huntTolerance(7,12,true));
    }
    @Test void v9StepHeight(){assertEquals(1.0,PursuerHuntRules.V9_STEP_HEIGHT);}
}
