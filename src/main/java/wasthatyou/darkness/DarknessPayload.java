package wasthatyou.darkness;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record DarknessPayload(boolean active,int exposure,int light,int band,int tolerance,
                              int safeMin,boolean partialPresence,boolean physical,boolean awaitingBody) implements CustomPacketPayload {
    public static final Type<DarknessPayload> TYPE=
            new Type<>(ResourceLocation.fromNamespaceAndPath("was-that-you","darkness_expansion"));
    public static final StreamCodec<RegistryFriendlyByteBuf,DarknessPayload> CODEC=StreamCodec.of((b,p)->{
        b.writeBoolean(p.active());b.writeVarInt(p.exposure());b.writeVarInt(p.light());
        b.writeVarInt(p.band());b.writeVarInt(p.tolerance());b.writeVarInt(p.safeMin());
        b.writeBoolean(p.partialPresence());b.writeBoolean(p.physical());b.writeBoolean(p.awaitingBody());
    },b->new DarknessPayload(b.readBoolean(),b.readVarInt(),b.readVarInt(),b.readVarInt(),
                             b.readVarInt(),b.readVarInt(),b.readBoolean(),b.readBoolean(),b.readBoolean()));
    public DarknessPayload(boolean active,int exposure,int light,int band,int tolerance,int safeMin,boolean partialPresence){
        this(active,exposure,light,band,tolerance,safeMin,partialPresence,false,false);
    }
    @Override public Type<DarknessPayload> type(){return TYPE;}
}
