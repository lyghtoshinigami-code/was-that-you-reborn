package wasthatyou.lab.mixin;

import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import wasthatyou.darkness.events.ListeningEntity;
import wasthatyou.darkness.events.PursuerTargetMemory;

@Mixin(value=ListeningEntity.class,remap=false)
public interface EvidenceProbe {
    @Accessor("targetMemory") PursuerTargetMemory<Vec3> evidence();
    @Accessor("searchStarted") int searchStarted();
}
