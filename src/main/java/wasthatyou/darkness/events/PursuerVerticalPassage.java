package wasthatyou.darkness.events;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.phys.Vec3;

/** A bounded, fully checked climb or descent in Minecraft block coordinates. */
final class PursuerVerticalPassage {
    static final int DIRECT_LEAP_HEIGHT=2, RETRY_TICKS=30;
    private static final double RISE_STEP=.45, RUN_DROP_STEP=.60, WALK_DESCENT_STEP=.22;
    private static final int[][] CARDINAL={{1,0},{-1,0},{0,1},{0,-1}};
    private PursuerVerticalPassage(){}
    enum Kind{LEAP,CLIMB,DROP,DESCENT}
    record Phase(Vec3 end,int ticks,int clip,boolean supported){}
    record Plan(Kind kind,Vec3 entry,Vec3 landing,Vec3 wallSample,List<Phase> phases){}
    interface Probe {
        boolean stand(Vec3 point);
        boolean flat(Vec3 from,Vec3 to);
        boolean free(Vec3 from,Vec3 to);
        boolean blocked(Vec3 point);
        boolean supported(Vec3 point);
        boolean permitted(Vec3 from,Vec3 to);
        double minFeetY();
        double maxFeetY();
    }
    static Probe world(ListeningEntity mob){
        return new Probe(){
            public boolean stand(Vec3 p){return PursuerTerrain.flatAtHeight(mob,p,p,mob.getBbHeight());}
            public boolean flat(Vec3 a,Vec3 b){return PursuerTerrain.flatAtHeight(mob,a,b,mob.getBbHeight());}
            public boolean free(Vec3 a,Vec3 b){return PursuerTerrain.verticalSweep(mob,a,b);}
            public boolean blocked(Vec3 p){return PursuerTerrain.blockObstruction(mob,p);}
            public boolean supported(Vec3 p){return PursuerTerrain.supported(mob,p);}
            public boolean permitted(Vec3 a,Vec3 b){return mob.permittedLeg(a,b);}
            public double minFeetY(){return mob.level().getMinBuildHeight();}
            public double maxFeetY(){return mob.level().getMaxBuildHeight()-mob.getBbHeight();}
        };
    }
    private static boolean leg(Probe p,Vec3 a,Vec3 b){return p.free(a,b)&&p.permitted(a,b);}
    static Plan find(Vec3 from,Vec3 goal,boolean running,Probe p){
        if(goal==null||Math.abs(goal.y-from.y)<1.25)return null;
        // The creature can stop just off the integer centreline at a wall or cliff.
        // Try nearby supported centre-lines instead of rejecting the entire action.
        int x=(int)Math.round(from.x),z=(int)Math.round(from.z);
        var seeds=new ArrayList<Vec3>();
        for(int dx=-1;dx<=1;dx++)for(int dz=-1;dz<=1;dz++){
            Vec3 seed=new Vec3(x+dx,from.y,z+dz);
            if(p.flat(from,seed)&&p.stand(seed)&&p.permitted(from,seed))seeds.add(seed);
        }
        seeds.sort(java.util.Comparator.comparingDouble(from::distanceTo));
        Plan best=null;double bestScore=Double.POSITIVE_INFINITY;
        for(int i=0;i<Math.min(3,seeds.size());i++){
            var candidate=fromAligned(from,seeds.get(i),goal,running,p);
            if(candidate==null)continue;
            double score=cost(from,candidate)+candidate.landing().distanceTo(goal);
            if(score<bestScore){best=candidate;bestScore=score;}
        }
        return best;
    }
    private static Plan fromAligned(Vec3 from,Vec3 aligned,Vec3 goal,boolean running,Probe p){
        boolean ascending=goal.y>aligned.y;
        double initial=from.distanceTo(goal),best=Double.POSITIVE_INFINITY;
        Plan result=null;
        for(int[] dir:CARDINAL)for(int approach=0;approach<=4;approach++){
            Vec3 entry=aligned.add(dir[0]*approach,0,dir[1]*approach);
            if(!p.flat(aligned,entry)||!p.stand(entry)||!p.permitted(aligned,entry))break;
            Vec3 wall=entry.add(dir[0],0,dir[1]);
            if(ascending&&!p.blocked(wall))continue;
            for(int reach=2;reach<=(ascending?3:5);reach++){
                Vec3 top=entry.add(dir[0]*reach,0,dir[1]*reach);
                if(!ascending&&p.supported(top))continue;
                int maxHeight=(int)Math.floor(ascending?p.maxFeetY()-entry.y:entry.y-p.minFeetY());
                if(maxHeight<2)continue;
                int nearest=(int)Math.max(2,Math.min(maxHeight,Math.round(Math.abs(goal.y-entry.y))));
                // Try heights nearest the actual objective first. The dimension's
                // build range, actual clearance and landing support are the height limits.
                heights: for(int offset=0;offset<=maxHeight-2;offset++)for(int side=0;side<2;side++){
                    if(offset==0&&side==1)continue;
                    int height=nearest+(side==0?-offset:offset);
                    if(height<2||height>maxHeight)continue;
                    Vec3 landing=top.add(0,ascending?height:-height,0);
                    double distance=landing.distanceTo(goal);
                    if(distance+.25>=initial||!p.stand(landing))continue;
                    Vec3 corner=ascending?entry.add(0,height,0):top;
                    if(!leg(p,entry,corner)||!leg(p,corner,landing))continue;
                    Kind kind=ascending?(height<=DIRECT_LEAP_HEIGHT?Kind.LEAP:Kind.CLIMB):(running?Kind.DROP:Kind.DESCENT);
                    Vec3 contact=kind==Kind.CLIMB?wall.add(0,height-1,0):ascending?wall:null;
                    if(contact!=null&&!p.blocked(contact))continue;
                    Plan candidate=make(kind,from,aligned,entry,landing,contact);
                    double score=cost(from,candidate)+distance;
                    if(score<best){result=candidate;best=score;}
                    break heights;
                }
            }
        }
        return result;
    }
    static double cost(Vec3 from,Plan plan){
        double total=.75;
        Vec3 last=from;
        for(Phase phase:plan.phases()){
            total+=last.distanceTo(phase.end());
            last=phase.end();
        }
        return total;
    }
    // A native route may itself contain the very ledge the authored action
    // would traverse. Prefer the authored movement for that actual 2+ block leg.
    static boolean sameVerticalLeg(Plan plan,Vec3 from,Vec3 to){
        double dy=to.y-from.y,planned=plan.landing().y-plan.entry().y;
        return Math.abs(dy)>=1.25&&Math.signum(dy)==Math.signum(planned)
                &&Math.abs(from.y-plan.entry().y)<=.75&&Math.abs(to.y-plan.landing().y)<=.75
                &&Math.hypot(from.x-plan.entry().x,from.z-plan.entry().z)<=3.0
                &&Math.hypot(to.x-plan.landing().x,to.z-plan.landing().z)<=2.0;
    }
    /** Compare actual travel plus the remaining objective distance. A reachable
     * ordinary staircase is preferable to a gratuitous animation. */
    static boolean prefer(Vec3 from,Plan vertical,Vec3 goal,double ordinaryCost,double ordinaryRemaining,boolean ordinaryComplete){
        if(vertical==null)return false;
        if(!Double.isFinite(ordinaryCost))return true;
        double remaining=vertical.landing().distanceTo(goal);
        // Give a partial normal route a finite penalty instead of suppressing
        // all vertical candidates whenever a native path is returned.
        double score=ordinaryCost+ordinaryRemaining+(ordinaryComplete?0:2);
        return cost(from,vertical)+remaining+.15<score;
    }
    static float animationRate(Plan plan,int index){
        int clip=plan.phases().get(index).clip();
        if(clip==0)return 1f;
        int ticks=0;
        for(int i=index;i>=0&&plan.phases().get(i).clip()==clip;i--)ticks+=plan.phases().get(i).ticks();
        for(int i=index+1;i<plan.phases().size()&&plan.phases().get(i).clip()==clip;i++)ticks+=plan.phases().get(i).ticks();
        return PursuerAnimationCatalog.ticks(clip)/(float)Math.max(1,ticks);
    }
    private static Plan make(Kind kind,Vec3 from,Vec3 aligned,Vec3 entry,Vec3 landing,Vec3 wall){
        var phases=new ArrayList<Phase>();
        phases.add(new Phase(aligned,Math.max(1,(int)Math.ceil(from.distanceTo(aligned)/.10)),0,true));
        if(aligned.distanceTo(entry)>.001)
            phases.add(new Phase(entry,Math.max(1,(int)Math.ceil(aligned.distanceTo(entry)/(kind==Kind.DROP?.425:.10))),0,true));
        Vec3 crest=new Vec3(entry.x,landing.y,entry.z);
        int leap=PursuerAnimationCatalog.id("leap_up");
        if(kind==Kind.LEAP){
            phases.add(new Phase(crest,9,leap,false));
            phases.add(new Phase(landing,9,leap,false));
        }else if(kind==Kind.CLIMB){
            Vec3 grip=crest.add(0,-1,0);
            phases.add(new Phase(grip,Math.max(18,(int)Math.ceil(grip.distanceTo(entry)/RISE_STEP)),leap,false));
            phases.add(new Phase(grip,14,PursuerAnimationCatalog.id("ledge_grab"),false));
            int pull=PursuerAnimationCatalog.id("pull_up");
            phases.add(new Phase(crest,16,pull,false));
            phases.add(new Phase(landing,15,pull,false));
        }else{
            int clip=PursuerAnimationCatalog.id(kind==Kind.DROP?"drop_down":"deliberate_descent");
            Vec3 lip=new Vec3(landing.x,entry.y,landing.z);
            double depth=Math.abs(entry.y-landing.y);
            int approach=kind==Kind.DROP?Math.max(1,(int)Math.ceil(entry.distanceTo(lip)/.425)):
                    Math.max(24,(int)Math.ceil(entry.distanceTo(lip)/.175));
            int fall=kind==Kind.DROP?Math.max(10,(int)Math.ceil(depth/RUN_DROP_STEP)):
                    Math.max(54,(int)Math.ceil(depth/WALK_DESCENT_STEP));
            phases.add(new Phase(lip,approach,clip,false));
            phases.add(new Phase(landing,fall,clip,false));
        }
        return new Plan(kind,entry,landing,wall,List.copyOf(phases));
    }
}
