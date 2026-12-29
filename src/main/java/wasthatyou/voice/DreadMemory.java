package wasthatyou.voice;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.*;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;

/** Separate owner-local archive: only explicit pin commands write PCM; never imports manual archives. */
final class DreadMemory extends SavedData {
    static final int SLOTS=4,MIN=3200,MAX=64000;
    record Clip(String tag,long at,short[] pcm){}
    private final Clip[] slots=new Clip[SLOTS];
    private final ArrayDeque<String> recent=new ArrayDeque<>();
    private UnfinishedEchoRules.Kind lastKind;
    private boolean readOnly;
    static DreadMemory get(ServerPlayer p){
        return p.getServer().overworld().getDataStorage().computeIfAbsent(
            new Factory<>(DreadMemory::new,DreadMemory::load,null),"wty_dread_voice_"+p.getUUID());
    }
    private static boolean valid(String tag,short[] pcm){
        return UnfinishedEchoRules.allowedRecording(tag)&&pcm!=null&&pcm.length>=MIN&&pcm.length<=MAX;
    }
    boolean pin(int slot,String tag,long now,short[] pcm){
        if(readOnly||slot<0||slot>=SLOTS||!valid(tag,pcm))return false;
        slots[slot]=new Clip(UnfinishedEchoRules.normalize(tag),now,pcm.clone());setDirty();return true;
    }
    List<String> recent(){return List.copyOf(recent);}
    UnfinishedEchoRules.Kind lastKind(){return lastKind;}
    void markKind(UnfinishedEchoRules.Kind kind){if(!readOnly){lastKind=kind;setDirty();}}
    void used(String tag){
        if(readOnly||!UnfinishedEchoRules.allowedRecording(tag))return;
        tag=UnfinishedEchoRules.normalize(tag);
        recent.remove(tag);recent.addLast(tag);while(recent.size()>4)recent.removeFirst();setDirty();
    }
    Clip choose(long now,boolean manual,boolean old,int random){
        var choices=new ArrayList<Clip>();
        for(Clip clip:slots)if(clip!=null&&!recent.contains(clip.tag())
                &&(!old||UnfinishedEchoRules.oldEnough(now,clip.at(),manual)))choices.add(clip);
        return choices.isEmpty()?null:choices.get(Math.floorMod(random,choices.size()));
    }
    boolean erase(){
        if(readOnly)return false;
        Arrays.fill(slots,null);recent.clear();lastKind=null;setDirty();return true;
    }
    int count(){int n=0;for(Clip clip:slots)if(clip!=null)n++;return n;}
    static DreadMemory load(CompoundTag t,HolderLookup.Provider lookup){
        var d=new DreadMemory();
        if(t.getInt("Version")!=1){d.readOnly=true;return d;}
        for(int i=0;i<SLOTS;i++){
            String tag=t.getString("Tag"+i);byte[] bytes=t.getByteArray("Pcm"+i);
            if(!UnfinishedEchoRules.allowedRecording(tag)||bytes.length<MIN*2||bytes.length>MAX*2||bytes.length%2!=0)continue;
            short[] pcm=new short[bytes.length/2];
            ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(pcm);
            d.slots[i]=new Clip(UnfinishedEchoRules.normalize(tag),Math.max(0,t.getLong("At"+i)),pcm);
        }
        for(int i=0;i<4;i++){
            String tag=t.getString("Recent"+i);
            if(UnfinishedEchoRules.allowedRecording(tag))d.recent.add(UnfinishedEchoRules.normalize(tag));
        }
        try{d.lastKind=UnfinishedEchoRules.Kind.valueOf(t.getString("Kind"));}catch(IllegalArgumentException ignored){}
        return d;
    }
    @Override public CompoundTag save(CompoundTag t,HolderLookup.Provider lookup){
        t.putInt("Version",1);
        for(int i=0;i<SLOTS;i++){
            Clip clip=slots[i];if(clip==null){t.remove("Tag"+i);t.remove("Pcm"+i);t.remove("At"+i);continue;}
            t.putString("Tag"+i,clip.tag());t.putLong("At"+i,clip.at());
            byte[] bytes=new byte[clip.pcm().length*2];
            ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().put(clip.pcm());
            t.putByteArray("Pcm"+i,bytes);
        }
        int i=0;for(String tag:recent)t.putString("Recent"+(i++),tag);
        for(;i<4;i++)t.remove("Recent"+i);
        if(lastKind!=null)t.putString("Kind",lastKind.name());else t.remove("Kind");
        return t;
    }
}
