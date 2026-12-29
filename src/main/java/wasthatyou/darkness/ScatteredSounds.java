package wasthatyou.darkness;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/** Frequent, bounded fictional creature ambience. */
public final class ScatteredSounds {
    private ScatteredSounds() {}
    public static final int PRESENCE_TICK=TerrorCues.HUSH_TICK-50;
    public enum Kind {
        FOOTSTEP("footstep"), WOOD("wood"), CHAIN("chain"), STONE("stone"),
        CAVE("cave"), CREAK("creak"), CLICK("click"), RUSTLE("rustle"),
        HOLLOW("hollow"), SCRAPE("scrape"), DISTANT("distant"), CRACK("crack"),
        HEAVY_STEP("heavy_step"), BREATH("breath"), GROWL("growl"), PRESENCE("presence");
        public boolean foreground(){return this==HEAVY_STEP || this==BREATH || this==GROWL || this==PRESENCE;}
        public final String id;
        Kind(String id){this.id=id;}
    }
    public record Cue(int tick,Kind kind,double angle,double distance,double height,float pitch,float volume){}
    private static final List<Kind> CORE=List.of(Kind.HEAVY_STEP,Kind.BREATH,Kind.HEAVY_STEP,Kind.BREATH,Kind.GROWL);
    public static List<Cue> plan(long seed){
        Random r=new Random(seed);
        var bag=new ArrayList<>(List.of(Kind.values()));
        bag.removeIf(Kind::foreground);
        Collections.shuffle(bag,r);
        int detail=0, index=0, tick=26+r.nextInt(15);
        double walkingAngle=r.nextDouble()*Math.PI*2;
        var result=new ArrayList<Cue>();
        Kind last=null;
        while(tick<=PRESENCE_TICK-24){
            int slot=index++%7;
            Kind kind;
            if(slot==2 || slot==6){
                if(detail==bag.size()){Collections.shuffle(bag,r);detail=0;}
                kind=bag.get(detail++);
            }else kind=CORE.get(slot<2?slot:slot-1);
            // Keep footsteps and breaths recurring, but do not repeat adjacent sounds.
            if(kind==last)kind=Kind.GROWL;
            double progress=tick/(double)DarknessRules.FATAL_TICKS;
            double distance=0.9+r.nextDouble()*2.1;
            float pitch=(float)(0.70+r.nextDouble()*0.31);
            float volume=(float)(0.28+0.08*progress+r.nextDouble()*0.04);
            double height=r.nextDouble()*2-1;
            double angle=r.nextDouble()*Math.PI*2;
            if(kind==Kind.HEAVY_STEP){
                pitch=0.68f+r.nextFloat()*0.12f; height=-1.4;
                distance=0.65+r.nextDouble()*0.35;volume=(float)(0.48+0.07*progress);
                walkingAngle+=(r.nextDouble()-0.5)*0.7;angle=walkingAngle;
            }else if(kind==Kind.BREATH || kind==Kind.GROWL){
                distance=kind==Kind.BREATH?0.25+r.nextDouble()*0.25:0.40+r.nextDouble()*0.40;
                volume=(float)(0.46+0.07*progress);pitch=0.75f+r.nextFloat()*0.15f;
                height=-0.12+r.nextDouble()*0.24;
            }
            result.add(new Cue(tick,kind,angle,distance,height,pitch,volume));
            last=kind;
            tick+=Math.max(17,(int)(25-4*progress)+r.nextInt(7)-3);
        }
        result.add(new Cue(PRESENCE_TICK,Kind.PRESENCE,r.nextDouble()*Math.PI*2,
                0.18+r.nextDouble()*0.12,0,0.80f,0.57f));
        return List.copyOf(result);
    }
    /** Default psychological soundscape: a dark visit can be completely uneventful.
     * At most two unidentifiable environmental sounds, never a countdown or creature motif. */
    public static List<Cue> naturalPlan(long seed){
        Random r=new Random(seed);int roll=r.nextInt(100);
        if(roll<45)return List.of();
        int count=roll<85?1:2;
        var palette=new ArrayList<>(List.of(Kind.STONE,Kind.CAVE,Kind.CREAK,Kind.CLICK,Kind.RUSTLE,Kind.HOLLOW,Kind.SCRAPE,Kind.DISTANT,Kind.CRACK));
        Collections.shuffle(palette,r);
        var out=new ArrayList<Cue>();int tick=145+r.nextInt(145);
        for(int i=0;i<count&&tick<TerrorCues.HUSH_TICK-40;i++){
            out.add(new Cue(tick,palette.get(i),r.nextDouble()*Math.PI*2,3.5+r.nextDouble()*4.5,
                -.5+r.nextDouble(),.85f+r.nextFloat()*.23f,.13f+r.nextFloat()*.11f));
            tick+=110+r.nextInt(95);
        }
        return List.copyOf(out);
    }
    public static boolean chainPair(Cue cue){return cue.kind()==Kind.HEAVY_STEP;}
    public static float chainVolume(Cue cue){return cue.volume()*0.50f;}
}
