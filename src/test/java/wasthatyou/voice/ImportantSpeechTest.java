package wasthatyou.voice;

import java.util.List;
import java.util.Set;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static wasthatyou.voice.LanguageLexicon.Purpose.*;

class ImportantSpeechTest {
    @Test void twoRecognitionsPromoteAndTemporaryEvictionDoesNotEraseUsefulClip(){
        var r=new VoiceEcho.Repertoire(8000);
        var first=new short[4000];var second=new short[4000];
        r.add(first);r.rememberImportant(first,INVITE,"vem aqui",0,10);
        assertEquals(0,r.important.size());
        r.add(second);r.tag(second,INVITE);r.tagExpression(second,"vem aqui");
        r.tagFragments(second,List.of(new GameVoiceWords.Span("vem",0,1600),new GameVoiceWords.Span("aqui",1600,3200)));
        r.rememberImportant(second,INVITE,"vem aqui",2,20);
        r.add(new short[8000]);
        assertEquals(1,r.size());
        assertEquals(1,r.important.size());
        assertSame(second,r.exact("vem aqui"));
        assertSame(second,r.chooseContextual(Set.of(INVITE),0));
        r.advance(20+ImportantSpeech.UNUSED_TICKS);
        assertEquals(0,r.important.size());
        assertNull(r.exact("vem aqui"));
    }
    @Test void sameRecordingCannotPromoteOrInflateEvidence(){
        var m=new ImportantSpeech();
        var first=new short[4000];var second=new short[4000];
        m.observe("vem aqui",INVITE,first,0,1);
        m.observe("vem aqui",INVITE,first,0,2);
        assertEquals(0,m.size());
        m.observe("vem aqui",INVITE,second,0,3);
        assertEquals(1,m.size());
        assertEquals(2,m.entries().getFirst().heard());
        m.observe("vem aqui",INVITE,first,0,4);
        m.observe("vem aqui",INVITE,second,0,5);
        assertEquals(2,m.entries().getFirst().heard());
    }
    @Test void usageExtendsRetentionButDoesNotMakeAudioImmortal(){
        var m=new ImportantSpeech();var clip=new short[4000];
        m.observe("que estranho",DESCRIPTION,new short[4000],0,1);
        m.observe("que estranho",DESCRIPTION,clip,0,2);
        m.used(clip,10000);
        m.expire(ImportantSpeech.UNUSED_TICKS+2);
        assertEquals(1,m.size());
        m.expire(ImportantSpeech.UNUSED_TICKS+10000);
        assertEquals(0,m.size());
    }
    @Test void rejectsPersonalAndUnknownAudioFromImportantArchive(){
        var m=new ImportantSpeech();
        for(String phrase:List.of("meu cpf","senha","nomeinventado"))for(int i=0;i<3;i++)
            m.observe(phrase,OTHER,new short[4000],0,i);
        assertEquals(0,m.size());
    }
    @Test void repeatedObservationsCannotOverflowSectionOrDuration(){
        var m=new ImportantSpeech();int time=0;
        for(String phrase:List.of("vem aqui","vem cá","vem ali","vem lá","vem perto","vem dentro","vem fora","vem agora","vem depois")){
            m.observe(phrase,INVITE,new short[96000],0,time++);
            m.observe(phrase,INVITE,new short[96000],0,time++);
        }
        assertEquals(ImportantSpeech.PER_SECTION,m.size());
        assertTrue(m.samples()<=ImportantSpeech.MAX_SAMPLES);
        assertTrue(m.evictions()>0);
    }
    @Test void clearingArchiveKeepsOnlyTemporaryClips(){
        var r=new VoiceEcho.Repertoire(4000);var a=new short[4000];var b=new short[4000];
        r.add(a);r.rememberImportant(a,INVITE,"vem aqui",0,1);
        r.add(b);r.tagExpression(b,"vem aqui");
        r.rememberImportant(b,INVITE,"vem aqui",0,2);
        var temp=new short[4000];r.add(temp);
        assertSame(b,r.exact("vem aqui"));
        r.clearImportant();
        assertEquals(1,r.size());assertEquals(0,r.important.size());
        assertNull(r.exact("vem aqui"));assertSame(temp,r.choose(0));
    }
    @Test void vocabularyRecencySurvivesSaveAndUnusedEntriesExpire(){
        var m=new LanguageMemory();
        for(int i=0;i<4;i++)m.observe("vem aqui",LanguageLexicon.Context.IDLE);
        m.observe("casa",LanguageLexicon.Context.IDLE);
        for(int i=0;i<200;i++)m.observe("pedra",LanguageLexicon.Context.IDLE);
        m.markUsed("vem aqui");
        var restored=LanguageMemory.load(m.save(new CompoundTag(),null),null);
        for(int i=0;i<60;i++)restored.observe("pedra",LanguageLexicon.Context.IDLE);
        assertTrue(restored.lexicon.entries().stream().anyMatch(e->e.expression().equals("vem aqui")));
        assertFalse(restored.lexicon.entries().stream().anyMatch(e->e.expression().equals("casa")));
    }
    @Test void separateConsentDefaultsOffAndCascades(){
        var consent=new VoiceConsent();
        assertFalse(consent.updateImportant(true));
        assertTrue(consent.updatePreference(VoiceConsent.Feature.ECHO,true));
        assertTrue(consent.updatePreference(VoiceConsent.Feature.LANGUAGE,true));
        assertFalse(consent.save(new CompoundTag(),null).getBoolean("important"));
        assertTrue(consent.updateImportant(true));
        var restored=VoiceConsent.load(consent.save(new CompoundTag(),null),null);
        assertTrue(restored.save(new CompoundTag(),null).getBoolean("important"));
        restored.updatePreference(VoiceConsent.Feature.LANGUAGE,false);
        assertFalse(restored.save(new CompoundTag(),null).getBoolean("important"));
    }
}
