package wasthatyou.darkness.events;

/** Gameplay acoustic estimates, independent of entity type, vision and microphone contents. */
public final class DeadSilenceHearing {
    public static final int MEMORY_TICKS=120,SEARCH_TICKS=65,STRIKE_FRESH_TICKS=50;
    public static boolean freshForStrike(int age){return age>=0&&age<=STRIKE_FRESH_TICKS;}
    public static boolean checkContact(int age,int cooldown,double sampleDistanceSquared){
        return cooldown==0&&freshForStrike(age)&&sampleDistanceSquared>=0&&sampleDistanceSquared<=36;
    }
    private DeadSilenceHearing(){}
    public static double range(int score){
        return score<25?0:Math.min(50,8+0.42*Math.min(100,score));
    }
    public static double priority(int score,double distance){
        if(!Double.isFinite(distance)||distance<0||distance>range(score)||score<25)return 0;
        return score/(1+distance/16);
    }
    public static boolean switchSource(double previous,int age,double next){
        return next>0&&(age>=MEMORY_TICKS||next>=Math.max(0,previous-age*0.65)+5);
    }
    public static int voiceScore(PursuerVoiceVolume.Band band){
        if(band==null)return 0;
        return switch(band){case SILENCE->0;case WHISPER->25;case QUIET->50;case NORMAL->75;case SHOUT->100;};
    }
    public static int gameScore(String event,boolean sprinting){
        return switch(event){
            case "step" -> sprinting?70:35;
            case "flap","swim" -> 55;
            case "hit_ground","explode" -> 90;
            case "block_place","block_destroy","projectile_shoot","projectile_land" -> 80;
            case "entity_damage","entity_die","entity_action","splash","teleport" -> 75;
            case "block_open","block_close","container_open","container_close","eat","drink","equip","shear","instrument_play","note_block_play" -> 55;
            default -> 0;
        };
    }
    public static int emittedSoundScore(float volume){
        if(!Float.isFinite(volume)||volume<=0)return 0;
        return Math.min(100,Math.round(volume*70));
    }
}
