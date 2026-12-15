package wasthatyou.darkness.events;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PresenceProgressGuardTest {
    @Test void runningInPlaceIsRecovered(){
        var guard=new PresenceProgressGuard();guard.reset(0);
        assertEquals(PresenceProgressGuard.Decision.WAIT,guard.sample(5,false,true,false));
        assertEquals(PresenceProgressGuard.Decision.WAIT,guard.sample(90,false,true,false));
        assertEquals(PresenceProgressGuard.Decision.RECOVER,guard.sample(95,false,true,false));
    }
    @Test void actualProgressResetsTimeout(){
        var guard=new PresenceProgressGuard();guard.reset(0);
        guard.sample(5,false,true,false);
        assertEquals(PresenceProgressGuard.Decision.WAIT,guard.sample(90,true,true,false));
        assertEquals(0,guard.idleTicks());
        assertEquals(PresenceProgressGuard.Decision.WAIT,guard.sample(170,false,true,false));
    }
    @Test void slowWorkHasBoundedGrace(){
        var guard=new PresenceProgressGuard();guard.reset(0);
        assertEquals(PresenceProgressGuard.Decision.WAIT,guard.sample(240,false,false,true));
        assertEquals(PresenceProgressGuard.Decision.RECOVER,guard.sample(600,false,false,true));
    }
    @Test void stationaryTaskCannotWaitForever(){
        var guard=new PresenceProgressGuard();guard.reset(0);
        assertEquals(PresenceProgressGuard.Decision.RECOVER,guard.sample(240,false,false,false));
    }
}
