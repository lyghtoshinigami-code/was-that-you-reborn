package wasthatyou.darkness.events;

/** Pure invariants shared by the physical action executors. */
final class PresenceActionRules {
    private PresenceActionRules(){}
    static int breakTicks(float hardness,float speed,boolean harvest,boolean grounded,boolean submerged){
        if(hardness<0)return Integer.MAX_VALUE;
        if(hardness==0)return 1;
        double effective=Math.max(.0001,speed);
        if(!grounded)effective/=5;
        if(submerged)effective/=5;
        double ticks=Math.ceil(hardness*(harvest?30d:100d)/effective);
        return (int)Math.min(Integer.MAX_VALUE,Math.max(1,ticks));
    }
    static boolean recoveryMayProbe(boolean navigationActive,boolean intentionalWork,boolean resting){
        return navigationActive&&!intentionalWork&&!resting;
    }
    static boolean mayBuild(boolean hungry,boolean collecting,boolean urgentUpgrade,boolean fuelWork){
        return !hungry&&!collecting&&!urgentUpgrade&&!fuelWork;
    }
    static final int MAX_STAIR_STEPS=8;
    static boolean mineCandidate(boolean seekingStone,boolean stone,boolean ore,boolean sideOrAbove){
        return sideOrAbove&&(seekingStone?stone:ore);
    }
    static int mineTarget(boolean seekingStone,int stock){return seekingStone?12:stock+4;}
    static int retryDelay(boolean success,int consecutiveFailures){
        return success?30:80*Math.max(1,Math.min(5,consecutiveFailures));
    }
}
