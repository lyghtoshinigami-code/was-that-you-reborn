package wasthatyou.voice;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

import javax.sound.sampled.*;
import java.io.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.concurrent.*;

/** Local fictional voice; no microphone input, shell execution, or voice cloning. */
public final class FirstWords {
    public enum Intent {
        GREETING("O-oi... olá?"),
        CALL("O-oi... tem alguém aí?"),
        HOME("C-casa."),
        QUESTION("Foi... foi você?");
        final String phrase;
        Intent(String phrase) { this.phrase = phrase; }
    }
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "wty-first-words");
        thread.setDaemon(true);
        return thread;
    });
    private static final SpeechSlot SPEECH = new SpeechSlot();
    private static volatile boolean enabled;
    private static volatile String last = "No synthesized speech attempted.";
    private static long nextSpeech;
    private FirstWords() {}

    public static boolean enabled() { return enabled; }
    public static boolean busy() { return SPEECH.busy(); }
    public static void setEnabled(boolean value) {
        enabled = value;
        SPEECH.invalidate(false);
        if (!value && FabricLoader.getInstance().isModLoaded("voicechat")) VoicePlayback.stopAll();
    }
    public static void reset() {
        setEnabled(false);
        nextSpeech = 0;
        SPEECH.clearHistory();
        last = "No synthesized speech attempted.";
    }
    static void clearLanguageContext() {
        SPEECH.invalidate(true);
    }

    public static String status() {
        return (enabled ? "ON" : "OFF") + " | synthesis=" + (busy() ? "BUSY" : "IDLE")
                + " | language=pt-BR | voicechat=" + available() + " | executable="
                + System.getProperty("wasthatyou.voice.espeak", "espeak-ng");
    }
    public static String last() { return last; }
    public static boolean ready(long now) {
        return enabled && !busy() && now >= nextSpeech && available();
    }
    /** Independent expression: only model-generated audio, never a scripted fallback. */
    public static CompletableFuture<Boolean> express(ServerPlayer player, Vec3 origin,
            java.util.function.Function<String, FreeExpression.Line> generator,
            java.util.function.BooleanSupplier stillValid) {
        return request(player, origin, Intent.GREETING, false, generator, stillValid);
    }
    private static boolean available() {
        return FabricLoader.getInstance().isModLoaded("voicechat") && WTYVoicePlugin.isAvailable();
    }
    /** Only a verified contact can motivate a natural utterance. */
    public static Intent choose(String scene, boolean contact, boolean underground, boolean learned) {
        if (!contact) return null;
        return switch (scene) {
            case "broken_language" -> underground ? Intent.CALL : Intent.GREETING;
            case "first_word" -> learned ? Intent.HOME : null;
            case "familiar_phrase" -> learned ? Intent.QUESTION : null;
            default -> null;
        };
    }
    /** Called on server thread; true means playback started or deliberate model silence. */
    public static CompletableFuture<Boolean> request(ServerPlayer player, Vec3 origin, Intent intent, boolean test) {
        return request(player, origin, intent, test, null, () -> true);
    }
    public static CompletableFuture<Boolean> request(ServerPlayer player, Vec3 origin, Intent intent, boolean test,
            java.util.function.Function<String, FreeExpression.Line> generator,
            java.util.function.BooleanSupplier stillValid) {
        return requestLive(player, origin, intent, test, generator, stillValid, line -> origin);
    }

    public static CompletableFuture<Boolean> expressLive(ServerPlayer player, Vec3 origin,
            java.util.function.Function<String, FreeExpression.Line> generator,
            java.util.function.BooleanSupplier sessionValid,
            java.util.function.Function<FreeExpression.Line, Vec3> liveSource) {
        return requestLive(player, origin, Intent.GREETING, false, generator, sessionValid, liveSource);
    }

    /** Scene-owned learned phrase, using the fictional synthesized voice and the shared worker. */
    public static CompletableFuture<Boolean> learnedCall(ServerPlayer player, Vec3 origin, String phrase,
            java.util.function.BooleanSupplier valid) {
        if (!LanguageAcquisition.callingPhrases(player).contains(phrase))
            return CompletableFuture.completedFuture(false);
        if (!busy() && valid.getAsBoolean() && VoiceEcho.learnedCall(player,origin,phrase))
            return CompletableFuture.completedFuture(true);
        return requestLive(player, origin, Intent.CALL, false,
                previous -> new FreeExpression.Line(FreeExpression.Intent.CONTACT,
                        FreeExpression.Tone.QUIET, phrase, FreeExpression.Topic.CONTACT),
                () -> valid.getAsBoolean() && LanguageAcquisition.callingPhrases(player).contains(phrase),
                line -> origin,true);
    }
    public static CompletableFuture<Boolean> conversationLine(ServerPlayer player,Vec3 origin,
            java.util.function.Function<String,FreeExpression.Line> generator,
            java.util.function.BooleanSupplier valid) {
        if (!LanguageAcquisition.conversationEnabled(player)) return CompletableFuture.completedFuture(false);
        return requestLive(player,origin,Intent.CALL,false,generator,
                () -> valid.getAsBoolean() && LanguageAcquisition.conversationEnabled(player),line -> origin,true);
    }
    public static boolean playbackActive(ServerPlayer player) { return VoicePlayback.isPlaying(player.getUUID()); }
    public static Object playbackHandle(ServerPlayer player) { return VoicePlayback.playbackHandle(player.getUUID()); }
    public static void stopPlaybackIfCurrent(ServerPlayer player,Object handle) {
        VoicePlayback.stopIfCurrent(player.getUUID(),handle);
    }

    public static CompletableFuture<Boolean> requestLive(ServerPlayer player, Vec3 origin, Intent intent, boolean test,
            java.util.function.Function<String, FreeExpression.Line> generator,
            java.util.function.BooleanSupplier stillValid,
            java.util.function.Function<FreeExpression.Line, Vec3> liveSource) {
        return requestLive(player,origin,intent,test,generator,stillValid,liveSource,false);
    }

    private static CompletableFuture<Boolean> requestLive(ServerPlayer player, Vec3 origin, Intent intent, boolean test,
            java.util.function.Function<String, FreeExpression.Line> generator,
            java.util.function.BooleanSupplier stillValid,
            java.util.function.Function<FreeExpression.Line, Vec3> liveSource, boolean learnedCall) {
        if ((!enabled && !test) || intent == null || !available() || !player.isAlive()
                || player.isSpectator() || origin.distanceToSqr(player.position()) > 24 * 24
                || !player.serverLevel().hasChunkAt(BlockPos.containing(origin))) {
            return CompletableFuture.completedFuture(false);
        }
        var level = player.serverLevel();
        var server = level.getServer();
        long now = server.overworld().getGameTime();
        if ((!test && !learnedCall && now < nextSpeech) || VoicePlayback.isPlaying(player.getUUID()))
            return CompletableFuture.completedFuture(false);
        var job = SPEECH.claim();
        if (job == null) return CompletableFuture.completedFuture(false);
        if (!test) nextSpeech = now + (learnedCall ? 120 : generator == null ? 2400 : 200);
        var id = player.getUUID();
        String nickname = player.getGameProfile().getName();
        var result = job.result;
        log("QUEUED | source=" + (test ? "operator test" : generator != null ? "voice policy" : "validated scene"));
        WORKER.execute(() -> {
            boolean handedOff = false;
            try {
                if (result.isDone() || !SPEECH.current(job)) { result.complete(false); return; }
                FreeExpression.Line generated = generator == null ? null : generator.apply(SPEECH.previous(job));
                if (generator != null && generated == null) {
                    if (SPEECH.current(job)) log("GENERATION_UNAVAILABLE | no scripted speech");
                    result.complete(false);
                    return;
                }
                if (result.isDone() || !SPEECH.current(job)) { result.complete(false); return; }
                boolean silent = generated != null && (generated.silent() || !learnedCall && SPEECH.recentlySpoken(job,generated.phrase()));
                String phrase = generated == null ? intent.phrase : FreeExpression.addressedPhrase(generated, nickname);
                FreeExpression.Tone tone = generated == null ? FreeExpression.Tone.HESITANT : generated.tone();
                boolean mayCompose = !test && generated != null && generated.intent() != FreeExpression.Intent.DIRECT;
                short[] samples = null;
                if (!silent) {
                    try {
                        samples = synthesize(phrase, tone);
                    } catch (IOException | UnsupportedAudioFileException unavailable) {
                        if (!mayCompose) throw unavailable;
                    }
                }
                short[] fallback = samples;
                if (!SPEECH.beginDelivery(job)) { result.complete(false); return; }
                server.execute(() -> {
                    try {
                        var current = server.getPlayerList().getPlayer(id);
                        boolean sessionValid = !result.isDone() && SPEECH.current(job) && (enabled || test)
                                && current != null && current.isAlive() && !current.isSpectator()
                                && current.serverLevel() == level
                                && server.overworld().getGameTime() - now <= (test && generator != null ? 1200 : 600)
                                && stillValid.getAsBoolean();
                        Vec3 source = sessionValid && !silent ? liveSource.apply(generated) : null;
                        boolean sourceValid = source != null && source.distanceToSqr(current.position()) <= 24 * 24
                                && level.hasChunkAt(BlockPos.containing(source));
                        boolean started = sessionValid && sourceValid && !silent && available()
                                && ((mayCompose && VoiceEcho.tryComposite(current, source, generated.phrase()))
                                    || fallback != null && VoicePlayback.play(current, source, fallback));
                        if (started && generated != null && !learnedCall) SPEECH.remember(job, generated.phrase());
                        boolean handled = started || sessionValid && silent;
                        String reason = handled ? "OK" : !sessionValid ? "SESSION_OR_DEADLINE"
                                : !sourceValid ? "SOURCE_OR_TOPIC_CHANGED"
                                : fallback == null ? "NO_FRAGMENT_OR_SYNTHESIS" : "PLAYBACK_BUSY_OR_UNAVAILABLE";
                        if (SPEECH.current(job)) log((started ? "PLAYBACK_STARTED" : handled ? "CHOSEN_SILENCE" : "UNAVAILABLE_OR_STALE")
                                + " | source=" + (generated == null ? "fallback" : "voice policy")
                                + " | intent=" + (generated == null ? intent.name() : generated.intent().name())
                                + " | topic=" + (generated == null ? "NONE" : generated.topic())
                                + " | tone=" + tone + " | reason=" + reason + " | hearing=unknown");
                        result.complete(handled);
                    } catch (RuntimeException error) {
                        log("PLAYBACK_FAILED | " + error.getClass().getSimpleName());
                        result.complete(false);
                    } finally {
                        SPEECH.release(job);
                    }
                });
                handedOff = true;
            } catch (Exception error) {
                if (SPEECH.current(job)) log("SYNTHESIS_FAILED | " + error.getClass().getSimpleName()
                        + " | verify eSpeak NG executable and local Voice Chat");
                result.complete(false);
                if (error instanceof InterruptedException) Thread.currentThread().interrupt();
            } finally {
                if (!handedOff) SPEECH.release(job);
            }
        });
        return result;
    }

    /** Self-directed expression while a real independent body is active.
     * No nearby listener is required for the decision; only actual listeners receive audio. */
    public static void expressIndependent(net.minecraft.server.level.ServerLevel level,
            java.util.function.Supplier<Vec3> liveOrigin,
            java.util.function.Function<String, FreeExpression.Line> generator) {
        var server = level.getServer();
        long now = server.overworld().getGameTime();
        if (!ready(now)) return;
        var job = SPEECH.claim();
        if (job == null) return;
        nextSpeech = now + 300;
        WORKER.execute(() -> {
            boolean handedOff = false;
            try {
                if (!SPEECH.current(job)) return;
                var line = generator.apply(SPEECH.previous(job));
                if (line == null || !SPEECH.current(job) || !line.silent() && SPEECH.recentlySpoken(job,line.phrase())) return;
                short[] samples = line.silent() ? null : synthesize(line.phrase(), line.tone());
                if (!SPEECH.beginDelivery(job)) return;
                server.execute(() -> {
                    try {
                        if (!enabled || !SPEECH.current(job) || !available()
                                || server.overworld().getGameTime() - now > 440) return;
                        Vec3 origin = liveOrigin.get();
                        if (origin == null || !level.hasChunkAt(BlockPos.containing(origin))) return;
                        if (line.silent()) {
                            log("CHOSEN_SILENCE | source=Qwen | independent=true");
                            return;
                        }
                        var listeners = level.players().stream()
                                .filter(p -> p.isAlive() && !p.isSpectator()
                                        && origin.distanceToSqr(p.position()) <= 24 * 24).toList();
                        int heard = 0;
                        for (var p : listeners) if (VoicePlayback.play(p, origin, samples)) heard++;
                        if (heard > 0 || listeners.isEmpty()) SPEECH.remember(job, line.phrase());
                        log((heard > 0 ? "PLAYBACK_STARTED" : listeners.isEmpty() ? "OFFSCREEN_EXPRESSION" : "UNAVAILABLE_OR_STALE")
                                + " | source=Qwen | independent=true | intent=" + line.intent()
                                + " | topic=" + line.topic() + " | recipients=" + heard);
                    } catch (RuntimeException error) {
                        log("INDEPENDENT_SPEECH_FAILED | " + error.getClass().getSimpleName());
                    } finally { SPEECH.release(job); }
                });
                handedOff = true;
            } catch (Exception error) {
                if (error instanceof InterruptedException) Thread.currentThread().interrupt();
                log("INDEPENDENT_SPEECH_FAILED | " + error.getClass().getSimpleName());
            } finally { if (!handedOff) SPEECH.release(job); }
        });
    }

    static final class SpeechSlot {
        static final class Job {
            final CompletableFuture<Boolean> result = new CompletableFuture<>();
            final long epoch;
            boolean awaitingDelivery;

            private Job(long epoch) { this.epoch = epoch; }
        }

        private long epoch;
        private Job active;
        private String previous = "";
        private final java.util.ArrayDeque<String> recent = new java.util.ArrayDeque<>();

        synchronized boolean busy() { return active != null; }

        synchronized Job claim() {
            if (active != null) return null;
            active = new Job(epoch);
            return active;
        }

        synchronized boolean current(Job job) { return active == job && job.epoch == epoch; }

        synchronized boolean beginDelivery(Job job) {
            if (!current(job)) return false;
            job.awaitingDelivery = true;
            return true;
        }

        synchronized void release(Job job) {
            if (active == job) active = null;
        }

        synchronized String previous(Job job) { return current(job) ? String.join(" | ",recent) : ""; }
        synchronized boolean recentlySpoken(Job job,String phrase) {
            if (!current(job)) return true;
            String normalized = normalizeHistory(phrase);
            return recent.stream().anyMatch(p -> normalizeHistory(p).equals(normalized));
        }
        private static String normalizeHistory(String text) {
            return java.text.Normalizer.normalize(text,java.text.Normalizer.Form.NFC).toLowerCase(java.util.Locale.ROOT)
                    .replaceAll("[^\\p{L}]","");
        }

        synchronized void remember(Job job, String phrase) {
            if (current(job)) { previous = phrase; recent.addLast(phrase); while (recent.size()>4) recent.removeFirst(); }
        }

        synchronized void clearHistory() { previous = ""; recent.clear(); }

        void invalidate(boolean clearHistory) {
            Job discarded;
            synchronized (this) {
                epoch++;
                if (clearHistory) { previous = ""; recent.clear(); }
                if (active == null || !active.awaitingDelivery) return;
                discarded = active;
                active = null;
            }
            discarded.result.complete(false);
        }
    }

    /** Manually requested, clearly identified fictional voice comparison.
     * The only source is the fixed local eSpeak voice; never uses player PCM.
     * Full sentence and word-by-word modes share the existing speech worker. */
    static int syntheticDiagnostic(ServerPlayer player,String phrase,boolean fragments) {
        if(!VoiceConsent.privateOwner(player)||!enabled()||!available()||busy()
                ||VoicePlayback.isPlaying(player.getUUID()))return 0;
        var words=FictionalAudioTest.words(phrase);
        if(words.isEmpty())return 0;
        var server=player.getServer();var level=player.serverLevel();var id=player.getUUID();
        long generation=LanguageAcquisition.sessionGeneration();
        var job=SPEECH.claim();
        if(job==null)return 0;
        player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                "[WTY AUDIO] Teste de voz fictícia "+(fragments?"por palavras":"integral")+"; nenhuma gravação humana."));
        WORKER.execute(()->{
            boolean handedOff=false;
            try{
                short[] speech;
                if(fragments){
                    var parts=new java.util.ArrayList<short[]>();
                    var cached=new java.util.HashMap<String,short[]>();
                    long started=System.nanoTime();
                    for(String word:words){
                        if(!SPEECH.current(job)||System.nanoTime()-started>TimeUnit.SECONDS.toNanos(25))
                            throw new IOException("cancelled or deadline");
                        var pcm=cached.get(word);
                        if(pcm==null){pcm=synthesize(word,FreeExpression.Tone.FLAT);cached.put(word,pcm);}
                        parts.add(pcm);
                    }
                    speech=FictionalAudioTest.join(parts);
                }else speech=synthesize(phrase,FreeExpression.Tone.FLAT);
                if(speech.length==0||speech.length>FictionalAudioTest.MAX_SAMPLES||!CompositionEffect.hasSignal(speech))
                    throw new IOException("empty or oversized synthetic audio");
                var marked=CompositionEffect.render(speech,CompositionEffect.Profile.MARKED);
                PlaybackLevel.limit(marked,28000);
                if(!SPEECH.beginDelivery(job))return;
                server.execute(()->{
                    try{
                        var current=server.getPlayerList().getPlayer(id);
                        if(!SPEECH.current(job)||current!=player||current.serverLevel()!=level
                                ||generation!=LanguageAcquisition.sessionGeneration()
                                ||!VoiceConsent.privateOwner(current)||!enabled())return;
                        boolean played=VoicePlayback.play(current,current.getEyePosition(),marked,
                                VoicePlayback.Scope.FICTIONAL_TEST,null);
                        current.sendSystemMessage(net.minecraft.network.chat.Component.literal(played?
                                "[WTY AUDIO] "+(fragments?"MONTAGEM SINTÉTICA":"VOZ SINTÉTICA INTEGRAL")+" iniciada | palavras="+words.size():
                                "[WTY AUDIO] Falha na reprodução; confira Voice Chat."));
                        job.result.complete(played);
                    }finally{SPEECH.release(job);job.result.complete(false);}
                });
                handedOff=true;
            }catch(Exception error){
                if(SPEECH.current(job)){
                    log("FICTIONAL_TEST_FAILED | "+error.getClass().getSimpleName());
                    server.execute(()->{
                        if(server.getPlayerList().getPlayer(id)==player&&VoiceConsent.privateOwner(player))
                            player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                                    "[WTY AUDIO] Não foi possível gerar áudio; confira eSpeak NG e o limite de duração."));
                    });
                }
                if(error instanceof InterruptedException)Thread.currentThread().interrupt();
            }finally{
                if(!handedOff){SPEECH.release(job);job.result.complete(false);}
            }
        });
        return 1;
    }

    private static short[] synthesize(String phrase, FreeExpression.Tone tone) throws Exception {
        Path wav = Files.createTempFile("wty-first-words-", ".wav");
        Process process = null;
        try {
            String executable = System.getProperty("wasthatyou.voice.espeak", "espeak-ng");
            String speed = switch (tone) { case QUIET -> "140"; case CURIOUS -> "150"; case FLAT -> "145"; default -> "125"; };
            String pitch = switch (tone) { case QUIET -> "24"; case CURIOUS -> "47"; case FLAT -> "30"; default -> "33"; };
            process = new ProcessBuilder(executable, "-v", "pt-br", "-b", "1", "-s", speed, "-p", pitch,
                    "-w", wav.toAbsolutePath().toString(), "--stdin")
                    .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                    .redirectError(ProcessBuilder.Redirect.DISCARD).start();
            try (OutputStream stdin = process.getOutputStream()) {
                stdin.write(phrase.getBytes(StandardCharsets.UTF_8));
            }
            if (!process.waitFor(6, TimeUnit.SECONDS)) throw new IOException("synthesis timeout");
            if (process.exitValue() != 0 || Files.size(wav) > 1000000) throw new IOException("invalid wave");
            AudioFormat format = new AudioFormat(48000f, 16, 1, true, false);
            try (AudioInputStream source = AudioSystem.getAudioInputStream(wav.toFile());
                 AudioInputStream pcm = AudioSystem.getAudioInputStream(format, source)) {
                byte[] bytes = pcm.readNBytes(960002);
                if (bytes.length < 2 || bytes.length > 960000) throw new IOException("invalid duration");
                short[] samples = new short[((bytes.length / 2 + 959) / 960) * 960];
                ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                        .get(samples, 0, bytes.length / 2);
                short[] distorted = distort(samples);
                if (tone == FreeExpression.Tone.QUIET)
                    for (int i = 0; i < distorted.length; i++) distorted[i] = (short)(distorted[i] * .55);
                return distorted;
            }
        } finally {
            if (process != null && process.isAlive()) process.destroyForcibly();
            Files.deleteIfExists(wav);
        }
    }

    /** Quiet robotic modulation and a short echo; never changes the phrase itself. */
    static short[] distort(short[] input) {
        short[] output = new short[input.length];
        int echo = 4800;
        for (int i = 0; i < input.length; i++) {
            double modulation = .90 + .10 * Math.sin(2 * Math.PI * 46 * i / 48000.0);
            double gate = i % 19200 < 480 ? .75 : 1.0;
            double dry = input[i] * modulation * gate * .72;
            double wet = i >= echo ? input[i - echo] * .07 : 0;
            output[i] = (short) Math.max(-22000, Math.min(22000, dry + wet));
        }
        return output;
    }
    private static void log(String text) {
        last = text;
        System.out.println("[WTY FIRST WORDS] " + text);
    }
}
