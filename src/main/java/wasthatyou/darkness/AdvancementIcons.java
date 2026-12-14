package wasthatyou.darkness;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;

/** Icon-only items: no creative tab entries, recipes, or gameplay behavior. */
final class AdvancementIcons {
    private AdvancementIcons(){}
    static void initialize(){
        for(String name:new String[]{"something_is_wrong","before_nightfall","not_yet","another_morning","powerless","not_a_sound","adaptation"}){
            Registry.register(BuiltInRegistries.ITEM,
                    ResourceLocation.fromNamespaceAndPath("was-that-you","icon_"+name),
                    new Item(new Item.Properties()));
        }
    }
}
