package wasthatyou.voice;

import org.junit.jupiter.api.Test;
import net.minecraft.nbt.CompoundTag;
import java.util.Set;
import static org.junit.jupiter.api.Assertions.*;

class LanguageAcquisitionTest {
    @Test void repeatedExpressionsBecomeTentativeVocabulary() {
        var lexicon = new LanguageLexicon();
        lexicon.observe("Ô amigo!", LanguageLexicon.Context.IDLE);
        assertTrue(lexicon.prompt(false,LanguageLexicon.Context.IDLE).isEmpty());
        lexicon.observe("Ô amigo!", LanguageLexicon.Context.IDLE);
        lexicon.observe("Ô amigo!", LanguageLexicon.Context.IDLE);
        var entry = lexicon.entries().stream().filter(e -> e.expression().equals("ô amigo")).findFirst().orElseThrow();
        assertEquals(3,entry.count());
        assertEquals(LanguageLexicon.Purpose.CALL,entry.bestPurpose());
        assertTrue(lexicon.prompt(false,LanguageLexicon.Context.IDLE).contains("ô amigo"));
        assertFalse(lexicon.prompt(true,LanguageLexicon.Context.IDLE).contains("ô amigo"));
        lexicon.observe("Onde está o amigo?",LanguageLexicon.Context.MOVING);
        var word = lexicon.entries().stream().filter(e -> e.expression().equals("amigo")).findFirst().orElseThrow();
        assertEquals(4,word.count());
        assertEquals(LanguageLexicon.Purpose.OTHER,word.bestPurpose());
        assertFalse(word.purposes().containsKey(LanguageLexicon.Purpose.QUESTION));
    }

    @Test void sentenceIntentDoesNotContaminateWords() {
        var lexicon = new LanguageLexicon();
        lexicon.observe("Nossa achei uma caverna aqui!", LanguageLexicon.Context.IDLE);
        var entries = lexicon.entries();
        assertEquals(LanguageLexicon.Purpose.OBJECT, entries.stream().filter(e -> e.expression().equals("caverna")).findFirst().orElseThrow().bestPurpose());
        assertEquals(LanguageLexicon.Purpose.DESCRIPTION, entries.stream().filter(e -> e.expression().equals("aqui")).findFirst().orElseThrow().bestPurpose());
        assertEquals(LanguageLexicon.Purpose.OTHER, entries.stream().filter(e -> e.expression().equals("nossa")).findFirst().orElseThrow().bestPurpose());
        assertEquals(LanguageLexicon.Purpose.CALL, lexicon.purposeFor("Vem aqui"));
    }

    @Test void legacyMemoryKeepsCountsButDropsInheritedIntent() {
        var memory = new LanguageMemory();
        memory.observe("Nossa achei uma caverna aqui!", LanguageLexicon.Context.IDLE);
        var old = memory.save(new CompoundTag(),null);
        old.putInt("version",1);
        var restored = LanguageMemory.load(old,null);
        assertEquals(memory.lexicon.entries().size(),restored.lexicon.entries().size());
        var entry = restored.lexicon.entries().stream().filter(e -> e.expression().equals("aqui")).findFirst().orElseThrow();
        assertEquals(1,entry.count());
        assertEquals(LanguageLexicon.Purpose.DESCRIPTION,entry.bestPurpose());
        assertEquals(2,restored.save(new CompoundTag(),null).getInt("version"));
    }

    @Test void memoryRoundTripPreservesAssociationsAndErase() {
        var memory = new LanguageMemory();
        for (int i=0;i<3;i++) memory.observe("Vem aqui",LanguageLexicon.Context.UNDERGROUND);
        var restored = LanguageMemory.load(memory.save(new CompoundTag(),null),null);
        assertEquals(memory.lexicon.entries(),restored.lexicon.entries());
        assertTrue(restored.lexicon.prompt(false,LanguageLexicon.Context.UNDERGROUND).contains("vem aqui"));
        assertTrue(restored.erase());
        assertTrue(LanguageMemory.load(restored.save(new CompoundTag(),null),null).lexicon.entries().isEmpty());
    }

    @Test void ignoresObviousPersonalFieldsAndLimitsEntries() {
        var lexicon = new LanguageLexicon();
        lexicon.observe("Minha senha é exemplo",LanguageLexicon.Context.IDLE);
        lexicon.observe("Meu número é 12345",LanguageLexicon.Context.IDLE);
        assertTrue(lexicon.entries().isEmpty());
        for (int i=0;i<1000;i++) {
            String word = "palavra" + (char)('a'+i/26%26) + (char)('a'+i%26);
            lexicon.observe(word,LanguageLexicon.Context.IDLE);
        }
        assertTrue(lexicon.entries().size() <= LanguageLexicon.LIMIT);
    }

    @Test void clipTagsAreBoundToCurrentRepertoire() {
        var memory = new VoiceEcho.Repertoire(8);
        short[] first = new short[4], next = new short[5];
        memory.add(first);
        memory.tag(first,LanguageLexicon.Purpose.CALL);
        assertSame(first,memory.chooseContextual(Set.of(LanguageLexicon.Purpose.CALL),0));
        memory.add(next);
        assertNull(memory.chooseContextual(Set.of(LanguageLexicon.Purpose.CALL),0));
        memory.tag(next,LanguageLexicon.Purpose.CALL);
        memory.clearTags();
        assertNull(memory.chooseContextual(Set.of(LanguageLexicon.Purpose.CALL),0));
        assertEquals(1,memory.size());
    }

    @Test void unfamiliarExpressionCanBeStudiedWithoutHardcodedRule() {
        var lexicon = new LanguageLexicon();
        for (int i=0;i<2;i++) lexicon.observe("Tá ligado", LanguageLexicon.Context.IDLE);
        var first = lexicon.nextStudy().orElseThrow();
        assertEquals("tá ligado",first.entry().expression());
        assertEquals(LanguageLexicon.Purpose.OTHER,first.entry().bestPurpose());
        var answer = SemanticStudy.parse("""
                {"purpose":"AGREEMENT","meaning":"expressão de entendimento ou concordância"}
                """);
        assertTrue(lexicon.applyStudy(first,answer));
        assertFalse(lexicon.meaning("tá ligado").usable());
        assertFalse(lexicon.prompt(false,LanguageLexicon.Context.IDLE).contains("tá ligado"));
        for (int i=0;i<2;i++) lexicon.observe("Tá ligado",LanguageLexicon.Context.IDLE);
        var second = new SemanticStudy.Candidate(
                lexicon.entries().stream().filter(e->e.expression().equals("tá ligado")).findFirst().orElseThrow(),
                lexicon.meaning("tá ligado"),java.util.List.of());
        assertTrue(lexicon.applyStudy(second,answer));
        assertTrue(lexicon.meaning("tá ligado").usable());
        assertEquals(LanguageLexicon.Purpose.AGREEMENT,lexicon.purposeFor("Tá ligado!"));
        assertTrue(lexicon.prompt(false,LanguageLexicon.Context.IDLE).contains("concordância"));
        assertFalse(lexicon.prompt(true,LanguageLexicon.Context.IDLE).contains("tá ligado"));
    }
    @Test void newConflictingInterpretationReducesConfidenceAndPersists() {
        var memory = new LanguageMemory();
        for (int i=0;i<4;i++) memory.observe("Tá ligado",LanguageLexicon.Context.IDLE);
        var candidate = memory.lexicon.nextStudy().orElseThrow();
        var initial = new SemanticStudy.Answer("sinal de entendimento",LanguageLexicon.Purpose.AGREEMENT);
        assertTrue(memory.applyStudy(candidate,initial));
        for (int i=0;i<2;i++) memory.observe("Tá ligado",LanguageLexicon.Context.MOVING);
        var entry = memory.lexicon.entries().stream().filter(e->e.expression().equals("tá ligado")).findFirst().orElseThrow();
        var second = new SemanticStudy.Candidate(entry,memory.lexicon.meaning("tá ligado"),java.util.List.of());
        assertTrue(memory.applyStudy(second,initial));
        assertTrue(memory.lexicon.meaning("tá ligado").usable());
        for (int i=0;i<2;i++) memory.observe("Tá ligado",LanguageLexicon.Context.IDLE);
        entry = memory.lexicon.entries().stream().filter(e->e.expression().equals("tá ligado")).findFirst().orElseThrow();
        var third = new SemanticStudy.Candidate(entry,memory.lexicon.meaning("tá ligado"),java.util.List.of());
        assertTrue(memory.applyStudy(third,new SemanticStudy.Answer("pergunta de confirmação",LanguageLexicon.Purpose.QUESTION)));
        assertFalse(memory.lexicon.meaning("tá ligado").usable());
        var restored = LanguageMemory.load(memory.save(new CompoundTag(),null),null);
        assertEquals(memory.lexicon.meaning("tá ligado"),restored.lexicon.meaning("tá ligado"));
        assertTrue(restored.erase());
        assertEquals(0,restored.lexicon.studied());
    }
    @Test void semanticResponseCannotInventFieldsOrExceedBounds() {
        assertThrows(IllegalArgumentException.class,()->SemanticStudy.parse("""
                {"purpose":"CALL","meaning":"chamar","command":"execute"}
                """));
        assertThrows(IllegalArgumentException.class,()->SemanticStudy.parse("""
                {"purpose":"CALL","meaning":"telefone 12345"}
                """));
        assertEquals(LanguageLexicon.Purpose.OTHER,SemanticStudy.parse("""
                {"purpose":"OTHER","meaning":""}
                """).purpose());
    }

    @Test void familiarCallUsesOnlyLearnedCallingExpressions() {
        var lexicon = new LanguageLexicon();
        for (int i=0;i<3;i++) {
            lexicon.observe("Vem aqui",LanguageLexicon.Context.IDLE);
            lexicon.observe("Onde está você?",LanguageLexicon.Context.IDLE);
        }
        assertTrue(lexicon.callingPhrases().contains("vem aqui"));
        assertFalse(lexicon.callingPhrases().contains("onde está você"));
        var repertoire = new VoiceEcho.Repertoire(8);
        short[] first = new short[4], second = new short[5];
        repertoire.add(first); repertoire.tagExpression(first,"vem aqui");
        assertSame(first,repertoire.exact("vem aqui"));
        assertNull(repertoire.exact("outra frase"));
        repertoire.add(second);
        assertNull(repertoire.exact("vem aqui"));
        repertoire.tagExpression(second,"vem aqui");
        repertoire.clearTags();
        assertNull(repertoire.exact("vem aqui"));
    }

    @Test void extractsNewWordContextsInsideLongerSpeech() {
        var lexicon = new LanguageLexicon();
        lexicon.observe("Olha aqui tem ovelhas perto do celeiro",LanguageLexicon.Context.MOVING);
        assertTrue(lexicon.entries().stream().anyMatch(e -> e.expression().equals("ovelhas")));
        assertTrue(lexicon.entries().stream().anyMatch(e -> e.expression().equals("tem ovelhas")));
        assertTrue(lexicon.entries().stream().anyMatch(e -> e.expression().equals("do celeiro")));
    }
    @Test void nextStudyAlternatesWordAndPhraseInsteadOfOneRepeatedExpression() {
        var lexicon = new LanguageLexicon();
        for(int i=0;i<4;i++) {
            lexicon.observe("Vem aqui",LanguageLexicon.Context.IDLE);
            lexicon.observe("Olha o zarguito",LanguageLexicon.Context.MOVING);
        }
        var first=lexicon.nextStudy().orElseThrow();
        assertTrue(first.entry().expression().contains(" "));
        assertTrue(lexicon.applyStudy(first,new SemanticStudy.Answer("expressão contextual",LanguageLexicon.Purpose.INVITE)));
        var second=lexicon.nextStudy().orElseThrow();
        assertFalse(second.entry().expression().contains(" "));
    }

    @Test void multipleRecordingsOfTheSamePhraseDoNotDominateNaturalEcho() {
        var repertoire = new VoiceEcho.Repertoire(100);
        short[] a=new short[4], b=new short[4], c=new short[4];
        repertoire.add(a); repertoire.add(b); repertoire.add(c);
        repertoire.tagExpression(a,"vem aqui"); repertoire.tagExpression(b,"vem aqui");
        repertoire.tagExpression(c,"olha a casa");
        repertoire.markPlayed(a);
        assertSame(c,repertoire.chooseVaried(0));
        repertoire.markPlayed(c);
        assertNull(repertoire.chooseVaried(0));
    }

    @Test void everydayPortugueseDoesNotNeedAGameObject() {
        var lexicon=new LanguageLexicon();
        for(int i=0;i<3;i++) {
            lexicon.observe("Faz sentido",LanguageLexicon.Context.IDLE);
            lexicon.observe("Que estranho",LanguageLexicon.Context.IDLE);
        }
        assertEquals(LanguageLexicon.Purpose.AGREEMENT,lexicon.purposeFor("Faz sentido."));
        assertEquals(LanguageLexicon.Purpose.DESCRIPTION,lexicon.purposeFor("Que estranho."));
        assertTrue(lexicon.prompt(false,LanguageLexicon.Context.IDLE).contains("faz sentido"));
        assertTrue(lexicon.prompt(true,LanguageLexicon.Context.IDLE).contains("que estranho"));
    }
}
