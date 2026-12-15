package wasthatyou.darkness.events;
final class PresenceStationCommitment {
    private PresenceStationCommitment(){}
    static boolean canPlace(boolean carried,boolean known,boolean input,boolean fuel){
        return carried&&!known&&input&&fuel;
    }
    static boolean canPackForGoal(String goal,boolean foodCommitment){
        return !foodCommitment&&switch(goal){
            case "MINE","EXPLORE","BUILD","STORE" -> true;
            default -> false;
        };
    }
}
