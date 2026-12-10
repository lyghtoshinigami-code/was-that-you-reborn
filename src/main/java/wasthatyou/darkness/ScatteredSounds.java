package wasthatyou.darkness;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/** Seeded bounded nonverbal ambience, not physical mobs or captured speech. */
public final class ScatteredSounds {
    private ScatteredSounds() {}
    public static final int PRESENCE_TICK = TerrorCues.HUSH_TICK-50;
    public enum Kind {
        FOOTSTEP("footstep"), WOOD("wood"), CHAIN("chain"), STONE("stone"),
        CAVE("cave"), CREAK("creak"), CLICK("click"), RUSTLE("rustle"),
        HOLLOW("hollow"), SCRAPE("scrape"), DISTANT("distant"), CRACK("crack"),
        HEAVY_STEP("heavy_step"), BREATH("breath"), GROWL("growl"), PRESENCE("presence");
        public boolean foreground(){
            return this==HEAVY_STEP || this==BREATH || this==GROWL || this==PRESENCE;
        }
        public final String id;
        Kind(String id){this.id=id;}
    }
    public record Cue(int tick,Kind kind,double angle,double distance,double height,float pitch,float volume){}
    public static List<Cue> plan(long seed){
        Random r=new Random(seed);
        var bag=new ArrayList<>(List.of(Kind.values()));
        bag.remove(Kind.PRESENCE);
        Collections.shuffle(bag,r);
        // Guarantee the three new textures even in the shortest schedule.
        for(Kind kind:List.of(Kind.HEAVY_STEP,Kind.BREATH,Kind.GROWL))bag.remove(kind);
        bag.add(1+r.nextInt(2),Kind.HEAVY_STEP);
        bag.add(4+r.nextInt(2),Kind.BREATH);
        bag.add(7+r.nextInt(2),Kind.GROWL);
        int index=0;
        Kind last=null;
        int tick=45+r.nextInt(36);
        var result=new ArrayList<Cue>();
        while(tick<=PRESENCE_TICK-34){
            if(index==bag.size()){
                Collections.shuffle(bag,r);
                if(bag.getFirst()==last)Collections.swap(bag,0,1);
                index=0;
            }
            Kind kind=bag.get(index++);
            double progress=tick/(double)DarknessRules.FATAL_TICKS;
            double distance=2.5+r.nextDouble()*3.5;
            float pitch=(float)(0.68+r.nextDouble()*0.35);
            float volume=(float)(0.23+0.13*progress+r.nextDouble()*0.05);
            double height=r.nextDouble()*2-1;
            if(kind==Kind.HEAVY_STEP){
                pitch=0.68f+r.nextFloat()*0.12f;
                height=-1.4;
                distance=2.0+r.nextDouble()*1.5;
                volume=(float)(0.46+0.10*progress);
            }else if(kind==Kind.BREATH || kind==Kind.GROWL){
                distance=1.4+r.nextDouble()*1.0;
                volume=(float)(0.43+0.12*progress);
                pitch=0.75f+r.nextFloat()*0.15f;
                height=-0.3+r.nextDouble()*0.6;
            }
            result.add(new Cue(tick,kind,r.nextDouble()*Math.PI*2,distance,height,pitch,volume));
            last=kind;
            tick+=Math.max(34,(int)(57-13*progress)+r.nextInt(13)-6);
        }
        // One unmistakable nearby presence, before the existing final hush.
        result.add(new Cue(PRESENCE_TICK,Kind.PRESENCE,r.nextDouble()*Math.PI*2,
                1.4+r.nextDouble()*0.5,0,0.80f,0.57f));
        return List.copyOf(result);
    }
}
