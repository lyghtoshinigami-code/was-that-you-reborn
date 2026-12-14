package wasthatyou.darkness.events;

import java.nio.ByteBuffer;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Flow;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static wasthatyou.darkness.events.PresenceKnowledge.*;
import static wasthatyou.darkness.events.PresenceAdvisor.*;
import static wasthatyou.darkness.events.PresenceAdvisor.Route.*;

class PresenceAdvisorTest {
    private final List<Route> nativeOrder=List.of(CAVE,TRAIL);
    private final String valid="{\"routes\":[\"TRAIL\",\"CAVE\"],\"steps\":[\"ORE\",\"REFINE\",\"IRON_PICK\"]}";
    private final PresenceIronPlan.Plan plan=new PresenceIronPlan.Plan(PresenceStrategy.Objective.IRON_TOOLS,
        List.of(ORE,REFINE,IRON_PICK));
    private final PresenceStrategy.Stock stock=new PresenceStrategy.Stock(2,1,1,24,0,0,5,2,4,3,8);
    private Context view(int hunger,List<Route> routes){
        return new Context(plan,stock,2,18,hunger,107,20,true,false,1,1,"curious",List.of(),routes);
    }
    private final Key key=new Key("personal:secret_save",123456789L,view(14,nativeOrder));
    @Test void onlyWhitelistedPermutationsAndValidDependencyOrderSurvive(){
        assertEquals(List.of(TRAIL,CAVE),validate(key.context(),valid).routes());
        for(String bad:List.of(
            valid.replace("TRAIL","TELEPORT"),valid.replace("TRAIL","CAVE"),
            valid.replace("CAVE","STAIR"),valid.replace("ORE","IRON_PICK"),
            valid.replace("REFINE","BOARDS"),valid.replace("ORE","123"),
            valid.replace("{","{\"x\":123,"),valid.replace("{","{\"routes\":[],"),
            valid.replace("\"ORE\"","true"),valid+" {}",valid.substring(1)," ".repeat(769))){
            assertFalse(validate(key.context(),bad).rejection().isEmpty(),bad);
        }
    }
    @Test void promptOnlyContainsBoundedProjectedFacts(){
        var json=request(key.context(),"none").toString();
        assertTrue(json.contains("IRON_PICK")&&json.contains("success")&&json.contains("ticks"));
        assertFalse(json.contains("secret_save")||json.contains("123456789"));
        assertTrue(json.length()<12000);
        assertFalse(request(key.context(),"none").getAsJsonObject("format").get("additionalProperties").getAsBoolean());
    }
    @Test void disabledOrMissingProviderNeverInterruptsNativeChoice(){
        assertEquals(nativeOrder,new PresenceAdvisor(null).order(key,0));
        var failure=new PresenceAdvisor((c,v)->CompletableFuture.failedFuture(new IllegalStateException()));
        assertEquals(nativeOrder,failure.order(key,10));
        assertEquals(nativeOrder,failure.order(key,20));
        assertTrue(failure.status().contains("offline"));
        assertEquals(nativeOrder,new PresenceAdvisor((c,v)->{throw new IllegalArgumentException();}).order(key,1));
    }
    @Test void slowCallCannotBlockAndCacheIsScopedAndExpires(){
        var calls=new AtomicInteger();
        var pending=new CompletableFuture<Proposal>();
        var advisor=new PresenceAdvisor((c,v)->{calls.incrementAndGet();return pending;});
        for(int tick=0;tick<100;tick++)assertEquals(nativeOrder,advisor.order(key,tick));
        pending.complete(validate(key.context(),valid));
        assertEquals(List.of(TRAIL,CAVE),advisor.order(key,100));
        assertEquals(List.of(TRAIL,CAVE),advisor.order(key,499));
        assertEquals(nativeOrder,advisor.order(key,500));
        assertEquals(1,calls.get());advisor.order(key,800);assertEquals(2,calls.get());
    }
    @Test void expiredOrStaleObservationsCannotSteerExecution(){
        for(var change:List.of(new Key("minecraft:the_end",key.anchor(),key.context()),
                new Key(key.dimension(),0,key.context()),new Key(key.dimension(),key.anchor(),view(10,nativeOrder)),key)){
            var future=new CompletableFuture<Proposal>();
            var advisor=new PresenceAdvisor((c,v)->future);
            advisor.order(key,0);
            future.complete(validate(key.context(),valid));
            assertEquals(nativeOrder,advisor.order(change,change.equals(key)?601:1));
            assertTrue(advisor.status().startsWith("stale"));
        }
    }
    @Test void noCallForSimpleChoicesOrUnsafeStates(){
        var calls=new AtomicInteger();
        var advisor=new PresenceAdvisor((c,v)->{calls.incrementAndGet();return new CompletableFuture<>();});
        advisor.order(new Key("x",1,view(5,nativeOrder)),1);
        advisor.order(new Key("x",1,view(20,List.of(CAVE))),2);
        assertEquals(0,calls.get());
    }
    @Test void executorRejectionIsReportedToTheNextPlanner(){
        var reasons=new java.util.ArrayList<String>();
        var advisor=new PresenceAdvisor((c,v)->{reasons.add(v);return CompletableFuture.completedFuture(validate(c,valid));});
        advisor.order(key,0);advisor.order(key,1);
        advisor.refused(TRAIL);
        assertEquals(nativeOrder,advisor.order(key,2));
        advisor.order(key,801);
        assertEquals(List.of("none","TRAIL_no_longer_feasible"),reasons);
    }
    @Test void lateAnswerCannotUndoCancellation(){
        var future=new CompletableFuture<Proposal>();
        var advisor=new PresenceAdvisor((c,v)->future);
        advisor.order(key,0);advisor.invalidate();
        assertFalse(future.complete(validate(key.context(),valid)));
        assertEquals(nativeOrder,advisor.order(key,40));
    }
    @Test void aSlowPlannerCanReorderAFutureForkButCannotReverseAnExecutorVeto(){
        var future=new CompletableFuture<Proposal>();
        var advisor=new PresenceAdvisor((c,v)->future);
        var fork=new Key(key.dimension(),key.anchor(),view(15,List.of(FRONTIER,RETURN)));
        for(int tick=0;tick<320;tick+=20)assertEquals(FRONTIER,advisor.order(fork,tick).getFirst());
        String reply=valid.replace("TRAIL","RETURN").replace("CAVE","FRONTIER");
        future.complete(validate(fork.context(),reply));
        assertEquals(RETURN,advisor.order(fork,320).getFirst());
        advisor.refused(RETURN);
        assertEquals(FRONTIER,advisor.order(fork,340).getFirst());
    }
    @Test void oversizedWireBodyCancelsSubscriptionBeforeBuffering(){
        var body=new PresenceOllama.LimitedBody();
        var sub=new Flow.Subscription(){
            boolean cancelled;
            public void request(long count){}
            public void cancel(){cancelled=true;}
        };
        body.onSubscribe(sub);
        body.onNext(List.of(ByteBuffer.allocate(65000),ByteBuffer.allocate(537)));
        assertTrue(sub.cancelled);assertTrue(body.getBody().toCompletableFuture().isCompletedExceptionally());
    }
}
