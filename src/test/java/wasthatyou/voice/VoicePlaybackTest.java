package wasthatyou.voice;

import de.maxhenkel.voicechat.api.Position;
import de.maxhenkel.voicechat.api.audiochannel.LocationalAudioChannel;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class VoicePlaybackTest {
    private record Location(double x, double y, double z) implements Position {
        public double getX() { return x; }
        public double getY() { return y; }
        public double getZ() { return z; }
    }

    @Test void positionChangesKeepTheSameChannelAndDoNotSkipOrRepeatSamples() {
        var updates = new ArrayList<Position>();
        var channel = (LocationalAudioChannel) Proxy.newProxyInstance(
                LocationalAudioChannel.class.getClassLoader(), new Class<?>[]{LocationalAudioChannel.class},
                (proxy, method, args) -> {
                    assertEquals("updateLocation", method.getName());
                    updates.add((Position) args[0]);
                    return null;
                });
        short[] pcm = new short[2500];
        for (short i = 0; i < pcm.length; i++) pcm[i] = i;
        var stream = new VoicePlayback.MovingFrames(channel, pcm);
        Position first = new Location(5, 10, 15), second = new Location(6, 11, 16);
        stream.update(first);
        assertTrue(updates.isEmpty());
        assertArrayEquals(Arrays.copyOfRange(pcm, 0, 960), stream.get());
        stream.update(second);
        assertArrayEquals(Arrays.copyOfRange(pcm, 960, 1920), stream.get());
        assertArrayEquals(Arrays.copyOfRange(pcm, 1920, 2880), stream.get());
        assertNull(stream.get());
        assertEquals(List.of(first, second), updates);
    }
}
