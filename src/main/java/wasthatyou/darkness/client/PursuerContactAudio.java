package wasthatyou.darkness.client;

import com.mojang.blaze3d.audio.SoundBuffer;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.regex.Pattern;
import javax.sound.sampled.AudioFormat;
import net.minecraft.Util;
import net.minecraft.client.sounds.JOrbisAudioStream;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceProvider;

/** Align only the static contact sounds when Minecraft decodes them for the first time. */
public final class PursuerContactAudio {
    private static final Pattern BANK=Pattern.compile(
            "sounds/darkness/pursuer/v10/pursuer_(jaw|stone_step_v4)_0[1-4]\\.ogg");
    private PursuerContactAudio(){}

    public static boolean matches(ResourceLocation file){
        return file.getNamespace().equals("was-that-you")&&BANK.matcher(file.getPath()).matches();
    }

    public static CompletableFuture<SoundBuffer> load(ResourceProvider resources,ResourceLocation file){
        return CompletableFuture.supplyAsync(()->{
            try(var input=resources.open(file);var audio=new JOrbisAudioStream(input)){
                var pcm=audio.readAll();
                var format=audio.getFormat();
                return new SoundBuffer(aligned(pcm,format),format);
            }catch(IOException ex){
                throw new CompletionException(ex);
            }
        },Util.nonCriticalIoPool());
    }

    /** Keep 4 ms before the first sample above the quiet floor (~ -60 dBFS).
     * Bound the search and leave other formats or already aligned packs intact.
     * The view changes only the starting position sent to OpenAL. */
    static ByteBuffer aligned(ByteBuffer pcm,AudioFormat format){
        if(!AudioFormat.Encoding.PCM_SIGNED.equals(format.getEncoding())||format.getChannels()!=1
                ||format.getSampleSizeInBits()!=16||format.getSampleRate()!=48000||format.getFrameSize()!=2)
            return pcm;
        var samples=pcm.duplicate().order(format.isBigEndian()?ByteOrder.BIG_ENDIAN:ByteOrder.LITTLE_ENDIAN)
                .asShortBuffer();
        int limit=Math.min(160*48,samples.remaining()-40*48);
        for(int i=0;i<limit;i++){
            if(Math.abs((int)samples.get(i))<32)continue;
            if(i<20*48)return pcm;
            return pcm.duplicate().order(pcm.order()).position(pcm.position()+2*(i-4*48));
        }
        return pcm;
    }
}
