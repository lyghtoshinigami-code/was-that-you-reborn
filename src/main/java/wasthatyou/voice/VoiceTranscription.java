package wasthatyou.voice;

import com.google.gson.JsonParser;

import de.maxhenkel.voicechat.api.VoicechatServerApi;
import de.maxhenkel.voicechat.api.events.EventRegistration;
import de.maxhenkel.voicechat.api.events.MicrophonePacketEvent;
import de.maxhenkel.voicechat.api.events.PlayerDisconnectedEvent;
import de.maxhenkel.voicechat.api.events.PlayerStateChangedEvent;
import de.maxhenkel.voicechat.api.opus.OpusDecoder;

import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;

import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.TimeUnit;

public final class VoiceTranscription {

    private static final int MAX_PACKETS = 400;

    private static final long TEST_DURATION =
            8_000_000_000L;

    private static Session active;
    private static boolean workerBusy;
    private static boolean initialized;

    private static final class Session {

        final UUID playerId;
        final MinecraftServer server;
        final long deadline;

        final List<byte[]> packets =
                new ArrayList<>();

        boolean processing;
        long processingDeadline;
        Process process;

        Session(ServerPlayer player) {

            this.playerId = player.getUUID();
            this.server = player.getServer();

            deadline = System.nanoTime()
                    + TEST_DURATION;
        }
    }

    public static synchronized void initialize() {

        if (initialized) return;
        initialized = true;

        ServerTickEvents.END_SERVER_TICK.register(
                VoiceTranscription::tick
        );

        ServerPlayConnectionEvents.DISCONNECT.register(
                (handler, server) ->
                        cancel(handler.player.getUUID())
        );

        CommandRegistrationCallback.EVENT.register(
                (dispatcher, registry, environment) -> {

                    dispatcher.register(
                        Commands.literal("wtytranscribe")
                            .then(
                                Commands.literal("test")
                                    .executes(context ->
                                        start(
                                            context.getSource()
                                                .getPlayerOrException()
                                        )
                                    )
                            )
                            .then(
                                Commands.literal("stop")
                                    .executes(context -> {

                                        ServerPlayer player =
                                            context.getSource()
                                                .getPlayerOrException();

                                        cancel(player.getUUID());

                                        tell(player,
                                            "Transcription cancelled.");

                                        return 1;
                                    })
                            )
                    );
                }
        );

        log("Transcription test initialized.");
    }

    public static void registerEvents(
            EventRegistration registration
    ) {

        registration.registerEvent(
                MicrophonePacketEvent.class,
                VoiceTranscription::receive
        );
        registration.registerEvent(PlayerDisconnectedEvent.class,
                event -> cancel(event.getPlayerUuid()));
        registration.registerEvent(PlayerStateChangedEvent.class, event -> {
            if (event.isDisabled() || event.isDisconnected()) cancel(event.getPlayerUuid());
        });
    }

    private static boolean eligible(ServerPlayer player) {
        return player != null && VoiceConsent.echoAllowed(player)
                && player.isAlive() && !player.isSpectator();
    }

    private static synchronized int start(
            ServerPlayer player
    ) {

        if (!eligible(player)) {

            tell(player,
                    "Este teste exige um mundo solo privado e autorização de voz.");

            return 0;
        }

        if (active != null || workerBusy) {

            tell(player,
                    "A transcription test is already active.");

            return 0;
        }

        if (!available(player.getUUID())) {

            tell(player,
                    "Enable proximity Voice Chat first.");

            return 0;
        }

        active = new Session(player);

        tell(player,
                "Local transcription authorized for 8 seconds. No recording saved. /wtytranscribe stop to cancel.");

        log("Authorized transcription test started.");

        return 1;
    }

    private static boolean available(UUID id) {

        VoicechatServerApi api =
                WTYVoicePlugin.getServerApi();

        if (api == null) return false;

        var connection = api.getConnectionOf(id);

        return connection != null
                && connection.isConnected()
                && !connection.isDisabled()
                && !connection.isInGroup();
    }

    private static synchronized void receive(
            MicrophonePacketEvent event
    ) {

        var connection =
                event.getSenderConnection();

        if (active == null
                || active.processing
                || connection == null) {

            return;
        }

        UUID id = connection.getPlayer().getUuid();

        if (!active.playerId.equals(id)) return;

        if (connection.isInGroup()
                || connection.isDisabled()) {

            clear();
            return;
        }

        if (System.nanoTime() >= active.deadline) {
            return;
        }

        if (active.packets.size() >= MAX_PACKETS) {
            return;
        }

        byte[] data =
                event.getPacket().getOpusEncodedData();

        if (data == null
                || data.length == 0
                || data.length > 4096) {

            return;
        }

        active.packets.add(data.clone());
    }

    private static synchronized void tick(
            MinecraftServer server
    ) {

        if (active == null) return;

        if (active.server != server
                || !eligible(server.getPlayerList().getPlayer(active.playerId))
                || !available(active.playerId)) {

            clear();
            return;
        }

        if (active.processing) {
            if (System.nanoTime() >= active.processingDeadline) {
                ServerPlayer player = server.getPlayerList().getPlayer(active.playerId);
                clear();
                if (player != null) tell(player, "Transcription timed out.");
            }
            return;
        }

        if (System.nanoTime() < active.deadline) {
            return;
        }

        Session session = active;

        ServerPlayer player = server
                .getPlayerList()
                .getPlayer(session.playerId);

        if (player == null) {
            clear();
            return;
        }

        if (session.packets.isEmpty()) {

            tell(player, "No voice detected.");

            clear();
            return;
        }

        session.processing = true;
        session.processingDeadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(65);
        workerBusy = true;

        tell(player, "Understanding...");

        List<byte[]> packets =
                new ArrayList<>(session.packets);

        session.packets.clear();

        VoicechatServerApi api =
                WTYVoicePlugin.getServerApi();

        Thread worker = new Thread(
                () -> recognize(
                        server, session, api, packets
                ),
                "WTY-Transcription"
        );

        worker.setDaemon(true);
        try {
            worker.start();
        } catch (RuntimeException error) {
            workerBusy = false;
            clear();
            tell(player, "Unable to start transcription.");
        }
    }

    private static void recognize(
            MinecraftServer server,
            Session session,
            VoicechatServerApi api,
            List<byte[]> packets
    ) {

        String result = "";

        OpusDecoder decoder = null;

        try {

            if (api == null) {
                throw new IOException("Voice API unavailable");
            }

            decoder = api.createDecoder();

            ByteArrayOutputStream pcm =
                    new ByteArrayOutputStream();

            // Preserve decoder output at 48 kHz; Python resamples.

            for (byte[] packet : packets) {

                if (!isActive(session)) return;

                short[] samples = decoder.decode(packet);

                if (samples == null) continue;

                // Preserve original 48 kHz PCM.

                for (short sample : samples) {

                    if (pcm.size() >= 768000) break;

                    pcm.write(sample & 255);
                    pcm.write((sample >> 8) & 255);
                }
            }

            if (pcm.size() == 0) {
                throw new IOException("Empty PCM");
            }

            Path engine = Path.of(
                    "voice-engine"
            ).toAbsolutePath().normalize();

            if (!Files.isDirectory(engine)) {

                engine = Path.of(
                        "..", "voice-engine"
                ).toAbsolutePath().normalize();
            }

            Path python = engine.resolve(".venv/Scripts/python.exe");
            if (!Files.isRegularFile(python)) python = engine.resolve(".venv/bin/python");
            if (!Files.isRegularFile(python)) throw new IOException("Local Python environment unavailable");

            Path script = engine.resolve(
                    "recognize_stream.py"
            );

            Process process;

            if (!isActive(session)) return;

            // Do not hold the session lock during potentially blocking process launch.
            process = new ProcessBuilder(python.toString(), "-B", script.toString())
                    .redirectError(ProcessBuilder.Redirect.DISCARD).start();

            synchronized (VoiceTranscription.class) {
                if (active != session) {
                    process.destroyForcibly();
                    return;
                }
                session.process = process;
            }

            try (OutputStream out =
                         process.getOutputStream()) {

                pcm.writeTo(out);
            }

            if (!process.waitFor(
                    60, TimeUnit.SECONDS
            )) {

                process.destroyForcibly();

                throw new IOException("Timeout");
            }

            if (process.exitValue() != 0) {
                throw new IOException("Recognition failed");
            }

            String output;

            try (InputStream in =
                         process.getInputStream()) {

                output = new String(
                        in.readNBytes(16384),
                        StandardCharsets.UTF_8
                );
            }

            var json = JsonParser.parseString(output)
                    .getAsJsonObject();

            if (!json.get("success").getAsBoolean()) {
                throw new IOException("Invalid recognition result");
            }

            result = json.get("text").getAsString();
            if (json.has("model_load_seconds") && json.has("processing_seconds")) {
                log("Timing | model load: " + json.get("model_load_seconds").getAsDouble()
                        + "s | total: " + json.get("processing_seconds").getAsDouble() + "s");
            }

            if (result.isBlank()) {
                result = "[No words recognized]";
            }

        } catch (Exception error) {

            result = "[Recognition failed]";

            log("Recognition error: "
                    + error.getClass().getSimpleName());

        } finally {

            try {
                if (decoder != null && !decoder.isClosed()) decoder.close();
            } catch (RuntimeException ignored) {
                log("Decoder cleanup failed.");
            }

            packets.clear();

            synchronized (VoiceTranscription.class) {

                if (session.process != null) {

                    if (session.process.isAlive()) {
                        session.process.destroyForcibly();
                    }

                    session.process = null;
                }
                workerBusy = false;
            }
        }

        String recognized = result;

        server.execute(() ->
                finish(server, session, recognized)
        );
    }

    private static synchronized boolean isActive(
            Session session
    ) {
        return active == session;
    }

    private static synchronized void finish(
            MinecraftServer server,
            Session session,
            String result
    ) {

        if (active != session) return;

        var player = server.getPlayerList().getPlayer(session.playerId);
        if (session.server == server && eligible(player) && available(session.playerId)) {
            tell(player, "Understood: " + result);
            log("Transcription test finished.");
        }

        clear();
    }

    static synchronized void cancel(UUID id) {

        if (active != null
                && active.playerId.equals(id)) {

            clear();
        }
    }

    public static synchronized void clear() {

        if (active == null) return;

        active.packets.clear();

        if (active.process != null) {
            active.process.destroyForcibly();
        }

        active = null;
    }

    private static void tell(
            ServerPlayer player, String text
    ) {

        player.displayClientMessage(
                Component.literal("[WTY] " + text),
                true
        );
    }

    private static void log(String message) {

        System.out.println(
                "[WTY VOICE] " + message
        );
    }
}