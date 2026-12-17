package wasthatyou.darkness.events;

import net.minecraft.world.phys.Vec3;

/** Server trajectory for the single V10 jump. Distances are in blocks. */
final class PursuerVerticalPassage {
    private PursuerVerticalPassage(){}
    static final int CLIP=PursuerAnimationCatalog.id("leap_impact");
    // Root compression ends at ~0.7s. Contact precedes maximum squash at 1.9s.
    static final int TAKEOFF=14, CONTACT=37, END=PursuerAnimationCatalog.ticks(CLIP);
    static final int RETRY_TICKS=30;
    interface Probe {
        boolean stand(Vec3 point);
        boolean free(Vec3 from,Vec3 to);
        boolean permitted(Vec3 from,Vec3 to);
        double minFeetY();
        double maxFeetY();
    }
    static Probe world(ListeningEntity mob){
        return new Probe(){
            public boolean stand(Vec3 p){return PursuerTerrain.flatAtHeight(mob,p,p,mob.getBbHeight());}
            public boolean free(Vec3 a,Vec3 b){return PursuerTerrain.verticalSweep(mob,a,b);}
            public boolean permitted(Vec3 a,Vec3 b){return mob.permittedLeg(a,b);}
            public double minFeetY(){return mob.level().getMinBuildHeight();}
            public double maxFeetY(){return mob.level().getMaxBuildHeight()-mob.getBbHeight();}
        };
    }

    record Plan(Vec3 entry,Vec3 landing,double lift,boolean steep,int subdivisions){
        Vec3 point(int tick,int sub){
            double t=(tick-1-TAKEOFF+sub/(double)subdivisions)/(CONTACT-TAKEOFF);
            if(t<=0)return entry;
            if(t>=1)return landing;
            double dy=landing.y-entry.y;
            // At a vertical face, clear the lip before moving across it.
            double xz=steep?Math.clamp((t-.28)/.44,0,1):t;
            double rise=steep?(dy>0?Math.min(1,t/.26):Math.max(0,(t-.74)/.26)):t;
            double y=entry.y+dy*rise+4*t*(1-t)*lift;
            return new Vec3(entry.x+(landing.x-entry.x)*xz,y,entry.z+(landing.z-entry.z)*xz);
        }
        boolean clear(Probe p){
            Vec3 a=entry;
            for(int tick=TAKEOFF+1;tick<=CONTACT;tick++)for(int sub=1;sub<=subdivisions;sub++){
                Vec3 b=point(tick,sub);
                if(!p.free(a,b)||!p.permitted(a,b))return false;
                a=b;
            }
            return true;
        }
    }
    static Plan find(Vec3 from,Vec3 goal,boolean running,Probe p){
        if(goal==null||!Double.isFinite(from.distanceTo(goal))||from.distanceTo(goal)<.01
                ||goal.y<p.minFeetY()||goal.y>p.maxFeetY()||!p.stand(from))return null;
        double dx=goal.x-from.x,dz=goal.z-from.z,h=Math.hypot(dx,dz);
        // Leave space for the target. Also try the exact objective and nearby
        // block centres for narrow platforms, corners and occupied destinations.
        Vec3 near=running&&h>4?goal.add(-dx/h*1.8,0,-dz/h*1.8):goal;
        Vec3 centre=new Vec3(Math.rint(goal.x),goal.y,Math.rint(goal.z));
        var candidates=new java.util.LinkedHashSet<Vec3>();
        candidates.add(near);candidates.add(goal);candidates.add(centre);
        for(int x=-1;x<=1;x++)for(int z=-1;z<=1;z++)candidates.add(centre.add(x,0,z));
        for(Vec3 end:candidates){
            if(end.distanceTo(goal)>=from.distanceTo(goal)||!p.stand(end)||!p.permitted(end,end))continue;
            double dy=Math.abs(end.y-from.y),span=Math.hypot(end.x-from.x,end.z-from.z);
            double room=p.maxFeetY()-Math.max(from.y,end.y);
            double arc=Math.min(room,1.25+Math.sqrt(span)*.45);
            for(int mode=0;mode<4;mode++){
                boolean steep=(mode&1)!=0;
                if(steep&&dy<.01)continue;
                double lift=mode<2?arc:Math.min(room,.45);
                if(mode>=2&&lift==arc||lift<=0&&dy<.01)continue;
                double travel=(steep?span/.44+dy/.26:span+dy)+4*lift;
                int steps=Math.max(1,(int)Math.ceil(travel/((CONTACT-TAKEOFF)*.65)));
                Plan plan=new Plan(from,end,lift,steep,steps);
                if(plan.clear(p))return plan;
            }
        }
        return null;
    }
    static boolean sameVerticalLeg(Plan plan,Vec3 from,Vec3 to){
        return Math.abs(to.y-from.y)>=1.25&&from.distanceTo(plan.entry())<=3&&to.distanceTo(plan.landing())<=2;
    }
    static boolean prefer(Vec3 from,Plan plan,Vec3 goal,double cost,double remaining,boolean complete){
        return plan!=null&&(!complete||from.distanceTo(plan.landing())+plan.landing().distanceTo(goal)+1<cost+remaining);
    }
}
