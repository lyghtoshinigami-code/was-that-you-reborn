package wasthatyou.voice;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

/** Permission screen messages. The server decides what applies; the client only sends checkboxes. */
public final class ConsentNet {
    public static final int VOICE=1, FRAGMENTS=2, IMPORTANT=4, LOCAL=8, RAM=16, WORDS=32, COOP=64;

    /** Server to client: show the screen with the current choices. */
    public record Open(boolean multiplayer,int flags) implements CustomPacketPayload {
        public static final Type<Open> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath("was-that-you","consent_open"));
        static final StreamCodec<RegistryFriendlyByteBuf,Open> CODEC=StreamCodec.of(
                (buf,v) -> { buf.writeBoolean(v.multiplayer); buf.writeVarInt(v.flags); },
                buf -> new Open(buf.readBoolean(),buf.readVarInt()));
        @Override public Type<Open> type() { return TYPE; }
    }
    /** Client to server: what the player saved on the screen. */
    public record Choice(boolean multiplayer,int flags) implements CustomPacketPayload {
        public static final Type<Choice> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath("was-that-you","consent_choice"));
        static final StreamCodec<RegistryFriendlyByteBuf,Choice> CODEC=StreamCodec.of(
                (buf,v) -> { buf.writeBoolean(v.multiplayer); buf.writeVarInt(v.flags); },
                buf -> new Choice(buf.readBoolean(),buf.readVarInt()));
        @Override public Type<Choice> type() { return TYPE; }
    }

    public static void register() {
        PayloadTypeRegistry.playS2C().register(Open.TYPE,Open.CODEC);
        PayloadTypeRegistry.playC2S().register(Choice.TYPE,Choice.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Choice.TYPE,(choice,context) -> {
            if (choice.multiplayer()) CoopVoice.apply(context.player(),(choice.flags()&COOP)!=0);
            else VoiceConsent.apply(context.player(),choice.flags());
        });
    }
    /** False when the player's game does not have the mod, so the caller can fall back to chat. */
    static boolean open(ServerPlayer p,boolean multiplayer,int flags) {
        if (!ServerPlayNetworking.canSend(p,Open.TYPE)) return false;
        ServerPlayNetworking.send(p,new Open(multiplayer,flags));
        return true;
    }
}
