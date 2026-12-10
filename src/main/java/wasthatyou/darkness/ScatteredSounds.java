package wasthatyou.darkness;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/** Seeded, bounded shuffled ambience. No captured voices or actual mob actions. */
public final class ScatteredSounds {
    private ScatteredSounds() {}
    public enum Kind {
        FOOTSTEP("footstep"), WOOD("wood"), CHAIN("chain"), STONE("stone"),
        CAVE("cave"), CREAK("creak"), CLICK("click"), RUSTLE("rustle"),
        HOLLOW("hollow"), SCRAPE("scrape"), DISTANT("distant"), CRACK("crack");
        public final String id;
        Kind(String id){this.id=id;}
    }
    public record Cue(int tick,Kind kind,double angle,double distance,double height,float pitch,float volume){}
    public static List<Cue> plan(long seed){
        Random r=new Random(seed);
        var bag=new ArrayList<>(List.of(Kind.values()));
        Collections.shuffle(bag,r);
        int index=0;
        Kind last=null;
        int tick=45+r.nextInt(36);
        var result=new ArrayList<Cue>();
        while(tick<TerrorCues.HUSH_TICK-22){
            if(index==bag.size()){
                Collections.shuffle(bag,r);
                if(bag.getFirst()==last)Collections.swap(bag,0,1);
                index=0;
            }
            Kind kind=bag.get(index++);
            double progress=tick/(double)DarknessRules.FATAL_TICKS;
            double distance=3.0+r.nextDouble()*5.0;
            float pitch=(float)(0.68+r.nextDouble()*0.35);
            float volume=(float)(0.12+0.13*progress+r.nextDouble()*0.04);
            result.add(new Cue(tick,kind,r.nextDouble()*Math.PI*2,distance,r.nextDouble()*2-1,pitch,volume));
            last=kind;
            // Retain space between details, with modestly denser late sequences.
            tick+=Math.max(34, (int)(57-13*progress)+r.nextInt(13)-6);
        }
        return List.copyOf(result);
    }
}
