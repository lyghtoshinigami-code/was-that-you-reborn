package wasthatyou.darkness.events;

/** Pure timing of a blind creature's acoustic attention. No player identity or position. */
public final class PursuerAttention {
    public enum Phase { PATROL, TARGET, PURSUE }
    public static final int MIN_REACTION=20,MAX_REACTION=40,MEMORY=100;
    public static final int NORMAL_SOUND_REACTION=4,NORMAL_VISUAL_REACTION=5;
    private int reaction,memory,age;
    public Phase phase(){return memory<=0?Phase.PATROL:reaction>0?Phase.TARGET:Phase.PURSUE;}
    public int targetAge(){return phase()==Phase.TARGET?age:-1;}
    public boolean hear(int requestedDelay){
        boolean acquire=phase()==Phase.PATROL;
        memory=MEMORY;
        if(acquire){reaction=Math.max(MIN_REACTION,Math.min(MAX_REACTION,requestedDelay));age=0;}
        return acquire;
    }
    /** Ordinary pursuit reacts promptly. DEAD SILENCE retains the original reaction. */
    public boolean hearNormal(){
        boolean acquire=phase()==Phase.PATROL;
        memory=MEMORY;
        if(acquire){reaction=NORMAL_SOUND_REACTION;age=0;}
        return acquire;
    }
    public void confirmVisualNormal(){memory=MEMORY;reaction=NORMAL_VISUAL_REACTION;age=0;}
    /** A newly confirmed visual target gets a fresh authored reaction window. */
    public void confirmVisual(){
        memory=MEMORY;reaction=MIN_REACTION;age=0;
    }
    public void clear(){memory=0;reaction=0;age=0;}
    public void resumePursuit(){memory=MEMORY;reaction=0;age=0;}
    /** Ordinary attention follows actual evidence even when other modes paused its clock. */
    public Phase decideNormal(boolean evidence,boolean visible,boolean allowReaction){
        if(!evidence){clear();return Phase.PATROL;}
        if(phase()==Phase.PATROL){
            if(visible&&allowReaction)confirmVisualNormal();
            else resumePursuit();
        }else{
            hearNormal();
            tick();
        }
        return phase();
    }
    public void tick(){
        if(memory>0)memory--;
        if(reaction>0){reaction--;age++;}
        if(memory==0){reaction=0;age=0;}
    }
}
