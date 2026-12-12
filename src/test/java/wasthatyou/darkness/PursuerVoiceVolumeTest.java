package wasthatyou.darkness;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import wasthatyou.darkness.events.PursuerVoiceVolume;
import wasthatyou.darkness.events.PursuerVoiceVolume.Band;
class PursuerVoiceVolumeTest {
    @Test void levels(){
        assertEquals(Band.SILENCE,PursuerVoiceVolume.classify(PursuerVoiceVolume.rmsDb(new short[960])));
        assertEquals(Band.WHISPER,PursuerVoiceVolume.classify(-45));
        assertEquals(Band.QUIET,PursuerVoiceVolume.classify(-30));
        assertEquals(Band.NORMAL,PursuerVoiceVolume.classify(-20));
        assertEquals(Band.SHOUT,PursuerVoiceVolume.classify(-10));
        assertEquals(-6.0206,PursuerVoiceVolume.rmsDb(new short[]{16384,-16384}),0.001);
    }
    @Test void distance(){
        for(var band:new Band[]{Band.WHISPER,Band.QUIET,Band.NORMAL,Band.SHOUT}){
            assertTrue(PursuerVoiceVolume.audible(band,band.range()));
            assertFalse(PursuerVoiceVolume.audible(band,band.range()+0.01));
        }
        assertFalse(PursuerVoiceVolume.audible(Band.SILENCE,0));
        assertFalse(PursuerVoiceVolume.audible(null,1));
    }
}
