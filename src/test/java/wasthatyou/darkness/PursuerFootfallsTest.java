package wasthatyou.darkness;

import java.util.List;
import org.junit.jupiter.api.Test;
import wasthatyou.darkness.events.PursuerFootfalls;
import static org.junit.jupiter.api.Assertions.*;

class PursuerFootfallsTest {
    private final PursuerFootfalls clock=new PursuerFootfalls();
    private boolean sample(double tick){
        return clock.sample("walk",tick,16,List.of(3.5,11.5),8);
    }

    @Test void markersTakePrecedenceOverHalfCycle(){
        assertFalse(sample(0));
        assertFalse(sample(2));
        assertTrue(sample(4));
        assertFalse(sample(4));
        assertFalse(sample(8));
        assertTrue(sample(12));
        assertFalse(sample(15));
        assertFalse(sample(1));
        assertTrue(sample(4));
    }

    @Test void unmarkedGaitsCrossMidpointAndWrapWithoutReplayingOnChange(){
        for(int i=0;i<17;i++){
            assertEquals(i==8||i==16,clock.sample("walk",i%16,16,List.of(),8));
        }
        assertFalse(clock.sample("run",1,12,List.of(),6));
        assertFalse(clock.sample("run",4,12,List.of(),6));
        assertTrue(clock.sample("run",7,12,List.of(),6));
    }

    @Test void staleClockFallsBackWithoutBurst(){
        for(int i=1;i<=16;i++)assertEquals(i%8==0,sample(2));
        assertFalse(sample(12));
        assertFalse(sample(15));
        assertFalse(sample(1));
        assertTrue(sample(4));
    }

    @Test void noRendererUsesPhysicalInterval(){
        for(int i=1;i<=18;i++)assertEquals(i%9==0,clock.sample(null,0,0,List.of(),9));
        assertFalse(sample(12));
    }
}
