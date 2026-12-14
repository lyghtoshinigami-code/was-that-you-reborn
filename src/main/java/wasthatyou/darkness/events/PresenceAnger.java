package wasthatyou.darkness.events;

import java.util.UUID;

/** Short-lived, target-specific provocation; proximity alone never triggers retaliation. */
final class PresenceAnger {
    private UUID attacker,blocker;
    private int hits,blocks,lastHit=-1000,lastBlock=-1000;
    private int responseUntil,blockResponseUntil,blockedCooldown;
    void damaged(UUID who,int tick){
        hits=who.equals(attacker)&&tick-lastHit<=160?Math.min(8,hits+1):1;
        attacker=who;lastHit=tick;
        if(hits>=3)responseUntil=tick+120;
        else responseUntil=0;
    }
    void blocked(UUID who,int tick){
        blocks=who.equals(blocker)&&tick-lastBlock<=400?Math.min(8,blocks+1):1;
        blocker=who;lastBlock=tick;
        if(blocks>=3&&tick>=blockedCooldown)blockResponseUntil=tick+60;
        else blockResponseUntil=0;
    }
    UUID target(int tick){
        if(tick<responseUntil)return attacker;
        if(tick<blockResponseUntil)return blocker;
        return null;
    }
    boolean isAttacker(UUID who,int tick){return who.equals(attacker)&&tick<responseUntil;}
    double level(int tick){
        double hurt=hits==0?0:Math.max(0,hits*.27-(tick-lastHit)*.002);
        double obstruction=blocks==0?0:Math.max(0,blocks*.23-(tick-lastBlock)*.002);
        return Math.min(1,Math.max(hurt,obstruction));
    }
    void resolveBlock(int tick){blockResponseUntil=0;blocks=0;blockedCooldown=tick+160;}
    void resolveAttack(){responseUntil=0;hits=0;}
}
