package wasthatyou.darkness.client;

import java.util.Random;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import wasthatyou.darkness.DarknessRules;
import wasthatyou.darkness.TerrorCues;

/** Local presentation only. No microphone, speech or networking changes. */
final class TerrorFeedback {
    private static final Random RANDOM=new Random();
    private static TerrorCues.Schedule schedule;
    private static int nextCue, previous, nextBeat;
    private static SimpleSoundInstance cue, beat, finale;
    private TerrorFeedback() {}

    private static SimpleSoundInstance play(SoundEvent event,float pitch,float volume){
        // Master-category local effects, independent of the world sound attenuation.
        // The user master volume and the explicit terrorSounds option still apply.
        var sound=SimpleSoundInstance.forUI(event,pitch,volume);
        Minecraft.getInstance().getSoundManager().play(sound);
        return sound;
    }
    private static void stop(SimpleSoundInstance sound) {
        if(sound!=null) Minecraft.getInstance().getSoundManager().stop(sound);
    }
    static void accept(int exposure,boolean enabled){
        if(exposure<=0 || !enabled){
            stop(cue);stop(beat);cue=null;beat=null;
            schedule=null;nextCue=0;previous=0;nextBeat=0;
            return;
        }
        if(schedule==null || exposure<previous){
            stop(cue);stop(beat);stop(finale);cue=null;beat=null;finale=null;
            schedule=TerrorCues.schedule(RANDOM.nextLong());nextCue=0;nextBeat=exposure;
            while(nextCue<3 && schedule.at(nextCue)<exposure-10)nextCue++;
        }
        if(exposure>=DarknessRules.FATAL_TICKS){
            stop(cue);stop(beat);cue=null;beat=null;
            if(previous<DarknessRules.FATAL_TICKS)
                finale=play(SoundEvents.WARDEN_SONIC_BOOM,0.80f,0.62f);
        }else if(exposure>=900){
            stop(cue);cue=null;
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
        if(!enabled || !TerrorCues.heartbeat(exposure))return;
        if(exposure>=nextBeat){
            stop(beat);
            float pressure=(float)TerrorCues.tremor(exposure);
            beat=play(SoundEvents.WARDEN_HEARTBEAT,0.9f+pressure*0.16f,0.27f+pressure*0.22f);
            nextBeat=exposure+TerrorCues.heartbeatInterval(exposure);
        }
    }
    static void disconnect(){
        accept(0,false);stop(finale);finale=null;
    }
}
