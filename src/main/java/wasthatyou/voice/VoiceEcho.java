package wasthatyou.voice;

import de.maxhenkel.voicechat.api.events.EventRegistration;
import de.maxhenkel.voicechat.api.events.MicrophonePacketEvent;
import de.maxhenkel.voicechat.api.events.PlayerDisconnectedEvent;
import de.maxhenkel.voicechat.api.events.PlayerStateChangedEvent;
import de.maxhenkel.voicechat.api.opus.OpusDecoder;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;

/** Opt-in, private, session-only replay of the owner's transmitted proximity voice. */
public final class VoiceEcho {
    private static final int OPUS_FRAME_SAMPLES = 960;
    static final int MAX_PACKETS = 300, MAX_SAMPLES = MAX_PACKETS * OPUS_FRAME_SAMPLES;
    // 63-tap, symmetric Hann-windowed sinc at 7.2 kHz, quantized to Q15 (sum 32768).
    private static final int[] DECIMATION_FILTER = {
         0,    0,    3,    8,    5,  -15,  -37,  -31,   22,
        87,   95,    0, -145, -207,  -80,  182,  365,  252,
      -155, -557, -553,    0,  756, 1047,  405, -930,-1955,
     -1471, 1050, 4910, 8417, 9832, 8417, 4910, 1050,-1471,
     -1955, -930,  405, 1047,  756,    0, -553, -557, -155,
       252,  365,  182,  -80, -207, -145,    0,   95,   87,
        22,  -31,  -37,  -15,    5,    8,    3,    0,    0
    };
    static final int STORED_RATE = 16000, MAX_STORED_SAMPLES = STORED_RATE * 20 * 60;
    private static final long WINDOW = 6_000_000_000L, GAP = 600_000_000L;
    private static final Repertoire repertoire = new Repertoire(MAX_STORED_SAMPLES);
    private static final AtomicBoolean DECODING = new AtomicBoolean();
    // One active decode and at most two completed segments waiting for the worker.
    private static final int MAX_PENDING = 2;
    private static final Deque<Capture> pending = new ArrayDeque<>();
    private static final java.util.concurrent.ExecutorService WORKER =
            java.util.concurrent.Executors.newSingleThreadExecutor(task -> {
                Thread thread = new Thread(task, "wty-echo-decode");
                thread.setDaemon(true);
                return thread;
            });
    private static UUID owner;
    private static MinecraftServer ownerWorld;
    private static Capture capture;
    private static boolean initialized, suspended;
    private static volatile long epoch;
    private static long nextEcho, lastPacket, suppressUntil, accepted, rejected, played, overloaded, invalidFrames;
    private static PlaybackLevel.Reading lastCompositionLevel, lastCaptureLevel;
    private static long captureMeterCount, captureClippedCount;
    private static double captureRmsSum;
    private record Capture(UUID player, long started, List<byte[]> packets) {}

    private VoiceEcho() {}

    public static synchronized void initialize() {
        if (initialized) return;
        initialized = true;
        ServerTickEvents.END_SERVER_TICK.register(VoiceEcho::tick);
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> forget(handler.player.getUUID()));
    }
    public static void registerEvents(EventRegistration registration) {
        registration.registerEvent(MicrophonePacketEvent.class, VoiceEcho::receive);
        registration.registerEvent(PlayerDisconnectedEvent.class, e -> forget(e.getPlayerUuid()));
        registration.registerEvent(PlayerStateChangedEvent.class, e -> {
            if (e.isDisabled() || e.isDisconnected()) forget(e.getPlayerUuid());
        });
    }
    private static boolean connected(UUID id) {
        var api = WTYVoicePlugin.getServerApi();
        if (api == null) return false;
        var c = api.getConnectionOf(id);
        return c != null && c.isConnected() && !c.isDisabled() && !c.isInGroup();
    }
    private static boolean authorizedWorld(ServerPlayer p) {
        return VoiceConsent.privateOwner(p) && connected(p.getUUID());
    }
    private static boolean allowed(ServerPlayer p) {
        return authorizedWorld(p) && p.isAlive() && !p.isSpectator();
    }
    private static boolean ownerMatches(ServerPlayer p) {
        return p.getServer() == ownerWorld && p.getUUID().equals(owner);
    }
    private static synchronized int enable(ServerPlayer p) {
        if (!allowed(p)) {
            tell(p, "Disponível apenas no seu mundo solo privado, com Voice Chat conectado e fora de grupos.");
            return 0;
        }
        if (!VoiceConsent.preference(p, VoiceConsent.Feature.ECHO, true)) {
            tell(p, "Formato de consentimento incompatível.");
            return 0;
        }
        return restoreAuthorized(p) ? 1 : 0;
    }
    static synchronized boolean restoreAuthorized(ServerPlayer p) {
        if (!allowed(p)) return false;
        if (ownerMatches(p)) return true;
        clear();
        owner = p.getUUID();
        ownerWorld = p.getServer();
        nextEcho = p.getServer().overworld().getGameTime() + 600;
        // Consent and its scope are displayed in the permissions screen.
        System.out.println("[WTY ECHO] SESSION_ENABLED");
        return true;
    }
    private static synchronized void receive(MicrophonePacketEvent event) {
        var connection = event.getSenderConnection();
        if (connection == null || owner == null || suspended || !owner.equals(connection.getPlayer().getUuid())) return;
        if (!connection.isConnected() || connection.isInGroup() || connection.isDisabled()) { clear(); return; }
        long now = System.nanoTime();
        if (VoicePlayback.isPlaying(owner)) {
            capture = null; suppressUntil = now + 1_000_000_000L; return;
        }
        if (now < suppressUntil) return;
        byte[] bytes = event.getPacket().getOpusEncodedData();
        if (bytes == null || bytes.length == 0 || bytes.length > 4096) return;
        if (capture != null && segmentEnded(now, capture.started(), lastPacket, capture.packets().size()))
            finishCapture();
        if (capture == null) capture = new Capture(owner, now, new ArrayList<>());
        capture.packets().add(bytes.clone());
        lastPacket = now;
    }
    static boolean segmentEnded(long now, long started, long last, int packets) {
        return now - started >= WINDOW || packets >= MAX_PACKETS || now - last >= GAP;
    }
    private static void finishCapture() {
        var sample = capture;
        capture = null;
        if (sample == null) return;
        if (sample.packets().size() < 12) { rejected++; return; }
        if (pending.size() >= MAX_PENDING) {
            pending.removeFirst().packets().clear();
            overloaded++;
        }
        pending.addLast(sample);
    }
    private static synchronized void tick(MinecraftServer server) {
        if (owner == null) return;
        if (server != ownerWorld) { clear(); return; }
        var p = server.getPlayerList().getPlayer(owner);
        if (p == null || !authorizedWorld(p)) { clear(); return; }
        if (!p.isAlive() || p.isSpectator()) {
            if (!suspended) {
                suspended = true;
                epoch++;
                if (capture != null) capture.packets().clear();
                capture = null;
                pending.forEach(sample -> sample.packets().clear());
                pending.clear();
                VoicePlayback.stopAll();
            }
            return;
        }
        suspended = false;
        if (server.overworld().getGameTime()%20==0) {
            repertoire.advance(server.overworld().getGameTime());
            if(!VoiceConsent.importantAllowed(p) && repertoire.important.size()>0)clearImportant();
        }
        long now = System.nanoTime();
        if (VoicePlayback.isPlaying(owner)) {
            capture = null; suppressUntil = now + 1_000_000_000L; return;
        }
        if (capture != null && segmentEnded(now, capture.started(), lastPacket, capture.packets().size()))
            finishCapture();
        if (pending.isEmpty() || !DECODING.compareAndSet(false, true)) return;
        var sample = pending.removeFirst();
        var api = WTYVoicePlugin.getServerApi();
        if (api == null) { DECODING.set(false); clear(); return; }
        long generation = epoch;
        Runnable job = () -> {
            short[] pcm = null;
            int invalid = 0;
            OpusDecoder decoder = null;
            try {
                if (generation != epoch) return;
                decoder = api.createDecoder();
                var decoded = decodePackets(sample.packets(), decoder, () -> generation == epoch);
                if (decoded == null) return;
                invalid = decoded.invalidFrames();
                short[] trimmed = trimVoice(decoded.pcm());
                if (generation == epoch && trimmed != null && likelySpeech(trimmed)) pcm = compact(trimmed);
            } catch (RuntimeException ignored) {
                // Do not log or transmit speech content.
            } finally {
                if (decoder != null) {
                    try { decoder.close(); } catch (RuntimeException ignored) {}
                }
                sample.packets().clear();
                short[] ready = pcm;
                int invalidCount = invalid;
                try {
                    server.execute(() -> accept(server, sample.player(), generation, ready, sample.started(), invalidCount));
                } finally { DECODING.set(false); }
            }
        };
        try { WORKER.execute(job); } catch (RuntimeException failure) {
            sample.packets().clear();
            DECODING.set(false); rejected++;
        }
    }
    record Decoded(short[] pcm, int invalidFrames) {}
    static Decoded decodePackets(List<byte[]> packets, OpusDecoder decoder, java.util.function.BooleanSupplier current) {
        int limit = Math.min(MAX_PACKETS, packets.size());
        short[] pcm = new short[limit * OPUS_FRAME_SAMPLES];
        int invalid = 0;
        for (int i = 0; i < limit; i++) {
            if (!current.getAsBoolean()) return null;
            short[] frame;
            try {
                frame = decoder.decode(packets.get(i));
            } catch (RuntimeException damaged) {
                decoder.resetState();
                invalid++;
                continue;
            }
            if (frame != null && frame.length == OPUS_FRAME_SAMPLES) {
                System.arraycopy(frame, 0, pcm, i * OPUS_FRAME_SAMPLES, OPUS_FRAME_SAMPLES);
            } else {
                // Preserve one known bad packet's time slot. The API does not expose missing sequence numbers.
                invalid++;
            }
        }
        return new Decoded(pcm, invalid);
    }

    /** Remove quiet edges and reject near-silent/noise-only clips using bounded frame energy. */
    static short[] trimVoice(short[] pcm) {
        int first = -1, last = -1, voiced = 0;
        for (int i = 0; i + 960 <= pcm.length; i += 960) {
            double energy = 0;
            for (int j = i; j < i + 960; j++) energy += (double)pcm[j] * pcm[j];
            if (energy / 960 >= 160.0 * 160.0) {
                if (first < 0) first = i;
                last = i + 960;
                voiced++;
            }
        }
        if (voiced < 8 || last - first < 9600) return null;
        // Preserve quiet consonants immediately before and after the voiced region.
        int from = Math.max(0, first - 7680);
        int to = Math.min(pcm.length, last + 11520);
        return Arrays.copyOfRange(pcm, from, to);
    }
    /** Cheap speech-likeness gate, not transcription or a perfect speech detector.
     * Require both periodic voiced frames and changing energy; stationary hum/noise is less likely to pass.
     * Runs only after an actual Voice Chat segment, on the decode worker. */
    static boolean likelySpeech(short[] pcm) {
        int voiced = 0, run = 0, longestRun = 0, active = 0;
        double low = Double.POSITIVE_INFINITY, high = 0;
        for (int i = 0; i + 960 <= pcm.length; i += 960) {
            double energy = 0, mean = 0;
            for (int j = 0; j < 160; j++) mean += pcm[i + j * 6];
            mean /= 160;
            for (int j = 0; j < 160; j++) {
                double v = pcm[i + j * 6] - mean;
                energy += v * v;
            }
            double rms = Math.sqrt(energy / 160);
            if (rms < 160) { run = 0; continue; }
            active++;
            low = Math.min(low, rms); high = Math.max(high, rms);
            boolean periodic = false;
            for (int lag = 16; lag <= 90 && !periodic; lag += 2) {
                double cross = 0, a = 0, b = 0;
                for (int j = 0; j < 160 - lag; j += 2) {
                    double x = pcm[i + j * 6] - mean;
                    double y = pcm[i + (j + lag) * 6] - mean;
                    cross += x * y; a += x * x; b += y * y;
                }
                periodic = a > 0 && b > 0 && cross / Math.sqrt(a * b) >= .70;
            }
            if (periodic) {
                voiced++; longestRun = Math.max(longestRun, ++run);
            } else run = 0;
        }
        return active >= 8 && voiced >= Math.max(3, active / 10)
                && longestRun >= 2 && high >= low * 1.25;
    }
    /** Retain a wideband 16 kHz mono representation; restore 48 kHz only for playback. */
    static short[] compact(short[] pcm) {
        short[] result = new short[Math.min(pcm.length, MAX_SAMPLES) / 3];
        int radius = DECIMATION_FILTER.length / 2;
        for (int i = 0; i < result.length; i++) {
            int first = i * 3 + 1 - radius;
            int sum = 0;
            for (int k = 0; k < DECIMATION_FILTER.length; k++) {
                int sample = Math.max(0, Math.min(pcm.length - 1, first + k));
                sum += pcm[sample] * DECIMATION_FILTER[k];
            }
            result[i] = (short)Math.clamp(sum / 32768, Short.MIN_VALUE, Short.MAX_VALUE);
        }
        return result;
    }
    static short[] expand(short[] pcm) {
        int n = Math.min(pcm.length, MAX_SAMPLES / 3);
        short[] result = new short[n * 3];
        for (int i = 0; i < n; i++) {
            int a = pcm[i], b = pcm[Math.min(i + 1, n - 1)];
            result[i * 3] = (short)a;
            result[i * 3 + 1] = (short)((2 * a + b) / 3);
            result[i * 3 + 2] = (short)((a + 2 * b) / 3);
        }
        return result;
    }
    /** FIFO by total stored duration, independent of time spent in the world. */
    static final class Repertoire {
        private final int capacity;
        private final Deque<short[]> clips = new ArrayDeque<>();
        private int samples;
        private short[] previous;
        private final IdentityHashMap<short[], LanguageLexicon.Purpose> tags = new IdentityHashMap<>();
        private final IdentityHashMap<short[], String> expressions = new IdentityHashMap<>();
        private final IdentityHashMap<short[],Long> capturedTicks=new IdentityHashMap<>();
        private final IdentityHashMap<short[],String> dreadTags=new IdentityHashMap<>();
        // Recognition metadata for whole-clip diagnostics only; no transcript or new PCM.
        private final Set<short[]> recognizedClips = Collections.newSetFromMap(new IdentityHashMap<>());
        void markRecognized(short[] pcm) {
            if (clips.contains(pcm)) recognizedClips.add(pcm);
        }
        int recognizedCount() { return recognizedClips.size(); }
        short[] newestRecognized() {
            var it = clips.descendingIterator();
            while (it.hasNext()) {
                var clip = it.next();
                if (recognizedClips.contains(clip)) return clip;
            }
            return null;
        }
        private final GameVoiceWords.Index fragments = new GameVoiceWords.Index();
        private final Deque<String> recentExpressions = new ArrayDeque<>();
        final ImportantSpeech important=new ImportantSpeech();
        private long clock;
        private boolean retains(short[] pcm){return clips.contains(pcm)||important.contains(pcm);}
        private void forgetUnretained(short[] pcm){
            if(retains(pcm))return;
            tags.remove(pcm);expressions.remove(pcm);fragments.remove(pcm);recognizedClips.remove(pcm);capturedTicks.remove(pcm);dreadTags.remove(pcm);
            if(previous==pcm)previous=null;
        }
        void advance(long now){clock=now;important.expire(now).forEach(this::forgetUnretained);}
        void rememberImportant(short[] pcm,LanguageLexicon.Purpose purpose,String expression,int aligned,long now){
            advance(now);
            if(!clips.contains(pcm))return;
            important.observe(expression,purpose,pcm,aligned,clock).forEach(this::forgetUnretained);
        }
        void clearImportant(){important.clear().forEach(this::forgetUnretained);}
        Set<String> recordedExpressions(){return new HashSet<>(expressions.values());}
        void markCompositionUsed(List<short[]> sources){
            sources.forEach(pcm->important.used(pcm,clock));
        }
        Repertoire(int capacity) { this.capacity = capacity; }
        void add(short[] pcm) {
            if (pcm.length == 0 || pcm.length > capacity) return;
            while (samples + pcm.length > capacity && !clips.isEmpty()) {
                var oldest = clips.removeFirst();
                samples -= oldest.length;
                recognizedClips.remove(oldest);capturedTicks.remove(oldest);dreadTags.remove(oldest);
                forgetUnretained(oldest);
            }
            clips.addLast(pcm); samples += pcm.length;capturedTicks.put(pcm,clock);
        }
        int size() { return clips.size(); }
        int samples() { return samples; }
        int choices() { return clips.size() - (previous != null && clips.contains(previous) && clips.size() > 1 ? 1 : 0); }
        short[] choose(int index) {
            for (short[] clip : clips) {
                if (clip == previous && clips.size() > 1) continue;
                if (index-- == 0) return clip;
            }
            return null;
        }
        void markPlayed(short[] pcm) {
            previous = pcm;
            important.used(pcm,clock);
            String phrase = expressions.get(pcm);
            if (phrase != null && !phrase.isBlank()) {
                recentExpressions.remove(phrase); recentExpressions.addLast(phrase);
                while(recentExpressions.size()>4) recentExpressions.removeFirst();
            }
        }
        private boolean freshExpression(short[] pcm) {
            String phrase = expressions.get(pcm);
            return phrase == null || !recentExpressions.contains(phrase);
        }
        short[] chooseVaried(int random) {
            var options = clips.stream().filter(c -> c!=previous && freshExpression(c)).toList();
            if (!options.isEmpty()) return options.get(Math.floorMod(random,options.size()));
            // Do not replay an identical recognized sentence just because it was captured in another clip.
            return null;
        }
        void tag(short[] pcm, LanguageLexicon.Purpose purpose) {
            if (purpose != LanguageLexicon.Purpose.OTHER && clips.contains(pcm)) tags.put(pcm,purpose);
        }
        short[] chooseContextual(Set<LanguageLexicon.Purpose> purposes, int random) {
            var retained=important.choose(purposes,previous,clock,random);
            if(retained!=null && freshExpression(retained))return retained;
            var suitable = clips.stream().filter(c -> c != previous && freshExpression(c)
                    && tags.containsKey(c) && purposes.contains(tags.get(c))).toList();
            return suitable.isEmpty() ? null : suitable.get(Math.floorMod(random,suitable.size()));
        }
        void tagExpression(short[] pcm,String expression) {
            if (!expression.isBlank() && clips.contains(pcm)) expressions.put(pcm,expression);
        }
        short[] exact(String expression) {
            var retained=important.exact(expression);
            if(retained!=null)return retained;
            return clips.stream().filter(c -> expression.equals(expressions.get(c)) && c != previous)
                    .findFirst().orElseGet(() -> clips.stream()
                            .filter(c -> expression.equals(expressions.get(c))).findFirst().orElse(null));
        }
        int tagFragments(short[] pcm,List<GameVoiceWords.Span> spans) {
            return clips.contains(pcm) ? fragments.add(pcm, spans) : 0;
        }
        void clearTags() { clearImportant(); tags.clear(); expressions.clear(); fragments.clear(); recentExpressions.clear(); recognizedClips.clear(); dreadTags.clear(); }
        void clear() { clips.clear(); clearTags(); capturedTicks.clear(); previous = null; samples = 0; clock=0; }
    }
    private static synchronized void accept(MinecraftServer server, UUID id, long generation, short[] pcm,long capturedAt,int invalidCount) {
        if (generation != epoch || server != ownerWorld || !id.equals(owner)) return;
        var p = server.getPlayerList().getPlayer(id);
        if (p == null || !authorizedWorld(p)) { clear(); return; }
        if (!allowed(p) || suspended) return;
        invalidFrames += invalidCount;
        if (pcm == null) { rejected++; return; }
        // Session-only microphone diagnostics: measure whole accepted clips,
        // not individual words. No selection, amplification or extra audio storage.
        lastCaptureLevel=PlaybackLevel.measure(pcm);
        captureMeterCount++;
        captureRmsSum+=lastCaptureLevel.rms();
        if(lastCaptureLevel.clipped()>0)captureClippedCount++;
        repertoire.advance(server.overworld().getGameTime());
        repertoire.add(pcm);
        long dreadRevision=VoiceConsent.dreadRevision();boolean dreadAuthorized=VoiceConsent.dreadEchoAllowed(p);
        LanguageAcquisition.offer(p, pcm, capturedAt, (purpose, expression, spans,dreadTag) -> tagClip(id, generation, pcm, purpose, expression, spans,
                dreadAuthorized&&dreadRevision==VoiceConsent.dreadRevision()?dreadTag:""));
        accepted++;
        System.out.println("[WTY ECHO] SAMPLE_READY | count=" + repertoire.size()
                + " | seconds=" + repertoire.samples() / STORED_RATE + " | accepted=" + accepted);
    }
    private static synchronized void tagClip(UUID id,long generation,short[] pcm,LanguageLexicon.Purpose purpose,String expression,List<GameVoiceWords.Span> spans,String dreadTag) {
        if (generation != epoch || !id.equals(owner)) return;
        var currentPlayer=ownerWorld==null?null:ownerWorld.getPlayerList().getPlayer(id);
        if(currentPlayer==null||!allowed(currentPlayer)||suspended||!LanguageAcquisition.learningEnabled(currentPlayer))return;
        repertoire.markRecognized(pcm);
        if(repertoire.clips.contains(pcm)&&VoiceConsent.dreadEchoAllowed(currentPlayer)&&UnfinishedEchoRules.allowedRecording(dreadTag))
            repertoire.dreadTags.put(pcm,dreadTag);
        repertoire.tag(pcm, purpose);
        repertoire.tagExpression(pcm, expression);
        int indexed = repertoire.tagFragments(pcm, spans);
        if (VoiceConsent.fragmentsAllowed(currentPlayer)) {
            try { wordBank(currentPlayer).remember(pcm, spans); }
            catch (java.io.IOException e) { System.out.println("[WTY WORDS] SAVE_FAILED"); }
        }
        var player=ownerWorld==null?null:ownerWorld.getPlayerList().getPlayer(id);
        if(player!=null && allowed(player) && VoiceConsent.importantAllowed(player)
                && LanguageAcquisition.learningEnabled(player))
            repertoire.rememberImportant(pcm,purpose,expression,indexed,ownerWorld.overworld().getGameTime());
        if (indexed > 0) System.out.println("[WTY ECHO] FRAGMENTS_INDEXED | spans=" + indexed
                + " | vocabulary=" + repertoire.fragments.wordCount());
    }
    private static void recordUse(ServerPlayer p,short[] pcm){
        repertoire.advance(p.getServer().overworld().getGameTime());
        repertoire.markPlayed(pcm);
        String phrase=repertoire.expressions.get(pcm);
        if(phrase!=null && LanguageAcquisition.learningEnabled(p))LanguageMemory.get(p).markUsed(phrase);
    }
    static synchronized boolean learnedCall(ServerPlayer p,Vec3 origin,String expression) {
        if (!FirstWords.enabled() || !allowed(p) || suspended || !ownerMatches(p)
                || origin.distanceToSqr(p.position()) > 24*24 || !p.serverLevel().hasChunkAt(BlockPos.containing(origin))
                || !LanguageAcquisition.callingPhrases(p).contains(expression)) return false;
        var clip = repertoire.exact(expression);
        if (clip == null || !VoicePlayback.play(p,origin,preparePlayback(clip), VoicePlayback.Scope.LEARNED_ECHO, null)) return false;
        if (capture != null) { capture.packets().clear(); capture = null; }
        recordUse(p,clip); played++;
        suppressUntil = System.nanoTime() + 1_000_000_000L;
        System.out.println("[WTY ECHO] LEARNED_CALL_REPLAY | played=" + played);
        return true;
    }
    static synchronized void clearImportant(){
        repertoire.clearImportant();
        if(owner!=null){VoicePlayback.stopScope(owner,VoicePlayback.Scope.LEARNED_ECHO);
            VoicePlayback.stopScope(owner,VoicePlayback.Scope.COMPOSITION);}
    }
    static synchronized int importantStatus(ServerPlayer p){
        if(!allowed(p)||!ownerMatches(p))return 0;
        repertoire.advance(p.getServer().overworld().getGameTime());
        if(!VoiceConsent.importantAllowed(p)){tell(p,"Repertório importante não autorizado. /wty consent");return 0;}
        var memory=repertoire.important;
        tell(p,"Importantes="+memory.size()+"/"+ImportantSpeech.LIMIT+" | segundos="+memory.samples()/STORED_RATE
                +"/120 | promoções="+memory.promotions()+" | descartes="+memory.evictions());
        for(var section:LanguageLexicon.Purpose.values()){
            long count=memory.entries().stream().filter(e->e.section()==section).count();
            if(count>0)tell(p,section.name().toLowerCase(Locale.ROOT)+"="+count+"/"+ImportantSpeech.PER_SECTION);
        }
        return 1;
    }
    private static synchronized int importantList(ServerPlayer p){
        if(!allowed(p)||!ownerMatches(p)||!VoiceConsent.importantAllowed(p))return 0;
        repertoire.advance(p.getServer().overworld().getGameTime());
        tell(p,"Diagnóstico local: frases curtas reconhecidas, por seção. Podem aparecer no log do jogo.");
        for(var purpose:LanguageLexicon.Purpose.values()){
            var entries=repertoire.important.entries().stream().filter(e->e.section()==purpose).toList();
            if(entries.isEmpty())continue;
            tell(p,"["+purpose.name().toLowerCase(Locale.ROOT)+"]");
            for(var entry:entries)tell(p,entry.phrase()+" | ouvida="+entry.heard()+" | reproduzida="+entry.used());
        }
        return 1;
    }
    private static synchronized int testImportant(ServerPlayer p,LanguageLexicon.Purpose section){
        if(!allowed(p)||!ownerMatches(p)||suspended||!FirstWords.enabled()
                ||!VoiceConsent.importantAllowed(p)||!LanguageAcquisition.learningEnabled(p))return 0;
        repertoire.advance(p.getServer().overworld().getGameTime());
        var memory=repertoire.important;
        var pcm=memory.choose(Set.of(section),repertoire.previous,repertoire.clock,p.getRandom().nextInt());
        if(pcm==null)pcm=memory.choose(Set.of(section),null,repertoire.clock,0);
        if(pcm==null){tell(p,"Nenhuma fala útil reconhecida nesta seção ainda.");return 0;}
        Vec3 origin=p.position().subtract(p.getLookAngle().scale(3)).add(0,1,0);
        if(!p.serverLevel().hasChunkAt(BlockPos.containing(origin))||!VoicePlayback.play(p,origin,preparePlayback(pcm),
                VoicePlayback.Scope.LEARNED_ECHO,null))return 0;
        if(capture!=null){capture.packets().clear();capture=null;}
        recordUse(p,pcm);played++;suppressUntil=System.nanoTime()+1_000_000_000L;
        tell(p,"Reprodução de fala importante: "+section.name().toLowerCase(Locale.ROOT)+".");
        return 1;
    }
    /** Dry-run only. Never plays or marks samples used. Preserve private diagnostic boundaries. */
    static synchronized ExpressionManager.Decision planExpression(ServerPlayer p,List<String> variants,Set<String> familiar) {
        boolean eligible=allowed(p) && ownerMatches(p) && !suspended && FirstWords.enabled()
                && LanguageAcquisition.learningEnabled(p);
        if(!eligible)return ExpressionManager.plan(variants,List.of(),familiar,s->false,s->false);
        repertoire.advance(p.getServer().overworld().getGameTime());
        boolean echo=VoiceConsent.echoAllowed(p);
        boolean copy=VoiceRoles.casualCopyAllowed() && VoiceConsent.fragmentsAllowed(p) && !LanguageAcquisition.parakeet();
        // Existing composition validator remains authoritative. This preview
        // neither expands its allowlist nor changes the waveform/playback path.
        return ExpressionManager.plan(variants,List.copyOf(repertoire.recentExpressions),familiar,
                line->echo && repertoire.exact(LanguageLexicon.normalize(line)
                        .replaceAll("[^\\p{L} ]"," ").replaceAll("\\s+"," ").strip())!=null,
                line->copy && repertoire.fragments.composeDetailed(line,0)!=null);
    }

    static synchronized void clearFragments() {
        repertoire.fragments.clear();
        if (owner != null) VoicePlayback.stopScope(owner, VoicePlayback.Scope.COMPOSITION);
    }
    static synchronized int fragmentWords() { return repertoire.fragments.wordCount(); }
    static synchronized void clearLanguageTags() {
        repertoire.clearTags();
        if (owner != null) {
            VoicePlayback.stopScope(owner, VoicePlayback.Scope.LEARNED_ECHO);
            VoicePlayback.stopScope(owner, VoicePlayback.Scope.COMPOSITION);
        }
    }
    /** Only the authorized owner can hear a fictional, in-game phrase assembled from their own clips. */
    static synchronized boolean tryComposite(ServerPlayer p,Vec3 origin,String phrase) {
        // Conversation and ambient expression cannot trigger VoiceCopy.
        // Recorded montage remains available in the explicit private acoustic test.
        return VoiceRoles.casualCopyAllowed();
    }
    private static boolean playComposition(ServerPlayer p,Vec3 origin,String phrase,short[] clip,List<short[]> sources,boolean diagnostic) {
        if (clip == null || clip.length == 0 || !VoiceConsent.privateOwner(p)) return false;
        short[] prepared = preparePlayback(clip,!diagnostic);
        if (!CompositionEffect.hasSignal(prepared)) {
            System.out.println("[WTY ECHO] COMPOSITION_REJECTED | reason=EMPTY_SIGNAL");
            return false;
        }
        // Marker glitches are confined to explicit, labeled private tests.
        // Every diagnostic retains the audible electronic identifier.
        // Stable baseline: no intentional marker malfunction during validation.
        var profile = CompositionEffect.Profile.MARKED;
        var speechLevel=PlaybackLevel.measure(prepared);
        System.out.println("[WTY COPY] SPEECH_LEVEL | "+speechLevel.summary());
        short[] output = CompositionEffect.render(prepared,profile);
        // Meter and cap the complete playback, not individual words. Never boost
        // weak material automatically or change the artificial marker.
        var level=PlaybackLevel.limit(output,28000);
        if (!VoicePlayback.play(p,origin,output, VoicePlayback.Scope.COMPOSITION, null)) return false;
        lastCompositionLevel=level;
        System.out.println("[WTY ECHO] COMPOSITION_EFFECT | profile="+profile+" | samples="+output.length);
        System.out.println("[WTY ECHO] PLAYBACK_LEVEL | "+level.summary());
        if (capture != null) { capture.packets().clear(); capture = null; }
        repertoire.markCompositionUsed(sources);
        if(LanguageAcquisition.learningEnabled(p))LanguageMemory.get(p).markUsed(phrase);
        played++; suppressUntil = System.nanoTime() + 1_000_000_000L;
        System.out.println("[WTY ECHO] FRAGMENT_COMPOSITION | words="+GameVoiceWords.phrase(phrase).size()+" | played="+played);
        return true;
    }
    /** Explicit, labeled, owner-only native grammar diagnostic.
     * -1 means no available montage; 0 means blocked; 1 means playback started.
     * The command layer may request a separate original-voice line only for -1. */
    /** Independent non-speech transport diagnostic; uses no recorded material. */
    static synchronized int testSignal(ServerPlayer p) {
        if (!VoiceConsent.privateOwner(p) || !VoiceConsent.fragmentsAllowed(p)
                || !LanguageAcquisition.learningEnabled(p) || !FirstWords.enabled()) {
            tell(p,"[WTY SIGNAL] Autorize a montagem e o aprendizado para testar a saída.");
            return 0;
        }
        if (FirstWords.busy() || VoicePlayback.isPlaying(p.getUUID())) {
            tell(p,"[WTY SIGNAL] Reprodução ocupada.");
            return 0;
        }
        short[] marker=CompositionEffect.render(new short[CompositionEffect.FRAME*12],CompositionEffect.Profile.MARKED);
        if(!VoicePlayback.play(p,p.getEyePosition(),marker,VoicePlayback.Scope.COMPOSITION,null)){
            tell(p,"[WTY SIGNAL] Falha na saída do Voice Chat.");
            return 0;
        }
        if(capture!=null){capture.packets().clear();capture=null;}
        suppressUntil=System.nanoTime()+1_000_000_000L;
        tell(p,"[WTY SIGNAL] Dois tons eletrônicos de teste; nenhum áudio de voz utilizado.");
        return 1;
    }

    static synchronized int nativeExpression(ServerPlayer p, Vec3 origin, NativeGrammar.Intent intent, boolean underground) {
        if (!allowed(p) || !ownerMatches(p) || suspended || !VoiceConsent.fragmentsAllowed(p)
                || !LanguageAcquisition.learningEnabled(p) || !FirstWords.enabled()) {
            tell(p,"Teste de expressão por fragmentos indisponível. Requer mundo solo privado e autorização específica de montagem.");
            return 0;
        }
        if (origin == null || FirstWords.busy() || VoicePlayback.isPlaying(p.getUUID())
                || origin.distanceToSqr(p.position()) > 24*24
                || !p.serverLevel().hasChunkAt(BlockPos.containing(origin))) {
            tell(p,"Origem indisponível ou voz ocupada."); return 0;
        }
        repertoire.advance(p.getServer().overworld().getGameTime());
        var index = repertoire.fragments;
        int variation=p.getRandom().nextInt();
        var recorded=repertoire.recordedExpressions();
        var selected=index.availableDiagnostic(intent,underground,variation,recorded);
        if (selected == null) {
            System.out.println("[WTY EXPRESSION] FRAGMENT_UNAVAILABLE | intent=" + intent
                    + " | audio_words=" + index.wordCount());
            boolean covered=index.hasCompleteTestVocabulary() || index.nativeCoverage(intent,underground)>0;
            tell(p,"[WTY COPY] palavras de áudio="+index.wordCount()+" | motivo="+
                    (index.wordCount()==0?"SEM_FRAGMENTOS":covered?"SEM_COMBINACAO_VALIDA":"COBERTURA_INSUFICIENTE"));
            return -1;
        }
        var line=selected.line();
        tell(p,"[EFEITO ARTIFICIAL — TESTE PRIVADO] " + line.phrase());
        if (!playComposition(p,origin,line.phrase(),line.pcm(),line.sources(),true)) {
            tell(p,"Reprodução indisponível."); return 0;
        }
        if (selected.nativeGrammar()) index.markNativePlayed(line);
        else index.markTestPlayed(line.phrase());
        System.out.println("[WTY EXPRESSION] FRAGMENT_STARTED | intent=" + (selected.nativeGrammar() ? intent.name() : "EVERYDAY_TEST")
                + " | reused=" + selected.reused()
                + " | words=" + GameVoiceWords.phrase(line.phrase()).size() + " | sources=" + line.sources().size());
        return 1;
    }

    /** Manual diagnostic, using the same playback path. No TTS fallback or arbitrary text. */
    private static synchronized int testComposition(ServerPlayer p) {
        if (!allowed(p) || !ownerMatches(p) || suspended || !LanguageAcquisition.learningEnabled(p)) {
            tell(p,"Teste disponível apenas no mundo solo privado, com eco e aprendizado autorizados e Voice Chat conectado.");
            return 0;
        }
        if (!VoiceConsent.fragmentsAllowed(p)) {
            tell(p,"Montagem não autorizada. Use /wty consent.");
            return 0;
        }
        if (!FirstWords.enabled()) {
            tell(p,"Voz da entidade desligada. Use /wty consent."); return 0;
        }
        if (VoicePlayback.isPlaying(p.getUUID())) {
            tell(p,"Outro áudio está sendo reproduzido."); return 0;
        }
        Vec3 origin=p.position().subtract(p.getLookAngle().scale(3)).add(0,1,0);
        if (!p.serverLevel().hasChunkAt(BlockPos.containing(origin))) {
            tell(p,"Origem de teste indisponível."); return 0;
        }
        int variation=p.getRandom().nextInt();
        repertoire.advance(p.getServer().overworld().getGameTime());
        var recorded=repertoire.recordedExpressions();
        var candidate=repertoire.fragments.testLine(variation,recorded);
        if (candidate==null) {
            if (repertoire.fragments.testExhausted(variation,recorded)) {
                tell(p,"Todas as composições de teste disponíveis já foram ouvidas. Fale mais para liberar frases diferentes.");
                System.out.println("[WTY ECHO] COMPOSITION_TEST_EXHAUSTED | words="+repertoire.fragments.wordCount());
                return 0;
            }
            boolean complete=repertoire.fragments.hasCompleteTestVocabulary();
            String reason=complete ? "Existem palavras suficientes, mas faltam gravações distintas ou uma combinação nova."
                    : "Faltam palavras para uma frase de teste. Exemplo de palavras necessárias: "
                        +String.join(", ",repertoire.fragments.missingForTest())+".";
            tell(p,"Nenhuma composição disponível. Palavras de áudio: "+repertoire.fragments.wordCount()+". "+reason);
            System.out.println("[WTY ECHO] COMPOSITION_TEST_UNAVAILABLE | reason="
                    +(complete ? "SOURCE_OR_NOVELTY" : "WORD_COVERAGE")+" | words="+repertoire.fragments.wordCount());
            return 0;
        }
        if (!playComposition(p,origin,candidate.phrase(),candidate.pcm(),candidate.sources(),true)) {
            tell(p,"Composição disponível, mas reprodução indisponível."); return 0;
        }
        repertoire.fragments.markTestPlayed(candidate.phrase());
        tell(p,"[EFEITO ARTIFICIAL — TESTE PRIVADO] "+candidate.phrase()+" | fragmentos próprios autorizados, sem voz sintetizada.");
        System.out.println("[WTY ECHO] COMPOSITION_TEST_STARTED | words="+GameVoiceWords.phrase(candidate.phrase()).size());
        return 1;
    }
    static WordBank wordBank(ServerPlayer p) {
        return new WordBank(p.getServer().getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT)
                .resolve("wty-voices").resolve(p.getUUID().toString()));
    }
    static synchronized int saveWords(ServerPlayer p) {
        if (!VoiceConsent.privateOwner(p) || !VoiceConsent.fragmentsAllowed(p)
                || !LanguageAcquisition.learningEnabled(p)) {
            tell(p,"[WTY PALAVRAS] Autorize a montagem e o aprendizado primeiro (/wty consent).");
            return 0;
        }
        try { wordBank(p).enable(); }
        catch (java.io.IOException e) { tell(p,"[WTY PALAVRAS] Não foi possível criar o arquivo."); return 0; }
        tell(p,"[WTY PALAVRAS] A partir de agora suas palavras ficam salvas neste mundo. /wty palavras apagar remove tudo.");
        return 1;
    }
    /** Always available to the player: it only reads or deletes their own recordings. */
    static synchronized int wordStatus(ServerPlayer p) {
        try {
            var bank=wordBank(p);
            tell(p,bank.enabled() ? "[WTY PALAVRAS] Salvas: "+bank.words().size() : "[WTY PALAVRAS] Salvamento desligado.");
            return 1;
        } catch (java.io.IOException e) { tell(p,"[WTY PALAVRAS] Não foi possível ler."); return 0; }
    }
    static synchronized int eraseWords(ServerPlayer p) {
        try {
            wordBank(p).erase();
            VoicePlayback.stopScope(p.getUUID(),VoicePlayback.Scope.COMPOSITION);
            tell(p,"[WTY PALAVRAS] Suas palavras salvas foram apagadas.");
            return 1;
        } catch (java.io.IOException e) { tell(p,"[WTY PALAVRAS] Falha ao apagar."); return 0; }
    }
    /** Owner-only: any sentence built from words the owner has already said. */
    static synchronized int sayWords(ServerPlayer p,String sentence) {
        if (!allowed(p) || !ownerMatches(p) || suspended || !VoiceConsent.fragmentsAllowed(p)
                || !LanguageAcquisition.learningEnabled(p) || !FirstWords.enabled()) {
            tell(p,"[WTY COPY] Requer mundo solo privado, Voice Chat conectado e montagem autorizada (/wty consent).");
            return 0;
        }
        if (FirstWords.busy() || VoicePlayback.isPlaying(p.getUUID())) {
            tell(p,"[WTY COPY] Reprodução ocupada."); return 0;
        }
        var words=GameVoiceWords.freeWords(sentence);
        if (words.isEmpty()) { tell(p,"[WTY COPY] Use de 2 a 12 palavras, sem números."); return 0; }
        repertoire.advance(p.getServer().overworld().getGameTime());
        var index=repertoire.fragments;
        try {
            var bank=wordBank(p);
            if (bank.enabled()) index=bank.indexFor(words);
        } catch (java.io.IOException e) { tell(p,"[WTY COPY] Não foi possível ler as palavras salvas."); }
        var candidate=index.composeFree(sentence,p.getRandom().nextInt());
        if (candidate==null) {
            var available=index;
            var missing=words.stream().distinct().filter(w -> !available.has(w)).toList();
            tell(p,"[WTY COPY] "+(missing.isEmpty()
                    ? "Falta uma segunda gravação diferente ou a frase ficou longa."
                    : "Faltam: "+String.join(", ",missing)));
            return 0;
        }
        if (!playComposition(p,p.getEyePosition(),sentence,candidate.pcm(),candidate.sources(),true)) {
            tell(p,"[WTY COPY] Reprodução indisponível."); return 0;
        }
        tell(p,"[EFEITO ARTIFICIAL — TESTE PRIVADO] "+sentence);
        return 1;
    }
    /** Owner-only test of one fixed confrontation line. number 0 picks any line that can be assembled. */
    static synchronized int testConfrontation(ServerPlayer p,int number) {
        if (!allowed(p) || !ownerMatches(p) || suspended || !VoiceConsent.fragmentsAllowed(p)
                || !LanguageAcquisition.learningEnabled(p) || !FirstWords.enabled()) {
            tell(p,"[WTY COPY] Requer mundo solo privado, Voice Chat conectado e montagem autorizada (/wty consent).");
            return 0;
        }
        if (FirstWords.busy() || VoicePlayback.isPlaying(p.getUUID())) {
            tell(p,"[WTY COPY] Reprodução ocupada."); return 0;
        }
        repertoire.advance(p.getServer().overworld().getGameTime());
        var lines=VoiceRoles.CONFRONTATION_LINES;
        var index=repertoire.fragments;
        try {
            var bank=wordBank(p);
            if (bank.enabled()) index=bank.indexFor(lines.stream().flatMap(l->GameVoiceWords.phrase(l).stream()).toList());
        } catch (java.io.IOException e) { tell(p,"[WTY COPY] Não foi possível ler as palavras salvas."); }
        int variation=p.getRandom().nextInt();
        int count=number==0 ? lines.size() : 1;
        int first=number==0 ? Math.floorMod(variation,lines.size()) : number-1;
        for (int i=0;i<count;i++) {
            String line=lines.get((first+i)%lines.size());
            var candidate=index.composeDetailed(line,variation);
            if (candidate==null) continue;
            if (!playComposition(p,p.getEyePosition(),line,candidate.pcm(),candidate.sources(),true)) {
                tell(p,"[WTY COPY] Reprodução indisponível."); return 0;
            }
            tell(p,"[EFEITO ARTIFICIAL — TESTE PRIVADO] "+line);
            return 1;
        }
        for (int i=0;i<count;i++) {
            int at=(first+i)%lines.size();
            var missing=index.missingWords(lines.get(at));
            tell(p,(at+1)+". "+lines.get(at)+" | "+(missing.isEmpty()
                    ? "palavras ok, falta uma segunda gravação diferente ou a frase ficou longa"
                    : "faltam: "+String.join(", ",missing)));
        }
        return 0;
    }
    static short[] effect(short[] input) {
        int end = Math.min(input.length, MAX_SAMPLES);
        short[] result = new short[((end + 959) / 960) * 960];
        for (int i = 0; i < end; i++) {
            double dry = input[i] * .90;
            double wet = i >= 2400 ? input[i - 2400] * .07 : 0;
            result[i] = (short)Math.max(Short.MIN_VALUE, Math.min(Short.MAX_VALUE, dry + wet));
        }
        return result;
    }
    /** Smooth clip boundaries and attenuate excessive peaks, without pitch shifting. */
    static short[] preparePlayback(short[] stored) {
        return preparePlayback(stored,true);
    }
    static short[] preparePlayback(short[] stored,boolean addEcho) {
        short[] expanded=expand(stored);
        short[] pcm=addEcho ? effect(expanded)
                : Arrays.copyOf(expanded,((expanded.length+959)/960)*960);
        int actual = Math.min(stored.length * 3, pcm.length);
        int peak = 0;
        for (int i = 0; i < actual; i++) peak = Math.max(peak, Math.abs((int)pcm[i]));
        double gain = peak > 28000 ? 28000.0 / peak : 1.0;
        int fadeIn = Math.min(480, actual / 2);
        int fadeOut = quietTailFade(pcm, actual, peak);
        for (int i = 0; i < actual; i++) {
            double start = fadeIn == 0 ? 1.0 : Math.min(1.0, i / (double)fadeIn);
            double end = fadeOut == 0 ? 1.0 : Math.min(1.0, (actual - 1 - i) / (double)fadeOut);
            // Raised cosine removes clicks without changing playback speed or dropping syllables.
            end = .5 - .5 * Math.cos(Math.PI * end);
            pcm[i] = (short)(pcm[i] * gain * Math.min(start,end));
        }
        return pcm;
    }
    /** Find a quiet final region, otherwise fade the full tail of a loud/capped clip. */
    static int quietTailFade(short[] pcm, int actual, int peak) {
        int max = Math.min(9600, actual / 2); // at most 200 ms
        int min = Math.min(1920, max);       // at least 40 ms when available
        if (max <= 0) return 0;
        double quiet = Math.max(180.0, peak * .10);
        int quietTail = 0;
        for (int end = actual; end > actual-max; ) {
            int begin = Math.max(actual-max,end-480);
            double sum = 0;
            for (int i=begin;i<end;i++) sum += (double)pcm[i]*pcm[i];
            if (Math.sqrt(sum/(end-begin)) > quiet) break;
            quietTail += end-begin;
            end = begin;
        }
        return quietTail >= min ? Math.min(max,quietTail) : Math.min(max,5760);
    }

    /** DREAD reuses only a whole recognized gameplay recording from this private owner. */
    static synchronized void clearDreadTags(){repertoire.dreadTags.clear();}
    /** Only the existing already-authorized session's transient end-of-speech timing.
     * No additional capture, text recognition, analysis or persistent speech log. */
    static synchronized boolean nearReplyReady(ServerPlayer p){
        if(!allowed(p)||!ownerMatches(p)||suspended||capture!=null||lastPacket==0||VoicePlayback.isPlaying(p.getUUID()))return false;
        long elapsed=System.nanoTime()-lastPacket;
        return elapsed>=700_000_000L&&elapsed<=5_000_000_000L;
    }
    static synchronized boolean dreadQuiet(ServerPlayer p){
        return !ownerMatches(p)||capture==null&&pending.isEmpty()&&!DECODING.get()
                &&(lastPacket==0||System.nanoTime()-lastPacket>=12_000_000_000L);
    }
    static synchronized boolean dreadReady(ServerPlayer p,boolean manual){
        return FirstWords.enabled()&&allowed(p)&&ownerMatches(p)&&!suspended&&VoiceConsent.dreadEchoAllowed(p)
            &&!VoicePlayback.isPlaying(p.getUUID())&&(manual||dreadQuiet(p));
    }
    private static short[] dreadCandidate(long now,boolean old,boolean manual,List<String> excluded,int random){
        var options=new ArrayList<short[]>();
        for(short[] pcm:repertoire.clips){
            String tag=repertoire.dreadTags.get(pcm);
            long at=repertoire.capturedTicks.getOrDefault(pcm,-1L);
            if(!repertoire.recognizedClips.contains(pcm)||tag==null||!UnfinishedEchoRules.allowedRecording(tag)
                    ||pcm.length<DreadMemory.MIN||pcm.length>DreadMemory.MAX||excluded.contains(UnfinishedEchoRules.normalize(tag))
                    ||pcm==repertoire.previous||old&&!UnfinishedEchoRules.oldEnough(now,at,manual))continue;
            options.add(pcm);
        }
        return options.isEmpty()?null:options.get(Math.floorMod(random,options.size()));
    }
    static synchronized boolean dreadHasSample(ServerPlayer p,boolean manual){
        if(!dreadReady(p,manual))return false;
        long now=p.getServer().overworld().getGameTime();var memory=DreadMemory.get(p);
        return memory.choose(now,manual,false,0)!=null||dreadCandidate(now,false,manual,memory.recent(),0)!=null;
    }
    static synchronized boolean pinDread(ServerPlayer p,int slot){
        if(!dreadReady(p,true))return false;
        var it=repertoire.clips.descendingIterator();
        while(it.hasNext()){
            short[] pcm=it.next();String tag=repertoire.dreadTags.get(pcm);
            if(repertoire.recognizedClips.contains(pcm)&&UnfinishedEchoRules.allowedRecording(tag)
                    &&pcm.length>=DreadMemory.MIN&&pcm.length<=DreadMemory.MAX){
                long now=p.getServer().overworld().getGameTime();
                return DreadMemory.get(p).pin(slot,tag,now,pcm);
            }
        }
        return false;
    }
    static synchronized boolean playDread(ServerPlayer p,Vec3 origin,UnfinishedEchoRules.Kind kind,boolean manual){
        if(!dreadReady(p,manual)||!p.serverLevel().hasChunkAt(BlockPos.containing(origin)))return false;
        var memory=DreadMemory.get(p);long now=p.getServer().overworld().getGameTime();
        boolean old=kind==UnfinishedEchoRules.Kind.MEMORY_ECHO;
        int roll=p.getRandom().nextInt();
        DreadMemory.Clip pinned=memory.choose(now,manual,old,roll);
        short[] source=dreadCandidate(now,old,manual,memory.recent(),roll);
        boolean archived=pinned!=null&&(source==null||old||Math.floorMod(roll,3)==0);
        if(!archived&&source==null)return false;
        String tag=archived?pinned.tag():repertoire.dreadTags.get(source);
        short[] pcm=archived?pinned.pcm():source;
        // No transcription to TTS, no voice cloning, no concatenation of independently spoken words.
        short[] output=DreadAudioShape.render(preparePlayback(pcm),kind,roll);
        if(output.length==0||!VoicePlayback.play(p,origin,output,VoicePlayback.Scope.DREAD_ECHO,null))return false;
        if(capture!=null){capture.packets().clear();capture=null;}
        if(!archived)recordUse(p,source);
        memory.used(tag);played++;suppressUntil=System.nanoTime()+1_000_000_000L;
        return true;
    }

    /** Called only from an already validated natural presence source. */
    public static synchronized boolean tryNatural(ServerPlayer p, Vec3 origin) {
        return tryNatural(p,origin,null);
    }
    public static synchronized boolean tryNatural(ServerPlayer p, Vec3 origin,
            java.util.function.Supplier<Vec3> movingSource) {
        if (!FirstWords.enabled() || !allowed(p) || !ownerMatches(p)) return false;
        if (repertoire.size() == 0 || VoicePlayback.isPlaying(owner)) return false;
        long now = p.getServer().overworld().getGameTime();
        if (now < nextEcho || origin.distanceToSqr(p.position()) > 24 * 24
                || !p.serverLevel().hasChunkAt(BlockPos.containing(origin))) return false;
        nextEcho = now + 300;
        if (p.getRandom().nextInt(4) != 0 || !play(p, origin, true, movingSource)) return false;
        nextEcho = now + 1800 + p.getRandom().nextInt(1801);
        System.out.println("[WTY ECHO] NATURAL_REPLAY | played=" + played);
        return true;
    }
    private static boolean play(ServerPlayer p, Vec3 origin, boolean contextual) {
        return play(p,origin,contextual,null);
    }
    private static boolean play(ServerPlayer p, Vec3 origin, boolean contextual,
            java.util.function.Supplier<Vec3> movingSource) {
        int choices = repertoire.choices();
        if (choices == 0) return false;
        short[] clip = null;
        if (contextual) {
            var purposes = EnumSet.of(LanguageLexicon.Purpose.CALL, LanguageLexicon.Purpose.QUESTION);
            if (!p.serverLevel().canSeeSky(p.blockPosition()) && p.getY() < p.serverLevel().getSeaLevel())
                purposes.add(LanguageLexicon.Purpose.DISCOVERY);
            clip = repertoire.chooseContextual(purposes,p.getRandom().nextInt());
        }
        if (clip == null) clip = contextual ? repertoire.chooseVaried(p.getRandom().nextInt())
                : repertoire.choose(p.getRandom().nextInt(choices));
        if (clip == null || !VoicePlayback.play(p, origin, preparePlayback(clip), VoicePlayback.Scope.ECHO,
                clip.length >= STORED_RATE*2 ? movingSource : null)) return false;
        if (capture != null) { capture.packets().clear(); capture = null; }
        recordUse(p,clip); played++;
        suppressUntil = System.nanoTime() + 1_000_000_000L;
        return true;
    }
    private static synchronized int test(ServerPlayer p) {
        if (!allowed(p) || !ownerMatches(p)) {
            tell(p, "Escuta indisponível ou não autorizada. Use /wty consent em um mundo solo privado."); return 0;
        }
        if (repertoire.size() == 0) {
            tell(p, "Nenhuma fala aceita ainda. Fale e aguarde a filtragem."); return 0;
        }
        if (VoicePlayback.isPlaying(owner)) {
            tell(p, "Outro áudio está sendo reproduzido."); return 0;
        }
        Vec3 origin = p.position().subtract(p.getLookAngle().scale(3)).add(0, 1, 0);
        if (!p.serverLevel().hasChunkAt(BlockPos.containing(origin))) return 0;
        boolean result = play(p, origin, false);
        tell(p, result ? "Eco de teste." : "Áudio ocupado ou indisponível.");
        return result ? 1 : 0;
    }
    /** Replay one unchanged, recognized recording as a clearly identified self-echo. */
    static synchronized int playRamArchive(ServerPlayer p,int slot) {
        if(!allowed(p)||!ownerMatches(p)||suspended||!VoiceConsent.ramArchiveAllowed(p)
                ||FirstWords.busy()||VoicePlayback.isPlaying(p.getUUID()))return 0;
        var pcm=RamSpeechArchive.read(p,slot);
        if(pcm==null){tell(p,"Cache RAM indisponível ou categoria vazia.");return 0;}
        var origin=VoiceRuntime.source(p);
        if(origin==null)return 0;
        var output=CompositionEffect.render(preparePlayback(pcm),CompositionEffect.Profile.MARKED);
        tell(p,"[REPRODUÇÃO INTEGRAL IDENTIFICADA] Cache RAM | "+RamSpeechArchive.label(slot));
        if(!VoicePlayback.play(p,origin,output,VoicePlayback.Scope.RAM_ARCHIVE,null))return 0;
        if(capture!=null){capture.packets().clear();capture=null;}
        suppressUntil=System.nanoTime()+1_000_000_000L;
        return 1;
    }
    static synchronized int saveWholeArchive(ServerPlayer p,int slot) {
        if(!allowed(p)||!ownerMatches(p)||suspended||!VoiceConsent.localArchiveAllowed(p)
                ||!LanguageAcquisition.learningEnabled(p))return 0;
        // Manual snapshot only. No transcript, fragment spans, or automatic indexing.
        var pcm=repertoire.newestRecognized();
        if(pcm==null){tell(p,"Nenhuma gravação integral reconhecida nesta sessão.");return 0;}
        var archive=WholeSpeechArchive.get(p);
        if(!archive.put(slot,pcm)){tell(p,"Gravação não salva: formato, duração ou nível incompatível.");return 0;}
        tell(p,"Gravação integral salva no espaço "+(slot+1)+" | "+PlaybackLevel.measure(pcm).summary());
        return 1;
    }
    static synchronized int playWholeArchive(ServerPlayer p,int slot) {
        if(!allowed(p)||!ownerMatches(p)||suspended||!VoiceConsent.localArchiveAllowed(p)
                ||FirstWords.busy()||VoicePlayback.isPlaying(p.getUUID()))return 0;
        var pcm=WholeSpeechArchive.get(p).copy(slot);
        if(pcm==null){tell(p,"Espaço vazio ou arquivo indisponível.");return 0;}
        var origin=VoiceRuntime.source(p);
        if(origin==null)return 0;
        tell(p,"[REPRODUÇÃO INTEGRAL IDENTIFICADA] Arquivo local "+(slot+1));
        if(!VoicePlayback.play(p,origin,preparePlayback(pcm),VoicePlayback.Scope.WHOLE_ARCHIVE,null))return 0;
        if(capture!=null){capture.packets().clear();capture=null;}
        suppressUntil=System.nanoTime()+1_000_000_000L;
        return 1;
    }
    static synchronized int testRecognized(ServerPlayer p) {
        return testRecognized(p,null);
    }
    /** Explicit self-echo test, never an autonomous invitation or third-party playback. */
    static synchronized int testRecognized(ServerPlayer p,VoiceRoles.EchoCategory category) {
        if (!allowed(p) || !ownerMatches(p) || suspended || !VoiceConsent.echoAllowed(p)
                || !LanguageAcquisition.learningEnabled(p) || !FirstWords.enabled()) {
            tell(p,"Requer escuta e aprendizado autorizados no mundo solo privado."); return 0;
        }
        if (VoicePlayback.isPlaying(p.getUUID()) || FirstWords.busy()) {
            tell(p,"Voz ocupada."); return 0;
        }
        repertoire.advance(p.getServer().overworld().getGameTime());
        var pcm = category==null ? repertoire.newestRecognized()
                : repertoire.chooseContextual(category.purposes,p.getRandom().nextInt());
        if (pcm == null) {
            tell(p,category==null?"Nenhuma gravação reconhecida nesta sessão. Fale normalmente pelo Voice Chat.":"Nenhuma gravação nova disponível nesta categoria."); return 0;
        }
        var origin = VoiceRuntime.source(p);
        if (origin == null) origin=p.getEyePosition();
        tell(p,"[ECO IDENTIFICADO] Reprodução integral da sua própria gravação, sem frase nova."+(category==null?"":" Categoria: "+category.name()));
        if (!VoicePlayback.play(p,origin,preparePlayback(pcm),VoicePlayback.Scope.LEARNED_ECHO,null)) return 0;
        if (capture != null) { capture.packets().clear(); capture = null; }
        recordUse(p,pcm); played++; suppressUntil=System.nanoTime()+1_000_000_000L;
        System.out.println("[WTY ECHO] RECOGNIZED_REPLAY | samples=" + pcm.length + " | retained=" + repertoire.recognizedCount());
        return 1;
    }
    /** Count recognized whole recordings by existing intent tags. No new audio is stored. */
    static synchronized int roleStatus(ServerPlayer p){
        if(!allowed(p)||!ownerMatches(p)||!LanguageAcquisition.learningEnabled(p))return 0;
        repertoire.advance(p.getServer().overworld().getGameTime());
        for(var category:VoiceRoles.EchoCategory.values()){
            long count=repertoire.tags.entrySet().stream()
                    .filter(e->repertoire.retains(e.getKey())&&category.purposes.contains(e.getValue())).count();
            tell(p,"[ECHO] "+category.name().toLowerCase(Locale.ROOT)+"="+count);
        }
        tell(p,"[COPY] diagnóstico privado de montagem; falas de eventos ainda não habilitadas.");
        return 1;
    }
    static synchronized int status(ServerPlayer p) {
        long bytes = repertoire.samples() * 2L;
        tell(p, ownerMatches(p) ? "Escuta ON | fase=" + (suspended ? "SUSPENDED" : capture != null ? "CAPTURING" : DECODING.get() ? "FILTERING" : "IDLE")
                + " | amostras=" + repertoire.size() + " | segundos=" + repertoire.samples() / STORED_RATE
                + "/1200 | PCM=" + bytes / 1024 + " KiB | aceitas=" + accepted
                + " | descartadas=" + rejected + " | fila=" + pending.size()
                + " | sobrecarga=" + overloaded + " | quadros inválidos=" + invalidFrames + " | reproduções=" + played
                + " | gravações reconhecidas=" + repertoire.recognizedCount()
                + " | palavras de áudio=" + repertoire.fragments.wordCount()
                + " | importantes="+repertoire.important.size()+" | segundos importantes="+repertoire.important.samples()/STORED_RATE : "Eco OFF.");
        if(ownerMatches(p) && lastCompositionLevel!=null) tell(p,"Última montagem | "+lastCompositionLevel.summary());
        if(ownerMatches(p) && lastCaptureLevel!=null) {
            tell(p,"Última captura (PCM recebido) | "+lastCaptureLevel.summary());
            tell(p,"Diagnóstico de entrada | amostras medidas="+captureMeterCount
                    +" | RMS médio="+Math.round(captureRmsSum/Math.max(1,captureMeterCount))
                    +" | capturas com saturação="+captureClippedCount);
        }
        return 1;
    }
    private static void tell(ServerPlayer p, String s) { p.sendSystemMessage(Component.literal("[WTY ECHO] " + s)); }
    private static synchronized void forget(UUID id) { if (id.equals(owner)) clear(); }
    public static synchronized void clear() {
        if (owner != null) { LanguageAcquisition.clear(); VoicePlayback.stopAll(); }
        epoch++; owner = null; ownerWorld = null; suspended = false;
        if (capture != null) capture.packets().clear();
        capture = null;
        pending.forEach(sample -> sample.packets().clear());
        pending.clear(); repertoire.clear();
        nextEcho = lastPacket = suppressUntil = accepted = rejected = played = overloaded = invalidFrames = 0;
        lastCompositionLevel=null;
        lastCaptureLevel=null;
        captureMeterCount=captureClippedCount=0;
        captureRmsSum=0;
    }
}
