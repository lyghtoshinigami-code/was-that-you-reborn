package wasthatyou.voice;

import com.google.gson.JsonParser;
import de.maxhenkel.voicechat.api.VoicechatConnection;
import de.maxhenkel.voicechat.api.events.EventRegistration;
import de.maxhenkel.voicechat.api.events.MicrophonePacketEvent;
import de.maxhenkel.voicechat.api.opus.OpusDecoder;
import de.maxhenkel.voicechat.api.opus.OpusEncoder;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;
import java.io.*;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;

/** Multiplayer (LAN or dedicated server). Each player opts in for themselves; the entity then
 * speaks with the words of an opted-in player who is offline. Solo play keeps its own pipeline. */
final class CoopVoice {
    private static final long MIN_WAIT = TimeUnit.MINUTES.toNanos(3), MAX_WAIT = TimeUnit.MINUTES.toNanos(8);
    private record Capture(long started, List<byte[]> packets) {}
    private static final class Mic { Capture capture; long last, suppressUntil; }

    private static final Map<UUID,Mic> MICS = new ConcurrentHashMap<>();
    /** Online players who opted in. Written on the server thread, read on the voice thread. */
    private static final Set<UUID> LISTENING = ConcurrentHashMap.newKeySet();
    private static final ThreadPoolExecutor WORKER = new ThreadPoolExecutor(1,1,0,TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(4), r -> daemon(r,"wty-coop"), new ThreadPoolExecutor.DiscardOldestPolicy());
    private static final ScheduledExecutorService WATCHDOG =
            Executors.newSingleThreadScheduledExecutor(r -> daemon(r,"wty-coop-timeout"));
    private static volatile boolean active;
    private static Process process;
    private static DataOutputStream writer;
    private static BufferedReader reader;
    private static long nextHaunt;
    private static boolean initialized;
    private static final Random RANDOM = new Random();

    private static Thread daemon(Runnable job,String name) { var t=new Thread(job,name); t.setDaemon(true); return t; }

    static void initialize() {
        if (initialized) return;
        initialized = true;
        registerCommands();
        ServerTickEvents.END_SERVER_TICK.register(CoopVoice::tick);
        ServerPlayConnectionEvents.JOIN.register((handler,sender,server) -> greet(handler.player));
        ServerPlayConnectionEvents.DISCONNECT.register((handler,server) -> {
            LISTENING.remove(handler.player.getUUID());
            MICS.remove(handler.player.getUUID());
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> reset());
    }
    static void registerEvents(EventRegistration registration) {
        registration.registerEvent(MicrophonePacketEvent.class, CoopVoice::receive);
    }

    /** Its own root: /wty stays restricted to the private solo owner. */
    private static void registerCommands() {
        CommandRegistrationCallback.EVENT.register((dispatcher,registry,environment) -> dispatcher.register(
                Commands.literal("wtycoop")
                .requires(source -> source.getEntity() instanceof ServerPlayer)
                .executes(c -> {
                    var p=c.getSource().getPlayerOrException();
                    return multiplayer(p.getServer()) && VoiceConsentUi.open(p) ? 1 : status(p);
                })
                .then(Commands.literal("entrar").executes(c -> join(c.getSource().getPlayerOrException())))
                .then(Commands.literal("sair").executes(c -> leave(c.getSource().getPlayerOrException())))
                .then(Commands.literal("testar").requires(source -> source.hasPermission(2))
                        .executes(c -> {
                            var p=c.getSource().getPlayerOrException();
                            String problem=haunt(p.getServer(),p);
                            if (problem == null) return 1;
                            tell(p,problem);
                            return 0;
                        }))));
    }

    static int uiFlags(ServerPlayer p) {
        return ConsentPackets.MULTIPLAYER | ConsentPackets.AVAILABLE
                | (bank(p.getServer(),p.getUUID()).coopMember() ? ConsentPackets.COOP_ON : 0);
    }
    static boolean multiplayer(MinecraftServer server) {
        return server.isDedicatedServer() || server.isPublished() || server.getPlayerList().getPlayerCount() > 1;
    }
    private static Path root(MinecraftServer server) {
        return server.getWorldPath(LevelResource.ROOT).resolve("wty-voices");
    }
    private static WordBank bank(MinecraftServer server,UUID id) {
        return new WordBank(root(server).resolve(id.toString()));
    }

    private static void greet(ServerPlayer p) {
        var server=p.getServer();
        if (!multiplayer(server)) return;
        if (bank(server,p.getUUID()).coopMember()) {
            LISTENING.add(p.getUUID());
            // Above the hotbar, not in chat: members are reminded that capture is on.
            p.displayClientMessage(Component.literal("Gravação de voz ativa neste servidor"),true);
        } else if (!Files.exists(declined(server,p.getUUID())) && !VoiceConsentUi.open(p)) {
            tell(p,"Este servidor tem imitação de voz. Para participar: /wtycoop entrar");
        }
    }
    private static Path declined(MinecraftServer server,UUID id) { return root(server).resolve(id+".declined"); }
    /** Answer from the permission screen. */
    static void apply(ServerPlayer p,boolean participate) {
        var server=p.getServer();
        if (!multiplayer(server)) return;
        var marker=declined(server,p.getUUID());
        try {
            if (participate) {
                Files.deleteIfExists(marker);
                bank(server,p.getUUID()).coopJoin();
                LISTENING.add(p.getUUID());
            } else {
                LISTENING.remove(p.getUUID());
                MICS.remove(p.getUUID());
                if (bank(server,p.getUUID()).coopMember()) bank(server,p.getUUID()).erase();
                Files.createDirectories(root(server));
                Files.write(marker,new byte[0]);
            }
        } catch (IOException e) { tell(p,"Não foi possível salvar sua escolha."); }
    }
    private static int status(ServerPlayer p) {
        tell(p,"/wtycoop entrar: guarda as palavras que você falar no Voice Chat (fora de grupos), no computador do servidor. "
                +"Quando você estiver offline, a entidade pode usar sua voz para outros participantes. /wtycoop sair apaga tudo.");
        try {
            var bank=bank(p.getServer(),p.getUUID());
            tell(p,bank.coopMember() ? "Você participa. Palavras salvas: "+bank.words().size() : "Você não participa.");
        } catch (IOException e) { tell(p,"Não foi possível ler suas palavras."); }
        return 1;
    }
    private static int join(ServerPlayer p) {
        try { bank(p.getServer(),p.getUUID()).coopJoin(); }
        catch (IOException e) { tell(p,"Não foi possível salvar a autorização."); return 0; }
        LISTENING.add(p.getUUID());
        tell(p,"Participação ativada. Suas palavras passam a ser guardadas. /wtycoop sair apaga tudo.");
        return 1;
    }
    private static int leave(ServerPlayer p) {
        LISTENING.remove(p.getUUID());
        MICS.remove(p.getUUID());
        try { bank(p.getServer(),p.getUUID()).erase(); }
        catch (IOException e) { tell(p,"Falha ao apagar; tente de novo."); return 0; }
        tell(p,"Você saiu. Todas as suas palavras salvas foram apagadas.");
        return 1;
    }

    private static void receive(MicrophonePacketEvent event) {
        VoicechatConnection connection=event.getSenderConnection();
        if (!active || connection == null) return;
        UUID id=connection.getPlayer().getUuid();
        if (!LISTENING.contains(id) || !connection.isConnected() || connection.isDisabled() || connection.isInGroup()) return;
        byte[] bytes=event.getPacket().getOpusEncodedData();
        if (bytes == null || bytes.length == 0 || bytes.length > 4096) return;
        var mic=MICS.computeIfAbsent(id,key -> new Mic());
        synchronized (mic) {
            long now=System.nanoTime();
            // Never learn the imitation back from the speakers of whoever is hearing it.
            if (now < mic.suppressUntil) { mic.capture=null; return; }
            if (mic.capture == null) mic.capture=new Capture(now,new ArrayList<>());
            if (mic.capture.packets().size() < VoiceEcho.MAX_PACKETS) mic.capture.packets().add(bytes.clone());
            mic.last=now;
        }
    }

    private static void tick(MinecraftServer server) {
        boolean now=multiplayer(server);
        if (now && !active) {
            // A LAN world was just opened: pick up players already inside.
            for (var p : server.getPlayerList().getPlayers()) greet(p);
            nextHaunt=System.nanoTime()+MIN_WAIT;
        }
        active=now;
        if (!active) return;
        long time=System.nanoTime();
        for (var entry : MICS.entrySet()) {
            var mic=entry.getValue();
            Capture done=null;
            synchronized (mic) {
                if (mic.capture != null && VoiceEcho.segmentEnded(time,mic.capture.started(),mic.last,mic.capture.packets().size())) {
                    done=mic.capture; mic.capture=null;
                }
            }
            if (done != null && done.packets().size() >= 12) {
                var packets=done.packets();
                UUID id=entry.getKey();
                WORKER.execute(() -> learn(server,id,packets));
            }
        }
        if (time >= nextHaunt) {
            var listeners=server.getPlayerList().getPlayers().stream()
                    .filter(p -> LISTENING.contains(p.getUUID()) && p.isAlive() && !p.isSpectator()).toList();
            boolean spoke=!listeners.isEmpty() && haunt(server,listeners.get(RANDOM.nextInt(listeners.size()))) == null;
            nextHaunt=time+(spoke ? RANDOM.nextLong(MIN_WAIT,MAX_WAIT) : TimeUnit.MINUTES.toNanos(1));
        }
    }

    /** Speaks one authored line near the target with an offline participant's own words.
     * Returns null when it played, otherwise why it did not. */
    private static String haunt(MinecraftServer server,ServerPlayer target) {
        var api=WTYVoicePlugin.getServerApi();
        if (api == null) return "O Simple Voice Chat não está ativo no servidor.";
        if (!multiplayer(server)) return "Funciona em LAN ou servidor. Sozinho, use /wty test falas.";
        if (!LISTENING.contains(target.getUUID())) return "Entre primeiro com /wtycoop entrar.";
        if (!Files.isDirectory(root(server))) return "Ninguém participa ainda.";
        var speakers=new ArrayList<UUID>();
        try (var stream=Files.list(root(server))) {
            for (Path dir : stream.toList()) {
                UUID id;
                try { id=UUID.fromString(dir.getFileName().toString()); }
                catch (IllegalArgumentException other) { continue; }
                if (server.getPlayerList().getPlayer(id) == null && new WordBank(dir).coopMember()) speakers.add(id);
            }
        } catch (IOException e) { return "Não foi possível ler as palavras salvas."; }
        if (speakers.isEmpty()) return "Nenhum participante está offline. Seu amigo precisa entrar com /wtycoop, falar e sair.";
        Collections.shuffle(speakers,RANDOM);
        var lines=new ArrayList<>(VoiceRoles.IMPOSTOR_LINES);
        Collections.shuffle(lines,RANDOM);
        var wanted=lines.stream().flatMap(line -> GameVoiceWords.freeWords(line).stream()).toList();
        for (UUID speaker : speakers) {
            try {
                var index=bank(server,speaker).indexFor(wanted);
                for (String line : lines) {
                    var composed=index.composeFree(line,RANDOM.nextInt());
                    if (composed != null) return play(server,target,VoiceEcho.preparePlayback(composed.pcm(),false))
                            ? null : "O Voice Chat não conseguiu tocar o áudio.";
                }
            } catch (IOException e) { System.out.println("[WTY COOP] READ_FAILED"); }
        }
        return "Quem está offline ainda não disse as palavras de nenhuma fala. Ex.: \"sou eu\", \"eu voltei\", \"vem aqui\".";
    }

    private static boolean play(MinecraftServer server,ServerPlayer target,short[] audio) {
        var api=WTYVoicePlugin.getServerApi();
        var behind=target.position().subtract(target.getLookAngle().multiply(1,0,1).normalize().scale(6)).add(0,1.5,0);
        var channel=api.createLocationalAudioChannel(UUID.randomUUID(),api.fromServerLevel(target.serverLevel()),
                api.createPosition(behind.x,behind.y,behind.z));
        if (channel == null) return false;
        channel.setDistance(24.0F);
        // Only people who joined the feature themselves can hear an imitation.
        channel.setFilter(recipient -> LISTENING.contains(recipient.getUuid()));
        OpusEncoder encoder=api.createEncoder();
        try {
            var player=api.createAudioPlayer(channel,encoder,audio);
            player.setOnStopped(encoder::close);
            long until=System.nanoTime()+audio.length*1_000_000_000L/48000+1_500_000_000L;
            for (UUID id : LISTENING) {
                var mic=MICS.computeIfAbsent(id,key -> new Mic());
                synchronized (mic) { mic.suppressUntil=until; mic.capture=null; }
            }
            player.startPlaying();
            return true;
        } catch (RuntimeException error) {
            if (!encoder.isClosed()) encoder.close();
            System.out.println("[WTY COOP] PLAYBACK_FAILED");
            return false;
        }
    }

    /** Worker thread: decode, recognize, then hand the words back to the server thread. */
    private static void learn(MinecraftServer server,UUID id,List<byte[]> packets) {
        var api=WTYVoicePlugin.getServerApi();
        if (api == null || !LISTENING.contains(id)) return;
        OpusDecoder decoder=null;
        try {
            decoder=api.createDecoder();
            var decoded=VoiceEcho.decodePackets(packets,decoder,() -> LISTENING.contains(id));
            if (decoded == null) return;
            short[] trimmed=VoiceEcho.trimVoice(decoded.pcm());
            if (trimmed == null || !VoiceEcho.likelySpeech(trimmed)) return;
            short[] pcm=VoiceEcho.compact(trimmed);
            if (pcm.length < 3200 || pcm.length > 96000) return;
            try (var lease=wasthatyou.InferenceBudget.LOCAL.awaitWhisper(java.time.Duration.ofSeconds(5))) {
                if (lease == null) return;
                var spans=recognize(pcm);
                if (!spans.isEmpty()) server.execute(() -> {
                    var bank=bank(server,id);
                    if (!bank.coopMember()) return;
                    try { bank.remember(pcm,spans); }
                    catch (IOException e) { System.out.println("[WTY COOP] SAVE_FAILED"); }
                });
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Exception error) {
            System.out.println("[WTY COOP] RECOGNIZER_UNAVAILABLE | check local voice-engine setup");
            stopProcess();
        } finally {
            if (decoder != null) decoder.close();
        }
    }

    private static List<GameVoiceWords.Span> recognize(short[] pcm) throws IOException {
        open();
        var timeout=WATCHDOG.schedule(CoopVoice::stopProcess,45,TimeUnit.SECONDS);
        try {
            var out=writer; var in=reader;
            if (out == null || in == null) throw new IOException("recognizer stopped");
            var bytes=ByteBuffer.allocate(pcm.length*2).order(ByteOrder.LITTLE_ENDIAN);
            for (short value : pcm) bytes.putShort(value);
            out.writeInt(pcm.length*2 | 0x80000000);
            out.write(bytes.array());
            out.flush();
            String line=in.readLine();
            if (line == null) throw new IOException("recognizer stopped");
            var response=JsonParser.parseString(line).getAsJsonObject();
            if (!response.get("ok").getAsBoolean()) throw new IOException("recognizer unavailable");
            var text=response.get("text").getAsString();
            return text.isBlank() ? List.of() : GameVoiceWords.spans(response.get("spans"),text,pcm.length);
        } finally {
            timeout.cancel(false);
        }
    }

    private static synchronized void open() throws IOException {
        if (process != null && process.isAlive()) return;
        Path engine=Path.of("voice-engine").toAbsolutePath().normalize();
        if (!Files.isDirectory(engine)) engine=Path.of("..","voice-engine").toAbsolutePath().normalize();
        Path python=engine.resolve(".venv/Scripts/python.exe");
        if (!Files.isRegularFile(python)) python=engine.resolve(".venv/bin/python");
        Path script=engine.resolve("language_worker.py");
        if (!Files.isRegularFile(python) || !Files.isRegularFile(script)) throw new IOException("local model setup unavailable");
        String model=System.getProperty("wasthatyou.voice.whisperModel","base");
        var launch=new ProcessBuilder(python.toString(),"-B",script.toString()).redirectError(ProcessBuilder.Redirect.DISCARD);
        launch.environment().put("WTY_WHISPER_MODEL",model.equals("small") ? "small" : "base");
        process=launch.start();
        reader=new BufferedReader(new InputStreamReader(process.getInputStream(),StandardCharsets.UTF_8));
        writer=new DataOutputStream(new BufferedOutputStream(process.getOutputStream()));
    }
    private static synchronized void stopProcess() {
        if (process != null) process.destroyForcibly();
        process=null; reader=null; writer=null;
    }
    private static void reset() {
        active=false;
        LISTENING.clear();
        MICS.clear();
        WORKER.getQueue().clear();
        stopProcess();
    }
    private static void tell(ServerPlayer p,String message) {
        p.sendSystemMessage(Component.literal("[WTY COOP] "+message));
    }
}
