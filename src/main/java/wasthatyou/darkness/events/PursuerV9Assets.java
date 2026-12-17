package wasthatyou.darkness.events;

/** Required main-model resources; legacy model remains available for comparison. */
final class PursuerV9Assets {
    private PursuerV9Assets(){}
    private static final boolean V10_ANIMATIONS=PursuerV9Assets.class.getResource("/assets/was-that-you/pursuer/v10_animation.marker")!=null;
    static boolean v10Animations(){return V10_ANIMATIONS;}
    private static final boolean TRAVERSAL=V10_ANIMATIONS&&PursuerV9Assets.class.getResource("/assets/was-that-you/pursuer/v10_traversal.marker")!=null;
    static boolean traversalAnimations(){return TRAVERSAL;}
    private static final boolean FULL=TRAVERSAL&&PursuerV9Assets.class.getResource("/assets/was-that-you/pursuer/v10_full.marker")!=null;
    static boolean fullAnimations(){return FULL;}
    static boolean available(){
        for(String path:new String[]{
            "geo/entity/pursuer_v9.geo.json",
            "animations/entity/pursuer_v9.animation.json",
            "textures/entity/pursuer_v9.png",
            "textures/entity/pursuer_v9_emissive.png",
            "pursuer/v9_7_swipe.marker"
        })if(PursuerV9Assets.class.getResource("/assets/was-that-you/"+path)==null)return false;
        return true;
    }
}
