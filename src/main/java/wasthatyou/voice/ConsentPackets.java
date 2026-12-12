package wasthatyou.voice;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Only consent flags and result messages cross this channel; never speech data. */
public final class ConsentPackets {
    public static final int OPEN=0, BASE=1, FRAGMENTS=2, IMPORTANT=3, LOCAL=4, RAM=5, ALL=6, WORDS=7, COOP=8, PURSUER_HEARING=9;
    public static final int AVAILABLE=1, DECIDED=2, ECHO=4, LANGUAGE=8, TALK=16,
        FRAGMENTS_ON=32, IMPORTANT_ON=64, LOCAL_ON=128, RAM_ON=256,
        FRAGMENTS_DECIDED=512, IMPORTANT_DECIDED=1024,
        WORDS_ON=2048, COOP_ON=4096, MULTIPLAYER=8192, PURSUER_HEARING_ON=16384;
    private ConsentPackets(){}
    public record Request(int feature,boolean allow) implements CustomPacketPayload {
        public static final Type<Request> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath("was-that-you","consent_request"));
        public static final StreamCodec<RegistryFriendlyByteBuf,Request> CODEC=StreamCodec.of((b,p)->{
            b.writeVarInt(p.feature()); b.writeBoolean(p.allow());
        },b->new Request(b.readVarInt(),b.readBoolean()));
        @Override public Type<Request> type(){return TYPE;}
    }
    public record State(int flags,boolean open,String message) implements CustomPacketPayload {
        public static final Type<State> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath("was-that-you","consent_state"));
        public static final StreamCodec<RegistryFriendlyByteBuf,State> CODEC=StreamCodec.of((b,p)->{
            b.writeVarInt(p.flags()); b.writeBoolean(p.open()); b.writeUtf(p.message(),1024);
        },b->new State(b.readVarInt(),b.readBoolean(),b.readUtf(1024)));
        @Override public Type<State> type(){return TYPE;}
    }
}
