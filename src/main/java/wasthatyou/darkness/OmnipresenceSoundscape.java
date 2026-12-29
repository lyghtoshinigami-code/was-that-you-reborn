package wasthatyou.darkness;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntUnaryOperator;

/** Pure rules for short, contextual, nonphysical ambience scenes. IDs 0–3 retain their wire meaning. */
public final class OmnipresenceSoundscape {
    private OmnipresenceSoundscape(){}
    public enum Context { FOREST, CAVE, HOUSE, OPEN }
    public enum Cue {
        CHAIN("chain",.80f,1.05f), CREAK("creak",.65f,.90f), STONE("stone",.75f,1.05f), RUSTLE("rustle",.75f,1.10f),
        CHAIN_DRAG("chain_drag",.60f,.85f), CLAW("claw",.65f,.95f), HOOF("hoof",.60f,.85f), JAW("jaw",.80f,1.10f),
        TWIG("twig",.80f,1.15f), HUMAN_STEP("human_step",.90f,1.15f), KNOCK("knock",.65f,.90f),
        DIG("dig",.75f,1.05f), TOOL("tool",.85f,1.10f), BREATH("breath",.65f,.88f),
        WHISPER("whisper",1.05f,1.25f), LOW("low",.55f,.75f), STONE_ROLL("stone_roll",.70f,.98f),
        WOOD_STEP("wood_step",.83f,1.10f), GRASS_STEP("grass_step",.82f,1.10f),
        COW("cow",.87f,1.09f), PIG("pig",.88f,1.12f), SHEEP("sheep",.88f,1.12f), CHICKEN("chicken",.90f,1.15f),
        WOLF("wolf",.87f,1.10f), FOX("fox",.87f,1.10f), HORSE("horse",.85f,1.08f), CAT("cat",.90f,1.12f), BAT("bat",.91f,1.15f),
        GRAVEL_STEP("gravel_step",.88f,1.10f), SAND_STEP("sand_step",.88f,1.10f), SNOW_STEP("snow_step",.88f,1.10f),
        BLOCK_PLACE("block_place",.94f,1.05f),
        DOOR_CLOSE("door_close",.92f,1.08f), LADDER_STEP("ladder_step",.9f,1.1f), LEAVES("leaves",.9f,1.1f),
        BLOCK_BREAK("block_break",.93f,1.08f);
        public final String key;
        public final float minPitch,maxPitch;
        Cue(String key,float minPitch,float maxPitch){this.key=key;this.minPitch=minPitch;this.maxPitch=maxPitch;}
        public boolean footstep(){return switch(this){
            case HUMAN_STEP,WOOD_STEP,GRASS_STEP,HOOF,GRAVEL_STEP,SAND_STEP,SNOW_STEP,LADDER_STEP -> true;
            default -> false;
        };}
        public boolean animal(){return switch(this){
            case COW,PIG,SHEEP,CHICKEN,WOLF,FOX,HORSE,CAT,BAT -> true;
            default -> false;
        };}
        public static Cue fromId(int id){return id>=0&&id<values().length?values()[id]:null;}
        public float pitch(float unit){return minPitch+(maxPitch-minPitch)*Math.max(0,Math.min(1,unit));}
    }
    private static Cue[] palette(Context c){
        return switch(c){
            case FOREST -> new Cue[]{Cue.RUSTLE,Cue.RUSTLE,Cue.TWIG,Cue.TWIG,Cue.GRASS_STEP,Cue.CREAK,Cue.HOOF,Cue.CHAIN,Cue.CHAIN_DRAG,Cue.JAW,Cue.BREATH,Cue.WHISPER,Cue.HUMAN_STEP,Cue.CLAW};
            case CAVE -> new Cue[]{Cue.STONE,Cue.STONE_ROLL,Cue.STONE_ROLL,Cue.CHAIN,Cue.CHAIN_DRAG,Cue.CLAW,Cue.JAW,Cue.HOOF,Cue.HUMAN_STEP,Cue.DIG,Cue.TOOL,Cue.BREATH,Cue.WHISPER,Cue.LOW};
            case HOUSE -> new Cue[]{Cue.CREAK,Cue.CREAK,Cue.WOOD_STEP,Cue.WOOD_STEP,Cue.KNOCK,Cue.KNOCK,Cue.HUMAN_STEP,Cue.TOOL,Cue.CHAIN,Cue.CLAW,Cue.JAW,Cue.BREATH,Cue.WHISPER,Cue.LOW};
            case OPEN -> new Cue[]{Cue.HOOF,Cue.HOOF,Cue.GRASS_STEP,Cue.HUMAN_STEP,Cue.RUSTLE,Cue.CHAIN,Cue.BREATH,Cue.BREATH,Cue.JAW,Cue.CHAIN_DRAG,Cue.WHISPER,Cue.LOW,Cue.STONE};
        };
    }
    private static Cue[] companions(Context context,Cue first){
        Cue step=switch(context){case HOUSE->Cue.WOOD_STEP;case FOREST,OPEN->Cue.GRASS_STEP;case CAVE->Cue.HUMAN_STEP;};
        Cue terrain=switch(context){case HOUSE->Cue.CREAK;case FOREST->Cue.TWIG;case OPEN->Cue.RUSTLE;case CAVE->Cue.STONE_ROLL;};
        return switch(first){
            case CHAIN,CHAIN_DRAG,CLAW,HOOF,JAW -> new Cue[]{Cue.CHAIN,Cue.CHAIN_DRAG,Cue.CLAW,Cue.HOOF,Cue.JAW,terrain};
            case KNOCK,WOOD_STEP,GRASS_STEP,HUMAN_STEP,DIG,TOOL -> new Cue[]{step,terrain,context==Context.HOUSE?Cue.KNOCK:Cue.HUMAN_STEP,context==Context.CAVE?Cue.TOOL:step};
            case BREATH,WHISPER,LOW -> new Cue[]{Cue.BREATH,Cue.WHISPER,Cue.LOW,terrain};
            default -> new Cue[]{terrain,step,context==Context.CAVE?Cue.STONE:Cue.RUSTLE};
        };
    }
    private static Cue pick(Cue[] choices,Cue last,IntUnaryOperator rng){
        var valid=new ArrayList<Cue>();
        for(Cue c:choices)if(c!=last)valid.add(c);
        if(valid.isEmpty())return choices[rng.applyAsInt(choices.length)];
        return valid.get(rng.applyAsInt(valid.size()));
    }
    public static Cue defaultStep(Context context){
        return switch(context){case HOUSE->Cue.WOOD_STEP;case FOREST,OPEN->Cue.GRASS_STEP;case CAVE->Cue.HUMAN_STEP;};
    }
    private static Cue[] animals(Context context){
        return switch(context){
            case FOREST -> new Cue[]{Cue.WOLF,Cue.FOX,Cue.CHICKEN,Cue.SHEEP};
            case CAVE -> new Cue[]{Cue.BAT};
            case HOUSE -> new Cue[]{Cue.CAT,Cue.WOLF,Cue.CHICKEN};
            case OPEN -> new Cue[]{Cue.COW,Cue.PIG,Cue.SHEEP,Cue.CHICKEN,Cue.HORSE};
        };
    }
    public static List<Cue> plan(Context context,Cue last,IntUnaryOperator rng){
        return plan(context,last,defaultStep(context),rng);
    }
    public static List<Cue> plan(Context context,Cue last,Cue step,IntUnaryOperator rng){
        if(step==null||!step.footstep())step=defaultStep(context);
        int type=rng.applyAsInt(100);
        // Deliberate repetition within a footstep trail is a walking cadence, not a random sound loop.
        if(type<24&&step!=last){
            int length=3+rng.applyAsInt(4);
            return java.util.Collections.nCopies(length,step);
        }
        if(type>=24&&type<40){
            Cue[] choices=animals(context);
            var available=new ArrayList<Cue>();
            for(Cue a:choices)if(a!=last)available.add(a);
            if(!available.isEmpty()){
                Cue animal=available.get(rng.applyAsInt(available.size()));
                if(rng.applyAsInt(100)<56)return List.of(animal);
                // An ordinary animal noise can be followed by footsteps or a rustle; no fake entity.
                Cue detail=animal==Cue.BAT||animal==Cue.CHICKEN?Cue.RUSTLE:animal==Cue.HORSE?Cue.HOOF:step;
                return List.of(animal,detail);
            }
        }
        Cue first=pick(palette(context),last,rng);
        int roll=rng.applyAsInt(100),length=roll<73?1:roll<93?2:3;
        var plan=new ArrayList<Cue>();plan.add(first);
        for(int i=1;i<length;i++)plan.add(pick(companions(context,first),plan.getLast(),rng));
        return List.copyOf(plan);
    }
    /** DREAD: everyday sounds dominate. No identifying creature cue, music or footstep chain. */
    public static Cue uncertainCue(Context context,Cue last,Cue earlier,Cue step,IntUnaryOperator rng){
        return uncertainCue(context,last,earlier,step,c->1,12,rng);
    }
    public static Cue uncertainCue(Context context,Cue last,Cue earlier,Cue step,java.util.function.ToIntFunction<Cue> weight,int rareChance,IntUnaryOperator rng){
        if(step==null||!step.footstep()||step==Cue.HOOF)step=defaultStep(context);
        Cue[] ordinary=switch(context){
            case HOUSE -> new Cue[]{step,step,Cue.CREAK,Cue.KNOCK,Cue.BLOCK_PLACE,Cue.TOOL,Cue.CAT};
            case CAVE -> new Cue[]{step,step,Cue.DIG,Cue.TOOL,Cue.STONE_ROLL,Cue.BLOCK_PLACE,Cue.BAT};
            case FOREST -> new Cue[]{step,step,Cue.TWIG,Cue.RUSTLE,Cue.CREAK,Cue.FOX,Cue.WOLF};
            case OPEN -> new Cue[]{step,step,Cue.RUSTLE,Cue.TWIG,Cue.STONE,Cue.COW,Cue.SHEEP};
        };
        var choices=new ArrayList<Cue>();
        if(rng.applyAsInt(100)<rareChance){
            for(Cue c:new Cue[]{Cue.BREATH,Cue.WHISPER,Cue.CHAIN})if(c!=last&&c!=earlier)choices.add(c);
        }
        if(choices.isEmpty())for(Cue c:ordinary)if(c!=last&&c!=earlier)choices.add(c);
        int total=0;for(Cue c:choices)total+=Math.max(1,Math.min(1000,weight.applyAsInt(c)));
        int roll=rng.applyAsInt(total);for(Cue c:choices){roll-=Math.max(1,Math.min(1000,weight.applyAsInt(c)));if(roll<0)return c;}
        return choices.getLast();
    }
    public static int stepGap(IntUnaryOperator rng){return 9+rng.applyAsInt(6);} // 0.45–0.70 s
    /** Bright places keep more silence. Rare long pauses prevent a predictable rhythm. */
    public static int delay(boolean dim,IntUnaryOperator rng){
        if(rng.applyAsInt(100)<30)return 2400+rng.applyAsInt(3601); // 120–300 s
        return dim?700+rng.applyAsInt(1101):1200+rng.applyAsInt(1201); // 35–90 / 60–120 s
    }
    public static int sequenceGap(IntUnaryOperator rng){return 14+rng.applyAsInt(21);} // 0.7–1.7 s
}
