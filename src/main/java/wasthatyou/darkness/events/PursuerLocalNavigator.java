package wasthatyou.darkness.events;

import java.util.*;
import java.util.function.BiPredicate;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;
import wasthatyou.darkness.events.PursuerExplorer.Cell;

/** Local terrain graph, built from the actual collision shapes rather than block names.
 * Native Path/MoveControl still execute the route with ordinary Minecraft physics.
 */
final class PursuerLocalNavigator {
    private static final int[][] DIRECTIONS={{1,0},{0,1},{-1,0},{0,-1}};
    private static final int BUDGET=192;
    private final ListeningEntity mob;
    private final LinkedHashMap<Cell,Integer> visits=new LinkedHashMap<>();
    private final LinkedHashMap<Edge,Integer> blocked=new LinkedHashMap<>();
    private record Edge(Cell from,Cell to){}
    private Cell lastVisited;
    private int nextPlan;
    PursuerLocalNavigator(ListeningEntity mob){this.mob=mob;}
    private Cell cell(Vec3 p){return new Cell((int)Math.round(p.x),Mth.floor(p.y+0.01),(int)Math.round(p.z));}
    private Vec3 point(Cell c){return PursuerTerrain.groundPoint(mob,new Vec3(c.x(),c.y(),c.z()));}
    void recordPosition(){
        if(!mob.onGround())return;
        Cell c=cell(mob.position());
        if(c.equals(lastVisited))return;
        lastVisited=c;
        visits.merge(c,1,(a,b)->Math.min(12,a+b));
        while(visits.size()>512)visits.remove(visits.keySet().iterator().next());
    }
    void failed(Vec3 from,Vec3 to){
        Cell a=cell(from),b=cell(to);
        if(a.equals(b))return;
        blocked.put(new Edge(a,b),mob.tickCount+400);
        while(blocked.size()>96)blocked.remove(blocked.keySet().iterator().next());
    }
    private boolean allowed(Vec3 from,Vec3 to,BiPredicate<Vec3,Vec3> light){
        if(!PursuerTerrain.clear(mob,to)||!PursuerTerrain.supported(mob,to))return false;
        double dy=to.y-from.y;
        if(dy>1.001||dy< -1.001)return false;
        double height=Math.max(from.y,to.y);
        Vec3 raisedFrom=new Vec3(from.x,height,from.z),raisedTo=new Vec3(to.x,height,to.z);
        if(!PursuerTerrain.clear(mob,raisedFrom)||!PursuerTerrain.clear(mob,raisedTo))return false;
        if(!PursuerTerrain.flatClear(mob,raisedFrom,raisedTo,false))return false;
        return light.test(from,raisedFrom)&&light.test(raisedFrom,raisedTo)&&light.test(raisedTo,to);
    }
    Path plan(Vec3 target,BiPredicate<Vec3,Vec3> permitted){
        if(mob.tickCount<nextPlan||!mob.onGround()||mob.isInWater()||mob.isInLava())return null;
        nextPlan=mob.tickCount+8;
        blocked.entrySet().removeIf(e->e.getValue()<=mob.tickCount);
        recordPosition();
        Cell start=cell(mob.position());
        Vec3 startPoint=point(start);
        // Seed from a reachable aligned stance, not a cell inside a trunk.
        if(!allowed(mob.position(),startPoint,permitted)){
            Cell best=null;double distance=Double.POSITIVE_INFINITY;
            for(int dx=-1;dx<=1;dx++)for(int dz=-1;dz<=1;dz++){
                Cell c=new Cell(start.x()+dx,start.y(),start.z()+dz);
                Vec3 p=point(c);double d=mob.position().distanceToSqr(p);
                if(d<distance&&allowed(mob.position(),p,permitted)){best=c;distance=d;}
            }
            if(best==null)return null;
            start=best;startPoint=point(start);
        }
        final Cell origin=start;
        final Map<Cell,Vec3> points=new HashMap<>();
        final Map<Cell,Boolean> valid=new HashMap<>();
        points.put(start,startPoint);
        PursuerExplorer.Terrain graph=from->{
            var result=new ArrayList<Cell>(4);
            Vec3 a=points.computeIfAbsent(from,this::point);
            for(int[] dir:DIRECTIONS)for(int dy:new int[]{0,1,-1}){
                Cell to=new Cell(from.x()+dir[0],from.y()+dy,from.z()+dir[1]);
                if(Math.abs(to.y()-origin.y())>8||blocked.containsKey(new Edge(from,to)))continue;
                Vec3 b=points.computeIfAbsent(to,this::point);
                if(!valid.computeIfAbsent(to,c->PursuerTerrain.clear(mob,b)&&PursuerTerrain.supported(mob,b)))continue;
                if(allowed(a,b,permitted)){result.add(to);break;}
            }
            return result;
        };
        double yaw=Math.toRadians(mob.getYRot());
        var plan=target==null?PursuerExplorer.explore(start,graph,visits,BUDGET,-Math.sin(yaw),Math.cos(yaw)):
                PursuerExplorer.approach(start,graph,visits,BUDGET,cell(target));
        if(plan.cells().isEmpty())return null;
        var nodes=new ArrayList<Node>();
        int offset=(int)PursuerNavigationSize.nodeOffset(mob.getBbWidth());
        nodes.add(new Node(start.x()-offset,start.y(),start.z()-offset));
        for(Cell c:plan.cells())nodes.add(new Node(c.x()-offset,c.y(),c.z()-offset));
        Cell end=plan.cells().getLast();
        if(ListeningEntity.TRACE_MOTION)System.out.println("[WTY PURSUER LOCAL] expanded="+plan.expanded()+" nodes="+nodes.size()+" visited="+visits.size()+" blocked="+blocked.size()+" end="+end);
        return new Path(nodes,new BlockPos(end.x()-offset,end.y(),end.z()-offset),true);
    }
}
