package wasthatyou.voice;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class VoiceEchoTest {
    @Test void preservesTimingAndIntelligibleDrySignal() {
        short[] input = new short[3000];
        input[0] = 10000;
        input[100] = -10000;
        var output = VoiceEcho.effect(input);
        assertEquals(3840, output.length);
        assertEquals(9000, output[0]);
        assertEquals(-9000, output[100]);
        assertEquals(700, output[2400]);
    }
    @Test void capsDurationAtSixSeconds() {
        assertEquals(288000, VoiceEcho.effect(new short[400000]).length);
    }

    @Test void rejectsSilenceAndTooShortSignals() {
        assertNull(VoiceEcho.trimVoice(new short[48000]));
        short[] brief = new short[48000];
        java.util.Arrays.fill(brief, 0, 960, (short)1000);
        assertNull(VoiceEcho.trimVoice(brief));
    }
    @Test void preservesSpokenRegionWithSmallQuietMargins() {
        short[] input = new short[48000];
        java.util.Arrays.fill(input, 9600, 28800, (short)1000);
        short[] trimmed = VoiceEcho.trimVoice(input);
        assertNotNull(trimmed);
        assertEquals(38400, trimmed.length);
        assertEquals(1000, trimmed[7680]);
        assertEquals(0, trimmed[0]);
    }
    @Test void repertoireHasFixedUpperBound() {
        assertEquals(38400000, VoiceEcho.MAX_STORED_SAMPLES * Short.BYTES);
    }
    @Test void evictsOldestByDurationNotAgeAndAvoidsImmediateRepeat() {
        var memory = new VoiceEcho.Repertoire(10);
        short[] first = new short[4], second = new short[4], third = new short[5];
        memory.add(first);
        memory.add(second);
        memory.markPlayed(first);
        assertEquals(1, memory.choices());
        assertSame(second, memory.choose(0));
        memory.add(third);
        assertEquals(9, memory.samples());
        assertEquals(2, memory.size());
        assertSame(second, memory.choose(0));
        assertSame(third, memory.choose(1));
        memory.clear();
        assertEquals(0, memory.samples());
    }
    @Test void compactStoragePreservesDurationAndBoundedReplay() {
        short[] input = new short[288000];
        java.util.Arrays.fill(input, (short)1000);
        var stored = VoiceEcho.compact(input);
        assertEquals(96000, stored.length);
        var restored = VoiceEcho.expand(stored);
        assertEquals(input.length, restored.length);
        assertEquals(1000, restored[1000]);
    }
    @Test void rejectsStationarySignalAndAcceptsVoiceLikeChangingVoicedFrames() {
        short[] signal = new short[48000];
        for (int i = 0; i < signal.length; i++)
            signal[i] = (short)(1000 * Math.sin(2 * Math.PI * 200 * i / 48000.0));
        assertFalse(VoiceEcho.likelySpeech(signal));
        for (int i = 0; i < signal.length; i++)
            signal[i] = (short)((i < signal.length / 2 ? 500 : 1800)
                    * Math.sin(2 * Math.PI * 200 * i / 48000.0));
        assertTrue(VoiceEcho.likelySpeech(signal));
        var random = new java.util.Random(42);
        for (int i = 0; i < signal.length; i++) signal[i] = (short)(random.nextInt(2001) - 1000);
        assertFalse(VoiceEcho.likelySpeech(signal));
    }
    @Test void segmentBoundaryUsesPauseDurationAndPacketLimits() {
        assertFalse(VoiceEcho.segmentEnded(500_000_000L, 0, 400_000_000L, 20));
        assertTrue(VoiceEcho.segmentEnded(1_000_000_000L, 0, 400_000_000L, 20));
        assertTrue(VoiceEcho.segmentEnded(6_000_000_000L, 0, 5_999_000_000L, 20));
        assertTrue(VoiceEcho.segmentEnded(500_000_000L, 0, 499_000_000L, VoiceEcho.MAX_PACKETS));
    }
    @Test void replayFadesEdgesWithoutChangingDurationOrNormalInterior() {
        short[] stored = new short[16000];
        java.util.Arrays.fill(stored, (short)10000);
        var replay = VoiceEcho.preparePlayback(stored);
        assertEquals(48000, replay.length);
        assertEquals(0, replay[0]);
        assertEquals(0, replay[47999]);
        assertEquals(9700, replay[20000]);
    }
    @Test void repertoireRemainsBoundedThroughRepeatedReplacement() {
        var memory = new VoiceEcho.Repertoire(1000);
        for (int i = 0; i < 10000; i++) {
            memory.add(new short[100 + i % 17]);
            assertTrue(memory.samples() <= 1000);
        }
        assertTrue(memory.size() <= 10);
        memory.clear();
        assertEquals(0, memory.choices());
        assertNull(memory.choose(0));
    }

    @Test void echoUsesQuietTailOrSmoothFallbackWithoutShortening() {
        short[] input=new short[48000];
        java.util.Arrays.fill(input,(short)10000);
        assertEquals(5760,VoiceEcho.quietTailFade(input,input.length,10000));
        java.util.Arrays.fill(input,43200,48000,(short)100);
        assertEquals(4800,VoiceEcho.quietTailFade(input,input.length,10000));
        short[] stored=new short[96000];
        java.util.Arrays.fill(stored,(short)10000);
        var replay=VoiceEcho.preparePlayback(stored);
        assertEquals(288000,replay.length);
        assertEquals(0,replay[replay.length-1]);
        assertTrue(Math.abs(replay[replay.length-100])<100);
        assertEquals(9700,replay[10000]);
    }

    @Test void keepsTheTimeSlotOfAnInvalidOpusFrame() {
        var packets = java.util.List.of(new byte[]{1}, new byte[]{2}, new byte[]{3});
        var decoder = new de.maxhenkel.voicechat.api.opus.OpusDecoder() {
            public short[] decode(byte[] packet) {
                if (packet[0] == 2) return null;
                var frame = new short[960];
                java.util.Arrays.fill(frame, (short)(packet[0] * 100));
                return frame;
            }
            public short[][] decode(byte[] packet, int count) { throw new AssertionError(); }
            public void resetState() {}
            public boolean isClosed() { return false; }
            public void close() {}
        };
        var decoded = VoiceEcho.decodePackets(packets, decoder, () -> true);
        assertEquals(2880, decoded.pcm().length);
        assertEquals(1, decoded.invalidFrames());
        assertEquals(100, decoded.pcm()[959]);
        assertEquals(0, decoded.pcm()[960]);
        assertEquals(0, decoded.pcm()[1919]);
        assertEquals(300, decoded.pcm()[1920]);
        assertNull(VoiceEcho.decodePackets(packets, decoder, () -> false));
    }

    @Test void decimationPreservesSpeechBandAndRejectsAliasingAboveNyquist() {
        assertTrue(filteredRms(6000) > 6500, "preserves consonant-band signal");
        assertTrue(filteredRms(10000) < 30, "10 kHz must not fold into the 16 kHz stream");
    }

    private static double filteredRms(int frequency) {
        var signal = new short[48000];
        for (int i = 0; i < signal.length; i++) {
            signal[i] = (short)(10000 * Math.sin(2 * Math.PI * frequency * i / 48000));
        }
        var filtered = VoiceEcho.compact(signal);
        double energy = 0;
        for (int i = 30; i < filtered.length - 30; i++) energy += (double) filtered[i] * filtered[i];
        return Math.sqrt(energy / (filtered.length - 60));
    }

    @Test void playbackEffectsNeverMutateTheAlignedRecognitionSamples() {
        short[] original = {123, -456, 789, -1000, 800, 80};
        short[] originalCopy = original.clone();
        var playback = VoiceEcho.preparePlayback(original);
        assertArrayEquals(originalCopy, original);
        assertEquals(0, playback[0]);
        assertEquals(0, playback[original.length * 3 - 1]);
    }
}
