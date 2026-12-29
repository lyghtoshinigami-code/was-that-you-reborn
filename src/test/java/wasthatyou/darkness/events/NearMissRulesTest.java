package wasthatyou.darkness.events;

import java.util.EnumSet;
import java.util.Random;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static wasthatyou.darkness.events.NearMissRules.*;

class NearMissRulesTest {
    @Test void everyKindCanOccurButReactiveKindsNeedContextAndRecentKindsAreExcluded(){
        var random=new Random(981);var seen=EnumSet.noneOf(Kind.class);
        for(int i=0;i<30000;i++){
            var noContext=options(7,false,false,false,Kind.NAME_TAG,Kind.WARM_CAMP,random::nextInt);
            assertTrue(noContext.size()<=4);
            assertFalse(noContext.contains(Kind.NAME_TAG));assertFalse(noContext.contains(Kind.WARM_CAMP));
            assertTrue(noContext.stream().noneMatch(Kind::reactive));
            var enabled=options(7,true,true,true,null,null,random::nextInt);
            assertTrue(enabled.size()<=4);assertEquals(enabled.size(),enabled.stream().distinct().count());
            seen.addAll(enabled);
            var early=options(2,true,true,true,null,null,random::nextInt);
            assertTrue(early.stream().allMatch(k->k.day<=2));
        }
        assertEquals(EnumSet.allOf(Kind.class),seen);
    }
    @Test void timingAndCampContinuityStayBounded(){
        var random=new Random(456);
        for(int i=0;i<10000;i++){
            int delay=cooldown(random::nextInt),quiet=quietAfter(random::nextInt),gap=pulseGap(random::nextInt);
            assertTrue(delay>=12*MINUTE&&delay<=45*MINUTE);
            assertTrue(quiet>=4*MINUTE&&quiet<=12*MINUTE);
            assertTrue(gap>=8&&gap<=20);
        }
        assertFalse(fresh(100,-1));assertFalse(fresh(100,101));assertTrue(fresh(100,40));assertFalse(fresh(100,39));
        assertFalse(campReady(30*MINUTE,-1,0));assertFalse(campReady(30*MINUTE,11*MINUTE,0));
        assertTrue(campReady(30*MINUTE,10*MINUTE,1));assertFalse(campReady(30*MINUTE,10*MINUTE,2));
        assertTrue(stopAudio(16,false));assertTrue(stopAudio(100,true));assertTrue(stopAudio(325,false));assertFalse(stopAudio(100,false));
    }
    @Test void dreadSelectionRetainsOldGatesAndNeverMakesNearMissAPursuerHunt(){
        var random=new Random(27);int chosen=0;DreadRules.Event last=null,earlier=null;
        for(int i=0;i<60000;i++){
            var event=DreadRules.choose(5,false,false,true,true,true,true,last,earlier,random::nextInt);
            if(event==DreadRules.Event.NEAR_MISS){chosen++;assertNotEquals(last,event);}
            assertNotEquals(DreadRules.Event.NIGHT_PATROL,event);assertNotEquals(DreadRules.Event.DIM_HUNT,event);
            earlier=last;last=event;
            assertNotEquals(DreadRules.Event.NEAR_MISS,DreadRules.choose(5,false,false,true,true,true,false,null,null,random::nextInt));
            assertEquals(DreadRules.Event.AUDIO,DreadRules.choose(1,false,false,true,true,true,true,null,null,random::nextInt));
        }
        assertTrue(chosen>1000);
    }
}
