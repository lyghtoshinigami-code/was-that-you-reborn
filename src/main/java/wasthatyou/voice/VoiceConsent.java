package wasthatyou.voice;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.commands.Commands;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.ChatFormatting;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;
import java.util.UUID;

/** No capture before explicit owner consent. Preferences are scoped to this private save. */
final class VoiceConsent extends SavedData {
    enum Feature { ECHO, LANGUAGE, TALK }
    private boolean echo, language, talk, decided, readOnly, fragments, fragmentsDecided;
    private boolean important, importantDecided, localArchive, ramArchive;
    private int ambientMode;
    private static MinecraftServer promptedWorld;
    private static UUID promptedOwner;
    private static boolean restored, fragmentsPrompted, importantPrompted;
    private static boolean initialized;
    private static long fragmentRevision;
    static long fragmentRevision() { return fragmentRevision; }
    static VoiceConsent get(ServerPlayer p) {
        return p.getServer().overworld().getDataStorage().computeIfAbsent(
                new Factory<>(VoiceConsent::new,VoiceConsent::load,null),"wty_voice_consent_"+p.getUUID());
    }
    static VoiceConsent load(CompoundTag tag, HolderLookup.Provider provider) {
        var result = new VoiceConsent();
        if (tag.getInt("version") != 1) { result.readOnly = true; return result; }
        result.decided = tag.getBoolean("decided");
        result.echo = result.decided && tag.getBoolean("echo");
        result.language = result.echo && tag.getBoolean("language");
        result.talk = result.language && tag.getBoolean("talk");
        // Consent to gameplay-only phrases does not authorize the broader vocabulary.
        boolean oldDecision = tag.getBoolean("fragmentsDecided");
        boolean oldAllowed = tag.getBoolean("fragments");
        boolean currentScope = tag.getInt("fragmentScope") == 2;
        result.fragmentsDecided = oldDecision && (currentScope || !oldAllowed);
        result.fragments = result.language && result.fragmentsDecided && currentScope && oldAllowed;
        result.importantDecided=tag.getBoolean("importantDecided");
        result.important=result.language && result.importantDecided && tag.getBoolean("important");
        result.localArchive=result.language && tag.getBoolean("localWholeArchive");
        result.ramArchive=result.language && tag.getBoolean("ramWholeArchive");
        int savedMode = tag.getInt("ambientMode");
        result.ambientMode = result.talk && savedMode >= 1 && savedMode <= 2 ? savedMode : 0;
        return result;
    }
    @Override public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
        tag.putInt("version",1); tag.putBoolean("decided",decided);
        tag.putBoolean("echo",echo); tag.putBoolean("language",language); tag.putBoolean("talk",talk);
        if (fragmentsDecided) { tag.putBoolean("fragmentsDecided",true); tag.putBoolean("fragments",fragments); tag.putInt("fragmentScope",2); }
        if(importantDecided){tag.putBoolean("importantDecided",true);tag.putBoolean("important",important);}
        if(localArchive)tag.putBoolean("localWholeArchive",true);
        else tag.remove("localWholeArchive");
        if(ramArchive)tag.putBoolean("ramWholeArchive",true);
        else tag.remove("ramWholeArchive");
        // Absence is the legacy/default OFF state; preserve old save round trips.
        if (ambientMode != 0) tag.putInt("ambientMode",ambientMode);
        else tag.remove("ambientMode");
        return tag;
    }
    static int ambientMode(ServerPlayer p) {
        if (!privateOwner(p)) return 0;
        var data = get(p);
        return !data.readOnly && data.language && data.talk ? data.ambientMode : 0;
    }
    static boolean setAmbientMode(ServerPlayer p,int mode) {
        if (!privateOwner(p) || mode < 0 || mode > 2) return false;
        var data = get(p);
        if (data.readOnly || mode != 0 && (!data.language || !data.talk)) return false;
        data.ambientMode = mode;
        data.setDirty();
        return true;
    }
    static boolean privateOwner(ServerPlayer p) {
        var s = p.getServer();
        return s != null && !s.isDedicatedServer() && !s.isPublished()
                && s.getPlayerList().getPlayerCount() == 1 && s.isSingleplayerOwner(p.getGameProfile());
    }
    static void initialize() {
        if (initialized) return;
        initialized = true;
        ServerTickEvents.END_SERVER_TICK.register(VoiceConsent::tick);
    }
    static com.mojang.brigadier.builder.LiteralArgumentBuilder<net.minecraft.commands.CommandSourceStack> commands() {
        return Commands.literal("consent")
                .executes(c -> {
                    var p=c.getSource().getPlayerOrException();
                    if (!privateOwner(p)) return 0;
                    if (ConsentNet.open(p,false,currentFlags(p))) return 1;
                    notice(p); fragmentsNotice(p); importantNotice(p); localArchiveNotice(p);
                    p.sendSystemMessage(Component.literal("[WTY] Cache RAM opcional de falas completas: /wty consent archive ram on/off. O processo local continua após fechar o jogo."));
                    return 1;
                })
                .then(Commands.literal("allow").executes(c -> choose(c.getSource().getPlayerOrException(),true)))
                .then(Commands.literal("deny").executes(c -> choose(c.getSource().getPlayerOrException(),false)))
                .then(Commands.literal("fragments")
                    .then(Commands.literal("on").executes(c -> chooseFragments(c.getSource().getPlayerOrException(),true)))
                    .then(Commands.literal("off").executes(c -> chooseFragments(c.getSource().getPlayerOrException(),false))))
                .then(Commands.literal("archive")
                    .then(Commands.literal("on").executes(c -> chooseImportant(c.getSource().getPlayerOrException(),true)))
                    .then(Commands.literal("off").executes(c -> chooseImportant(c.getSource().getPlayerOrException(),false)))
                    .then(Commands.literal("local")
                        .then(Commands.literal("on").executes(c -> chooseLocalArchive(c.getSource().getPlayerOrException(),true)))
                        .then(Commands.literal("off").executes(c -> chooseLocalArchive(c.getSource().getPlayerOrException(),false))))
                    .then(Commands.literal("ram")
                        .then(Commands.literal("on").executes(c -> chooseRamArchive(c.getSource().getPlayerOrException(),true)))
                        .then(Commands.literal("off").executes(c -> chooseRamArchive(c.getSource().getPlayerOrException(),false)))));
    }
    private static boolean quiet;
    /** Confirmations are skipped when the choice came from the screen. */
    private static void say(ServerPlayer p,String message) {
        if (!quiet) p.sendSystemMessage(Component.literal(message));
    }
    private static int currentFlags(ServerPlayer p) {
        var d=get(p);
        return (d.echo?ConsentNet.VOICE:0) | (d.fragments?ConsentNet.FRAGMENTS:0) | (d.important?ConsentNet.IMPORTANT:0)
                | (d.localArchive?ConsentNet.LOCAL:0) | (d.ramArchive?ConsentNet.RAM:0)
                | (VoiceEcho.wordBank(p).enabled()?ConsentNet.WORDS:0);
    }
    /** Applies the permission screen through the same paths as the commands. */
    static void apply(ServerPlayer p,int flags) {
        if (!privateOwner(p) || get(p).readOnly) return;
        boolean voice=(flags&ConsentNet.VOICE)!=0;
        quiet=true;
        try {
            var data=get(p);
            if (!voice) choose(p,false);
            else {
                if (!data.echo || !data.language || !data.talk) choose(p,true);
                chooseFragments(p,(flags&ConsentNet.FRAGMENTS)!=0);
                chooseImportant(p,(flags&ConsentNet.IMPORTANT)!=0);
                boolean local=(flags&ConsentNet.LOCAL)!=0, ram=(flags&ConsentNet.RAM)!=0;
                if (local != data.localArchive) chooseLocalArchive(p,local);
                if (ram != data.ramArchive) chooseRamArchive(p,ram);
            }
            var bank=VoiceEcho.wordBank(p);
            if (voice && (flags&ConsentNet.FRAGMENTS)!=0 && (flags&ConsentNet.WORDS)!=0) bank.enable();
            else if (bank.enabled()) bank.erase();
        } catch (java.io.IOException e) {
            p.sendSystemMessage(Component.literal("[WTY] Não foi possível atualizar as palavras salvas."));
        } finally { quiet=false; }
    }
    private static void notice(ServerPlayer p) {
        p.sendSystemMessage(Component.literal("[WTY] Autorizar escuta, aprendizado e conversas neste mundo privado?").withStyle(ChatFormatting.GOLD));
        p.sendSystemMessage(Component.literal("Apenas sua voz transmitida pelo Simple Voice Chat. Repertório temporário em RAM; palavras curtas salvas no mundo. Arquivos de falas integrais são opcionais e separados. Processamento local; pode revogar quando quiser."));
        p.sendSystemMessage(Component.literal("[AUTORIZAR]").withStyle(s -> s.withColor(ChatFormatting.GREEN)
                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND,"/wty consent allow")))
                .append(Component.literal("   "))
                .append(Component.literal("[NÃO AUTORIZAR]").withStyle(s -> s.withColor(ChatFormatting.RED)
                        .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND,"/wty consent deny")))));
    }
    private static void fragmentsNotice(ServerPlayer p) {
        p.sendSystemMessage(Component.literal("[WTY] Permitir que a criatura junte pequenos trechos da sua própria voz em frases novas de português cotidiano, além de expressões do Minecraft?").withStyle(ChatFormatting.GOLD));
        p.sendSystemMessage(Component.literal("Somente você ouve, neste mundo solo privado; trechos ficam em RAM e nunca são exportados. A voz terá efeito perceptível de criatura. Opção separada da gravação normal."));
        p.sendSystemMessage(Component.literal("[AUTORIZAR MONTAGEM]").withStyle(st -> st.withColor(ChatFormatting.GREEN)
                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND,"/wty consent fragments on")))
                .append(Component.literal("   "))
                .append(Component.literal("[NÃO AUTORIZAR]").withStyle(st -> st.withColor(ChatFormatting.RED)
                        .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND,"/wty consent fragments off")))));
    }
    private static void importantNotice(ServerPlayer p) {
        p.sendSystemMessage(Component.literal("[WTY] Autorizar repertório separado de falas úteis? Até 2 minutos adicionais de áudio em RAM, descartado por desuso ou ao sair. Apenas sua voz, neste mundo privado.").withStyle(ChatFormatting.GOLD));
        p.sendSystemMessage(Component.literal("[AUTORIZAR]").withStyle(s->s.withColor(ChatFormatting.GREEN)
                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND,"/wty consent archive on")))
                .append(Component.literal("   "))
                .append(Component.literal("[NÃO AUTORIZAR]").withStyle(s->s.withColor(ChatFormatting.RED)
                        .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND,"/wty consent archive off")))));
    }
    private static void localArchiveNotice(ServerPlayer p) {
        p.sendSystemMessage(Component.literal("[WTY] Arquivo local opcional de gravações integrais: até seis falas salvas manualmente neste mundo, somente para reprodução integral identificada. Não faz parte da montagem. Pode conter sua voz; não compartilhe o mundo se quiser mantê-la privada."));
        p.sendSystemMessage(Component.literal("[AUTORIZAR ARQUIVO LOCAL]").withStyle(st->st.withColor(ChatFormatting.GREEN)
                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND,"/wty consent archive local on")))
                .append(Component.literal("   "))
                .append(Component.literal("[APAGAR E DESATIVAR]").withStyle(st->st.withColor(ChatFormatting.RED)
                    .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND,"/wty consent archive local off")))));
    }
    static boolean ramArchiveAllowed(ServerPlayer p) {
        if(!privateOwner(p))return false;
        var d=get(p);
        return !d.readOnly&&d.echo&&d.language&&d.ramArchive;
    }
    boolean updateRamArchive(boolean allow) {
        if(readOnly||allow&&(!echo||!language))return false;
        ramArchive=allow;setDirty();return true;
    }
    private static int chooseRamArchive(ServerPlayer p,boolean allow) {
        if(!privateOwner(p)||!get(p).updateRamArchive(allow))return 0;
        if(!allow){
            VoicePlayback.stopScope(p.getUUID(),VoicePlayback.Scope.RAM_ARCHIVE);
            boolean cleared=RamSpeechArchive.clear(p);
            if(cleared)say(p,"[WTY] Cache RAM apagado e desativado.");
            else p.sendSystemMessage(Component.literal("[WTY] Cache RAM desativado; exclusão não confirmada. Encerre o processo auxiliar para apagar."));
            return cleared?1:0;
        }
        say(p,"[WTY] Cache RAM autorizado: falas integrais de uma lista fixa, reprodução identificada. /wty memory ram");
        return 1;
    }
    static boolean localArchiveAllowed(ServerPlayer p) {
        if(!privateOwner(p))return false;
        var d=get(p);
        return !d.readOnly&&d.echo&&d.language&&d.localArchive;
    }
    boolean updateLocalArchive(boolean allow) {
        if(readOnly||allow&&(!echo||!language))return false;
        localArchive=allow;setDirty();return true;
    }
    private static int chooseLocalArchive(ServerPlayer p,boolean allow) {
        if(!privateOwner(p)||!get(p).updateLocalArchive(allow))return 0;
        boolean erased=true;
        if(!allow) {
            VoicePlayback.stopScope(p.getUUID(),VoicePlayback.Scope.WHOLE_ARCHIVE);
            erased=WholeSpeechArchive.get(p).erase();
        }
        if(!quiet||!erased)p.sendSystemMessage(Component.literal(allow
            ? "[WTY] Arquivo local autorizado. Salve manualmente em /wty memory archive save <1-6>."
            : erased?"[WTY] Arquivo local desativado e limpo; a exclusão será gravada ao salvar o mundo."
            :"[WTY] Arquivo local desativado; formato incompatível impediu a exclusão."));
        return erased?1:0;
    }
    static boolean importantAllowed(ServerPlayer p) {
        if(!privateOwner(p))return false;
        var d=get(p);return !d.readOnly&&d.language&&d.importantDecided&&d.important;
    }
    boolean updateImportant(boolean allow){
        if(readOnly||allow&&!language)return false;
        importantDecided=true;important=allow;setDirty();return true;
    }
    private static int chooseImportant(ServerPlayer p,boolean allow) {
        if(!privateOwner(p)||!get(p).updateImportant(allow))return 0;
        importantPrompted=true;
        if(!allow)VoiceEcho.clearImportant();
        if(!quiet)p.sendSystemMessage(Component.literal(allow?"[WTY] Repertório importante autorizado. /wty consent archive off revoga."
                :"[WTY] Repertório importante apagado e desativado."));
        return 1;
    }
    static boolean echoAllowed(ServerPlayer p) {
        if (!privateOwner(p)) return false;
        var data=get(p);
        return !data.readOnly && data.decided && data.echo;
    }
    static boolean fragmentsAllowed(ServerPlayer p) {
        if (!privateOwner(p)) return false;
        var data = get(p);
        return !data.readOnly && data.language && data.fragmentsDecided && data.fragments;
    }
    boolean updateFragments(boolean allow) {
        if (readOnly || allow && !language) return false;
        fragmentsDecided = true; fragments = allow; setDirty(); return true;
    }
    private static int chooseFragments(ServerPlayer p,boolean allow) {
        if (!privateOwner(p)) return 0;
        if (!get(p).updateFragments(allow)) {
            p.sendSystemMessage(Component.literal("[WTY] Autorize primeiro o aprendizado linguístico.")); return 0;
        }
        fragmentRevision++;
        if (!allow) {
            VoiceEcho.clearFragments(); FirstWords.clearLanguageContext();
        }
        fragmentsPrompted = true;
        if(!quiet)p.sendSystemMessage(Component.literal(allow ? "[WTY] Montagem de falas autorizada neste mundo. /wty consent fragments off revoga."
                : "[WTY] Montagem de falas desligada. Os demais sistemas de voz não foram alterados."));
        return 1;
    }

    private static int choose(ServerPlayer p,boolean allow) {
        if (!privateOwner(p)) return 0;
        var data = get(p);
        boolean hadRamArchive=data.ramArchive;
        if (allow && data.readOnly) return 0;
        if (!data.readOnly) {
            data.decided = true;
            data.echo = data.language = data.talk = allow;
            if (!allow) {data.fragments = false;data.important=false;data.localArchive=false;data.ramArchive=false;data.ambientMode=0;}
            data.setDirty();
        }
        if (!allow) {
            fragmentRevision++;
            VoiceEcho.clear();
            FirstWords.clearLanguageContext();
            VoicePlayback.stopAll();
            LanguageAcquisition.clear();
            VoiceListener.forget(p.getUUID());
            VoiceTranscription.cancel(p.getUUID());
            if(hadRamArchive&&!RamSpeechArchive.clear(p))
                p.sendSystemMessage(Component.literal("[WTY] Cache RAM: exclusão não confirmada. Encerre o processo auxiliar."));
            if(!WholeSpeechArchive.get(p).erase())
                p.sendSystemMessage(Component.literal("[WTY] Arquivo local incompatível: não foi possível apagar seus dados."));
        }
        restored = !allow;
        if(allow) restored = restoreSession(p,data);
        if(!quiet)p.sendSystemMessage(Component.literal(allow
                ? "[WTY] Autorização salva neste mundo. Aguardando conexão de voz, se necessário. /wty consent deny revoga."
                : data.readOnly
                    ? "[WTY] Escuta desligada nesta sessão. O formato da preferência salva é incompatível."
                    : "[WTY] Escuta, aprendizado e conversa desligados. /wty consent reabre a escolha."));
        return 1;
    }

    /** Apply a manual choice before granting the corresponding runtime session. */
    static boolean preference(ServerPlayer p, Feature feature, boolean on) {
        if (!privateOwner(p)) return false;
        boolean hadRamArchive=get(p).ramArchive;
        boolean changed = get(p).updatePreference(feature,on);
        if (!on && (feature==Feature.ECHO || feature==Feature.LANGUAGE)) {
            fragmentRevision++;
            VoicePlayback.stopScope(p.getUUID(),VoicePlayback.Scope.WHOLE_ARCHIVE);
            VoicePlayback.stopScope(p.getUUID(),VoicePlayback.Scope.RAM_ARCHIVE);
            if(hadRamArchive&&!RamSpeechArchive.clear(p))
                p.sendSystemMessage(Component.literal("[WTY] Cache RAM: exclusão não confirmada. Encerre o processo auxiliar."));
            if(!WholeSpeechArchive.get(p).erase())
                p.sendSystemMessage(Component.literal("[WTY] Arquivo local incompatível: não foi possível apagar seus dados."));
        }
        return changed;
    }

    boolean updatePreference(Feature feature, boolean on) {
        if (readOnly || on && (feature == Feature.LANGUAGE && !echo || feature == Feature.TALK && !language)) {
            return false;
        }
        decided = true;
        switch (feature) {
            case ECHO -> {
                echo = on;
                if (!on) { language = false; talk = false; fragments = false; important=false; localArchive=false; ramArchive=false; }
            }
            case LANGUAGE -> {
                language = on;
                if (!on) { talk = false; fragments = false; important=false; localArchive=false; ramArchive=false; }
            }
            case TALK -> talk = on;
        }
        if (!language || !talk) ambientMode = 0;
        setDirty();
        return true;
    }

    private static boolean restoreSession(ServerPlayer p,VoiceConsent data) {
        if(data.readOnly || !data.decided || !data.echo || !privateOwner(p)
                || !p.isAlive() || p.isSpectator())return false;
        if(!VoiceEcho.restoreAuthorized(p))return false;
        return !data.language || LanguageAcquisition.restoreAuthorized(p,data.talk);
    }

    private static void tick(MinecraftServer server) {
        if (server != promptedWorld) { promptedWorld = server; promptedOwner = null; restored = false; fragmentsPrompted = false; importantPrompted=false; }
        if (server.isDedicatedServer() || server.isPublished() || server.getPlayerList().getPlayerCount() != 1) return;
        var p = server.getPlayerList().getPlayers().getFirst();
        if (!privateOwner(p) || !p.isAlive() || p.isSpectator()) return;
        if (!p.getUUID().equals(promptedOwner)) {
            promptedOwner = p.getUUID(); restored = false; fragmentsPrompted = false; importantPrompted=false;
            var data = get(p);
            if (data.readOnly) return;
            boolean undecided = !data.decided
                    || data.language && (!data.fragmentsDecided || !data.importantDecided);
            if (undecided && ConsentNet.open(p,false,currentFlags(p))) {
                fragmentsPrompted = true; importantPrompted = true;
            } else if (!data.decided) notice(p);
        }
        var data = get(p);
        if (!data.readOnly && data.language && !data.fragmentsDecided && !fragmentsPrompted) {
            fragmentsPrompted = true; fragmentsNotice(p);
        }
        if(!data.readOnly && data.language && !data.importantDecided && !importantPrompted){
            importantPrompted=true;importantNotice(p);
        }
        // Restore is idempotent; the runtime owners can be cleared by disconnect,
        // a Voice Chat state change or leaving a group after the original consent.
        if (server.overworld().getGameTime()%(restored?20:5) != 0) return;
        if (data.readOnly || !data.decided || !data.echo) return;
        restored=restoreSession(p,data);
    }
    static void reset() { promptedWorld = null; promptedOwner = null; restored = false; fragmentsPrompted = false; importantPrompted=false; fragmentRevision++; }
}
