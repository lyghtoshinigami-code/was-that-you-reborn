package wasthatyou.darkness;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class TerrorCuesTest {
    @Test void attenuationIsGradualAndBounded(){
        assertEquals(1,TerrorCues.worldGain(0),1e-6);
        assertEquals(0.01,TerrorCues.worldGain(800),1e-6);
        for(int t=1;t<=800;t++)assertTrue(TerrorCues.worldGain(t)<TerrorCues.worldGain(t-1));
        assertTrue(TerrorCues.worldGain(700)<0.04);
        assertEquals(0,TerrorCues.tremor(0),1e-6);
        assertTrue(TerrorCues.tremor(700)>TerrorCues.tremor(200));
        for(int t=0;t<=800;t++)assertTrue(Math.abs(TerrorCues.sway(t))<=1.000001);
    }
    @Test void layersAndHeartBuildThenStopForHush(){
        assertEquals(0,TerrorCues.tensionGain(129));
        assertTrue(TerrorCues.tensionGain(130)>0);
        assertTrue(TerrorCues.tensionGain(789)>TerrorCues.tensionGain(400));
        assertEquals(0,TerrorCues.overtoneGain(0));
        assertTrue(TerrorCues.overtoneGain(789)>TerrorCues.overtoneGain(1));
        assertEquals(0,TerrorCues.tensionGain(790));
        assertEquals(0,TerrorCues.overtoneGain(790));
        assertFalse(TerrorCues.heartbeat(99));
        assertTrue(TerrorCues.heartbeat(100));
        assertTrue(TerrorCues.heartbeat(789));
        assertFalse(TerrorCues.heartbeat(790));
        assertTrue(TerrorCues.finalHush(790));
        assertFalse(TerrorCues.finalHush(800));
        assertEquals(30,TerrorCues.heartbeatInterval(100));
        assertEquals(9,TerrorCues.heartbeatInterval(790));
        for(int t=101;t<=790;t++)assertTrue(TerrorCues.heartbeatInterval(t)<=TerrorCues.heartbeatInterval(t-1));
    }
    @Test void repulsionFadeReachesSilence(){
        assertEquals(73,TerrorCues.REPEL_FADE_TICKS);
        assertEquals(1.0,TerrorCues.fadeGain(73,73),1e-9);
        assertEquals(0.0,TerrorCues.fadeGain(0,73),1e-9);
        for(int i=1;i<=73;i++)assertTrue(TerrorCues.fadeGain(i,73)>TerrorCues.fadeGain(i-1,73));
    }
    @Test void climaxIsLateAndBounded(){
        assertEquals(0.0,TerrorCues.climax(599),1e-9);
        assertEquals(0.0,TerrorCues.climax(600),1e-9);
        assertTrue(TerrorCues.climax(700)>0);
        assertEquals(1.0,TerrorCues.climax(790),1e-9);
        assertEquals(0.5f,TerrorCues.foregroundGain(0.5f,599),1e-6f);
        assertTrue(TerrorCues.foregroundGain(0.5f,789)>0.6f);
        assertTrue(TerrorCues.foregroundGain(0.70f,789)<=0.72f);
        assertEquals(0.0,TerrorCues.overtoneGain(790),1e-9);
    }
    @Test void delayedPresence(){
        for(long seed=0;seed<1000;seed++){
            int start=TerrorCues.manifestationTick(seed);
            assertTrue(start>=80 && start<=130);
            assertFalse(TerrorCues.presenceAllowed(start-1,start));
            assertTrue(TerrorCues.presenceAllowed(start,start));
            assertFalse(TerrorCues.presenceAllowed(TerrorCues.HUSH_TICK,start));
        }
        assertTrue(TerrorCues.overtoneGain(1)>=0.34);
    }
    @Test void allRandomCuesPrecedeFinalHush(){
        for(int seed=0;seed<200;seed++){
            var s=TerrorCues.schedule(seed);
            int late=TerrorCues.lateCue(seed);
            assertTrue(s.first()>=100 && s.first()<=180);
            assertTrue(s.second()>s.first() && s.third()>s.second());
            assertTrue(s.third()<late && late<TerrorCues.HUSH_TICK);
        }
    }
}
