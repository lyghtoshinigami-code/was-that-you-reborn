package wasthatyou.fragilelight;

public final class FragileRules {
    public static final int WET_SECONDS=25, DRY_SECONDS=300, CAMPFIRE_DRY_SECONDS=40;
    // Common integer scale gives exact timing for all three rates, including mixed exposure.
    public static final int MAX_MOISTURE=600;
    private FragileRules(){}
    public static int nextStage(int stage,boolean rain){
        int s=Math.max(0,Math.min(3,stage));
        return rain?Math.min(3,s+1):Math.max(0,s-1);
    }
    public static int light(int stage){return switch(stage){case 0->10;case 1->7;case 2->4;default->0;};}
    public static int moistureProgress(int old,boolean wet,boolean heat){
        return Math.max(0,Math.min(MAX_MOISTURE,old+(wet?MAX_MOISTURE/WET_SECONDS:heat?-MAX_MOISTURE/CAMPFIRE_DRY_SECONDS:-MAX_MOISTURE/DRY_SECONDS)));
    }
    public static int moistureStage(int progress){
        if(progress>=MAX_MOISTURE)return 3;
        return progress>=408?2:progress>=192?1:0;
    }
    // A fully extinguished torch stays dark until completely dry.
    public static int torchStage(int oldStage,int progress){
        return oldStage==3&&progress>0?3:moistureStage(progress);
    }
    public static int stageMoisture(int stage){return switch(stage){case 1->192;case 2->408;case 3->600;default->0;};}
    public static int dryProgress(int old,boolean wet,boolean heat){
        return wet?0:Math.min(MAX_MOISTURE,Math.max(0,old)+(heat?MAX_MOISTURE/CAMPFIRE_DRY_SECONDS:MAX_MOISTURE/DRY_SECONDS));
    }
}
