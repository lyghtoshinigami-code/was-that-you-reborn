package wasthatyou.darkness.events;
import org.junit.jupiter.api.Test;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;
class PresenceAngerTest {
    @Test void repeatedHitsFromSamePlayerTriggerShortResponse(){
        var anger=new PresenceAnger();var a=UUID.randomUUID();var b=UUID.randomUUID();
        anger.damaged(a,10);anger.damaged(a,30);assertNull(anger.target(30));
        anger.damaged(b,40);assertNull(anger.target(40));
        anger.damaged(b,60);anger.damaged(b,80);assertEquals(b,anger.target(80));
        assertNull(anger.target(200));assertEquals(0,anger.level(1000),.001);
    }
    @Test void blockRequiresRepeatedEvidenceAndEndsAfterResponse(){
        var anger=new PresenceAnger();var a=UUID.randomUUID();
        anger.blocked(a,10);anger.blocked(a,130);assertNull(anger.target(130));
        anger.blocked(a,250);assertEquals(a,anger.target(250));anger.resolveBlock(251);assertNull(anger.target(251));
    }
}
