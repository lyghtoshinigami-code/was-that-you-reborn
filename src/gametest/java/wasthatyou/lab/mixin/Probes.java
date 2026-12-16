package wasthatyou.lab.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import wasthatyou.darkness.events.ListeningEntity;
import wasthatyou.darkness.events.PursuerLab;

// Test-only, same server thread. Time includes all of the entity's tick (including vanilla).
@Mixin(value=ListeningEntity.class, remap=false)
abstract class TickProbe {
    @Inject(method="tick", at=@At("HEAD"))
    private void begin(CallbackInfo ci) { PursuerLab.ticking = true; PursuerLab.started = System.nanoTime(); }

    @Inject(method="tick", at=@At("RETURN"))
    private void end(CallbackInfo ci) { PursuerLab.nanos.add(System.nanoTime() - PursuerLab.started); PursuerLab.ticking = false; }

    @Inject(method="createSizedPath", at=@At("HEAD"))
    private void nativePlan(CallbackInfoReturnable<?> cir) { PursuerLab.nativePlans++; }
}

@Mixin(targets="wasthatyou.darkness.events.PursuerLocalNavigator", remap=false)
abstract class LocalProbe {
    @Inject(method="plan", at=@At("HEAD"))
    private void localPlan(CallbackInfoReturnable<?> cir) { PursuerLab.localCalls++; }
}

@Mixin(targets="wasthatyou.darkness.events.PursuerSensors", remap=false)
abstract class LightProbe {
    @Inject(method="sample", at=@At("HEAD"))
    private void light(CallbackInfoReturnable<?> cir) { PursuerLab.lightSamples++; }
}

@Mixin(targets="wasthatyou.darkness.events.PursuerTerrain", remap=false)
abstract class BodyProbe {
    @Inject(method="clear", at=@At("HEAD"))
    private static void body(CallbackInfoReturnable<?> cir) { PursuerLab.bodyChecks++; }
}

// Count Minecraft block shape iterators opened synchronously during the entity tick.
// This includes vanilla movement and planning, and excludes arena construction.
@Mixin(value=net.minecraft.world.level.BlockCollisions.class, remap=false)
abstract class CollisionProbe {
    @Inject(method="<init>", at=@At("RETURN"))
    private void query(CallbackInfo ci) {
        if (PursuerLab.ticking) PursuerLab.blockQueries++;
    }
}
