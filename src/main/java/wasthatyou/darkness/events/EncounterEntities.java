package wasthatyou.darkness.events;

import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;

public final class EncounterEntities {
    public static final EntityType<ListeningEntity> LISTENER=Registry.register(BuiltInRegistries.ENTITY_TYPE,
        ResourceLocation.fromNamespaceAndPath("was-that-you","listener"),
        EntityType.Builder.<ListeningEntity>of(ListeningEntity::new,MobCategory.MONSTER).sized(1.35f,2.75f)
            .noSave().clientTrackingRange(8).updateInterval(2).build("was-that-you:listener"));
    public static final EntityType<OtherPresenceEntity> OTHER=Registry.register(BuiltInRegistries.ENTITY_TYPE,
        ResourceLocation.fromNamespaceAndPath("was-that-you","other_presence"),
        EntityType.Builder.<OtherPresenceEntity>of(OtherPresenceEntity::new,MobCategory.MISC).sized(0.60f,1.95f)
            .noSave().clientTrackingRange(10).updateInterval(2).build("was-that-you:other_presence"));
    public static final Item LISTENER_SPAWN_EGG=Registry.register(BuiltInRegistries.ITEM,
        ResourceLocation.fromNamespaceAndPath("was-that-you","listener_spawn_egg"),
        new SpawnEggItem(LISTENER,0x282B30,0x6B6256,new Item.Properties()));
    private EncounterEntities(){}
    public static void initialize(){
        ManifestationParticles.initialize();
        FabricDefaultAttributeRegistry.register(LISTENER,ListeningEntity.attributes());
        FabricDefaultAttributeRegistry.register(OTHER,OtherPresenceEntity.attributes());
        ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.SPAWN_EGGS).register(entries->entries.accept(LISTENER_SPAWN_EGG));
    }
}
