package wasthatyou.darkness.events;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class PresenceProgressWatchTest {
    @Test void stationaryRouteTriggersRecovery(){
        var w=new PresenceProgressWatch();
        assertFalse(w.stalled(0,"MINE","a",0,0,0,5,0,120,false));
        assertFalse(w.stalled(119,"MINE","a",0,0,0,5,0,120,false));
        assertTrue(w.stalled(120,"MINE","a",0,0,0,5,0,120,false));
        assertEquals(1,w.repairs());
    }
    @Test void miningProgressAndIntentionalRestAreNotStalls(){
        var w=new PresenceProgressWatch();
        for(int t=0;t<600;t+=20)assertFalse(w.stalled(t,"MINE","a",0,0,0,2,t,120,false));
        assertFalse(w.stalled(900,"REST","",0,0,0,0,0,120,true));
        assertFalse(w.stalled(1800,"REST","",0,0,0,0,0,120,true));
    }
    @Test void oscillationWithoutApproachTriggersRecovery(){
        var w=new PresenceProgressWatch();
        for(int t=0;t<240;t+=20)assertFalse(w.stalled(t,"EXPLORE","a",(t/20)%2,0,0,10,0,120,false));
        assertTrue(w.stalled(240,"EXPLORE","a",0,0,0,10,0,120,false));
    }
}
