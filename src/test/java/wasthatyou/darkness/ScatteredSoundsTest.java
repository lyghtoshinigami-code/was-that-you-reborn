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
                assertTrue(cue.distance()>=0.18 && cue.distance()<=6);
                assertTrue(cue.volume()>=0.23f && cue.volume()<=0.57f);
                assertTrue(cue.pitch()>=0.68 && cue.pitch()<=1.04);
                if(cue.kind().foreground()){
                    assertTrue(cue.volume()>=0.43f);
                    assertTrue(cue.distance()<=1.0);
                    switch(cue.kind()){
                        case HEAVY_STEP -> assertTrue(cue.distance()>=0.65);
                        case BREATH -> assertTrue(cue.distance()>=0.25 && cue.distance()<=0.50);
                        case GROWL -> assertTrue(cue.distance()>=0.40 && cue.distance()<=0.80);
                        case PRESENCE -> assertTrue(cue.distance()<=0.30);
                        default -> fail("Unexpected foreground cue");
                    }
                }else {
                    assertTrue(cue.volume()<=0.41f);
                    assertTrue(cue.distance()>=2.5);
                }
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
