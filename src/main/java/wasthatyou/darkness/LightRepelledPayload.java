package wasthatyou.darkness;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

/** One-shot server-authorized cue on recovering light near the deadline. */
public record LightRepelledPayload(int previousExposure,Vec3 origin) implements CustomPacketPayload {
    public static final Type<LightRepelledPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath("was-that-you", "light_repelled_physical"));
    public static final StreamCodec<RegistryFriendlyByteBuf, LightRepelledPayload> CODEC =
            StreamCodec.of((buf, packet) -> {
                buf.writeVarInt(packet.previousExposure());
                buf.writeBoolean(packet.origin()!=null);
                if(packet.origin()!=null){buf.writeDouble(packet.origin().x);buf.writeDouble(packet.origin().y);buf.writeDouble(packet.origin().z);}
            },buf->{
                int previous=buf.readVarInt();
                Vec3 origin=buf.readBoolean()?new Vec3(buf.readDouble(),buf.readDouble(),buf.readDouble()):null;
                return new LightRepelledPayload(previous,origin);
            });
    @Override public Type<LightRepelledPayload> type() { return TYPE; }
}
