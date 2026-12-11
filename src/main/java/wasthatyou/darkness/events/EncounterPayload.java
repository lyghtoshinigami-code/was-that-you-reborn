package wasthatyou.darkness.events;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record EncounterPayload(int kind,int id,BlackoutRegion region,int remaining) implements CustomPacketPayload{
    public static final Type<EncounterPayload> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath("was-that-you","blackout_encounter"));
    public static final StreamCodec<RegistryFriendlyByteBuf,EncounterPayload> CODEC=StreamCodec.of((b,p)->{
        b.writeVarInt(p.kind());b.writeVarInt(p.id());b.writeInt(p.region().x());b.writeInt(p.region().y());b.writeInt(p.region().z());
        b.writeVarInt(p.region().radius());b.writeVarInt(p.region().halfHeight());b.writeVarInt(p.remaining());
    },b->new EncounterPayload(b.readVarInt(),b.readVarInt(),new BlackoutRegion(b.readInt(),b.readInt(),b.readInt(),b.readVarInt(),b.readVarInt()),b.readVarInt()));
    @Override public Type<EncounterPayload> type(){return TYPE;}
}
