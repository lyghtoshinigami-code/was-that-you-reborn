package wasthatyou.lab.smartnpc;
import com.pla.smart_npc.entity.PlayerNpcEntity;
import com.pla.smart_npc.clazz.PlayerNpcInterest;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.EquipmentSlot;

/** Only chooses an allowed native job from actual equipment/inventory. */
public final class OtherObjectives {
    private OtherObjectives() {}
    public static PlayerNpcInterest choose(PlayerNpcEntity npc, long day) {
        boolean stone = false, iron = false;
        int food = 0;
        var inv = npc.getInventory();
        for (int i = -2; i < inv.getContainerSize(); i++) {
            ItemStack stack = i == -2 ? npc.getItemBySlot(EquipmentSlot.MAINHAND)
                : i == -1 ? npc.getItemBySlot(EquipmentSlot.OFFHAND) : inv.getItem(i);
            boolean high = stack.is(Items.IRON_PICKAXE) || stack.is(Items.DIAMOND_PICKAXE) || stack.is(Items.NETHERITE_PICKAXE);
            iron |= high;
            stone |= high || stack.is(Items.STONE_PICKAXE);
            if (stack.has(DataComponents.FOOD)) food += stack.getCount();
        }
        PlayerNpcInterest job;
        if (!stone) job = PlayerNpcInterest.MINING;
        else if (food < 4 && npc.hasInterest(PlayerNpcInterest.FARMING)) job = PlayerNpcInterest.FARMING;
        else if (!iron) job = PlayerNpcInterest.MINING;
        else if (Math.floorMod(day, 4) == 3 && ((MemoryAccess)npc).wty$memory().preference() != null) {
            // Learned preference influences only an occasional day after basic survival.
            job = PlayerNpcInterest.valueOf(((MemoryAccess)npc).wty$memory().preference().name());
        }
        else if (Math.floorMod(day, 3) == 0) job = PlayerNpcInterest.BUILDING;
        else if (Math.floorMod(day, 3) == 1) job = PlayerNpcInterest.MINING;
        else job = PlayerNpcInterest.EXPLORING;
        return npc.hasInterest(job) ? job : PlayerNpcInterest.MINING;
    }
}
