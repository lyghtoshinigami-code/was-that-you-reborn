package wasthatyou.darkness;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import wasthatyou.darkness.events.PursuerLightRules;
class PursuerLightRulesTest{
 @Test void daysAndBoundary(){
   int[] expected={7,8,9,9,10,10};
   for(int i=0;i<expected.length;i++)assertEquals(expected[i],PursuerLightRules.tolerance(i+1));
   assertFalse(PursuerLightRules.passable(10,9));
   assertTrue(PursuerLightRules.passable(10,10));
   assertFalse(PursuerLightRules.passable(12,10));
   assertFalse(PursuerLightRules.directlyRepelled(11,12));
   assertTrue(PursuerLightRules.directlyRepelled(12,12));
 }
 @Test void movementCannotEnterForbiddenLight(){
   for(int day=1;day<=4;day++){
     int safe=PursuerLightRules.tolerance(day);
     assertFalse(PursuerLightRules.canMove(safe,10,safe,12));
     assertFalse(PursuerLightRules.canAttack(0,10,safe));
   }
   assertTrue(PursuerLightRules.canMove(9,10,10,12));
   assertTrue(PursuerLightRules.canAttack(10,10,10));
   assertFalse(PursuerLightRules.canMove(10,12,10,12));
   assertTrue(PursuerLightRules.canMove(10,9,7,12));
   assertFalse(PursuerLightRules.canMove(9,10,7,12));
   assertFalse(PursuerLightRules.canAttack(8,0,7));
 }
 @Test void pursuitReleaseDoesNotRequireVisionOrWaitingTimer(){
   assertTrue(PursuerLightRules.canResumeHunt(true,1,0,7));
   assertTrue(PursuerLightRules.canResumeHunt(true,7,7,7));
   assertFalse(PursuerLightRules.canResumeHunt(false,0,0,7));
   assertFalse(PursuerLightRules.canResumeHunt(true,8,0,7));
   assertFalse(PursuerLightRules.canResumeHunt(true,1,10,7));
   assertTrue(PursuerLightRules.canResumeHunt(true,1,10,10));
 }
 @Test void corneredExitRequiresLavaOrRepeatedUnsafeEscapeFailure(){
   assertTrue(PursuerLightRules.cornered(true,0,7,0));
   assertFalse(PursuerLightRules.cornered(false,7,7,2));
   assertFalse(PursuerLightRules.cornered(false,8,7,0));
   assertFalse(PursuerLightRules.cornered(false,8,7,1));
   assertTrue(PursuerLightRules.cornered(false,8,7,2));
   assertFalse(PursuerLightRules.cornered(false,9,9,10));
 }
 @Test void dimMovingEdge(){
   assertTrue(PursuerLightRules.edgeRank(1,7)<PursuerLightRules.edgeRank(3,7));
   assertTrue(PursuerLightRules.edgeRank(7,7)<PursuerLightRules.edgeRank(0,7));
   assertEquals(Integer.MAX_VALUE,PursuerLightRules.edgeRank(8,7));
   assertFalse(PursuerLightRules.edgeInvaded(2,2,7));
   assertFalse(PursuerLightRules.edgeInvaded(2,3,7));
   assertTrue(PursuerLightRules.edgeInvaded(2,4,7));
   assertTrue(PursuerLightRules.edgeInvaded(7,8,7));
   assertFalse(PursuerLightRules.edgeInvaded(10,10,10));
 }
 @Test void adaptationNeedsActualCrossing(){
   assertFalse(PursuerLightRules.adaptedTorchCrossing(7,9,9,true,true));
   assertFalse(PursuerLightRules.adaptedTorchCrossing(7,10,10,false,true));
   assertFalse(PursuerLightRules.adaptedTorchCrossing(7,10,10,true,false));
   assertTrue(PursuerLightRules.adaptedTorchCrossing(7,10,10,true,true));
 }
}
