package wasthatyou.darkness;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import wasthatyou.darkness.events.PursuerPerception;
import wasthatyou.darkness.events.PursuerAttention;
class PursuerPerceptionTest {
    @Test void soundOnlyNeverConfirmsSight(){
        assertFalse(PursuerPerception.confirmVisual(true,true,true,true));
        assertFalse(PursuerPerception.confirmVisual(false,true,true,false));
        assertTrue(PursuerPerception.confirmVisual(false,true,true,true));
    }
    @Test void eyesFollowConfirmation(){
        assertEquals(0f,PursuerPerception.eyeIntensity(false,true,false,false,0,0));
        assertTrue(PursuerPerception.eyeIntensity(false,true,false,false,6,0)>0);
        assertEquals(1f,PursuerPerception.eyeIntensity(false,true,false,false,13,0));
        assertEquals(0f,PursuerPerception.eyeIntensity(true,true,false,false,-1,0));
        assertEquals(0f,PursuerPerception.eyeIntensity(false,false,false,false,-1,0));
        assertEquals(0f,PursuerPerception.eyeIntensity(false,true,true,false,-1,0));
        assertEquals(0f,PursuerPerception.eyeIntensity(false,true,false,true,-1,0));
    }
    @Test void visualConfirmationStartsNewReaction(){
        var a=new PursuerAttention();a.hear(20);for(int i=0;i<20;i++)a.tick();
        assertEquals(PursuerAttention.Phase.PURSUE,a.phase());
        a.confirmVisual();assertEquals(0,a.targetAge());
        assertEquals(PursuerAttention.Phase.TARGET,a.phase());
    }
}
