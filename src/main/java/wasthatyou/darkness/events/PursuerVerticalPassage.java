package wasthatyou.darkness.events;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.phys.Vec3;

/** A bounded, fully checked climb or descent in Minecraft block coordinates. */
final class PursuerVerticalPassage {
    static final int MAX_LEAP=2, MAX_CLIMB=4, MAX_DESCENT=10, RETRY_TICKS=30;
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
    }
    static Probe world(ListeningEntity mob){
        return new Probe(){
            public boolean stand(Vec3 p){return PursuerTerrain.flatAtHeight(mob,p,p,mob.getBbHeight());}
            public boolean flat(Vec3 a,Vec3 b){return PursuerTerrain.flatAtHeight(mob,a,b,mob.getBbHeight());}
            public boolean free(Vec3 a,Vec3 b){return PursuerTerrain.verticalSweep(mob,a,b);}
            public boolean blocked(Vec3 p){return PursuerTerrain.blockObstruction(mob,p);}
            public boolean supported(Vec3 p){return PursuerTerrain.supported(mob,p);}
            public boolean permitted(Vec3 a,Vec3 b){return mob.permittedLeg(a,b);}
        };
    }
    private static boolean leg(Probe p,Vec3 a,Vec3 b){return p.free(a,b)&&p.permitted(a,b);}
    static Plan find(Vec3 from,Vec3 goal,Probe p){
        if(goal==null||Math.abs(goal.y-from.y)<1.25)return null;
        Vec3 aligned=new Vec3(Math.rint(from.x),from.y,Math.rint(from.z));
        if(!p.flat(from,aligned)||!p.stand(aligned)||!p.permitted(from,aligned))return null;
        boolean ascending=goal.y>aligned.y;
        double initial=from.distanceTo(goal),best=initial;
        Plan result=null;
        for(int[] dir:CARDINAL)for(int approach=0;approach<=2;approach++){
            Vec3 entry=aligned.add(dir[0]*approach,0,dir[1]*approach);
            if(!p.flat(aligned,entry)||!p.stand(entry)||!p.permitted(aligned,entry))break;
            Vec3 wall=entry.add(dir[0],0,dir[1]);
            if(ascending&&!p.blocked(wall))continue;
            for(int reach=2;reach<=(ascending?3:5);reach++){
                Vec3 top=entry.add(dir[0]*reach,0,dir[1]*reach);
                if(!ascending&&p.supported(top))continue;
                for(int height=2;height<=(ascending?MAX_CLIMB:MAX_DESCENT);height++){
                    Vec3 landing=top.add(0,ascending?height:-height,0);
                    double distance=landing.distanceTo(goal);
                    if(distance+.25>=initial||distance>=best||!p.stand(landing))continue;
                    Vec3 corner=ascending?entry.add(0,height,0):top;
                    if(!leg(p,entry,corner)||!leg(p,corner,landing))continue;
                    // A selected connection is a real edge, not a jump on ordinary ground.
                    Kind kind=ascending?(height<=MAX_LEAP?Kind.LEAP:Kind.CLIMB):(height<=3?Kind.DROP:Kind.DESCENT);
                    result=make(kind,from,aligned,entry,landing,ascending?wall:null);
                    best=distance;
                }
            }
        }
        return result;
    }
    private static Plan make(Kind kind,Vec3 from,Vec3 aligned,Vec3 entry,Vec3 landing,Vec3 wall){
        var phases=new ArrayList<Phase>();
        phases.add(new Phase(aligned,Math.max(1,(int)Math.ceil(from.distanceTo(aligned)/.10)),0,true));
        if(aligned.distanceTo(entry)>.001)
            phases.add(new Phase(entry,Math.max(1,(int)Math.ceil(aligned.distanceTo(entry)/.10)),0,true));
        Vec3 crest=new Vec3(entry.x,landing.y,entry.z);
        int leap=PursuerAnimationCatalog.id("leap_up");
        if(kind==Kind.LEAP){
            phases.add(new Phase(crest,9,leap,false));
            phases.add(new Phase(landing,9,leap,false));
        }else if(kind==Kind.CLIMB){
            Vec3 grip=crest.add(0,-1,0);
            phases.add(new Phase(grip,18,leap,false));
            phases.add(new Phase(grip,14,PursuerAnimationCatalog.id("ledge_grab"),false));
            int pull=PursuerAnimationCatalog.id("pull_up");
            phases.add(new Phase(crest,16,pull,false));
            phases.add(new Phase(landing,15,pull,false));
        }else{
            int clip=PursuerAnimationCatalog.id(kind==Kind.DROP?"drop_down":"deliberate_descent");
            int approach=kind==Kind.DROP?14:24;
            phases.add(new Phase(new Vec3(landing.x,entry.y,landing.z),approach,clip,false));
            phases.add(new Phase(landing,PursuerAnimationCatalog.ticks(clip)-approach,clip,false));
        }
        return new Plan(kind,entry,landing,wall,List.copyOf(phases));
    }
}
