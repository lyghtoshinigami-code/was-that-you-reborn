package wasthatyou.awakening.mixin;

import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import wasthatyou.awakening.ObserverRuntime;
import wasthatyou.awakening.fabric.MindHost;

/** Storage only. No injected tick, world, save or RNG method. */
@Mixin(MinecraftServer.class)
abstract class MindServerMixin implements MindHost {
    @Unique private ObserverRuntime wtyMindRuntime;

    @Override public ObserverRuntime wtyMindObserver() { return wtyMindRuntime; }
    @Override public void wtyMindObserver(ObserverRuntime observer) { wtyMindRuntime = observer; }
}
