package wasthatyou.darkness.events;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import wasthatyou.darkness.DarknessRuntime;

public final class OtherPresenceEvents {
    private static long next,nextAuto;
    private static int last=-1;
    private static boolean wasBusy, pendingSurvivalPlaytest;
    private OtherPresenceEvents(){}
    public static void initialize(){
        ServerLifecycleEvents.SERVER_STARTED.register(s->{OtherPresenceConfig.load();next=s.overworld().getGameTime()+OtherPresenceConfig.minInterval;last=-1;wasBusy=false;nextAuto=0;nextAmbient=0;pendingSurvivalPlaytest=!s.isDedicatedServer()&&Boolean.getBoolean("wty.otherSurvivalPlaytest");});
        ServerTickEvents.END_SERVER_TICK.register(OtherPresenceEvents::tick);
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents.ENTITY_LOAD.register((entity,level)->PresenceHostileTargets.install(entity));
        net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents.AFTER.register((world,player,pos,state,blockEntity)->{
            if(!(world instanceof ServerLevel level)||!(player instanceof ServerPlayer subject))return;
            NearMiss.mined(subject,pos);
            AlmostHuman.recordPlayerEdit(level,pos);
            PresenceMemory.get(level).removedWood(level,pos);
            PresenceMemory.get(level).invalidateStation(level,pos);
            for(var mob:level.getEntitiesOfClass(OtherPresenceEntity.class,new net.minecraft.world.phys.AABB(pos).inflate(40)))
                mob.observeBlockBreak(level,subject,pos,state);
        });
        net.fabricmc.fabric.api.event.player.AttackBlockCallback.EVENT.register((player,world,hand,pos,direction)->{
            if(world instanceof ServerLevel level&&player instanceof ServerPlayer subject&&level.hasChunkAt(pos)
                    &&level.getBlockState(pos).is(net.minecraft.tags.BlockTags.WOODEN_DOORS))NearMiss.knocked(subject,pos);
            return net.minecraft.world.InteractionResult.PASS;
        });
        CommandRegistrationCallback.EVENT.register((d,r,e)->{
            var root=Commands.literal("wtypresence").requires(s->s.hasPermission(2));
            for(var mode:PresenceRules.Mode.values())root.then(Commands.literal(mode.name().toLowerCase(java.util.Locale.ROOT)).executes(c->{var p=c.getSource().getPlayerOrException();boolean ok=mode==PresenceRules.Mode.CURIOSITY?spawnCuriosityTest(p,false):spawn(p,mode,true);if(ok)c.getSource().sendSuccess(()->net.minecraft.network.chat.Component.literal("WTY: "+mode+" spawned"),false);else c.getSource().sendFailure(net.minecraft.network.chat.Component.literal("WTY: spawn failed | form="+ManifestationController.form()+" | blackout="+BlackoutEvents.eventActive()+" | check free ground"));return ok?1:0;}));
            root.then(Commands.literal("memory").executes(c->{var p=c.getSource().getPlayerOrException();c.getSource().sendSuccess(()->net.minecraft.network.chat.Component.literal("WTY evidence: "+PresenceMemory.get(p.serverLevel()).size()+" | skills: "+PresenceMemory.get(p.serverLevel()).skillCount()+" | form: "+ManifestationController.form()),false);return 1;}));
            root.then(Commands.literal("auto")
                .executes(c->enableAuto(c.getSource().getPlayerOrException(),c.getSource()))
                .then(Commands.literal("on").executes(c->enableAuto(c.getSource().getPlayerOrException(),c.getSource())))
                .then(Commands.literal("off").executes(c->{
                    var p=c.getSource().getPlayerOrException();
                    var memory=PresenceMemory.get(p.serverLevel());
                    var owner=memory.autoOwner();
                    if(owner!=null&&!owner.equals(p.getUUID())){
                        c.getSource().sendFailure(net.minecraft.network.chat.Component.literal("WTY: modo automático pertence a outro jogador."));return 0;
                    }
                    memory.setAutoOwner(null);
                    var mob=trainingBody(p);if(mob!=null)mob.stopTrainingNow();
                    c.getSource().sendSuccess(()->net.minecraft.network.chat.Component.literal("WTY: modo automático desativado."),false);return 1;
                })));
            root.then(Commands.literal("companion").then(Commands.literal("on").executes(c->{
                var p=c.getSource().getPlayerOrException();boolean ok=spawnCuriosityTest(p,true);
                if(ok)c.getSource().sendSuccess(()->net.minecraft.network.chat.Component.literal("WTY training enabled. /wtypresence teach <text>"),false);
                else c.getSource().sendFailure(net.minecraft.network.chat.Component.literal("WTY training spawn failed"));
                return ok?1:0;
            })).then(Commands.literal("off").executes(c->{
                var p=c.getSource().getPlayerOrException();var memory=PresenceMemory.get(p.serverLevel());if(p.getUUID().equals(memory.autoOwner()))memory.setAutoOwner(null);var mob=trainingBody(p);if(mob==null)return 0;mob.stopTrainingNow();return 1;
            })));
            root.then(Commands.literal("teach").then(Commands.argument("text",com.mojang.brigadier.arguments.StringArgumentType.greedyString()).executes(c->{
                var p=c.getSource().getPlayerOrException();var mob=trainingBody(p);
                if(mob==null){c.getSource().sendFailure(net.minecraft.network.chat.Component.literal("WTY: enable companion first"));return 0;}
                return mob.submitInstruction(p,com.mojang.brigadier.arguments.StringArgumentType.getString(c,"text"))?1:0;
            })));
            root.then(Commands.literal("casa").executes(c->{
                var p=c.getSource().getPlayerOrException();var mob=trainingBody(p);
                if(mob==null||!mob.rememberHome(p)){c.getSource().sendFailure(net.minecraft.network.chat.Component.literal("WTY: ative o companheiro e fique em um piso livre dentro da casa."));return 0;}
                c.getSource().sendSuccess(()->net.minecraft.network.chat.Component.literal("WTY: casa registrada em "+p.blockPosition()),false);return 1;
            }));
            root.then(Commands.literal("solo").then(Commands.literal("on").executes(c->{
                var p=c.getSource().getPlayerOrException();var mob=trainingBody(p);
                if(mob==null||!mob.soloMode(p,true)){c.getSource().sendFailure(net.minecraft.network.chat.Component.literal("WTY: ative o companheiro primeiro."));return 0;}
                c.getSource().sendSuccess(()->net.minecraft.network.chat.Component.literal("WTY: autonomia independente ativa. Retorno a cada duas noites; chunks móveis ativos."),false);return 1;
            })).then(Commands.literal("off").executes(c->{
                var p=c.getSource().getPlayerOrException();var mob=trainingBody(p);
                if(mob==null||!mob.soloMode(p,false))return 0;
                var memory=PresenceMemory.get(p.serverLevel());if(p.getUUID().equals(memory.autoOwner()))memory.setAutoOwner(null);
                c.getSource().sendSuccess(()->net.minecraft.network.chat.Component.literal("WTY: autonomia independente desativada."),false);return 1;
            })));
            for(String alias:new String[]{"inventario","inventory"})root.then(Commands.literal(alias).executes(c->{
                var p=c.getSource().getPlayerOrException();var mob=ManifestationController.trainingBody(p);
                if(mob==null){c.getSource().sendFailure(net.minecraft.network.chat.Component.literal("WTY: nenhum humanoide em treinamento ativo."));return 0;}
                c.getSource().sendSuccess(()->net.minecraft.network.chat.Component.literal(mob.inventorySummary()),false);return 1;
            }));
            for(String alias:new String[]{"abrir","open"})root.then(Commands.literal(alias).executes(c->{
                var p=c.getSource().getPlayerOrException();var mob=trainingBody(p);
                if(mob==null||!mob.openCarriedInventory(p)){
                    c.getSource().sendFailure(net.minecraft.network.chat.Component.literal("WTY: nenhum humanoide seu disponível nesta dimensão."));return 0;
                }
                return 1;
            }));
            for(String alias:new String[]{"tp","teleportar"})root.then(Commands.literal(alias).executes(c->teleportToTrainingBody(c.getSource().getPlayerOrException(),c.getSource())));
            root.then(Commands.literal("status").executes(c->{
                var p=c.getSource().getPlayerOrException();var mob=trainingBody(p);
                if(mob==null)mob=ManifestationController.ambientBody();
                if(mob==null){c.getSource().sendFailure(net.minecraft.network.chat.Component.literal("WTY: no physical Other Presence"));return 0;}
                String report=mob.diagnostics();c.getSource().sendSuccess(()->net.minecraft.network.chat.Component.literal(report),false);return 1;
            }));
            var manifestation=Commands.literal("manifestation");
            var trace=Commands.literal("trace");
            for(var profile:OtherManifestations.Profile.values()){
                String name=profile.name().toLowerCase(java.util.Locale.ROOT);
                if(!profile.traceOnly())manifestation.then(Commands.literal(name).executes(c->{
                    var p=c.getSource().getPlayerOrException();
                    boolean ok=OtherManifestations.test(p,profile,true);
                    if(ok)DreadDirector.noteManual(p.serverLevel(),DreadRules.Event.GLIMPSE);
                    c.getSource().sendSuccess(()->net.minecraft.network.chat.Component.literal(ok?"WTY: "+name+" active":"WTY: no safe hidden site or another Other is active"),false);
                    return ok?1:0;
                }));
                if(profile.leavesTrace())trace.then(Commands.literal(name).executes(c->{
                    var p=c.getSource().getPlayerOrException();
                    boolean ok=OtherManifestations.test(p,profile,false);
                    if(ok)DreadDirector.noteManual(p.serverLevel(),DreadRules.Event.TRACE);
                    c.getSource().sendSuccess(()->net.minecraft.network.chat.Component.literal(ok?"WTY: "+name+" trace placed":"WTY: no safe hidden site"),false);
                    return ok?1:0;
                }));
            }
            root.then(manifestation).then(trace).then(Commands.literal("manifestations").executes(c->{
                var p=c.getSource().getPlayerOrException();
                c.getSource().sendSuccess(()->net.minecraft.network.chat.Component.literal(OtherManifestations.status(p.serverLevel())),false);
                return 1;
            }));
            var comfort=Commands.literal("comfort");
            for(var kind:FalseComfortRules.Anomaly.values()){
                var name=kind.name().toLowerCase(java.util.Locale.ROOT);
                comfort.then(Commands.literal(name).executes(c->{
                    var p=c.getSource().getPlayerOrException();boolean ok=DreadDirector.testComfort(p,kind);
                    c.getSource().sendSuccess(()->net.minecraft.network.chat.Component.literal(ok?"WTY: "+name+" illusion":"WTY: occupied or no safe hidden candidate"),false);
                    return ok?1:0;
                }));
            }
            comfort.then(Commands.literal("peace").executes(c->{
                var p=c.getSource().getPlayerOrException();boolean ok=DreadDirector.testPeace(p);
                c.getSource().sendSuccess(()->net.minecraft.network.chat.Component.literal(ok?"WTY: optional peace started":"WTY: occupied or wrong dimension"),false);return ok?1:0;
            })).then(Commands.literal("unfulfilled").executes(c->{
                var p=c.getSource().getPlayerOrException();boolean ok=DreadDirector.testUnfulfilled(p);
                c.getSource().sendSuccess(()->net.minecraft.network.chat.Component.literal(ok?"WTY: one cue; then quiet":"WTY: occupied or no safe origin"),false);return ok?1:0;
            })).then(Commands.literal("forget").executes(c->{
                var p=c.getSource().getPlayerOrException();
                if(!p.serverLevel().dimension().equals(net.minecraft.world.level.Level.OVERWORLD))return 0;
                FalseComfort.cancel(p);SafeHaven.forget(p);
                c.getSource().sendSuccess(()->net.minecraft.network.chat.Component.literal("WTY: your familiar sites cleared"),false);return 1;
            })).then(Commands.literal("cancel").executes(c->{
                FalseComfort.cancel(c.getSource().getPlayerOrException());return 1;
            }));
            var nearMiss=Commands.literal("nearmiss");
            for(var kind:NearMissRules.Kind.values()){
                var name=kind.name().toLowerCase(java.util.Locale.ROOT);
                nearMiss.then(Commands.literal(name).executes(c->{
                    var p=c.getSource().getPlayerOrException();boolean ok=DreadDirector.testNearMiss(p,kind);
                    c.getSource().sendSuccess(()->net.minecraft.network.chat.Component.literal(ok?"WTY: near miss "+name+" accepted":"WTY: occupied, missing permission/client or no suitable site"),false);return ok?1:0;
                }));
            }
            nearMiss.then(Commands.literal("cancel").executes(c->{
                var p=c.getSource().getPlayerOrException();NearMiss.cancel(p);FalseComfort.cancel(p);return 1;
            }));
            root.then(Commands.literal("dread").then(nearMiss).then(Commands.literal("audio").executes(c->{
                var p=c.getSource().getPlayerOrException();boolean ok=DreadDirector.testAudio(p);
                c.getSource().sendSuccess(()->net.minecraft.network.chat.Component.literal(ok?"WTY: DREAD audio test":"WTY: occupied, unsupported client or no safe origin"),false);
                return ok?1:0;
            })).then(comfort));
            d.register(root);
            d.register(Commands.literal("olha")
                .executes(c->{
                    var p=c.getSource().getPlayerOrException();var mob=trainingBody(p);
                    if(mob==null){c.getSource().sendFailure(net.minecraft.network.chat.Component.literal("WTY: ative /wtypresence companion on primeiro."));return 0;}
                    if(!mob.startLesson(p))return 0;
                    c.getSource().sendSuccess(()->net.minecraft.network.chat.Component.literal("WTY: observando por 60 segundos. /olha parar para voltar à autonomia."),false);return 1;
                })
                .then(Commands.literal("parar").executes(c->{
                    var p=c.getSource().getPlayerOrException();var mob=trainingBody(p);
                    if(mob==null||!mob.stopLesson(p)){c.getSource().sendFailure(net.minecraft.network.chat.Component.literal("WTY: nenhuma observação ativa."));return 0;}
                    return 1;
                })));
        });
    }
    private static int enableAuto(ServerPlayer p,net.minecraft.commands.CommandSourceStack source){
        var memory=PresenceMemory.get(p.serverLevel());
        if(memory.autoOwner()!=null&&!memory.autoOwner().equals(p.getUUID())){
            source.sendFailure(net.minecraft.network.chat.Component.literal("WTY: já existe outro dono do modo automático."));return 0;
        }
        ManifestationController.stopAmbient();
        memory.setAutoOwner(p.getUUID());
        var mob=trainingBody(p);
        boolean active=mob!=null&&(mob.soloActive()||mob.soloMode(p,true));
        if(!active&&ManifestationController.autoSlotFree())active=spawnCuriosityTest(p,true,true);
        nextAuto=p.serverLevel().getGameTime()+100;
        boolean spawned=active;
        source.sendSuccess(()->net.minecraft.network.chat.Component.literal(spawned?
            "WTY: autonomia automática ativa e salva neste mundo.":
            "WTY: autonomia automática salva; aguardando terreno livre e manifestação disponível."),false);
        return 1;
    }
    private static boolean tickAuto(MinecraftServer server,ServerLevel level){
        var owner=PresenceMemory.get(level).autoOwner();
        if(owner==null)return false;
        if(level.getGameTime()<nextAuto)return true;
        nextAuto=level.getGameTime()+100;
        var p=server.getPlayerList().getPlayer(owner);
        if(p==null||!p.isAlive())return true;
        var existing=trainingBody(p);
        if(existing!=null){
            if(existing.level()==p.level()){
                if(!existing.soloActive())existing.soloMode(p,true);
                if(existing.distanceToSqr(p)>48*48 && !existing.isPassenger() && !existing.isVehicle()){
                    Vec3 spot=concealed(p.serverLevel(),existing.position(),existing,p)
                            ? nearbyCover(p,existing) : null;
                    if(spot!=null){
                        existing.getNavigation().stop();
                        existing.teleportTo(spot.x,spot.y,spot.z);
                        existing.setDeltaMovement(Vec3.ZERO);
                        existing.fallDistance=0;
                    }else existing.getNavigation().moveTo(p,1.0);
                }
            }
            return true;
        }
        if(ManifestationController.autoSlotFree()&&!BlackoutEvents.eventActive())spawnCuriosityTest(p,true,true);
        return true;
    }
    private static int teleportToTrainingBody(ServerPlayer p,net.minecraft.commands.CommandSourceStack source){
        var mob=trainingBody(p);
        if(mob==null||!(mob.level() instanceof ServerLevel target)){
            source.sendFailure(net.minecraft.network.chat.Component.literal("WTY: nenhum humanoide seu em treinamento ativo. Verifique /wtypresence status ou /wtypresence auto."));return 0;
        }
        Vec3 destination=mob.position();
        if(!p.isSpectator()){
            destination=null;
            var origin=mob.blockPosition();
            search: for(int radius=1;radius<=4;radius++)for(int dy:new int[]{0,1,-1,2,-2})for(int dx=-radius;dx<=radius;dx++)for(int dz=-radius;dz<=radius;dz++){
                if(Math.max(Math.abs(dx),Math.abs(dz))!=radius)continue;
                var q=origin.offset(dx,dy,dz);
                if(!validGround(target,q)||!target.getWorldBorder().isWithinBounds(q))continue;
                if(target.getBlockState(q.below()).is(net.minecraft.world.level.block.Blocks.MAGMA_BLOCK))continue;
                var point=Vec3.atBottomCenterOf(q);
                var box=p.getBoundingBox().move(point.subtract(p.position()));
                if(!target.noCollision(p,box)||target.containsAnyLiquid(box)||box.intersects(mob.getBoundingBox()))continue;
                destination=point;break search;
            }
            if(destination==null){
                source.sendFailure(net.minecraft.network.chat.Component.literal("WTY: nenhum local livre perto do humanoide. Use /gamemode spectator e tente novamente."));return 0;
            }
        }
        var delta=mob.getEyePosition().subtract(destination.add(0,p.getEyeHeight(),0));
        float yaw=delta.horizontalDistanceSqr()<.0001?p.getYRot():(float)Math.toDegrees(Math.atan2(-delta.x,delta.z));
        float pitch=(float)-Math.toDegrees(Math.atan2(delta.y,Math.sqrt(delta.horizontalDistanceSqr())));
        p.stopRiding();
        p.teleportTo(target,destination.x,destination.y,destination.z,yaw,pitch);
        p.fallDistance=0;
        source.sendSuccess(()->net.minecraft.network.chat.Component.literal("WTY: humanoide localizado em "+mob.blockPosition().toShortString()+" | "+target.dimension().location()),false);
        return 1;
    }
    private static OtherPresenceEntity trainingBody(ServerPlayer p){
        return ManifestationController.trainingBody(p);
    }
    private static boolean eligible(ServerPlayer p){return p.isAlive()&&!p.isCreative()&&!p.isSpectator()&&!p.isSleeping()&&p.serverLevel().dimension().equals(Level.OVERWORLD);}
    private static void schedule(ServerLevel l){next=l.getGameTime()+OtherPresenceConfig.minInterval+l.random.nextInt(OtherPresenceConfig.maxInterval-OtherPresenceConfig.minInterval+1);}
    private static long nextAmbient;
    private static void tick(MinecraftServer s){
        // Legacy training remains explicitly accessible, never runs as background AI.
        PresenceSoloChunks.tick();
        // DREAD owns the optional psychological event clock through Omnipresence.
    }
    /** Conservative visibility: no spawn or reposition in the normal view cone, including body edges. */
    static boolean outsideView(ServerLevel l,Vec3 pos,Entity context){
        for(var p:l.players()){
            if(!p.isAlive()||p.isSpectator()||p.distanceToSqr(pos)>80*80)continue;
            var eye=p.getEyePosition();
            for(double[] offset:new double[][]{{0,.15,0},{0,.9,0},{0,1.7,0},{-.32,.9,0},{.32,.9,0},{0,.9,-.32},{0,.9,.32}}){
                Vec3 q=pos.add(offset[0],offset[1],offset[2]),d=q.subtract(eye);
                if(d.lengthSqr()<16)return false;
                if(d.normalize().dot(p.getLookAngle())>=.05&&ray(l,eye,q,context))return false;
            }
        }
        return true;
    }
    private static Vec3 ambientSpot(ServerPlayer owner,OtherPresenceEntity mob){
        var l=owner.serverLevel();Vec3 fallback=null;
        double angle=l.random.nextDouble()*Math.PI*2;
        for(int i=0;i<32;i++){
            double a=angle+i*2.399963;
            int radius=24+l.random.nextInt(15);
            BlockPos base=BlockPos.containing(owner.position().add(Math.cos(a)*radius,0,Math.sin(a)*radius));
            for(int dy:new int[]{0,1,-1,2,-2,3,-3,4,-4,6,-6}){
                var q=base.above(dy);
                if(!validGround(l,q)||!l.getWorldBorder().isWithinBounds(q)||l.getBlockState(q.below()).is(net.minecraft.world.level.block.Blocks.MAGMA_BLOCK))continue;
                var pos=Vec3.atBottomCenterOf(q);
                var box=mob.getBoundingBox().move(pos.subtract(mob.position()));
                if(!l.noCollision(mob,box)||l.containsAnyLiquid(box)||!outsideView(l,pos,owner))continue;
                if(hiddenFromAll(l,pos,owner))return pos;
                if(fallback==null)fallback=pos;
            }
        }
        return fallback;
    }
    static boolean relocateAmbient(ServerPlayer p,OtherPresenceEntity mob){
        var l=p.serverLevel();
        if(!outsideView(l,mob.position(),mob)||mob.isPassenger()||mob.isVehicle())return false;
        var spot=ambientSpot(p,mob);
        if(spot==null||!outsideView(l,mob.position(),mob))return false;
        mob.getNavigation().stop();
        mob.teleportTo(spot.x,spot.y,spot.z);
        mob.setDeltaMovement(Vec3.ZERO);mob.fallDistance=0;
        return true;
    }
    static boolean validGround(ServerLevel l,BlockPos q){return l.hasChunkAt(q)&&l.hasChunkAt(q.below())&&l.hasChunkAt(q.above())&&l.getBlockState(q.below()).isSolidRender(l,q.below())&&l.getBlockState(q).getCollisionShape(l,q).isEmpty()&&l.getBlockState(q.above()).getCollisionShape(l,q.above()).isEmpty();}
    private static boolean ray(ServerLevel l,Vec3 from,Vec3 to,Entity context){return l.clip(new ClipContext(from,to,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,context)).getType()==HitResult.Type.MISS;}
    static boolean hiddenFromAll(ServerLevel l,Vec3 pos,Entity context){
        for(var p:l.players())if(p.isAlive()&&!p.isSpectator()&&p.distanceToSqr(pos)<64*64&&ray(l,p.getEyePosition(),pos.add(0,1.5,0),context))return false;
        return true;
    }
    private static boolean otherPlayerSees(ServerLevel l,ServerPlayer subject,Vec3 pos){
        for(var p:l.players())if(p!=subject&&p.isAlive()&&!p.isSpectator()&&p.distanceToSqr(pos)<64*64){
            Vec3 delta=pos.add(0,1.5,0).subtract(p.getEyePosition());
            if(delta.normalize().dot(p.getLookAngle())>=0.20&&ray(l,p.getEyePosition(),pos.add(0,1.5,0),p))return true;
        }return false;
    }
    private static boolean cover(ServerLevel l,BlockPos q){
        for(int x=-2;x<=2;x++)for(int z=-2;z<=2;z++){
            var b=q.offset(x,1,z);
            if(l.hasChunkAt(b)&&!l.getBlockState(b).getCollisionShape(l,b).isEmpty())return true;
        }return false;
    }
    private static boolean concealed(ServerLevel level,Vec3 pos,OtherPresenceEntity mob,ServerPlayer owner){
        double r=mob.getBbWidth()*.5,h=mob.getBbHeight();
        for(var viewer:level.players()){
            if(!viewer.isAlive()||(viewer!=owner&&viewer.distanceToSqr(pos)>128*128))continue;
            Vec3 eye=viewer.getEyePosition();
            for(int camera:new int[]{0,-4,4}){
                Vec3 end=eye.add(viewer.getLookAngle().scale(camera));
                Vec3 origin=camera==0?eye:level.clip(new ClipContext(eye,end,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,viewer)).getLocation().lerp(eye,.02);
                for(double y:new double[]{.05,h*.5,h-.02}){
                    if(ray(level,origin,pos.add(0,y,0),viewer))return false;
                    for(int x:new int[]{-1,1})for(int z:new int[]{-1,1})
                        if(ray(level,origin,pos.add(x*r,y,z*r),viewer))return false;
                }
            }
        }
        return true;
    }

    private static Vec3 nearbyCover(ServerPlayer owner,OtherPresenceEntity mob){
        var level=owner.serverLevel();
        double start=level.random.nextDouble()*Math.PI*2;
        for(int i=0;i<32;i++){
            double angle=start+i*2.399963;
            int radius=25+level.random.nextInt(15);
            BlockPos column=BlockPos.containing(owner.position().add(Math.cos(angle)*radius,0,Math.sin(angle)*radius));
            for(int dy:new int[]{0,1,-1,2,-2,3,-3,4,-4,6,-6}){
                BlockPos q=column.above(dy);
                if(!validGround(level,q))continue;
                Vec3 pos=Vec3.atBottomCenterOf(q);
                var box=mob.getBoundingBox().move(pos.subtract(mob.position()));
                if(level.getWorldBorder().isWithinBounds(box)&&level.noCollision(mob,box)
                        &&!level.containsAnyLiquid(box)&&concealed(level,pos,mob,owner))return pos;
            }
        }
        return null;
    }

    private static boolean spawnCuriosityTest(ServerPlayer p,boolean training){return spawnCuriosityTest(p,training,false);}
    private static boolean spawnCuriosityTest(ServerPlayer p,boolean training,boolean automatic){
        var l=p.serverLevel();
        if(BlackoutEvents.eventActive()||!p.isAlive()||p.isSpectator()&&!automatic)return false;
        ManifestationController.stopAmbient();
        if(automatic){
            if(!ManifestationController.autoSlotFree())return false;
            var mob=EncounterEntities.OTHER.create(l);
            if(mob==null)return false;
            Vec3 pos=nearbyCover(p,mob);
            if(pos==null){mob.discard();return false;}
            mob.moveTo(pos.x,pos.y,pos.z,p.getYRot(),0);
            mob.configure(p,PresenceRules.Mode.CURIOSITY,2400,null);
            mob.enableAutonomousTraining();
            if(l.addFreshEntity(mob)&&ManifestationController.owns(mob)){schedule(l);return true;}
            mob.discard();return false;
        }
        ManifestationController.stop();
        Vec3 forward=p.getLookAngle().multiply(1,0,1).normalize();
        if(forward.lengthSqr()<0.01)forward=new Vec3(0,0,1);
        for(int radius:new int[]{5,7,3,10,15})for(int i=0;i<16;i++){
            Vec3 offset=forward.yRot((float)(i*Math.PI/8)).scale(radius);
            BlockPos base=BlockPos.containing(p.position().add(offset));
            for(int dy:new int[]{0,1,-1,2,-2,3,-3,4,-4}){
                BlockPos q=base.above(dy);
                if(!validGround(l,q))continue;
                Vec3 pos=Vec3.atBottomCenterOf(q);
                var mob=EncounterEntities.OTHER.create(l);
                if(mob==null)return false;
                mob.moveTo(pos.x,pos.y,pos.z,(float)Math.toDegrees(Math.atan2(-(p.getX()-pos.x),p.getZ()-pos.z)),0);
                if(!l.noCollision(mob)||l.containsAnyLiquid(mob.getBoundingBox())){mob.discard();continue;}
                mob.configure(p,PresenceRules.Mode.CURIOSITY,2400,null);
                if(training)mob.enableTraining();
                if(l.addFreshEntity(mob)&&ManifestationController.owns(mob)){
                    schedule(l);OtherPresenceConfig.log((automatic?"AUTONOMOUS AUTO":"CURIOSITY TEST")+" spawned at "+q);return true;
                }
                mob.discard();
            }
        }
        return false;
    }
    private static boolean spawn(ServerPlayer p,PresenceRules.Mode mode,boolean forced){
        var l=p.serverLevel();long day=PursuerAdaptation.day(l);
        if(forced)ManifestationController.stopAmbient();
        if(!ManifestationController.availableForEvent()||BlackoutEvents.eventActive()||!p.isAlive()||p.isSpectator()||!l.dimension().equals(Level.OVERWORLD)||(!forced&&(!eligible(p)||!PresenceRules.unlocked(mode,day)||DarknessRuntime.presencePressure(p))))return false;
        Vec3 eye=p.getEyePosition(),look=p.getLookAngle();double start=l.random.nextDouble()*Math.PI*2;
        for(int i=0;i<48;i++){
            double a=start+i*Math.PI/24;int min=forced?OtherPresenceConfig.minDistance:day>=5?Math.max(10,OtherPresenceConfig.minDistance-4):OtherPresenceConfig.minDistance;
            int r=min+l.random.nextInt(OtherPresenceConfig.maxDistance-min+1);
            var base=p.blockPosition().offset((int)Math.round(Math.cos(a)*r),0,(int)Math.round(Math.sin(a)*r));
            for(int dy:new int[]{0,1,-1,2,-2,3,-3}){
                var q=base.above(dy);if(!validGround(l,q))continue;
                Vec3 pos=Vec3.atBottomCenterOf(q),delta=pos.add(0,1.5,0).subtract(eye);
                double dot=delta.normalize().dot(look);
                if(otherPlayerSees(l,p,pos))continue;
                boolean visible=ray(l,eye,pos.add(0,1.5,0),p);
                if(mode==PresenceRules.Mode.PERIPHERAL&&(!visible||!PresenceRules.peripheral(dot)))continue;
                if((mode==PresenceRules.Mode.WATCHER||mode==PresenceRules.Mode.CURIOSITY)&&(!visible||dot>=0.78||!cover(l,q)))continue;
                if(mode==PresenceRules.Mode.PASSING&&!hiddenFromAll(l,pos,p))continue;
                var mob=EncounterEntities.OTHER.create(l);if(mob==null)return false;
                mob.moveTo(pos.x,pos.y,pos.z,(float)Math.toDegrees(Math.atan2(-(p.getX()-pos.x),p.getZ()-pos.z)),0);
                if(!l.noCollision(mob)||l.containsAnyLiquid(mob.getBoundingBox())){mob.discard();continue;}
                net.minecraft.world.level.pathfinder.Path passingPath=null;
                if(mode==PresenceRules.Mode.PASSING){passingPath=passingEnd(l,p,mob,q);if(passingPath==null){mob.discard();continue;}}
                int ticks=switch(mode){case PERIPHERAL->OtherPresenceConfig.peripheralTicks;case WATCHER->OtherPresenceConfig.watcherTicks;case PASSING->OtherPresenceConfig.passingTicks;case CURIOSITY->forced?2400:1200;};
                mob.configure(p,mode,ticks,passingPath);
                PursuerManifestations.releaseNightPatrol();
                if(l.addFreshEntity(mob)&&ManifestationController.owns(mob)){last=mode.ordinal();schedule(l);OtherPresenceConfig.log("MANIFEST "+mode+" day="+day+" forced="+forced);return true;}
                mob.discard();
            }
        }
        OtherPresenceConfig.log("NO VALID POSITION "+mode);return false;
    }
    private static net.minecraft.world.level.pathfinder.Path passingEnd(ServerLevel l,ServerPlayer p,OtherPresenceEntity mob,BlockPos start){
        for(int i=0;i<16;i++){
            double a=i*Math.PI/8;var q=start.offset((int)Math.round(Math.cos(a)*8),0,(int)Math.round(Math.sin(a)*8));
            if(!validGround(l,q))continue;Vec3 end=Vec3.atBottomCenterOf(q);
            if(!hiddenFromAll(l,end,mob))continue;
            var path=mob.getNavigation().createPath(q,0);
            if(path==null||!path.canReach()||path.getNodeCount()<3)continue;
            for(int k=1;k<path.getNodeCount()-1;k++){
                var node=path.getNode(k);var point=new Vec3(node.x+0.5,node.y+1.5,node.z+0.5);
                if(point.subtract(p.getEyePosition()).normalize().dot(p.getLookAngle())>=0.20&&ray(l,p.getEyePosition(),point,p))return path;
            }
        }return null;
    }
}
