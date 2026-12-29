package wasthatyou.voice;

import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static wasthatyou.voice.UnfinishedEchoRules.*;

class UnfinishedEchoRulesTest {
    @Test void noConsentMeansNoVoiceAndTypesDoNotRepeat(){
        Random random=new Random(123);
        assertNull(choose(false,false,null,random::nextInt));
        for(boolean original:new boolean[]{false,true})for(boolean echo:new boolean[]{false,true}){
            if(!original&&!echo)continue;
            Kind previous=null;
            for(int i=0;i<10000;i++){
                Kind kind=choose(original,echo,previous,random::nextInt);
                assertNotNull(kind);assertNotEquals(previous,kind);
                if(!echo)assertFalse(kind==Kind.MEMORY_ECHO||kind==Kind.IMPERFECT_MIMICRY);
                if(!original)assertFalse(kind==Kind.FALSE_VOICE||kind==Kind.CONTEXTUAL_SPEECH);
                previous=kind;
            }
        }
    }
    @Test void cooldownAndMemoryAgeAreBounded(){
        assertEquals(6*MINUTE,initialDelay(n->0));
        assertEquals(18*MINUTE,initialDelay(n->n-1));
        assertEquals(35*MINUTE,afterAttempt(n->0));
        assertEquals(120*MINUTE,afterAttempt(n->n-1));
        assertFalse(oldEnough(MEMORY_AGE-1,0,false));
        assertTrue(oldEnough(MEMORY_AGE,0,false));
        assertTrue(oldEnough(1,0,true));
        assertFalse(oldEnough(0,1,true));
    }
    @Test void onlyWholeGamePhrasesAreAcceptedAndModelCannotIntroduceText(){
        assertTrue(allowedRecording("Achei ferro!"));
        assertTrue(allowedRecording("OLÁ"));
        assertFalse(allowedRecording("oi 12345"));
        assertFalse(allowedRecording("oi meu nome é João"));
        assertFalse(allowedRecording("oi, senha"));
        assertFalse(allowedRecording(null));
        var candidates=candidates(Context.CAVE,Kind.CONTEXTUAL_SPEECH);
        assertNull(validateChoice("Oi João",candidates));
        assertEquals("Está escuro aqui.",validateChoice("está escuro aqui",candidates));
        assertFalse(prefer(candidates,Set.of(),"Está escuro aqui.").contains("Está escuro aqui."));
    }
    @Test void audioEffectsAreFrameAlignedNonDestructiveAndQuiet(){
        short[] samples=new short[48000*3];
        for(int i=0;i<samples.length;i++)samples[i]=(short)(28000*Math.sin(i*.08));
        short[] copy=samples.clone();
        for(Kind kind:Kind.values()){
            short[] output=DreadAudioShape.render(samples,kind,7);
            assertEquals(0,output.length%960);assertTrue(output.length<=DreadAudioShape.MAX);
            assertEquals(0,output[0]);assertEquals(0,output[output.length-1]);
            for(short v:output)assertTrue(Math.abs((int)v)<=16000);
            if(kind==Kind.INTERRUPTED_SPEECH)assertTrue(output.length<samples.length*.75);
            assertArrayEquals(copy,samples);
        }
        assertEquals(0,DreadAudioShape.render(new short[4],Kind.FALSE_VOICE,0).length);
    }
}
