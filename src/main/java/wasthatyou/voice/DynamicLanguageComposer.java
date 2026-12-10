package wasthatyou.voice;

import com.google.gson.*;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.function.BooleanSupplier;

/** Original text composition, with immutable linguistic evidence and bounded reformulation.
 * No PCM, playback, repertoire modification, or new durable observations. */
final class DynamicLanguageComposer {
    private DynamicLanguageComposer() {}
    enum Route { GENERATED, NATIVE_FALLBACK, UNAVAILABLE, CANCELLED }
    enum Review { OK, GRAMMAR, INTENT, MEANING, CONTEXT, UNSUPPORTED, REPETITION, OTHER }
    record Result(Route route,String text,int attempts,String reason) {}
    record Snapshot(VoiceMind.Frame frame,String evidence,List<String> fallback,int vocabularySize) {}
    @FunctionalInterface interface Transport {
        CompletableFuture<String> request(String evidence,JsonObject schema,boolean review);
    }
    private static final int MAX_TERMS=5;
    private static final int MAX_ATTEMPTS=2;

    /** Called on the game thread; asynchronous model work never reads the mutable lexicon. */
    static Snapshot prepare(String phrase,LanguageLexicon lex,VoiceMind.Topic previous) {
        var frame=VoiceMind.analyze(phrase,lex,previous);
        if(!frame.valid())return new Snapshot(frame,"{}",List.of(),0);
        var evidence=JsonParser.parseString(GeneralizedExpression.evidence(frame)).getAsJsonObject();
        var assessment=SemanticNetwork.assess(lex,phrase,frame);
        evidence.addProperty("ambiguous",assessment.ambiguous());
        evidence.addProperty("unresolved_words",assessment.uncertain()+assessment.unknown());
        var terms=new JsonArray();
        String clean=" "+String.join(" ",VoiceMind.tokens(phrase))+" ";
        var matches=lex.entries().stream()
                .filter(e->LanguageLexicon.eligible(e.expression())&&clean.contains(" "+e.expression()+" "))
                .sorted(Comparator.<LanguageLexicon.Entry>comparingInt(e->VoiceMind.tokens(e.expression()).size()).reversed()
                        .thenComparing(Comparator.comparingInt(LanguageLexicon.Entry::count).reversed())
                        .thenComparing(LanguageLexicon.Entry::expression)).toList();
        var seen=new HashSet<String>();
        for(var entry:matches) {
            if(terms.size()>=MAX_TERMS)break;
            var expression=entry.expression();
            var contextual=lex.contextual.resolve(expression,phrase);
            if(contextual.status()==ContextualKnowledge.Status.AMBIGUOUS
                    || contextual.status()==ContextualKnowledge.Status.TENTATIVE)continue;
            var learned=lex.meaning(expression);
            String gloss;LanguageLexicon.Purpose purpose;
            if(contextual.status()==ContextualKnowledge.Status.ESTABLISHED){
                gloss=contextual.meaning();purpose=contextual.purpose();
            }else if(learned!=null&&learned.meaningUsable()){
                gloss=learned.gloss();purpose=learned.purpose();
            }else continue;
            if(!SemanticStudy.validGloss(gloss)||gloss.isBlank()||!seen.add(expression))continue;
            var item=new JsonObject();
            item.addProperty("expression",expression);
            item.addProperty("meaning",gloss);
            item.addProperty("purpose",purpose.name());
            terms.add(item);
            if(terms.toString().length()>750){terms.remove(terms.size()-1);break;}
        }
        evidence.add("learned_vocabulary",terms);
        return new Snapshot(frame,evidence.toString(),List.copyOf(LanguageGenerator.validated(frame)),terms.size());
    }

    static JsonObject reviewSchema(){
        return JsonParser.parseString("""
            {"type":"object","additionalProperties":false,"required":["valid","reason"],
             "properties":{"valid":{"type":"boolean"},"reason":{"type":"string","enum":
               ["OK","GRAMMAR","INTENT","MEANING","CONTEXT","UNSUPPORTED","REPETITION","OTHER"]}}}
            """).getAsJsonObject();
    }
    static Review parseReview(String raw){
        if(raw==null||raw.length()>1000)return null;
        try{
            var o=JsonParser.parseString(raw).getAsJsonObject();
            if(!o.keySet().equals(Set.of("valid","reason"))||!o.get("valid").isJsonPrimitive()
                    ||!o.getAsJsonPrimitive("valid").isBoolean()||!o.get("reason").isJsonPrimitive()
                    ||!o.getAsJsonPrimitive("reason").isString())return null;
            var reason=Review.valueOf(o.get("reason").getAsString());
            return o.get("valid").getAsBoolean()==(reason==Review.OK)?reason:null;
        }catch(RuntimeException malformed){return null;}
    }
    static CompletableFuture<Result> compose(Snapshot snapshot,BooleanSupplier active){
        return compose(snapshot,active,LocalLanguageModel::composeText);
    }
    static CompletableFuture<Result> compose(Snapshot snapshot,BooleanSupplier active,Transport transport){
        if(!snapshot.frame().valid())return CompletableFuture.completedFuture(new Result(Route.UNAVAILABLE,"",0,"invalid_input"));
        return attempt(snapshot,active,transport,1,"");
    }
    private static CompletableFuture<Result> attempt(Snapshot s,BooleanSupplier active,Transport transport,int number,String correction){
        if(!active.getAsBoolean())return completed(Route.CANCELLED,"",number-1,"session_changed");
        var data=JsonParser.parseString(s.evidence()).getAsJsonObject();
        if(!correction.isEmpty())data.addProperty("revision_reason",correction);
        data.addProperty("attempt",number);
        return request(transport,data.toString(),GeneralizedExpression.schema(false),false).thenCompose(raw->{
            if(!active.getAsBoolean())return completed(Route.CANCELLED,"",number,"session_changed");
            if(raw==null)return fallback(s,number,"model_unavailable");
            var proposal=GeneralizedExpression.parse(raw,s.frame());
            if(proposal==null)return retry(s,active,transport,number,"STRUCTURE");
            data.addProperty("candidate",proposal.phrase());
            return request(transport,data.toString(),reviewSchema(),true).thenCompose(verdict->{
                if(!active.getAsBoolean())return completed(Route.CANCELLED,"",number,"session_changed");
                if(verdict==null)return fallback(s,number,"review_unavailable");
                var review=parseReview(verdict);
                if(review==Review.OK)return completed(Route.GENERATED,proposal.phrase(),number,"model_reviewed");
                return retry(s,active,transport,number,review==null?"INVALID_REVIEW":review.name());
            });
        });
    }
    private static CompletableFuture<Result> retry(Snapshot s,BooleanSupplier active,Transport transport,int number,String reason){
        if(number<MAX_ATTEMPTS)return attempt(s,active,transport,number+1,reason);
        return fallback(s,number,reason);
    }
    private static CompletableFuture<Result> fallback(Snapshot s,int attempts,String reason){
        String text=s.fallback().isEmpty()?"":s.fallback().getFirst();
        return completed(text.isBlank()?Route.UNAVAILABLE:Route.NATIVE_FALLBACK,text,attempts,reason);
    }
    private static CompletableFuture<Result> completed(Route route,String text,int attempts,String reason){
        return CompletableFuture.completedFuture(new Result(route,text,attempts,reason));
    }
    private static CompletableFuture<String> request(Transport transport,String data,JsonObject schema,boolean review){
        try{
            var future=transport.request(data,schema,review);
            return future==null?CompletableFuture.completedFuture(null):future.exceptionally(error->null);
        }catch(RuntimeException unavailable){return CompletableFuture.completedFuture(null);}
    }
}
