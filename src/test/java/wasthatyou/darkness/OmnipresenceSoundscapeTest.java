package wasthatyou.darkness;

import java.util.EnumSet;
import java.util.Random;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static wasthatyou.darkness.OmnipresenceSoundscape.*;

class OmnipresenceSoundscapeTest {
    @Test void contextsGenerateVariedShortScenesWithoutImmediateRepeats(){
        var random=new Random(718);
        var all=EnumSet.noneOf(Cue.class);
        for(var context:Context.values()){
            Cue previous=null;
            boolean singles=false, doubles=false, triples=false;
            var heard=EnumSet.noneOf(Cue.class);
            for(int i=0;i<2000;i++){
                var scene=plan(context,previous,random::nextInt);
                assertTrue(scene.size()>=1&&scene.size()<=3);
                singles|=scene.size()==1;doubles|=scene.size()==2;triples|=scene.size()==3;
                for(var cue:scene){
                    assertNotEquals(previous,cue);
                    assertSame(cue,Cue.fromId(cue.ordinal()));
                    assertTrue(cue.pitch(0)>=.5f&&cue.pitch(1)<=1.3f);
                    heard.add(cue);previous=cue;
                }
            }
            assertTrue(singles&&doubles&&triples);
            assertTrue(heard.size()>8);
            all.addAll(heard);
        }
        assertEquals(EnumSet.allOf(Cue.class),all);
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
            }
            assertTrue(longSilence&&normal);
        }
    }
}
