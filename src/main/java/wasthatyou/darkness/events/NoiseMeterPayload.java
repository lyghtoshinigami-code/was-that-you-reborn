package wasthatyou.darkness.events;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Only the recipient's own transient noise levels. No audio or creature location. */
public record NoiseMeterPayload(int encounterId,int game,int voice,boolean voiceEnabled) implements CustomPacketPayload {
    public static final Type<NoiseMeterPayload> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath("was-that-you","dead_silence_noise"));
    public static final StreamCodec<RegistryFriendlyByteBuf,NoiseMeterPayload> CODEC=StreamCodec.of((b,p)->{
        b.writeVarInt(p.encounterId());b.writeVarInt(p.game());b.writeVarInt(p.voice());b.writeBoolean(p.voiceEnabled());
    },b->new NoiseMeterPayload(b.readVarInt(),b.readVarInt(),b.readVarInt(),b.readBoolean()));
    @Override public Type<NoiseMeterPayload> type(){return TYPE;}
}
