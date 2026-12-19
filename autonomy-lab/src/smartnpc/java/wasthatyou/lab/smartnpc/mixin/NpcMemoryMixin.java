package wasthatyou.lab.smartnpc.mixin;

import wasthatyou.lab.smartnpc.*;
import com.pla.smart_npc.clazz.PlayerNpcInterest;
import com.pla.smart_npc.entity.PlayerNpcEntity;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.level.Level;
import net.minecraft.world.effect.MobEffects;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerNpcEntity.class)
public abstract class NpcMemoryMixin extends PathfinderMob implements MemoryAccess, ResidenceAccess {
    @Unique private boolean wty$settlementUnlocked;
    @Override public boolean wty$maySettle() { return wty$settlementUnlocked; }

    @Inject(method = "hasInterest", at = @At("HEAD"), cancellable = true, remap = false)
    private void wty$settlementInterest(PlayerNpcInterest interest, CallbackInfoReturnable<Boolean> cir) {
        if (!wty$settlementUnlocked && (interest == PlayerNpcInterest.BUILDING || interest == PlayerNpcInterest.FARMING)
                && "other".equals(PersonaLab.role((PlayerNpcEntity)(Object)this))) cir.setReturnValue(false);
    }
    protected NpcMemoryMixin(EntityType<? extends PathfinderMob> type, Level level) { super(type, level); }
    // Mob's constructor calls registerGoals before subclass/mixin field initializers.
    // Lazily allocate once, so the goal and the tick/save hooks share the same state.
    @Unique private OtherPresenceState wty$presence;
    @Unique private OtherPresenceState wty$presenceState() {
        if (wty$presence == null) wty$presence = new OtherPresenceState();
        return wty$presence;
    }
    @Shadow(remap = false) private long selectedDailyJobDay;
    @Shadow(remap = false) private PlayerNpcInterest selectedDailyJobInterest;
    @Shadow(remap = false) private void selectDailyJob(long day, PlayerNpcInterest job, String reason) { throw new AssertionError(); }

    @Inject(method = "registerGoals", at = @At("TAIL"))
    private void wty$registerCuriosity(CallbackInfo ci) {
        this.goalSelector.addGoal(4, new OtherCuriosityGoal((PlayerNpcEntity)(Object)this, wty$presenceState()));
    }

    @Inject(method = "tickDailyJobSelection", at = @At("HEAD"), cancellable = true, remap = false)
    private void wty$dailyObjective(ServerLevel level, CallbackInfo ci) {
        PlayerNpcEntity npc = (PlayerNpcEntity)(Object)this;
        if (!"other".equals(PersonaLab.role(npc)) || !npc.hasInterest(PlayerNpcInterest.MINING)) return;
        long day = level.getDayTime() / 24000L;
        if (selectedDailyJobDay != day || selectedDailyJobInterest == null || !npc.hasInterest(selectedDailyJobInterest)) {
            PlayerNpcInterest job = OtherObjectives.choose(npc, day);
            selectDailyJob(day, job, "WTY daily objective");
            PersonaLab.LOG.info("Other day {} objective {}", day, job);
        }
        ci.cancel();
    }

    // Do not let a farm or house lock prevent the first tools from being earned.
    @Inject(method = "isBuildingBaseSelectionLocked", at = @At("HEAD"), cancellable = true, remap = false)
    private void wty$houseGate(CallbackInfoReturnable<Boolean> cir) {
        PlayerNpcEntity npc = (PlayerNpcEntity)(Object)this;
        if ("other".equals(PersonaLab.role(npc)) && selectedDailyJobInterest != PlayerNpcInterest.BUILDING)
            cir.setReturnValue(false);
    }
    @Inject(method = "isFarmingBaseSelectionLocked", at = @At("HEAD"), cancellable = true, remap = false)
    private void wty$farmGate(CallbackInfoReturnable<Boolean> cir) {
        PlayerNpcEntity npc = (PlayerNpcEntity)(Object)this;
        if ("other".equals(PersonaLab.role(npc)) && selectedDailyJobInterest != PlayerNpcInterest.FARMING)
            cir.setReturnValue(false);
    }
    @Unique private final PersonaMemory wty$memory = new PersonaMemory();
    @Override public PersonaMemory wty$memory() { return wty$memory; }

    @Inject(method = "tick", at = @At("TAIL"))
    private void wty$observe(CallbackInfo ci) {
        PlayerNpcEntity npc = (PlayerNpcEntity)(Object)this;
        if (!(npc.level() instanceof ServerLevel level) || PersonaLab.role(npc).isEmpty()
                || !npc.isAlive()) return;
        if ("other".equals(PersonaLab.role(npc))) {
            wty$presenceState().tick(npc, level);
            if (!wty$settlementUnlocked && npc.tickCount % 100 == 0 && PlayerResidence.established(level)) {
                wty$settlementUnlocked = true;
                PersonaLab.LOG.info("Other settlement unlocked: player has established a sheltered respawn bed");
            }
        }
        if (npc.tickCount % 40 != 0) return;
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
        wty$presenceState().save(tag);
        tag.putBoolean("WTYSettlementUnlocked", wty$settlementUnlocked);
    }
    @Inject(method = "readAdditionalSaveData", at = @At("TAIL"))
    private void wty$read(CompoundTag tag, CallbackInfo ci) {
        CompoundTag m = tag.getCompound("WTYPersonaMemory");
        wty$memory.restore(m.getLong("Sightings"), m.getLong("Observations"), m.getIntArray("Scores"));
        wty$presenceState().load(tag);
        wty$settlementUnlocked = tag.getBoolean("WTYSettlementUnlocked");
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
