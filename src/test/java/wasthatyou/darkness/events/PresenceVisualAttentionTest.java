package wasthatyou.darkness.events;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class PresenceVisualAttentionTest {
    @Test void visualSamplingNeverInterruptsPhysicalWork(){
        for(int i=0;i<100;i++)assertEquals(0,PresenceVisualAttention.rays(i,true,true));
        assertEquals(4,PresenceVisualAttention.rays(10,true,false));
        assertEquals(2,PresenceVisualAttention.rays(10,false,false));
    }
    @Test void localDependenciesWinOverDistantFuel(){
        for(String s:new String[]{"LOG","BOARDS","STICKS","TABLE","TORCH","REFINE","TEND"})
            assertFalse(PresenceVisualAttention.detour(s,false,true,true,true));
        assertFalse(PresenceVisualAttention.detour("CHARCOAL",false,true,true,false));
        assertTrue(PresenceVisualAttention.detour("CHARCOAL",false,true,true,true));
        assertFalse(PresenceVisualAttention.detour("ORE",true,true,true,false));
        assertFalse(PresenceVisualAttention.detour("ORE",false,true,false,false));
        assertTrue(PresenceVisualAttention.detour("ORE",false,true,true,false));
    }
    @Test void detoursAreSoftPreferences(){assertEquals(-18,PresenceVisualAttention.guideBonus(-100));assertEquals(100,PresenceVisualAttention.guideBonus(100));}
}
