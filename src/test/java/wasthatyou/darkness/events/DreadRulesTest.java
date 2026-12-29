package wasthatyou.darkness.events;

import java.util.EnumMap;
import java.util.Random;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static wasthatyou.darkness.events.DreadRules.*;

class DreadRulesTest {
    @Test void cadenceIncludesLongCalmAndNoImmediateFollowUps(){
        Random random=new Random(991);
        for(Event event:Event.values()){
            boolean calm=false,ordinary=false;
            for(int i=0;i<5000;i++){
                int delay=afterEvent(event,random::nextInt);
                assertTrue(delay>=80*SECOND&&delay<=3*DAY);
                calm|=delay>=DAY;ordinary|=delay<DAY;
            }
            assertTrue(calm&&ordinary);
        }
        assertEquals(60*SECOND,initialDelay(n->0));
        assertEquals(20*SECOND,retryDelay(n->0));
        assertEquals(20,glimpseDuration(n->0));
        assertEquals(45,glimpseDuration(n->n-1));
    }
    @Test void rareEventsAreNotRepeatedAndAudioDominates(){
        var counts=new EnumMap<Event,Integer>(Event.class);
        Random random=new Random(18);
        Event last=null,earlier=null;
        for(int i=0;i<10000;i++){
            Event e=choose(8,false,false,last,earlier,random::nextInt);
            assertNotNull(e);
            if(e!=Event.AUDIO)assertNotEquals(last,e);
            if(e==Event.AUDIO&&last==e)assertNotEquals(earlier,e);
            assertNotEquals(Event.NIGHT_PATROL,e);assertNotEquals(Event.DIM_HUNT,e);
            counts.merge(e,1,Integer::sum);earlier=last;last=e;
        }
        assertTrue(counts.get(Event.AUDIO)>counts.get(Event.TRACE));
        assertTrue(counts.get(Event.TRACE)>counts.get(Event.GLIMPSE));
    }
    @Test void dayOneSkipsInsteadOfRepeatingAndNightRespectsContext(){
        assertEquals(Event.AUDIO,choose(1,false,false,null,null,n->0));
        assertNull(choose(1,false,false,Event.AUDIO,Event.AUDIO,n->0));
        assertEquals(Event.NIGHT_PATROL,choose(1,true,false,Event.AUDIO,Event.AUDIO,n->0));
        assertEquals(Event.DIM_HUNT,choose(1,false,true,Event.AUDIO,Event.AUDIO,n->0));
    }
}
