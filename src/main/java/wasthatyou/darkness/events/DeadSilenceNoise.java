package wasthatyou.darkness.events;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.Set;

/** Server-thread-only short-lived HUD state. Never records audio or persists player activity. */
final class DeadSilenceNoise {
    private record Peak(int value,long tick){}
    private static final Map<UUID,Peak> GAME=new HashMap<>(),VOICE=new HashMap<>();
    private DeadSilenceNoise(){}
    private static int value(Peak p,long now){
        if(p==null)return 0;
        long age=Math.max(0,now-p.tick());
        return Math.max(0,p.value()-(int)Math.min(100,Math.max(0,age-5)*5));
    }
    private static void pulse(Map<UUID,Peak> map,UUID id,int score,long tick){
        int n=Math.max(0,Math.min(100,score));
        if(n>=value(map.get(id),tick)&&n>0)map.put(id,new Peak(n,tick));
    }
    static void game(UUID id,int score,long tick){pulse(GAME,id,score,tick);}
    static void voice(UUID id,PursuerVoiceVolume.Band band,long tick){
        if(band==null)return;
        int score=switch(band){case SILENCE->0;case WHISPER->25;case QUIET->50;case NORMAL->75;case SHOUT->100;};
        pulse(VOICE,id,score,tick);
    }
    static int game(UUID id,long tick){return value(GAME.get(id),tick);}
    static int voice(UUID id,long tick){return value(VOICE.get(id),tick);}
    static void retain(Set<UUID> ids){GAME.keySet().retainAll(ids);VOICE.keySet().retainAll(ids);}
    static void clear(){GAME.clear();VOICE.clear();}
    static void forgetVoice(UUID id){VOICE.remove(id);}
}
