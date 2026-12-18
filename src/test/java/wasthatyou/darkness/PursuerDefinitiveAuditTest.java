package wasthatyou.darkness;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import wasthatyou.darkness.events.PursuerRoutePolicy;
import static wasthatyou.darkness.events.PursuerRoutePolicy.RouteFault.*;
class PursuerDefinitiveAuditTest {
    @Test void committedRouteIsNotAbandonedForSmallTargetMotion(){
        assertTrue(PursuerRoutePolicy.keepCommittedRoute(true,true,0,9));
        assertFalse(PursuerRoutePolicy.keepCommittedRoute(true,false,0,9));
        assertFalse(PursuerRoutePolicy.keepCommittedRoute(false,true,0,9));
        assertFalse(PursuerRoutePolicy.keepCommittedRoute(true,true,30,9));
        assertFalse(PursuerRoutePolicy.keepCommittedRoute(true,true,0,16.01));
    }
    @Test void lightAndScriptedInterruptionsDoNotPoisonSpatialMemory(){
        assertTrue(PursuerRoutePolicy.learnObstacle(TERRAIN,true));
        assertFalse(PursuerRoutePolicy.learnObstacle(TERRAIN,false));
        assertFalse(PursuerRoutePolicy.learnObstacle(CONSTRAINT,true));
        assertFalse(PursuerRoutePolicy.learnObstacle(NONE,true));
    }
}
