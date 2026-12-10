package wasthatyou.voice;

import com.google.gson.*;
import java.util.*;
import java.util.concurrent.CompletableFuture;

/** Experimental free TEXT generation; never invokes audio or modifies learned knowledge. */
final class GeneralizedExpression {
    private GeneralizedExpression(){}
    record Proposal(String phrase,VoiceMind.Goal goal) {}
    static JsonObject schema(boolean verification){
        return JsonParser.parseString(verification?
            """
            {"type":"object","additionalProperties":false,"required":["valid"],"properties":{"valid":{"type":"boolean"}}}
            """:
            """
            {"type":"object","additionalProperties":false,"required":["phrase","goal"],"properties":{"phrase":{"type":"string","maxLength":120},"goal":{"type":"string"}}}
            """).getAsJsonObject();
    }
    static String evidence(VoiceMind.Frame frame){
        var json=new JsonObject();
        json.addProperty("goal",frame.goal().name());
        json.addProperty("certainty",frame.understanding().certainty().name());
        json.addProperty("purpose",frame.understanding().purpose().name());
        json.addProperty("topic",frame.topic()==null?"":frame.topic().lemma());
        json.addProperty("topic_surface",frame.topic()==null?"":frame.topic().surface());
        json.addProperty("negative",frame.understanding().negative());
        return json.toString();
    }
    static Proposal parse(String raw,VoiceMind.Frame frame){
        if(raw==null||raw.length()>1000||!frame.valid())return null;
        try{
            var o=JsonParser.parseString(raw).getAsJsonObject();
            if(!o.keySet().equals(Set.of("phrase","goal"))||
                !o.get("phrase").isJsonPrimitive()||!o.getAsJsonPrimitive("phrase").isString()||
                !o.get("goal").isJsonPrimitive()||!o.getAsJsonPrimitive("goal").isString())return null;
            String line=o.get("phrase").getAsString().strip();
            if(!o.get("goal").getAsString().equals(frame.goal().name())||line.length()>120||
                !LanguageLexicon.validObservation(line)||VoiceMind.tokens(line).size()>12||
                !line.matches("[\\p{L} ,.!?'-]+"))return null;
            // The model may vary phrasing, but should not replace a known topic.
            if(frame.topic()!=null&&(frame.goal()==VoiceMind.Goal.QUESTION||frame.understanding().purpose()==LanguageLexicon.Purpose.DISCOVERY||frame.understanding().certainty()==NativeDialogue.Certainty.TENTATIVE)&&
                !VoiceMind.tokens(line).contains(frame.topic().surface())&&
                !VoiceMind.tokens(line).contains(frame.topic().lemma()))return null;
            return new Proposal(line,frame.goal());
        }catch(RuntimeException invalid){return null;}
    }
    static boolean verified(String raw){
        if(raw==null||raw.length()>1000)return false;
        try{
            var o=JsonParser.parseString(raw).getAsJsonObject();
            return o.keySet().equals(Set.of("valid"))&&o.get("valid").isJsonPrimitive()&&
                o.getAsJsonPrimitive("valid").isBoolean()&&o.get("valid").getAsBoolean();
        }catch(RuntimeException invalid){return false;}
    }
    @FunctionalInterface interface Transport {
        CompletableFuture<String> request(String evidence,JsonObject schema,boolean verification);
    }
    static CompletableFuture<Proposal> generate(VoiceMind.Frame frame){
        return generate(frame,LocalLanguageModel::freeText);
    }
    /** Injectable text-only transport for deterministic failure tests. */
    static CompletableFuture<Proposal> generate(VoiceMind.Frame frame,Transport transport){
        if(frame==null||!frame.valid()||transport==null)return CompletableFuture.completedFuture(null);
        String evidence=evidence(frame);
        var first=request(transport,evidence,false);
        if(first==null)return CompletableFuture.completedFuture(null);
        return first.thenCompose(raw->{
            var proposal=parse(raw,frame);
            if(proposal==null)return CompletableFuture.completedFuture(null);
            var verify=JsonParser.parseString(evidence).getAsJsonObject();
            verify.addProperty("candidate",proposal.phrase());
            var second=request(transport,verify.toString(),true);
            if(second==null)return CompletableFuture.completedFuture(null);
            // Independent call, same model: not proof of grammar or semantic correctness.
            return second.thenApply(answer->verified(answer)?proposal:null);
        }).exceptionally(error->null);
    }
    private static CompletableFuture<String> request(Transport transport,String evidence,boolean verification){
        try{return transport.request(evidence,schema(verification),verification);}
        catch(RuntimeException unavailable){return CompletableFuture.completedFuture(null);}
    }
}
