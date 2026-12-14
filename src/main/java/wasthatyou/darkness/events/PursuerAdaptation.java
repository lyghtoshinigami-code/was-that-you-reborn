package wasthatyou.darkness.events;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import java.nio.file.Files;
import java.util.Properties;
import net.fabricmc.loader.api.FabricLoader;

/** Per-world persistent day high-water mark; sleep advances days, time rewinds do not undo adaptation. */
public final class PursuerAdaptation extends SavedData {
    private long highestDay=1;
    private boolean discovered, authorized;
    private static int repel=PursuerLightRules.REPEL_DEFAULT,boundary=PursuerLightRules.BOUNDARY_DEFAULT;
    private PursuerAdaptation(){}
    private static PursuerAdaptation load(CompoundTag n,HolderLookup.Provider provider){
        var d=new PursuerAdaptation();d.highestDay=Math.max(1,n.getLong("highestDay"));d.discovered=n.getBoolean("discovered");d.authorized=n.getBoolean("authorized");return d;
    }
    @Override public CompoundTag save(CompoundTag n,HolderLookup.Provider provider){n.putLong("highestDay",highestDay);n.putBoolean("discovered",discovered);n.putBoolean("authorized",authorized);return n;}
    private static PursuerAdaptation data(ServerLevel level){
        return level.getServer().overworld().getDataStorage().computeIfAbsent(new Factory<>(PursuerAdaptation::new,PursuerAdaptation::load,null),"wty_pursuer_adaptation");
    }
    public static long day(ServerLevel level){
        var world=level.getServer().overworld();
        var d=data(level);
        long day=1+Math.max(0,Math.max(world.getGameTime(),world.getDayTime()))/24000L;
        if(day>d.highestDay){d.highestDay=day;d.setDirty();}
        return d.highestDay;
    }
    public static boolean discovered(ServerLevel level){return data(level).discovered;}
    public static boolean available(ServerLevel level){return !discovered(level)&&(data(level).authorized||day(level)>=3);}
    public static void authorize(ServerLevel level){var d=data(level);d.authorized=true;d.setDirty();}
    public static boolean complete(ServerLevel level){if(!available(level))return false;var d=data(level);d.discovered=true;d.setDirty();return true;}
    public static void reset(ServerLevel level){var d=data(level);d.discovered=false;d.authorized=false;d.setDirty();}
    public static int tolerance(ServerLevel level){return discovered(level)?10:1;}
    public static int repelThreshold(){return repel;}
    public static int boundaryTicks(){return boundary;}
    public static void loadOptions(){
        repel=PursuerLightRules.REPEL_DEFAULT;boundary=PursuerLightRules.BOUNDARY_DEFAULT;
        try{
            var file=FabricLoader.getInstance().getConfigDir().resolve("wty-pursuer-light.properties");
            Files.createDirectories(file.getParent());
            if(!Files.exists(file))Files.writeString(file,"# Actual light at the body; restart world to apply.\nrepelLight=12\nboundaryTicks=400\n");
            var p=new Properties();try(var reader=Files.newBufferedReader(file)){p.load(reader);}
            repel=Math.max(11,Math.min(15,Integer.parseInt(p.getProperty("repelLight","12"))));
            boundary=Math.max(100,Math.min(1200,Integer.parseInt(p.getProperty("boundaryTicks","400"))));
        }catch(Exception ex){repel=12;boundary=400;System.err.println("[WTY] Pursuer light config defaults: "+ex.getMessage());}
    }
}
