package wasthatyou.voice;

import de.maxhenkel.voicechat.api.Position;
import de.maxhenkel.voicechat.api.VoicechatServerApi;
import de.maxhenkel.voicechat.api.audiochannel.AudioPlayer;
import de.maxhenkel.voicechat.api.audiochannel.LocationalAudioChannel;
import de.maxhenkel.voicechat.api.opus.OpusEncoder;

import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;

import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

import javax.sound.sampled.*;
import java.io.*;
import java.nio.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;

public final class VoicePlayback {

    enum Scope { SYNTHETIC, ECHO, LEARNED_ECHO, COMPOSITION }

    private static final class Playback {
        final AudioPlayer player;
        final OpusEncoder encoder;
        final MovingFrames movingFrames;
        final MinecraftServer server;
        final ServerLevel level;
        final Scope scope;
        Supplier<Vec3> movingSource;

        Playback(AudioPlayer player, OpusEncoder encoder, MovingFrames movingFrames, ServerPlayer target,
                 Scope scope, Supplier<Vec3> movingSource) {
            this.player = player;
            this.encoder = encoder;
            this.movingFrames = movingFrames;
            server = target.getServer();
            level = target.serverLevel();
            this.scope = scope;
            this.movingSource = movingSource;
        }
    }

    /** Positions are prepared on the Minecraft thread and published immediately before an audio frame. */
    static final class MovingFrames implements Supplier<short[]> {
        private static final int FRAME_SAMPLES = 960;
        private final LocationalAudioChannel channel;
        private final short[] pcm;
        private final AtomicReference<Position> nextPosition = new AtomicReference<>();
        private int offset;

        MovingFrames(LocationalAudioChannel channel, short[] pcm) {
            this.channel = channel;
            this.pcm = pcm;
        }

        void update(Position position) { nextPosition.set(position); }

        @Override public short[] get() {
            if (offset >= pcm.length) return null;
            Position position = nextPosition.getAndSet(null);
            if (position != null) {
                try { channel.updateLocation(position); }
                catch (RuntimeException ignored) { /* keep the last position and continue audio */ }
            }
            short[] frame = Arrays.copyOfRange(pcm, offset, offset + FRAME_SAMPLES);
            offset += FRAME_SAMPLES;
            return frame;
        }
    }

    private static final Map<UUID, Playback> ACTIVE = new ConcurrentHashMap<>();
    private static boolean registered;

    private static final String AUDIO =
            "/assets/was-that-you/voice/first_words.wav";

    public static synchronized void registerCommands() {

        if (registered) return;
        registered = true;
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.END_SERVER_TICK.register(VoicePlayback::tickPlayback);

        CommandRegistrationCallback.EVENT.register(
                (dispatcher, registryAccess, environment) -> {

                    dispatcher.register(
                            Commands.literal("wtyvoice")
                                    .then(
                                            Commands.literal("test")
                                                    .executes(context ->
                                                            test(
                                                                context.getSource()
                                                                    .getPlayerOrException()
                                                            )
                                                    )
                                    )
                    );
                }
        );

        log("Playback commands registered.");
    }

    private static int test(ServerPlayer player) {

        Vec3 look = player.getLookAngle();

        Vec3 direction = new Vec3(
                look.x, 0, look.z
        ).normalize();

        if (direction.lengthSqr() < 0.01) {
            direction = new Vec3(0, 0, 1);
        }

        Vec3 position = player.position()
                .subtract(direction.scale(6))
                .add(0, 1.5, 0);

        try {

            short[] audio = loadAudio();

            if (!play(player, position, audio)) {

                player.sendSystemMessage(
                        Component.literal(
                            "[WTY] Voice unavailable or already playing."
                        )
                );

                return 0;
            }

            player.sendSystemMessage(
                    Component.literal(
                        "[WTY] Spatial voice test started."
                    )
            );

            return 1;

        } catch (Exception error) {

            log("Playback failed: " + error.getMessage());

            player.sendSystemMessage(
                    Component.literal(
                        "[WTY] Error: " + error.getMessage()
                    )
            );

            return 0;
        }
    }

    // Accepts bundled/synthesized PCM or explicitly authorized private self-echo.
    static boolean play(
            ServerPlayer target,
            Vec3 position,
            short[] audio
    ) {

        return play(target, position, audio, Scope.SYNTHETIC, null);
    }

    static boolean play(ServerPlayer target, Vec3 position, short[] audio, Scope scope,
                        Supplier<Vec3> movingSource) {
        VoicechatServerApi api =
                WTYVoicePlugin.getServerApi();

        if (api == null) return false;

        UUID targetId = target.getUUID();

        var connection = api.getConnectionOf(targetId);

        if (connection == null
                || !connection.isConnected()
                || connection.isDisabled()
                || connection.isInGroup()
                || !permitted(target, scope)
                || ACTIVE.containsKey(targetId)
                || audio.length == 0
                || audio.length > 480000) {

            return false;
        }

        LocationalAudioChannel channel =
                api.createLocationalAudioChannel(
                        UUID.randomUUID(),
                        api.fromServerLevel(target.serverLevel()),
                        api.createPosition(
                                position.x,
                                position.y,
                                position.z
                        )
                );

        if (channel == null) return false;

        channel.setDistance(24.0F);

        // Somente o jogador que iniciou o teste.
        channel.setFilter(
                recipient -> targetId.equals(recipient.getUuid())
        );

        OpusEncoder encoder = api.createEncoder();

        Playback entry = null;
        try {
            var frames = movingSource == null ? null : new MovingFrames(channel, audio);
            AudioPlayer player = frames == null ? api.createAudioPlayer(channel, encoder, audio)
                    : api.createAudioPlayer(channel, encoder, frames);
            var playback = new Playback(player, encoder, frames, target, scope, movingSource);
            entry = playback;
            player.setOnStopped(() -> finish(targetId, playback));
            if (ACTIVE.putIfAbsent(targetId, playback) != null) {
                encoder.close();
                return false;
            }
            player.startPlaying();
            log("Playback started at " + position);
            return true;
        } catch (RuntimeException error) {
            if (entry != null) ACTIVE.remove(targetId, entry);
            if (!encoder.isClosed()) encoder.close();
            throw error;
        }
    }

    private static boolean permitted(ServerPlayer target, Scope scope) {
        if (!target.isAlive() || target.isSpectator()) return false;
        return switch (scope) {
            case SYNTHETIC -> true;
            case ECHO -> VoiceConsent.echoAllowed(target);
            case LEARNED_ECHO -> VoiceConsent.echoAllowed(target) && LanguageAcquisition.learningEnabled(target);
            case COMPOSITION -> LanguageAcquisition.learningEnabled(target) && VoiceConsent.fragmentsAllowed(target);
        };
    }

    private static void finish(UUID id, Playback playback) {
        if (ACTIVE.remove(id, playback) && !playback.encoder.isClosed()) playback.encoder.close();
    }

    /** A stationary tail still belongs to the same world, listener and consent scope. */
    private static void tickPlayback(MinecraftServer server) {
        var api = WTYVoicePlugin.getServerApi();
        for (var entry : ACTIVE.entrySet()) {
            UUID id = entry.getKey();
            Playback playback = entry.getValue();
            if (playback.server != server) continue;
            if (playback.player.isStopped()) {
                finish(id, playback);
                continue;
            }
            var target = server.getPlayerList().getPlayer(id);
            var connection = api == null ? null : api.getConnectionOf(id);
            if (target == null || target.serverLevel() != playback.level || !permitted(target, playback.scope)
                    || connection == null || !connection.isConnected() || connection.isDisabled() || connection.isInGroup()) {
                stopIfCurrent(id, playback);
                continue;
            }
            if (playback.movingSource == null) continue;
            try {
                Vec3 pos = playback.movingSource.get();
                if (pos == null || !playback.level.hasChunkAt(BlockPos.containing(pos))) {
                    playback.movingSource = null;
                } else {
                    playback.movingFrames.update(api.createPosition(pos.x, pos.y, pos.z));
                }
            } catch (RuntimeException unavailable) {
                playback.movingSource = null;
            }
        }
    }

    private static short[] loadAudio() throws Exception {

        InputStream resource =
                VoicePlayback.class.getResourceAsStream(AUDIO);

        if (resource == null) {
            throw new IOException("Voice audio not found.");
        }

        AudioFormat targetFormat = new AudioFormat(
                48000.0F,
                16,
                1,
                true,
                false
        );

        try (
                InputStream input = new BufferedInputStream(resource);
                AudioInputStream source =
                        AudioSystem.getAudioInputStream(input);
                AudioInputStream converted =
                        AudioSystem.getAudioInputStream(
                                targetFormat, source
                        )
        ) {

            byte[] bytes = converted.readNBytes(960002);

            if (bytes.length > 960000) {
                throw new IOException("Audio exceeds 10 seconds.");
            }

            int samples = bytes.length / 2;

            // Completa o ultimo frame de 20 ms.
            int padded = ((samples + 959) / 960) * 960;

            short[] result = new short[padded];

            ByteBuffer.wrap(bytes)
                    .order(ByteOrder.LITTLE_ENDIAN)
                    .asShortBuffer()
                    .get(result, 0, samples);

            return result;
        }
    }

    static boolean isPlaying(UUID player) { return ACTIVE.containsKey(player); }
    static Object playbackHandle(UUID player) { return ACTIVE.get(player); }
    static void stopIfCurrent(UUID player,Object handle) {
        if (handle instanceof Playback playback && ACTIVE.remove(player, playback)) playback.player.stopPlaying();
    }

    static void stopScope(UUID player, Scope scope) {
        var active = ACTIVE.get(player);
        if (active != null && active.scope == scope) stopIfCurrent(player, active);
    }

    public static void stopAll() {
        ACTIVE.forEach(VoicePlayback::stopIfCurrent);
    }

    private static void log(String message) {

        System.out.println("[WTY VOICE] " + message);
    }
}