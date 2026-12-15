package wasthatyou.darkness.events;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class PresenceFuelAlternativeTest {
    private final PresenceStrategy.Stock stock=new PresenceStrategy.Stock(2,0,0,24,0,0,8,0,2,3,2);
    private final PresenceIronPlan.Supply supply=new PresenceIronPlan.Supply(0,2,3,8,2,0,0,0,3,true,false,true,false,true,false,false,false,false);
    @Test void visibleCoalBreaksCharcoalDependency(){
        var p=PresenceIronPlan.resolve(stock,supply,false,true);
        assertEquals(PresenceKnowledge.COAL,p.next());
        assertTrue(p.steps().contains(PresenceKnowledge.TORCH));
        assertFalse(p.steps().contains(PresenceKnowledge.CHARCOAL));
    }
    @Test void charcoalStillPossibleWithoutVisibleCoal(){
        assertEquals(PresenceKnowledge.LOG,PresenceIronPlan.resolve(stock,supply,false,false).next());
    }
    @Test void exposedIronDoesNotRequireTorchRecipe(){
        var p=PresenceIronPlan.resolve(stock,supply,true,true);
        assertEquals(PresenceKnowledge.ORE,p.next());
        assertFalse(p.steps().contains(PresenceKnowledge.TORCH));
    }
}
