package wasthatyou.darkness.events;

import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.level.Level;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.phys.Vec3;

/** One executor for paths from either planner. A probe is never a movement command. */
final class PursuerGroundNavigation extends GroundPathNavigation {
    private final ListeningEntity pursuer;
    PursuerGroundNavigation(ListeningEntity mob,Level level){
        super(mob,level);
        pursuer=mob;
    }
    @Override public void stop(){
        super.stop();
        hasDelayedRecomputation=false;
    }
    @Override protected Path createPath(Set<BlockPos> targets,int range,boolean above,int accuracy,float distance){
        if(!pursuer.v10Model()||path==null)return super.createPath(targets,range,above,accuracy,distance);
        // Vanilla may reuse the current path by comparing a prior probe's
        // targetPos. Keep an unrelated active patrol out of a sensory probe.
        Path committed=path;
        path=null;
        try{return super.createPath(targets,range,above,accuracy,distance);}
        finally{path=committed;}
    }
    @Override public void recomputePath(){
        // Vanilla's targetPos can belong to a rejected speculative path. V10 validates
        // the next two legs before each movement and replans from its actual objective.
        if(!pursuer.v10Model())super.recomputePath();
    }
    @Override public boolean canCutCorner(PathType type){
        return !pursuer.v10Model()&&super.canCutCorner(type);
    }
    @Override protected boolean canMoveDirectly(Vec3 from,Vec3 to){
        if(!pursuer.v10Model())return super.canMoveDirectly(from,to);
        return PursuerTerrain.unoccupied(pursuer,from,to)&&PursuerTerrain.flatClear(pursuer,from,to,true);
    }
    @Override protected double getGroundY(Vec3 point){
        return pursuer.v10Model()?PursuerTerrain.groundPoint(pursuer,point).y:super.getGroundY(point);
    }
    @Override public void tick(){
        // Vanilla may skip the landing node solely on matching X/Z during a fall.
        // Retain the node until real contact so it cannot turn in midair.
        if(pursuer.v10Model()&&!isDone()&&!pursuer.onGround()&&!pursuer.isInWater()
                &&!pursuer.isInLava())return;
        super.tick();
    }
    @Override protected void followThePath(){
        if(!pursuer.v10Model()||pursuer.isInWater()||pursuer.isInLava()){
            super.followThePath();return;
        }
        var active=getPath();
        if(active==null||active.isDone())return;
        Vec3 current=pursuer.position();
        int index=active.getNextNodeIndex();
        Vec3 next=PursuerTerrain.groundPoint(pursuer,active.getEntityPosAtNode(pursuer,index));
        Vec3 delta=next.subtract(current);
        maxDistanceToWaypoint=(float)PursuerNavigationSize.NODE_TOLERANCE;
        if(PursuerNavigationSize.arrived(delta.x,delta.y,delta.z)&&Math.abs(delta.y)<.06){
            boolean advance=true;
            if(index+1<active.getNodeCount()){
                Vec3 following=PursuerTerrain.groundPoint(pursuer,active.getEntityPosAtNode(pursuer,index+1));
                advance=PursuerTerrain.unoccupied(pursuer,current,following)
                        &&PursuerTerrain.passage(pursuer,current,following)
                        &&pursuer.permittedLeg(current,following);
            }
            if(advance){
                active.advance();
                // Only shorten a level run of nodes. Revalidate the whole swept
                // footprint, support and every light transition, including turns.
                if(!active.isDone())shortenFlatTurn(current,active);
            }
        }
        // ListeningEntity samples physical progress toward the node. Vanilla's
        // independent timeout can invalidate the route before that sample.
    }

    private void shortenFlatTurn(Vec3 current,Path active){
        int first=active.getNextNodeIndex();
        int limit=Math.min(first+8,active.getNodeCount()-1);
        int turn=-1,far=first;
        var a=active.getNode(first);
        for(int i=first+1;i<=limit;i++){
            var b=active.getNode(i);
            if(b.y!=a.y)break;
            if(i>first+1){
                var prev=active.getNode(i-1);
                if((prev.x-a.x)*(b.z-a.z)!=(prev.z-a.z)*(b.x-a.x)&&turn<0)turn=i;
            }
            far=i;
        }
        // Leave straight waypoints intact. They give us a new viewpoint just
        // beyond an obstruction, and keep per-tick revalidation local.
        if(turn<0)return;
        for(int i=far;i>=turn;i--){
            Vec3 goal=PursuerTerrain.groundPoint(pursuer,active.getEntityPosAtNode(pursuer,i));
            if(PursuerTerrain.unoccupied(pursuer,current,goal)&&PursuerTerrain.flatClear(pursuer,current,goal,true)
                    &&pursuer.permittedLeg(current,goal)){
                active.setNextNodeIndex(i);
                return;
            }
        }
    }
}
