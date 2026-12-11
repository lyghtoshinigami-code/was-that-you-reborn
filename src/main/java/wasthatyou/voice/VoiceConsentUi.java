package wasthatyou.voice;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;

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
                if(!VoiceConsent.privateOwner(p)){
                    send(p,false,"Disponível somente no seu mundo solo privado.");
                    return;
                }
                if(payload.feature()<ConsentPackets.BASE || payload.feature()>ConsentPackets.RAM)return;
                String result=VoiceConsent.applyUi(p,payload.feature(),payload.allow());
                send(p,false,result);
            });
        });
    }
    static boolean open(ServerPlayer p){
        return send(p,true,VoiceConsent.privateOwner(p)?"":"Disponível somente no seu mundo solo privado.");
    }
    static boolean send(ServerPlayer p,boolean open,String message){
        if(!ServerPlayNetworking.canSend(p,ConsentPackets.State.TYPE))return false;
        ServerPlayNetworking.send(p,new ConsentPackets.State(VoiceConsent.uiFlags(p),open,message));
        return true;
    }
}
