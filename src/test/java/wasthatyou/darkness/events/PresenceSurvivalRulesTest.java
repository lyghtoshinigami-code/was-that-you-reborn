package wasthatyou.darkness.events;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class PresenceSurvivalRulesTest {
    @Test void furnaceBatchesUseActualInventory(){
        assertEquals(8,PresenceSurvivalRules.smeltBatch(12,false,true,false));
        assertEquals(4,PresenceSurvivalRules.smeltBatch(4,false,true,false));
        assertEquals(0,PresenceSurvivalRules.smeltBatch(1,true,false,true));
        assertEquals(2,PresenceSurvivalRules.smeltBatch(3,true,false,true));
    }
    @Test void nearlyBrokenToolsAndUrgentFood(){
        assertFalse(PresenceSurvivalRules.usableTool(131,128));
        assertTrue(PresenceSurvivalRules.usableTool(131,20));
        assertTrue(PresenceSurvivalRules.usableTool(0,0));
        assertTrue(PresenceSurvivalRules.urgentFood(8,20,20));
        assertTrue(PresenceSurvivalRules.urgentFood(18,9,20));
        assertFalse(PresenceSurvivalRules.urgentFood(18,20,20));
    }
}
