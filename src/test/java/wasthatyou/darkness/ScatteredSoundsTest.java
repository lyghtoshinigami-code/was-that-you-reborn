package wasthatyou.darkness;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ScatteredSoundsTest {
    @Test void frequentPresenceHasBoundedGainsAndSpacing(){
        assertEquals(ScatteredSounds.plan(123),ScatteredSounds.plan(123));
        assertNotEquals(ScatteredSounds.plan(123),ScatteredSounds.plan(124));
        for(long seed=0;seed<1000;seed++){
            var cues=ScatteredSounds.plan(seed);
            assertTrue(cues.size()>=21 && cues.size()<=33,"cue count "+cues.size());
            int steps=0,breaths=0,growls=0;
            ScatteredSounds.Cue previous=null;
            for(var cue:cues){
                assertTrue(cue.tick()>=26 && cue.tick()<TerrorCues.HUSH_TICK-22);
                assertTrue(cue.distance()>=0.18 && cue.distance()<=3.0);
                assertTrue(cue.volume()>=0.28f && cue.volume()<=0.57f);
                assertTrue(cue.pitch()>=0.68 && cue.pitch()<=1.04);
                if(previous!=null){
                    assertNotEquals(previous.kind(),cue.kind());
                    assertTrue(cue.tick()-previous.tick()>=23);
                }
                switch(cue.kind()){
                    case HEAVY_STEP -> {steps++;assertTrue(ScatteredSounds.chainPair(cue));assertTrue(cue.distance()<=1);assertTrue(ScatteredSounds.chainVolume(cue)<=0.30f);}
                    case BREATH -> {breaths++;assertTrue(cue.distance()<=0.50);}
                    case GROWL -> {growls++;assertTrue(cue.distance()<=0.80);}
                    case PRESENCE -> assertTrue(cue.distance()<=0.30);
                    default -> assertFalse(ScatteredSounds.chainPair(cue));
                }
                previous=cue;
            }
            assertTrue(steps>=5 && breaths>=5 && growls>=3);
            assertEquals(ScatteredSounds.Kind.PRESENCE,cues.getLast().kind());
            assertEquals(ScatteredSounds.PRESENCE_TICK,cues.getLast().tick());
        }
    }
}
