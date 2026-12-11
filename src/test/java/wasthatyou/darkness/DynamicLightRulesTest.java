package wasthatyou.darkness;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class DynamicLightRulesTest {
 @Test void droppedSourcesAreWeaker(){
  assertEquals(7,DynamicLightRules.droppedEmission(10));
  assertEquals(10,DynamicLightRules.droppedEmission(13));
  assertEquals(2,DynamicLightRules.droppedEmission(5));
  assertEquals(0,DynamicLightRules.droppedEmission(3));
  assertEquals(0,DynamicLightRules.droppedEmission(1));
  assertEquals(12,DynamicLightRules.droppedEmission(15));
  assertEquals(4,DynamicLightRules.droppedEmission(7));
  assertEquals(0,DynamicLightRules.droppedEmission(2));
  assertEquals(0,DynamicLightRules.droppedEmission(0));
  assertEquals(5,DynamicLightRules.contribution(7,2,true,false));
  assertEquals(0,DynamicLightRules.contribution(7,2,true,true));
 }
 @Test void carriedLightRespectsDistanceAndMasks(){
  assertEquals(10,DynamicLightRules.contribution(10,0,true,false));
  assertEquals(8,DynamicLightRules.contribution(10,2.2,true,false));
  assertEquals(12,DynamicLightRules.contribution(15,3,true,false));
  assertEquals(0,DynamicLightRules.contribution(15,1,false,false));
  assertEquals(0,DynamicLightRules.contribution(15,1,true,true));
  assertEquals(0,DynamicLightRules.contribution(10,10,true,false));
 }
}
