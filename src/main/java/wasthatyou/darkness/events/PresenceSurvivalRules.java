package wasthatyou.darkness.events;

/** Pure policy helpers; world recipes and actual slots remain authoritative. */
final class PresenceSurvivalRules {
    private PresenceSurvivalRules(){}
    static int smeltBatch(int inputCount,boolean sameFuelStack,boolean coal,boolean charcoal){
        int available=Math.max(0,inputCount-(sameFuelStack?1:0));
        return Math.min(available,coal?8:charcoal?3:4);
    }
    static boolean usableTool(int maxDamage,int damage){
        return maxDamage<=0||maxDamage-damage>Math.min(5,Math.max(1,maxDamage/10));
    }
    static boolean urgentFood(int hunger,float health,float maxHealth){
        return hunger<10||health<maxHealth*.55f;
    }
}
