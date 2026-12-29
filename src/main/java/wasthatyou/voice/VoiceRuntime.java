package wasthatyou.voice;

import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/** Voice diagnostics and opt-in fictional ambient expression. No body or world mutations. */
public final class VoiceRuntime {
    private static boolean initialized;
    private static final java.util.concurrent.atomic.AtomicLong composeGeneration=new java.util.concurrent.atomic.AtomicLong();
    private VoiceRuntime() {}

    public static void initialize() {
        if (initialized) return;
        initialized=true;
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            UnfinishedEcho.reset();
            FirstWords.reset();
            FirstWords.setEnabled(true);
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> { UnfinishedEcho.reset(); FirstWords.reset(); AmbientExpression.reset(); });
        ServerTickEvents.END_SERVER_TICK.register(UnfinishedEcho::tick);
        ServerTickEvents.END_SERVER_TICK.register(AmbientExpression::tick);
        CommandRegistrationCallback.EVENT.register((dispatcher,access,environment) ->
            dispatcher.register(Commands.literal("wty")
                .requires(source -> source.getEntity() instanceof ServerPlayer player && VoiceConsent.privateOwner(player))
                .executes(ctx -> help(ctx.getSource().getPlayerOrException()))
                .then(Commands.literal("status").executes(ctx -> {
                    var p=ctx.getSource().getPlayerOrException();
                    p.sendSystemMessage(Component.literal("[WTY] "+FirstWords.status()));
                    VoiceEcho.status(p);
                    LanguageAcquisition.status(p,false);
                    AmbientExpression.status(p);
                    RamSpeechArchive.diagnostics(p);
                    return 1;
                }))
                .then(Commands.literal("palavras")
                    .executes(ctx -> VoiceEcho.wordStatus(ctx.getSource().getPlayerOrException()))
                    .then(Commands.literal("salvar").executes(ctx -> VoiceEcho.saveWords(ctx.getSource().getPlayerOrException())))
                    .then(Commands.literal("apagar").executes(ctx -> VoiceEcho.eraseWords(ctx.getSource().getPlayerOrException()))))
                .then(Commands.literal("test")
                    .executes(ctx -> fragmentExpression(ctx.getSource().getPlayerOrException(),NativeGrammar.Intent.UNDERSTAND))
                    .then(Commands.literal("copy").executes(ctx -> fragmentExpression(ctx.getSource().getPlayerOrException(),NativeGrammar.Intent.UNDERSTAND)))
                    .then(Commands.literal("dizer")
                        .then(Commands.argument("frase",com.mojang.brigadier.arguments.StringArgumentType.greedyString())
                            .executes(ctx -> VoiceEcho.sayWords(ctx.getSource().getPlayerOrException(),
                                com.mojang.brigadier.arguments.StringArgumentType.getString(ctx,"frase")))))
                    .then(Commands.literal("falas")
                        .executes(ctx -> VoiceEcho.testConfrontation(ctx.getSource().getPlayerOrException(),0))
                        .then(Commands.argument("numero",com.mojang.brigadier.arguments.IntegerArgumentType.integer(1,VoiceRoles.CONFRONTATION_LINES.size()))
                            .executes(ctx -> VoiceEcho.testConfrontation(ctx.getSource().getPlayerOrException(),
                                com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(ctx,"numero")))))
                    .then(Commands.literal("signal").executes(ctx -> VoiceEcho.testSignal(ctx.getSource().getPlayerOrException())))
                    .then(Commands.literal("echo")
                        .executes(ctx -> VoiceEcho.testRecognized(ctx.getSource().getPlayerOrException()))
                        .then(Commands.argument("categoria",com.mojang.brigadier.arguments.StringArgumentType.word())
                            .executes(ctx -> echoCategory(ctx.getSource().getPlayerOrException(),com.mojang.brigadier.arguments.StringArgumentType.getString(ctx,"categoria")))))
                    .then(Commands.literal("roles").executes(ctx -> VoiceEcho.roleStatus(ctx.getSource().getPlayerOrException())))
                    .then(Commands.literal("dialogue").executes(ctx -> LanguageAcquisition.startDialogueTest(ctx.getSource().getPlayerOrException())))
                    .then(Commands.literal("preview").executes(ctx -> preview(ctx.getSource().getPlayerOrException(),NativeGrammar.Intent.UNDERSTAND)))
                    .then(Commands.literal("meaning").then(Commands.argument("frase",com.mojang.brigadier.arguments.StringArgumentType.greedyString())
                        .executes(ctx -> meaning(ctx.getSource().getPlayerOrException(),com.mojang.brigadier.arguments.StringArgumentType.getString(ctx,"frase")))))
                    .then(Commands.literal("compose").then(Commands.argument("frase",com.mojang.brigadier.arguments.StringArgumentType.greedyString())
                        .executes(ctx -> generate(ctx.getSource().getPlayerOrException(),com.mojang.brigadier.arguments.StringArgumentType.getString(ctx,"frase")))))
                    .then(Commands.literal("generate").then(Commands.argument("frase",com.mojang.brigadier.arguments.StringArgumentType.greedyString())
                        .executes(ctx -> generate(ctx.getSource().getPlayerOrException(),com.mojang.brigadier.arguments.StringArgumentType.getString(ctx,"frase")))))
                    .then(Commands.literal("original").executes(ctx -> synthesisPaused(ctx.getSource().getPlayerOrException()))))
                .then(Commands.literal("cancel").executes(ctx -> {
                    var p=ctx.getSource().getPlayerOrException();
                    composeGeneration.incrementAndGet();
                    UnfinishedEcho.stop(p);
                    LanguageAcquisition.cancelDialogueTest(p);
                    VoicePlayback.stopAll();
                    FirstWords.clearLanguageContext();
                    return 1;
                }))
                .then(Commands.literal("memory")
                    .then(Commands.literal("words").executes(ctx -> LanguageAcquisition.status(ctx.getSource().getPlayerOrException(),true)))
                    .then(Commands.literal("concept").then(Commands.argument("expressao",com.mojang.brigadier.arguments.StringArgumentType.greedyString())
                        .executes(ctx -> concept(ctx.getSource().getPlayerOrException(),com.mojang.brigadier.arguments.StringArgumentType.getString(ctx,"expressao")))))
                    .then(Commands.literal("forget").executes(ctx -> LanguageAcquisition.disable(ctx.getSource().getPlayerOrException(),true)))
                    .then(Commands.literal("archive").executes(ctx -> importantArchive(ctx.getSource().getPlayerOrException()))
                        .then(Commands.literal("save").then(Commands.argument("slot",com.mojang.brigadier.arguments.IntegerArgumentType.integer(1,WholeSpeechArchive.SLOTS))
                            .executes(ctx -> VoiceEcho.saveWholeArchive(ctx.getSource().getPlayerOrException(),
                                com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(ctx,"slot")-1))))
                        .then(Commands.literal("play").then(Commands.argument("slot",com.mojang.brigadier.arguments.IntegerArgumentType.integer(1,WholeSpeechArchive.SLOTS))
                            .executes(ctx -> VoiceEcho.playWholeArchive(ctx.getSource().getPlayerOrException(),
                                com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(ctx,"slot")-1))))
                        .then(Commands.literal("clear").executes(ctx -> clearWholeArchive(ctx.getSource().getPlayerOrException()))))
                    .then(Commands.literal("ram").executes(ctx -> RamSpeechArchive.status(ctx.getSource().getPlayerOrException()))
                        .then(Commands.literal("play").then(Commands.argument("slot",com.mojang.brigadier.arguments.IntegerArgumentType.integer(1,RamSpeechArchive.SLOTS))
                            .executes(ctx -> VoiceEcho.playRamArchive(ctx.getSource().getPlayerOrException(),
                                com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(ctx,"slot")-1))))
                        .then(Commands.literal("clear").executes(ctx -> RamSpeechArchive.clearCommand(ctx.getSource().getPlayerOrException())))))
                .then(Commands.literal("ambient")
                    .then(Commands.literal("text").executes(ctx -> AmbientExpression.configure(ctx.getSource().getPlayerOrException(),1)))
                    .then(Commands.literal("original").executes(ctx -> AmbientExpression.configure(ctx.getSource().getPlayerOrException(),2)))
                    .then(Commands.literal("off").executes(ctx -> AmbientExpression.configure(ctx.getSource().getPlayerOrException(),0))))
                .then(UnfinishedEcho.commands())
                .then(VoiceConsent.commands())));
    }

    private static int importantArchive(ServerPlayer p) {
        if(!VoiceConsent.privateOwner(p))return 0;
        if(!VoiceConsent.echoAllowed(p))return 0;
        var groups=LanguageMemory.get(p).lexicon.importantVocabulary();
        p.sendSystemMessage(Component.literal("[WTY MEMÓRIA] Vocabulário importante persistente (texto)"));
        for(var section:ImportantVocabulary.Section.values()) {
            var entries=groups.getOrDefault(section,java.util.List.of());
            String words=entries.stream().map(e->e.expression()+" ("+e.count()+")")
                    .collect(java.util.stream.Collectors.joining(", "));
            p.sendSystemMessage(Component.literal("[WTY MEMÓRIA] "+section.label+" | "
                    +entries.size()+"/"+ImportantVocabulary.PER_SECTION
                    +(words.isBlank()?"":" | "+words)));
        }
        if(VoiceConsent.importantAllowed(p))VoiceEcho.importantStatus(p);
        if(VoiceConsent.localArchiveAllowed(p)) {
            var archive=WholeSpeechArchive.get(p);
            p.sendSystemMessage(Component.literal("[WTY] Arquivo local integral | "+archive.summary()));
        } else p.sendSystemMessage(Component.literal("[WTY] Arquivo local integral desativado. /wty consent archive local on"));
        return 1;
    }
    private static int clearWholeArchive(ServerPlayer p) {
        if(!VoiceConsent.privateOwner(p))return 0;
        VoicePlayback.stopScope(p.getUUID(),VoicePlayback.Scope.WHOLE_ARCHIVE);
        boolean erased=WholeSpeechArchive.get(p).erase();
        p.sendSystemMessage(Component.literal(erased?"[WTY] Arquivo local limpo. Exclusão gravada ao salvar o mundo."
                :"[WTY] Formato incompatível: não foi possível limpar o arquivo."));
        return erased?1:0;
    }

    private static int help(ServerPlayer p) {
        p.sendSystemMessage(Component.literal("[WTY] /wty status | /wty test [copy/confront/echo/roles/signal/dialogue/preview/original/meaning/generate/compose] | /wty cancel"));
        p.sendSystemMessage(Component.literal("[WTY] /wty test dizer <frase> | /wty test falas [1-7] | /wty palavras [salvar/apagar] | /wty memory [words/concept/forget/archive/ram] | /wty ambient [text/original/off] | /wty dread | /wty consent"));
        return 1;
    }

    private static int echoCategory(ServerPlayer p,String raw){
        var category=VoiceRoles.EchoCategory.parse(raw);
        if(category==null){
            p.sendSystemMessage(Component.literal("[WTY ECHO] Categorias: call, invite, greeting, question, discovery, reaction, farewell."));
            return 0;
        }
        return VoiceEcho.testRecognized(p,category);
    }

    private static int fragmentExpression(ServerPlayer player, NativeGrammar.Intent intent) {
        if (!VoiceConsent.privateOwner(player)) return 0;
        if(!VoiceConsent.fragmentsAllowed(player) || !LanguageAcquisition.learningEnabled(player)) {
            player.sendSystemMessage(Component.literal("[WTY COPY] Montagem e aprendizado precisam estar autorizados."));
            return 0;
        }
        if(!FirstWords.enabled() || FirstWords.busy() || VoicePlayback.isPlaying(player.getUUID())) {
            player.sendSystemMessage(Component.literal("[WTY COPY] Voz desligada ou reprodução ocupada."));
            return 0;
        }
        // A manual acoustic diagnostic is not a conversation or a spatial horror event.
        boolean underground = !player.serverLevel().canSeeSky(player.blockPosition())
                && player.getY() < player.serverLevel().getSeaLevel();
        int result=VoiceCopy.test(player,player.getEyePosition(),intent,underground);
        if(result<0) {
            player.sendSystemMessage(Component.literal("[WTY COPY] Sem montagem válida. /wty test signal testa apenas a saída de áudio."));
            return 0;
        }
        return result;
    }

    /** Text-only diagnostic; does not observe, save or play the input. */
    private static int meaning(ServerPlayer p,String phrase) {
        if(!VoiceConsent.privateOwner(p) || !LanguageAcquisition.learningEnabled(p))return 0;
        var lex=LanguageMemory.get(p).lexicon;
        var frame=VoiceMind.analyze(phrase,lex,null);
        if(!frame.valid()){
            p.sendSystemMessage(Component.literal("[WTY MEANING] Entrada rejeitada; use uma frase curta sobre o jogo."));
            return 0;
        }
        var variants=LanguageGenerator.validated(frame);
        var assessment=SemanticNetwork.assess(lex,phrase,frame);
        p.sendSystemMessage(Component.literal("[WTY KNOWLEDGE] conhecidos="+assessment.known()
                +" | observados="+assessment.observed()+" | incertos="+assessment.uncertain()
                +" | desconhecidos="+assessment.unknown()+" | ambíguo="+assessment.ambiguous()
                +" | revisão="+assessment.reviewDue()));
        var decision=VoiceEcho.planExpression(p,variants,lex.familiarWords());
        p.sendSystemMessage(Component.literal("[WTY MEANING] intent="+frame.understanding().purpose()
                +" | certainty="+frame.understanding().certainty()+" | sense="+frame.sense()));
        p.sendSystemMessage(Component.literal("[WTY MEANING] Texto: "+decision.intended()));
        p.sendSystemMessage(Component.literal("[WTY MEANING] Plano (sem áudio): "+decision.route()+" | "+decision.reason()));
        if(!decision.realized().isBlank())
            p.sendSystemMessage(Component.literal("[WTY MEANING] Variante disponível: "+decision.realized()));
        return 1;
    }

    private static int generate(ServerPlayer p,String phrase){
        if(!VoiceConsent.privateOwner(p)||!LanguageAcquisition.learningEnabled(p))return 0;
        if(!LanguageAcquisition.idleForTextTest(p)){
            p.sendSystemMessage(Component.literal("[WTY COMPOSE] Reconhecimento ou estudo ocupado."));
            return 0;
        }
        var snapshot=DynamicLanguageComposer.prepare(phrase,LanguageMemory.get(p).lexicon,null);
        if(!snapshot.frame().valid())return 0;
        long generation=LanguageAcquisition.sessionGeneration();
        var server=p.getServer();var id=p.getUUID();
        long request=composeGeneration.incrementAndGet();
        DynamicLanguageComposer.compose(snapshot,()->generation==LanguageAcquisition.sessionGeneration()
                && request==composeGeneration.get())
                .whenComplete((result,error)->server.execute(()->{
            var current=server.getPlayerList().getPlayer(id);
            if(current!=p||generation!=LanguageAcquisition.sessionGeneration()||request!=composeGeneration.get()
                    ||!VoiceConsent.privateOwner(p)||!LanguageAcquisition.learningEnabled(p))return;
            if(error!=null||result==null){
                p.sendSystemMessage(Component.literal("[WTY COMPOSE] Falha no diagnóstico textual."));
                return;
            }
            if(result.route()==DynamicLanguageComposer.Route.CANCELLED)return;
            p.sendSystemMessage(Component.literal("[WTY COMPOSE | TEXTO] "+result.route()
                    +" | tentativas="+result.attempts()+" | vocabulário contextual="+snapshot.vocabularySize()
                    +" | motivo="+result.reason()));
            if(!result.text().isBlank())p.sendSystemMessage(Component.literal("[WTY COMPOSE] "+result.text()));
            p.sendSystemMessage(Component.literal("[WTY COMPOSE] Nenhum áudio reproduzido; /wty test copy é um diagnóstico separado."));
        }));
        return 1;
    }

    private static int concept(ServerPlayer p,String expression) {
        if(!VoiceConsent.privateOwner(p)||!LanguageAcquisition.learningEnabled(p))return 0;
        var concept=SemanticNetwork.inspect(LanguageMemory.get(p).lexicon,expression);
        if(concept.expression().isBlank())return 0;
        p.sendSystemMessage(Component.literal("[WTY CONCEPT] "+concept.knowledge()+" | revisão="+concept.reviewDue()
                +" | relações="+concept.links().size()+" | contextos aprendidos="+LanguageMemory.get(p).lexicon.contextual.forWord(concept.expression()).size()));
        // Metadata only: no raw learned expressions or personal data in the diagnostic.
        for(var kind:SemanticNetwork.Relation.values()){
            long count=concept.links().stream().filter(l->l.relation()==kind).count();
            if(count>0)p.sendSystemMessage(Component.literal("[WTY CONCEPT] "+kind+"="+count));
        }
        return 1;
    }

    private static int synthesisPaused(ServerPlayer p) {
        p.sendSystemMessage(Component.literal("[WTY] Voz sintetizada reservada para um evento futuro."));
        return 0;
    }

    private static int preview(ServerPlayer player, NativeGrammar.Intent intent) {
        if (!VoiceConsent.privateOwner(player)) return 0;
        boolean underground = !player.serverLevel().canSeeSky(player.blockPosition())
                && player.getY() < player.serverLevel().getSeaLevel();
        var familiar = LanguageAcquisition.learningEnabled(player)
                ? LanguageMemory.get(player).lexicon.familiarWords() : java.util.Set.<String>of();
        String line = NativeGrammar.compose(intent,underground,"",familiar,java.util.concurrent.ThreadLocalRandom.current());
        player.sendSystemMessage(Component.literal("[WTY PREVIEW | " + intent + "] " + line));
        return line.isBlank() ? 0 : 1;
    }

    private static int express(ServerPlayer player, boolean qwen, NativeGrammar.Intent intent) {
                    
                    if (!VoiceConsent.privateOwner(player) || !LanguageAcquisition.learningEnabled(player)
                            || !FirstWords.enabled()) {
                        player.sendSystemMessage(Component.literal("[WTY] Autorize o aprendizado no seu mundo privado."));
                        return 0;
                    }
                    var origin = source(player);
                    if (origin == null || FirstWords.busy()) {
                        player.sendSystemMessage(Component.literal("[WTY] Voz ocupada ou origem indisponível."));
                        return 0;
                    }
                    boolean underground = !player.serverLevel().canSeeSky(player.blockPosition())
                            && player.getY() < player.serverLevel().getSeaLevel();
                    String vocabulary = qwen ? LanguageAcquisition.vocabulary(player,true) : "";
                    var familiar = LanguageMemory.get(player).lexicon.familiarWords();
                    var server = player.getServer();
                    var id = player.getUUID();
                    var result = FirstWords.request(player,origin,FirstWords.Intent.GREETING,true,
                            previous -> qwen ? ExpressionEngine.generate(underground,vocabulary,previous)
                                    : NativeGrammar.generate(intent,underground,previous,familiar),
                            () -> FirstWords.enabled() && LanguageAcquisition.learningEnabled(player));
                    result.whenComplete((ok,error) -> server.execute(() -> {
                        var current = server.getPlayerList().getPlayer(id);
                        if (current == player)
                            current.sendSystemMessage(Component.literal("[WTY EXPRESSION] "
                                    + (Boolean.TRUE.equals(ok) ? "Solicitação concluída; consulte PLAYBACK_STARTED ou CHOSEN_SILENCE."
                                    : "Não houve reprodução; consulte o log de expressão e CPU.")));
                    }));
                    return 1;

    }

    static Vec3 source(ServerPlayer player) {
        var level=player.serverLevel();
        Vec3 direction=player.getLookAngle().multiply(1,0,1).normalize();
        if (direction.lengthSqr()<.01) direction=new Vec3(0,0,1);
        for (int distance:new int[]{6,4,3}) {
            Vec3 position=player.getEyePosition().subtract(direction.scale(distance));
            var block=BlockPos.containing(position);
            if (level.hasChunkAt(block) && level.getWorldBorder().isWithinBounds(block)
                    && level.getBlockState(block).getCollisionShape(level,block).isEmpty()) return position;
        }
        return null;
    }
}
