package wasthatyou.darkness.events;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/** One native purpose, never an independent milestone list. */
record PresenceHybridRequest(Item item,int additional){
    static PresenceHybridRequest forStep(PresenceKnowledge step,int priorFailures,int missingMine){
        if(step==null)return null;
        int amount=Math.max(1,Math.min(8,missingMine));
        return switch(step){
            case STONE -> priorFailures>0?new PresenceHybridRequest(Items.COBBLESTONE,amount):null;
            case COAL -> priorFailures>0?new PresenceHybridRequest(Items.COAL,amount):null;
            case ORE -> priorFailures>0?new PresenceHybridRequest(Items.RAW_IRON,amount):null;
            case DIAMOND -> priorFailures>0?new PresenceHybridRequest(Items.DIAMOND,amount):null;
            case WOOD_PICK -> new PresenceHybridRequest(Items.WOODEN_PICKAXE,1);
            case STONE_PICK -> new PresenceHybridRequest(Items.STONE_PICKAXE,1);
            case IRON_PICK -> new PresenceHybridRequest(Items.IRON_PICKAXE,1);
            case IRON_AXE -> new PresenceHybridRequest(Items.IRON_AXE,1);
            case IRON_SWORD -> new PresenceHybridRequest(Items.IRON_SWORD,1);
            case DIAMOND_PICK -> new PresenceHybridRequest(Items.DIAMOND_PICKAXE,1);
            case DIAMOND_AXE -> new PresenceHybridRequest(Items.DIAMOND_AXE,1);
            case DIAMOND_SWORD -> new PresenceHybridRequest(Items.DIAMOND_SWORD,1);
            default -> null;
        };
    }
}
