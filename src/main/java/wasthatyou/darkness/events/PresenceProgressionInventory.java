package wasthatyou.darkness.events;

import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import java.util.ArrayList;
import java.util.List;

/** Inspect real equipment and carried stacks; never a simulated milestone flag. */
final class PresenceProgressionInventory {
    private PresenceProgressionInventory(){}
    private static boolean usable(ItemStack s){
        return !s.isEmpty()&&(!s.isDamageableItem()||PresenceSurvivalRules.usableTool(s.getMaxDamage(),s.getDamageValue()));
    }
    private static boolean has(List<ItemStack> stacks,Item... items){
        for(var s:stacks)if(usable(s))for(var item:items)if(s.is(item))return true;
        return false;
    }
    private static int tier(List<ItemStack> stacks,Item wood,Item gold,Item stone,Item iron,Item diamond,Item netherite){
        if(has(stacks,diamond,netherite))return 4;
        if(has(stacks,iron))return 3;
        if(has(stacks,stone))return 2;
        return has(stacks,wood,gold)?1:0;
    }
    static PresenceProgression.Stock read(OtherPresenceEntity body,SimpleContainer inventory){
        var stacks=new ArrayList<ItemStack>();
        for(int i=0;i<inventory.getContainerSize();i++)stacks.add(inventory.getItem(i));
        for(var slot:EquipmentSlot.values())if(slot==EquipmentSlot.MAINHAND||slot==EquipmentSlot.OFFHAND||slot.getType()==EquipmentSlot.Type.HUMANOID_ARMOR)
            stacks.add(body.getItemBySlot(slot));
        int torches=0;for(var s:stacks)if(s.is(Items.TORCH))torches+=s.getCount();
        return new PresenceProgression.Stock(
            tier(stacks,Items.WOODEN_PICKAXE,Items.GOLDEN_PICKAXE,Items.STONE_PICKAXE,Items.IRON_PICKAXE,Items.DIAMOND_PICKAXE,Items.NETHERITE_PICKAXE),
            tier(stacks,Items.WOODEN_SWORD,Items.GOLDEN_SWORD,Items.STONE_SWORD,Items.IRON_SWORD,Items.DIAMOND_SWORD,Items.NETHERITE_SWORD),
            tier(stacks,Items.WOODEN_AXE,Items.GOLDEN_AXE,Items.STONE_AXE,Items.IRON_AXE,Items.DIAMOND_AXE,Items.NETHERITE_AXE),
            has(stacks,Items.IRON_CHESTPLATE,Items.DIAMOND_CHESTPLATE,Items.NETHERITE_CHESTPLATE),
            has(stacks,Items.IRON_LEGGINGS,Items.DIAMOND_LEGGINGS,Items.NETHERITE_LEGGINGS),
            has(stacks,Items.IRON_HELMET,Items.DIAMOND_HELMET,Items.NETHERITE_HELMET),
            has(stacks,Items.IRON_BOOTS,Items.DIAMOND_BOOTS,Items.NETHERITE_BOOTS),torches);
    }
    static Item item(PresenceProgression.Stage stage){
        return switch(stage){
            case WOOD_PICK -> Items.WOODEN_PICKAXE;
            case STONE_PICK -> Items.STONE_PICKAXE;
            case IRON_PICK -> Items.IRON_PICKAXE;
            case IRON_SWORD -> Items.IRON_SWORD;
            case IRON_AXE -> Items.IRON_AXE;
            case IRON_CHEST -> Items.IRON_CHESTPLATE;
            case IRON_LEGS -> Items.IRON_LEGGINGS;
            case IRON_HELMET -> Items.IRON_HELMET;
            case IRON_BOOTS -> Items.IRON_BOOTS;
            case TORCHES -> Items.TORCH;
            case DIAMOND_PICK -> Items.DIAMOND_PICKAXE;
            case COMPLETE -> null;
        };
    }
}
