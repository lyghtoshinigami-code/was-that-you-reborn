package wasthatyou.lab;

import com.mojang.blaze3d.audio.SoundBuffer;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.util.Optional;
import net.fabricmc.api.EnvType;
import net.fabricmc.loader.impl.launch.knot.Knot;
import net.minecraft.client.sounds.SoundBufferLibrary;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceProvider;

/** Development-only integration check. Load the real client class through Fabric's transformer. */
public final class ContactAudioLab {
    public static void main(String[] args) throws Exception {
        var loader=new Knot(EnvType.CLIENT).init(args);
        Class.forName("wasthatyou.lab.ContactAudioLab$Check",true,loader).getMethod("run").invoke(null);
    }

    public static final class Check implements ResourceProvider {
        @Override public Optional<Resource> getResource(ResourceLocation id){return Optional.empty();}
        @Override public InputStream open(ResourceLocation id) throws IOException {
            // The control uses the same bytes but an unrelated namespace.
            var stream=getClass().getResourceAsStream("/assets/was-that-you/"+id.getPath());
            if(stream==null)throw new IOException(id.toString());
            return stream;
        }
        public static void run() throws Exception {
            var library=new SoundBufferLibrary(new Check());
            // The named development field contains PCM until the first OpenAL upload.
            var field=SoundBuffer.class.getDeclaredField("data");
            field.setAccessible(true);
            for(String bank:new String[]{"jaw","stone_step_v4"})for(int i=1;i<=4;i++){
                String path="sounds/darkness/pursuer/v10/pursuer_"+bank+"_0"+i+".ogg";
                var id=ResourceLocation.fromNamespaceAndPath("was-that-you",path);
                var control=ResourceLocation.fromNamespaceAndPath("control",path);
                var buffer=library.getCompleteBuffer(id).join();
                var original=(ByteBuffer)field.get(library.getCompleteBuffer(control).join());
                var aligned=(ByteBuffer)field.get(buffer);
                if(aligned.position()<=original.position()||aligned.limit()!=original.limit()
                        ||!original.duplicate().position(aligned.position()).equals(aligned))
                    throw new AssertionError("Unexpected PCM view for "+id);
                if(library.getCompleteBuffer(id).join()!=buffer)throw new AssertionError("Cache miss "+id);
                library.clear();
                if(library.getCompleteBuffer(id).join()==buffer)throw new AssertionError("Stale buffer "+id);
            }
            library.clear();
            System.out.println("WTY_AUDIO 8/8 aligned, control bytes unchanged, reuse and invalidation passed");
        }
    }
}
