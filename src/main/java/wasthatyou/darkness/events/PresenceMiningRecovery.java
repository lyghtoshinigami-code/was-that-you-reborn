package wasthatyou.darkness.events;

/** Do not repeatedly treat unproductive or broken routes as proven resource sites. */
final class PresenceMiningRecovery {
    private PresenceMiningRecovery(){}
    static boolean reuse(int iron,int failures,boolean cave,int depth){
        if(failures>=3)return false;
        if(iron>0)return true;
        if(failures>0)return false;
        return cave||depth<24;
    }
    static long retryTicks(int failures,int iron){
        return (iron>0?2400L:6000L)*Math.clamp(failures,1,5);
    }
}
