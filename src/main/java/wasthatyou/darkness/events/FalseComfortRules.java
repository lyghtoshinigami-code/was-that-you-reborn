package wasthatyou.darkness.events;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.IntUnaryOperator;

/** Pure rules for absence, safe-site familiarity and subtle optional events. */
final class FalseComfortRules {
    private FalseComfortRules(){}
    static final int SECOND=20, MINUTE=1200, SAMPLE_TICKS=200, MAX_SITES=12, MAX_PLAYERS=24;
    static final int FAMILIAR_SAMPLES=36, MAX_SAMPLES=360;
    static final int MIN_RANGE=9, MAX_RANGE=16, RESTORE_RANGE=7;
    enum Phase { WAITING, AFTERMATH, PEACE }
    enum Anomaly { DOOR, TORCH, CAMPFIRE, FOOTSTEP }
    record Pause(int ticks,Phase phase){}
    record Site(int x,int y,int z,int samples,long lastSeen){
        boolean near(int a,int b,int c){
            long dx=(long)x-a,dy=(long)y-b,dz=(long)z-c;
            return Math.abs(dy)<=5&&Math.abs(dx)<=12&&Math.abs(dz)<=12&&dx*dx+dz*dz<=144;
        }
        boolean familiar(){return samples>=FAMILIAR_SAMPLES;}
    }
    static List<Site> observe(List<Site> old,int x,int y,int z,long now){
        var sites=new ArrayList<>(old);
        int best=-1;long distance=Long.MAX_VALUE;
        for(int i=0;i<sites.size();i++){
            Site s=sites.get(i);
            if(!s.near(x,y,z))continue;
            long dx=(long)s.x-x,dy=(long)s.y-y,dz=(long)s.z-z;
            long dist=dx*dx+dy*dy+dz*dz;
            if(dist<distance){best=i;distance=dist;}
        }
        if(best>=0){
            Site s=sites.get(best);
            if(now-s.lastSeen>=SAMPLE_TICKS)
                sites.set(best,new Site(s.x,s.y,s.z,Math.min(MAX_SAMPLES,s.samples+1),now));
        }else{
            if(sites.size()>=MAX_SITES){
                // Keep familiar places; discard the least established, oldest candidate.
                Site evict=sites.stream().min(Comparator.comparingInt(Site::samples).thenComparingLong(Site::lastSeen)).orElseThrow();
                // Decay by one sample when completely full, allowing new bases to emerge.
                if(evict.familiar()){
                    sites.replaceAll(s->new Site(s.x,s.y,s.z,Math.max(1,s.samples-1),s.lastSeen));
                }else{
                    sites.remove(evict);sites.add(new Site(x,y,z,1,now));
                }
            }else sites.add(new Site(x,y,z,1,now));
        }
        return List.copyOf(sites);
    }
    static boolean familiar(List<Site> sites,int x,int y,int z){
        return sites.stream().anyMatch(s->s.familiar()&&s.near(x,y,z));
    }
    static boolean skip(boolean night,IntUnaryOperator rng){return rng.applyAsInt(100)<(night?34:22);}
    static Pause quiet(IntUnaryOperator rng){return new Pause(8*MINUTE+rng.applyAsInt(17*MINUTE+1),Phase.PEACE);}
    static Pause after(DreadRules.Event event,IntUnaryOperator rng){
        if(event==DreadRules.Event.UNFULFILLED)return new Pause(8*MINUTE+rng.applyAsInt(12*MINUTE+1),Phase.PEACE);
        int ticks=DreadRules.afterEvent(event,rng);
        return new Pause(ticks,ticks>=DreadRules.DAY?Phase.PEACE:Phase.AFTERMATH);
    }
    static Phase phase(Phase stored,long now,long next,long settleUntil){
        if(now>=next)return Phase.WAITING;
        if(stored==Phase.PEACE)return Phase.PEACE;
        return now<settleUntil?Phase.AFTERMATH:Phase.WAITING;
    }
    static int illusionDuration(IntUnaryOperator rng){return 12*SECOND+rng.applyAsInt(19*SECOND+1);}
    static List<Anomaly> anomalies(Anomaly last,IntUnaryOperator rng){
        var pool=new ArrayList<>(List.of(Anomaly.values()));pool.remove(last);
        var result=new ArrayList<Anomaly>();
        while(!pool.isEmpty())result.add(pool.remove(rng.applyAsInt(pool.size())));
        return List.copyOf(result);
    }
    static boolean visibleRange(double squared){return squared>=MIN_RANGE*MIN_RANGE&&squared<=MAX_RANGE*MAX_RANGE;}
}
