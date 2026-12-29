package wasthatyou.darkness.client;

import java.util.Random;
import java.util.ArrayDeque;
import java.util.List;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LightLayer;
import wasthatyou.darkness.ScatteredSounds;
import wasthatyou.darkness.PursuitCadence;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import wasthatyou.darkness.DarknessRules;
import wasthatyou.darkness.DarknessDomain;
import wasthatyou.darkness.TerrorCues;

/** Local game ambience only; never accesses microphone or speech. */
final class TerrorFeedback {
    private static final Random RANDOM=new Random();
    private static List<ScatteredSounds.Cue> schedule;
    private static int nextCue, previous, beatDelay, foregroundTicks, manifestationTick;
    private static int band=DarknessDomain.SAFE,tolerance=3,safeMin=12,peak,partialDelay,repelDelay;
    private static boolean partial,repelFading;
    private static SimpleSoundInstance beat, finale, repelled, intro, introEchoA, introEchoB;
    private static int introTicks;
    private static SoundEvent introEvent;
    private static final ArrayDeque<List<SimpleSoundInstance>> scattered = new ArrayDeque<>();
    private static TensionLoop tension, overtone;
    private static final PursuitCadence gait=new PursuitCadence();
    private static final ArrayDeque<List<SimpleSoundInstance>> movement=new ArrayDeque<>();
    private static boolean positionKnown;
    private static double lastX,lastZ,walkingAngle;
    private TerrorFeedback() {}

    private static SimpleSoundInstance play(SoundEvent event,float pitch,float volume){
        var sound=SimpleSoundInstance.forUI(event,pitch,volume);
        Minecraft.getInstance().getSoundManager().play(sound);
        return sound;
    }
    private static void stop(SoundInstance sound) {
        if(sound!=null) Minecraft.getInstance().getSoundManager().stop(sound);
    }
    private static void clearScattered(){
        while(!scattered.isEmpty())scattered.removeFirst().forEach(TerrorFeedback::stop);
    }
    private static void stopMovementSounds(){
        while(!movement.isEmpty())movement.removeFirst().forEach(TerrorFeedback::stop);
    }
    private static void clearMovement(){
        stopMovementSounds();gait.reset();positionKnown=false;
    }
    private static int lightAt(double x,double y,double z){
        var level=Minecraft.getInstance().level;
        if(level==null)return 15;
        BlockPos pos=BlockPos.containing(x,y,z);
        if(!level.hasChunkAt(pos))return 15;
        return DarknessRules.effectiveLight(level.getBrightness(LightLayer.BLOCK,pos),
            level.getBrightness(LightLayer.SKY,pos),level.getDayTime());
    }
    private static int localLight(){
        var p=Minecraft.getInstance().player;
        return p==null?15:Math.max(lightAt(p.getX(),p.getY(),p.getZ()),
            lightAt(p.getX(),p.getEyeY(),p.getZ()));
    }
    private static boolean originAllowed(double x,double y,double z){
        int light=lightAt(x,y,z);
        return light<=tolerance&&light<safeMin;
    }
    private static void tickMovement(int exposure,boolean full){
        var client=Minecraft.getInstance();
        var p=client.player;
        if(p==null || full&&!TerrorCues.presenceAllowed(exposure,manifestationTick))return;
        double x=p.getX(),z=p.getZ();
        double dx=positionKnown?x-lastX:0,dz=positionKnown?z-lastZ:0;
        if(!positionKnown)walkingAngle=RANDOM.nextDouble()*Math.PI*2;
        positionKnown=true;lastX=x;lastZ=z;
        double speed=Math.hypot(dx,dz);
        if(speed>0.04 && speed<=1.5){
            double behind=Math.atan2(-dz,-dx);
            double delta=Math.atan2(Math.sin(behind-walkingAngle),Math.cos(behind-walkingAngle));
            walkingAngle+=delta*0.26;
        }
        boolean wasRunning=gait.running();
        double observed=speed>1.5?speed:Math.max(speed,Math.min(p.getDeltaMovement().horizontalDistance(),1.5));
        boolean step=gait.tick(observed,p.isSprinting(),RANDOM.nextInt(3)-1);
        boolean running=gait.running();
        if(wasRunning!=running)stopMovementSounds();
        if(!step)return;
        double angle=walkingAngle+(RANDOM.nextBoolean()?0.16:-0.16);
        double distance=full?(running?0.72:0.90):(running?1.60:2.20);
        double sx=x+Math.cos(angle)*distance,sz=z+Math.sin(angle)*distance;
        if(!originAllowed(sx,p.getY(),sz)||!originAllowed(sx,p.getEyeY(),sz)){
            if(full)return;
            boolean found=false;
            for(int i=1;i<=6;i++){
                double a=angle+i*Math.PI/3;
                sx=x+Math.cos(a)*distance;sz=z+Math.sin(a)*distance;
                if(originAllowed(sx,p.getY(),sz)&&originAllowed(sx,p.getEyeY(),sz)){
                    found=true;break;
                }
            }
            if(!found)return;
        }
        // Lower pitch adds weight without stacking additional impacts.
        float pitch=running?0.99f+RANDOM.nextFloat()*0.06f:0.73f+RANDOM.nextFloat()*0.07f;
        float base=running?0.67f:0.61f;
        float volume=Math.min(0.82f,base*(1.0f+0.22f*(float)TerrorCues.climax(exposure)))*(full?1.0f:0.65f);
        var group=List.of(spatial("heavy_step",volume,pitch,sx,p.getY(),sz),
            spatial("heavy_chain",volume*0.16f,pitch*0.95f,sx,p.getY(),sz));
        while(movement.size()>=2)movement.removeFirst().forEach(TerrorFeedback::stop);
        movement.addLast(group);
        group.forEach(client.getSoundManager()::play);
        PresenceVisuals.mark(sx,p.getY()+0.8,sz);
    }
    private static void playScattered(ScatteredSounds.Cue cue,int exposure){
        if(cue.kind()==ScatteredSounds.Kind.HEAVY_STEP ||
                cue.kind()==ScatteredSounds.Kind.FOOTSTEP || cue.kind()==ScatteredSounds.Kind.WOOD)return; // all footsteps use custom adaptive lane
        var client=Minecraft.getInstance();
        if(client.player==null)return;
        var p=client.player;
        double x=p.getX()+Math.cos(cue.angle())*cue.distance();
        double y=cue.kind()==ScatteredSounds.Kind.HEAVY_STEP?p.getY():p.getEyeY()+cue.height();
        double z=p.getZ()+Math.sin(cue.angle())*cue.distance();
        if(localLight()!=0 || !originAllowed(x,y,z))return;
        if(DarknessClient.psychologicalMode()){
            var sound=new SimpleSoundInstance(cueId(cue.kind().id),SoundSource.AMBIENT,cue.volume(),cue.pitch(),RandomSource.create(),false,0,SoundInstance.Attenuation.LINEAR,x,y,z,false);
            while(scattered.size()>=2)scattered.removeFirst().forEach(TerrorFeedback::stop);
            scattered.addLast(List.of(sound));client.getSoundManager().play(sound);return;
        }
        if(cue.kind().foreground())foregroundTicks=22;
        var group=new java.util.ArrayList<SimpleSoundInstance>();
        group.add(spatial(cue.kind().id,TerrorCues.foregroundGain(cue.volume(),exposure),cue.pitch(),x,y,z));
        if(ScatteredSounds.chainPair(cue))
            group.add(spatial("heavy_chain",ScatteredSounds.chainVolume(cue),cue.pitch()*0.95f,x,y,z));
        // Paired step and chain are one group; preserve a second independent cue.
        while(scattered.size()>=2)scattered.removeFirst().forEach(TerrorFeedback::stop);
        scattered.addLast(List.copyOf(group));
        group.forEach(client.getSoundManager()::play);
        if(cue.kind().foreground())PresenceVisuals.mark(x,y,z);
    }
    /** A separate short encounter, independent of accumulated fatal exposure. */
    private static void tickPeripheral(){
        if(--partialDelay>0)return;
        var client=Minecraft.getInstance();
        var p=client.player;
        if(p==null)return;
        boolean distant=band==DarknessDomain.DISTANT;
        partialDelay=distant?80+RANDOM.nextInt(41):35+RANDOM.nextInt(31);
        double angle=RANDOM.nextDouble()*Math.PI*2;
        for(int i=0;i<8;i++){
            double a=angle+i*Math.PI/4;
            double distance=distant?6.0+RANDOM.nextDouble()*4.0:2.5+RANDOM.nextDouble()*2.5;
            double x=p.getX()+Math.cos(a)*distance,z=p.getZ()+Math.sin(a)*distance;
            if(!originAllowed(x,p.getY(),z)||!originAllowed(x,p.getEyeY(),z))continue;
            String key=distant||RANDOM.nextBoolean()?"heavy_step":"breath";
            double y=key.equals("heavy_step")?p.getY():p.getEyeY();
            var sound=spatial(key,distant?0.22f:0.38f,0.76f+RANDOM.nextFloat()*0.10f,x,y,z);
            while(scattered.size()>=2)scattered.removeFirst().forEach(TerrorFeedback::stop);
            scattered.addLast(List.of(sound));
            client.getSoundManager().play(sound);
            PresenceVisuals.mark(x,y,z);
            break;
        }
    }
    static void abstractPulse(wasthatyou.darkness.PresencePulsePayload cue){
        var mc=Minecraft.getInstance();var p=mc.player;
        if(p==null||!p.isAlive()||p.isSpectator()||p.isCreative()||p.isSleeping()||!Float.isFinite(cue.gain()))return;
        if(p.position().distanceToSqr(new net.minecraft.world.phys.Vec3(cue.x(),cue.y(),cue.z()))>18*18)return;
        var kind=wasthatyou.darkness.OmnipresenceSoundscape.Cue.fromId(cue.kind());
        if(kind==null||!Double.isFinite(cue.x())||!Double.isFinite(cue.y())||!Double.isFinite(cue.z()))return;
        var id=ResourceLocation.fromNamespaceAndPath("was-that-you","darkness.omnipresence."+kind.key);
        if(kind==wasthatyou.darkness.OmnipresenceSoundscape.Cue.BREATH&&customNamespace()!=null)
            id=ResourceLocation.fromNamespaceAndPath("wty_darkness_audio","darkness.scatter.breath");
        var sound=new SimpleSoundInstance(id,SoundSource.AMBIENT,Math.max(0,Math.min(.30f,cue.gain())),
            kind.pitch(RANDOM.nextFloat()),RandomSource.create(),false,0,SoundInstance.Attenuation.LINEAR,
            cue.x(),cue.y(),cue.z(),false);
        mc.getSoundManager().play(sound);
    }
    private static SimpleSoundInstance spatial(String key,float volume,float pitch,double x,double y,double z){
        return new SimpleSoundInstance(cueId(key),
            SoundSource.MASTER,volume,pitch,RandomSource.create(),false,0,
            SoundInstance.Attenuation.NONE,x,y,z,false);
    }
    private static String customNamespace(){
        var resources=Minecraft.getInstance().getResourceManager();
        String ns="wty_darkness_audio";
        if(resources.getResource(ResourceLocation.fromNamespaceAndPath(ns,"v4.marker")).isPresent()
                && resources.getResource(ResourceLocation.fromNamespaceAndPath(ns,"sounds/darkness/tension/strings.ogg")).isPresent()
                && resources.getResource(ResourceLocation.fromNamespaceAndPath(ns,"sounds/darkness/adaptive/step_01.ogg")).isPresent()
                && resources.getResource(ResourceLocation.fromNamespaceAndPath(ns,"sounds/darkness/adaptive/repel_roar.ogg")).isPresent())return ns;
        return null;
    }
    private static ResourceLocation cueId(String key){
        String ns=customNamespace();
        boolean custom=key.equals("heavy_step")||key.equals("breath")||key.equals("growl")||key.equals("presence");
        return ResourceLocation.fromNamespaceAndPath(custom?"wty_darkness_audio":"was-that-you","darkness.scatter."+key);
    }
    private static SoundEvent layerSound(boolean upper){
        String ns=customNamespace();
        if(upper && ns!=null)return SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(ns,"darkness.tension.strings"));
        return SoundEvents.BEACON_AMBIENT;
    }
    private static void stopLowTension(){
        if(tension!=null){tension.finish();stop(tension);tension=null;}
    }
    private static void stopTension(){
        stopLowTension();
        if(overtone!=null){overtone.finish();stop(overtone);overtone=null;}
    }

    private static final class TensionLoop extends AbstractTickableSoundInstance {
        private float desired;
        private float desiredPitch=0.55f;
        private final boolean upper;
        private int fadeRemaining,fadeDuration;
        private float fadeStart;
        void fadeOut(int ticks){fadeOut(ticks,1.0f);}
        void fadeOut(int ticks,float gain){
            if(isStopped())return;
            fadeStart=volume*gain;
            fadeRemaining=fadeDuration=Math.max(1,ticks);
        }
        TensionLoop(boolean upper){
            // Low, sustained vanilla hum, kept separate from music/world ducking.
            super(layerSound(upper), SoundSource.MASTER, RandomSource.create());
            this.upper=upper;
            looping=true; delay=0; relative=true;
            attenuation=SoundInstance.Attenuation.NONE;
            volume=upper?0.02f:0.035f; pitch=upper?1.0f:0.55f;
        }
        void update(int exposure,float residual){
            desired=(float)(upper?TerrorCues.overtoneGain(exposure):TerrorCues.tensionGain(exposure))*residual;
            if(foregroundTicks>0 && !upper)desired*=0.40f;
            if(introTicks>0)desired*=0.08f;
            desiredPitch=upper?1.0f:0.55f+0.12f*(float)TerrorCues.tremor(exposure);
        }
        @Override public void tick(){
            if(fadeDuration>0){
                volume=fadeStart*(float)TerrorCues.fadeGain(--fadeRemaining,fadeDuration);
                if(fadeRemaining<=0)finish();
                return;
            }
            volume+=(desired-volume)*0.12f;
            pitch+=(desiredPitch-pitch)*0.10f;
        }
        void finish(){stop();}
    }

    static void accept(int exposure,boolean enabled,int nextBand,int nextTolerance,
                       int nextSafeMin,boolean nextPartial){
        int oldBand=band;
        boolean oldPartial=partial;
        band=nextBand;tolerance=nextTolerance;safeMin=nextSafeMin;partial=nextPartial;
        if(!enabled){
            stopIntro();
            clearScattered();clearMovement();stop(beat);stopTension();stop(finale);stop(repelled);
            beat=finale=repelled=null;
            schedule=null;previous=peak=nextCue=beatDelay=foregroundTicks=partialDelay=repelDelay=0;
            repelFading=false;partial=false;
            return;
        }
        if(oldBand!=band||oldPartial!=partial){
            clearScattered();clearMovement();
            if(partial&&!oldPartial)partialDelay=0;
        }
        if(exposure<=0){
            if(previous>0){
                stopIntro();
                stop(beat);beat=null;
                if(tension!=null)tension.fadeOut(20);
                if(!repelFading&&overtone!=null)overtone.fadeOut(30);
                schedule=null;nextCue=peak=beatDelay=foregroundTicks=0;
            }
            if(!partial){clearScattered();clearMovement();}
            previous=0;
            return;
        }
        if(schedule==null){
            clearScattered();clearMovement();stop(beat);stop(finale);stop(repelled);stopTension();
            beat=finale=repelled=null;repelFading=false;repelDelay=0;
            long seed=RANDOM.nextLong();
            schedule=DarknessClient.psychologicalMode()?ScatteredSounds.naturalPlan(seed):ScatteredSounds.plan(seed);manifestationTick=TerrorCues.manifestationTick(seed);
            nextCue=beatDelay=foregroundTicks=0;
            while(nextCue<schedule.size()&&schedule.get(nextCue).tick()<Math.max(manifestationTick,exposure-10))nextCue++;
            String ns=customNamespace();
            System.out.println("[WTY DARKNESS] AUDIO="+(ns==null?"V4 MISSING":"V4 "+ns)+" presenceDelayTicks="+manifestationTick);
        }
        peak=Math.max(peak,exposure);
        if(band==DarknessDomain.DARK&&exposure>=DarknessRules.FATAL_TICKS){
            stopIntro();
            clearScattered();clearMovement();stop(beat);stopTension();beat=null;
            if(previous<DarknessRules.FATAL_TICKS&&!DarknessClient.psychologicalMode()){stop(repelled);repelled=null;finale=playFinalImpact();}
        }else if(band==DarknessDomain.DARK&&TerrorCues.finalHush(exposure)){
            clearScattered();clearMovement();stop(beat);stopTension();beat=null;
        }else if(introTicks==0&&repelDelay==0&&band==DarknessDomain.DARK&&TerrorCues.presenceAllowed(exposure,manifestationTick)
                    &&nextCue<schedule.size()&&exposure>=schedule.get(nextCue).tick()){
            while(nextCue+1<schedule.size()&&schedule.get(nextCue+1).tick()<=exposure)nextCue++;
            playScattered(schedule.get(nextCue++),exposure);
        }
        previous=exposure;
    }

    static void tick(int exposure,boolean enabled){
        if(!enabled)return;
        if(band==DarknessDomain.SAFE&&introTicks>0)stopIntro();
        tickIntro();
        if(foregroundTicks>0)foregroundTicks--;
        if(repelDelay>0)repelDelay--;
        if(repelFading&&repelDelay==0&&band!=DarknessDomain.SAFE&&exposure>0){
            stopTension();repelFading=false;
        }
        int light=localLight();
        if(DarknessClient.psychologicalMode()){
            // No mirror-footsteps, heartbeat, score or timed synthetic pursuit in routine darkness.
            if(positionKnown||!movement.isEmpty())clearMovement();
            if(tension!=null||overtone!=null)stopTension();
            if(beat!=null){stop(beat);beat=null;}
            if(exposure<=0||light>=safeMin||band==DarknessDomain.SAFE||TerrorCues.finalHush(exposure))clearScattered();
            return;
        }
        if(introTicks>0||repelDelay>0||light>=safeMin||band==DarknessDomain.SAFE){
            clearMovement();clearScattered();
        }else if(band==DarknessDomain.DARK&&light==0){
            if(exposure>0&&exposure<DarknessRules.FATAL_TICKS)tickMovement(exposure,true);
        }else if(partial&&band>DarknessDomain.DARK&&band<DarknessDomain.SAFE){
            if(band==DarknessDomain.CLOSE)tickMovement(exposure,false);
            else tickPeripheral();
        }else{clearMovement();clearScattered();}
        if(exposure<=0||exposure>=DarknessRules.FATAL_TICKS)return;
        if(band==DarknessDomain.DARK&&TerrorCues.finalHush(exposure))return;
        if(repelFading)return;
        int audioExposure=Math.min(exposure,TerrorCues.HUSH_TICK-1);
        float residual=peak<=0?1.0f:Math.min(1.0f,exposure/(float)peak);
        if(tension!=null&&tension.isStopped())tension=null;
        if(overtone!=null&&overtone.isStopped())overtone=null;
        if(TerrorCues.tensionGain(audioExposure)>0&&tension==null){
            tension=new TensionLoop(false);
            tension.update(audioExposure,residual);
            Minecraft.getInstance().getSoundManager().play(tension);
        }
        if(tension!=null)tension.update(audioExposure,residual);
        if(TerrorCues.overtoneGain(audioExposure)>0&&customNamespace()!=null&&overtone==null){
            overtone=new TensionLoop(true);
            overtone.update(audioExposure,residual);
            Minecraft.getInstance().getSoundManager().play(overtone);
        }
        if(overtone!=null)overtone.update(audioExposure,residual);
        if(introTicks==0&&TerrorCues.heartbeat(audioExposure)&&--beatDelay<=0){
            stop(beat);
            float pressure=(float)TerrorCues.tremor(audioExposure);
            beat=play(SoundEvents.WARDEN_HEARTBEAT,0.88f+pressure*0.27f,
                    TerrorCues.foregroundGain(0.18f+pressure*0.31f,audioExposure)*residual*(foregroundTicks>0?0.65f:1.0f));
            beatDelay=TerrorCues.heartbeatInterval(audioExposure);
        }else if(!TerrorCues.heartbeat(audioExposure)){stop(beat);beat=null;}
    }
    private static SimpleSoundInstance playFinalImpact(){
        String ns=customNamespace();
        if(ns!=null && Minecraft.getInstance().getResourceManager().getResource(
                ResourceLocation.fromNamespaceAndPath(ns,"sounds/darkness/adaptive/impact.ogg")).isPresent()){
            return play(SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(ns,"darkness.final_impact")),1.0f,0.82f);
        }
        return play(SoundEvents.WARDEN_SONIC_BOOM,0.80f,0.72f);
    }
    static void lightRepelled(net.minecraft.world.phys.Vec3 origin){
        stopIntro();
        if(DarknessClient.psychologicalMode()&&origin==null){stopIntro();clearScattered();clearMovement();return;}
        repelFading=true;repelDelay=TerrorCues.REPEL_FADE_TICKS;
        clearScattered();clearMovement();stop(beat);beat=null;stopLowTension();
        if(overtone!=null)overtone.fadeOut(TerrorCues.REPEL_FADE_TICKS,0.28f);
        stop(repelled);
        // V4 recoil contains the impact; foreground the single mixed asset.
        String ns=customNamespace();
        if(ns==null){
            System.err.println("[WTY DARKNESS] V4 repulsion missing; no vanilla substitute");
            return;
        }
        var event=ResourceLocation.fromNamespaceAndPath(ns,"darkness.repel");
        if(origin==null){if(!DarknessClient.psychologicalMode())repelled=play(SoundEvent.createVariableRangeEvent(event),1.0f,0.98f);}
        else {
            repelled=new SimpleSoundInstance(event,SoundSource.MASTER,0.98f,1.0f,RandomSource.create(),false,0,
                    SoundInstance.Attenuation.NONE,origin.x,origin.y,origin.z,false);
            Minecraft.getInstance().getSoundManager().play(repelled);
        }
    }
    static void introduce(){
        stopIntro();clearScattered();clearMovement();stop(beat);beat=null;
        String ns=customNamespace();
        if(ns==null)return;
        introEvent=SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath("was-that-you","darkness.introduction"));
        introTicks=68;
        intro=play(introEvent,0.69f,0.88f);
    }
    private static void tickIntro(){
        if(introTicks<=0)return;
        introTicks--;
        if(introTicks==60)introEchoA=play(introEvent,0.66f,0.065f);
        if(introTicks==52)introEchoB=play(introEvent,0.63f,0.025f);
        if(introTicks==0)stopIntro();
    }
    private static void stopIntro(){
        stop(intro);stop(introEchoA);stop(introEchoB);
        intro=introEchoA=introEchoB=null;introEvent=null;introTicks=0;
    }
    static float roarBackgroundGain(){return introTicks>0||repelDelay>0?0.25f:1.0f;}
    static float challengeGain(){return repelDelay>0?0.15f:1.0f;}
    static void disconnect(){
        accept(0,false,DarknessDomain.SAFE,3,12,false);
    }
}
