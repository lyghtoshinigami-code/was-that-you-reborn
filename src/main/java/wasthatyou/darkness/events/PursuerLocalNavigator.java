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
    private static final int[] HEIGHTS={0,1,-1,-2,-3};
    private final ListeningEntity mob;
    private Cell lastVisited;
    private Vec3 lastPosition;
    private double observedTravel;
    private net.minecraft.server.level.ServerLevel memoryLevel;
    private PursuerSpatialStore store;
    private PursuerSpatialStore store(){
        if(!(mob.level() instanceof net.minecraft.server.level.ServerLevel level))return null;
        if(memoryLevel!=level||store==null){
            memoryLevel=level;store=PursuerSpatialStore.get(level);breakObservation();
        }
        return store;
    }
    private int nextPlan;
    PursuerLocalNavigator(ListeningEntity mob){this.mob=mob;}
    private Cell cell(Vec3 p){return new Cell((int)Math.round(p.x),Mth.ceil(p.y-1e-7),(int)Math.round(p.z));}
    private Vec3 point(Cell c){return PursuerTerrain.groundPoint(mob,new Vec3(c.x(),c.y(),c.z()));}
    void breakObservation(){lastVisited=null;lastPosition=null;observedTravel=0;}
    void recordPosition(){
        var saved=store();
        if(saved==null)return;
        Vec3 pos=mob.position();
        if(lastPosition!=null){
            Vec3 delta=pos.subtract(lastPosition);
            observedTravel+=delta.horizontalDistance();
            if(!PursuerSpatialMemory.continuous(delta.horizontalDistanceSqr(),delta.y)
                    ||observedTravel>1.8)breakObservation();
        }
        lastPosition=pos;
        if(mob.isInWater()||mob.isInLava()){breakObservation();return;}
        if(!mob.onGround())return; // connect only the confirmed takeoff and landing
        Cell c=cell(pos);
        if(c.equals(lastVisited)){
            if(Math.abs(pos.x-c.x())<=.32&&Math.abs(pos.z-c.z())<=.32)observedTravel=0;
            return;
        }
        Vec3 center=point(c);
        if(!PursuerTerrain.loaded(mob,center)){breakObservation();return;}
        // Merely crossing the rounding boundary is not a completed body-wide passage.
        if(Math.abs(pos.x-center.x)>.32||Math.abs(pos.z-center.z)>.32||Math.abs(pos.y-center.y)>.05
                ||!PursuerTerrain.supported(mob,center)||!PursuerTerrain.clear(mob,center))return;
        long now=memoryLevel.getGameTime();
        saved.memory.visit(c,now);
        if(lastVisited!=null)saved.memory.success(lastVisited,c,now);
        saved.setDirty();
        lastVisited=c;observedTravel=0;
    }
    void failed(Vec3 from,Vec3 to){
        var saved=store();
        if(saved!=null&&saved.memory.failure(cell(from),cell(to),memoryLevel.getGameTime()))saved.setDirty();
    }
    boolean retryLater(Vec3 from,Vec3 to){
        var saved=store();
        if(saved==null)return false;
        long now=memoryLevel.getGameTime();
        Cell a=cell(from),b=cell(to);
        return saved.memory.blocked(a,b,now)&&!saved.memory.canRecheck(a,b,now);
    }
    private boolean stance(Vec3 point){
        return PursuerTerrain.supported(mob,point)&&PursuerTerrain.clear(mob,point)
                &&PursuerTerrain.unoccupied(mob,point,point);
    }
    private boolean allowed(Vec3 from,Vec3 to,BiPredicate<Vec3,Vec3> light){
        return PursuerTerrain.passage(mob,from,to)&&light.test(from,to);
    }
    Path plan(Vec3 target,BiPredicate<Vec3,Vec3> permitted){
        if(mob.tickCount<nextPlan||!mob.onGround()||mob.isInWater()||mob.isInLava())return null;
        nextPlan=mob.tickCount+8;
        var saved=store();if(saved==null)return null;
        var memory=saved.memory;long now=memoryLevel.getGameTime();
        Cell start=cell(mob.position());
        Vec3 startPoint=point(start);
        // Seed from a reachable aligned stance, not a cell inside a trunk.
        if(!stance(startPoint)||!allowed(mob.position(),startPoint,permitted)){
            Cell best=null;double distance=Double.POSITIVE_INFINITY;
            for(int dx=-1;dx<=1;dx++)for(int dz=-1;dz<=1;dz++){
                Cell c=new Cell(start.x()+dx,start.y(),start.z()+dz);
                Vec3 p=point(c);double d=mob.position().distanceToSqr(p);
                if(d<distance&&stance(p)&&allowed(mob.position(),p,permitted)){best=c;distance=d;}
            }
            if(best==null)return null;
            start=best;startPoint=point(start);
        }
        final Cell origin=start;
        final Map<Cell,Vec3> points=new HashMap<>();
        final Map<Cell,Boolean> valid=new HashMap<>();
        points.put(start,startPoint);valid.put(start,true);
        PursuerExplorer.Terrain graph=from->{
            var result=new ArrayList<Cell>(4);
            Vec3 a=points.computeIfAbsent(from,this::point);
            for(int[] dir:DIRECTIONS)for(int dy:HEIGHTS){
                Cell to=new Cell(from.x()+dir[0],from.y()+dy,from.z()+dir[1]);
                if(Math.abs(to.y()-origin.y())>8)continue;
                Vec3 b=points.computeIfAbsent(to,this::point);
                if(!valid.computeIfAbsent(to,c->stance(b)))continue;
                // A current physical check can reopen a changed passage. Retain its
                // cost penalty until a real crossing confirms the change.
                if(memory.blocked(from,to,now)&&!memory.canRecheck(from,to,now))continue;
                if(allowed(a,b,permitted)){result.add(to);break;}
            }
            return result;
        };
        double yaw=Math.toRadians(mob.getYRot());
        java.util.function.ToIntFunction<Cell> visits=c->memory.visitWeight(c,now);
        java.util.function.ToDoubleBiFunction<Cell,Cell> costs=(a,b)->memory.cost(a,b,now);
        var plan=target==null?PursuerExplorer.explore(start,graph,visits,costs,BUDGET,-Math.sin(yaw),Math.cos(yaw)):
                PursuerExplorer.approach(start,graph,visits,costs,BUDGET,cell(target));
        if(plan.cells().isEmpty())return null;
        if(target!=null&&point(plan.cells().getLast()).distanceTo(target)>=mob.position().distanceTo(target)-.35)
            return null;
        var nodes=new ArrayList<Node>();
        int offset=(int)PursuerNavigationSize.nodeOffset(mob.getBbWidth());
        nodes.add(new Node(start.x()-offset,start.y(),start.z()-offset));
        for(Cell c:plan.cells())nodes.add(new Node(c.x()-offset,c.y(),c.z()-offset));
        Cell end=plan.cells().getLast();
        if(ListeningEntity.TRACE_MOTION)System.out.println("[WTY PURSUER LOCAL] expanded="+plan.expanded()+" nodes="+nodes.size()+" visited="+memory.visitCount()+" learnedEdges="+memory.edgeCount()+" end="+end);
        return new Path(nodes,new BlockPos(end.x()-offset,end.y(),end.z()-offset),
                target==null || end.equals(cell(target)));
    }
}
