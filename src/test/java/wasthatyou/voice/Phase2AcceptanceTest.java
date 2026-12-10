package wasthatyou.voice;

import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Synthetic holdout matrix, not a measured score on actual speech or a model benchmark. */
class Phase2AcceptanceTest {
    @Test void nativeLanguageMatrix(){
        var lex=new LanguageLexicon();
        var subjects=List.of("ferro","carvão","pedra","madeira","água","caverna","vila","baú","porta","cama",
            "tocha","ouro","diamante","rio","ponte","árvore","ovelha","galinha","vaca","celeiro");
        record Pattern(String prefix,String suffix,LanguageLexicon.Purpose purpose,NativeDialogue.Certainty certainty){}
        var P=LanguageLexicon.Purpose.DISCOVERY;
        var D=LanguageLexicon.Purpose.DESCRIPTION;
        var Q=LanguageLexicon.Purpose.QUESTION;
        var A=NativeDialogue.Certainty.ASSERTED;
        var N=NativeDialogue.Certainty.NEGATED;
        var T=NativeDialogue.Certainty.TENTATIVE;
        var U=NativeDialogue.Certainty.UNKNOWN;
        var patterns=List.of(
            new Pattern("Achei ","",P,A),new Pattern("Encontrei ","",P,A),new Pattern("Descobri ","",P,A),
            new Pattern("Não achei ","",D,N),new Pattern("Nunca encontrei ","",D,N),
            new Pattern("Acho que tem ","",D,T),new Pattern("Talvez tenha ","",D,T),
            new Pattern("Não sei se tem ","",D,T),new Pattern("Onde está ","?",Q,U),
            new Pattern("Cadê ","",Q,U),new Pattern("Será que tem ","?",Q,U),
            new Pattern("Você sabe onde está ","?",Q,U));
        int total=0;
        for(var subject:subjects)for(var pattern:patterns){
            String phrase=pattern.prefix()+subject+pattern.suffix();
            var frame=VoiceMind.analyze(phrase,lex,null);
            assertTrue(frame.valid(),phrase);
            assertEquals(pattern.purpose(),frame.understanding().purpose(),phrase);
            assertEquals(pattern.certainty(),frame.understanding().certainty(),phrase);
            assertNotNull(frame.topic(),phrase);
            assertEquals(subject,frame.topic().lemma(),phrase);
            var options=LanguageGenerator.validated(frame);
            assertFalse(options.isEmpty(),phrase);
            assertTrue(options.stream().allMatch(LanguageLexicon::validObservation),phrase);
            total++;
        }
        assertEquals(240,total);
        assertEquals(0,lex.size(),"Diagnostics must not train memory");
    }

    @Test void unavailableOrInvalidModelNeverBecomesAcceptedText(){
        var frame=VoiceMind.analyze("Onde está a caverna?",new LanguageLexicon(),null);
        var valid="{\"phrase\":\"Ainda não sei onde fica a caverna.\",\"goal\":\"QUESTION\"}";
        List<GeneralizedExpression.Transport> failures=List.of(
            (e,s,v)->null,
            (e,s,v)->CompletableFuture.completedFuture(null),
            (e,s,v)->CompletableFuture.failedFuture(new IllegalStateException("offline")),
            (e,s,v)->{throw new IllegalStateException("transport unavailable");},
            (e,s,v)->CompletableFuture.completedFuture("invalid JSON"),
            (e,s,v)->CompletableFuture.completedFuture(v?"{\"valid\":false}":valid),
            (e,s,v)->v?null:CompletableFuture.completedFuture(valid),
            (e,s,v)->v?CompletableFuture.failedFuture(new TimeoutException()):CompletableFuture.completedFuture(valid),
            (e,s,v)->CompletableFuture.completedFuture(v?"{\"valid\":\"true\"}":valid)
        );
        for(var transport:failures)assertNull(GeneralizedExpression.generate(frame,transport).join());
        var calls=new AtomicInteger();
        var accepted=GeneralizedExpression.generate(frame,(e,s,v)->{
            calls.incrementAndGet();return CompletableFuture.completedFuture(v?"{\"valid\":true}":valid);
        }).join();
        assertNotNull(accepted);assertEquals(2,calls.get());
        assertEquals(VoiceMind.Goal.QUESTION,accepted.goal());
    }

    @Test void boundedMemoryAndInvalidInput(){
        var lex=new LanguageLexicon();
        assertFalse(LanguageLexicon.validObservation(""));
        assertFalse(LanguageLexicon.validObservation("senha de teste"));
        assertFalse(LanguageLexicon.validObservation("x".repeat(241)));
        for(int i=0;i<2300;i++){
            String word="z"+(char)('a'+i/676)+(char)('a'+i/26%26)+(char)('a'+i%26);
            lex.observe(word,LanguageLexicon.Context.IDLE);
        }
        assertTrue(lex.size()<=LanguageLexicon.LIMIT);
        lex.clear();
        assertEquals(0,lex.size());assertEquals(0,lex.contextual.size());
    }

    @Test void noUnfoundedContextOrOldEvidenceAfterForget(){
        var lex=new LanguageLexicon();
        var key=new ContextualKnowledge.Key("zunel","zunel na caverna");
        for(int i=0;i<4;i++)lex.observe(key.example(),LanguageLexicon.Context.IDLE);
        var candidate=new ContextualKnowledge.Candidate(key,4,null);
        var answer=new SemanticStudy.Answer("pedra",LanguageLexicon.Purpose.OBJECT);
        lex.clear();
        assertFalse(lex.contextual.apply(lex,candidate,answer));
        assertEquals(ContextualKnowledge.Status.UNKNOWN,lex.contextual.resolve("zunel","zunel na caverna").status());
    }
}
