package wasthatyou.darkness.events;

import de.maxhenkel.voicechat.api.*;
import de.maxhenkel.voicechat.api.events.*;
import de.maxhenkel.voicechat.api.opus.OpusDecoder;
import de.maxhenkel.voicechat.api.packets.MicrophonePacket;
import java.lang.reflect.Proxy;
import java.util.*;
import java.util.function.Consumer;
import java.util.function.Function;
import org.junit.jupiter.api.*;
import static org.junit.jupiter.api.Assertions.*;

/** Drive the registered SVC callbacks. Only synthetic PCM reaches the fake decoder. */
class EncounterVoiceActivityTest implements EventRegistration {
    private final Map<Class<?>,Consumer<?>> callbacks=new HashMap<>();
    private final UUID id=UUID.randomUUID();
    private boolean disabled,group;
    private int decoded,closed;
    private final short[] pcm=new short[4];

    @Override public <T extends Event> void registerEvent(Class<T> type,Consumer<T> handler,int priority){
        callbacks.put(type,handler);
    }
    private static <T> T stub(Class<T> type,Function<String,Object> answers){
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(),new Class<?>[]{type},
                (proxy,method,args)->answers.apply(method.getName())));
    }
    @SuppressWarnings("unchecked")
    private <T extends Event> void emit(Class<T> type,Function<String,Object> answers){
        ((Consumer<T>)callbacks.get(type)).accept(stub(type,answers));
    }
    @BeforeEach void start(){
        new EncounterVoiceActivity().registerEvents(this);
        OpusDecoder decoder=stub(OpusDecoder.class,method->switch(method){
            case "isClosed" -> false;
            case "close" -> {closed++;yield null;}
            case "decode" -> {decoded++;Arrays.fill(pcm,(short)16000);yield pcm;}
            default -> throw new AssertionError(method);
        });
        emit(VoicechatServerStartedEvent.class,m->stub(VoicechatServerApi.class,name->{
            assertEquals("createDecoder",name);
            return decoder;
        }));
    }
    @AfterEach void stop(){emit(VoicechatServerStoppedEvent.class,m->null);}
    private void packet(){
        var connection=stub(VoicechatConnection.class,m->switch(m){
            case "isDisabled" -> disabled;
            case "isInGroup" -> group;
            case "getPlayer" -> stub(ServerPlayer.class,method->id);
            default -> throw new AssertionError(m);
        });
        emit(MicrophonePacketEvent.class,method->switch(method){
            case "getSenderConnection" -> connection;
            case "getPacket" -> stub(MicrophonePacket.class,m->new byte[]{1});
            default -> throw new AssertionError(method);
        });
    }
    @Test void ordinaryHearingRequiresExplicitVolumeConsentAndEligibility(){
        EncounterVoiceActivity.normalEligible(Set.of(id));
        packet();
        EncounterVoiceActivity.allowNormal(id);
        packet();
        EncounterVoiceActivity.allowVolume(id,true);
        disabled=true;packet();disabled=false;
        group=true;packet();group=false;
        EncounterVoiceActivity.normalEligible(Set.of());
        packet();
        assertEquals(0,decoded);
        EncounterVoiceActivity.normalEligible(Set.of(id));
        packet();
        assertEquals(1,decoded);
        assertArrayEquals(new short[pcm.length],pcm);
        assertEquals(PursuerVoiceVolume.Band.SHOUT,EncounterVoiceActivity.consumeVolume(id));
        assertNull(EncounterVoiceActivity.consumeVolume(id));
        packet();
        EncounterVoiceActivity.allowVolume(id,false);
        assertEquals(1,closed);
        assertNull(EncounterVoiceActivity.consumeVolume(id));
        packet();
        assertEquals(2,decoded);
    }
    @Test void legacyEventOnlySignalNeverDecodesAndCannotLeakAcrossModes(){
        EncounterVoiceActivity.eligible(Set.of(id));
        EncounterVoiceActivity.allow(id,true);
        packet();
        assertTrue(EncounterVoiceActivity.consume(id));
        assertFalse(EncounterVoiceActivity.consume(id));
        packet();
        EncounterVoiceActivity.normalEligible(Set.of(id));
        packet();
        EncounterVoiceActivity.eligible(Set.of(id));
        assertFalse(EncounterVoiceActivity.consume(id));
        assertEquals(0,decoded);
    }
    @Test void disconnectReleasesDecoderAndPendingBand(){
        EncounterVoiceActivity.normalEligible(Set.of(id));
        EncounterVoiceActivity.allowVolume(id,true);
        packet();
        emit(PlayerDisconnectedEvent.class,m->id);
        assertEquals(1,closed);
        assertFalse(EncounterVoiceActivity.volumeAllowed(id));
        assertNull(EncounterVoiceActivity.consumeVolume(id));
    }
}
