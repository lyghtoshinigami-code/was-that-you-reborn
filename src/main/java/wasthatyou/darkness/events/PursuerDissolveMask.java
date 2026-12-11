package wasthatyou.darkness.events;

/** Stable texture-space erosion. Pixels never reappear during dissolution. */
public final class PursuerDissolveMask {
    public static final int STAGES=16;
    private PursuerDissolveMask(){}
    public static int stage(int age){
        int elapsed=Math.max(0,Math.min(PursuerPresentation.DISSOLVE_TICKS,age-PursuerPresentation.RECOIL_TICKS));
        return (elapsed*STAGES+PursuerPresentation.DISSOLVE_TICKS-1)/PursuerPresentation.DISSOLVE_TICKS;
    }
    private static int hash(int x,int y){
        int h=x*0x1f123bb5 ^ y*0x5f356495;
        h^=h>>>16;h*=0x7feb352d;h^=h>>>15;h*=0x846ca68b;h^=h>>>16;
        return h&255;
    }
    public static boolean remains(int x,int y,int stage){
        if(stage<=0)return true;
        if(stage>=STAGES)return false;
        // Correlated clusters with ragged pixel edges, not flickering random opacity.
        int coarse=hash(x/4,y/4),fine=hash(x,y);
        int rank=(coarse*3+fine)/4;
        return rank>=stage*256/STAGES;
    }
}
