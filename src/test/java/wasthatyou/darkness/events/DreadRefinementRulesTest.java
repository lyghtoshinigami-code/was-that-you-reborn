package wasthatyou.darkness.events;

import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import wasthatyou.darkness.ScatteredSounds;
import wasthatyou.darkness.WhereLightEnds;

class DreadRefinementRulesTest {
    @Test void memoryIsBoundedAndFades(){
        List<DreadRefinementRules.Mark> h=List.of();
        for(int i=0;i<200;i++)h=DreadRefinementRules.add(h,"audio",i);
        assertEquals(160,h.size());
        long tick=199;
        assertEquals(480,DreadRefinementRules.frequency(h,"audio",tick));
        assertEquals(320,DreadRefinementRules.frequency(h,"audio",tick+30L*1200));
        assertEquals(160,DreadRefinementRules.frequency(h,"audio",tick+60L*1200));
        assertEquals(0,DreadRefinementRules.frequency(h,"audio",tick+120L*1200));
        assertTrue(DreadRefinementRules.weight(42,120)<42);
        assertTrue(DreadRefinementRules.weight(42,120)>0);
    }
    @Test void repetitionAndPhysicalGatesChangeSelection(){
        Random a=new Random(321),b=new Random(321);
        int ordinary=0,repeated=0,physical=0;
        for(int i=0;i<20000;i++){
            var e=DreadRefinementRules.choose(5,true,true,true,true,true,true,null,null,x->0,a::nextInt);
            if(e==DreadRules.Event.AUDIO)ordinary++;
            if(e==DreadRules.Event.NIGHT_PATROL||e==DreadRules.Event.DIM_HUNT)physical++;
            var f=DreadRefinementRules.choose(5,true,true,true,true,true,false,null,null,x->x==DreadRules.Event.AUDIO?90:0,b::nextInt);
            if(f==DreadRules.Event.AUDIO)repeated++;
            assertFalse(f==DreadRules.Event.NIGHT_PATROL||f==DreadRules.Event.DIM_HUNT);
        }
        assertTrue(repeated<ordinary/3);
        assertTrue(physical>0&&physical<600);
        assertEquals(DreadRules.Event.AUDIO,DreadRefinementRules.choose(1,true,true,true,true,true,true,null,null,x->0,a::nextInt));
        assertNull(DreadRefinementRules.choose(1,true,true,true,true,true,true,DreadRules.Event.AUDIO,DreadRules.Event.AUDIO,x->0,a::nextInt));
    }
    @Test void timingAndThreadLimits(){
        Random r=new Random(777);
        for(int i=0;i<1000;i++){
            int delay=DreadRefinementRules.surfaceDelay(r::nextInt);
            int cool=DreadRefinementRules.physicalCooldown(r::nextInt);
            assertTrue(delay>=400&&delay<=1000);
            assertTrue(cool>=30000&&cool<=60000);
            int duration=DreadRefinementRules.patrolDuration(r::nextInt);
            assertTrue(duration>=900&&duration<=2400);
        }
        assertEquals(201,WhereLightEnds.surfaceExposure(200,0,false,800));
        assertEquals(0,WhereLightEnds.surfaceExposure(200,1,false,800));
        assertEquals(0,WhereLightEnds.surfaceExposure(200,0,true,800));
        assertFalse(DreadRefinementRules.threadEligible(5999,0,0,0));
        assertTrue(DreadRefinementRules.threadEligible(6000,0,0,0));
        assertFalse(DreadRefinementRules.threadEligible(18000,0,10000,1));
        assertTrue(DreadRefinementRules.threadEligible(24400,0,10000,1));
        assertFalse(DreadRefinementRules.threadEligible(24400,0,10000,2));
        assertFalse(DreadRefinementRules.threadEligible(72001,0,0,0));
    }
    @Test void defaultSoundPlanIsSparseAndNeverForeground(){
        Random seeds=new Random(123);int quiet=0,single=0,doubleCue=0;
        for(int i=0;i<10000;i++){
            var cues=ScatteredSounds.naturalPlan(seeds.nextLong());
            assertTrue(cues.size()<=2);
            if(cues.isEmpty())quiet++;
            if(cues.size()==1)single++;
            if(cues.size()==2){
                doubleCue++;
                assertTrue(cues.get(1).tick()-cues.get(0).tick()>=110);
                assertNotEquals(cues.get(0).kind(),cues.get(1).kind());
            }
            for(var cue:cues){
                assertFalse(cue.kind().foreground());
                assertTrue(cue.distance()>=3.5&&cue.distance()<=8);
                assertTrue(cue.volume()>=.13f&&cue.volume()<=.24f);
            }
        }
        assertTrue(quiet>4000&&quiet<5000);
        assertTrue(single>3000&&doubleCue>500);
    }
}
