package wasthatyou.darkness;

import org.junit.jupiter.api.Test;
import java.util.HashSet;
import static org.junit.jupiter.api.Assertions.*;

class ScatteredSoundsTest {
    @Test void seededPlanIsVariedAndBounded(){
        assertEquals(ScatteredSounds.plan(123),ScatteredSounds.plan(123));
        assertNotEquals(ScatteredSounds.plan(123),ScatteredSounds.plan(124));
        for(long seed=0;seed<1000;seed++){
            var cues=ScatteredSounds.plan(seed);
            assertTrue(cues.size()>=11 && cues.size()<=20, "cue count "+cues.size());
            var used=new HashSet<ScatteredSounds.Kind>();
            ScatteredSounds.Cue previous=null;
            for(var cue:cues){
                assertTrue(cue.tick()>=45 && cue.tick()<TerrorCues.HUSH_TICK-22);
                assertTrue(cue.distance()>=1.4 && cue.distance()<=6);
                assertTrue(cue.volume()>=0.23f && cue.volume()<=0.57f);
                assertTrue(cue.pitch()>=0.68 && cue.pitch()<=1.04);
                if(cue.kind().foreground()){
                    assertTrue(cue.volume()>=0.43f);
                    assertTrue(cue.distance()<=3.5);
                }else assertTrue(cue.volume()<=0.41f);
                if(previous!=null){
                    assertNotEquals(previous.kind(),cue.kind());
                    assertTrue(cue.tick()-previous.tick()>=34);
                }
                used.add(cue.kind());
                previous=cue;
            }
            assertTrue(used.contains(ScatteredSounds.Kind.HEAVY_STEP));
            assertTrue(used.contains(ScatteredSounds.Kind.BREATH));
            assertTrue(used.contains(ScatteredSounds.Kind.GROWL));
            assertEquals(ScatteredSounds.Kind.PRESENCE,cues.getLast().kind());
            assertEquals(ScatteredSounds.PRESENCE_TICK,cues.getLast().tick());
        }
    }
}
