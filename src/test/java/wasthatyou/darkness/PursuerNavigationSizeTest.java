package wasthatyou.darkness;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import wasthatyou.darkness.events.PursuerNavigationSize;
class PursuerNavigationSizeTest {
    @Test void v10UsesTwoByFiveNativeCells(){
        assertEquals(2,PursuerNavigationSize.cells(PursuerNavigationSize.WIDTH));
        assertEquals(5,PursuerNavigationSize.cells(PursuerNavigationSize.HEIGHT));
        assertEquals(1.0,PursuerNavigationSize.nodeOffset(PursuerNavigationSize.WIDTH),0.00001);
    }
    @Test void broadBodyMustReachCenterBeforeTurning(){
        assertTrue(PursuerNavigationSize.arrived(0.3,0.5,0.3));
        assertFalse(PursuerNavigationSize.arrived(0.9,0,0));
        assertFalse(PursuerNavigationSize.arrived(0,1,0));
    }
}
