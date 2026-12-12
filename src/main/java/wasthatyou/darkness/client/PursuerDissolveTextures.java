package wasthatyou.darkness.client;

import com.mojang.blaze3d.platform.NativeImage;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.HashSet;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManager;
import wasthatyou.darkness.events.PursuerDissolveMask;

/** Client-only, cached alpha-cutout erosion of the installed original texture.
 * No shaders, additional asset download, or geometry/scale changes. */
final class PursuerDissolveTextures {
    private record Key(ResourceLocation base,int stage){}
    private static final Map<Key,ResourceLocation> CACHE=new HashMap<>();
    private static final Set<ResourceLocation> FAILED=new HashSet<>();
    private PursuerDissolveTextures(){}
    static void initialize(){
        ResourceManagerHelper.get(PackType.CLIENT_RESOURCES).registerReloadListener(new SimpleSynchronousResourceReloadListener(){
            @Override public ResourceLocation getFabricId(){
                return ResourceLocation.fromNamespaceAndPath("was-that-you","pursuer_dissolve");
            }
            @Override public void onResourceManagerReload(ResourceManager manager){
                var tm=Minecraft.getInstance().getTextureManager();
                for(var id:CACHE.values())tm.release(id);
                CACHE.clear();FAILED.clear();
            }
        });
    }
    static ResourceLocation texture(ResourceLocation base,int age){
        int stage=PursuerDissolveMask.stage(age);
        if(stage==0||FAILED.contains(base))return base;
        var key=new Key(base,stage);
        var existing=CACHE.get(key);
        if(existing!=null)return existing;
        var mc=Minecraft.getInstance();
        try(var input=mc.getResourceManager().getResourceOrThrow(base).open();
            var source=NativeImage.read(input)){
            NativeImage result=new NativeImage(source.getWidth(),source.getHeight(),false);
            boolean transferred=false;
            try{
                for(int y=0;y<source.getHeight();y++)for(int x=0;x<source.getWidth();x++){
                    int rgba=source.getPixelRGBA(x,y);
                    result.setPixelRGBA(x,y,PursuerDissolveMask.remains(x,y,stage)?rgba:rgba&0x00ffffff);
                }
                var id=ResourceLocation.fromNamespaceAndPath("was-that-you","dynamic/"+(base.getPath().contains("pursuer_v9")?"pursuer_v9":"pursuer")+"_dissolve_"+stage);
                var texture=new DynamicTexture(result);
                transferred=true;
                try{mc.getTextureManager().register(id,texture);}
                catch(RuntimeException ex){texture.close();throw ex;}
                CACHE.put(key,id);return id;
            }finally{if(!transferred)result.close();}
        }catch(IOException|RuntimeException ex){
            FAILED.add(base);
            System.err.println("[WTY PURSUER] Could not create dissolve texture: "+ex.getMessage());
            return base;
        }
    }
}
