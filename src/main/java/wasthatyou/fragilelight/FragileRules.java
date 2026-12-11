package wasthatyou.fragilelight;

public final class FragileRules {
    public static final int STAGE_SECONDS=15;
    public static final int DRY_SECONDS=60;
    private FragileRules(){}
    public static int nextStage(int stage,boolean rain){
        int s=Math.max(0,Math.min(3,stage));
        return rain?Math.min(3,s+1):s==3?3:Math.max(0,s-1);
    }
    public static int light(int stage){return switch(stage){case 0->14;case 1->9;case 2->4;default->0;};}
    public static int dryProgress(int old,boolean wet,boolean heat){
        return wet?0:Math.min(DRY_SECONDS,Math.max(0,old)+(heat?6:1));
    }
}
