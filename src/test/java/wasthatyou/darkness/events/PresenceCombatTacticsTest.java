package wasthatyou.darkness.events;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class PresenceCombatTacticsTest {
    @Test void contextAndHealth(){
        var S=PresenceCombatTactics.Style.SINGLE_BURST;
        assertEquals(S,PresenceCombatTactics.select("zombie",false,1,.6,false,true,k->0));
        assertEquals(PresenceCombatTactics.Style.CREEPER_KITE,PresenceCombatTactics.select("creeper",false,1,1,false,true,k->0));
        assertEquals(PresenceCombatTactics.Style.SHIELD_APPROACH,PresenceCombatTactics.select("skeleton",false,1,1,true,true,k->0));
        assertEquals(PresenceCombatTactics.Style.GROUP_SWEEP,PresenceCombatTactics.select("zombie",false,3,1,false,true,k->0));
        assertEquals(PresenceCombatTactics.Style.WITHDRAW,PresenceCombatTactics.select("zombie",false,1,.3,false,true,k->0));
        assertEquals(PresenceCombatTactics.Style.SPACING,PresenceCombatTactics.select("zombie",false,1,1,false,true,k->k.equals(PresenceCombatTactics.key("zombie",S,"hurt"))?3:0));
    }
}
