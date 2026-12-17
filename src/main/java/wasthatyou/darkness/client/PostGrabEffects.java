package wasthatyou.darkness.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.*;
import net.minecraft.core.particles.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import wasthatyou.darkness.events.ListeningEntity;
import static wasthatyou.darkness.events.PostGrab.*;
import java.util.*;

final class PostGrabEffects {
    private PostGrabEffects(){}
    private static final Map<ListeningEntity,Integer> seen=new WeakHashMap<>();
    private static final Map<ListeningEntity,List<SoundInstance>> playing=new WeakHashMap<>();
    private static ListeningEntity owner;
    private static int scene,t;
    private static float fade,volume=1;
    static boolean active(){return owner!=null&&!owner.isRemoved()&&owner.grabScene()!=0
        &&Minecraft.getInstance().player!=null&&Minecraft.getInstance().player.getVehicle()==owner;}
    static boolean highlight(){return active()&&DarknessClient.grabVisuals();}
    static float gain(){return active()?volume:1;}
    static float shake(){
        return scene==ROAR?Math.max(0,1-Math.abs(t-PEAK)/6f)*1.5f:
            scene==FACE?.085f*(float)(1+Math.sin(t*.28)):0;
    }
    private static float sat(float f){return Math.max(0,Math.min(1,f));}
    static void tick(Minecraft mc){
        if(mc.isPaused())return;
        owner=null;
        playing.entrySet().removeIf(e->{
            if(e.getKey().level()==mc.level&&!e.getKey().isRemoved()&&e.getKey().grabScene()!=0)return false;
            e.getValue().forEach(mc.getSoundManager()::stop);return true;
        });
        if(mc.level==null||mc.player==null){seen.clear();return;}
        if(mc.player.getVehicle() instanceof ListeningEntity m&&m.grabPlayer()==mc.player.getId()&&m.grabScene()!=0){
            owner=m;scene=m.grabScene();t=m.grabAge();
            switch(scene){
                case FACE -> {fade=.25f*sat(t/14f);volume=1-.55f*sat(t/24f);}
                case ROAR -> {fade=.17f*sat(1-Math.abs(t-PEAK)/10f);volume=1-.78f*sat(1-Math.abs(t-PEAK)/16f);}
                case BLACKOUT -> {fade=.84f*sat(t/14f)*(1-.5f*sat((t-54)/11f));volume=1-sat((t-14)/14f);}
                case RELEASE -> {fade=Math.max(0,fade-.03f);volume=Math.min(1,volume+.04f);}
            }
        }else{fade=0;volume=1;}
        for(var entity:mc.level.entitiesForRendering()){
            if(!(entity instanceof ListeningEntity mob))continue;
            if(mob.grabScene()==0){seen.remove(mob);continue;}
            int id=mob.grabScene(),age=mob.grabAge();
            Integer previous=seen.put(mob,(id<<8)|age);
            int start=previous==null||previous>>8!=id?Math.max(0,age-2):(previous&255)+1;
            for(int i=Math.max(start,age-4);i<=age;i++)event(mc,mob,id,i);
        }
    }
    private static void sound(Minecraft mc,ListeningEntity mob,String key,Vec3 p,float gain,float pitch){
        if(!DarknessClient.terrorSoundsEnabled())return;
        var sound=new SimpleSoundInstance(ResourceLocation.fromNamespaceAndPath("was-that-you",key),
            SoundSource.MASTER,gain,pitch,RandomSource.create(),false,0,SoundInstance.Attenuation.LINEAR,p.x,p.y,p.z,false);
        mc.getSoundManager().play(sound);
        playing.computeIfAbsent(mob,k->new ArrayList<>()).add(sound);
    }
    private static void puff(Minecraft mc,ParticleOptions type,Vec3 p,int count,double spread){
        var r=mc.level.random;
        for(int i=0;i<count;i++)mc.level.addParticle(type,p.x,p.y,p.z,
            r.nextGaussian()*spread,.012+r.nextDouble()*spread,r.nextGaussian()*spread);
    }
    private static void event(Minecraft mc,ListeningEntity mob,int id,int i){
        Vec3 nose=mob.grabPoint(1),hand=mob.grabPoint(0);
        if(id==FACE){
            if(i==4||i==34)sound(mc,mob,"darkness.scatter.breath",nose,.65f,.65f);
            if(i==10)sound(mc,mob,"darkness.scatter.creak",hand,.35f,.7f);
            if(i==22||i==45)sound(mc,mob,"pursuer.v10.jaw_impact",nose,.24f,.85f);
            if(i==6||i==54)sound(mc,mob,"darkness.scatter.chain",hand,.26f,.62f);
            if(i==14||i==30||i==47)puff(mc,ParticleTypes.CLOUD,nose,2,.012);
        }else if(id==ROAR){
            if(i==2)sound(mc,mob,"darkness.scatter.breath",nose,.65f,.8f);
            if(i==PEAK){
                sound(mc,mob,"darkness.boundary_roar",nose,1f,.94f);
                sound(mc,mob,"darkness.boundary_roar",nose,.42f,.57f);
                puff(mc,ParticleTypes.POOF,nose,8,.065);
                puff(mc,ParticleTypes.CLOUD,nose,6,.04);
                for(int k=2;k<=3;k++)puff(mc,new DustParticleOptions(new org.joml.Vector3f(.34f,.30f,.26f),.75f),mob.grabPoint(k),6,.045);
                Vec3 d=mob.getLookAngle();
                mc.level.addParticle(ParticleTypes.GUST,nose.x,nose.y,nose.z,d.x*.07,0,d.z*.07);
            }
            if(i==PEAK+5)sound(mc,mob,"darkness.boundary_roar",nose,.21f,.78f);
        }else if(id==BLACKOUT){
            if(i==3)sound(mc,mob,"darkness.scatter.breath",nose,.07f,.6f);
            if(i==12||i==26||i==40||i==54)puff(mc,ParticleTypes.SMOKE,nose,3,.02);
        }else if(id==RELEASE){
            if(i==13||i==16||i==19||i==22)sound(mc,mob,"darkness.scatter.creak",hand,.21f,.75f+i*.02f);
            if(i==24||i==36)sound(mc,mob,"darkness.scatter.chain",hand,.3f,.82f);
        }
    }
    static void render(GuiGraphics g,String mode){
        if(!active()||mode.equals("off")||fade<=0)return;
        int w=g.guiWidth(),h=g.guiHeight();
        float strength=mode.equals("full")?fade:Math.min(.18f,fade*.4f);
        if(scene==BLACKOUT&&mode.equals("full"))GrabDesaturation.apply();
        for(int i=0;i<24;i++){
            int x=w*i/62,y=h*i/62;
            int color=(int)(255*strength/24)<<24;
            g.fill(0,0,w,y,color);g.fill(0,h-y,w,h,color);
            g.fill(0,y,x,h-y,color);g.fill(w-x,y,w,h-y,color);
        }
    }
}
