package wasthatyou.darkness.events;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.pathfinder.Path;

/** Embodied curiosity experiment; shared memory records only witnessed actions. */
public final class OtherPresenceEntity extends PathfinderMob {
    private PresenceRules.Mode mode=PresenceRules.Mode.PERIPHERAL;
    private UUID subject;
    private int lifetime,age,exitAge,looked;
    private boolean exiting;
    private Path passingPath;
    private boolean training;
    private PresenceTraining.Intent instruction=PresenceTraining.Intent.FREE,previousInstruction=PresenceTraining.Intent.FREE;
    private int instructionUntil,requestSerial,requestTick=-1000;
    private final net.minecraft.world.SimpleContainer inventory=new net.minecraft.world.SimpleContainer(36);
    private Vec3 gaze;
    private int gazeUntil;
    void enableTraining(){training=true; lifetime=Integer.MAX_VALUE;}
    boolean trainingFor(ServerPlayer p){return training&&!exiting&&p.getUUID().equals(subject)&&isAlive();}
    String diagnostics(){
        return String.format(java.util.Locale.ROOT,"training=%s action=%s instruction=%s curiosity=%.2f caution=%.2f confidence=%.2f boredom=%.2f persistence=%.2f wood=%s route=%s head=%s inventory=%s",
            training,curiosity.action,instruction,curiosity.curiosity,curiosity.caution,curiosity.confidence,curiosity.boredom,curiosity.persistence,woodTarget,!getNavigation().isDone(),gaze,inventory);
    }
    boolean submitInstruction(ServerPlayer p,String input){
        if(!trainingFor(p)||age-requestTick<20||input.isBlank()||input.length()>240)return false;
        requestTick=age;
        int serial=++requestSerial;
        var direct=PresenceTraining.direct(input);
        if(direct!=PresenceTraining.Intent.UNKNOWN){applyInstruction(p,direct);return true;}
        var server=p.serverLevel().getServer();
        PresenceTraining.interpret(input).thenAccept(intent->server.execute(()->{
            if(serial==requestSerial&&trainingFor(p)&&ManifestationController.owns(this))applyInstruction(p,intent);
        }));
        return true;
    }
    private void applyInstruction(ServerPlayer p,PresenceTraining.Intent intent){
        if(intent==PresenceTraining.Intent.UNKNOWN){p.sendSystemMessage(net.minecraft.network.chat.Component.literal("WTY: intenção não reconhecida (Qwen indisponível ou resposta inválida)."));return;}
        if(intent==PresenceTraining.Intent.PRAISE){curiosity.result(true);return;}
        if(intent==PresenceTraining.Intent.RETRY)intent=previousInstruction;
        if(instruction!=PresenceTraining.Intent.FREE)previousInstruction=instruction;
        instruction=intent;instructionUntil=age+600;
        cancelWood(p.serverLevel());getNavigation().stop();
        OtherPresenceConfig.log("TRAINING intent="+intent+" "+diagnostics());
        p.sendSystemMessage(net.minecraft.network.chat.Component.literal("WTY: intenção recebida: "+intent));
    }
    private void lookAtPoint(Vec3 point){
        gaze=point;gazeUntil=age+12;
        getLookControl().setLookAt(point.x,point.y,point.z,12,10);
    }
    private void pickupNearby(ServerLevel level){
        for(var item:level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,getBoundingBox().inflate(1.2))){
            if(!item.isAlive()||item.hasPickUpDelay())continue;
            var before=item.getItem();int count=before.getCount();
            var remainder=inventory.addItem(before.copy());int taken=count-remainder.getCount();
            if(taken<=0)continue;
            take(item,taken);
            if(remainder.isEmpty())item.discard();else item.setItem(remainder);
            OtherPresenceConfig.log("PICKUP count="+taken+" item="+before.getItem());
        }
    }
    private boolean doorInteraction(ServerLevel level,boolean open){
        BlockPos origin=blockPosition();
        for(BlockPos q:BlockPos.betweenClosed(origin.offset(-2,-1,-2),origin.offset(2,2,2))){
            var state=level.getBlockState(q);
            if(!(state.getBlock() instanceof net.minecraft.world.level.block.DoorBlock door)||state.is(net.minecraft.world.level.block.Blocks.IRON_DOOR)||!visibleBlock(level,q)||state.getValue(net.minecraft.world.level.block.DoorBlock.OPEN)==open||distanceToSqr(Vec3.atCenterOf(q))>9)continue;
            lookAtPoint(Vec3.atCenterOf(q));swing(net.minecraft.world.InteractionHand.MAIN_HAND);
            door.setOpen(this,level,state,q,open);
            PresenceMemory.get(level).learnActivity(level,subject,q,open?"door_open_practiced":"door_close_practiced");return true;
        }
        return false;
    }
    private boolean placePracticeBlock(ServerLevel level){
        if(!level.getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_MOBGRIEFING))return false;
        for(int i=0;i<inventory.getContainerSize();i++){
            var stack=inventory.getItem(i);
            if(!(stack.getItem() instanceof net.minecraft.world.item.BlockItem item)||!item.getBlock().defaultBlockState().is(net.minecraft.tags.BlockTags.LOGS))continue;
            for(var dir:net.minecraft.core.Direction.Plane.HORIZONTAL){
                BlockPos q=blockPosition().relative(dir,2);
                if(!level.hasChunkAt(q)||!level.getBlockState(q).isAir()||!level.getBlockState(q.below()).isSolidRender(level,q.below())||!visibleBlock(level,q)||!level.getEntities(this,new net.minecraft.world.phys.AABB(q)).isEmpty())continue;
                if(level.setBlockAndUpdate(q,item.getBlock().defaultBlockState())){
                    stack.shrink(1);inventory.setChanged();lookAtPoint(Vec3.atCenterOf(q));swing(net.minecraft.world.InteractionHand.MAIN_HAND);
                    PresenceMemory.get(level).learnActivity(level,subject,q,"block_place_practiced");return true;
                }
            }
        }
        return false;
    }
    private void finishInstruction(ServerLevel level,boolean success){
        PresenceMemory.get(level).learnActivity(level,subject,blockPosition(),"training_"+instruction.name().toLowerCase(java.util.Locale.ROOT)+(success?"_success":"_failed"));
        OtherPresenceConfig.log("TRAINING result="+success+" intent="+instruction);
        previousInstruction=instruction;instruction=PresenceTraining.Intent.FREE;curiosity.result(success);curiosity.nextDecision=age;
        cancelWood(level);
    }
    private boolean guidedTick(ServerLevel level,ServerPlayer p){
        if(instruction==PresenceTraining.Intent.FREE)return false;
        if(age>=instructionUntil){finishInstruction(level,false);return false;}
        switch(instruction){
            case COME,FOLLOW -> {
                if(distanceToSqr(p)>16){
                    if(age%15==0||getNavigation().isDone())getNavigation().moveTo(p,distanceToSqr(p)>100?1.25:0.9);
                }else{getNavigation().stop();if(instruction==PresenceTraining.Intent.COME)finishInstruction(level,true);}
                lookAtPoint(p.getEyePosition());
            }
            case WOOD -> {if(!workWood(level))finishInstruction(level,false);}
            case OBSERVE -> {if(hasLineOfSight(p)){lookAtPoint(p.getEyePosition());getNavigation().stop();}}
            case WAIT -> {getNavigation().stop();}
            case OPEN,CLOSE -> finishInstruction(level,doorInteraction(level,instruction==PresenceTraining.Intent.OPEN));
            case PICKUP -> {pickupNearby(level);finishInstruction(level,true);}
            case PLACE -> finishInstruction(level,placePracticeBlock(level));
            default -> {instruction=PresenceTraining.Intent.FREE;return false;}
        }
        return true;
    }

    private final PresenceCuriosity curiosity=new PresenceCuriosity();
    private BlockPos woodTarget;
    private int breakTicks,woodRetry;
    private BlockPos observedWood;
    private int observedWoodAge;
    void observeWoodBreak(ServerLevel level,ServerPlayer player,BlockPos pos){
        if(exiting||!player.getUUID().equals(subject)||player.isCreative()||!hasLineOfSight(player)||distanceToSqr(Vec3.atCenterOf(pos))>40*40)return;
        var hit=level.clip(new net.minecraft.world.level.ClipContext(getEyePosition(),Vec3.atCenterOf(pos),net.minecraft.world.level.ClipContext.Block.COLLIDER,net.minecraft.world.level.ClipContext.Fluid.NONE,this));
        if(hit.getType()!=net.minecraft.world.phys.HitResult.Type.MISS&&!hit.getBlockPos().equals(pos))return;
        PresenceMemory.get(level).learnActivity(level,subject,pos,"wood_break_seen");
        observedWood=pos.immutable();observedWoodAge=age;
    }
    private boolean visibleBlock(ServerLevel level,BlockPos pos){
        var hit=level.clip(new net.minecraft.world.level.ClipContext(getEyePosition(),Vec3.atCenterOf(pos),net.minecraft.world.level.ClipContext.Block.OUTLINE,net.minecraft.world.level.ClipContext.Fluid.NONE,this));
        return hit.getType()==net.minecraft.world.phys.HitResult.Type.MISS||hit.getBlockPos().equals(pos);
    }
    private boolean naturalWood(ServerLevel level,BlockPos pos){
        if(!level.hasChunkAt(pos)||!level.getBlockState(pos).is(net.minecraft.tags.BlockTags.LOGS))return false;
        // Only experiment on tree-like logs near foliage, not arbitrary wooden buildings.
        for(int y=0;y<=5;y++)for(int dx=-2;dx<=2;dx++)for(int dz=-2;dz<=2;dz++){
            BlockPos q=pos.offset(dx,y,dz);
            if(level.hasChunkAt(q)&&level.getBlockState(q).is(net.minecraft.tags.BlockTags.LEAVES))return true;
        }
        return false;
    }
    private void cancelWood(ServerLevel level){
        if(woodTarget!=null)level.destroyBlockProgress(getId(),woodTarget,-1);
        woodTarget=null;breakTicks=0;
    }
    private boolean chooseWood(ServerLevel level){
        BlockPos origin=blockPosition();
        BlockPos best=null;double score=Double.POSITIVE_INFINITY;
        for(BlockPos q:BlockPos.betweenClosed(origin.offset(-7,-2,-7),origin.offset(7,3,7))){
            if(!level.hasChunkAt(q)||!level.getBlockState(q).is(net.minecraft.tags.BlockTags.LOGS)||!visibleBlock(level,q)||!naturalWood(level,q))continue;
            double d=distanceToSqr(Vec3.atCenterOf(q));
            if(observedWood!=null&&age-observedWoodAge<1200)d+=Vec3.atCenterOf(q).distanceToSqr(Vec3.atCenterOf(observedWood))*.12;
            if(d<score){score=d;best=q.immutable();}
        }
        if(best==null)return false;
        woodTarget=best;breakTicks=0;return true;
    }
    private boolean workWood(ServerLevel level){
        if(woodTarget==null&&!chooseWood(level))return false;
        if(!naturalWood(level,woodTarget)||!level.getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_MOBGRIEFING)){cancelWood(level);return false;}
        Vec3 at=Vec3.atCenterOf(woodTarget);
        if(distanceToSqr(at)>6.25||!visibleBlock(level,woodTarget)){
            if(getNavigation().isDone()||age%30==0){
                Path best=null;
                for(var direction:net.minecraft.core.Direction.Plane.HORIZONTAL){
                    var q=woodTarget.relative(direction);
                    if(!OtherPresenceEvents.validGround(level,q))continue;
                    Path path=getNavigation().createPath(q,0);
                    if(path!=null&&path.canReach()){best=path;break;}
                }
                if(best==null||!getNavigation().moveTo(best,0.85)){cancelWood(level);return false;}
            }
            return true;
        }
        getNavigation().stop();lookAtPoint(at);
        if(breakTicks%8==0)swing(net.minecraft.world.InteractionHand.MAIN_HAND);
        level.destroyBlockProgress(getId(),woodTarget,Math.min(9,breakTicks/6));
        if(++breakTicks>=60){
            BlockPos broken=woodTarget;cancelWood(level);
            boolean success=level.destroyBlock(broken,true,this);
            if(success)PresenceMemory.get(level).learnActivity(level,subject,broken,"wood_break_practiced");
            if(training&&instruction==PresenceTraining.Intent.WOOD)finishInstruction(level,success);
            curiosity.result(success);woodRetry=age+100+random.nextInt(160);
            curiosity.nextDecision=age;return true;
        }
        return true;
    }
    private void curiosityTick(ServerLevel level,ServerPlayer p){
        boolean seen=directlySeen(p);
        int knowledge=PresenceMemory.get(level).activityKnowledge(subject,"wood_break_seen");
        curiosity.tick(seen,distanceTo(p),knowledge,age);
        if(age>=curiosity.nextDecision){
            var old=curiosity.action;
            curiosity.decide(random.nextDouble()*6.28,age>=woodRetry,knowledge,seen);
            curiosity.nextDecision=age+35+random.nextInt(100);
            if(old!=curiosity.action){
                cancelWood(level);getNavigation().stop();
                OtherPresenceConfig.log("CURIOSITY "+old+" -> "+curiosity.action+" wood="+knowledge);
            }
        }
        switch(curiosity.action){
            case WATCH -> {if(hasLineOfSight(p))lookAtPoint(p.getEyePosition());}
            case REST -> {getNavigation().stop();}
            case EXPLORE -> {
                if(getNavigation().isDone()&&age%20==0){
                    Vec3 q=DefaultRandomPos.getPos(this,9,3);
                    if(q!=null)getNavigation().moveTo(q.x,q.y,q.z,0.8);
                }
            }
            case RETREAT -> {
                if(getNavigation().isDone()&&age%10==0)moveHidden(level);
                if(!anySees(level)&&age%20==0)curiosity.nextDecision=age;
            }
            case IMITATE -> {
                if(!workWood(level)){curiosity.result(false);woodRetry=age+120;curiosity.nextDecision=age; }
            }
        }
    }

    private Vec3 lastObserved;
    private int lastObservedAge=-100;
    public OtherPresenceEntity(EntityType<? extends OtherPresenceEntity> type,Level level){super(type,level);setPersistenceRequired();if(getNavigation() instanceof net.minecraft.world.entity.ai.navigation.GroundPathNavigation nav){nav.setCanOpenDoors(true);nav.setCanFloat(true);}}
    public static AttributeSupplier.Builder attributes(){return PathfinderMob.createMobAttributes().add(Attributes.MAX_HEALTH,20).add(Attributes.MOVEMENT_SPEED,0.25).add(Attributes.FOLLOW_RANGE,40);}
    @Override protected void registerGoals(){goalSelector.addGoal(0,new net.minecraft.world.entity.ai.goal.FloatGoal(this));}
    @Override public boolean shouldBeSaved(){return false;}
    void configure(ServerPlayer p,PresenceRules.Mode m,int ticks,Path path){subject=p.getUUID();mode=m;lifetime=ticks;passingPath=path;}
    public void requestExit(){if(!exiting){exiting=true;getNavigation().stop();}}
    private boolean visibleTo(ServerPlayer p){return p.hasLineOfSight(this)&&p.getEyePosition().distanceToSqr(getEyePosition())<=64*64;}
    private boolean directlySeen(ServerPlayer p){return visibleTo(p)&&PresenceRules.direct(getEyePosition().subtract(p.getEyePosition()).normalize().dot(p.getLookAngle()));}
    private boolean anySees(ServerLevel level){
        for(var p:level.players())if(p.isAlive()&&!p.isSpectator()&&visibleTo(p)&&getEyePosition().subtract(p.getEyePosition()).normalize().dot(p.getLookAngle())>=0.20)return true;
        return false;
    }
    private boolean moveHidden(ServerLevel level){
        for(int i=0;i<12;i++){
            Vec3 q=DefaultRandomPos.getPos(this,7,2);if(q==null||!OtherPresenceEvents.validGround(level,BlockPos.containing(q.x,q.y,q.z)))continue;
            if(!OtherPresenceEvents.hiddenFromAll(level,q,this))continue;
            Path path=getNavigation().createPath(BlockPos.containing(q.x,q.y,q.z),0);
            if(path!=null&&path.canReach()&&getNavigation().moveTo(path,1.0))return true;
        }return false;
    }
    @Override public void tick(){
        super.tick();if(!(level() instanceof ServerLevel level))return;
        if(!ManifestationController.owns(this)){discard();return;}
        ServerPlayer p=subject==null?null:level.getServer().getPlayerList().getPlayer(subject);
        if(p==null||!p.isAlive()||p.level()!=level||p.isSpectator()||(!training&&p.distanceToSqr(this)>80*80)){discard();return;}
        age++;
        if(mode==PresenceRules.Mode.CURIOSITY&&!exiting){
            if(age%20==0&&hasLineOfSight(p))PresenceMemory.get(level).observe(this,p,true);
            if(training){if(age%10==0)pickupNearby(level);if(!guidedTick(level,p)){
                if(distanceToSqr(p)>24*24&&age%20==0)getNavigation().moveTo(p,1.15);
                else curiosityTick(level,p);
            }}else curiosityTick(level,p);
            if(age%100==0)OtherPresenceConfig.log("STATE "+diagnostics());
            if(!training&&age>=lifetime){cancelWood(level);requestExit();}
            return;
        }
        if(exiting&&woodTarget!=null)cancelWood(level);
        if(mode==PresenceRules.Mode.PERIPHERAL&&!exiting){
            getNavigation().stop();if(directlySeen(p))looked++;else looked=0;
            if(looked>=2){OtherPresenceConfig.log("PERIPHERAL noticed");discard();return;}
        }
        if(mode==PresenceRules.Mode.PASSING&&age==1&&passingPath!=null&&!exiting){
            if(!getNavigation().moveTo(passingPath,1.2))requestExit();
            passingPath=null;
        }
        if(mode!=PresenceRules.Mode.PASSING&&!exiting&&hasLineOfSight(p))getLookControl().setLookAt(p,15,15);
        if(age%5==0&&!exiting&&hasLineOfSight(p)){
            var memory=PresenceMemory.get(level);boolean detailed=PresenceRules.mayLearn(PursuerAdaptation.day(level));
            if(age%20==0||lastObserved==null)memory.observe(this,p,detailed);
            if(detailed&&lastObserved!=null&&age-lastObservedAge<=5)
                memory.observeTransition(this,p,lastObserved);
            lastObserved=p.position();lastObservedAge=age;
        }else if(age%5==0){lastObserved=null;}
        double near=PursuerAdaptation.day(level)>=5?5:9;
        if(p.distanceToSqr(this)<=near*near||age>=lifetime||(mode==PresenceRules.Mode.PASSING&&age>10&&getNavigation().isDone()))requestExit();
        if(exiting){
            exitAge++;
            if(!anySees(level)){OtherPresenceConfig.log(mode+" left out of view");discard();return;}
            if(getNavigation().isDone()&&exitAge%10==1)moveHidden(level);
            if(exitAge>=120){OtherPresenceConfig.log(mode+" exit timeout");discard();}
        }
    }
}
