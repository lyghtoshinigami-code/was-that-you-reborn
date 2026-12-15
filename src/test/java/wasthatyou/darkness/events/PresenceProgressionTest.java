package wasthatyou.darkness.events;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static wasthatyou.darkness.events.PresenceProgression.Stage.*;

class PresenceProgressionTest {
    private PresenceProgression.Stock stock(int p,int s,int a,boolean armor,int light){
        return new PresenceProgression.Stock(p,s,a,armor,armor,armor,armor,light);
    }
    @Test void emptyInventoryThroughIron(){
        assertEquals(WOOD_PICK,PresenceProgression.next(stock(0,0,0,false,0)));
        assertEquals(STONE_PICK,PresenceProgression.next(stock(1,0,0,false,0)));
        assertEquals(IRON_PICK,PresenceProgression.next(stock(2,0,0,false,0)));
        assertEquals(IRON_SWORD,PresenceProgression.next(stock(3,0,0,false,0)));
        assertEquals(IRON_AXE,PresenceProgression.next(stock(3,3,0,false,0)));
        assertEquals(IRON_CHEST,PresenceProgression.next(stock(3,3,3,false,0)));
    }
    @Test void armorAndDiamondDependencies(){
        assertEquals(IRON_LEGS,PresenceProgression.next(new PresenceProgression.Stock(3,3,3,true,false,false,false,0)));
        assertEquals(IRON_HELMET,PresenceProgression.next(new PresenceProgression.Stock(3,3,3,true,true,false,false,0)));
        assertEquals(IRON_BOOTS,PresenceProgression.next(new PresenceProgression.Stock(3,3,3,true,true,true,false,0)));
        assertEquals(TORCHES,PresenceProgression.next(stock(3,3,3,true,0)));
        assertEquals(DIAMOND_PICK,PresenceProgression.next(stock(3,3,3,true,4)));
        assertEquals(COMPLETE,PresenceProgression.next(stock(4,4,4,true,0)));
    }
    @Test void progressionInterruptsOptionalWorkNotEssentialWork(){
        assertTrue(PresenceProgression.canInterrupt(IRON_PICK,"WOOD"));
        assertTrue(PresenceProgression.canInterrupt(IRON_PICK,"EXPLORE"));
        assertFalse(PresenceProgression.canInterrupt(IRON_PICK,"SMELT"));
        assertFalse(PresenceProgression.canInterrupt(IRON_AXE,"WOOD"));
        assertFalse(PresenceProgression.canInterrupt(COMPLETE,"NONE"));
    }
}
