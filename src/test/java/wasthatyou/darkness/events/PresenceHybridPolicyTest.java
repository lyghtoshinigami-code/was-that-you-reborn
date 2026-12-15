package wasthatyou.darkness.events;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PresenceHybridPolicyTest {
    @Test void unrelatedWorkIsNotPunished(){
        var p=new PresenceHybridPolicy();p.externalResult("route:WOOD",10,false,false);
        assertFalse(p.available("route:WOOD",89));
        assertTrue(p.available("IRON_PICK",10));
        assertTrue(p.available("route:WOOD",90));
    }
    @Test void nativeFailureCanRequestHelpAndSuccessResetsIt(){
        var p=new PresenceHybridPolicy();p.nativeResult("ORE",false);assertEquals(1,p.nativeFailures("ORE"));
        p.externalResult("ORE",100,true,false);assertEquals(0,p.nativeFailures("ORE"));assertTrue(p.available("ORE",120));
    }
    @Test void emergencyHandoffDoesNotCountAsAFailedExecutor(){
        var p=new PresenceHybridPolicy();p.externalResult("ORE",10,false,true);
        assertTrue(p.available("ORE",70));p.externalResult("ORE",70,false,false);
        assertTrue(p.available("ORE",150));
    }
    @Test void repeatedFailureBacksOffButDoesNotDisable(){
        var p=new PresenceHybridPolicy();p.externalResult("ORE",0,false,false);
        p.externalResult("ORE",80,false,false);
        assertFalse(p.available("ORE",399));assertTrue(p.available("ORE",400));
    }
}
