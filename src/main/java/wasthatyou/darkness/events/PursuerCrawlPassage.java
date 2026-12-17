package wasthatyou.darkness.events;

import net.minecraft.world.phys.Vec3;

/** A bounded, cardinal, level passage. Ordinary navigation keeps ownership until it fails. */
final class PursuerCrawlPassage {
    private PursuerCrawlPassage(){}
    record Plan(Vec3 entry,Vec3 exit,boolean fast){}
    private static final int[][] DIRECTIONS={{1,0},{-1,0},{0,1},{0,-1}};
    static Plan find(ListeningEntity mob,Vec3 target,boolean fast){
        Vec3 from=mob.position();
        Vec3 center=new Vec3(Math.rint(from.x),from.y,Math.rint(from.z));
        if(!mob.onGround()||!PursuerTerrain.flatAtHeight(mob,from,center,PursuerNavigationSize.HEIGHT)
                ||!mob.permittedLeg(from,center))return null;
        double initial=from.distanceTo(target),best=initial;
        Plan result=null;
        for(int[] direction:DIRECTIONS)for(int approach=0;approach<=2;approach++){
            Vec3 entry=center.add(direction[0]*approach,0,direction[1]*approach);
            if(!PursuerTerrain.flatAtHeight(mob,from,entry,PursuerNavigationSize.HEIGHT)
                    ||!mob.permittedLeg(from,entry))break;
            Vec3 prev=entry;
            boolean constrained=false;
            for(int length=1;length<=PursuerTraversalRules.MAX_LENGTH;length++){
                Vec3 next=entry.add(direction[0]*length,0,direction[1]*length);
                if(!PursuerTerrain.flatAtHeight(mob,prev,next,PursuerTraversalRules.CRAWL_HEIGHT)
                        ||!mob.permittedLeg(prev,next))break;
                constrained|=!PursuerTerrain.flatAtHeight(mob,prev,next,PursuerNavigationSize.HEIGHT);
                double distance=next.distanceTo(target);
                boolean exit=PursuerTerrain.flatAtHeight(mob,next,next,PursuerNavigationSize.HEIGHT);
                if(PursuerTraversalRules.useful(constrained,exit,initial,distance)&&distance<best){
                    best=distance;result=new Plan(entry,next,fast);
                }
                // First open region ends this low passage, not a long crawl on flat ground.
                if(constrained&&exit)break;
                prev=next;
            }
        }
        return result;
    }
}
