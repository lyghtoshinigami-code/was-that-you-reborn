package wasthatyou.voice;

import de.maxhenkel.voicechat.api.events.EventRegistration;
import de.maxhenkel.voicechat.api.events.MicrophonePacketEvent;
import de.maxhenkel.voicechat.api.events.PlayerDisconnectedEvent;
import de.maxhenkel.voicechat.api.events.PlayerStateChangedEvent;

import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;

import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class VoiceListener {

    private static final long SILENCE_THRESHOLD =
            700_000_000L;

    private static final Map<UUID, VoiceState> STATES =
            new HashMap<>();

    private static boolean initialized;

    private static final class VoiceState {

        boolean speaking;

        long startedAt;
        long lastPacketAt;
        long silentSince = System.nanoTime();

        int packets;
    }

    public record Observation(
            boolean enabled,
            boolean speaking,
            long speakingMillis,
            long silenceMillis
    ) {}

    // ==========================================
    // INITIALIZATION
    // ==========================================

    public static synchronized void initialize() {

        if (initialized) return;

        initialized = true;

        ServerTickEvents.END_SERVER_TICK.register(
                VoiceListener::tick
        );

        ServerPlayConnectionEvents.DISCONNECT.register(
                (handler, server) ->
                        forget(handler.player.getUUID())
        );

        CommandRegistrationCallback.EVENT.register(
                (dispatcher, registryAccess, environment) -> {

                    dispatcher.register(
                            Commands.literal("wtylisten")

                                    .then(
                                            Commands.literal("on")
                                                    .executes(context ->
                                                            enable(
                                                                context.getSource()
                                                                    .getPlayerOrException()
                                                            )
                                                    )
                                    )

                                    .then(
                                            Commands.literal("off")
                                                    .executes(context ->
                                                            disable(
                                                                context.getSource()
                                                                    .getPlayerOrException()
                                                            )
                                                    )
                                    )

                                    .then(
                                            Commands.literal("status")
                                                    .executes(context ->
                                                            status(
                                                                context.getSource()
                                                                    .getPlayerOrException()
                                                            )
                                                    )
                                    )
                    );
                }
        );

        log("Listener initialized. Disabled by default.");
    }

    public static void registerEvents(
            EventRegistration registration
    ) {

        registration.registerEvent(
                MicrophonePacketEvent.class,
                VoiceListener::onMicrophone
        );

        registration.registerEvent(
                PlayerDisconnectedEvent.class,
                event -> forget(event.getPlayerUuid())
        );

        registration.registerEvent(
                PlayerStateChangedEvent.class,
                event -> {

                    if (event.isDisabled()
                            || event.isDisconnected()) {

                        forget(event.getPlayerUuid());
                    }
                }
        );

        log("Listener events registered.");
    }

    // ==========================================
    // PLAYER CONSENT
    // ==========================================

    private static synchronized int enable(
            ServerPlayer player
    ) {

        if (!VoiceConsent.echoAllowed(player)) {
            player.sendSystemMessage(Component.literal("[WTY] Autorize a voz neste mundo solo privado primeiro."));
            return 0;
        }

        var api = WTYVoicePlugin.getServerApi();

        if (api == null) {

            player.sendSystemMessage(
                    Component.literal(
                            "[WTY] Voice Chat unavailable."
                    )
            );

            return 0;
        }

        var connection = api.getConnectionOf(
                player.getUUID()
        );

        if (connection == null
                || !connection.isConnected()
                || connection.isDisabled()) {

            player.sendSystemMessage(
                    Component.literal(
                            "[WTY] Enable Voice Chat first."
                    )
            );

            return 0;
        }

        if (connection.isInGroup()) {

            player.sendSystemMessage(
                    Component.literal(
                            "[WTY] Group conversations are excluded."
                    )
            );

            return 0;
        }

        STATES.putIfAbsent(
                player.getUUID(),
                new VoiceState()
        );

        player.sendSystemMessage(
                Component.literal(
                        "[WTY] Voice activity detection enabled "
                        + "for this session. No audio is recorded. "
                        + "Use /wtylisten off to revoke."
                )
        );

        log("Listener consent enabled.");

        return 1;
    }

    private static synchronized int disable(
            ServerPlayer player
    ) {

        forget(player.getUUID());
        VoiceTranscription.cancel(player.getUUID());

        player.sendSystemMessage(
                Component.literal(
                        "[WTY] Voice detection and active transcription disabled. "
                        + "Session data cleared."
                )
        );

        return 1;
    }

    static synchronized void forget(UUID id) {

        if (STATES.remove(id) != null) {

            log("Listener session cleared.");
        }
    }

    // ==========================================
    // VOICE ACTIVITY
    // ==========================================

    private static synchronized void onMicrophone(
            MicrophonePacketEvent event
    ) {

        var connection = event.getSenderConnection();

        if (connection == null) return;

        UUID id = connection.getPlayer().getUuid();

        VoiceState state = STATES.get(id);

        // No opt-in: no processing.
        if (state == null) return;

        // Never observe private group conversations.
        if (connection.isInGroup()
                || connection.isDisabled()) {

            forget(id);
            return;
        }

        // Observe packet arrival only.
        // No audio decoding, copying or recording.

        long now = System.nanoTime();

        if (!state.speaking) {

            state.speaking = true;
            state.startedAt = now;
            state.packets = 0;

            log("VOICE ACTIVITY START");
        }

        state.lastPacketAt = now;
        state.packets++;
    }

    private static synchronized void tick(net.minecraft.server.MinecraftServer server) {
        STATES.keySet().removeIf(id -> {
            var player=server.getPlayerList().getPlayer(id);
            return player==null || !VoiceConsent.echoAllowed(player);
        });

        long now = System.nanoTime();

        for (VoiceState state : STATES.values()) {

            if (!state.speaking) continue;

            long elapsed = now - state.lastPacketAt;

            if (elapsed < SILENCE_THRESHOLD) {
                continue;
            }

            long duration = (
                    state.lastPacketAt - state.startedAt
            ) / 1_000_000L;

            state.speaking = false;
            state.silentSince = state.lastPacketAt;

            log(
                    "VOICE ACTIVITY END"
                    + " | Duration: " + duration + " ms"
                    + " | Packets: " + state.packets
            );

            state.packets = 0;
        }
    }

    // ==========================================
    // FUTURE PRIME PERCEPTION INTERFACE
    // ==========================================

    public static synchronized Observation observe(UUID id) {

        VoiceState state = STATES.get(id);

        if (state == null) {

            return new Observation(
                    false, false, 0, 0
            );
        }

        long now = System.nanoTime();

        long speakingMillis = state.speaking
                ? (now - state.startedAt) / 1_000_000L
                : 0;

        long silenceMillis = state.speaking
                ? 0
                : (now - state.silentSince) / 1_000_000L;

        return new Observation(
                true,
                state.speaking,
                speakingMillis,
                silenceMillis
        );
    }

    private static int status(ServerPlayer player) {

        Observation observation = observe(
                player.getUUID()
        );

        player.sendSystemMessage(
                Component.literal(
                        "[WTY] Listener: "
                        + observation.enabled()
                        + " | Speaking: "
                        + observation.speaking()
                        + " | Silence: "
                        + observation.silenceMillis() + " ms"
                )
        );

        return 1;
    }

    public static synchronized void clear() {

        STATES.clear();

        log("Listener memory cleared.");
    }

    private static void log(String message) {

        System.out.println("[WTY VOICE] " + message);
    }
}