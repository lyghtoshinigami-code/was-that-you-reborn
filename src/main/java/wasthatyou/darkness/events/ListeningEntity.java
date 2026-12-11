package wasthatyou.darkness.events;

import net.minecraft.world.entity.EntityType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import java.util.UUID;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraft.server.level.ServerPlayer;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

/** Blind manifestation: its only navigation objective is a short-lived acoustic sample. */
public final class ListeningEntity extends PathfinderMob implements GeoEntity {
    private final AnimatableInstanceCache geoCache=GeckoLibUtil.createInstanceCache(this);
    private static final RawAnimation IDLE=RawAnimation.begin().thenLoop("animation.pursuer.idle"), WALK=RawAnimation.begin().thenLoop("animation.pursuer.walk"), RUN=RawAnimation.begin().thenLoop("animation.pursuer.run"), LISTEN=RawAnimation.begin().thenLoop("animation.pursuer.listen"), INVESTIGATE=RawAnimation.begin().thenLoop("animation.pursuer.investigate"), ATTACK=RawAnimation.begin().thenPlay("animation.pursuer.attack");
    private static final RawAnimation TARGET=RawAnimation.begin().thenPlayAndHold("animation.pursuer.target_acquired");
    private static final RawAnimation REPEL=RawAnimation.begin().thenPlayAndHold("animation.pursuer.light_repel");
    @Override public AnimatableInstanceCache getAnimatableInstanceCache(){return geoCache;}
    @Override public void registerControllers(AnimatableManager.ControllerRegistrar controllers){
        controllers.add(new AnimationController<ListeningEntity>(this,"presence",4,state->{
            if(repelling())return state.setAndContinue(REPEL);
            if(targeting())return state.setAndContinue(TARGET);
            if(state.isMoving())return state.setAndContinue(isSprinting()?RUN:WALK);
            if(investigating())return state.setAndContinue(INVESTIGATE);
            return state.setAndContinue(tickCount%164<68?LISTEN:IDLE);
        }).triggerableAnim("contact",ATTACK));
    }
    private static final EntityDataAccessor<Boolean> INVESTIGATING=SynchedEntityData.defineId(ListeningEntity.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> REPEL_AGE=SynchedEntityData.defineId(ListeningEntity.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> TARGET_AGE=SynchedEntityData.defineId(ListeningEntity.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> TARGET_YAW=SynchedEntityData.defineId(ListeningEntity.class,EntityDataSerializers.FLOAT);
    private final PursuerAttention attention=new PursuerAttention();
    private float lockedBodyYaw;
    private int patrolWait;
    private UUID repulsionOwner;
    private Vec3 heard;
    private int attackDelay,repath;
    private BlackoutRegion bounds;
    public ListeningEntity(EntityType<? extends ListeningEntity> type,Level level){super(type,level);}
    public static AttributeSupplier.Builder attributes(){
        return PathfinderMob.createMobAttributes().add(Attributes.MAX_HEALTH,40).add(Attributes.MOVEMENT_SPEED,0.26)
            .add(Attributes.ATTACK_DAMAGE,4).add(Attributes.FOLLOW_RANGE,16);
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder builder){super.defineSynchedData(builder);builder.define(INVESTIGATING,false);builder.define(REPEL_AGE,-1);builder.define(TARGET_AGE,-1);builder.define(TARGET_YAW,0f);}
    public int targetAge(){return entityData.get(TARGET_AGE);}
    public boolean targeting(){return targetAge()>=0;}
    public float targetYaw(){return entityData.get(TARGET_YAW);}
    public int repulsionAge(){return entityData.get(REPEL_AGE);}
    public boolean repelling(){return repulsionAge()>=0;}
    void beginRepulsion(ServerPlayer owner){
        repulsionOwner=owner.getUUID();entityData.set(REPEL_AGE,0);
        setNoAi(true);setInvulnerable(true);setNoGravity(true);setDeltaMovement(Vec3.ZERO);
    }
    @Override public boolean isPushable(){return !repelling()&&!targeting()&&super.isPushable();}
    // Custom physical footfalls are played once by the client from this entity's actual position.
    @Override protected void playStepSound(BlockPos pos,BlockState state){}
    private void tickRepulsion(ServerLevel server){
        var owner=repulsionOwner==null?null:server.getServer().getPlayerList().getPlayer(repulsionOwner);
        if(owner==null||!owner.isAlive()||owner.serverLevel()!=server){discard();return;}
        getNavigation().stop();setDeltaMovement(Vec3.ZERO);
        int age=repulsionAge()+1;
        int count=PursuerPresentation.smokeCount(age);
        if(count>0)server.sendParticles(ParticleTypes.LARGE_SMOKE,getX(),getY()+1.25,getZ(),count,0.58,0.78,0.58,0.035);
        if(age>=PursuerPresentation.END_TICK){
            server.sendParticles(ParticleTypes.SMOKE,getX(),getY()+0.9,getZ(),20,0.65,0.75,0.65,0.035);
            discard();return;
        }
        entityData.set(REPEL_AGE,age);
    }
    public boolean investigating(){return entityData.get(INVESTIGATING);}
    @Override protected void registerGoals(){} // no player target, retaliation, visual sensing or random pursuit
    void bind(BlackoutRegion region){bounds=region;}
    private boolean inside(Vec3 pos){return bounds!=null&&bounds.contains(Mth.floor(pos.x),Mth.floor(pos.y),Mth.floor(pos.z));}
    private void ensureBounds(){
        if(bounds==null){var pos=blockPosition();bounds=new BlackoutRegion(pos.getX(),pos.getY(),pos.getZ(),EncounterRules.RADIUS,EncounterRules.HALF_HEIGHT);}
    }
    private void lockBody(){
        getNavigation().stop();setSprinting(false);setYRot(lockedBodyYaw);setYBodyRot(lockedBodyYaw);setYHeadRot(lockedBodyYaw);
        setDeltaMovement(0,getDeltaMovement().y,0);
    }
    private void updateHeadDirection(){
        if(heard==null)return;
        Vec3 delta=heard.subtract(position());
        if(delta.horizontalDistanceSqr()<0.01)return;
        float yaw=(float)Math.toDegrees(Math.atan2(-delta.x,delta.z));
        entityData.set(TARGET_YAW,Mth.wrapDegrees(yaw-lockedBodyYaw));
    }
    void hear(Vec3 source){
        if(repelling()||!isAlive())return;
        ensureBounds();
        if(!inside(source))return;
        heard=source;
        boolean first=attention.hear(PursuerAttention.MIN_REACTION+random.nextInt(PursuerAttention.MAX_REACTION-PursuerAttention.MIN_REACTION+1));
        if(first){
            lockedBodyYaw=yBodyRot;
            lockBody();setNoAi(true);
            entityData.set(TARGET_AGE,0);
        }
        if(attention.phase()==PursuerAttention.Phase.TARGET)updateHeadDirection();
        // Continued footsteps/voice refresh the remembered origin, never restart the reaction.
        entityData.set(INVESTIGATING,true);
    }
    private void patrol(){
        setSprinting(false);
        if(!getNavigation().isDone())return;
        if(patrolWait>0){patrolWait--;return;}
        for(int i=0;i<6;i++){
            Vec3 destination=DefaultRandomPos.getPos(this,6,2);
            if(destination==null||!inside(destination))continue;
            var path=getNavigation().createPath(BlockPos.containing(destination.x,destination.y,destination.z),0);
            if(path!=null&&path.canReach()&&getNavigation().moveTo(path,0.75)){patrolWait=20+random.nextInt(51);return;}
        }
        patrolWait=20+random.nextInt(21);
    }
    @Override public void tick(){
        boolean server=!level().isClientSide;
        if(server&&targeting())lockBody();
        super.tick();
        if(!server)return;
        if(repelling()){tickRepulsion((ServerLevel)level());return;}
        ensureBounds();
        if(!inside(position())){discard();return;}
        if(attackDelay>0)attackDelay--;
        boolean wasTargeting=targeting();
        attention.tick();
        if(attention.phase()==PursuerAttention.Phase.TARGET){
            lockBody();entityData.set(TARGET_AGE,attention.targetAge());updateHeadDirection();return;
        }
        if(wasTargeting){entityData.set(TARGET_AGE,-1);setNoAi(false);repath=0;}
        if(heard==null||attention.phase()==PursuerAttention.Phase.PATROL){
            if(heard!=null){heard=null;getNavigation().stop();patrolWait=15;}
            entityData.set(INVESTIGATING,false);
            patrol();return;
        }
        // Only navigate to the last acoustic sample; no target selector or player tracking.
        double distance=position().distanceTo(heard);
        getLookControl().setLookAt(heard.x,heard.y,heard.z,20,20);
        if(distance>1.1){
            setSprinting(true);
            if(--repath<=0){getNavigation().moveTo(heard.x,heard.y,heard.z,1.45);repath=8;}
        }else{getNavigation().stop();setSprinting(false);}
        // Physical contact only, while investigating; no tracking of a player's live position.
        if(attackDelay==0){
            for(ServerPlayer p:level().getEntitiesOfClass(ServerPlayer.class,getBoundingBox().inflate(0.22),
                    p->p.isAlive()&&!p.isCreative()&&!p.isSpectator())){
                p.hurt(damageSources().mobAttack(this),4.0f);triggerAnim("presence","contact");attackDelay=25;break;
            }
        }
    }
}
