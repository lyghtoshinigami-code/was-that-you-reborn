package wasthatyou.darkness.client;

import java.util.Random;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import wasthatyou.darkness.DarknessRules;
import wasthatyou.darkness.TerrorCues;

/** Local game ambience only; never accesses microphone or speech. */
final class TerrorFeedback {
    private static final Random RANDOM=new Random();
    private static TerrorCues.Schedule schedule;
    private static int nextCue, previous, beatDelay, lateAt;
    private static boolean latePlayed;
    private static SimpleSoundInstance cue, beat, finale;
    private static TensionLoop tension, overtone;
    private TerrorFeedback() {}

    private static SimpleSoundInstance play(SoundEvent event,float pitch,float volume){
        var sound=SimpleSoundInstance.forUI(event,pitch,volume);
        Minecraft.getInstance().getSoundManager().play(sound);
        return sound;
    }
    private static void stop(SoundInstance sound) {
        if(sound!=null) Minecraft.getInstance().getSoundManager().stop(sound);
    }
    private static void stopTension(){
        if(tension!=null){tension.finish();stop(tension);tension=null;}
        if(overtone!=null){overtone.finish();stop(overtone);overtone=null;}
    }

    private static final class TensionLoop extends AbstractTickableSoundInstance {
        private float desired;
        private float desiredPitch=0.55f;
        private final boolean upper;
        TensionLoop(boolean upper){
            // Low, sustained vanilla hum, kept separate from music/world ducking.
            super(SoundEvents.BEACON_AMBIENT, SoundSource.MASTER, RandomSource.create());
            this.upper=upper;
            looping=true; delay=0; relative=true;
            attenuation=SoundInstance.Attenuation.NONE;
            volume=upper?0.025f:0.035f; pitch=upper?0.60f:0.55f;
        }
        void update(int exposure){
            desired=(float)(upper?TerrorCues.overtoneGain(exposure):TerrorCues.tensionGain(exposure));
            desiredPitch=upper?(float)TerrorCues.overtonePitch(exposure):0.55f+0.12f*(float)TerrorCues.tremor(exposure);
        }
        @Override public void tick(){
            volume+=(desired-volume)*0.12f;
            pitch+=(desiredPitch-pitch)*0.10f;
        }
        void finish(){stop();}
    }

    static void accept(int exposure,boolean enabled){
        if(exposure<=0 || !enabled){
            stop(cue);stop(beat);stopTension();cue=null;beat=null;
            schedule=null;nextCue=0;previous=0;beatDelay=0;latePlayed=false;
            return;
        }
        if(schedule==null || exposure<previous){
            stop(cue);stop(beat);stop(finale);stopTension();cue=null;beat=null;finale=null;
            schedule=TerrorCues.schedule(RANDOM.nextLong());nextCue=0;beatDelay=0;
            lateAt=TerrorCues.lateCue(RANDOM.nextLong());latePlayed=exposure>lateAt+10;
            while(nextCue<3 && schedule.at(nextCue)<exposure-10)nextCue++;
        }
        if(exposure>=DarknessRules.FATAL_TICKS){
            stop(cue);stop(beat);stopTension();cue=null;beat=null;
            if(previous<DarknessRules.FATAL_TICKS)
                finale=play(SoundEvents.WARDEN_SONIC_BOOM,0.80f,0.62f);
        }else if(TerrorCues.finalHush(exposure)){
            stop(cue);stop(beat);stopTension();cue=null;beat=null;
        }else if(exposure>=600){
            if(!latePlayed && exposure>=lateAt){
                stop(cue);
                cue=play(SoundEvents.WARDEN_TENDRIL_CLICKS,0.63f+RANDOM.nextFloat()*0.12f,0.24f);
                latePlayed=true;
            }
        }else if(nextCue<3 && exposure>=schedule.at(nextCue)){
            SoundEvent event=switch(nextCue){
                case 0 -> SoundEvents.AMBIENT_CAVE.value();
                case 1 -> SoundEvents.ENDERMAN_STARE;
                default -> RANDOM.nextBoolean()?SoundEvents.WARDEN_NEARBY_CLOSE:SoundEvents.WARDEN_TENDRIL_CLICKS;
            };
            stop(cue);
            cue=play(event,0.72f+RANDOM.nextFloat()*0.2f,0.22f+nextCue*0.10f);
            nextCue++;
        }
        previous=exposure;
    }

    static void tick(int exposure,boolean enabled){
        if(!enabled || exposure<=0 || exposure>=DarknessRules.FATAL_TICKS)return;
        if(TerrorCues.tensionGain(exposure)>0){
            if(tension==null){
                tension=new TensionLoop(false);
                tension.update(exposure);
                Minecraft.getInstance().getSoundManager().play(tension);
            }else tension.update(exposure);
        }
        if(TerrorCues.overtoneGain(exposure)>0){
            if(overtone==null){
                overtone=new TensionLoop(true);
                overtone.update(exposure);
                Minecraft.getInstance().getSoundManager().play(overtone);
            }else overtone.update(exposure);
        }
        // Count local game ticks between beats rather than quantizing to the
        // ten-tick packet cadence; the server remains authoritative on exposure.
        if(TerrorCues.heartbeat(exposure) && --beatDelay<=0){
            stop(beat);
            float pressure=(float)TerrorCues.tremor(exposure);
            beat=play(SoundEvents.WARDEN_HEARTBEAT,0.88f+pressure*0.27f,0.18f+pressure*0.31f);
            beatDelay=TerrorCues.heartbeatInterval(exposure);
        }
    }
    static void disconnect(){
        accept(0,false);stop(finale);finale=null;
    }
}
