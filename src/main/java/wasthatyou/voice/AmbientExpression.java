package wasthatyou.voice;

import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/** Explicitly opted-in native monologues. Original synthetic voice only, never borrowed speech. */
final class AmbientExpression {
    private static MinecraftServer world;
    private static UUID owner;
    private static long next;
    private static int mode;
    private static String previous = "";
    private AmbientExpression() {}
    static void reset() { world = null; owner = null; next = 0; mode = 0; previous = ""; }
    static int configure(ServerPlayer p,int requested) {
        if(requested==2) {
            p.sendSystemMessage(Component.literal("[WTY AMBIENT] Voz sintetizada suspensa nesta fase."));
            return 0;
        }
        if (!VoiceConsent.setAmbientMode(p,requested)) {
            p.sendSystemMessage(Component.literal("[WTY AMBIENT] Autorize conversa e aprendizado no mundo solo privado."));
            return 0;
        }
        if (requested == 0) FirstWords.clearLanguageContext();
        reset();
        p.sendSystemMessage(Component.literal("[WTY AMBIENT] " + label(requested) + ". Preferência salva no mundo."));
        return 1;
    }
    private static String label(int m) {
        return switch(m) { case 1 -> "Prévia automática em texto"; case 2 -> "Voz fictícia original (sintética)"; default -> "Desligado"; };
    }
    static int status(ServerPlayer p) {
        if (!VoiceConsent.privateOwner(p)) return 0;
        p.sendSystemMessage(Component.literal("[WTY AMBIENT] " + (VoiceConsent.ambientMode(p)==2?"Síntese suspensa nesta fase":label(VoiceConsent.ambientMode(p)))));
        return 1;
    }
    static NativeGrammar.Intent choose(boolean underground,boolean changed,int roll) {
        if (roll < 0 || roll > 3 || roll == 0) return null;
        if (underground && changed) return NativeGrammar.Intent.EXPLORE;
        return switch(roll) { case 1 -> NativeGrammar.Intent.UNDERSTAND; case 2 -> NativeGrammar.Intent.REFLECT; default -> NativeGrammar.Intent.EXPLORE; };
    }
    private static boolean priorUnderground;
    static void tick(MinecraftServer server) {
        if (server.isDedicatedServer() || server.isPublished() || server.getPlayerList().getPlayerCount()!=1) {
            reset(); return;
        }
        // No per-tick dictionary, context, or saved-data lookup.
        if (server.overworld().getGameTime() % 20 != 0) return;
        var p = server.getPlayerList().getPlayers().getFirst();
        int currentMode = VoiceConsent.ambientMode(p);
        if (currentMode != 1 || !LanguageAcquisition.conversationEnabled(p) || !FirstWords.enabled()) {
            reset(); return;
        }
        long now = server.overworld().getGameTime();
        boolean underground = !p.serverLevel().canSeeSky(p.blockPosition()) && p.getY() < p.serverLevel().getSeaLevel();
        if (world != server || !p.getUUID().equals(owner) || mode != currentMode) {
            world=server; owner=p.getUUID(); mode=currentMode; next=now+600; previous="";
            priorUnderground=underground;
            return;
        }
        if (now < next) return;
        if (!LanguageAcquisition.idleForSpeech(p) || FirstWords.busy() || VoicePlayback.isPlaying(p.getUUID())) {
            next=now+100; return;
        }
        var random = ThreadLocalRandom.current();
        next=now+1800+random.nextInt(1801);
        var intent=choose(underground,underground!=priorUnderground,random.nextInt(4));
        priorUnderground=underground;
        if(intent==null) {
            System.out.println("[WTY AMBIENT] CHOSEN_SILENCE");
            return;
        }
        String line=NativeGrammar.compose(intent,underground,previous,LanguageMemory.get(p).lexicon.familiarWords(),random);
        if(line.isBlank()) return;
        if(currentMode==1) {
            p.sendSystemMessage(Component.literal("[WTY — PRÉVIA AUTOMÁTICA] "+line));
            previous=line;
            System.out.println("[WTY AMBIENT] TEXT | intent="+intent);
        } else {
            var origin=VoiceRuntime.source(p);
            if(origin==null) return;
            // test=true keeps the existing synthesis path separate from fragment composition.
            p.sendSystemMessage(Component.literal("[WTY — VOZ FICTÍCIA ORIGINAL]"));
            FirstWords.request(p,origin,FirstWords.Intent.GREETING,true,
                    last -> new FreeExpression.Line(FreeExpression.Intent.MONOLOGUE,FreeExpression.Tone.QUIET,line,FreeExpression.Topic.OWN_GOAL),
                    () -> FirstWords.enabled() && VoiceConsent.ambientMode(p)==2 && LanguageAcquisition.conversationEnabled(p));
            previous=line;
            System.out.println("[WTY AMBIENT] ORIGINAL_REQUEST | intent="+intent);
        }
    }
}
