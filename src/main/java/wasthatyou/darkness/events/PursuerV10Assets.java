package wasthatyou.darkness.events;

/** Optional third comparison model; never replaces the production V9. */
final class PursuerV10Assets {
    private PursuerV10Assets(){}
    static boolean available(){
        for(String path:new String[]{
            "geo/entity/pursuer_v10.geo.json",
            "animations/entity/pursuer_v10.animation.json",
            "textures/entity/pursuer_v10.png",
            "textures/entity/pursuer_v10_emissive.png",
            "pursuer/v10_titan.marker"
        })if(PursuerV10Assets.class.getResource("/assets/was-that-you/"+path)==null)return false;
        return true;
    }
}
