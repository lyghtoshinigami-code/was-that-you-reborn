package wasthatyou.darkness.events;
final class PresenceWorksitePolicy {
    private PresenceWorksitePolicy(){}
    static boolean localWorkWins(String step,String selected,boolean hurt,boolean hungry){
        if(hurt||hungry)return false;
        boolean local=switch(step){
            case "BOARDS","STICKS","TABLE","SET_TABLE","WOOD_PICK","STONE_PICK","KILN","SET_KILN",
                 "TORCH","IRON_PICK","IRON_AXE","IRON_SWORD","ARMOR","STONE_HOE","BREAD",
                 "DIAMOND_PICK","DIAMOND_SWORD","DIAMOND_AXE" -> true;
            default -> false;
        };
        return local&&switch(selected){
            case "REST","OBSERVE_MOB","EXPLORE" -> true;
            default -> false;
        };
    }
}
