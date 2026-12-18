package wasthatyou.darkness.client;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import javax.sound.sampled.AudioFormat;
import net.minecraft.client.sounds.JOrbisAudioStream;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PursuerContactAudioTest {
    private static final String PREFIX="sounds/darkness/pursuer/v10/pursuer_";

    private static double audibleMs(ByteBuffer pcm,AudioFormat format){
        var samples=pcm.duplicate().order(format.isBigEndian()?ByteOrder.BIG_ENDIAN:ByteOrder.LITTLE_ENDIAN)
                .asShortBuffer();
        for(int i=0;i<samples.remaining();i++)if(Math.abs((int)samples.get(i))>=328)return i/48.0;
        throw new AssertionError("Silent contact");
    }

    @Test void shippedContactsUseMinecraftDecoderAndKeepOriginalBuffer() throws IOException {
        for(String bank:new String[]{"jaw","stone_step_v4"})for(int variant=1;variant<=4;variant++){
            String path=PREFIX+bank+"_0"+variant+".ogg";
            assertTrue(PursuerContactAudio.matches(ResourceLocation.fromNamespaceAndPath("was-that-you",path)));
            try(var input=getClass().getResourceAsStream("/assets/was-that-you/"+path);
                    var audio=new JOrbisAudioStream(input)){
                var pcm=audio.readAll();
                int position=pcm.position();
                var format=audio.getFormat();
                var aligned=PursuerContactAudio.aligned(pcm,format);
                double before=audibleMs(pcm,format),after=audibleMs(aligned,format);
                System.out.println(path+" ms before="+before+" after="+after);
                assertEquals(position,pcm.position());
                assertEquals(pcm.limit(),aligned.limit());
                assertEquals(pcm.isDirect(),aligned.isDirect());
                assertTrue(after<=18&&after<before,path);
                assertSame(aligned,PursuerContactAudio.aligned(aligned,format));
            }
        }
    }

    @Test void skipOtherBanksFormatsAndQuietReplacements(){
        assertFalse(PursuerContactAudio.matches(ResourceLocation.fromNamespaceAndPath("other",PREFIX+"jaw_01.ogg")));
        assertFalse(PursuerContactAudio.matches(ResourceLocation.fromNamespaceAndPath("was-that-you",PREFIX+"jaw_05.ogg")));
        var mono=new AudioFormat(48000,16,1,true,false);
        var pcm=ByteBuffer.allocate(24000).order(ByteOrder.LITTLE_ENDIAN);
        assertSame(pcm,PursuerContactAudio.aligned(pcm,mono));
        pcm.putShort(12000,Short.MIN_VALUE);
        assertSame(pcm,PursuerContactAudio.aligned(pcm,new AudioFormat(48000,16,2,true,false)));
        pcm.putShort(0,(short)400);
        assertSame(pcm,PursuerContactAudio.aligned(pcm,mono));
    }
}
