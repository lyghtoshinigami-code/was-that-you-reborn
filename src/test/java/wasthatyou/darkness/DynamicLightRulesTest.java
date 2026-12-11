package wasthatyou.darkness;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class DynamicLightRulesTest {
 @Test void carriedLightRespectsDistanceAndMasks(){
  assertEquals(10,DynamicLightRules.contribution(10,0,true,false));
  assertEquals(8,DynamicLightRules.contribution(10,2.2,true,false));
  assertEquals(12,DynamicLightRules.contribution(15,3,true,false));
  assertEquals(0,DynamicLightRules.contribution(15,1,false,false));
  assertEquals(0,DynamicLightRules.contribution(15,1,true,true));
  assertEquals(0,DynamicLightRules.contribution(10,10,true,false));
 }
}
