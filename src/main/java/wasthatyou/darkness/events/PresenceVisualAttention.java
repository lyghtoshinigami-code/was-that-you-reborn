package wasthatyou.darkness.events;
/** Peripheral information must not replace executable local dependencies. */
final class PresenceVisualAttention {
    private PresenceVisualAttention(){}
    static int rays(int age,boolean exploring,boolean physicalWork){
        if(physicalWork)return 0;
        return exploring?(age%5==0?4:0):(age%10==0?2:0);
    }
    static boolean detour(String next,boolean local,boolean visible,boolean surface,boolean blocked){
        if(local||!visible||!surface)return false;
        return switch(next){
            case "ORE","DIAMOND" -> true;
            case "CHARCOAL","SET_KILN" -> blocked;
            default -> false;
        };
    }
    static double guideBonus(double gain){return Math.max(-18,Math.min(100,gain*8));}
}
