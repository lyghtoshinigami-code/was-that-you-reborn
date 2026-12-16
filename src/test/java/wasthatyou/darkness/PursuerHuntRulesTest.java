package wasthatyou.darkness;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import wasthatyou.darkness.events.PursuerHuntRules;
class PursuerHuntRulesTest {
    @Test void uprightListeningDoublesHearingOnlyWhileRaised(){
        assertEquals(1.0,PursuerHuntRules.hearingMultiplier(false),0.0001);
        assertEquals(100.0,PursuerHuntRules.ACTION_HEARING*PursuerHuntRules.hearingMultiplier(true),0.0001);
    }

 @Test void yawDirection(){
    float center=PursuerHuntRules.modelYaw(0,1);
    assertTrue(PursuerHuntRules.modelYaw(90,1)<center);
    assertTrue(PursuerHuntRules.modelYaw(-90,1)>center);
    assertEquals(center,PursuerHuntRules.modelYaw(90,0));
 }
 @Test void v9StrideTargets(){
    assertEquals(0.175,PursuerHuntRules.v9Step(false),0.000001);
    assertEquals(0.425,PursuerHuntRules.v9Step(true),0.000001);
    assertEquals(0.75,PursuerHuntRules.PATROL_SPEED);
    assertEquals(2.05,PursuerHuntRules.RUN_SPEED);
 }
 @Test void sensoryRanges(){
    assertEquals(25.0,PursuerHuntRules.SIGHT_RANGE);
    assertEquals(50,PursuerHuntRules.hearingRange(true,false));
    assertEquals(50,PursuerHuntRules.hearingRange(true,true));
    assertEquals(50,PursuerHuntRules.hearingRange(false,false));
    assertTrue(PursuerHuntRules.ROAM_RADIUS>PursuerHuntRules.ACTION_HEARING);
    assertTrue(PursuerHuntRules.ROAM_HEIGHT>PursuerHuntRules.ACTION_HEARING);
 }
 @Test void lightAndAttack(){
    assertTrue(PursuerHuntRules.repel(12,0,10,12));
    assertFalse(PursuerHuntRules.repel(3,12,3.2,12));
    assertFalse(PursuerHuntRules.repel(3,12,3.21,12));
    assertFalse(PursuerHuntRules.repel(11,11,1,12));
    assertTrue(PursuerHuntRules.avoidPatrol(10,9));
    assertFalse(PursuerHuntRules.avoidPatrol(9,9));
    assertTrue(PursuerHuntRules.attack(2,0,true));
    assertFalse(PursuerHuntRules.attack(2,0,false));
    assertFalse(PursuerHuntRules.attack(2,2,true));
 }
}
