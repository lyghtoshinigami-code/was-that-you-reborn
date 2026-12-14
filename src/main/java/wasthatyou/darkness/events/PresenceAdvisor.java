package wasthatyou.darkness.events;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import java.io.IOException;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * Per-body advisory channel. A proposal chooses a branch at a decision boundary, never a target,
 * movement, item, amount or world edit. Only immutable value objects cross the worker boundary.
 */
final class PresenceAdvisor {
    enum Route {
        CAVE("one seen entrance","inspect seen entrance","visible reachable opening",80,"reach entrance","blocked entry"),
        TRAIL("loaded site within 64 blocks","revisit earlier workings","remembered trail",140,"reach last waypoint","changed path"),
        STAIR("one supported step, depth <= 24","excavate a descent","supported face and usable pick",240,"stand on step","unsafe floor"),
        FRONTIER("16 legs and 42 waypoints","continue surveying","marked return trail and light",120,"reach next opening","depleted"),
        RETURN("recorded waypoints only","bank partial yield or abandon fruitless survey","exit trail and ore or three fruitless legs",120,"reach origin","lost trail");

        final Skill contract;
        Route(String limit,String purpose,String requires,int ticks,String success,String failure){
            contract=new Skill(name(),purpose,List.of(),requires,limit,ticks,success,failure);
        }
    }
    record Skill(String id,String purpose,List<String> parameters,String requires,String limit,
                 int ticks,String success,String failure) {}
    record Outcome(PresenceKnowledge skill,PresenceExperience.Result result,int gained) {}
    record Context(PresenceIronPlan.Plan plan, PresenceStrategy.Stock stock,int coal,int health,int hunger,
                   int minePriority,int surveyPriority,boolean sky,boolean dark,int knownSites,int productiveSites,
                   String mood,List<Outcome> recent,List<Route> alternatives) {
        Context {
            recent=recent.stream().limit(4).toList();
            alternatives=List.copyOf(alternatives);
            if(alternatives.size()>3||new HashSet<>(alternatives).size()!=alternatives.size()
                ||mood.length()>128||plan.steps().size()>10)throw new IllegalArgumentException("context");
        }
        boolean complex(){
            return plan.next()==PresenceKnowledge.ORE&&alternatives.size()>=2&&stock.pick()>=2
                &&stock.torches()>=2&&!dark&&health>0&&hunger>6;
        }
    }
    // Scope is local only. Neither the dimension name nor the anchor is sent to Ollama.
    record Key(String dimension,long anchor,Context context) {}
    record Proposal(List<Route> routes,String rejection){
        Proposal { routes=List.copyOf(routes); }
        static Proposal reject(String reason){return new Proposal(List.of(),reason);}
    }
    interface Model { CompletableFuture<Proposal> propose(Context context,String previousVeto); }
    private final Model model;
    private CompletableFuture<Proposal> pending;
    private Key pendingKey,cachedKey;
    private int sent,earliest,expires;
    private List<Route> cached=List.of();
    private String status="idle",veto="none";
    PresenceAdvisor(){
        this(Boolean.parseBoolean(System.getProperty("wty.qwen.planning","true"))?PresenceAdvisor::local:null);
    }
    PresenceAdvisor(Model model){this.model=model;}
    String status(){return model==null?"disabled":status+" veto="+veto;}
    void invalidate(){
        if(pending!=null)pending.cancel(false);
        pending=null;pendingKey=null;cachedKey=null;
        status="invalidated";
    }
    void refused(Route route){
        invalidate();veto=route+"_no_longer_feasible";status="executor_veto";
    }
    List<Route> order(Key now,int tick) {
        var context=now.context();
        if(model==null)return context.alternatives();
        if(cachedKey!=null&&(!now.equals(cachedKey)||tick>=expires))cachedKey=null;
        if(pending!=null){
            if(!pendingKey.equals(now)||tick-sent>600){invalidate();status="stale";}
            else if(pending.isDone()){
                Proposal answer;
                try{answer=pending.getNow(null);}
                catch(RuntimeException ignored){answer=null;}
                pending=null;pendingKey=null;
                if(answer==null){status="offline";}
                else if(!answer.rejection.isEmpty()){veto=answer.rejection;status="rejected";}
                else if(!permutation(context.alternatives(),answer.routes)){status="rejected";veto="unavailable_route";}
                else{
                    cached=answer.routes;cachedKey=now;expires=tick+400;status="accepted";veto="none";
                }
            }
        }
        if(!context.complex())return context.alternatives();
        if(now.equals(cachedKey)&&tick<expires)return cached;
        if(pending==null&&tick>=earliest){
            earliest=tick+800;sent=tick;pendingKey=now;
            try {pending=model.propose(context,veto);status="pending";}
            catch(RuntimeException ignored){status="offline";}
        }
        return context.alternatives();
    }
    private static <T> boolean permutation(List<T> expected,List<T> result){
        return expected.size()==result.size()&&new HashSet<>(result).containsAll(expected);
    }

    static CompletableFuture<Proposal> local(Context context,String previousVeto){
        return PresenceOllama.generate(()->request(context,previousVeto),30)
            .thenApplyAsync(text->validate(context,text));
    }
    static JsonObject request(Context c,String previousVeto) {
        var gson=new Gson();
        var catalog=new ArrayList<Skill>();
        for(var route:c.alternatives)catalog.add(route.contract);
        for(var s:c.plan.steps())catalog.add(new Skill(s.name(),s.goal.name(),List.of(),s.requires,
            s.limit(),s.ticks,s.success,s.failure()));
        var request=new JsonObject();
        String prompt="""
            Minecraft survival. Propose a hierarchical plan. Rank every available route once,
            safest productive first. Revise failed strategies. Known sites are not promised ore.
            Then list the conditional steps in prerequisite-first order for the objective.
            RETURN postpones unfinished dependencies until the next expedition.
            No arguments, targets or extra fields. Java rechecks every step and can veto.
            Limits: visible blocks, reach 4, own inventory, one body, preserve exit light.
            """+"State "+gson.toJson(c)+"\nSkills "+gson.toJson(catalog)+"\nLast veto "+previousVeto;
        request.addProperty("prompt",prompt);
        var schema=new JsonObject();
        schema.addProperty("type","object");schema.addProperty("additionalProperties",false);
        schema.add("required",gson.toJsonTree(List.of("routes","steps")));
        var properties=new JsonObject();
        properties.add("routes",arraySchema(gson,c.alternatives));properties.add("steps",arraySchema(gson,c.plan.steps()));
        schema.add("properties",properties);request.add("format",schema);
        var options=new JsonObject();
        options.addProperty("temperature",0);options.addProperty("num_predict",96);options.addProperty("num_ctx",2048);
        request.add("options",options);
        return request;
    }
    private static JsonObject arraySchema(Gson gson,List<?> allowed){
        var array=new JsonObject();array.addProperty("type","array");
        array.addProperty("minItems",allowed.size());array.addProperty("maxItems",allowed.size());
        var item=new JsonObject();item.addProperty("type","string");item.add("enum",gson.toJsonTree(allowed));
        array.add("items",item);return array;
    }
    static Proposal validate(Context context,String text){
        if(!context.complex())return Proposal.reject("not_applicable");
        if(text==null||text.length()>768)return Proposal.reject("answer_limit");
        try(var json=new JsonReader(new StringReader(text))){
            List<Route> routes=null;
            List<PresenceKnowledge> steps=null;
            json.beginObject();
            while(json.hasNext()){
                String key=json.nextName();
                if(key.equals("routes")&&routes==null)routes=read(json,Route.class);
                else if(key.equals("steps")&&steps==null)steps=read(json,PresenceKnowledge.class);
                else return Proposal.reject("unexpected_field");
            }
            json.endObject();
            if(json.peek()!=JsonToken.END_DOCUMENT||routes==null||steps==null)return Proposal.reject("incomplete");
            if(!permutation(context.alternatives(),routes))return Proposal.reject("unavailable_route");
            if(!steps.equals(context.plan.steps()))return Proposal.reject("dependency_order");
            return new Proposal(routes,"");
        }catch(IOException|IllegalStateException|IllegalArgumentException ignored){return Proposal.reject("invalid_json_or_skill");}
    }
    private static <T extends Enum<T>> List<T> read(JsonReader reader,Class<T> type) throws IOException{
        var result=new ArrayList<T>();
        reader.beginArray();
        while(reader.hasNext()){
            if(result.size()>=10||reader.peek()!=JsonToken.STRING)throw new IOException();
            result.add(Enum.valueOf(type,reader.nextString()));
        }
        reader.endArray();
        return result;
    }
}
