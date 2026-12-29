package wasthatyou.voice;

import com.google.gson.JsonParser;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.commands.Commands;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import wasthatyou.darkness.events.DreadDirector;
import static wasthatyou.voice.UnfinishedEchoRules.*;

/** Optional, owner-only spatial voice manifestation. DREAD owns its automatic scheduling. */
public final class UnfinishedEcho {
    private UnfinishedEcho(){}
    private static final class Session {
        final MinecraftServer server;final ServerLevel level;final UUID owner;final Vec3 origin;
        final long started;final boolean original,manual,nearReply;final Kind kind;
        CompletableFuture<Boolean> pending;Object handle;
        Session(ServerPlayer p,Vec3 origin,Kind kind,boolean original,boolean manual,boolean nearReply){
            server=p.getServer();level=p.serverLevel();owner=p.getUUID();this.origin=origin;this.kind=kind;
            this.original=original;this.manual=manual;this.nearReply=nearReply;started=level.getGameTime();
        }
    }
    private static Session session;
    private static boolean installed(){return FabricLoader.getInstance().isModLoaded("voicechat");}
    private static boolean connected(ServerPlayer p){
        if(!installed()||!WTYVoicePlugin.isAvailable())return false;
        var api=WTYVoicePlugin.getServerApi();if(api==null)return false;
        var conn=api.getConnectionOf(p.getUUID());
        return conn!=null&&conn.isConnected()&&!conn.isDisabled()&&!conn.isInGroup();
    }
    private static boolean eligible(ServerPlayer p,boolean manual){
        return p!=null&&p.isAlive()&&!p.isSpectator()&&!p.isSleeping()&&(manual||!p.isCreative())
            &&p.serverLevel().dimension().equals(Level.OVERWORLD)&&VoiceConsent.privateOwner(p)&&connected(p);
    }
    public static boolean active(){return session!=null;}
    public static boolean available(ServerPlayer p){
        if(!eligible(p,false)||active()||!FirstWords.enabled()||FirstWords.busy()
                ||VoicePlayback.isPlaying(p.getUUID())||!VoiceEcho.dreadQuiet(p))return false;
        return VoiceConsent.dreadOriginalAllowed(p)||VoiceEcho.dreadHasSample(p,false);
    }
    public static boolean tryAutomatic(ServerPlayer p){
        if(!available(p))return false;
        var memory=DreadMemory.get(p);
        Kind kind=choose(VoiceConsent.dreadOriginalAllowed(p),VoiceEcho.dreadHasSample(p,false),memory.lastKind(),p.getRandom()::nextInt);
        return kind!=null&&start(p,kind,false);
    }
    private static Vec3 source(ServerPlayer p){
        var l=p.serverLevel();Vec3 f=p.getLookAngle();
        double heading=Math.atan2(f.z,f.x);
        for(int i=0;i<14;i++){
            double a=heading+Math.PI+(l.random.nextDouble()-.5)*Math.PI*.8,r=7+l.random.nextInt(8);
            BlockPos q=BlockPos.containing(p.position().add(Math.cos(a)*r,0,Math.sin(a)*r));
            for(int dy:new int[]{0,-1,1,-2,2,3,-3}){
                BlockPos floor=q.above(dy),below=floor.below(),head=floor.above();
                if(!l.hasChunkAt(floor)||!l.hasChunkAt(below)||!l.hasChunkAt(head)||!l.getWorldBorder().isWithinBounds(floor))continue;
                if(!l.getBlockState(below).isSolidRender(l,below)||!l.getFluidState(floor).isEmpty()
                        ||!l.getBlockState(floor).getCollisionShape(l,floor).isEmpty()
                        ||!l.getBlockState(head).getCollisionShape(l,head).isEmpty())continue;
                return Vec3.atBottomCenterOf(floor).add(0,1.3,0);
            }
        }
        return null;
    }
    private static Context context(ServerPlayer p){
        var l=p.serverLevel();var item=p.getMainHandItem();
        boolean pick=item.is(Items.WOODEN_PICKAXE)||item.is(Items.STONE_PICKAXE)||item.is(Items.IRON_PICKAXE)
            ||item.is(Items.GOLDEN_PICKAXE)||item.is(Items.DIAMOND_PICKAXE)||item.is(Items.NETHERITE_PICKAXE);
        if(pick)return Context.MINING;
        if(!l.canSeeSky(p.blockPosition().above())&&p.getY()<l.getSeaLevel())return Context.CAVE;
        var bed=p.getRespawnPosition();
        if(bed!=null&&p.getRespawnDimension().equals(l.dimension())&&bed.distSqr(p.blockPosition())<18*18)return Context.NEAR_BED;
        long t=Math.floorMod(l.getDayTime(),24000L);
        return t>=13000&&t<23000?Context.NIGHT:Context.SURFACE;
    }
    private static String choosePhrase(Context context,Kind kind,Set<String> familiar,boolean ai,String previous,int seed){
        var choices=prefer(candidates(context,kind),familiar,previous);
        if(choices.isEmpty())return null;
        if(ai&&kind==Kind.CONTEXTUAL_SPEECH){
            try{
                var request=LocalLanguageModel.dreadChoice(context.name(),choices);
                String raw=request==null?null:request.get(4,TimeUnit.SECONDS);
                if(raw!=null&&raw.length()<1000){
                    var obj=JsonParser.parseString(raw).getAsJsonObject();
                    if(obj.keySet().equals(Set.of("phrase"))&&obj.get("phrase").isJsonPrimitive()&&obj.get("phrase").getAsJsonPrimitive().isString()){
                        String allowed=validateChoice(obj.get("phrase").getAsString(),choices);
                        if(allowed!=null)return allowed;
                    }
                }
            }catch(InterruptedException e){Thread.currentThread().interrupt();return null;}
            catch(Exception ignored){/* Offline/busy model falls back to safe local candidates. */}
        }
        return choices.get(Math.floorMod(seed,choices.size()));
    }
    public static boolean nearReplyAvailable(ServerPlayer p){
        return eligible(p,false)&&VoiceConsent.dreadReplyAllowed(p)&&!active()&&FirstWords.enabled()&&!FirstWords.busy()&&VoiceEcho.nearReplyReady(p);
    }
    public static boolean tryNearReply(ServerPlayer p,boolean manual){
        return (manual?eligible(p,true)&&VoiceConsent.dreadReplyAllowed(p):nearReplyAvailable(p))&&start(p,Kind.INTERRUPTED_SPEECH,manual,true);
    }
    private static boolean start(ServerPlayer p,Kind kind,boolean manual){return start(p,kind,manual,false);}
    private static boolean start(ServerPlayer p,Kind kind,boolean manual,boolean nearReply){
        if(!eligible(p,manual)||active()||!DreadDirector.voiceOpportunityFree()||FirstWords.busy()
                ||VoicePlayback.isPlaying(p.getUUID())||!FirstWords.enabled()||!manual&&!(nearReply?VoiceEcho.nearReplyReady(p):VoiceEcho.dreadQuiet(p)))return false;
        boolean original=switch(kind){
            case FALSE_VOICE,CONTEXTUAL_SPEECH -> true;
            case MEMORY_ECHO,IMPERFECT_MIMICRY -> false;
            case INTERRUPTED_SPEECH -> VoiceConsent.dreadOriginalAllowed(p);
        };
        if(original?!VoiceConsent.dreadOriginalAllowed(p):!VoiceEcho.dreadReady(p,manual))return false;
        Vec3 origin=source(p);if(origin==null)return false;
        Session s=new Session(p,origin,kind,original,manual,nearReply);session=s;
        boolean accepted=false;
        try{
            if(original){
                Context context=context(p);int seed=p.getRandom().nextInt();
                // Only tokens from our fixed in-game candidate set can leave the memory layer.
                Set<String> familiar=new HashSet<>();
                if(LanguageAcquisition.learningEnabled(p)){
                    var learned=LanguageMemory.get(p).lexicon.familiarWords();
                    for(String line:candidates(context,kind))for(String token:normalize(line).split(" "))
                        if(learned.contains(token))familiar.add(token);
                }
                Set<String> words=Set.copyOf(familiar);
                boolean ai=VoiceConsent.dreadOllamaAllowed(p);
                s.pending=FirstWords.requestDread(p,origin,kind,
                    history->choosePhrase(context,kind,words,ai,history,seed),()->valid(s,p),seed);
                accepted=!s.pending.isDone()||!s.pending.isCompletedExceptionally()&&Boolean.TRUE.equals(s.pending.getNow(false));
            }else{
                accepted=VoiceEcho.playDread(p,origin,kind,manual);
                if(accepted)s.handle=VoicePlayback.playbackHandle(p.getUUID());
            }
            if(accepted){
                DreadMemory.get(p).markKind(kind);
                System.out.println("[WTY DREAD VOICE] "+kind+" | "+(original?"fictional":"own authorized clip"));
            }
            return accepted;
        }finally{if(!accepted&&session==s)session=null;}
    }
    private static boolean valid(Session s,ServerPlayer p){
        return session==s&&p!=null&&p.getServer()==s.server&&p.serverLevel()==s.level&&p.getUUID().equals(s.owner)
            &&eligible(p,s.manual)&&DreadDirector.voicePhysicalFree()&&s.origin.distanceToSqr(p.position())<=24*24
            &&s.level.hasChunkAt(BlockPos.containing(s.origin))&&s.level.getGameTime()-s.started<=SESSION_LIMIT
            &&(s.original?VoiceConsent.dreadOriginalAllowed(p):VoiceConsent.dreadEchoAllowed(p))
            &&(!s.nearReply||VoiceConsent.dreadReplyAllowed(p));
    }
    static boolean playbackAllowed(ServerPlayer p){Session s=session;return s!=null&&valid(s,p);}
    static void tick(MinecraftServer server){
        Session s=session;if(s==null)return;
        if(s.server!=server){reset();return;}
        var p=server.getPlayerList().getPlayer(s.owner);
        if(!valid(s,p)){reset();return;}
        if(s.pending!=null){
            if(!s.pending.isDone())return;
            if(s.pending.isCompletedExceptionally()||!Boolean.TRUE.equals(s.pending.getNow(false))){reset();return;}
            s.pending=null;s.handle=VoicePlayback.playbackHandle(s.owner);
        }
        if(s.handle==null||VoicePlayback.playbackHandle(s.owner)!=s.handle)session=null;
    }
    public static void stopNearReply(ServerPlayer p){if(session!=null&&session.nearReply&&p.getUUID().equals(session.owner))reset();}
    static void stop(ServerPlayer p){if(session!=null&&p.getUUID().equals(session.owner))reset();}
    static void reset(){
        Session s=session;session=null;if(s==null)return;
        if(s.pending!=null)s.pending.cancel(false);
        if(installed()){
            VoicePlayback.stopScope(s.owner,VoicePlayback.Scope.DREAD_ORIGINAL);
            VoicePlayback.stopScope(s.owner,VoicePlayback.Scope.DREAD_ECHO);
        }
    }
    private static int configure(ServerPlayer p,String feature,boolean on){
        boolean ok=VoiceConsent.setDread(p,feature,on);
        tell(p,ok?feature+" "+(on?"ON":"OFF")+(feature.equals("echo")&&!on?" | memória fixada apagada":"")
            :"Preferência indisponível: autorize escuta e aprendizado antes de echo, ou original antes de ollama; reply exige escuta e original.");
        return ok?1:0;
    }
    private static int status(ServerPlayer p){
        tell(p,"original="+VoiceConsent.dreadOriginalAllowed(p)+" | echo="+VoiceConsent.dreadEchoAllowed(p)
            +" | reply="+VoiceConsent.dreadReplyAllowed(p)+" | ollama="+VoiceConsent.dreadOllamaAllowed(p)+" | slots="+DreadMemory.get(p).count()+"/"+DreadMemory.SLOTS
            +" | last="+DreadMemory.get(p).lastKind()+" | voicechat="+connected(p)+" | active="+active());
        return 1;
    }
    private static int test(ServerPlayer p,Kind kind){
        if(!start(p,kind,true)){
            tell(p,"Teste indisponível: confira consentimento, Voice Chat, espaço atrás, gravações reconhecidas e manifestações ocupadas.");return 0;
        }
        DreadDirector.noteVoiceTest(p.serverLevel());tell(p,"Teste de "+kind+" solicitado; síntese original pode levar alguns segundos.");return 1;
    }
    static com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> commands(){
        var root=Commands.literal("dread").executes(ctx->status(ctx.getSource().getPlayerOrException()));
        for(String feature:List.of("echo","original","ollama","reply"))root.then(Commands.literal(feature)
            .then(Commands.literal("on").executes(ctx->configure(ctx.getSource().getPlayerOrException(),feature,true)))
            .then(Commands.literal("off").executes(ctx->configure(ctx.getSource().getPlayerOrException(),feature,false))));
        var test=Commands.literal("test");
        for(Kind kind:Kind.values())test.then(Commands.literal(kind.name().toLowerCase(Locale.ROOT)).executes(ctx->test(ctx.getSource().getPlayerOrException(),kind)));
        root.then(test).then(Commands.literal("off").executes(ctx->{
            var p=ctx.getSource().getPlayerOrException();boolean a=VoiceConsent.setDread(p,"echo",false);
            boolean b=VoiceConsent.setDread(p,"original",false);tell(p,"Unfinished Echo desligado.");return a&&b?1:0;
        }));
        root.then(Commands.literal("memory")
            .then(Commands.literal("pin").then(Commands.argument("slot",com.mojang.brigadier.arguments.IntegerArgumentType.integer(1,DreadMemory.SLOTS)).executes(ctx->{
                var p=ctx.getSource().getPlayerOrException();int slot=com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(ctx,"slot")-1;
                boolean ok=installed()&&VoiceEcho.pinDread(p,slot);tell(p,ok?"Gravação de jogo reconhecida fixada neste mundo.":"Nenhuma gravação curta de jogo autorizada disponível.");return ok?1:0;
            })))
            .then(Commands.literal("clear").executes(ctx->{
                var p=ctx.getSource().getPlayerOrException();stop(p);boolean ok=DreadMemory.get(p).erase();
                tell(p,ok?"Memória Unfinished Echo apagada.":"Formato incompatível; memória bloqueada.");return ok?1:0;
            })));
        return root;
    }
    private static void tell(ServerPlayer p,String message){p.sendSystemMessage(Component.literal("[WTY DREAD VOICE] "+message));}
}
