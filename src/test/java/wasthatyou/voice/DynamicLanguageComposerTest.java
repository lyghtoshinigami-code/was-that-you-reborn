package wasthatyou.voice;

import com.google.gson.JsonParser;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class DynamicLanguageComposerTest {
    private static DynamicLanguageComposer.Snapshot sample(){
        return DynamicLanguageComposer.prepare("Onde fica a caverna?",new LanguageLexicon(),null);
    }
    private static String proposal(String line){
        var object=new com.google.gson.JsonObject();
        object.addProperty("phrase",line);object.addProperty("goal","QUESTION");
        return object.toString();
    }
    @Test void relevantLearnedTermsAreSnapshottedWithoutMutation(){
        var lex=new LanguageLexicon();
        for(int i=0;i<4;i++)lex.observe("zunel caverna",LanguageLexicon.Context.UNDERGROUND);
        var h=new SemanticStudy.Hypothesis("pedra",LanguageLexicon.Purpose.OBJECT,4,2,2);
        lex.restoreMeaning("zunel",h);
        long before=lex.observationClock();
        var snapshot=DynamicLanguageComposer.prepare("Onde fica zunel?",lex,null);
        assertEquals(before,lex.observationClock());
        assertEquals(1,snapshot.vocabularySize());
        assertTrue(snapshot.evidence().contains("zunel"));
        assertTrue(snapshot.evidence().contains("pedra"));
        lex.clear();
        assertTrue(snapshot.evidence().contains("zunel"));
    }
    @Test void generatedTextCanBeOutsideNativeTemplates(){
        var s=sample();
        String line="Não sei indicar onde fica a caverna.";
        assertFalse(s.fallback().contains(line));
        var result=DynamicLanguageComposer.compose(s,()->true,(e,schema,review)->
            CompletableFuture.completedFuture(review?"{\"valid\":true,\"reason\":\"OK\"}":proposal(line))).join();
        assertEquals(DynamicLanguageComposer.Route.GENERATED,result.route());
        assertEquals(line,result.text());
        assertEquals(1,result.attempts());
    }
    @Test void semanticRejectionTriggersBoundedReformulation(){
        var requests=new ArrayList<String>();
        var s=sample();
        var result=DynamicLanguageComposer.compose(s,()->true,(e,schema,review)->{
            requests.add(e);
            int n=requests.size();
            return CompletableFuture.completedFuture(switch(n){
                case 1 -> proposal("Não sei explicar a caverna.");
                case 2 -> "{\"valid\":false,\"reason\":\"MEANING\"}";
                case 3 -> proposal("Ainda não sei onde fica a caverna.");
                default -> "{\"valid\":true,\"reason\":\"OK\"}";
            });
        }).join();
        assertEquals(4,requests.size());
        assertEquals("MEANING",JsonParser.parseString(requests.get(2)).getAsJsonObject().get("revision_reason").getAsString());
        assertEquals(2,result.attempts());
        assertEquals(DynamicLanguageComposer.Route.GENERATED,result.route());
    }
    @Test void invalidTopicNeverReachesReviewAndFallbackIsDistinguished(){
        var requests=new java.util.concurrent.atomic.AtomicInteger();
        var result=DynamicLanguageComposer.compose(sample(),()->true,(e,schema,review)->{
            assertFalse(review);requests.incrementAndGet();
            return CompletableFuture.completedFuture(proposal("Onde fica a vila?"));
        }).join();
        assertEquals(2,requests.get());
        assertEquals(DynamicLanguageComposer.Route.NATIVE_FALLBACK,result.route());
        assertEquals("STRUCTURE",result.reason());
    }
    @Test void unavailableModelAndRevokedSessionAreNotGeneratedSuccesses(){
        var fallback=DynamicLanguageComposer.compose(sample(),()->true,(e,s,r)->null).join();
        assertEquals(DynamicLanguageComposer.Route.NATIVE_FALLBACK,fallback.route());
        var active=new AtomicBoolean(true);
        var result=DynamicLanguageComposer.compose(sample(),active::get,(e,s,r)->{
            active.set(false);return CompletableFuture.completedFuture(proposal("Não sei onde fica a caverna."));
        }).join();
        assertEquals(DynamicLanguageComposer.Route.CANCELLED,result.route());
        assertTrue(result.text().isBlank());
    }
    @Test void malformedOrInconsistentReviewIsRejected(){
        for(String raw:List.of("{}","{\"valid\":true,\"reason\":\"MEANING\"}","{\"valid\":false,\"reason\":\"OK\"}",
                "{\"valid\":\"true\",\"reason\":\"OK\"}","{\"valid\":true,\"reason\":\"OK\",\"extra\":0}"))
            assertNull(DynamicLanguageComposer.parseReview(raw));
        assertEquals(DynamicLanguageComposer.Review.OK,DynamicLanguageComposer.parseReview("{\"valid\":true,\"reason\":\"OK\"}"));
    }
}
