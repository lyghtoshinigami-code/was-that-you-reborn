package wasthatyou.darkness.events;

/** Pure policy shared by movement and the portable station executor. */
final class PresenceStability {
    static boolean sprintHop(boolean sprint,boolean travel,boolean clear,boolean working,boolean grounded,int hunger,int sinceHop,double forward){
        return sprint&&travel&&clear&&!working&&grounded&&hunger>6&&sinceHop>=24&&forward>=.8;
    }
    static boolean canPack(boolean owned,boolean permanent,boolean loaded,boolean valid,boolean busy,boolean capacity){
        return owned&&!permanent&&loaded&&valid&&!busy&&capacity;
    }
    static boolean departure(String goal){
        return switch(goal){
            case "MINE","WOOD","EXPLORE","BUILD","FOOD","HUNT","STORE" -> true;
            default -> false;
        };
    }
    static boolean canReplace(int carried,boolean known,boolean pendingPickup){
        return carried==0&&!known&&!pendingPickup;
    }
    static boolean surveyForBlockedDependency(String step,boolean localStation){
        return !localStation&&switch(step){
            case "LOG","STONE","ORE","DIAMOND","SCOUT","SEEDS","SOW" -> true;
            default -> false;
        };
    }
}
