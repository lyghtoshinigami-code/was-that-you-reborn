package wasthatyou.darkness.events;

import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;

public final class EncounterEntities {
    public static final EntityType<ListeningEntity> LISTENER=Registry.register(BuiltInRegistries.ENTITY_TYPE,
        ResourceLocation.fromNamespaceAndPath("was-that-you","listener"),
        EntityType.Builder.<ListeningEntity>of(ListeningEntity::new,MobCategory.MONSTER).sized(1.35f,2.75f)
            .noSave().noSummon().clientTrackingRange(8).updateInterval(2).build("was-that-you:listener"));
    private EncounterEntities(){}
    public static void initialize(){FabricDefaultAttributeRegistry.register(LISTENER,ListeningEntity.attributes());}
}
