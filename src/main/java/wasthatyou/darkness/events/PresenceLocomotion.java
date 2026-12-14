package wasthatyou.darkness.events;

/** Gait selection is subordinate to the active route, never a second navigator. */
final class PresenceLocomotion {
    enum Gait { IDLE, WALK, RUN, RUN_JUMP, CROUCH }
    static Gait choose(boolean moving,boolean urgent,boolean cautious,boolean safeRun,
                       int walk,int run,int hop,int sneak){
        if(!moving)return Gait.IDLE;
        if(cautious&&sneak>=3)return Gait.CROUCH;
        if(!safeRun)return Gait.WALK;
        if(urgent||run+hop>=Math.max(3,walk)){
            if(hop>=3&&hop*2>=run)return Gait.RUN_JUMP;
            return Gait.RUN;
        }
        return Gait.WALK;
    }
    /** Generic player habits: sprint on clear journeys, walk at work, crouch at ledges.
     * Learned habits influence travel, not the safety of the terrain. */
    static Gait player(boolean moving,boolean urgent,boolean working,boolean ledge,boolean clear,boolean longTrip,boolean sprintHabit,boolean pause){
        if(!moving)return Gait.IDLE;
        if(ledge)return Gait.CROUCH;
        if(working||!clear)return Gait.WALK;
        return (urgent||longTrip||sprintHabit)&&!pause?Gait.RUN:Gait.WALK;
    }
    // Same base speed for walking and sprinting: LivingEntity adds the vanilla sprint modifier.
    static double playerBaseSpeed(Gait gait){return gait==Gait.CROUCH?.03:.10;}
    static double speed(Gait gait){return switch(gait){
        case IDLE,WALK -> .25;
        case RUN,RUN_JUMP -> .32;
        case CROUCH -> .085;
    };}
}
