package wasthatyou.darkness.events;
public final class PresenceRules {
    public enum Mode { PERIPHERAL, WATCHER, PASSING, CURIOSITY }
    private PresenceRules(){}
    public static boolean unlocked(Mode mode,long day){return day>=switch(mode){case PERIPHERAL->2;case WATCHER,PASSING,CURIOSITY->3;};}
    public static boolean peripheral(double dot){return dot>=0.20&&dot<=0.72;}
    public static boolean direct(double dot){return dot>=0.90;}
    public static boolean mayLearn(long day){return day>=4;}
    public static int nextIndex(int previous,int choice,int count){return count<=1?0:previous<0?Math.floorMod(choice,count):(previous+1+Math.floorMod(choice,count-1))%count;}
}
