package wasthatyou.darkness.events;

/** Minecraft-only movement risk budget, in health points and block units. */
final class PresenceTraversalRules {
    static int estimatedFallDamage(double drop){return Math.max(0,(int)Math.ceil(drop-3));}
    static boolean acceptDrop(double drop,boolean water,double health){
        if(drop<0||drop>20)return false;
        if(water)return health>2;
        int damage=estimatedFallDamage(drop);
        return damage<=6&&health-damage>=Math.max(4,health*.55);
    }
    static boolean acceptGap(double distance,double rise){return distance>=1.5&&distance<=2.8&&rise<=1&&rise>=-3;}
    static boolean acceptTower(int height,int blocks){return height>=2&&height<=8&&blocks>=height;}
}
