package wasthatyou.darkness.events;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** The terrain contract is shared by native paths, the local graph and actual steering.
 * Entities stay dynamic. The vanilla collision resolver always executes the movement. */
final class PursuerTerrain {
    private static final double EPS = 1.0e-7;
    private PursuerTerrain(){}

    private static AABB body(ListeningEntity mob,Vec3 feet){
        return mob.getBoundingBox().move(feet.subtract(mob.position()));
    }

    static boolean loaded(ListeningEntity mob,Vec3 feet){
        return loaded(mob,body(mob,feet));
    }

    private static boolean loaded(ListeningEntity mob,AABB box){
        var level=mob.level();
        if(box.minY<level.getMinBuildHeight()||box.maxY>level.getMaxBuildHeight())return false;
        for(int x=Mth.floor(box.minX)>>4;x<=Mth.floor(box.maxX-EPS)>>4;x++)
            for(int z=Mth.floor(box.minZ)>>4;z<=Mth.floor(box.maxZ-EPS)>>4;z++)
                if(!level.hasChunk(x,z))return false;
        return true;
    }

    // Integer path Y is the top of the supporting voxel. A bottom slab at y=5
    // therefore belongs to node 6, with physical feet at 5.5. An empty column
    // under one side must not pull a 2-wide body through the opposite side.
    static Vec3 groundPoint(ListeningEntity mob,Vec3 node){
        AABB box=body(mob,node);
        if(!loaded(mob,box)||mob.level().getFluidState(BlockPos.containing(node)).is(FluidTags.WATER))return node;
        double y=Math.ceil(node.y-EPS);
        AABB below=new AABB(box.minX,y-1,box.minZ,box.maxX,y,box.maxZ);
        double top=Double.NEGATIVE_INFINITY;
        for(var shape:mob.level().getBlockCollisions(mob,below)){
            top=Math.max(top,shape.max(Direction.Axis.Y));
            if(top>=y)break;
        }
        // Leave an unsupported sample in place. Never silently descend another node.
        return !Double.isFinite(top)||top>=y?new Vec3(node.x,y,node.z):new Vec3(node.x,top,node.z);
    }

    private static boolean noLava(ListeningEntity mob,AABB box){
        BlockPos.MutableBlockPos cursor=new BlockPos.MutableBlockPos();
        for(int x=Mth.floor(box.minX);x<=Mth.floor(box.maxX-EPS);x++)
            for(int z=Mth.floor(box.minZ);z<=Mth.floor(box.maxZ-EPS);z++)
                for(int y=Mth.floor(box.minY);y<=Mth.floor(box.maxY-EPS);y++)
                    if(mob.level().getFluidState(cursor.set(x,y,z)).is(FluidTags.LAVA))return false;
        return true;
    }

    private static boolean empty(ListeningEntity mob,AABB box){
        return loaded(mob,box)&&!mob.level().getBlockCollisions(mob,box).iterator().hasNext()&&noLava(mob,box);
    }

    /** Full collision volume for one axis-aligned, unsupported movement leg. */
    static boolean verticalSweep(ListeningEntity mob,Vec3 from,Vec3 to){
        AABB swept=body(mob,from).expandTowards(to.subtract(from));
        if(!empty(mob,swept)||!mob.level().getEntityCollisions(mob,swept).isEmpty())return false;
        BlockPos.MutableBlockPos cursor=new BlockPos.MutableBlockPos();
        for(int x=Mth.floor(swept.minX);x<=Mth.floor(swept.maxX-EPS);x++)
            for(int z=Mth.floor(swept.minZ);z<=Mth.floor(swept.maxZ-EPS);z++)
                for(int y=Mth.floor(swept.minY);y<=Mth.floor(swept.maxY-EPS);y++)
                    if(mob.level().getFluidState(cursor.set(x,y,z)).is(FluidTags.WATER))return false;
        return true;
    }
    static boolean blockObstruction(ListeningEntity mob,Vec3 feet){
        AABB at=body(mob,feet);
        return loaded(mob,at)&&mob.level().getBlockCollisions(mob,at).iterator().hasNext();
    }
    static boolean clear(ListeningEntity mob,Vec3 feet){
        return empty(mob,body(mob,feet));
    }

    // Separate the two actual hoof contacts from the body's square envelope.
    // Neutral rig centers in blocks, Minecraft local forward uses -model Z.
    static int hoofContacts(ListeningEntity mob,Vec3 feet){
        int contacts=0;
        double angle=-Math.toRadians(mob.yBodyRot);
        for(double side:new double[]{-.565,.564}){
            // The quarter-foot patches avoid counting an outer AABB corner.
            boolean on=false;
            for(double dx:new double[]{-.10,.10})for(double dz:new double[]{-.20,0,.20}){
                Vec3 local=new Vec3(side+dx,0,.06+dz).yRot((float)angle);
                Vec3 sample=feet.add(local);
                AABB patch=new AABB(sample.x-.045,feet.y-.055,sample.z-.045,
                        sample.x+.045,feet.y,sample.z+.045);
                if(loaded(mob,patch)&&noLava(mob,patch)&&mob.level().getBlockCollisions(mob,patch).iterator().hasNext())on=true;
            }
            if(on)contacts++;
        }
        return contacts;
    }

    static boolean bodySupported(ListeningEntity mob,Vec3 feet){
        AABB b=body(mob,feet);
        AABB contact=new AABB(b.minX,b.minY-.02,b.minZ,b.maxX,b.minY,b.maxZ);
        return loaded(mob,contact)&&mob.level().getBlockCollisions(mob,contact).iterator().hasNext();
    }

    static boolean supported(ListeningEntity mob,Vec3 feet){
        return mob.v10Model()&&!PursuerTraversalRules.small(mob.traversalStage())?
                hoofContacts(mob,feet)>0:bodySupported(mob,feet);
    }

    static boolean stable(ListeningEntity mob,Vec3 feet){
        if(!clear(mob,feet)||!supported(mob,feet))return false;
        double r=Math.max(0.1,mob.getBbWidth()*0.5-0.15);
        for(double x:new double[]{-r,r})for(double z:new double[]{-r,r}){
            double px=feet.x+x,pz=feet.z+z;
            AABB patch=new AABB(px-0.05,feet.y-0.16,pz-0.05,px+0.05,feet.y,pz+0.05);
            if(mob.level().getFluidState(BlockPos.containing(px,feet.y-0.08,pz)).is(FluidTags.LAVA)
                    ||!mob.level().getBlockCollisions(mob,patch).iterator().hasNext())return false;
        }
        return true;
    }

    static java.util.List<Vec3> floors(ListeningEntity mob,Vec3 desired,int maxBelow,int maxAbove){
        double offset=PursuerNavigationSize.nodeOffset(mob.getBbWidth());
        double x=Math.round(desired.x-offset)+offset,z=Math.round(desired.z-offset)+offset;
        int y=Mth.ceil(desired.y-EPS);
        var result=new java.util.ArrayList<Vec3>();
        for(int delta:PursuerRoutePolicy.floorOffsets(maxBelow,maxAbove)){
            Vec3 node=new Vec3(x,y+delta,z);
            if(!loaded(mob,node))continue;
            Vec3 feet=groundPoint(mob,node);
            if(!supported(mob,feet)||!clear(mob,feet))continue;
            if(result.stream().noneMatch(previous->previous.distanceToSqr(feet)<0.01))result.add(feet);
            if(result.size()>=2)break;
        }
        return result;
    }

    /** Two validated, overlapping boxes cover a cardinal one-cell leg exactly.
     * Steps additionally need clearance above takeoff or down the landing column. */
    static boolean passage(ListeningEntity mob,Vec3 from,Vec3 to){
        double dy=to.y-from.y;
        if(dy>mob.maxUpStep()+EPS||dy< -PursuerRoutePolicy.ORDINARY_DROP_BLOCKS-EPS)return false;
        if(Math.abs(dy)>EPS){
            Vec3 low=dy>0?from:to;
            if(!empty(mob,body(mob,low).expandTowards(0,Math.abs(dy),0)))return false;
        }
        double dx=Math.abs(to.x-from.x),dz=Math.abs(to.z-from.z);
        if(Math.min(dx,dz)<EPS&&Math.max(dx,dz)<mob.getBbWidth())return true;
        double high=Math.max(from.y,to.y);
        return flatClear(mob,new Vec3(from.x,high,from.z),new Vec3(to.x,high,to.z),Math.max(dx,dz)>1.5);
    }

    // Only entities which Minecraft treats as collision shapes (e.g. boats).
    // Ordinary mobs remain pushable. A temporary blockage is never a map fact.
    static boolean unoccupied(ListeningEntity mob,Vec3 from,Vec3 to){
        AABB swept=body(mob,from).expandTowards(to.subtract(from));
        var solids=mob.level().getEntityCollisions(mob,swept);
        if(solids.isEmpty())return true;
        if(from.y!=to.y)return false;
        for(var shape:solids)if(intersects(mob,from,to,shape))return false;
        return true;
    }

    private static boolean intersects(ListeningEntity mob,Vec3 from,Vec3 to,net.minecraft.world.phys.shapes.VoxelShape shape){
        double r=mob.getBbWidth()*.5;
        for(AABB obstacle:shape.toAabbs()){
            AABB forbidden=obstacle.inflate(r,0,r).expandTowards(0,-mob.getBbHeight(),0).deflate(EPS);
            if(forbidden.contains(from)||forbidden.contains(to)||forbidden.clip(from,to).isPresent())return true;
        }
        return false;
    }

    static boolean flatClear(ListeningEntity mob,Vec3 from,Vec3 to,boolean requireSupport){
        if(Math.abs(from.y-to.y)>0.05)return false;
        Vec3 delta=to.subtract(from);
        AABB box=body(mob,from);
        AABB swept=box.expandTowards(delta);
        if(!loaded(mob,swept))return false;
        // Test the actual swept rectangle against individual voxel components.
        // A diagonal's enclosing box alone would incorrectly seal clear corners.
        for(var shape:mob.level().getBlockCollisions(mob,swept))
            if(intersects(mob,from,to,shape))return false;
        int count=Math.max(1,Mth.ceil(delta.length()/.35));
        for(int i=1;i<=count;i++){
            Vec3 sample=from.lerp(to,i/(double)count);
            if(!noLava(mob,body(mob,sample))||requireSupport&&!supported(mob,sample))return false;
        }
        return true;
    }

    /** Conservative rectangular sweep for a level traversal at a specified footprint height.
     * Full loaded footprint, solid entity shapes, lava, water and corner support are checked. */
    static boolean flatStanding(ListeningEntity mob,Vec3 from,Vec3 to){
        return flatFootprint(mob,from,to,PursuerNavigationSize.WIDTH,PursuerNavigationSize.HEIGHT);
    }
    static boolean flatCrawl(ListeningEntity mob,Vec3 from,Vec3 to){
        return flatFootprint(mob,from,to,PursuerTraversalRules.CRAWL_WIDTH,PursuerTraversalRules.CRAWL_HEIGHT);
    }
    static boolean flatAtHeight(ListeningEntity mob,Vec3 from,Vec3 to,double height){
        return flatFootprint(mob,from,to,mob.getBbWidth(),height);
    }
    private static boolean flatFootprint(ListeningEntity mob,Vec3 from,Vec3 to,double width,double height){
        if(Math.abs(from.y-to.y)>.001||height<=0||width<=0)return false;
        double r=width*.5;
        AABB start=new AABB(from.x-r,from.y,from.z-r,from.x+r,from.y+height,from.z+r);
        AABB swept=start.expandTowards(to.subtract(from));
        if(!empty(mob,swept)||!mob.level().getEntityCollisions(mob,swept).isEmpty())return false;
        int samples=Math.max(1,Mth.ceil(from.distanceTo(to)/.25));
        for(int i=0;i<=samples;i++){
            Vec3 q=from.lerp(to,i/(double)samples);
            for(double dx:new double[]{-r+.08,r-.08})for(double dz:new double[]{-r+.08,r-.08}){
                Vec3 corner=q.add(dx,0,dz);
                if(mob.level().getFluidState(BlockPos.containing(corner)).is(FluidTags.WATER))return false;
                AABB support=new AABB(corner.x-.035,q.y-.06,corner.z-.035,corner.x+.035,q.y,corner.z+.035);
                if(!loaded(mob,support)||!mob.level().getBlockCollisions(mob,support).iterator().hasNext()
                        ||!noLava(mob,support))return false;
            }
        }
        return true;
    }
}
