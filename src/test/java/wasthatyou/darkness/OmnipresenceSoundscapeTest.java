package wasthatyou.darkness;

import java.util.EnumSet;
import java.util.Random;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static wasthatyou.darkness.OmnipresenceSoundscape.*;

class OmnipresenceSoundscapeTest {
    @Test void contextsGenerateVariedScenesWithIntentionalWalkingCadence(){
        var random=new Random(718);
        var all=EnumSet.noneOf(Cue.class);
        for(var context:Context.values()){
            Cue previous=null;
            boolean singles=false, doubles=false, triples=false, trails=false;
            var heard=EnumSet.noneOf(Cue.class);
            for(int i=0;i<2000;i++){
                var scene=plan(context,previous,random::nextInt);
                assertTrue(scene.size()>=1&&scene.size()<=6);
                singles|=scene.size()==1;doubles|=scene.size()==2;triples|=scene.size()==3;trails|=scene.size()>3;
                assertNotEquals(previous,scene.getFirst());
                for(var cue:scene){
                    if(previous==cue)assertTrue(cue.footstep());
                    assertSame(cue,Cue.fromId(cue.ordinal()));
                    assertTrue(cue.pitch(0)>=.5f&&cue.pitch(1)<=1.3f);
                    heard.add(cue);previous=cue;
                }
            }
            assertTrue(singles&&doubles&&triples&&trails);
            assertTrue(heard.size()>8);
            all.addAll(heard);
        }
        var expected=EnumSet.allOf(Cue.class);
        expected.removeAll(EnumSet.of(Cue.GRAVEL_STEP,Cue.SAND_STEP,Cue.SNOW_STEP));
        assertEquals(expected,all);
        for(var step:EnumSet.of(Cue.GRAVEL_STEP,Cue.SAND_STEP,Cue.SNOW_STEP)){
            boolean found=false;
            for(int i=0;i<200;i++){
                var scene=plan(Context.OPEN,null,step,random::nextInt);
                if(scene.getFirst()==step&&scene.size()>=3){assertTrue(scene.stream().allMatch(c->c==step));found=true;}
            }
            assertTrue(found);
        }
        assertNull(Cue.fromId(-1));assertNull(Cue.fromId(1000));
        assertEquals(Cue.CHAIN,Cue.fromId(0));assertEquals(Cue.RUSTLE,Cue.fromId(3));
    }
    @Test void delaysIncludeLongSilencesAndKeepBrightAreasQuieter(){
        var r=new Random(99);
        for(boolean dim:new boolean[]{true,false}){
            boolean longSilence=false,normal=false;
            for(int i=0;i<1000;i++){
                int d=delay(dim,r::nextInt);
                if(d>=1200){longSilence=true;assertTrue(d<=2400);}
                else{normal=true;assertTrue(d>=(dim?200:400)&&d<=(dim?500:1000));}
                int gap=sequenceGap(r::nextInt);assertTrue(gap>=14&&gap<=34);
                int walkGap=stepGap(r::nextInt);assertTrue(walkGap>=9&&walkGap<=14);
            }
            assertTrue(longSilence&&normal);
        }
    }
}
