package wasthatyou.darkness.events;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class PresenceCombatRulesTest {
    @Test void selectsBurstForHuntAndSwordForCrowd(){
        var axe=new PresenceCombatRules.Weapon(PresenceCombatRules.Kind.AXE,9,.9,100);
        var sword=new PresenceCombatRules.Weapon(PresenceCombatRules.Kind.SWORD,6,1.6,100);
        assertEquals(23,axe.cooldown());assertEquals(13,sword.cooldown());
        assertTrue(PresenceCombatRules.score(axe,true,1,10,true)>PresenceCombatRules.score(sword,true,1,10,true));
        assertTrue(PresenceCombatRules.score(sword,false,3,20,false)>PresenceCombatRules.score(axe,false,3,20,false));
    }
    @Test void contextControlsRisk(){
        assertTrue(PresenceCombatRules.critical(true,1,10,9,true));
        assertFalse(PresenceCombatRules.critical(true,1,8,9,true));
        assertFalse(PresenceCombatRules.critical(true,2,10,9,true));
        assertFalse(PresenceCombatRules.retreat(.5,1));
        assertTrue(PresenceCombatRules.retreat(.3,1));
        assertFalse(PresenceCombatRules.retreat(.7,3));
        assertTrue(PresenceCombatRules.retreat(.5,3));
        assertFalse(PresenceCombatRules.sweep(true,false,true,PresenceCombatRules.Kind.SWORD));
    }
}
