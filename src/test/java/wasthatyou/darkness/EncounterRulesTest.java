package wasthatyou.darkness;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import wasthatyou.darkness.events.EncounterRules;
import wasthatyou.darkness.events.BlackoutRegion;
class EncounterRulesTest{
 @Test void progression(){
  assertEquals(0,EncounterRules.available(71999,true,true,true));
  assertEquals(1,EncounterRules.available(72000,true,false,true));
  assertEquals(1,EncounterRules.available(168000,true,true,false));
  assertEquals(1,EncounterRules.available(168000,true,false,true));
  assertEquals(2,EncounterRules.available(168000,true,true,true));
  assertEquals(0,EncounterRules.available(168000,false,true,true));
 }
 @Test void boundsAndHearing(){
  var r=new BlackoutRegion(0,64,0,12,6);
  assertTrue(r.contains(12,70,-12));assertFalse(r.contains(13,64,0));assertFalse(r.contains(0,71,0));
  assertTrue(EncounterRules.audible(8,false,8));assertFalse(EncounterRules.audible(8.1,false,8));
  assertFalse(EncounterRules.audible(1,true,8));
  assertEquals(600,EncounterRules.DURATION);
 }
}
