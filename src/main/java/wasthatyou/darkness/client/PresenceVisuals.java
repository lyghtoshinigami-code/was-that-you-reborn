package wasthatyou.darkness.client;

import java.util.Random;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.phys.Vec3;
import wasthatyou.darkness.AtmosphereRules;
import wasthatyou.darkness.DarknessDomain;
import wasthatyou.darkness.DarknessPayload;
import wasthatyou.darkness.DarknessRules;

/** Client-only visual feedback for the existing acoustic presence, not a physical entity. */
final class PresenceVisuals {
    private static final Random RANDOM=new Random();
    private static Vec3 origin;
    private static int remaining,cooldown;
    private static double shown;
    private PresenceVisuals(){}

    static void mark(double x,double y,double z){
        origin=new Vec3(x,y,z);
        remaining=45;
    }
    static void reset(){origin=null;remaining=cooldown=0;shown=0;}
    static double current(){return shown;}
    static void tick(DarknessPayload state,double exposure,boolean soundsEnabled){
        if(remaining>0)remaining--;
        if(cooldown>0)cooldown--;
        var p=Minecraft.getInstance().player;
        double nearby=0;
        if(p!=null&&remaining>0&&origin!=null){
            nearby=AtmosphereRules.proximity(p.position().distanceTo(origin),
                    Math.min(1.0,remaining/20.0));
        }
        if(state!=null&&state.active()){
            if(state.band()==DarknessDomain.SAFE)nearby=0;
            else if(!soundsEnabled){
                // Muting sounds must not remove visual feedback. In this case
                // use an explicitly virtual estimate from the encounter state.
                if(state.partialPresence())nearby=switch(state.band()){
                    case DarknessDomain.CLOSE->0.72;
                    case DarknessDomain.PERIPHERAL->0.38;
                    case DarknessDomain.DISTANT->0.12;
                    default->0.0;
                };
                else if(state.band()==DarknessDomain.DARK&&exposure>=130)
                    nearby=0.75;
            }
            double target=AtmosphereRules.vignette(state.light(),state.safeMin(),exposure,nearby,false);
            shown+=(target-shown)*(target>shown?0.10:0.16);
        }else shown*=0.75;
        if(shown<0.0005)shown=0;
    }

    static void onLightChange(DarknessPayload old,DarknessPayload next,boolean reduced){
        if(old==null||!old.active()||!next.active()||cooldown>0||
                old.light()>=old.safeMin()||next.light()<next.safeMin()||
                (old.exposure()<20&&!old.partialPresence()))return;
        var mc=Minecraft.getInstance();var p=mc.player;var level=mc.level;
        if(p==null||level==null||!p.isAlive()||p.isCreative()||p.isSpectator()||p.isSleeping())return;
        Vec3 center=origin;
        double near=remaining>0&&center!=null?AtmosphereRules.proximity(p.position().distanceTo(center),1):0;
        if(center==null||remaining<=0||p.position().distanceTo(center)>4.0||
                !level.hasChunkAt(BlockPos.containing(center.x,center.y,center.z))||
                !level.getBlockState(BlockPos.containing(center.x,center.y,center.z))
                    .getCollisionShape(level,BlockPos.containing(center.x,center.y,center.z)).isEmpty()){
            Vec3 look=p.getLookAngle();
            center=p.position().add(-look.x*0.8,0.9,-look.z*0.8);
        }
        // Single bounded burst on entering the safe band, not every light update.
        cooldown=60;
        int count=AtmosphereRules.dissipationCount(old.exposure(),near);
        if(reduced)count=Math.max(2,count/3);
        for(int i=0;i<count;i++){
            double a=RANDOM.nextDouble()*Math.PI*2,r=0.15+RANDOM.nextDouble()*0.55;
            double x=center.x+Math.cos(a)*r,y=center.y+RANDOM.nextDouble()*0.85,z=center.z+Math.sin(a)*r;
            BlockPos pos=BlockPos.containing(x,y,z);
            if(!level.hasChunkAt(pos)||!level.getBlockState(pos).getCollisionShape(level,pos).isEmpty())continue;
            level.addParticle(i%4==0?ParticleTypes.LARGE_SMOKE:ParticleTypes.SMOKE,
                x,y,z,Math.cos(a)*0.035,0.025+RANDOM.nextDouble()*0.055,Math.sin(a)*0.035);
        }
        remaining=0;origin=null;
    }
}
