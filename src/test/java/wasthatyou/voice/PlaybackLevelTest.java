package wasthatyou.voice;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PlaybackLevelTest {
    @Test void measuresFullScaleAndSilence() {
        var level=PlaybackLevel.measure(new short[]{Short.MIN_VALUE,0,Short.MAX_VALUE});
        assertEquals(32768,level.peak());assertEquals(2,level.clipped());
        assertEquals(0,PlaybackLevel.measure(new short[960]).rms());
    }
    @Test void quietPlaybackIsUnchangedAndLoudPlaybackIsCapped() {
        short[] quiet={100,-500,1000};
        short[] original=quiet.clone();
        PlaybackLevel.limit(quiet,28000);
        assertArrayEquals(original,quiet);
        short[] loud={Short.MIN_VALUE,Short.MAX_VALUE,0};
        var level=PlaybackLevel.limit(loud,28000);
        assertEquals(28000,level.peak());assertEquals(0,level.clipped());assertEquals(0,loud[2]);
    }
}
