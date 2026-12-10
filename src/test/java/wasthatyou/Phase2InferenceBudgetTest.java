package wasthatyou;

import java.time.Duration;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class Phase2InferenceBudgetTest {
    @Test void leaseIsExclusiveAndRecoversAfterClose() {
        var budget=new InferenceBudget();
        var qwen=budget.tryAcquire(InferenceBudget.Engine.QWEN);
        assertNotNull(qwen);assertTrue(budget.occupied());
        assertNull(budget.tryAcquire(InferenceBudget.Engine.WHISPER));
        assertNull(budget.tryAcquire(InferenceBudget.Engine.QWEN));
        qwen.close();assertFalse(budget.occupied());
        try(var asr=budget.tryAcquire(InferenceBudget.Engine.WHISPER)){
            assertNotNull(asr);qwen.close();
            assertTrue(budget.occupied(),"Old lease must not release current owner");
        }
        assertFalse(budget.occupied());
    }
    @Test void blockedRecognitionTimesOutAndCanRetry() throws Exception {
        var budget=new InferenceBudget();
        try(var qwen=budget.tryAcquire(InferenceBudget.Engine.QWEN)){
            assertNotNull(qwen);
            assertNull(budget.awaitWhisper(Duration.ofMillis(10)));
            assertTrue(budget.occupied());
        }
        try(var asr=budget.awaitWhisper(Duration.ofMillis(500))){
            assertNotNull(asr);assertEquals(InferenceBudget.Engine.WHISPER,asr.engine());
        }
        assertFalse(budget.occupied());
    }
    @Test void concurrentAdmissionDoesNotOverlap() throws Exception {
        var budget=new InferenceBudget();
        var pool=Executors.newFixedThreadPool(8);
        var inside=new java.util.concurrent.atomic.AtomicInteger();
        var violations=new java.util.concurrent.atomic.AtomicInteger();
        var admitted=new java.util.concurrent.atomic.AtomicInteger();
        try {
            var futures=new java.util.ArrayList<Future<?>>();
            for(int t=0;t<8;t++)futures.add(pool.submit(()->{
                for(int i=0;i<300;i++){
                    var kind=i%2==0?InferenceBudget.Engine.QWEN:InferenceBudget.Engine.WHISPER;
                    try(var lease=budget.tryAcquire(kind)){
                        if(lease==null){Thread.yield();continue;}
                        admitted.incrementAndGet();
                        if(inside.incrementAndGet()!=1)violations.incrementAndGet();
                        Thread.yield();inside.decrementAndGet();
                    }
                }
            }));
            for(var f:futures)f.get(5,TimeUnit.SECONDS);
            assertTrue(admitted.get()>0);assertEquals(0,violations.get());
            assertFalse(budget.occupied());
        } finally {pool.shutdownNow();}
    }
}
