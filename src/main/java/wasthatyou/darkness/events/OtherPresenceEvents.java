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
    private static long next, quietUntil;
    private static final java.util.Map<java.util.UUID, DaylightGlimpse> glimpses = new java.util.HashMap<>();
    private static final String DAYLIGHT = "DAYLIGHT / WOODCUTTING";

    private static boolean daylight(ServerPlayer p) {
        var l = p.serverLevel();
        return eligible(p) && DaylightGlimpse.daytime(l.getDayTime())
                && l.getGameTime() >= quietUntil
                && l.getBrightness(net.minecraft.world.level.LightLayer.SKY, p.blockPosition()) >= 9
                && PursuerAdaptation.day(l) >= 2 && !DarknessRuntime.presencePressure(p);
    }

    private static boolean checkGlimpses(ServerLevel l) {
        long now = l.getGameTime();
        var it = glimpses.entrySet().iterator();
        while (it.hasNext()) {
            var entry = it.next();
            var state = entry.getValue();
            if (state.expired(now)) { it.remove(); continue; }
            if (!state.pending()) continue;
            var p = l.getServer().getPlayerList().getPlayer(entry.getKey());
            if (p == null || p.level() != l || !daylight(p)) { state.cancel(); continue; }
            if (state.tryNow(now) && Math.abs(p.getLookAngle().y) < 0.65
                    && spawn(p, PresenceRules.Mode.PERIPHERAL, false, true)) {
                state.seen(now);
                OtherPresenceConfig.log(DAYLIGHT);
                return true;
            }
        }
        return false;
    }
    private static int last=-1;
    private static boolean wasBusy;
    private OtherPresenceEvents(){}
    public static void initialize(){
        ServerLifecycleEvents.SERVER_STARTED.register(s->{glimpses.clear();quietUntil=0;OtherPresenceConfig.load();next=s.overworld().getGameTime()+OtherPresenceConfig.minInterval;last=-1;wasBusy=false;});
        net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents.AFTER.register((world, player, pos, state, blockEntity) -> {
            if (!(player instanceof ServerPlayer p) || !state.is(net.minecraft.tags.BlockTags.LOGS)
                    || !daylight(p) || !ManifestationController.availableForEvent() || BlackoutEvents.eventActive()) return;
            var l = p.serverLevel();
            glimpses.computeIfAbsent(p.getUUID(), id -> new DaylightGlimpse())
                    .logBroken(l.getGameTime(), l.random.nextInt(100), 30 + l.random.nextInt(41));
        });
        ServerTickEvents.END_SERVER_TICK.register(OtherPresenceEvents::tick);
        CommandRegistrationCallback.EVENT.register((d,r,e)->{
            var root=Commands.literal("wtypresence").requires(s->s.hasPermission(2));
            for(var mode:PresenceRules.Mode.values())root.then(Commands.literal(mode.name().toLowerCase(java.util.Locale.ROOT)).executes(c->spawn(c.getSource().getPlayerOrException(),mode,true)?1:0));
            root.then(Commands.literal("daylight").executes(c -> {
                var p = c.getSource().getPlayerOrException();
                boolean ok = DaylightGlimpse.daytime(p.serverLevel().getDayTime())
                        && spawn(p, PresenceRules.Mode.PERIPHERAL, true, true);
                if (!ok) c.getSource().sendFailure(net.minecraft.network.chat.Component.literal(
                        "WTY: teste de dia, olhando para o horizonte. Confira se há terreno livre e nenhum evento ativo."));
                return ok ? 1 : 0;
            }));
            root.then(Commands.literal("memory").executes(c->{var p=c.getSource().getPlayerOrException();c.getSource().sendSuccess(()->net.minecraft.network.chat.Component.literal("WTY evidence: "+PresenceMemory.get(p.serverLevel()).size()+" | form: "+ManifestationController.form()),false);return 1;}));
            d.register(root);
        });
    }
    private static boolean eligible(ServerPlayer p){return p.isAlive()&&!p.isCreative()&&!p.isSpectator()&&!p.isSleeping()&&p.serverLevel().dimension().equals(Level.OVERWORLD);}
    private static void schedule(ServerLevel l){next=l.getGameTime()+OtherPresenceConfig.minInterval+l.random.nextInt(OtherPresenceConfig.maxInterval-OtherPresenceConfig.minInterval+1);}
    private static void tick(MinecraftServer s){
        var l=s.overworld();
        if(!ManifestationController.availableForEvent()||BlackoutEvents.eventActive()){if(!wasBusy)glimpses.values().forEach(DaylightGlimpse::cancel);wasBusy=true;return;}
        if(wasBusy){wasBusy=false;schedule(l);return;}
        if(!glimpses.isEmpty() && checkGlimpses(l))return;
        if(l.getGameTime()<next || glimpses.values().stream().anyMatch(DaylightGlimpse::pending))return;
        schedule(l);long day=PursuerAdaptation.day(l);
        if(day<2||l.random.nextInt(3)==0)return;
        var candidates=l.players().stream().filter(p->eligible(p)&&!DarknessRuntime.presencePressure(p)).toList();
        if(candidates.isEmpty())return;
        int count=day>=3?3:1;
        int index=PresenceRules.nextIndex(last,l.random.nextInt(count),count);
        var mode=PresenceRules.Mode.values()[index];
        // Prefer previously observed areas occasionally, without exposing hidden player data to the mob.
        ServerPlayer selected=candidates.get(l.random.nextInt(candidates.size()));
        if(day>=4&&mode==PresenceRules.Mode.WATCHER&&l.random.nextBoolean()){
            var memory=PresenceMemory.get(l);
            for(var p:candidates)if(memory.familiarity(l,p.getUUID(),p.blockPosition())>
                    memory.familiarity(l,selected.getUUID(),selected.blockPosition()))selected=p;
        }
        spawn(selected,mode,false);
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
    private static boolean spawn(ServerPlayer p,PresenceRules.Mode mode,boolean forced){
        return spawn(p,mode,forced,false);
    }
    private static boolean spawn(ServerPlayer p,PresenceRules.Mode mode,boolean forced,boolean woodcutting){
        var l=p.serverLevel();long day=PursuerAdaptation.day(l);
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
                if(woodcutting && (dot<0.59 || dot>0.72
                        || l.getBrightness(net.minecraft.world.level.LightLayer.SKY,q)<7
                        || !l.getWorldBorder().isWithinBounds(q)))continue;
                if(otherPlayerSees(l,p,pos))continue;
                boolean visible=ray(l,eye,pos.add(0,1.5,0),p);
                if(mode==PresenceRules.Mode.PERIPHERAL&&(!visible||!PresenceRules.peripheral(dot)))continue;
                if(mode==PresenceRules.Mode.WATCHER&&(!visible||dot>=0.78||!cover(l,q)))continue;
                if(mode==PresenceRules.Mode.PASSING&&!hiddenFromAll(l,pos,p))continue;
                var mob=EncounterEntities.OTHER.create(l);if(mob==null)return false;
                mob.moveTo(pos.x,pos.y,pos.z,(float)Math.toDegrees(Math.atan2(-(p.getX()-pos.x),p.getZ()-pos.z)),0);
                if(!l.noCollision(mob)||l.containsAnyLiquid(mob.getBoundingBox())){mob.discard();continue;}
                net.minecraft.world.level.pathfinder.Path passingPath=null;
                if(mode==PresenceRules.Mode.PASSING){passingPath=passingEnd(l,p,mob,q);if(passingPath==null){mob.discard();continue;}}
                int ticks=switch(mode){case PERIPHERAL->OtherPresenceConfig.peripheralTicks;case WATCHER->OtherPresenceConfig.watcherTicks;case PASSING->OtherPresenceConfig.passingTicks;};
                mob.configure(p,mode,ticks,passingPath);
                PursuerManifestations.releaseNightPatrol();
                if(l.addFreshEntity(mob)&&ManifestationController.owns(mob)){last=mode.ordinal();schedule(l);quietUntil=l.getGameTime()+OtherPresenceConfig.minInterval;OtherPresenceConfig.log("MANIFEST "+mode+" day="+day+" forced="+forced);return true;}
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
