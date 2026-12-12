package wasthatyou.darkness.events;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import de.maxhenkel.voicechat.api.VoicechatPlugin;
import de.maxhenkel.voicechat.api.events.EventRegistration;
import de.maxhenkel.voicechat.api.events.MicrophonePacketEvent;
import de.maxhenkel.voicechat.api.events.PlayerDisconnectedEvent;
import de.maxhenkel.voicechat.api.events.PlayerStateChangedEvent;
import de.maxhenkel.voicechat.api.events.VoicechatServerStoppedEvent;

/** Separate session-only, opt-in activity signal. Never reads packet audio or uses THE VOICE. */
public final class EncounterVoiceActivity implements VoicechatPlugin{
    private static final Set<UUID> allowed=ConcurrentHashMap.newKeySet(),eligible=ConcurrentHashMap.newKeySet(),activity=ConcurrentHashMap.newKeySet();
    private static final Set<UUID> normalAllowed=ConcurrentHashMap.newKeySet();
    @Override public String getPluginId(){return "wty_dead_silence";}
    @Override public void registerEvents(EventRegistration registration){
        registration.registerEvent(MicrophonePacketEvent.class,event->{
            var c=event.getSenderConnection();
            if(c==null||c.isDisabled()||c.isInGroup())return;
            UUID id=c.getPlayer().getUuid();
            signal(id);
        });
        registration.registerEvent(PlayerDisconnectedEvent.class,event->forget(event.getPlayerUuid()));
        registration.registerEvent(PlayerStateChangedEvent.class,event->{if(event.isDisabled()||event.isDisconnected())forget(event.getPlayerUuid());});
        registration.registerEvent(VoicechatServerStoppedEvent.class,event->clear());
    }
    private static synchronized void signal(UUID id){if(allowed.contains(id)&&eligible.contains(id))activity.add(id);}
    static synchronized void allow(UUID id,boolean value){if(value)allowed.add(id);else forget(id);}
    static synchronized boolean allowed(UUID id){return allowed.contains(id);}
    static synchronized void allowNormal(UUID id){allowed.add(id);normalAllowed.add(id);}
    static synchronized boolean normalAllowed(UUID id){return normalAllowed.contains(id);}
    static synchronized void eligible(Set<UUID> ids){eligible.retainAll(ids);eligible.addAll(ids);activity.retainAll(ids);}
    static synchronized boolean consume(UUID id){return allowed.contains(id)&&eligible.contains(id)&&activity.remove(id);}
    static synchronized void forget(UUID id){allowed.remove(id);normalAllowed.remove(id);eligible.remove(id);activity.remove(id);}
    static synchronized void clear(){allowed.clear();normalAllowed.clear();eligible.clear();activity.clear();}
}
