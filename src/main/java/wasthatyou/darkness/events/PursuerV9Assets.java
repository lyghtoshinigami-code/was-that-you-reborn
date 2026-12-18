package wasthatyou.darkness.events;

import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Set;

/** Verify the animation library itself, not only the local installation stamps. */
final class PursuerV9Assets {
    private PursuerV9Assets(){}
    private static final String PREFIX="/assets/was-that-you/";
    private static final boolean V10_STAMP=exists("pursuer/v10_animation.marker");
    private static final Set<String> CLIPS=readClips();
    private static final int AUTHORED_COUNT=authoredCount();
    private static final boolean FULL=AUTHORED_COUNT==PursuerAnimationCatalog.COUNT;
    private static final boolean TRAVERSAL=hasTraversal();
    static {
        System.out.println("[WTY PURSUER ASSETS] "+status());
        if(V10_STAMP&&!FULL)System.err.println("[WTY PURSUER ASSETS] V10 full pack incomplete: run clean wtyUpdatePursuerAnimations before launching.");
    }
    private static boolean exists(String path){return PursuerV9Assets.class.getResource(PREFIX+path)!=null;}
    private static Set<String> readClips(){
        try(var in=PursuerV9Assets.class.getResourceAsStream(PREFIX+"animations/entity/pursuer_v9.animation.json")){
            if(in==null)return Set.of();
            var library=JsonParser.parseReader(new InputStreamReader(in,StandardCharsets.UTF_8)).getAsJsonObject().getAsJsonObject("animations");
            if(library==null)return Set.of();
            Set<String> result=new HashSet<>();
            for(var entry:library.entrySet()){
                if(!entry.getValue().isJsonObject())continue;
                var clip=entry.getValue().getAsJsonObject();
                if(clip.has("bones")&&clip.get("bones").isJsonObject()&&!clip.getAsJsonObject("bones").entrySet().isEmpty())
                    result.add(entry.getKey());
            }
            return Set.copyOf(result);
        }catch(Exception ex){
            System.err.println("[WTY PURSUER ASSETS] Cannot read installed animation library: "+ex.getMessage());
            return Set.of();
        }
    }
    private static int authoredCount(){
        int count=0;
        for(int id=1;id<=PursuerAnimationCatalog.COUNT;id++)if(CLIPS.contains("animation.pursuer."+PursuerAnimationCatalog.name(id)))count++;
        return count;
    }
    private static boolean hasTraversal(){
        for(int id=1;id<=9;id++)if(!CLIPS.contains("animation.pursuer."+PursuerAnimationCatalog.name(id)))return false;
        return true;
    }
    static boolean v10Animations(){return FULL||V10_STAMP;}
    static boolean traversalAnimations(){return v10Animations()&&TRAVERSAL;}
    static boolean fullAnimations(){return FULL;}
    static String status(){return "V10="+v10Animations()+" full="+FULL+" clips="+AUTHORED_COUNT+"/"+PursuerAnimationCatalog.COUNT+" traversal="+traversalAnimations();}
    static boolean available(){
        for(String path:new String[]{
            "geo/entity/pursuer_v9.geo.json",
            "animations/entity/pursuer_v9.animation.json",
            "textures/entity/pursuer_v9.png",
            "textures/entity/pursuer_v9_emissive.png",
            "pursuer/v9_7_swipe.marker"
        })if(!exists(path))return false;
        return true;
    }
}
