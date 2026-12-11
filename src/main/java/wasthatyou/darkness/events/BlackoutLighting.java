package wasthatyou.darkness.events;

import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.lighting.LevelLightEngine;

/** A temporary effective-light layer: no modifications to stored light arrays or block states. */
public final class BlackoutLighting {
    private static final Map<Object,BlackoutRegion> MASKS=new WeakHashMap<>();
    private BlackoutLighting(){}
    public static synchronized void set(LevelLightEngine engine,BlackoutRegion region){
        Object block=engine.getLayerListener(LightLayer.BLOCK);
        if(region==null){MASKS.remove(engine);MASKS.remove(block);}
        else {MASKS.put(engine,region);MASKS.put(block,region);}
    }
    public static synchronized boolean masked(Object engine,BlockPos pos){
        var r=MASKS.get(engine);
        return r!=null&&r.contains(pos.getX(),pos.getY(),pos.getZ());
    }
}
