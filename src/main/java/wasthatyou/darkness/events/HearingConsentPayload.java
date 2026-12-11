package wasthatyou.darkness.events;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public final class HearingConsentPayload{
    private HearingConsentPayload(){}
    public record Request(int action) implements CustomPacketPayload{
        public static final Type<Request> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath("was-that-you","hearing_consent_request"));
        public static final StreamCodec<RegistryFriendlyByteBuf,Request> CODEC=StreamCodec.of((b,p)->b.writeVarInt(p.action()),b->new Request(b.readVarInt()));
        @Override public Type<Request> type(){return TYPE;}
    }
    public record State(boolean allowed) implements CustomPacketPayload{
        public static final Type<State> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath("was-that-you","hearing_consent_state"));
        public static final StreamCodec<RegistryFriendlyByteBuf,State> CODEC=StreamCodec.of((b,p)->b.writeBoolean(p.allowed()),b->new State(b.readBoolean()));
        @Override public Type<State> type(){return TYPE;}
    }
}
