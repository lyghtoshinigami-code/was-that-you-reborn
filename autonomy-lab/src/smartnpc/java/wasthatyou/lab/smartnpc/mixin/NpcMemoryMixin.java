package wasthatyou.lab.smartnpc.mixin;

import wasthatyou.lab.smartnpc.*;
import com.pla.smart_npc.clazz.PlayerNpcInterest;
import com.pla.smart_npc.entity.PlayerNpcEntity;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerNpcEntity.class)
public abstract class NpcMemoryMixin implements MemoryAccess {
    @Unique private final PersonaMemory wty$memory = new PersonaMemory();
    @Override public PersonaMemory wty$memory() { return wty$memory; }

    @Inject(method = "tick", at = @At("TAIL"))
    private void wty$observe(CallbackInfo ci) {
        PlayerNpcEntity npc = (PlayerNpcEntity)(Object)this;
        if (!(npc.level() instanceof ServerLevel level) || PersonaLab.role(npc).isEmpty()
                || !npc.isAlive() || npc.tickCount % 40 != 0) return;
        for (var player : level.players()) {
            if (PersonaLab.sees(npc, player)) { wty$memory.sight(); break; }
        }
    }
    @Inject(method = "addAdditionalSaveData", at = @At("TAIL"))
    private void wty$write(CompoundTag tag, CallbackInfo ci) {
        CompoundTag m = new CompoundTag();
        m.putLong("Sightings", wty$memory.sightings());
        m.putLong("Observations", wty$memory.observations());
        m.putIntArray("Scores", wty$memory.snapshot());
        tag.put("WTYPersonaMemory", m);
    }
    @Inject(method = "readAdditionalSaveData", at = @At("TAIL"))
    private void wty$read(CompoundTag tag, CallbackInfo ci) {
        CompoundTag m = tag.getCompound("WTYPersonaMemory");
        wty$memory.restore(m.getLong("Sightings"), m.getLong("Observations"), m.getIntArray("Scores"));
    }
    // The upstream routine controller remains sole executor. Change only its next
    // daily job selection; never interrupt locked home/farm startup or emergency goals.
    @ModifyVariable(method = "selectDailyJob", at = @At("HEAD"), argsOnly = true, ordinal = 0, remap = false)
    private PlayerNpcInterest wty$preferObservedJob(PlayerNpcInterest original) {
        PlayerNpcEntity npc = (PlayerNpcEntity)(Object)this;
        if (original == null || !"mimic".equals(PersonaLab.role(npc))
                || npc.isBuildingBaseSelectionLocked() || npc.isFarmingBaseSelectionLocked()) return original;
        var activity = wty$memory.preference();
        if (activity == null) return original;
        var preferred = PlayerNpcInterest.valueOf(activity.name());
        return npc.hasInterest(preferred) ? preferred : original;
    }
}
