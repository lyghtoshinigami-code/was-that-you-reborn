package wasthatyou.darkness.events;

import java.util.UUID;

/** Short-term confirmed evidence, independent of movement and animation timers. */
public final class PursuerTargetMemory<P> {
    public static final int RETENTION_TICKS=400;
    public enum Sense { SIGHT, SOUND }
    public record Evidence<P>(UUID player,P position,long tick,Sense sense){}
    private Evidence<P> last;
    private boolean committedPursuit;
    public boolean active(long now){return last!=null&&now>=last.tick()&&now-last.tick()<RETENTION_TICKS;}
    public Evidence<P> current(long now){return active(now)?last:null;}
    /** A remembered position may be investigated for longer than a continuous visual lock. */
    public boolean tracking(long now){
        return active(now)&&last.sense()==Sense.SIGHT&&now-last.tick()<=1;
    }
    /** Locomotion commitment is separate from visual lock. Only an actual sight-led pursuit starts it. */
    public void commitVisualPursuit(long now){
        if(tracking(now)&&last.player()!=null)committedPursuit=true;
    }
    /** Keep the running gait toward confirmed evidence until arrival or expiry, even after loss of sight. */
    public boolean continuingPursuit(long now){return active(now)&&committedPursuit;}
    public void endPursuit(){committedPursuit=false;}
    public boolean accepts(UUID player,long now){
        return !active(now)||last.player()==null||last.player().equals(player);
    }
    public boolean observe(UUID player,P position,long now,Sense sense){
        if(position==null||sense==null||!accepts(player,now))return false;
        if(last!=null&&now<last.tick())return false;
        if(active(now)&&last.sense()==Sense.SIGHT&&sense==Sense.SOUND&&now-last.tick()<=1)return false;
        // A different source or a new hunt must never inherit the old gait.
        if(!active(now)||!java.util.Objects.equals(last.player(),player))endPursuit();
        last=new Evidence<>(player,position,now,sense);
        return true;
    }
    public void clear(){last=null;endPursuit();}
}
