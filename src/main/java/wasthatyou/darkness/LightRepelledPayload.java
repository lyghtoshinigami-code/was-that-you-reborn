package wasthatyou.darkness;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** One-shot server-authorized cue on recovering light near the deadline. */
public record LightRepelledPayload(int previousExposure) implements CustomPacketPayload {
    public static final Type<LightRepelledPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath("was-that-you", "light_repelled"));
    public static final StreamCodec<RegistryFriendlyByteBuf, LightRepelledPayload> CODEC =
            StreamCodec.of((buf, packet) -> buf.writeVarInt(packet.previousExposure()),
                    buf -> new LightRepelledPayload(buf.readVarInt()));
    @Override public Type<LightRepelledPayload> type() { return TYPE; }
}
