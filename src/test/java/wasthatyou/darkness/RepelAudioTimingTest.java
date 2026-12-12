package wasthatyou.darkness;
import org.junit.jupiter.api.Test;
import wasthatyou.darkness.events.PursuerPresentation;
import wasthatyou.darkness.events.PursuerDissolveMask;
import static org.junit.jupiter.api.Assertions.*;
class RepelAudioTimingTest {
 @Test void authoredTiming(){
  assertEquals(48,PursuerPresentation.RECOIL_TICKS);
  assertEquals(73,PursuerPresentation.END_TICK);
  assertEquals(0,PursuerDissolveMask.stage(48));
  assertTrue(PursuerDissolveMask.stage(49)>0);
  assertEquals(PursuerDissolveMask.STAGES,PursuerDissolveMask.stage(73));
  assertTrue(PursuerPresentation.recoilAudioDue(0,true));
  assertTrue(PursuerPresentation.recoilAudioDue(0,false));
  assertTrue(PursuerPresentation.recoilAudioDue(2,false));
  assertTrue(PursuerPresentation.recoilAudioDue(5,true));
  assertTrue(PursuerPresentation.recoilAudioDue(47,false));
  assertFalse(PursuerPresentation.recoilAudioDue(48,true));
 }
}
