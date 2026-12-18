package wasthatyou.darkness.events;

/** The V10 occupies two horizontal cells and five vertical cells.
 * Sub-centimeter clearance avoids an extra voxel when the native evaluator
 * converts an exact integer bounding-box extent into floor(extent + 1).
 */
public final class PursuerNavigationSize {
    public static final float WIDTH=1.99f,HEIGHT=4.99f;
    public static final double NODE_TOLERANCE=0.42;
    private PursuerNavigationSize(){}
    public static int cells(double extent){return (int)Math.floor(extent+1);}
    public static double nodeOffset(double width){return cells(width)*0.5;}
    public static boolean arrived(double dx,double dy,double dz){
        return Math.abs(dx)<=NODE_TOLERANCE&&Math.abs(dz)<=NODE_TOLERANCE&&Math.abs(dy)<=0.55;
    }
}
