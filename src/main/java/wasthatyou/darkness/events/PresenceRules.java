package wasthatyou.darkness.events;
public final class PresenceRules {
    public enum Mode { PERIPHERAL, WATCHER, PASSING, CURIOSITY }
    private PresenceRules(){}
    public static boolean unlocked(Mode mode,long day){return day>=switch(mode){case PERIPHERAL->2;case WATCHER,PASSING,CURIOSITY->3;};}
    public static boolean peripheral(double dot){return dot>=0.20&&dot<=0.72;}
    public static boolean direct(double dot){return dot>=0.90;}
    // Specialized apparition uses the edge of a typical horizontal view, not the old broad encounter cone.
    public static boolean manifestationPeripheral(double dot){return dot>=0.62&&dot<=0.83;}
    public static boolean manifestationDirect(double dot){return dot>=0.88;}
    public static boolean mayLearn(long day){return day>=4;}
    public static int nextIndex(int previous,int choice,int count){return count<=1?0:previous<0?Math.floorMod(choice,count):(previous+1+Math.floorMod(choice,count-1))%count;}
}
