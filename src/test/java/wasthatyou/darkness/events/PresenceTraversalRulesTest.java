package wasthatyou.darkness.events;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class PresenceTraversalRulesTest {
    @Test void boundedRisk(){
        assertEquals(3,PresenceTraversalRules.estimatedFallDamage(6));
        assertTrue(PresenceTraversalRules.acceptDrop(6,false,20));
        assertFalse(PresenceTraversalRules.acceptDrop(12,false,20));
        assertFalse(PresenceTraversalRules.acceptDrop(6,false,5));
        assertTrue(PresenceTraversalRules.acceptDrop(16,true,10));
        assertFalse(PresenceTraversalRules.acceptDrop(21,true,20));
        assertTrue(PresenceTraversalRules.acceptGap(2.5,0));
        assertFalse(PresenceTraversalRules.acceptGap(4,0));
        assertTrue(PresenceTraversalRules.acceptTower(5,5));
        assertFalse(PresenceTraversalRules.acceptTower(5,4));
    }
}
