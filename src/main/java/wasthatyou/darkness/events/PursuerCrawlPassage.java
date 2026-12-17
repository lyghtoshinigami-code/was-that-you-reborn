package wasthatyou.darkness.events;

import java.util.*;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;

/** Mixed standing/crawl routes, checked against the same loaded block geometry. */
final class PursuerCrawlPassage {
    private PursuerCrawlPassage(){}
    record Plan(List<Vec3> approach,List<Vec3> low,Vec3 end,Vec3 destination,double cost,
                double remaining,boolean complete,boolean fast,boolean endsStanding){
        Vec3 entry(){return approach.isEmpty()?low.getFirst():approach.getLast();}
        Vec3 exit(){return low.getLast();}
    }
    private record Leg(PursuerLowRoute.Cell from,PursuerLowRoute.Cell to,boolean low){}
    static Plan find(ListeningEntity mob,Vec3 target,boolean fast){return find(mob,target,fast,false);}
    static Plan find(ListeningEntity mob,Vec3 target,boolean fast,boolean alreadyLow){
        Vec3 from=mob.position();
        if(target==null||!mob.onGround()||Math.abs(target.y-from.y)>1.35)return null;
        final double y=from.y;
        Vec3 flatTarget=new Vec3(target.x,y,target.z);
        if(!alreadyLow&&PursuerTerrain.flatStanding(mob,from,flatTarget)&&mob.permittedLeg(from,flatTarget))return null;
        int x=(int)Math.round(from.x),z=(int)Math.round(from.z);
        var seeds=new ArrayList<PursuerLowRoute.Seed>();
        var standing=new HashMap<PursuerLowRoute.Cell,Boolean>();
        var legs=new HashMap<Leg,Boolean>();
        java.util.function.Function<PursuerLowRoute.Cell,Vec3> point=c->new Vec3(c.x(),y,c.z());
        for(int dx=-1;dx<=1;dx++)for(int dz=-1;dz<=1;dz++){
            var c=new PursuerLowRoute.Cell(x+dx,z+dz);Vec3 at=point.apply(c);
            if((alreadyLow?PursuerTerrain.flatCrawl(mob,from,at):PursuerTerrain.flatStanding(mob,from,at))
                    &&mob.permittedLeg(from,at))
                seeds.add(new PursuerLowRoute.Seed(c,from.distanceTo(at)));
        }
        seeds.sort(Comparator.comparingDouble(PursuerLowRoute.Seed::cost));
        var result=PursuerLowRoute.find(seeds,target.x,target.z,alreadyLow,new PursuerLowRoute.Terrain(){
            public boolean standing(PursuerLowRoute.Cell c){
                return standing.computeIfAbsent(c,k->PursuerTerrain.flatStanding(mob,point.apply(k),point.apply(k)));
            }
            public boolean leg(PursuerLowRoute.Cell a,PursuerLowRoute.Cell b,boolean small){
                return legs.computeIfAbsent(new Leg(a,b,small),k->{
                    Vec3 p=point.apply(a),q=point.apply(b);
                    return (small?PursuerTerrain.flatCrawl(mob,p,q):PursuerTerrain.flatStanding(mob,p,q))
                        &&mob.permittedLeg(p,q);
                });
            }
        });
        if(result==null)return null;
        var approach=new ArrayList<Vec3>();var low=new ArrayList<Vec3>();
        boolean entered=false,endsStanding=false;
        for(var step:result.steps()){
            Vec3 at=point.apply(step.cell());
            if(step.low()){
                entered=true;low.add(at);
            }else if(!entered)approach.add(at);
            else{endsStanding=true;break;}
        }
        if(low.isEmpty()||!alreadyLow&&approach.isEmpty())return null;
        // Keep intermediate corners. The executor may only skip an actually clear leg.
        Vec3 end=point.apply(result.steps().getLast().cell());
        return new Plan(List.copyOf(approach),List.copyOf(low),end,target,
            result.cost(),result.remaining(),result.complete(),fast,endsStanding);
    }
    static boolean prefer(ListeningEntity mob,Plan low,Path ordinary,Vec3 target){
        if(low==null)return false;
        double cost=Double.POSITIVE_INFINITY,remaining=Double.POSITIVE_INFINITY;
        boolean complete=false;
        if(ordinary!=null&&!ordinary.isDone()&&ordinary.getNodeCount()>0){
            cost=0;Vec3 p=mob.position();
            for(int i=ordinary.getNextNodeIndex();i<ordinary.getNodeCount();i++){
                Vec3 next=PursuerTerrain.groundPoint(mob,ordinary.getEntityPosAtNode(mob,i));
                cost+=next.distanceTo(p);p=next;
            }
            remaining=p.distanceTo(target);
            complete=ordinary.canReach()&&remaining<=1.6;
        }
        return PursuerLowRoute.prefer(low.complete(),low.cost(),low.remaining(),complete,cost,remaining);
    }
}
