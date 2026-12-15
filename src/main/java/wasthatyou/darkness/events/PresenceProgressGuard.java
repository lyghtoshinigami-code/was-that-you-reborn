package wasthatyou.darkness.events;

/** Game-tick progress clock. Task/target changes alone cannot hide a loop. */
final class PresenceProgressGuard {
    enum Decision { WAIT, RECOVER }
    private int lastProgress,age,moveSince=-1;
    void reset(int now){lastProgress=age=now;moveSince=-1;}
    Decision sample(int now,boolean progress,boolean moving,boolean slowWork){
        age=now;
        if(progress){lastProgress=now;moveSince=-1;return Decision.WAIT;}
        if(moving){if(moveSince<0)moveSince=now;}
        else moveSince=-1;
        if(moveSince>=0&&now-moveSince>=90)return Decision.RECOVER;
        // Give furnace work and asynchronous navigation a longer, but bounded, budget.
        return now-lastProgress>=(slowWork?600:240)?Decision.RECOVER:Decision.WAIT;
    }
    int idleTicks(){return Math.max(0,age-lastProgress);}
}
