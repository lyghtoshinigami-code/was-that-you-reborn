package wasthatyou.darkness;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import wasthatyou.darkness.events.PursuerHuntRules;
class PursuerHuntRulesTest {
 @Test void yawDirection(){
    float center=PursuerHuntRules.modelYaw(0,1);
    assertTrue(PursuerHuntRules.modelYaw(90,1)<center);
    assertTrue(PursuerHuntRules.modelYaw(-90,1)>center);
    assertEquals(center,PursuerHuntRules.modelYaw(90,0));
 }
 @Test void lightAndAttack(){
    assertTrue(PursuerHuntRules.repel(12,0,10,12));
    assertTrue(PursuerHuntRules.repel(3,12,3.2,12));
    assertFalse(PursuerHuntRules.repel(3,12,3.21,12));
    assertFalse(PursuerHuntRules.repel(11,11,1,12));
    assertTrue(PursuerHuntRules.avoidPatrol(9,12));
    assertFalse(PursuerHuntRules.avoidPatrol(8,12));
    assertTrue(PursuerHuntRules.attack(2,0,true));
    assertFalse(PursuerHuntRules.attack(2,0,false));
    assertFalse(PursuerHuntRules.attack(2,2,true));
 }
}
