package wasthatyou.darkness.events;

import java.util.UUID;

/** Short-term confirmed evidence, independent of movement and animation timers. */
public final class PursuerTargetMemory<P> {
    public static final int RETENTION_TICKS=400;
    public enum Sense { SIGHT, SOUND }
    public record Evidence<P>(UUID player,P position,long tick,Sense sense){}
    private Evidence<P> last;
    public boolean active(long now){return last!=null&&now>=last.tick()&&now-last.tick()<RETENTION_TICKS;}
    public Evidence<P> current(long now){return active(now)?last:null;}
    /** A remembered position may be investigated for longer than a continuous visual lock. */
    public boolean tracking(long now){
        return active(now)&&last.sense()==Sense.SIGHT&&now-last.tick()<=1;
    }
    public boolean accepts(UUID player,long now){
        return !active(now)||last.player()==null||last.player().equals(player);
    }
    public boolean observe(UUID player,P position,long now,Sense sense){
        if(position==null||sense==null||!accepts(player,now))return false;
        if(last!=null&&now<last.tick())return false;
        if(active(now)&&last.sense()==Sense.SIGHT&&sense==Sense.SOUND&&now-last.tick()<=1)return false;
        last=new Evidence<>(player,position,now,sense);
        return true;
    }
    public void clear(){last=null;}
}
