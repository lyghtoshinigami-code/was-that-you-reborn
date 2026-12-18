package wasthatyou.darkness.events;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.Vec3;
import wasthatyou.darkness.DarknessMilestones;
import wasthatyou.darkness.DarknessRules;

public final class BlackoutEvents {
    private record Encounter(int kind,int id,ServerLevel level,UUID owner,BlackoutRegion region,
                             long end,ListeningEntity entity){}
    private static Encounter active;
    private static long nextEligible;
    private static int sequence;
    private BlackoutEvents(){}
    public static void initialize(){
        EncounterEntities.initialize();
        PayloadTypeRegistry.playS2C().register(EncounterPayload.TYPE,EncounterPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(NoiseMeterPayload.TYPE,NoiseMeterPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(HearingConsentPayload.Request.TYPE,HearingConsentPayload.Request.CODEC);
        PayloadTypeRegistry.playS2C().register(HearingConsentPayload.State.TYPE,HearingConsentPayload.State.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(HearingConsentPayload.Request.TYPE,(packet,ctx)->ctx.server().execute(()->{
            var p=ctx.player();if(p.hasDisconnected())return;
            if(packet.action()==1)EncounterVoiceActivity.allow(p.getUUID(),true); // legacy event-only client
            else if(packet.action()==2)EncounterVoiceActivity.allow(p.getUUID(),false);
            else if(packet.action()==3)EncounterVoiceActivity.allowNormal(p.getUUID());
            else if(packet.action()!=0&&packet.action()!=4)return;
            boolean broad=packet.action()>=2;
            if(ServerPlayNetworking.canSend(p,HearingConsentPayload.State.TYPE))
                ServerPlayNetworking.send(p,new HearingConsentPayload.State(broad?EncounterVoiceActivity.normalAllowed(p.getUUID()):EncounterVoiceActivity.allowed(p.getUUID())));
        }));
        ServerLifecycleEvents.SERVER_STARTED.register(s->{active=null;DeadSilenceNoise.clear();sequence=0;nextEligible=s.overworld().getGameTime()+EncounterRules.INITIAL_DELAY;EncounterVoiceActivity.clear();});
        ServerLifecycleEvents.SERVER_STOPPING.register(s->{end(s,false);EncounterVoiceActivity.clear();});
        ServerPlayConnectionEvents.DISCONNECT.register((handler,s)->{
            var p=handler.player;EncounterVoiceActivity.forget(p.getUUID());
            if(active!=null&&active.owner().equals(p.getUUID()))end(s,false);
        });
        ServerTickEvents.END_SERVER_TICK.register(BlackoutEvents::tick);
        CommandRegistrationCallback.EVENT.register((d,r,e)->d.register(Commands.literal("wtydark")
            .then(Commands.literal("ai").requires(s->s.hasPermission(2))
                .then(Commands.argument("action",com.mojang.brigadier.arguments.StringArgumentType.word())
                    .suggests((ctx,builder)->net.minecraft.commands.SharedSuggestionProvider.suggest(
                        java.util.List.of("status","animations","night","observe","patrol","stand","noise","search","sight","swipe","route","vertical","crawl","face_to_face","grab_roar","blackout_stare","silent_release"),builder))
                    .executes(ctx->diagnose(ctx.getSource().getPlayerOrException(),
                        com.mojang.brigadier.arguments.StringArgumentType.getString(ctx,"action")))))
            .then(Commands.literal("spawn").requires(s->s.hasPermission(2)).executes(c->spawnPreview(c.getSource().getPlayerOrException())?1:0))
            .then(Commands.literal("spawn_legacy").requires(s->s.hasPermission(2)).executes(c->spawnPreview(c.getSource().getPlayerOrException(),false,false)?1:0))
            .then(Commands.literal("transform_legacy").requires(s->s.hasPermission(2)).executes(c->spawnPreview(c.getSource().getPlayerOrException(),true,false)?1:0))
            .then(Commands.literal("traversal_preview").requires(s->s.hasPermission(2))
                .then(Commands.argument("clip",com.mojang.brigadier.arguments.StringArgumentType.word())
                    .suggests((ctx,builder)->{
                        for(int id=1;id<=(PursuerV9Assets.fullAnimations()?PursuerAnimationCatalog.COUNT:9);id++){
                            String name=PursuerAnimationCatalog.name(id);
                            if(name.startsWith(builder.getRemainingLowerCase()))builder.suggest(name);
                        }
                        return builder.buildFuture();
                    })
                    .executes(c->PursuerComparison.spawnTraversal(c.getSource().getPlayerOrException(),
                        com.mojang.brigadier.arguments.StringArgumentType.getString(c,"clip"))?1:0)))
            .then(Commands.literal("animation_preview").requires(s->s.hasPermission(2))
                .then(Commands.argument("clip",com.mojang.brigadier.arguments.StringArgumentType.word())
                    .suggests((ctx,builder)->{
                        for(int id=1;id<=(PursuerV9Assets.fullAnimations()?PursuerAnimationCatalog.COUNT:9);id++){
                            String name=PursuerAnimationCatalog.name(id);
                            if(name.startsWith(builder.getRemainingLowerCase()))builder.suggest(name);
                        }
                        return builder.buildFuture();
                    })
                    .executes(c->PursuerComparison.spawnTraversal(c.getSource().getPlayerOrException(),
                        com.mojang.brigadier.arguments.StringArgumentType.getString(c,"clip"))?1:0)))
            .then(Commands.literal("compare").requires(s->s.hasPermission(2)).executes(c->PursuerComparison.spawn(c.getSource().getPlayerOrException())?1:0))
            .then(Commands.literal("spawn_v9").requires(s->s.hasPermission(2)).executes(c->spawnV9Preview(c.getSource().getPlayerOrException())?1:0))
            .then(Commands.literal("transform").requires(s->s.hasPermission(2)).executes(c->spawnPreview(c.getSource().getPlayerOrException(),true)?1:0))
            .then(Commands.literal("blackout").requires(s->s.hasPermission(2)).executes(c->start(c.getSource().getPlayerOrException(),EncounterRules.BLACKOUT,true)?1:0))
            .then(Commands.literal("dead_silence").requires(s->s.hasPermission(2)).executes(c->start(c.getSource().getPlayerOrException(),EncounterRules.DEAD_SILENCE,true)?1:0))
            .then(Commands.literal("stop").requires(s->s.hasPermission(2)).executes(c->{end(c.getSource().getServer(),false);ManifestationController.stop();Omnipresence.pauseForPreview(c.getSource().getServer());return 1;}))));
    }
    private static int diagnose(ServerPlayer player,String action){
        var mob=ManifestationController.listener();
        boolean ok;
        if(action.equals("animations")){
            player.sendSystemMessage(net.minecraft.network.chat.Component.literal("[WTY] "+PursuerV9Assets.status()));
            return PursuerV9Assets.fullAnimations()?1:0;
        }
        if(action.equals("status"))ok=true;
        else if(action.equals("night"))
            ok=eligible(player)&&!eventActive()&&PursuerManifestations.spawnNight(player);
        else ok=mob!=null&&mob.level()==player.level()&&mob.diagnose(player,action);
        mob=ManifestationController.listener();
        String state=mob!=null&&mob.level()==player.level()?mob.diagnostics():ManifestationController.form().name()+" assets=["+PursuerV9Assets.status()+"]";
        player.sendSystemMessage(net.minecraft.network.chat.Component.literal("[WTY] "+action+
            (ok?" OK ":" indisponível neste estado ")+state+" / "+Omnipresence.status(player)));
        return ok?1:0;
    }
    private static boolean eligible(ServerPlayer p){
        return p.isAlive()&&!p.isCreative()&&!p.isSpectator()&&!p.isSleeping()&&p.serverLevel().dimension().equals(Level.OVERWORLD);
    }
    private static boolean inside(Encounter e,ServerPlayer p){
        var pos=p.blockPosition();
        return p.serverLevel()==e.level()&&e.region().contains(pos.getX(),pos.getY(),pos.getZ());
    }
    public static boolean physicalFor(ServerPlayer p){
        var e=active;
        return e!=null&&e.entity()!=null&&e.entity().isAlive()&&inside(e,p);
    }
    public static boolean silence(ServerPlayer p){var e=active;return e!=null&&e.kind()==EncounterRules.DEAD_SILENCE&&inside(e,p);}
    public static boolean eventActive(){return active!=null;}
    public static boolean suppresses(ServerPlayer p){var e=active;return e!=null&&inside(e,p);}
    /** The event creature listens to all living sound sources, not only players.
     * This dispatch never supplies a live position outside an actual emitted noise. */
    public static void acousticNoise(ServerLevel level,Vec3 position,net.minecraft.world.entity.Entity source,int score){
        var e=active;
        if(e==null||e.kind()!=EncounterRules.DEAD_SILENCE||e.level()!=level||e.entity()==null||score<=0)return;
        if(source==e.entity()||source instanceof ListeningEntity||source instanceof OtherPresenceEntity)return;
        var q=BlockPos.containing(position);
        if(!e.region().contains(q.getX(),q.getY(),q.getZ()))return;
        if(source instanceof ServerPlayer p){
            if(!eligible(p)||!inside(e,p))return;
            reportGameNoise(p,score);
        }
        e.entity().hearAcoustic(position,source instanceof net.minecraft.world.entity.LivingEntity living?living:null,Math.min(100,(int)Math.round(score*1.25)));
    }
    private static void acousticVoice(Encounter e,ServerPlayer p,int score){
        if(e.entity()!=null&&score>0)e.entity().hearAcoustic(p.position(),p,Math.min(100,(int)Math.round(score*1.15)));
    }
    public static void reportGameNoise(ServerPlayer p,int score){
        var e=active;
        if(e!=null&&e.kind()==EncounterRules.DEAD_SILENCE&&eligible(p)&&inside(e,p))
            DeadSilenceNoise.game(p.getUUID(),score,e.level().getGameTime());
    }
    public static void hear(ServerLevel level,Vec3 source,double radius,ServerPlayer player){
        // ManifestationController already enforces one physical listener.
        // Avoid a 200-block entity query for every ordinary game event.
        var mob=ManifestationController.normalListener();
        if(mob==null||mob.level()!=level)return;
        if(PursuerPerception.canHear(player==null||player.isAlive()&&!player.isCreative()&&!player.isSpectator(),true,mob.position().distanceTo(source),radius*mob.hearingMultiplier()))
            mob.hearWorldSound(source,player);
    }
    private static ListeningEntity spawn(ServerPlayer p,BlackoutRegion region){
        var l=p.serverLevel();var base=p.blockPosition();
        for(int attempt=0;attempt<24;attempt++){
            double angle=attempt*Math.PI/12.0;
            int dx=(int)Math.round(Math.cos(angle)*7),dz=(int)Math.round(Math.sin(angle)*7);
            for(int dy:new int[]{0,-1,1,-2,2}){
                BlockPos q=base.offset(dx,dy,dz);
                if(!region.contains(q.getX(),q.getY(),q.getZ())||!l.hasChunkAt(q)||!l.getBlockState(q.below()).isSolidRender(l,q.below()))continue;
                var mob=EncounterEntities.LISTENER.create(l);
                if(mob==null)return null;
                mob.moveTo(q.getX()+0.5,q.getY(),q.getZ()+0.5,0,0);
                if(!l.noCollision(mob)||l.containsAnyLiquid(mob.getBoundingBox())){mob.discard();continue;}
                mob.bind(region);mob.markTemporary();mob.beginSilenceIntro();
                if(l.addFreshEntity(mob)&&ManifestationController.owns(mob))return mob;
                mob.discard();
            }
        }
        return null;
    }
    private static boolean spawnPreview(ServerPlayer p){return spawnPreview(p,false);}
    private static boolean spawnV9Preview(ServerPlayer p){
        if(!PursuerV9Assets.available()){
            p.sendSystemMessage(net.minecraft.network.chat.Component.literal("V9.7 ausente. Instale os quatro assets com scripts/install-pursuer-v9.ps1 e reinicie."));
            return false;
        }
        if(!ManifestationController.free()||eventActive()){
            p.sendSystemMessage(net.minecraft.network.chat.Component.literal("Use /wtydark stop antes de testar o outro modelo."));
            return false;
        }
        return spawnPreview(p,false,true);
    }
    private static boolean spawnPreview(ServerPlayer p,boolean morph){return spawnPreview(p,morph,true);}
    private static boolean spawnPreview(ServerPlayer p,boolean morph,boolean v9){
        if(!ManifestationController.free()||eventActive())return false;
        var level=p.serverLevel();
        var forward=p.getLookAngle();
        double angle=Math.atan2(forward.z,forward.x);
        for(int distance:new int[]{3,5,7}){
            for(int offset:new int[]{0,1,-1,2,-2,3,-3,4}){
                double a=angle+offset*Math.PI/4;
                BlockPos base=p.blockPosition().offset((int)Math.round(Math.cos(a)*distance),0,(int)Math.round(Math.sin(a)*distance));
                for(int dy:new int[]{0,1,-1,2,-2}){
                    BlockPos q=base.above(dy);
                    if(!level.hasChunkAt(q)||!level.getBlockState(q.below()).isSolidRender(level,q.below()))continue;
                    var mob=EncounterEntities.LISTENER.create(level);
                    if(mob==null)return false;
                    mob.moveTo(q.getX()+0.5,q.getY(),q.getZ()+0.5,p.getYRot()+180,0);
                    mob.v9Preview(v9);
                    if(level.noCollision(mob)&&!level.containsAnyLiquid(mob.getBoundingBox())
                            &&!mob.getBoundingBox().intersects(p.getBoundingBox())){
                        mob.markTemporary();
                        if(morph)mob.beginTransformation(p);
                        if(level.addFreshEntity(mob)&&ManifestationController.owns(mob))return true;
                    }
                    mob.discard();
                }
            }
        }
        System.out.println("[WTY PURSUER] Manual spawn refused: no clear ground and space.");
        return false;
    }
    private static boolean start(ServerPlayer p,int kind,boolean forced){
        if(active!=null||!eligible(p)||!ServerPlayNetworking.canSend(p,EncounterPayload.TYPE))return false;
        if(!ManifestationController.availableForEvent())return false;
        PursuerManifestations.releaseNightPatrol();
        if(!ManifestationController.free()||PursuerManifestations.near(p,32)){System.out.println("[WTY ENCOUNTER] start refused: active body");return false;}
        var l=p.serverLevel();var pos=p.blockPosition();
        var region=new BlackoutRegion(pos.getX(),pos.getY(),pos.getZ(),EncounterRules.RADIUS,EncounterRules.HALF_HEIGHT);
        ListeningEntity mob=kind==EncounterRules.DEAD_SILENCE?spawn(p,region):null;
        if(kind==EncounterRules.DEAD_SILENCE&&mob==null){System.out.println("[WTY ENCOUNTER] no collision-free spawn");return false;}
        DeadSilenceNoise.clear();EncounterVoiceActivity.eligible(Set.of());
        active=new Encounter(kind,++sequence,l,p.getUUID(),region,l.getGameTime()+EncounterRules.DURATION+(kind==EncounterRules.DEAD_SILENCE?EncounterRules.SILENCE_INTRO_TICKS:0),mob);
        BlackoutLighting.set(l.getLightEngine(),region);
        if(mob!=null)l.sendParticles(net.minecraft.core.particles.ParticleTypes.LARGE_SMOKE,mob.getX(),mob.getY()+1.2,mob.getZ(),50,1.3,1.4,1.3,0.05);
        if(kind==EncounterRules.BLACKOUT)DarknessMilestones.award(p,"powerless");
        broadcast(p.getServer());
        System.out.println("[WTY ENCOUNTER] started "+kind+" | test="+forced);
        return true;
    }
    private static void broadcast(MinecraftServer s){
        var e=active;if(e==null)return;
        int remaining=(int)Math.max(0,e.end()-e.level().getGameTime());
        var payload=new EncounterPayload(e.kind(),e.id(),e.region(),remaining);
        for(ServerPlayer p:s.getPlayerList().getPlayers())
            if(p.serverLevel()==e.level()&&ServerPlayNetworking.canSend(p,EncounterPayload.TYPE))ServerPlayNetworking.send(p,payload);
    }
    private static void end(MinecraftServer s,boolean completed){
        var e=active;if(e==null)return;
        active=null;DeadSilenceNoise.clear();BlackoutLighting.set(e.level().getLightEngine(),null);
        if(e.entity()!=null&&(!completed||!e.entity().repelling()))e.entity().discard();
        EncounterVoiceActivity.eligible(Set.of());
        var payload=new EncounterPayload(0,e.id(),e.region(),0);
        for(ServerPlayer p:s.getPlayerList().getPlayers())
            if(ServerPlayNetworking.canSend(p,EncounterPayload.TYPE))ServerPlayNetworking.send(p,payload);
        var owner=s.getPlayerList().getPlayer(e.owner());
        if(completed&&owner!=null&&eligible(owner)&&e.kind()==EncounterRules.DEAD_SILENCE)DarknessMilestones.award(owner,"not_a_sound");
        nextEligible=s.overworld().getGameTime()+EncounterRules.COOLDOWN;
        System.out.println("[WTY ENCOUNTER] ended "+e.kind()+" completed="+completed);
    }
    private static void tickNormalVoice(){
        var mob=ManifestationController.normalListener();
        if(mob==null||!(mob.level() instanceof ServerLevel level)){
            EncounterVoiceActivity.eligible(Set.of());return;
        }
        var ids=new HashSet<UUID>();
        for(ServerPlayer p:level.players()){
            if(EncounterVoiceActivity.volumeAllowed(p.getUUID())&&mob.canHearVoice(p))ids.add(p.getUUID());
        }
        EncounterVoiceActivity.normalEligible(ids);
        // Only the latest scalar band reaches the server thread, not audio.
        for(ServerPlayer p:level.players()){
            if(!ids.contains(p.getUUID()))continue;
            var band=EncounterVoiceActivity.consumeVolume(p.getUUID());
            if(PursuerVoiceVolume.audible(band,mob.position().distanceTo(p.position())/mob.hearingMultiplier())&&mob.canHearVoice(p))
                mob.hear(p.position(),p);
        }
    }
    private static void tick(MinecraftServer s){
        long time=s.overworld().getGameTime();
        var e=active;
        if(e!=null){
            var owner=s.getPlayerList().getPlayer(e.owner());
            if(owner==null||!eligible(owner)||owner.serverLevel()!=e.level()){end(s,false);return;}
            if(time>=e.end()){end(s,true);return;}
            if(e.entity()!=null&&!ManifestationController.owns(e.entity())){end(s,false);return;}
            if(e.kind()==EncounterRules.DEAD_SILENCE){
                if(e.entity()!=null&&e.entity().silenceIntro()){
                    if(time%5==0)e.level().sendParticles(net.minecraft.core.particles.ParticleTypes.LARGE_SMOKE,e.entity().getX(),e.entity().getY()+1.1,e.entity().getZ(),8,1.6,1.3,1.6,0.035);
                    EncounterVoiceActivity.eligible(Set.of());
                    if(time%20==0)broadcast(s);
                    return;
                }
                var ids=new HashSet<UUID>();var players=new HashSet<UUID>();
                for(ServerPlayer p:e.level().players())if(eligible(p)&&inside(e,p)){
                    players.add(p.getUUID());
                    if(EncounterVoiceActivity.allowed(p.getUUID()))ids.add(p.getUUID());
                }
                EncounterVoiceActivity.eligible(ids);
                DeadSilenceNoise.retain(players);
                if(time%2==0)for(ServerPlayer p:e.level().players()){
                    UUID id=p.getUUID();if(!players.contains(id))continue;
                    boolean volume=EncounterVoiceActivity.volumeAllowed(id);
                    var band=EncounterVoiceActivity.consumeVolume(id);
                    if(volume){
                        DeadSilenceNoise.voice(id,band,time);
                        acousticVoice(e,p,DeadSilenceHearing.voiceScore(band));
                    }else{
                        if(!EncounterVoiceActivity.allowed(id))DeadSilenceNoise.forgetVoice(id);
                        else if(EncounterVoiceActivity.consume(id)){
                            // Legacy permission provides activity, never decoded volume.
                            DeadSilenceNoise.voice(id,PursuerVoiceVolume.Band.NORMAL,time);
                            acousticVoice(e,p,75);
                        }
                    }
                    if(ServerPlayNetworking.canSend(p,NoiseMeterPayload.TYPE))
                        ServerPlayNetworking.send(p,new NoiseMeterPayload(e.id(),DeadSilenceNoise.game(id,time),
                                EncounterVoiceActivity.allowed(id)?DeadSilenceNoise.voice(id,time):0,volume));
                }
            }
            if(e.kind()!=EncounterRules.DEAD_SILENCE)EncounterVoiceActivity.eligible(Set.of());
            if(time%20==0)broadcast(s);
            return;
        }
        tickNormalVoice();
        if(time<nextEligible||time%100!=0)return;
        nextEligible=time+100;
        for(ServerPlayer p:s.getPlayerList().getPlayers()){
            if(!eligible(p)||!ServerPlayNetworking.canSend(p,EncounterPayload.TYPE))continue;
            var l=p.serverLevel();var pos=p.blockPosition();
            if(l.canSeeSky(pos)||l.getBrightness(LightLayer.BLOCK,pos)<4||DarknessRules.effectiveSky(l.getBrightness(LightLayer.SKY,pos),l.getDayTime())>=4)continue;
            boolean heard=DarknessMilestones.earned(p,"something_is_wrong"),powerless=DarknessMilestones.earned(p,"powerless");
            boolean survived=DarknessMilestones.earned(p,"safe_for_now")||DarknessMilestones.earned(p,"not_yet");
            int kind=EncounterRules.available(time,heard,powerless,survived);
            if(kind==EncounterRules.NONE||l.random.nextInt(12)!=0)continue;
            if(kind==EncounterRules.DEAD_SILENCE&&l.random.nextBoolean())kind=EncounterRules.BLACKOUT;
            if(start(p,kind,false))return;
        }
    }
}
