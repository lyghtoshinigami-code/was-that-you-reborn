package wasthatyou.voice;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;

/** Manual whole-clip playback archive. No words, offsets, transcript or
 * interface to repertoire/fragment selection. World-local, owner-specific. */
final class WholeSpeechArchive extends SavedData {
    static final int SLOTS=6, MIN_SAMPLES=3200, MAX_SAMPLES=96000;
    private final short[][] slots=new short[SLOTS][];
    private boolean readOnly;
    static WholeSpeechArchive get(ServerPlayer p) {
        return p.getServer().overworld().getDataStorage().computeIfAbsent(
            new Factory<>(WholeSpeechArchive::new,WholeSpeechArchive::load,null),
            "wty_whole_archive_"+p.getUUID());
    }
    private static boolean slotValid(int slot){return slot>=0&&slot<SLOTS;}
    private static boolean eligible(short[] pcm) {
        if(pcm==null||pcm.length<MIN_SAMPLES||pcm.length>MAX_SAMPLES)return false;
        var m=PlaybackLevel.measure(pcm);
        // Conservative signal checks, not a claim about intelligibility.
        return m.rms()>=100&&m.clipped()*100L<=pcm.length;
    }
    boolean put(int slot,short[] pcm){
        if(readOnly||!slotValid(slot)||!eligible(pcm))return false;
        slots[slot]=pcm.clone();setDirty();return true;
    }
    short[] copy(int slot){
        return readOnly||!slotValid(slot)||slots[slot]==null?null:slots[slot].clone();
    }
    boolean erase(){
        if(readOnly)return false;
        Arrays.fill(slots,null);setDirty();return true;
    }
    String summary(){
        if(readOnly)return "formato incompatível";
        var out=new java.util.StringJoiner("; ");
        for(int i=0;i<SLOTS;i++)if(slots[i]!=null)out.add((i+1)+": "
            +String.format(java.util.Locale.ROOT,"%.1fs",slots[i].length/16000.0)
            +" | "+PlaybackLevel.measure(slots[i]).summary());
        return out.length()==0?"0/"+SLOTS+" gravações":out.toString();
    }
    static WholeSpeechArchive load(CompoundTag tag,HolderLookup.Provider provider){
        var a=new WholeSpeechArchive();
        if(tag.getInt("version")!=1){a.readOnly=true;return a;}
        for(int i=0;i<SLOTS;i++){
            byte[] bytes=tag.getByteArray("slot"+i);
            if(bytes.length<MIN_SAMPLES*2||bytes.length>MAX_SAMPLES*2||bytes.length%2!=0)continue;
            short[] pcm=new short[bytes.length/2];
            ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(pcm);
            if(eligible(pcm))a.slots[i]=pcm;
        }
        return a;
    }
    @Override public CompoundTag save(CompoundTag tag,HolderLookup.Provider provider){
        tag.putInt("version",1);
        for(int i=0;i<SLOTS;i++){
            String key="slot"+i;
            if(slots[i]==null){tag.remove(key);continue;}
            byte[] bytes=new byte[slots[i].length*2];
            ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().put(slots[i]);
            tag.putByteArray(key,bytes);
        }
        return tag;
    }
}
