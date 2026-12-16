package wasthatyou.darkness.client;

import java.util.*;
import net.fabricmc.fabric.api.client.particle.v1.ParticleFactoryRegistry;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.*;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.level.ClipContext;
import wasthatyou.darkness.events.*;

/** Render pass captures transforms only. The client tick is the sole FX emitter. */
final class ManifestationEffects {
    static final String[] BONES={"left_hand","right_hand","left_forearm","right_forearm","left_hoof","right_hoof","head","chest"};
    private static final String[] CUES={"intrusion","extraction","unfolding","revelation","finalization"};
    private static final Map<UUID,Session> sessions=new HashMap<>();
    private static final Map<UUID,Pose> poses=new HashMap<>();
    private static ClientLevel world;
    private static final SpriteSet[] sprites=new SpriteSet[4];
    private record Pose(int age,Vec3[] points){}
    private static final class Session{
        final List<Particle> live=new ArrayList<>();
        final List<SoundInstance> audio=new ArrayList<>();
        int last=-1;
        void clear(Minecraft mc){live.forEach(Particle::remove);audio.forEach(mc.getSoundManager()::stop);}
    }
    static void initialize(){
        register(0,ManifestationParticles.SHADOW_MIST);
        register(1,ManifestationParticles.VOID_ASH);
        register(2,ManifestationParticles.SHADOW_TENDRIL);
        register(3,ManifestationParticles.CONTACT_DUST);
        ClientTickEvents.END_CLIENT_TICK.register(ManifestationEffects::tick);
        ClientPlayConnectionEvents.DISCONNECT.register((h,mc)->reset(mc));
    }
    private static void register(int kind,SimpleParticleType type){
        ParticleFactoryRegistry.getInstance().register(type,set->{
            sprites[kind]=set;
            return (option,level,x,y,z,dx,dy,dz)->new ShadowParticle(level,set,kind,new Vec3(x,y,z),new Vec3(dx,dy,dz));
        });
    }
    static void capture(ListeningEntity mob,PursuerModel model){
        Vec3[] points=new Vec3[BONES.length];
        for(int i=0;i<BONES.length;i++){
            var bone=model.getAnimationProcessor().getBone(BONES[i]);
            if(bone!=null){var v=bone.getWorldPosition();Vec3 at=new Vec3(v.x,v.y,v.z);
                if(Double.isFinite(at.x)&&Double.isFinite(at.y)&&Double.isFinite(at.z)&&at.distanceToSqr(mob.position())<64)points[i]=at;}
        }
        poses.put(mob.getUUID(),new Pose(mob.manifestationAge(),points));
    }
    private static void reset(Minecraft mc){sessions.values().forEach(s->s.clear(mc));sessions.clear();poses.clear();world=null;}
    private static void tick(Minecraft mc){
        if(mc.level!=world){reset(mc);world=mc.level;}
        if(world==null||mc.player==null||mc.isPaused())return;
        Set<UUID> active=new HashSet<>();
        for(var entity:world.entitiesForRendering()){
            if(!(entity instanceof ListeningEntity mob)||!mob.v10Manifesting()||!mob.isAlive())continue;
            UUID id=mob.getUUID();active.add(id);
            int age=mob.manifestationAge();
            Session s=sessions.computeIfAbsent(id,k->new Session());
            if(age<=s.last)continue;
            int before=s.last;s.last=age;
            s.live.removeIf(p->!p.isAlive());
            s.audio.removeIf(a->!mc.getSoundManager().isActive(a));
            double distance=mc.player.distanceTo(mob);
            // Late observers never replay old cues. Tolerate a short network update jump.
            for(int t=Math.max(before+1,age-2);t<=age;t++){
                int cue=ManifestationTimeline.cue(t);
                if(cue>=0&&distance<40&&DarknessClient.terrorSoundsEnabled())sound(mc,s,mob,cue);
            }
            if(distance>=48)continue;
            double lod=distance<16?1:distance<32?0.55:0.2;
            var setting=mc.options.particles().get();
            if(setting==ParticleStatus.DECREASED)lod*=0.55;
            if(setting==ParticleStatus.MINIMAL)lod*=0.12;
            int n=(int)Math.floor(ManifestationTimeline.density(age)*lod+world.random.nextFloat());
            n=ManifestationTimeline.allowance(s.live.size(),n);
            Pose pose=poses.get(id);
            Vec3[] bones=pose!=null&&Math.abs(age-pose.age)<=4?pose.points:null;
            for(int i=0;i<n;i++)emit(mc,s,mob,age,bones);
        }
        sessions.entrySet().removeIf(e->{if(active.contains(e.getKey()))return false;e.getValue().clear(mc);return true;});
        poses.keySet().retainAll(active);
    }
    private static void sound(Minecraft mc,Session s,ListeningEntity mob,int cue){
        s.audio.forEach(mc.getSoundManager()::stop);s.audio.clear();
        float[] gains={0.65f,0.75f,0.55f,0.43f,0.28f};
        float[] pitches={0.66f,0.72f,0.82f,0.67f,0.9f};
        var sound=new SimpleSoundInstance(ResourceLocation.fromNamespaceAndPath("was-that-you","manifestation."+CUES[cue]),
            SoundSource.HOSTILE,gains[cue],pitches[cue],RandomSource.create(),false,0,
            SoundInstance.Attenuation.LINEAR,mob.getX(),mob.getY()+0.5,mob.getZ(),false);
        s.audio.add(sound);mc.getSoundManager().play(sound);
    }
    private static Vec3 pick(Vec3[] points,int i,Vec3 fallback){return points!=null&&points[i]!=null?points[i]:fallback;}
    private static void emit(Minecraft mc,Session s,ListeningEntity mob,int age,Vec3[] points){
        var r=world.random;int phase=ManifestationTimeline.phase(age);
        Vec3 origin=mob.position(),chest=pick(points,7,origin.add(0,1,0));
        Vec3 hand=pick(points,phase==0?0:r.nextInt(2),origin);
        int type;Vec3 at,v;
        if(phase==0){
            type=0;at=hand.add((r.nextDouble()-.5)*1.8,0.06+r.nextDouble()*0.22,(r.nextDouble()-.5)*1.8);
            at=new Vec3(at.x,Math.max(origin.y+0.05,at.y),at.z);
            v=new Vec3((r.nextDouble()-.5)*0.035,0.012+r.nextDouble()*0.018,(r.nextDouble()-.5)*0.035);
        }else if(phase==1&&r.nextBoolean()){
            type=1;at=chest.add((r.nextDouble()-.5)*3,r.nextDouble()*1.6,(r.nextDouble()-.5)*3);
            v=chest.subtract(at).scale(0.075);
        }else if(phase==2&&r.nextBoolean()){
            if(points==null)return;
            Vec3 limb=points[new int[]{0,1,4,5}[r.nextInt(4)]];if(limb==null)return;
            var hit=world.clip(new ClipContext(limb.add(0,0.15,0),limb.add(0,-0.65,0),ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,mob));
            if(hit.getType()==HitResult.Type.MISS)return;
            type=3;at=hit.getLocation().add(0,0.05,0);v=new Vec3((r.nextDouble()-.5)*0.13,0.035+r.nextDouble()*0.04,(r.nextDouble()-.5)*0.13);
        }else if(phase==1||phase==2){
            if(points==null)return;
            Vec3 limb=pick(points,r.nextBoolean()?2:3,hand);
            type=2;at=limb.add((r.nextDouble()-.5)*0.22,0,(r.nextDouble()-.5)*0.22);
            v=chest.subtract(limb).scale(0.045).add(0,0.018,0);
        }else{
            type=0;at=pick(points,phase==4?6:7,chest).add((r.nextDouble()-.5)*0.9,0,(r.nextDouble()-.5)*0.9);
            v=new Vec3((r.nextDouble()-.5)*0.055,0.035,(r.nextDouble()-.5)*0.055);
        }
        if(sprites[type]==null||!world.hasChunkAt(net.minecraft.core.BlockPos.containing(at)))return;
        Particle particle=new ShadowParticle(world,sprites[type],type,at,v);
        s.live.add(particle);mc.particleEngine.add(particle);
    }
    private static final class ShadowParticle extends TextureSheetParticle {
        private final float opacity;
        private final int kind;
        ShadowParticle(ClientLevel world,SpriteSet set,int kind,Vec3 at,Vec3 v){
            super(world,at.x,at.y,at.z);this.kind=kind;
            xd=v.x;yd=v.y;zd=v.z;friction=kind==1?0.98f:0.92f;gravity=kind==3?0.28f:0;hasPhysics=false;
            lifetime=switch(kind){case 0->20+random.nextInt(17);case 1->10+random.nextInt(12);case 2->8+random.nextInt(10);default->8+random.nextInt(8);};
            quadSize=(switch(kind){case 0->0.45f;case 1->0.075f;case 2->0.24f;default->0.13f;})*(0.65f+random.nextFloat()*0.8f);
            opacity=(kind==0?0.42f:0.7f)*(0.55f+random.nextFloat()*0.45f);
            setAlpha(0);pickSprite(set);
            if(kind==2){roll=random.nextFloat()*6.28f;oRoll=roll;}
        }
        @Override public void tick(){super.tick();float t=age/(float)lifetime;setAlpha(opacity*Math.min(1,t*6)*Math.max(0,1-t));if(kind==2){oRoll=roll;roll+=0.035f;}}
        @Override public ParticleRenderType getRenderType(){return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;}
    }
}
