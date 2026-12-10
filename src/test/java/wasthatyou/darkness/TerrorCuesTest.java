package wasthatyou.darkness;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class TerrorCuesTest {
    @Test void attenuationIsGradualAndBounded(){
        assertEquals(1,TerrorCues.worldGain(0),1e-6);
        assertEquals(0.04,TerrorCues.worldGain(1000),1e-6);
        assertTrue(TerrorCues.worldGain(400)>TerrorCues.worldGain(800));
        assertEquals(0,TerrorCues.tremor(0),1e-6);
        assertTrue(TerrorCues.tremor(900)>TerrorCues.tremor(200));
        for(int t=0;t<=1200;t++)assertTrue(Math.abs(TerrorCues.sway(t))<=1.000001);
    }
    @Test void heartbeatAndStrangeSoundsHaveSeparateTiming(){
        assertFalse(TerrorCues.heartbeat(479));
        assertTrue(TerrorCues.heartbeat(480));
        assertTrue(TerrorCues.heartbeat(1199));
        assertFalse(TerrorCues.heartbeat(1200));
        assertTrue(TerrorCues.heartbeatInterval(1199)<TerrorCues.heartbeatInterval(480));
        for(int seed=0;seed<200;seed++){
            var s=TerrorCues.schedule(seed);
            assertTrue(s.first()>=150 && s.first()<=270);
            assertTrue(s.second()>s.first() && s.third()>s.second() && s.third()<900);
        }
    }
}
