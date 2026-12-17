package wasthatyou.darkness;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static wasthatyou.darkness.events.PursuerTraversalRules.*;

class PursuerTraversalRulesTest {
    @Test void reducedHitboxOnlyDuringLowPose(){
        for(int stage=NONE;stage<=EXIT;stage++){
            assertEquals(stage==CRAWL||stage==FAST||stage==EXIT,small(stage));
            assertEquals(stage==ALIGN||stage==CRAWL||stage==FAST,moving(stage));
            assertEquals(moving(stage),step(stage)>0);
        }
        assertTrue(CRAWL_HEIGHT<2);
        assertTrue(CRAWL_WIDTH<2);
        assertTrue(CRAWL_HEIGHT>1.5f);
        assertTrue(CRAWL_WIDTH>1.5f);
        for(int stage=NONE;stage<=EXIT;stage++){
            assertEquals(small(stage)?CRAWL_WIDTH:wasthatyou.darkness.events.PursuerNavigationSize.WIDTH,width(stage));
            assertEquals(small(stage)?CRAWL_HEIGHT:wasthatyou.darkness.events.PursuerNavigationSize.HEIGHT,height(stage));
        }
        assertEquals(2,wasthatyou.darkness.events.PursuerNavigationSize.cells(CRAWL_WIDTH));
        assertEquals(2,wasthatyou.darkness.events.PursuerNavigationSize.cells(CRAWL_HEIGHT));
        assertTrue(step(FAST)>step(CRAWL));
        assertEquals(24,ENTER_TICKS);
        assertEquals(24,EXIT_TICKS);
    }
    @Test void standingPhysicalFootprintMatchesHoofSpanWithoutChangingNavigation(){
        assertTrue(STANDING_COLLISION_WIDTH>=1.478f);
        assertTrue(STANDING_COLLISION_WIDTH<1.6f);
        assertEquals(2,wasthatyou.darkness.events.PursuerNavigationSize.cells(STANDING_COLLISION_WIDTH));
        for(int stage=NONE;stage<=EXIT;stage++){
            assertEquals(small(stage)?CRAWL_WIDTH:STANDING_COLLISION_WIDTH,collisionWidth(stage));
            assertEquals(small(stage)?CRAWL_WIDTH:wasthatyou.darkness.events.PursuerNavigationSize.WIDTH,width(stage));
        }
    }
    @Test void previewMappingAndLoopsAreStable(){
        String[] clips={"crawl_enter","crawl_loop","crawl_fast","crawl_exit","leap_up","ledge_grab","pull_up","drop_down","deliberate_descent"};
        for(int i=0;i<clips.length;i++){
            assertEquals(i+1,previewId(clips[i]));
            assertEquals(clips[i],previewName(i+1));
            assertEquals(i==1||i==2,previewLoops(i+1));
        }
        assertEquals(0,previewId("unrecognized"));
        assertNull(previewName(0));
        assertNull(previewName(10));
    }
    @Test void onlyUsefulLowPassagesWithStandingExitAreEligible(){
        assertTrue(useful(true,true,10,3));
        assertFalse(useful(false,true,10,3));
        assertFalse(useful(true,false,10,3));
        assertFalse(useful(true,true,10,9.5));
        assertFalse(useful(true,true,10,11));
        assertFalse(useful(true,true,Double.NaN,3));
        assertFalse(useful(true,true,10,Double.POSITIVE_INFINITY));
    }
}
