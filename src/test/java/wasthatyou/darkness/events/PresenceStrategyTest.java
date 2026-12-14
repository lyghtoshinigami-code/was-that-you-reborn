package wasthatyou.darkness.events;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class PresenceStrategyTest {
    @Test void ironProgressCountsResourcesAndEquipment(){
        var a=new PresenceStrategy.Stock(2,2,2,24,1,2,12,4,8,4,8);
        assertEquals(PresenceStrategy.Objective.IRON_TOOLS,PresenceStrategy.objective(a));
        assertEquals(8,PresenceStrategy.ironRequired(PresenceStrategy.objective(a),a));
        assertEquals(5,PresenceStrategy.missingIron(PresenceStrategy.objective(a),a));
        var b=new PresenceStrategy.Stock(3,3,3,16,4,5,12,4,8,4,8);
        assertEquals(PresenceStrategy.Objective.IRON_ARMOR,PresenceStrategy.objective(b));
        assertEquals(7,PresenceStrategy.missingIron(PresenceStrategy.objective(b),b));
    }
    @Test void knowledgeIsAltitudePreferenceNotOreLocation(){
        assertTrue(PresenceStrategy.ironAltitudeScore(16)>PresenceStrategy.ironAltitudeScore(64));
        assertTrue(PresenceStrategy.ironAltitudeScore(232)>PresenceStrategy.ironAltitudeScore(80));
    }
}
