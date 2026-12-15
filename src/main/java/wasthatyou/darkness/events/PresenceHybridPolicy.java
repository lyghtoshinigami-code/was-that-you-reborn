package wasthatyou.darkness.events;

import java.util.HashMap;
import java.util.Map;

/** Per-purpose receipts. A failed route must not disable unrelated crafting. */
final class PresenceHybridPolicy {
    private static final class Evidence { int nativeFailures,externalFailures,retryAt; }
    private final Map<String,Evidence> evidence=new HashMap<>();
    private Evidence entry(String key){return evidence.computeIfAbsent(key,k->new Evidence());}
    boolean available(String key,int age){return age>=entry(key).retryAt;}
    int nativeFailures(String key){return entry(key).nativeFailures;}
    void nativeResult(String key,boolean success){
        var e=entry(key);e.nativeFailures=success?0:Math.min(5,e.nativeFailures+1);
    }
    void externalResult(String key,int age,boolean success,boolean preempted){
        var e=entry(key);
        if(preempted){e.retryAt=age+60;return;}
        if(success){e.externalFailures=0;e.nativeFailures=0;e.retryAt=age+20;return;}
        e.externalFailures=Math.min(4,e.externalFailures+1);
        e.retryAt=age+Math.min(600,80*e.externalFailures*e.externalFailures);
    }
}
