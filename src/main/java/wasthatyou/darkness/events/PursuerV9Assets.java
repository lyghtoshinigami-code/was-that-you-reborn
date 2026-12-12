package wasthatyou.darkness.events;

/** Required main-model resources; legacy model remains available for comparison. */
final class PursuerV9Assets {
    private PursuerV9Assets(){}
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
