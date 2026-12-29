package wasthatyou.voice;

import com.google.gson.JsonParser;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

/** Explicit private-world opt-in, independent of replay. No audio or text sent to external services. */
public final class LanguageAcquisition {
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(r -> {
        var t = new Thread(r,"wty-language"); t.setDaemon(true); return t;
    });
    private static final ScheduledThreadPoolExecutor WATCHDOG = new ScheduledThreadPoolExecutor(1, r -> {
        var t = new Thread(r,"wty-language-timeout"); t.setDaemon(true); return t;
    });
    static { WATCHDOG.setRemoveOnCancelPolicy(true); }
    private static final Set<String> RECOGNITION_REASONS = Set.of(
            "ACCEPTED", "NO_SEGMENTS", "NO_SPEECH", "LOW_CONFIDENCE", "BLANK_TEXT");
    static boolean parakeet() {
        return "parakeet".equals(System.getProperty("wasthatyou.voice.recognizer", "whisper"));
    }
    private static final AtomicBoolean BUSY = new AtomicBoolean();
    // Recognition worker and server-thread result delivery are separate stages.
    private static volatile long pendingResultEpoch=-1;
    private static boolean recognizerBusy(){return BUSY.get()||pendingResultEpoch!=-1;}
    private static UUID owner;
    private static MinecraftServer world;
    private static Process process;
    private static BufferedReader reader;
    private static DataOutputStream writer;
    private static long epoch, nextSample, nextStudy, lastAudioOffer;
    private static boolean studying;
    private static boolean preferLexicalAfterContextFailure;
    private static int studies, studyFailures, consecutiveStudyFailures;
    private static int recognized, failed, skippedCadence, skippedBusy, attempts, emptyResults, filteredResults, alignedWords, skippedCpu;
    private static long lastRecognitionMs;
    private static final RecognitionMetrics metrics = new RecognitionMetrics();
    private static boolean initialized, talkAllowed;
    private static long listeningToken, tokenSequence, listenFrom, listenUntil, replyTokenInFlight;
    private static String heard;
    private static long dialogueTestToken;
    private static VoiceMind.Session dialogueSession;
    private static int dialogueTurns;
    private LanguageAcquisition() {}
    @FunctionalInterface interface ClipTag { void accept(LanguageLexicon.Purpose purpose,String expression,List<GameVoiceWords.Span> spans,String dreadGameTag); }

    public static synchronized void initialize() {
        if (initialized) return; initialized = true;
        ServerTickEvents.END_SERVER_TICK.register(LanguageAcquisition::tickStudy);
        ServerTickEvents.END_SERVER_TICK.register(LanguageAcquisition::tickDialogueTest);
    }
    static synchronized int startDialogueTest(ServerPlayer p) {
        if (!conversationEnabled(p)) {
            tell(p,"Teste de diálogo requer autorização de conversa no mundo solo privado.");
            return 0;
        }
        if (listeningToken != 0 || FirstWords.busy()) {
            tell(p,"Já existe uma escuta ou teste de voz em andamento.");
            return 0;
        }
        dialogueTestToken = listen(p);
        if (dialogueTestToken == 0) return 0;
        dialogueSession = new VoiceMind.Session();
        tell(p,"[DIÁLOGO TEXTUAL] Fale normalmente pelo Voice Chat. Até três respostas pelo chat; 15 segundos por turno. /wty cancel encerra.");
        return 1;
    }
    static synchronized int cancelDialogueTest(ServerPlayer p) {
        if (!ownerMatches(p) || dialogueTestToken == 0) return 0;
        closeListening(dialogueTestToken);
        tell(p,"Teste de diálogo cancelado.");
        return 1;
    }
    private static synchronized void tickDialogueTest(MinecraftServer server) {
        if (dialogueTestToken == 0 || world != server) return;
        long token = dialogueTestToken;
        var player = server.getPlayerList().getPlayer(owner);
        if (player == null || token != listeningToken || !conversationEnabled(player)) {
            closeListening(token);
            dialogueTestToken = 0;
            return;
        }
        String reply = takeReply(player,token);
        if (reply != null) {
            var session = dialogueSession;
            if (session == null) { closeListening(token); return; }
            var turn = session.respond(reply,LanguageMemory.get(player).lexicon);
            dialogueTurns++;
            closeListening(token);
            player.sendSystemMessage(Component.literal("[WTY — TESTE TEXTUAL] " + turn.text()));
            System.out.println("[WTY TALK] TEXT_REPLY | purpose=" + turn.input().purpose()
                    + " | known=" + turn.input().knownWords() + "/" + turn.input().totalWords()
                    + " | certainty=" + turn.input().certainty()
                    + " | turn=" + session.turns() + " | ended=" + turn.ended());
            if (!turn.ended()) {
                dialogueTestToken = listen(player);
                if (dialogueTestToken != 0) dialogueSession = session;
            }
        } else if (System.nanoTime() > listenUntil
                + (replyInFlight(player,token) ? TimeUnit.SECONDS.toNanos(30) : 0)) {
            closeListening(token);
            tell(player,"[DIÁLOGO TEXTUAL] Nenhuma fala reconhecida no intervalo.");
            System.out.println("[WTY TALK] TEST_TIMEOUT");
        }
    }

    /** Study when recognition has been idle for a few seconds. Never triggers speech. */
    private static synchronized void tickStudy(MinecraftServer server) {
        if (owner == null || world != server || recognizerBusy() || studying || FirstWords.busy() || listeningToken != 0
                || (lastAudioOffer != 0 && System.nanoTime() - lastAudioOffer < TimeUnit.SECONDS.toNanos(8))
                || server.overworld().getGameTime()%40 != 0
                || System.nanoTime() < nextSample + TimeUnit.SECONDS.toNanos(3)) return;
        var p = server.getPlayerList().getPlayer(owner);
        if (p != null && usable(p) && System.nanoTime()>=nextStudy) {
            // Alternate contextual and existing lexical studies under the same admission gate.
            boolean lexicalAvailable=LanguageMemory.get(p).lexicon.nextStudy().isPresent();
            boolean contextFirst=!preferLexicalAfterContextFailure && studies%2==0;
            if((contextFirst || !lexicalAvailable) && studyContext(p))return;
            preferLexicalAfterContextFailure=false;
            study(p,LocalLanguageModel::submit);
        }
    }
    private static synchronized int requestStudy(ServerPlayer p) {
        if (!ownerMatches(p) || !usable(p)) { tell(p,"Autorize o aprendizado de voz primeiro."); return 0; }
        if (recognizerBusy() || studying) { tell(p,"Reconhecimento ou estudo em andamento."); return 0; }
        if (System.nanoTime()<nextStudy) { tell(p,"Estudo em intervalo de recuperação; consulte o status."); return 0; }
        study(p,LocalLanguageModel::submit);
        tell(p,studying?"Estudo local solicitado: "+LocalLanguageModel.MODEL
                :"Sem expressão elegível ou recurso disponível neste momento.");
        return studying?1:0;
    }
    private static boolean usable(ServerPlayer p) {
        if (!VoiceConsent.privateOwner(p) || !p.isAlive() || p.isSpectator()) return false;
        var api = WTYVoicePlugin.getServerApi();
        var c = api == null ? null : api.getConnectionOf(p.getUUID());
        return c != null && c.isConnected() && !c.isDisabled() && !c.isInGroup();
    }
    private static synchronized int enable(ServerPlayer p) {
        if (!usable(p)) { tell(p,"Disponível apenas no seu mundo solo privado com Voice Chat conectado."); return 0; }
        if (!VoiceConsent.preference(p, VoiceConsent.Feature.LANGUAGE, true)) {
            tell(p, "Autorize /wty consent primeiro e verifique a preferência deste mundo.");
            return 0;
        }
        return restoreAuthorized(p, false) ? 1 : 0;
    }
    static synchronized boolean restoreAuthorized(ServerPlayer p,boolean conversation) {
        if (!usable(p)) return false;
        if (!ownerMatches(p)) { clear(); owner = p.getUUID(); world = p.getServer();
            nextStudy=System.nanoTime()+TimeUnit.SECONDS.toNanos(8);
            // Scope is explained in the permissions screen.
        }

        talkAllowed=conversation;
        return true;
    }
    static int disable(ServerPlayer p, boolean erase) {
        if (!VoiceConsent.privateOwner(p)) return 0;
        VoiceConsent.preference(p, VoiceConsent.Feature.LANGUAGE, false);
        synchronized (LanguageAcquisition.class) { if (ownerMatches(p)) clear(); }
        VoiceEcho.clearLanguageTags();
        if (erase && !LanguageMemory.get(p).erase()) { tell(p,"Formato de memória incompatível."); return 0; }
        tell(p,erase ? "Vocabulário apagado; aprendizado desligado." : "Aprendizado desligado; vocabulário preservado.");
        return 1;
    }
    private static synchronized int talk(ServerPlayer p,boolean enabled) {
        if (!VoiceConsent.privateOwner(p)) return 0;
        if (enabled && (!ownerMatches(p) || !usable(p))) {
            tell(p,"Autorize primeiro a voz e o aprendizado em /wty consent."); return 0;
        }
        if (!VoiceConsent.preference(p, VoiceConsent.Feature.TALK, enabled) && enabled) {
            tell(p, "A preferência deste mundo não autoriza conversa.");
            return 0;
        }
        if (!enabled && talkAllowed) FirstWords.clearLanguageContext();
        talkAllowed = enabled; closeListening(0);
        tell(p, enabled ? "Conversas autorizadas nesta sessão. Respostas de voz podem ser interpretadas localmente durante breves diálogos; não fale dados pessoais. /wty consent deny encerra. O aprendizado textual separado continua conforme /wty memory."
                : "Conversas desligadas e resposta temporária descartada.");
        return 1;
    }
    static synchronized long sessionGeneration(){return epoch;}
    static synchronized boolean learningEnabled(ServerPlayer p) { return ownerMatches(p) && usable(p); }
    static synchronized boolean idleForTextTest(ServerPlayer p) {
        return learningEnabled(p) && !recognizerBusy() && !studying && !FirstWords.busy() && listeningToken==0
                && (lastAudioOffer==0 || System.nanoTime()-lastAudioOffer>=TimeUnit.SECONDS.toNanos(8));
    }
    static synchronized boolean idleForSpeech(ServerPlayer p) {
        return learningEnabled(p) && !recognizerBusy() && !studying && listeningToken == 0
                && lastAudioOffer != 0 && System.nanoTime() - lastAudioOffer >= TimeUnit.SECONDS.toNanos(12);
    }
    public static synchronized boolean conversationEnabled(ServerPlayer p) {
        return talkAllowed && ownerMatches(p) && usable(p);
    }
    public static synchronized long listen(ServerPlayer p) {
        if (!conversationEnabled(p)) return 0;
        listeningToken = ++tokenSequence; heard = null;
        listenFrom = System.nanoTime(); listenUntil = listenFrom + TimeUnit.SECONDS.toNanos(15);
        return listeningToken;
    }
    public static synchronized String takeReply(ServerPlayer p,long token) {
        if (token == 0 || token != listeningToken || !conversationEnabled(p)) return null;
        String result = heard; heard = null;
        return result;
    }
    public static synchronized boolean replyInFlight(ServerPlayer p,long token) {
        return token != 0 && token == listeningToken && token == replyTokenInFlight && conversationEnabled(p);
    }
    public static synchronized void closeListening(long token) {
        if (token != 0 && token != listeningToken) return;
        listeningToken = listenFrom = listenUntil = replyTokenInFlight = 0; heard = null;
        dialogueTestToken = 0;
        dialogueSession = null;
    }
    private static boolean ownerMatches(ServerPlayer p) {
        return p.getUUID().equals(owner) && p.getServer() == world;
    }
    static synchronized int status(ServerPlayer p, boolean show) {
        if (!VoiceConsent.privateOwner(p)) return 0;
        var entries = LanguageMemory.get(p).lexicon.entries();
        tell(p,"Aprendizado " + (ownerMatches(p) ? "ON" : "OFF") + " | palavras/expressões=" + entries.size()
                + " | reconhecidas=" + recognized + " | falhas=" + failed
                + " | ignoradas por intervalo=" + skippedCadence + " | ocupação=" + skippedBusy
                + " | CPU=" + skippedCpu + " | tentativas=" + attempts + " | vazias=" + emptyResults + " | filtradas=" + filteredResults
                + " | alinhamentos validados=" + alignedWords + " | última ms=" + lastRecognitionMs
                + " | worker=" + (recognizerBusy() ? "BUSY" : "IDLE")
                + " | ASR=" + (parakeet() ? "parakeet" : "whisper")
                + " | modelo="+LocalLanguageModel.MODEL
                + " | dicionário=" + LanguageMemory.get(p).lexicon.dictionaryKnown()
                + " | hipóteses=" + LanguageMemory.get(p).lexicon.studied()
                + " | revisões pendentes=" + LanguageMemory.get(p).lexicon.pendingReviews()
                + " | significados confirmados=" + LanguageMemory.get(p).lexicon.establishedMeanings()
                + " | funções confirmadas=" + LanguageMemory.get(p).lexicon.establishedPurposes()
                + " | turnos de diálogo=" + dialogueTurns
                + " | estudos=" + studies + " | falhas semânticas=" + studyFailures + " | estudando=" + studying);
        tell(p,"Diagnóstico de reconhecimento (janela até 128 resultados): " + metrics.summary()
                + " | memória=" + entries.size() + "/" + LanguageLexicon.LIMIT);
        if (show) tell(p,"As palavras exibidas podem aparecer no log local do Minecraft. Não compartilhe esse log se contiver dados pessoais.");
        if (show) entries.stream().sorted(Comparator.comparingInt(LanguageLexicon.Entry::count).reversed()).limit(20)
                .forEach(e -> {
                    var m = LanguageMemory.get(p).lexicon.meaning(e.expression());
                    var base = NativeDictionary.lookup(e.expression());
                    String interpretation = base != null ? base.part() + " | " + base.meaning() + " | dicionário"
                            : m == null ? e.bestPurpose() + " | hipótese inicial"
                            : m.purpose() + " | " + m.gloss() + " | revisões=" + m.revisions()
                            + " | escore de evidência=" + Math.round(m.confidence()*100) + "/100"
                            + (m.usable() ? " | função e significado consistentes" : m.meaningUsable()
                            ? " | significado consistente, função incerta" : " | em estudo");
                    p.displayClientMessage(Component.literal(e.expression() + " | " + e.count() + " | " + interpretation),false);
                });
        return 1;
    }
    /** Coarse game state at acceptance, not a claim about what the utterance meant. */
    private static LanguageLexicon.Context context(ServerPlayer p) {
        if (!p.serverLevel().canSeeSky(p.blockPosition()) && p.getY() < p.serverLevel().getSeaLevel())
            return LanguageLexicon.Context.UNDERGROUND;
        if (p.getDeltaMovement().horizontalDistanceSqr() > .003) return LanguageLexicon.Context.MOVING;
        return LanguageLexicon.Context.IDLE;
    }
    public static synchronized java.util.List<String> callingPhrases(ServerPlayer p) {
        if (!ownerMatches(p) || !usable(p)) return java.util.List.of();
        return LanguageMemory.get(p).lexicon.callingPhrases();
    }
    public static synchronized String vocabulary(ServerPlayer p, boolean alone) {
        if (!ownerMatches(p) || !usable(p)) return "";
        return LanguageMemory.get(p).lexicon.prompt(alone,context(p));
    }
    /** Low-priority local semantic request sharing CPU admission with Whisper.
     * Captures bounded lexical evidence on the server thread, not raw audio/transcripts. */
    public static synchronized void study(ServerPlayer p,
            java.util.function.BiFunction<String,com.google.gson.JsonObject,CompletableFuture<String>> submit) {
        if (!ownerMatches(p) || !usable(p) || studying || recognizerBusy()) return;
        long now = System.nanoTime();
        if (now < nextStudy) return;
        var candidate = LanguageMemory.get(p).lexicon.nextStudy().orElse(null);
        if (candidate == null) { nextStudy = now + TimeUnit.SECONDS.toNanos(10); return; }
        var future = submit.apply(candidate.evidence(), SemanticStudy.schema());
        if (future == null) { nextStudy = now + TimeUnit.SECONDS.toNanos(5); return; }
        studying = true;
        nextStudy = now + TimeUnit.SECONDS.toNanos(25);
        long generation = epoch;
        var server = p.getServer(); var id = p.getUUID();
        future.whenComplete((raw,error) -> {
            SemanticStudy.Answer answer = null;
            if (error == null && raw != null) {
                try { answer = SemanticStudy.parse(raw); } catch (RuntimeException ignored) {
                    System.out.println("[WTY LANGUAGE] QWEN_RESULT | reason=INVALID_SEMANTIC_JSON");
                }
            }
            final var result = answer;
            server.execute(() -> completeStudy(server,id,generation,candidate,result));
        });
    }
    private static synchronized boolean studyContext(ServerPlayer p) {
        if(!ownerMatches(p)||!usable(p)||studying||recognizerBusy()||System.nanoTime()<nextStudy)return false;
        var lex=LanguageMemory.get(p).lexicon;
        var candidate=lex.contextual.next(lex).orElse(null);
        if(candidate==null)return false;
        var future=LocalLanguageModel.contextual(candidate.evidence(),SemanticStudy.schema());
        if(future==null){nextStudy=System.nanoTime()+TimeUnit.SECONDS.toNanos(5);return true;}
        studying=true;nextStudy=System.nanoTime()+TimeUnit.SECONDS.toNanos(25);
        long generation=epoch;var server=p.getServer();var id=p.getUUID();
        future.whenComplete((raw,error)->{
            SemanticStudy.Answer answer=null;
            if(error==null&&raw!=null)try{answer=SemanticStudy.parse(raw);}catch(RuntimeException ignored){}
            var result=answer;
            server.execute(()->completeContextStudy(server,id,generation,candidate,result));
        });
        return true;
    }
    private static synchronized void completeContextStudy(MinecraftServer server,UUID id,long generation,
            ContextualKnowledge.Candidate candidate,SemanticStudy.Answer answer){
        if(generation!=epoch||world!=server||!id.equals(owner))return;
        studying=false;
        var p=server.getPlayerList().getPlayer(id);
        if(p==null||!usable(p))return;
        if(answer==null||!LanguageMemory.get(p).applyContextStudy(candidate,answer)){
            studyFailures++;
            consecutiveStudyFailures=Math.min(4,consecutiveStudyFailures+1);
            nextStudy=System.nanoTime()+TimeUnit.SECONDS.toNanos(Math.min(300,30L<<consecutiveStudyFailures));
            // Permit regular lexical study on the next opportunity, even when
            // the model abstains on a contextual example.
            preferLexicalAfterContextFailure=true;
            return;
        }
        consecutiveStudyFailures=0;studies++;
        System.out.println("[WTY LANGUAGE] CONTEXT_STUDY_COMPLETED | count="+LanguageMemory.get(p).lexicon.contextual.size());
    }
    private static synchronized void completeStudy(MinecraftServer server, UUID id, long generation,
            SemanticStudy.Candidate candidate, SemanticStudy.Answer answer) {
        if (generation != epoch || world != server || !id.equals(owner)) return;
        studying = false;
        var p = server.getPlayerList().getPlayer(id);
        if (p == null || !usable(p)) return;
        if (answer == null || !LanguageMemory.get(p).applyStudy(candidate,answer)) {
            studyFailures++;
            consecutiveStudyFailures = Math.min(4,consecutiveStudyFailures+1);
            long backoff = answer == null ? Math.min(300,30L << consecutiveStudyFailures) : 30;
            nextStudy = System.nanoTime() + TimeUnit.SECONDS.toNanos(backoff);
            System.out.println("[WTY LANGUAGE] STUDY_UNAVAILABLE | reason=" + (answer == null ? "NO_VALID_ANSWER" : "STALE_OR_INVALID_HYPOTHESIS")
                    + " | retry_seconds=" + backoff); return;
        }
        consecutiveStudyFailures = 0;
        studies++;
        System.out.println("[WTY LANGUAGE] STUDY_COMPLETED | studies=" + studies
                + " | hypotheses=" + LanguageMemory.get(p).lexicon.studied());
    }
    /** Called only with a clip already accepted by the authorized echo pipeline. Never queues a backlog. */
    static synchronized void offer(ServerPlayer p, short[] pcm, long capturedAt, ClipTag tag) {
        if (!ownerMatches(p) || !usable(p) || pcm == null || pcm.length < 3200 || pcm.length > 96000) return;
        long now = System.nanoTime();
        lastAudioOffer = now;
        long replyToken = talkAllowed && listeningToken != 0 && heard == null
                && capturedAt >= listenFrom && capturedAt <= listenUntil ? listeningToken : 0;
        if (recognizerBusy()) { skippedBusy++; return; }
        if (replyToken == 0 && now < nextSample) { skippedCadence++; return; }
        if (!BUSY.compareAndSet(false, true)) { skippedBusy++; return; }
        nextSample = now + TimeUnit.SECONDS.toNanos(parakeet() ? 2 : 5);
        attempts++;
        if (replyToken != 0) replyTokenInFlight = replyToken;
        long generation = epoch;
        var server = p.getServer(); var id = p.getUUID(); var observed = context(p);
        short[] sample = pcm.clone();
        // Parakeet uses the consent-gated flag for timing and isolated test candidates.
        boolean align = VoiceConsent.fragmentsAllowed(p);
        long fragmentRevision = VoiceConsent.fragmentRevision();
        boolean retainWhole=VoiceConsent.ramArchiveAllowed(p);
        long ramRevision=RamSpeechArchive.revision();
        try {
            WORKER.execute(() -> recognize(server,id,generation,observed,sample,tag,replyToken,align,fragmentRevision,
                    retainWhole?pcm:null,ramRevision));
        } catch (RuntimeException e) { BUSY.set(false); if (replyTokenInFlight == replyToken) replyTokenInFlight = 0; failed++; }
    }
    private static void recognize(MinecraftServer server, UUID id, long generation,
                                  LanguageLexicon.Context observed, short[] sample, ClipTag tag,long replyToken,boolean align,long fragmentRevision,
                                  short[] wholeForRam,long ramRevision) {
        long started = System.nanoTime();
        Process active = null;
        ScheduledFuture<?> timeout = null;
        String text = null;
        List<GameVoiceWords.Span> spans = List.of();
        boolean deferred = false;
        try (var lease = wasthatyou.InferenceBudget.LOCAL.awaitWhisper(
                java.time.Duration.ofMillis(replyToken == 0 ? 1800 : 800))) {
            if (lease == null) {
                deferred = true;
                synchronized (LanguageAcquisition.class) {
                    if (generation == epoch) {
                        skippedCpu++;
                        if (replyTokenInFlight == replyToken) replyTokenInFlight = 0;
                    }
                }
                return;
            }
            active = open(generation);
            if (active == null) return;
            final Process watched = active;
            timeout = WATCHDOG.schedule(() -> watched.destroyForcibly(),45,TimeUnit.SECONDS);
            DataOutputStream out; BufferedReader in;
            synchronized (LanguageAcquisition.class) {
                if (epoch != generation || active != process) return;
                out = writer; in = reader;
            }
            out.writeInt(sample.length * 2 | (align ? 0x80000000 : 0));
            // Encode once and write a bounded block instead of thousands of individual writes.
            var bytes = java.nio.ByteBuffer.allocate(sample.length * 2).order(java.nio.ByteOrder.LITTLE_ENDIAN);
            for (short value : sample) bytes.putShort(value);
            try { out.write(bytes.array()); out.flush(); }
            finally { Arrays.fill(bytes.array(),(byte)0); }
            String raw = boundedLine(in);
            var response = JsonParser.parseString(raw).getAsJsonObject();
            if (!response.get("ok").getAsBoolean()) throw new IOException("recognizer unavailable");
            var value=response.get("text");
            if(value==null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString())
                throw new IOException("invalid recognizer text");
            String candidate=value.getAsString();
            String responseReason=response.has("reason") ? response.get("reason").getAsString() : "";
            // Explicit no-speech/low-confidence responses must never be treated
            // as successful linguistic observations, even if they include text.
            if(Set.of("NO_SEGMENTS","NO_SPEECH","LOW_CONFIDENCE","BLANK_TEXT").contains(responseReason))
                candidate="";
            text = candidate;
            if (align && !text.isBlank()) {
                var proposed = GameVoiceWords.spans(response.get("spans"),text,sample.length);
                if (!parakeet()) spans = proposed;
                else if (diagnosticCount(response,"isolated_candidates",1) == 1 && proposed.size() == 1)
                    spans = proposed;
                else if (diagnosticCount(response,"continuous_candidates",8) > 0)
                    spans = proposed.stream().filter(s -> GameVoiceWords.nativeTestWord(s.word())).limit(8).toList();
            }
            // Only bounded diagnostic categories and counts, never recognized speech.
            String reason = response.has("reason") ? response.get("reason").getAsString() : "UNKNOWN";
            if (!RECOGNITION_REASONS.contains(reason)) reason = "UNKNOWN";
            System.out.println("[WTY LANGUAGE] RECOGNITION_RESULT | reason=" + reason
                    + " | rms=" + diagnosticCount(response, "rms", 32768)
                    + " | segments=" + diagnosticCount(response, "segments", 100)
                    + " | strict=" + diagnosticCount(response, "strict", 100) + " | align=" + align
                    + " | timed=" + diagnosticCount(response, "timed_words", 200)
                    + " | confident=" + diagnosticCount(response, "confident_words", 200)
                    + " | proposed=" + diagnosticCount(response, "aligned", 20)
                    + " | validated=" + spans.size()
                    + " | timing_mode=" + diagnosticCount(response, "timing_mode", 3)
                    + " | timing_tokens=" + diagnosticCount(response, "timing_tokens", 200)
                    + " | timing_valid_segments=" + diagnosticCount(response, "timing_valid_segments", 100)
                    + " | timing_invalid_segments=" + diagnosticCount(response, "timing_invalid_segments", 100)
                    + " | single_word_segments=" + diagnosticCount(response, "single_word_segments", 100)
                    + " | isolated_candidates=" + diagnosticCount(response, "isolated_candidates", 1)
                    + " | continuous_candidates=" + diagnosticCount(response, "continuous_candidates", 8)
                    + " | inference_ms=" + diagnosticCount(response, "inference_ms", 45000));
        } catch (Exception error) {
            text=null; spans=List.of();
            synchronized (LanguageAcquisition.class) {
                if (generation == epoch && process == active) stopProcess();
            }
        } finally {
            if (timeout != null) timeout.cancel(false);
            Arrays.fill(sample,(short)0);
            if (deferred) {
                BUSY.set(false);
                return;
            }
            final String result = text;
            final var wordSpans = spans;
            final long elapsed = TimeUnit.NANOSECONDS.toMillis(System.nanoTime()-started);
            synchronized(LanguageAcquisition.class){
                if(generation!=epoch){BUSY.set(false);return;}
                pendingResultEpoch=generation;
            }
            try { server.execute(() -> {
                try {
                // Call echo only after releasing the language lock; avoid lock-order inversion.
                var p = server.getPlayerList().getPlayer(id);
                var authorizedSpans = !wordSpans.isEmpty() && p != null && fragmentRevision == VoiceConsent.fragmentRevision()
                        && VoiceConsent.fragmentsAllowed(p) ? wordSpans : List.<GameVoiceWords.Span>of();
                var purpose = finish(server,id,generation,observed,result,replyToken,elapsed,authorizedSpans.size());
                if(purpose!=null && p!=null && wholeForRam!=null && ramRevision==RamSpeechArchive.revision())
                    RamSpeechArchive.observe(p,result,wholeForRam);
                // Parakeet remains whole-clip only. DREAD may receive a strictly allowlisted game tag, never its free transcript.
                String dreadTag=p!=null&&VoiceConsent.dreadEchoAllowed(p)&&UnfinishedEchoRules.allowedRecording(result)
                    ?UnfinishedEchoRules.normalize(result):"";
                if (purpose != null && !parakeet()) {
                    String expression = LanguageLexicon.normalize(result).replaceAll("[^\\p{L} ]"," ").replaceAll("\\s+"," ").strip();
                    tag.accept(purpose, LanguageLexicon.eligible(expression) ? expression : "", authorizedSpans,dreadTag);
                } else if (purpose != null && parakeet()) {
                    // Mark a recognized whole clip for explicit self-echo diagnostics,
                    // without attaching a transcript or enabling semantic replay.
                    tag.accept(LanguageLexicon.Purpose.OTHER,"",authorizedSpans,dreadTag);
                }
                } finally {
                    synchronized(LanguageAcquisition.class){
                        if(pendingResultEpoch==generation)pendingResultEpoch=-1;
                    }
                }
            }); }
            catch(RuntimeException e){
                synchronized(LanguageAcquisition.class){
                    if(pendingResultEpoch==generation)pendingResultEpoch=-1;
                }
            }
            finally { BUSY.set(false); }
        }
    }
    private static int diagnosticCount(com.google.gson.JsonObject response, String key, int limit) {
        try { return Math.clamp(response.get(key).getAsInt(), 0, limit); }
        catch (RuntimeException absentOrInvalid) { return 0; }
    }

    private static String boundedLine(BufferedReader in) throws IOException {
        var result = new StringBuilder();
        for (int i = 0; i < 4096; i++) {
            int c = in.read();
            if (c == -1) throw new EOFException();
            if (c == '\n') return result.toString();
            result.append((char)c);
        }
        throw new IOException("response limit");
    }
    private static Process open(long generation) throws IOException {
        synchronized (LanguageAcquisition.class) {
            if (epoch != generation || owner == null) return null;
            if (process != null && process.isAlive()) return process;
            stopProcess();
        }
        Path engine = Path.of("voice-engine").toAbsolutePath().normalize();
        if (!Files.isDirectory(engine)) engine = Path.of("..","voice-engine").toAbsolutePath().normalize();
        String env = parakeet() ? "whisper-models/onnx-env" : ".venv";
        Path python = engine.resolve(env + "/Scripts/python.exe");
        if (!Files.isRegularFile(python)) python = engine.resolve(env + "/bin/python");
        Path script = engine.resolve(parakeet() ? "parakeet_worker.py" : "language_worker.py");
        if (!Files.isRegularFile(python) || !Files.isRegularFile(script)) throw new IOException("local model setup unavailable");
        String model = System.getProperty("wasthatyou.voice.whisperModel", "base");
        if (!model.equals("base") && !model.equals("small")) model = "base";
        var launch = new ProcessBuilder(python.toString(), "-B", script.toString())
                .redirectError(ProcessBuilder.Redirect.DISCARD);
        launch.environment().put("WTY_WHISPER_MODEL", model);
        Process created = launch.start();
        synchronized (LanguageAcquisition.class) {
            if (epoch != generation || owner == null) { created.destroyForcibly(); return null; }
            process = created;
            reader = new BufferedReader(new InputStreamReader(created.getInputStream(),StandardCharsets.UTF_8));
            writer = new DataOutputStream(new BufferedOutputStream(created.getOutputStream()));
            return process;
        }
    }
    private static synchronized LanguageLexicon.Purpose finish(MinecraftServer server, UUID id, long generation,
                                            LanguageLexicon.Context context, String text,long replyToken,long elapsed,int aligned) {
        if (generation != epoch || world != server || !id.equals(owner)) return null;
        if (replyTokenInFlight == replyToken) replyTokenInFlight = 0;
        var p = server.getPlayerList().getPlayer(id);
        if (p == null || !usable(p)) return null;
        lastRecognitionMs = elapsed;
        if (text == null) {
            metrics.record(RecognitionMetrics.Outcome.FAILED,elapsed);
            failed++; nextSample = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
            System.out.println("[WTY LANGUAGE] RECOGNIZER_UNAVAILABLE | check local voice-engine setup");
            return null;
        }
        if (text.isBlank()) {
            metrics.record(RecognitionMetrics.Outcome.EMPTY,elapsed);
            emptyResults++; System.out.println("[WTY LANGUAGE] EMPTY_RESULT | ms="+elapsed); return null;
        }
        if (!LanguageLexicon.validObservation(text)) {
            metrics.record(RecognitionMetrics.Outcome.FILTERED,elapsed);
            filteredResults++; System.out.println("[WTY LANGUAGE] FILTERED_RESULT | ms="+elapsed); return null;
        }
        metrics.record(RecognitionMetrics.Outcome.ACCEPTED,elapsed);
        alignedWords += aligned;
        if (replyToken != 0 && replyToken == listeningToken && talkAllowed && heard == null
                && System.nanoTime() <= listenUntil + TimeUnit.SECONDS.toNanos(30)
                && text.length() <= 160) heard = text;
        LanguageMemory.get(p).observe(text,context);
        recognized++;
        System.out.println("[WTY LANGUAGE] OBSERVATION | recognized=" + recognized
                + " | vocabulary=" + LanguageMemory.get(p).lexicon.size()
                + " | aligned=" + aligned + " | ms=" + elapsed);
        return LanguageMemory.get(p).lexicon.purposeFor(text);
    }
    private static void stopProcess() {
        if (process != null) process.destroyForcibly();
        process = null; reader = null; writer = null;
    }
    static synchronized void clear() {
        if (owner != null) FirstWords.clearLanguageContext();
        epoch++; pendingResultEpoch=-1; owner = null; world = null; nextSample = nextStudy = lastAudioOffer = 0;
        studying = false; preferLexicalAfterContextFailure=false; studies = studyFailures = consecutiveStudyFailures = dialogueTurns = 0;
        talkAllowed = false; closeListening(0);
        recognized = failed = skippedCadence = skippedBusy = attempts = emptyResults = filteredResults = alignedWords = skippedCpu = 0; lastRecognitionMs=0; metrics.clear(); stopProcess();
    }
    private static void tell(ServerPlayer p,String message) {
        p.sendSystemMessage(Component.literal("[WTY LANGUAGE] " + message));
    }
}
