package wasthatyou.darkness.events;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static wasthatyou.darkness.events.PresenceKnowledge.*;
class PresenceExposedOreTest {
    @Test void exposedOreDoesNotRequireExpeditionLighting(){
        var stock=new PresenceStrategy.Stock(2,0,0,24,0,0,4,2,4,2,0);
        var supply=new PresenceIronPlan.Supply(2,4,2,4,0,0,0,0,3,true,true,false,false,false,false,false,false,false);
        assertEquals(ORE,PresenceIronPlan.resolve(stock,supply,true).next());
        assertNotEquals(ORE,PresenceIronPlan.resolve(stock,supply,false).next());
    }
}
