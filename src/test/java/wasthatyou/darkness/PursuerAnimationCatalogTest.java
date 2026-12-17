package wasthatyou.darkness;

import java.util.HashSet;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static wasthatyou.darkness.events.PursuerAnimationCatalog.*;

class PursuerAnimationCatalogTest {
    @Test void allFortySevenNamesAreUniqueAndRoundTrip(){
        assertEquals(47,COUNT);
        var found=new HashSet<String>();
        for(int i=1;i<=COUNT;i++){
            assertNotNull(name(i));
            assertTrue(found.add(name(i)));
            assertEquals(i,id(name(i)));
            assertTrue(ticks(i)>0);
        }
        assertNull(name(0));
        assertNull(name(COUNT+1));
        assertEquals(0,id("not_a_clip"));
        assertTrue(loops(id("run")));
        assertTrue(loops(id("idle_teeth_chatter")));
        assertTrue(loops(id("crawl_fast")));
        assertFalse(loops(id("testing_light")));
        assertFalse(loops(id("wall_peek")));
        assertEquals(168,ticks(id("testing_light")));
    }
    @Test void onlyActualAirborneMotionSelectsPhysicalClips(){
        assertEquals(0,physicalClip(true,3,true,0,false));
        assertEquals(0,physicalClip(false,0,true,1,true));
        assertEquals(id("leap_up"),physicalClip(false,0,false,.2,false));
        assertEquals(id("leap_up"),physicalClip(false,0,false,-.2,true));
        assertEquals(id("deliberate_descent"),physicalClip(true,1,false,-.2,false));
        assertEquals(id("deliberate_descent"),physicalClip(true,3,false,-.2,false));
        assertEquals(0,physicalClip(false,0,false,-.2,false));
    }
}
