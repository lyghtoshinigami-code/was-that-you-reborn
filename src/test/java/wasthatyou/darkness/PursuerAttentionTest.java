package wasthatyou.darkness;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import wasthatyou.darkness.events.PursuerAttention;
import static wasthatyou.darkness.events.PursuerAttention.Phase.*;
class PursuerAttentionTest {
 @Test void reactionAndMemory(){
  for(int delay=20;delay<=40;delay++){
   var a=new PursuerAttention();
   assertEquals(PATROL,a.phase());assertTrue(a.hear(delay));assertEquals(TARGET,a.phase());
   for(int tick=0;tick<delay;tick++){
    assertEquals(TARGET,a.phase());assertEquals(tick,a.targetAge());
    assertFalse(a.hear(40));a.tick();
   }
   assertEquals(PURSUE,a.phase());assertEquals(-1,a.targetAge());
   assertFalse(a.hear(20));
   for(int i=0;i<99;i++){a.tick();assertEquals(PURSUE,a.phase());}
   a.tick();assertEquals(PATROL,a.phase());assertTrue(a.hear(20));
  }
 }
}
