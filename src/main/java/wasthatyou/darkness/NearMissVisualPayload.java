package wasthatyou.darkness;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Short client-only image; no actor, identity or real vehicle is spawned by the server. */
public record NearMissVisualPayload(int kind,double x,double y,double z,double dx,double dz,int ticks) implements CustomPacketPayload {
    public static final int STOP=0, NAME=1, BOAT=2;
    public static final Type<NearMissVisualPayload> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath("was-that-you","near_miss_visual"));
    public static final StreamCodec<RegistryFriendlyByteBuf,NearMissVisualPayload> CODEC=StreamCodec.of((b,p)->{
        b.writeVarInt(p.kind);b.writeDouble(p.x);b.writeDouble(p.y);b.writeDouble(p.z);b.writeDouble(p.dx);b.writeDouble(p.dz);b.writeVarInt(p.ticks);
    },b->new NearMissVisualPayload(b.readVarInt(),b.readDouble(),b.readDouble(),b.readDouble(),b.readDouble(),b.readDouble(),b.readVarInt()));
    @Override public Type<NearMissVisualPayload> type(){return TYPE;}
    public static NearMissVisualPayload stop(){return new NearMissVisualPayload(STOP,0,0,0,0,0,0);}
}
