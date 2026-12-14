package wasthatyou.darkness.events;

/** Vanilla Java weapon profiles: damage includes the player's one-point base. */
final class PresenceCombatRules {
    enum Kind { HAND, SWORD, AXE }
    record Weapon(Kind kind,double damage,double speed,int durability) {
        int cooldown(){return (int)Math.ceil(20/Math.max(.1,speed));}
    }
    static double score(Weapon w,boolean hunt,int enemies,double targetHealth,boolean critPossible){
        if(w.kind()!=Kind.HAND&&w.durability()<=0)return -100;
        double burst=w.damage()*(critPossible?1.5:1);
        double dps=w.damage()*w.speed();
        double result=hunt||enemies<=1?burst*.75+dps*.25:dps*.8+w.damage()*.2;
        if(burst>=targetHealth)result+=hunt?5:2;
        if(enemies>=2&&w.kind()==Kind.SWORD)result+=Math.min(4,enemies)*2;
        if(w.kind()!=Kind.HAND&&w.durability()<=3)result-=4;
        return result;
    }
    static boolean critical(boolean hunt,int enemies,double health,double damage,boolean safe){
        return safe&&enemies<=1&&(hunt||health>damage)&&health>damage&&health<=damage*3;
    }
    static boolean retreat(double hp,int enemies){return hp<.35||enemies>=3&&hp<.55;}
    static boolean sweep(boolean ground,boolean sprint,boolean crit,Kind kind){return ground&&!sprint&&!crit&&kind==Kind.SWORD;}
}
