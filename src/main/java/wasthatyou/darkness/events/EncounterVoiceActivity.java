package wasthatyou.darkness.events;

import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import de.maxhenkel.voicechat.api.VoicechatPlugin;
import de.maxhenkel.voicechat.api.VoicechatServerApi;
import de.maxhenkel.voicechat.api.events.EventRegistration;
import de.maxhenkel.voicechat.api.events.MicrophonePacketEvent;
import de.maxhenkel.voicechat.api.events.PlayerDisconnectedEvent;
import de.maxhenkel.voicechat.api.events.PlayerStateChangedEvent;
import de.maxhenkel.voicechat.api.events.VoicechatServerStartedEvent;
import de.maxhenkel.voicechat.api.events.VoicechatServerStoppedEvent;
import de.maxhenkel.voicechat.api.opus.OpusDecoder;

/** Session opt-in. Legacy DEAD SILENCE consent uses activity only; explicit volume consent measures transient PCM energy. */
public final class EncounterVoiceActivity implements VoicechatPlugin{
    private static final Set<UUID> allowed=new HashSet<>(),normalAllowed=new HashSet<>(),volumeAllowed=new HashSet<>(),
        eligible=new HashSet<>(),activity=new HashSet<>();
    private static final Map<UUID,OpusDecoder> decoders=new HashMap<>();
    private static final Map<UUID,PursuerVoiceVolume.Band> volumes=new HashMap<>();
    private static VoicechatServerApi api;
    private static boolean normalMode;
    @Override public String getPluginId(){return "wty_dead_silence";}
    @Override public void registerEvents(EventRegistration registration){
        registration.registerEvent(VoicechatServerStartedEvent.class,event->start(event.getVoicechat()));
        registration.registerEvent(MicrophonePacketEvent.class,event->{
            var c=event.getSenderConnection();
            if(c==null||c.isDisabled()||c.isInGroup())return;
            signal(c.getPlayer().getUuid(),event);
        });
        registration.registerEvent(PlayerDisconnectedEvent.class,event->forget(event.getPlayerUuid()));
        registration.registerEvent(PlayerStateChangedEvent.class,event->{if(event.isDisabled()||event.isDisconnected())forget(event.getPlayerUuid());});
        registration.registerEvent(VoicechatServerStoppedEvent.class,event->stop());
    }
    private static synchronized void start(VoicechatServerApi next){clear();api=next;}
    private static synchronized void stop(){clear();api=null;}
    private static synchronized void signal(UUID id,MicrophonePacketEvent event){
        if(!allowed.contains(id)||!eligible.contains(id))return;
        if(!normalMode&&!volumeAllowed.contains(id)){activity.add(id);return;}
        // Only the new explicit volume consent permits decoding.
        if(!volumeAllowed.contains(id)||api==null)return;
        short[] pcm=null;
        try{
            var decoder=decoders.computeIfAbsent(id,k->api.createDecoder());
            if(decoder==null||decoder.isClosed()){closeDecoder(id);return;}
            var encoded=event.getPacket().getOpusEncodedData();
            if(encoded==null||encoded.length==0)return;
            pcm=decoder.decode(encoded);
            var band=PursuerVoiceVolume.classify(PursuerVoiceVolume.rmsDb(pcm));
            if(band!=PursuerVoiceVolume.Band.SILENCE)
                volumes.merge(id,band,(a,b)->a.range()>=b.range()?a:b);
        }catch(RuntimeException ex){closeDecoder(id);}
        finally{if(pcm!=null)Arrays.fill(pcm,(short)0);}
    }
    private static void closeDecoder(UUID id){
        var d=decoders.remove(id);
        if(d!=null)try{if(!d.isClosed())d.close();}catch(RuntimeException ignored){}
    }
    static synchronized void allow(UUID id,boolean value){if(value)allowed.add(id);else forget(id);}
    static synchronized boolean allowed(UUID id){return allowed.contains(id);}
    static synchronized void allowNormal(UUID id){allowed.add(id);normalAllowed.add(id);}
    static synchronized boolean normalAllowed(UUID id){return normalAllowed.contains(id);}
    public static synchronized void allowVolume(UUID id,boolean value){
        if(value){allowed.add(id);normalAllowed.add(id);volumeAllowed.add(id);}
        else forget(id);
    }
    public static synchronized boolean volumeAllowed(UUID id){return volumeAllowed.contains(id);}
    private static void updateEligible(Set<UUID> ids,boolean normal){
        if(normalMode!=normal){
            activity.clear();volumes.clear();
            for(UUID id:new HashSet<>(decoders.keySet()))closeDecoder(id);
        }
        normalMode=normal;eligible.retainAll(ids);eligible.addAll(ids);
        activity.retainAll(ids);volumes.keySet().retainAll(ids);
        for(UUID id:new HashSet<>(decoders.keySet()))if(!ids.contains(id)||!volumeAllowed.contains(id))closeDecoder(id);
    }
    static synchronized void eligible(Set<UUID> ids){updateEligible(ids,false);}
    static synchronized void normalEligible(Set<UUID> ids){updateEligible(ids,true);}
    static synchronized boolean consume(UUID id){return !normalMode&&allowed.contains(id)&&eligible.contains(id)&&activity.remove(id);}
    static synchronized PursuerVoiceVolume.Band consumeVolume(UUID id){
        var band=volumes.remove(id);
        return volumeAllowed.contains(id)&&eligible.contains(id)?band:null;
    }
    static synchronized void forget(UUID id){
        allowed.remove(id);normalAllowed.remove(id);volumeAllowed.remove(id);eligible.remove(id);
        activity.remove(id);volumes.remove(id);closeDecoder(id);
    }
    static synchronized void clear(){
        allowed.clear();normalAllowed.clear();volumeAllowed.clear();eligible.clear();activity.clear();volumes.clear();
        for(UUID id:new HashSet<>(decoders.keySet()))closeDecoder(id);
        normalMode=false;
    }
}
