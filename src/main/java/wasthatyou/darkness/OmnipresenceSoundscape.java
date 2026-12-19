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
        WOOD_STEP("wood_step",.83f,1.10f), GRASS_STEP("grass_step",.82f,1.10f);
        public final String key;
        public final float minPitch,maxPitch;
        Cue(String key,float minPitch,float maxPitch){this.key=key;this.minPitch=minPitch;this.maxPitch=maxPitch;}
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
    public static List<Cue> plan(Context context,Cue last,IntUnaryOperator rng){
        Cue first=pick(palette(context),last,rng);
        int roll=rng.applyAsInt(100),length=roll<73?1:roll<93?2:3;
        var plan=new ArrayList<Cue>();plan.add(first);
        for(int i=1;i<length;i++)plan.add(pick(companions(context,first),plan.getLast(),rng));
        return List.copyOf(plan);
    }
    /** Bright places keep more silence. Rare long pauses prevent a predictable rhythm. */
    public static int delay(boolean dim,IntUnaryOperator rng){
        if(rng.applyAsInt(100)<18)return 1200+rng.applyAsInt(1201); // 60–120 s
        return dim?200+rng.applyAsInt(301):400+rng.applyAsInt(601); // 10–25 / 20–50 s
    }
    public static int sequenceGap(IntUnaryOperator rng){return 14+rng.applyAsInt(21);} // 0.7–1.7 s
}
