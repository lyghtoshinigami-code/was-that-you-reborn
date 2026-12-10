package wasthatyou.darkness;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record DarknessPayload(boolean active, int exposure) implements CustomPacketPayload {
    public static final Type<DarknessPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath("was-that-you", "darkness"));
    public static final StreamCodec<RegistryFriendlyByteBuf, DarknessPayload> CODEC =
            StreamCodec.of((buf, packet) -> {
                buf.writeBoolean(packet.active());
                buf.writeVarInt(packet.exposure());
            }, buf -> new DarknessPayload(buf.readBoolean(), buf.readVarInt()));
    @Override public Type<DarknessPayload> type() { return TYPE; }
}
