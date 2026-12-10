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
                assertTrue(cue.distance()>=1.8 && cue.distance()<=8);
                assertTrue(cue.volume()>=0.12 && cue.volume()<=0.30);
                assertTrue(cue.pitch()>=0.68 && cue.pitch()<=1.04);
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
