package wasthatyou.darkness;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;

/** Icon-only items: no creative tab entries, recipes, or gameplay behavior. */
final class AdvancementIcons {
    private AdvancementIcons(){}
    static void initialize(){
        for(String name:new String[]{"a_little_warmer","adaptation","another_morning","before_nightfall","not_a_sound","not_yet","powerless","root","safe_for_now","something_is_wrong","too_late","under_the_weather"}){
            Registry.register(BuiltInRegistries.ITEM,
                    ResourceLocation.fromNamespaceAndPath("was-that-you","icon_"+name),
                    new Item(new Item.Properties()));
        }
    }
}
