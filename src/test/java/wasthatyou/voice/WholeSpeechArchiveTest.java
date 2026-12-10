package wasthatyou.voice;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;
import java.util.Arrays;
import static org.junit.jupiter.api.Assertions.*;

class WholeSpeechArchiveTest {
    @Test void manualSlotsRoundTripAndClear(){
        var a=new WholeSpeechArchive();
        short[] clip=new short[4000];Arrays.fill(clip,(short)1500);
        assertTrue(a.put(0,clip));clip[0]=0;
        assertEquals(1500,a.copy(0)[0]);
        var copy=a.copy(0);copy[0]=42;
        var b=WholeSpeechArchive.load(a.save(new CompoundTag(),null),null);
        assertEquals(1500,b.copy(0)[0]);
        assertNull(b.copy(1));assertTrue(b.erase());
        assertNull(WholeSpeechArchive.load(b.save(new CompoundTag(),null),null).copy(0));
    }
    @Test void invalidSignalsAndSlotBoundsAreRejected(){
        var a=new WholeSpeechArchive();
        assertFalse(a.put(0,new short[4000]));
        short[] clip=new short[4000];Arrays.fill(clip,Short.MAX_VALUE);
        assertFalse(a.put(0,clip));
        Arrays.fill(clip,(short)1000);
        assertFalse(a.put(-1,clip));assertFalse(a.put(6,clip));
        assertFalse(a.put(0,new short[96001]));
        assertTrue(a.put(5,clip));
    }
}
