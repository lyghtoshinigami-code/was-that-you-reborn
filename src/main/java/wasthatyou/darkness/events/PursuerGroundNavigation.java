package wasthatyou.darkness.events;

import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.phys.Vec3;

/** Native ground A* with V10-specific waypoint arrival and shortcut rules. */
final class PursuerGroundNavigation extends GroundPathNavigation {
    private final ListeningEntity pursuer;
    PursuerGroundNavigation(ListeningEntity mob,Level level){
        super(mob,level);
        pursuer=mob;
    }
    @Override public boolean canCutCorner(PathType type){
        return !pursuer.v10Model()&&super.canCutCorner(type);
    }
    @Override protected boolean canMoveDirectly(Vec3 from,Vec3 to){
        if(!pursuer.v10Model())return super.canMoveDirectly(from,to);
        return PursuerTerrain.flatClear(pursuer,from,to,true);
    }
    @Override protected void followThePath(){
        if(!pursuer.v10Model()||pursuer.isInWater()||pursuer.isInLava()){
            super.followThePath();return;
        }
        var active=getPath();
        if(active==null||active.isDone())return;
        Vec3 current=pursuer.position();
        Vec3 next=PursuerTerrain.groundPoint(pursuer,active.getEntityPosAtNode(pursuer,active.getNextNodeIndex()));
        Vec3 delta=next.subtract(current);
        // A large body must actually arrive at the center of a passage before turning.
        // The native width-derived acceptance radius skips too early at tight corners.
        maxDistanceToWaypoint=(float)PursuerNavigationSize.NODE_TOLERANCE;
        if(PursuerNavigationSize.arrived(delta.x,delta.y,delta.z)){
            // Do not leave a corner until the next body-wide leg is actually clear.
            boolean advance=true;
            if(active.getNextNodeIndex()+1<active.getNodeCount()){
                Vec3 following=PursuerTerrain.groundPoint(pursuer,active.getEntityPosAtNode(pursuer,active.getNextNodeIndex()+1));
                if(Math.abs(following.y-current.y)<=0.05)
                    advance=PursuerTerrain.flatClear(pursuer,current,following,false);
            }
            if(advance)active.advance();
        }
        doStuckDetection(getTempMobPos());
    }
}
