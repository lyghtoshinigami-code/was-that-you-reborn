package wasthatyou.darkness;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AtmosphereRulesTest {
    @Test void daylightRemainsClearAndNightBuildsGradually(){
        assertEquals(0,AtmosphereRules.density(6000,15,0,0));
        double dusk=AtmosphereRules.density(12500,15,0,0);
        double night=AtmosphereRules.density(16000,15,0,0);
        assertTrue(dusk>0 && night>dusk);
        assertEquals(0,AtmosphereRules.night(24000));
        assertTrue(AtmosphereRules.density(16000,0,14,0)<AtmosphereRules.density(16000,0,0,0));
    }
    @Test void exposureAddsFogWithoutIncreasingVanillaVisibility(){
        double base=AtmosphereRules.density(6000,0,0,0);
        double late=AtmosphereRules.density(6000,0,0,599);
        assertTrue(late>base);
        var clear=AtmosphereRules.fog(90,128,0,1);
        assertEquals(new AtmosphereRules.FogRange(90,128),clear);
        var dense=AtmosphereRules.fog(90,128,late,1);
        assertTrue(dense.end()<128 && dense.start()<dense.end());
        assertEquals(clear,AtmosphereRules.fog(90,128,late,0));
        assertTrue(AtmosphereRules.fog(90,128,late,0.65).end()>dense.end());
        assertEquals(new AtmosphereRules.FogRange(0,5),AtmosphereRules.fog(0,5,1,1));
    }
    @Test void warningsAreBoundedAndReducedModeIsGentle(){
        assertEquals(0,AtmosphereRules.warning(0,false));
        assertTrue(AtmosphereRules.warning(200,false)>0);
        assertTrue(AtmosphereRules.warning(599,false)>AtmosphereRules.warning(400,false));
        for(int i=0;i<=600;i++){
            assertTrue(AtmosphereRules.warning(i,false)<=1);
            assertTrue(AtmosphereRules.warning(i,true)<=0.35);
        }
    }
}
