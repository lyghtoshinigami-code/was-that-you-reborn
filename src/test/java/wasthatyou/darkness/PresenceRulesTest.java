package wasthatyou.darkness;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import wasthatyou.darkness.events.PresenceRules;
class PresenceRulesTest {
 @Test void progression(){
  assertFalse(PresenceRules.unlocked(PresenceRules.Mode.PERIPHERAL,1));
  assertTrue(PresenceRules.unlocked(PresenceRules.Mode.PERIPHERAL,2));
  assertFalse(PresenceRules.unlocked(PresenceRules.Mode.WATCHER,2));
  assertTrue(PresenceRules.unlocked(PresenceRules.Mode.PASSING,3));
  assertFalse(PresenceRules.mayLearn(3));assertTrue(PresenceRules.mayLearn(4));
 }
 @Test void sightAndVariety(){
  assertTrue(PresenceRules.peripheral(0.4));assertFalse(PresenceRules.peripheral(0.95));
  assertTrue(PresenceRules.direct(0.95));assertFalse(PresenceRules.direct(0.4));
  for(int p=0;p<3;p++)for(int i=0;i<3;i++)assertNotEquals(p,PresenceRules.nextIndex(p,i,3));
 }
}
