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
    @Test void independentVisionAndHearing(){
        assertTrue(PursuerPerception.canAcquire(false,true,625,true,0.20));
        assertFalse(PursuerPerception.canAcquire(false,true,625.01,true,1));
        assertFalse(PursuerPerception.canAcquire(false,true,25,true,-1));
        assertFalse(PursuerPerception.canAcquire(false,true,25,false,1));
        assertFalse(PursuerPerception.canAcquire(true,true,25,true,1));
        assertFalse(PursuerPerception.canAcquire(false,false,25,true,1));
        assertTrue(PursuerPerception.canTrack(false,true,25,true));
        assertFalse(PursuerPerception.canTrack(false,true,25,false));
        assertTrue(PursuerPerception.canTrack(false,true,625,true));
        assertFalse(PursuerPerception.canTrack(false,true,625.01,true));
        assertTrue(PursuerPerception.canHear(true,true,30,30));
        assertFalse(PursuerPerception.canHear(true,true,30.01,30));
        assertTrue(PursuerPerception.canHear(true,true,40,40));
        assertFalse(PursuerPerception.canHear(true,true,40.01,40));
        assertTrue(PursuerPerception.canHear(true,true,50,50));
        assertFalse(PursuerPerception.canHear(true,true,50.01,50));
        assertFalse(PursuerPerception.canHear(false,true,1,40));
        assertFalse(PursuerPerception.canHear(true,false,1,40));
        assertFalse(PursuerPerception.canTrack(false,true,Double.NaN,true));
    }
    @Test void walkingFallbackOnlyUsesActualMovement(){
        assertTrue(PursuerPerception.walkingSample(true,false,true,0.25));
        assertFalse(PursuerPerception.walkingSample(true,false,true,0));
        assertFalse(PursuerPerception.walkingSample(true,true,true,0.25));
        assertFalse(PursuerPerception.walkingSample(true,false,false,0.25));
        assertFalse(PursuerPerception.walkingSample(false,false,true,0.25));
        assertFalse(PursuerPerception.walkingSample(true,false,true,25));
        assertFalse(PursuerPerception.walkingSample(true,false,true,Double.NaN));
    }
    @Test void ordinaryReactionIsPromptAndDoesNotRestart(){
        var a=new PursuerAttention();
        assertTrue(a.hearNormal());
        for(int i=0;i<PursuerAttention.NORMAL_SOUND_REACTION-1;i++){assertFalse(a.hearNormal());a.tick();}
        assertEquals(PursuerAttention.Phase.TARGET,a.phase());
        a.tick();assertEquals(PursuerAttention.Phase.PURSUE,a.phase());
        a.confirmVisualNormal();
        for(int i=0;i<PursuerAttention.NORMAL_VISUAL_REACTION;i++)a.tick();
        assertEquals(PursuerAttention.Phase.PURSUE,a.phase());
        assertTrue(PursuerPerception.walkingSample(true,false,true,0.01));
        assertTrue(PursuerPerception.canAcquire(false,true,100,true,-0.2));
        assertFalse(PursuerPerception.canAcquire(false,true,100,true,-1));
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
