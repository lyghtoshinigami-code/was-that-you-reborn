package wasthatyou.voice;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.commands.Commands;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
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
    private boolean dreadOriginal,dreadEcho,dreadOllama,dreadReply;
    private static MinecraftServer promptedWorld;
    private static UUID promptedOwner;
    private static boolean restored, fragmentsPrompted, importantPrompted;
    private static boolean initialized;
    // Server-thread-only UI transaction; retain warnings in the screen, not chat.
    private static StringBuilder uiMessages;
    private static long fragmentRevision,dreadRevision;
    static long dreadRevision(){return dreadRevision;}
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
        result.dreadOriginal=tag.getBoolean("dreadOriginal");
        result.dreadEcho=result.language&&result.echo&&tag.getBoolean("dreadEcho");
        result.dreadOllama=result.dreadOriginal&&tag.getBoolean("dreadOllama");
        result.dreadReply=result.echo&&result.dreadOriginal&&tag.getBoolean("dreadReply");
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
        if(dreadOriginal)tag.putBoolean("dreadOriginal",true);else tag.remove("dreadOriginal");
        if(dreadEcho)tag.putBoolean("dreadEcho",true);else tag.remove("dreadEcho");
        if(dreadOllama)tag.putBoolean("dreadOllama",true);else tag.remove("dreadOllama");
        if(dreadReply)tag.putBoolean("dreadReply",true);else tag.remove("dreadReply");
        return tag;
    }
    static boolean dreadOriginalAllowed(ServerPlayer p){return privateOwner(p)&&!get(p).readOnly&&get(p).dreadOriginal;}
    static boolean dreadEchoAllowed(ServerPlayer p){return privateOwner(p)&&!get(p).readOnly&&get(p).echo&&get(p).language&&get(p).dreadEcho;}
    static boolean dreadOllamaAllowed(ServerPlayer p){return dreadOriginalAllowed(p)&&get(p).dreadOllama;}
    static boolean dreadReplyAllowed(ServerPlayer p){return dreadOriginalAllowed(p)&&echoAllowed(p)&&get(p).dreadReply;}
    static boolean setDread(ServerPlayer p,String feature,boolean on){
        if(!privateOwner(p))return false;var d=get(p);if(d.readOnly)return false;
        switch(feature){
            case "original" -> {d.dreadOriginal=on;if(!on){d.dreadOllama=false;d.dreadReply=false;}}
            case "echo" -> {if(on&&(!d.echo||!d.language))return false;if(d.dreadEcho!=on)dreadRevision++;d.dreadEcho=on;}
            case "ollama" -> {if(on&&!d.dreadOriginal)return false;d.dreadOllama=on;}
            case "reply" -> {if(on&&(!d.echo||!d.decided||!d.dreadOriginal))return false;d.dreadReply=on;}
            default -> {return false;}
        }
        d.setDirty();
        if(!on){UnfinishedEcho.stop(p);if(feature.equals("echo")){DreadMemory.get(p).erase();if(net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("voicechat"))VoiceEcho.clearDreadTags();}}
        return true;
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
                .executes(c -> VoiceConsentUi.open(c.getSource().getPlayerOrException())?1:0)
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
            feedback(p,Component.literal(cleared?"[WTY] Cache RAM apagado e desativado."
                :"[WTY] Cache RAM desativado; exclusão não confirmada. Encerre o processo auxiliar para apagar."));
            return cleared?1:0;
        }
        feedback(p,Component.literal("[WTY] Cache RAM autorizado: falas integrais de uma lista fixa, reprodução identificada. /wty memory ram"));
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
        feedback(p,Component.literal(allow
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
        feedback(p,Component.literal(allow?"[WTY] Repertório importante autorizado. /wty consent archive off revoga."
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
            feedback(p,Component.literal("[WTY] Autorize primeiro o aprendizado linguístico.")); return 0;
        }
        fragmentRevision++;
        if (!allow) {
            VoiceEcho.clearFragments(); FirstWords.clearLanguageContext();
        }
        fragmentsPrompted = true;
        feedback(p,Component.literal(allow ? "[WTY] Montagem de falas autorizada neste mundo. /wty consent fragments off revoga."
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
            if (!allow) {data.fragments = false;data.important=false;data.localArchive=false;data.ramArchive=false;data.ambientMode=0;data.dreadOriginal=false;data.dreadEcho=false;data.dreadOllama=false;data.dreadReply=false;}
            data.setDirty();
        }
        if (!allow) {
            fragmentRevision++;
            dreadRevision++;UnfinishedEcho.stop(p);DreadMemory.get(p).erase();VoiceEcho.clearDreadTags();
            VoiceEcho.clear();
            FirstWords.clearLanguageContext();
            VoicePlayback.stopAll();
            LanguageAcquisition.clear();
            VoiceListener.forget(p.getUUID());
            VoiceTranscription.cancel(p.getUUID());
            if(hadRamArchive&&!RamSpeechArchive.clear(p))
                feedback(p,Component.literal("[WTY] Cache RAM: exclusão não confirmada. Encerre o processo auxiliar."));
            if(!WholeSpeechArchive.get(p).erase())
                feedback(p,Component.literal("[WTY] Arquivo local incompatível: não foi possível apagar seus dados."));
        }
        restored = !allow;
        if(allow) restored = restoreSession(p,data);
        feedback(p,Component.literal(allow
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
            dreadRevision++;UnfinishedEcho.stop(p);DreadMemory.get(p).erase();VoiceEcho.clearDreadTags();
            VoicePlayback.stopScope(p.getUUID(),VoicePlayback.Scope.WHOLE_ARCHIVE);
            VoicePlayback.stopScope(p.getUUID(),VoicePlayback.Scope.RAM_ARCHIVE);
            if(hadRamArchive&&!RamSpeechArchive.clear(p))
                feedback(p,Component.literal("[WTY] Cache RAM: exclusão não confirmada. Encerre o processo auxiliar."));
            if(!WholeSpeechArchive.get(p).erase())
                feedback(p,Component.literal("[WTY] Arquivo local incompatível: não foi possível apagar seus dados."));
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
        if (!echo || !language) dreadEcho=false;
        if (!echo) dreadReply=false;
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
            if (!data.decided || data.language && (!data.fragmentsDecided || !data.importantDecided)) {
                VoiceConsentUi.open(p);
            }
        }
        var data = get(p);
        // Restore is idempotent; the runtime owners can be cleared by disconnect,
        // a Voice Chat state change or leaving a group after the original consent.
        if (server.overworld().getGameTime()%(restored?20:5) != 0) return;
        if (data.readOnly || !data.decided || !data.echo) return;
        restored=restoreSession(p,data);
    }
    private static void feedback(ServerPlayer p,Component message){
        if(uiMessages==null){p.sendSystemMessage(message);return;}
        if(uiMessages.length()>0)uiMessages.append(" ");
        uiMessages.append(message.getString());
    }
    static int uiFlags(ServerPlayer p){
        if(!privateOwner(p))return 0;
        var d=get(p);
        if(d.readOnly)return 0;
        int flags=ConsentPackets.AVAILABLE;
        if(d.decided)flags|=ConsentPackets.DECIDED;
        if(d.echo)flags|=ConsentPackets.ECHO;
        if(d.language)flags|=ConsentPackets.LANGUAGE;
        if(d.talk)flags|=ConsentPackets.TALK;
        if(d.fragments)flags|=ConsentPackets.FRAGMENTS_ON;
        if(d.important)flags|=ConsentPackets.IMPORTANT_ON;
        if(d.localArchive)flags|=ConsentPackets.LOCAL_ON;
        if(d.ramArchive)flags|=ConsentPackets.RAM_ON;
        if(d.fragmentsDecided)flags|=ConsentPackets.FRAGMENTS_DECIDED;
        if(d.importantDecided)flags|=ConsentPackets.IMPORTANT_DECIDED;
        if(VoiceEcho.wordBank(p).enabled())flags|=ConsentPackets.WORDS_ON;
        return flags;
    }
    /** Saved words survive sessions; turning this off deletes them. */
    private static int chooseWords(ServerPlayer p,boolean allow){
        try {
            if(!allow){VoiceEcho.wordBank(p).erase();return 1;}
            if(!fragmentsAllowed(p)){feedback(p,Component.literal("Ligue primeiro a montagem de frases."));return 0;}
            VoiceEcho.wordBank(p).enable();return 1;
        } catch(java.io.IOException e){feedback(p,Component.literal("Não foi possível atualizar as palavras salvas."));return 0;}
    }
    private static int chooseAll(ServerPlayer p,boolean allow){
        if(!allow){chooseWords(p,false);return choose(p,false);}
        if(choose(p,true)!=1)return 0;
        chooseFragments(p,true);chooseImportant(p,true);chooseLocalArchive(p,true);chooseRamArchive(p,true);
        return chooseWords(p,true);
    }
    static String applyUi(ServerPlayer p,int feature,boolean allow){
        if(!privateOwner(p)||get(p).readOnly)return "Preferências indisponíveis neste mundo.";
        uiMessages=new StringBuilder();
        try{
            int result=switch(feature){
                case ConsentPackets.BASE -> choose(p,allow);
                case ConsentPackets.FRAGMENTS -> chooseFragments(p,allow);
                case ConsentPackets.IMPORTANT -> chooseImportant(p,allow);
                case ConsentPackets.LOCAL -> chooseLocalArchive(p,allow);
                case ConsentPackets.RAM -> chooseRamArchive(p,allow);
                case ConsentPackets.WORDS -> chooseWords(p,allow);
                case ConsentPackets.ALL -> chooseAll(p,allow);
                default -> 0;
            };
            String message=uiMessages.toString();
            if(message.isBlank())message=result==1?"Preferência salva.":"Não foi possível alterar esta opção.";
            return message.length()>1024?message.substring(0,1024):message;
        } finally {uiMessages=null;}
    }
    static void reset() { promptedWorld = null; promptedOwner = null; restored = false; fragmentsPrompted = false; importantPrompted=false; fragmentRevision++;dreadRevision++; }
}
