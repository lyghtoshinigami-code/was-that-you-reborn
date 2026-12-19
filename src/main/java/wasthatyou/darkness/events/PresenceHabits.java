package wasthatyou.darkness.events;

/** Stable per-subject routine: revisiting a time of day preserves the same tendencies. */
public final class PresenceHabits {
    private PresenceHabits(){}
    public enum Habit { WALK, INSPECT, REST, WATCH, IMITATE }
    public static final int NEAR=12, RELOCATE=48, LOST=80;
    public static Habit at(long time,long seed,long day,boolean learnedWood){
        long slot=Math.floorDiv(Math.floorMod(time,24000L),600L);
        long mixed=seed ^ (slot*0x9E3779B97F4A7C15L);
        mixed^=mixed>>>33;mixed*=0xff51afd7ed558ccdL;mixed^=mixed>>>33;
        int r=(int)Math.floorMod(mixed,100);
        boolean night=NocturnalPresenceRules.night(time);
        if(night&&r<45)return Habit.REST;
        if(day>=7&&learnedWood&&r>=80)return Habit.IMITATE;
        if(day>=3&&r>=68&&r<80)return Habit.WATCH;
        if(r<22||r>=92)return Habit.REST;
        if(r<58)return Habit.WALK;
        return Habit.INSPECT;
    }
    public static boolean withinRoutine(double distance){return distance>=NEAR&&distance<=RELOCATE;}
}
