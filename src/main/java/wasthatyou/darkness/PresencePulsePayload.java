package wasthatyou.darkness;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** A fictional, nonphysical ambience cue for one player. No entity tracking or external audio. */
public record PresencePulsePayload(double x,double y,double z,int kind,float gain) implements CustomPacketPayload {
    public static final Type<PresencePulsePayload> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath("was-that-you","presence_pulse"));
    public static final StreamCodec<RegistryFriendlyByteBuf,PresencePulsePayload> CODEC=StreamCodec.of((b,p)->{
        b.writeDouble(p.x());b.writeDouble(p.y());b.writeDouble(p.z());b.writeVarInt(p.kind());b.writeFloat(p.gain());
    },b->new PresencePulsePayload(b.readDouble(),b.readDouble(),b.readDouble(),b.readVarInt(),b.readFloat()));
    @Override public Type<PresencePulsePayload> type(){return TYPE;}
}
