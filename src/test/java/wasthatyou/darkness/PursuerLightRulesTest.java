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
 @Test void adaptationNeedsActualCrossing(){
   assertFalse(PursuerLightRules.adaptedTorchCrossing(7,9,9,true,true));
   assertFalse(PursuerLightRules.adaptedTorchCrossing(7,10,10,false,true));
   assertFalse(PursuerLightRules.adaptedTorchCrossing(7,10,10,true,false));
   assertTrue(PursuerLightRules.adaptedTorchCrossing(7,10,10,true,true));
 }
}
