package wasthatyou.voice;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;
import wasthatyou.darkness.events.EncounterVoiceActivity;

/** Server is authoritative. UI never grants consent on connection or on close. */
public final class VoiceConsentUi {
    private VoiceConsentUi(){}
    public static void initialize(){
        PayloadTypeRegistry.playC2S().register(ConsentPackets.Request.TYPE,ConsentPackets.Request.CODEC);
        PayloadTypeRegistry.playS2C().register(ConsentPackets.State.TYPE,ConsentPackets.State.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(ConsentPackets.Request.TYPE,(payload,context)->{
            ServerPlayer p=context.player();
            context.server().execute(()->{
                if(p.hasDisconnected())return;
                if(payload.feature()==ConsentPackets.OPEN){open(p);return;}
                if(payload.feature()==ConsentPackets.PURSUER_HEARING){
                    EncounterVoiceActivity.allowVolume(p.getUUID(),payload.allow());
                    send(p,false,payload.allow()?"Audição do Pursuer autorizada nesta sessão.":"Audição do Pursuer desativada.");
                    return;
                }
                if(CoopVoice.multiplayer(p.getServer())){
                    if(payload.feature()==ConsentPackets.ALL || payload.feature()==ConsentPackets.COOP){
                        CoopVoice.apply(p,payload.allow());
                        send(p,false,payload.allow()?"Você está participando.":"Suas palavras foram apagadas.");
                    }
                    return;
                }
                if(!VoiceConsent.privateOwner(p)){
                    send(p,false,"Disponível somente no seu mundo solo privado.");
                    return;
                }
                if(payload.feature()<ConsentPackets.BASE || payload.feature()>ConsentPackets.WORDS)return;
                String result=VoiceConsent.applyUi(p,payload.feature(),payload.allow());
                send(p,false,result);
            });
        });
    }
    static boolean open(ServerPlayer p){
        if(CoopVoice.multiplayer(p.getServer()))return send(p,true,"");
        return send(p,true,VoiceConsent.privateOwner(p)?"":"Disponível somente no seu mundo solo privado.");
    }
    static boolean send(ServerPlayer p,boolean open,String message){
        if(!ServerPlayNetworking.canSend(p,ConsentPackets.State.TYPE))return false;
        int flags=CoopVoice.multiplayer(p.getServer())?CoopVoice.uiFlags(p):VoiceConsent.uiFlags(p);
        if(EncounterVoiceActivity.volumeAllowed(p.getUUID()))flags|=ConsentPackets.PURSUER_HEARING_ON;
        ServerPlayNetworking.send(p,new ConsentPackets.State(flags,open,message));
        return true;
    }
}
