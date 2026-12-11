package wasthatyou.darkness;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PursuitCadenceTest {
    @Test void sprintIncreasesStepRateAndWalkingRestoresIt(){
        var g=new PursuitCadence();
        int walk=0,run=0,rest=0;
        for(int i=0;i<210;i++)if(g.tick(0.03,false,0))walk++;
        assertFalse(g.running());
        for(int i=0;i<210;i++)if(g.tick(0.29,true,0))run++;
        assertTrue(g.running());
        for(int i=0;i<210;i++)if(g.tick(0,false,0))rest++;
        assertFalse(g.running());
        assertTrue(run>=walk*2.3);
        assertTrue(Math.abs(rest-walk)<=2);
        g.reset();assertFalse(g.running());
    }
    @Test void noFalseSprintFromTeleportOrStationarySprintFlag(){
        assertFalse(PursuitCadence.fast(4,true));
        assertFalse(PursuitCadence.fast(0,true));
        assertFalse(PursuitCadence.fast(Double.NaN,true));
        assertTrue(PursuitCadence.fast(0.18,true));
        assertTrue(PursuitCadence.fast(0.04,true));
        assertFalse(PursuitCadence.fast(0.04,false));
        assertFalse(PursuitCadence.fast(0.18,false));
    }
}
