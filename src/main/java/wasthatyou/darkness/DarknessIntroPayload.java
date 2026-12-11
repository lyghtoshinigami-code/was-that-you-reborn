package wasthatyou.darkness;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record DarknessIntroPayload(int exposure) implements CustomPacketPayload {
    public static final Type<DarknessIntroPayload> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath("was-that-you","darkness_intro"));
    public static final StreamCodec<RegistryFriendlyByteBuf,DarknessIntroPayload> CODEC=StreamCodec.of(
        (b,p)->b.writeVarInt(p.exposure()),b->new DarknessIntroPayload(b.readVarInt()));
    @Override public Type<DarknessIntroPayload> type(){return TYPE;}
}
