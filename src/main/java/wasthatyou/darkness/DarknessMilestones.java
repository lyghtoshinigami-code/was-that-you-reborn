package wasthatyou.darkness;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;

/** Per-player, per-world persistent introduction; native advancement IDs never change. */
public final class DarknessMilestones extends SavedData {
    private boolean introduced;
    private DarknessMilestones(){}
    private static DarknessMilestones load(CompoundTag tag,HolderLookup.Provider provider){
        var data=new DarknessMilestones();data.introduced=tag.getBoolean("introduced");return data;
    }
    @Override public CompoundTag save(CompoundTag tag,HolderLookup.Provider provider){
        tag.putBoolean("introduced",introduced);return tag;
    }
    private static DarknessMilestones get(ServerPlayer p){
        return p.getServer().overworld().getDataStorage().computeIfAbsent(
            new Factory<>(DarknessMilestones::new,DarknessMilestones::load,null),
            "wty_darkness_history_"+p.getUUID());
    }
    private static net.minecraft.advancements.AdvancementHolder advancement(ServerPlayer p,String name){
        return p.getServer().getAdvancements().get(ResourceLocation.fromNamespaceAndPath("was-that-you","reborn/"+name));
    }
    public static boolean earned(ServerPlayer p,String name){
        var a=advancement(p,name);return a!=null&&p.getAdvancements().getOrStartProgress(a).isDone();
    }
    public static void award(ServerPlayer p,String name){
        var a=advancement(p,name);
        if(a!=null)p.getAdvancements().award(a,"event");
    }
    /** Reconcile old saved history with native advancement data after load/reload. */
    public static void restoreIntroduction(ServerPlayer p){
        if(get(p).introduced&&!earned(p,"something_is_wrong"))award(p,"something_is_wrong");
    }
    static boolean introduce(ServerPlayer p){
        var history=get(p);
        if(history.introduced){restoreIntroduction(p);return false;}
        var a=advancement(p,"something_is_wrong");
        boolean previouslySeen=a!=null&&p.getAdvancements().getOrStartProgress(a).isDone();
        history.introduced=true;history.setDirty();
        if(previouslySeen)return false;
        award(p,"something_is_wrong");
        return true;
    }
}
