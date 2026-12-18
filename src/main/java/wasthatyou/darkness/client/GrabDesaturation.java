package wasthatyou.darkness.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.resources.ResourceLocation;

final class GrabDesaturation {
    private static PostChain filter;
    private static int width,height;
    private static boolean unavailable;
    static void apply(){
        if(unavailable)return;
        var mc=Minecraft.getInstance();
        var target=mc.getMainRenderTarget();
        try{
            if(filter==null)filter=new PostChain(mc.getTextureManager(),mc.getResourceManager(),target,
                ResourceLocation.fromNamespaceAndPath("was-that-you","shaders/post/grab.json"));
            if(width!=target.width||height!=target.height){
                width=target.width;height=target.height;filter.resize(width,height);
            }
            filter.process(0);
        }catch(Exception ex){
            unavailable=true;
            if(filter!=null)filter.close();
            filter=null;System.err.println("[WTY] Grab desaturation unavailable: "+ex);
        }finally{target.bindWrite(true);}
    }
}
