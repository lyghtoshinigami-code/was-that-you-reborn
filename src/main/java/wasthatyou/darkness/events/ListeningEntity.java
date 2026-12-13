package wasthatyou.darkness.events;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import java.util.UUID;
import java.util.Optional;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.pathfinder.Path;
import wasthatyou.darkness.DarknessRules;
import wasthatyou.darkness.DarknessRuntime;
import net.minecraft.world.phys.Vec3;
import net.minecraft.server.level.ServerPlayer;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

/** Acoustic acquisition followed by limited visual pursuit; light interrupts the hunt. */
public final class ListeningEntity extends PathfinderMob implements GeoEntity {
    private final AnimatableInstanceCache geoCache=GeckoLibUtil.createInstanceCache(this);
    private static final RawAnimation IDLE=RawAnimation.begin().thenLoop("animation.pursuer.idle"), WALK=RawAnimation.begin().thenLoop("animation.pursuer.walk"), RUN=RawAnimation.begin().thenLoop("animation.pursuer.run"), LISTEN=RawAnimation.begin().thenLoop("animation.pursuer.listen"), INVESTIGATE=RawAnimation.begin().thenLoop("animation.pursuer.investigate"), ATTACK=RawAnimation.begin().thenPlayAndHold("animation.pursuer.attack");
    private static final RawAnimation ROAR=RawAnimation.begin().thenPlayAndHold("animation.pursuer.roar");
    private static final RawAnimation TARGET=RawAnimation.begin().thenPlayAndHold("animation.pursuer.target_acquired");
    private static final RawAnimation REPEL=RawAnimation.begin().thenPlayAndHold("animation.pursuer.light_repel");
    private static final RawAnimation MORPH=RawAnimation.begin().thenPlayAndHold("animation.pursuer.transform");
    private static final RawAnimation V9_SWIPE=RawAnimation.begin().thenPlayAndHold("animation.pursuer.attack_swipe");
    // 1.6 s authored clip, impact during the forward swipe at 0.65 s.
    private static final int V9_SWIPE_TICKS=32,V9_SWIPE_IMPACT_TICK=13;
    private static final RawAnimation V9_STALK=RawAnimation.begin().thenLoop("animation.pursuer.true_darkness_stalk");
    private static final RawAnimation V9_REPEL_DARK=RawAnimation.begin().thenPlayAndHold("animation.pursuer.light_repel_true_darkness");
    private static final RawAnimation V9_STAND_UP=RawAnimation.begin().thenPlayAndHold("animation.pursuer.stand_up");
    private static final RawAnimation V9_STAND_IDLE=RawAnimation.begin().thenLoop("animation.pursuer.stand_idle");
    private static final RawAnimation V9_STAND_DOWN=RawAnimation.begin().thenPlayAndHold("animation.pursuer.stand_down");
    private static final RawAnimation V9_MORPH=RawAnimation.begin().thenPlay("animation.pursuer.stand_up").thenPlayAndHold("animation.pursuer.stand_idle");
    public static final int MORPH_END=104, MORPH_PREVIEW_END=304;
    @Override public AnimatableInstanceCache getAnimatableInstanceCache(){return geoCache;}
    @Override public void registerControllers(AnimatableManager.ControllerRegistrar controllers){
        controllers.add(new AnimationController<ListeningEntity>(this,"presence",3,state->{
            state.getController().transitionLength(repelling()||v9Preview()&&attackPoseTicks()>0?0:3);
            if(comparisonPreview())return state.setAndContinue(IDLE);
            if(transforming())return state.setAndContinue(v9Preview()?V9_MORPH:MORPH);
            if(repelling())return state.setAndContinue(v9DarkRepel()?V9_REPEL_DARK:REPEL);
            if(lightRoaring()||silenceIntro())return state.setAndContinue(ROAR);
            if(lightFleeing()&&entityData.get(LOCOMOTION)>0)return state.setAndContinue(RUN);
            if(entityData.get(LIGHT_BEHAVIOR)>0)return state.setAndContinue(IDLE);
            if(v9Preview()&&uprightStage()>0)return state.setAndContinue(uprightStage()==1?V9_STAND_UP:uprightStage()==2?V9_STAND_IDLE:V9_STAND_DOWN);
            if(entityData.get(ATTACK_POSE)>0)return state.setAndContinue(v9Preview()?V9_SWIPE:ATTACK);
            if(targeting())return state.setAndContinue(v9Preview()?IDLE:visualConfirmed()?TARGET:LISTEN);
            int locomotion=entityData.get(LOCOMOTION);
            if(locomotion>0)return state.setAndContinue(locomotion==2?RUN:stalking()?V9_STALK:WALK);
            if(investigating())return state.setAndContinue(v9Preview()?IDLE:INVESTIGATE);
            return state.setAndContinue(v9Preview()?IDLE:tickCount%164<68?LISTEN:IDLE);
        }));
    }
    private static final EntityDataAccessor<Boolean> COMPARISON_PREVIEW=SynchedEntityData.defineId(ListeningEntity.class,EntityDataSerializers.BOOLEAN);
    public boolean comparisonPreview(){return entityData.get(COMPARISON_PREVIEW);}
    void prepareComparison(boolean v9,float yaw){
        v9Preview(v9);markTemporary();
        entityData.set(COMPARISON_PREVIEW,true);
        entityData.set(EYE_LEVEL,20);
        lockedBodyYaw=yaw;
        setYRot(yaw);setYBodyRot(yaw);setYHeadRot(yaw);
        setNoAi(true);setInvulnerable(true);setNoGravity(true);
        setDeltaMovement(Vec3.ZERO);
    }
    private static final EntityDataAccessor<Integer> UPRIGHT_STAGE=SynchedEntityData.defineId(ListeningEntity.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> V9_STALKING=SynchedEntityData.defineId(ListeningEntity.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> V9_DARK_REPEL=SynchedEntityData.defineId(ListeningEntity.class,EntityDataSerializers.BOOLEAN);
    private int uprightTicks,uprightCooldown=80;
    public int uprightStage(){return entityData.get(UPRIGHT_STAGE);}
    public boolean stalking(){return v9Preview()&&entityData.get(V9_STALKING);}
    public boolean v9DarkRepel(){return v9Preview()&&entityData.get(V9_DARK_REPEL);}
    public int attackPoseTicks(){return entityData.get(ATTACK_POSE);}
    private void lowerPosture(){if(uprightStage()!=0){entityData.set(UPRIGHT_STAGE,0);uprightTicks=0;uprightCooldown=120;}}
    // Only rise while idle and with actual headroom. A fresh sensory event takes priority.
    private boolean idlePosture(){
        if(!v9Preview()||acousticOnly()||targetMemory.active(tickCount))return false;
        if(uprightStage()==0){
            if(uprightCooldown>0){uprightCooldown--;return false;}
            if(!getNavigation().isDone()||!onGround()||bodyLight(position())>tolerance())return false;
            if(!level().noCollision(this,getBoundingBox().expandTowards(0,0.85,0))){uprightCooldown=80;return false;}
            holdPosition();entityData.set(UPRIGHT_STAGE,1);uprightTicks=0;return true;
        }
        holdPosition();
        int stage=uprightStage();
        if(++uprightTicks>=(stage==1?31:stage==2?40:25)){
            uprightTicks=0;
            if(stage==3){lowerPosture();return false;}
            entityData.set(UPRIGHT_STAGE,stage+1);
        }
        return true;
    }
    private static final EntityDataAccessor<Boolean> V9_PREVIEW=SynchedEntityData.defineId(ListeningEntity.class,EntityDataSerializers.BOOLEAN);
    public boolean v9Preview(){return entityData.get(V9_PREVIEW);}
    void v9Preview(boolean value){
        entityData.set(V9_PREVIEW,value);
        var step=getAttribute(Attributes.STEP_HEIGHT);
        if(step!=null)step.setBaseValue(value?PursuerHuntRules.V9_STEP_HEIGHT:0.6);
        refreshDimensions();
    }
    @Override protected net.minecraft.world.entity.EntityDimensions getDefaultDimensions(net.minecraft.world.entity.Pose pose){
        if(entityData!=null&&v9Preview())
            return net.minecraft.world.entity.EntityDimensions.scalable(1.6f,uprightStage()==0?3.5f:4.35f).withEyeHeight(uprightStage()==0?2.85f:3.65f);
        return super.getDefaultDimensions(pose);
    }
    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> key){
        super.onSyncedDataUpdated(key);
        if(key.equals(V9_PREVIEW)||key.equals(UPRIGHT_STAGE))refreshDimensions();
    }
    private static final EntityDataAccessor<Boolean> INVESTIGATING=SynchedEntityData.defineId(ListeningEntity.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> REPEL_AGE=SynchedEntityData.defineId(ListeningEntity.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> TARGET_AGE=SynchedEntityData.defineId(ListeningEntity.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> TARGET_YAW=SynchedEntityData.defineId(ListeningEntity.class,EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Boolean> LOCAL_REPEL_SOUND=SynchedEntityData.defineId(ListeningEntity.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> MORPH_AGE=SynchedEntityData.defineId(ListeningEntity.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<Optional<UUID>> MORPH_PLAYER=SynchedEntityData.defineId(ListeningEntity.class,EntityDataSerializers.OPTIONAL_UUID);
    private static final EntityDataAccessor<Boolean> ACOUSTIC_ONLY=SynchedEntityData.defineId(ListeningEntity.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> SILENCE_INTRO=SynchedEntityData.defineId(ListeningEntity.class,EntityDataSerializers.INT);
    public boolean silenceIntro(){return entityData.get(SILENCE_INTRO)>0;}
    void beginSilenceIntro(){
        entityData.set(SILENCE_INTRO,EncounterRules.SILENCE_INTRO_TICKS);
        holdPosition();lockedBodyYaw=yBodyRot;
    }
    private static final EntityDataAccessor<Integer> ATTACK_POSE=SynchedEntityData.defineId(ListeningEntity.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> LOCOMOTION=SynchedEntityData.defineId(ListeningEntity.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> VISUAL_CONFIRMED=SynchedEntityData.defineId(ListeningEntity.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> LIGHT_BEHAVIOR=SynchedEntityData.defineId(ListeningEntity.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> EYE_LEVEL=SynchedEntityData.defineId(ListeningEntity.class,EntityDataSerializers.INT);
    private final PursuerAttention attention=new PursuerAttention();
    private final PursuerSensors sensors=new PursuerSensors(this);
    private final PursuerTargetMemory<Vec3> targetMemory=new PursuerTargetMemory<>();
    private boolean everEngaged;
    private int searchWait,searchIndex;
    private Vec3 searchAnchor;
    private int nextHuntRoute;
    private void resetSearch(){searchWait=searchIndex=0;searchAnchor=null;}
    private float lockedBodyYaw;
    private UUID repulsionOwner,heardPlayer,focusedPlayer,pendingAttack;
    private Vec3 heard;
    private int attackDelay,repath,visualReactionCooldown,repelLightTicks,attackPose;
    private BlackoutRegion bounds;
    private boolean temporary,natural;
    private UUID nightOwner;
    private double nightOrbitAngle;
    private int nightOrbitStep;
    boolean nightPatrol(){return nightOwner!=null;}
    void beginNightPatrol(ServerPlayer owner){
        nightOwner=owner.getUUID();
        nightOrbitAngle=Math.atan2(getZ()-owner.getZ(),getX()-owner.getX());
        entityData.set(V9_STALKING,true);
        entityData.set(EYE_LEVEL,0);
    }
    private int boundaryAge,boundaryWait,ignoreUntil,uninterested,previousBodyLight=-1,eyeGrace,lightMode,modeAge,clearLightTicks;
    private BlockPos roarTorch;
    private UUID roarPlayer;
    private net.minecraft.world.InteractionHand roarHand;
    private boolean leaveAfterFlee,runIntent,routeLightBlocked;
    private int routeFailures,stalledTicks,settledLight,edgeRetry,failedLightEscapes;
    private static final int CORNERED_ROAR_TICKS=64; // original authored duration plus transition
    private static final int V9_CORNERED_ROAR_TICKS=75; // V9.7: 3.6 seconds (72 ticks) plus transition
    private Vec3 lastBoundaryPosition;
    private Vec3 boundaryAnchor;
    private Vec3 previousLightPosition;
    private final java.util.Set<BlockPos> boundaryVisited=new java.util.HashSet<>();
    void markNatural(){natural=true;}
    private int tolerance(){
        if(nightPatrol())return 15;
        int adapted=PursuerAdaptation.tolerance((ServerLevel)level());
        return targetMemory.active(tickCount)?PursuerLightRules.huntTolerance(adapted,PursuerAdaptation.repelThreshold(),acousticOnly()):adapted;
    }
    void markTemporary(){temporary=true;}
    public ListeningEntity(EntityType<? extends ListeningEntity> type,Level level){super(type,level);if(!level.isClientSide)v9Preview(true);}
    public static AttributeSupplier.Builder attributes(){
        return PathfinderMob.createMobAttributes().add(Attributes.MAX_HEALTH,40).add(Attributes.MOVEMENT_SPEED,0.26)
            .add(Attributes.ATTACK_DAMAGE,4).add(Attributes.FOLLOW_RANGE,PursuerHuntRules.ACTION_HEARING).add(Attributes.KNOCKBACK_RESISTANCE,1.0).add(Attributes.STEP_HEIGHT,0.6);
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder builder){super.defineSynchedData(builder);builder.define(COMPARISON_PREVIEW,false);builder.define(V9_PREVIEW,false);builder.define(UPRIGHT_STAGE,0);builder.define(V9_STALKING,false);builder.define(V9_DARK_REPEL,false);builder.define(INVESTIGATING,false);builder.define(REPEL_AGE,-1);builder.define(TARGET_AGE,-1);builder.define(TARGET_YAW,0f);builder.define(LOCAL_REPEL_SOUND,false);builder.define(MORPH_AGE,-1);builder.define(MORPH_PLAYER,Optional.empty());builder.define(ACOUSTIC_ONLY,false);builder.define(SILENCE_INTRO,0);builder.define(VISUAL_CONFIRMED,false);builder.define(LOCOMOTION,0);builder.define(ATTACK_POSE,0);builder.define(LIGHT_BEHAVIOR,0);builder.define(EYE_LEVEL,0);}
    public boolean acousticOnly(){return entityData.get(ACOUSTIC_ONLY);}
    void acousticOnly(boolean value){entityData.set(ACOUSTIC_ONLY,value);if(value){entityData.set(VISUAL_CONFIRMED,false);entityData.set(EYE_LEVEL,0);eyeGrace=0;focusedPlayer=null;}}
    public boolean visualConfirmed(){return entityData.get(VISUAL_CONFIRMED);}
    public float eyeIntensity(float partialTick){
        return acousticOnly()||repelling()||transforming()?0:entityData.get(EYE_LEVEL)/20f;
    }
    public boolean runningAnimation(){return entityData.get(LOCOMOTION)==2;}
    private void setRunIntent(boolean value){runIntent=value;setSprinting(false);}
    public boolean lightRoaring(){return entityData.get(LIGHT_BEHAVIOR)==3;}
    public boolean lightFleeing(){int mode=entityData.get(LIGHT_BEHAVIOR);return mode==1||mode==4;}
    private void lightMode(int mode){lightMode=mode;modeAge=0;entityData.set(LIGHT_BEHAVIOR,mode);}
    private void updateEyes(boolean seen){
        if(acousticOnly()){eyeGrace=0;entityData.set(EYE_LEVEL,0);return;}
        if(seen)eyeGrace=30;else if(eyeGrace>0)eyeGrace--;
        int old=entityData.get(EYE_LEVEL);
        int next=eyeGrace>0?Math.min(20,old+2):Math.max(0,old-1);
        if(old!=next)entityData.set(EYE_LEVEL,next);
    }
    public int morphAge(){return entityData.get(MORPH_AGE);}
    public boolean transforming(){return morphAge()>=0;}
    public Optional<UUID> morphPlayer(){return entityData.get(MORPH_PLAYER);}
    // Dedicated preview only; never changes the natural DEAD SILENCE encounter.
    void beginTransformation(ServerPlayer player){
        if(level().isClientSide||transforming()||repelling())return;
        entityData.set(MORPH_PLAYER,Optional.of(player.getUUID()));
        entityData.set(MORPH_AGE,0);
        getNavigation().stop();setRunIntent(false);
        setNoAi(true);setInvulnerable(true);setNoGravity(true);setDeltaMovement(Vec3.ZERO);
    }
    public int targetAge(){return entityData.get(TARGET_AGE);}
    public boolean targeting(){return targetAge()>=0;}
    public float targetYaw(){return entityData.get(TARGET_YAW);}
    public int repulsionAge(){return entityData.get(REPEL_AGE);}
    public boolean repelling(){return repulsionAge()>=0;}
    public int presentationRepelAge(){int age=repulsionAge();return !v9DarkRepel()?age:age<=56?Math.min(age,48):age-8;}
    public boolean localRepelSound(){return entityData.get(LOCAL_REPEL_SOUND);}
    void compactRepelPreview(){
        var scale=getAttribute(Attributes.SCALE);
        if(scale!=null){scale.setBaseValue(v9Preview()?0.50:0.65);refreshDimensions();}
    }
    void beginRepulsion(ServerPlayer owner){beginRepulsion(owner,true);}
    private void beginRepulsion(ServerPlayer owner,boolean localSound){
        if(repelling()||transforming())return;
        lowerPosture();
        entityData.set(V9_DARK_REPEL,v9Preview()&&owner!=null);
        repulsionOwner=owner==null?null:owner.getUUID();
        targetMemory.clear();heard=null;heardPlayer=focusedPlayer=null;
        entityData.set(VISUAL_CONFIRMED,false);
        entityData.set(TARGET_AGE,-1);entityData.set(INVESTIGATING,false);
        entityData.set(LOCAL_REPEL_SOUND,localSound);entityData.set(REPEL_AGE,0);
        getNavigation().stop();setRunIntent(false);
        setNoAi(true);setInvulnerable(true);setNoGravity(true);setDeltaMovement(Vec3.ZERO);
        attackPose=0;entityData.set(ATTACK_POSE,0);entityData.set(LOCOMOTION,0);
    }
    @Override public boolean shouldBeSaved(){return !temporary&&!transforming()&&!lightRoaring()&&super.shouldBeSaved();}
    @Override public boolean isPushable(){return false;}
    // Custom physical footfalls are played once by the client from this entity's actual position.
    @Override protected void playStepSound(BlockPos pos,BlockState state){}
    private void tickRepulsion(ServerLevel server){
        var owner=repulsionOwner==null?null:server.getServer().getPlayerList().getPlayer(repulsionOwner);
        if(repulsionOwner!=null&&(owner==null||!owner.isAlive()||owner.serverLevel()!=server)){discard();return;}
        getNavigation().stop();setDeltaMovement(Vec3.ZERO);
        int age=repulsionAge()+1;
        int presentationAge=v9DarkRepel()?(age<=56?Math.min(age,48):age-8):age;
        int count=PursuerPresentation.smokeCount(presentationAge);
        if(count>0)server.sendParticles(ParticleTypes.LARGE_SMOKE,getX(),getY()+1.25,getZ(),count,0.58,0.78,0.58,0.035);
        if(presentationAge>=PursuerPresentation.END_TICK){
            server.sendParticles(ParticleTypes.SMOKE,getX(),getY()+0.9,getZ(),20,0.65,0.75,0.65,0.035);
            discard();return;
        }
        entityData.set(REPEL_AGE,age);
    }
    public boolean investigating(){return entityData.get(INVESTIGATING);}
    @Override protected void registerGoals(){} // acoustic/visual state machine owns navigation
    void bind(BlackoutRegion region){bounds=region;}
    /** Natural body territory follows the encounter owner, not a live pursuit target. */
    void followRegion(ServerPlayer owner){
        if(!natural||acousticOnly()||comparisonPreview()||repelling()||transforming()||lightRoaring())return;
        var at=owner.blockPosition();
        if(bounds!=null&&Math.abs(at.getX()-bounds.x())<=16&&Math.abs(at.getY()-bounds.y())<=16&&Math.abs(at.getZ()-bounds.z())<=16)return;
        var next=new BlackoutRegion(at.getX(),at.getY(),at.getZ(),PursuerHuntRules.ROAM_RADIUS,PursuerHuntRules.ROAM_HEIGHT);
        var here=blockPosition();
        if(next.contains(here.getX(),here.getY(),here.getZ())){bounds=next;repath=0;}
    }
    private boolean inside(Vec3 pos){return bounds!=null&&bounds.contains(Mth.floor(pos.x),Mth.floor(pos.y),Mth.floor(pos.z));}
    private void ensureBounds(){
        if(bounds==null){var pos=blockPosition();bounds=new BlackoutRegion(pos.getX(),pos.getY(),pos.getZ(),PursuerHuntRules.ROAM_RADIUS,PursuerHuntRules.ROAM_HEIGHT);}
    }
    private void lockBody(){
        getNavigation().stop();setRunIntent(false);setYRot(lockedBodyYaw);setYBodyRot(lockedBodyYaw);setYHeadRot(lockedBodyYaw);
        setDeltaMovement(0,getDeltaMovement().y,0);
    }
    private void updateHeadDirection(){
        if(heard==null)return;
        Vec3 delta=heard.subtract(position());
        if(delta.horizontalDistanceSqr()<0.01)return;
        float yaw=(float)Math.toDegrees(Math.atan2(-delta.x,delta.z));
        entityData.set(TARGET_YAW,Mth.wrapDegrees(yaw-lockedBodyYaw));
    }
    boolean canHearVoice(ServerPlayer player){
        ensureBounds();
        return !nightPatrol()&&!acousticOnly()&&!repelling()&&!transforming()&&!lightRoaring()&&tickCount>=ignoreUntil
            &&eligibleMemoryTarget(player)&&PursuerPerception.canHear(true,true,position().distanceTo(player.position()),PursuerHuntRules.ACTION_HEARING);
    }
    private double acousticPriority;
    private int acousticSampleTick=-10000,strikeSampleTick=-10000;
    private int roamRetry,roamStall,acousticSearchSince=-1,roamIndex;
    private Vec3 roamLastPosition,roamGoal;
    private Vec3 strikeSoundPosition;
    private record AcousticSample(UUID id,Vec3 point,double priority,int tick){}
    private final java.util.Map<Object,AcousticSample> soundCandidates=new java.util.HashMap<>();
    private final java.util.Map<Object,Integer> unreachableSounds=new java.util.HashMap<>();
    private boolean eligibleAcoustic(LivingEntity entity){
        return entity!=null&&entity!=this&&!(entity instanceof ListeningEntity)&&!(entity instanceof OtherPresenceEntity)
            &&!(entity instanceof net.minecraft.world.entity.ambient.Bat)
            &&entity.isAlive()&&entity.level()==level()&&inside(entity.position())
            &&(!(entity instanceof ServerPlayer p)||eligibleTarget(p));
    }
    private LivingEntity resolveLiving(UUID id){
        if(id==null||!(level() instanceof ServerLevel server))return null;
        var entity=server.getEntity(id);
        return entity instanceof LivingEntity living?living:null;
    }
    private Object soundKey(UUID id,Vec3 point){return id==null?BlockPos.containing(point):id;}
    void hearAcoustic(Vec3 source,LivingEntity emitter,int score){
        if(!acousticOnly()||silenceIntro()||comparisonPreview()||repelling()||transforming()||lightRoaring()||!isAlive())return;
        ensureBounds();
        if(!inside(source)||emitter!=null&&!eligibleAcoustic(emitter))return;
        double priority=DeadSilenceHearing.priority(score,position().distanceTo(source));
        if(priority<=0)return;
        UUID id=emitter==null?null:emitter.getUUID();
        Object key=soundKey(id,source);
        if(unreachableSounds.getOrDefault(key,0)>tickCount)return;
        if(soundCandidates.size()>=24&&!soundCandidates.containsKey(key)){
            var weakest=soundCandidates.entrySet().stream().min(java.util.Comparator.comparingDouble(x->x.getValue().priority())).orElse(null);
            if(weakest==null||weakest.getValue().priority()>=priority)return;
            soundCandidates.remove(weakest.getKey());
        }
        var old=soundCandidates.get(key);
        if(old==null||old.tick()!=tickCount||priority>=old.priority())soundCandidates.put(key,new AcousticSample(id,source,priority,tickCount));
    }
    private boolean reachableNoise(Vec3 point){
        if(!inside(point)||!level().hasChunkAt(BlockPos.containing(point)))return false;
        if(position().subtract(point).horizontalDistance()<=2.8&&Math.abs(point.y-getY())<=1.6&&clearStrikeRay(point.add(0,0.5,0)))return true;
        // Ground navigation must terminate within striking distance of the actual noise.
        // A partial route beneath a flying source or across a wall is not enough.
        Path path=getNavigation().createPath(BlockPos.containing(point),1);
        if(path==null||path.getNodeCount()==0||!darkPath(path))return false;
        Vec3 end=path.getEntityPosAtNode(this,path.getNodeCount()-1);
        if(end.subtract(point).horizontalDistance()>2.8||Math.abs(end.y-point.y)>1.6)return false;
        return level().clip(new net.minecraft.world.level.ClipContext(end.add(0,1.2,0),point.add(0,0.5,0),
            net.minecraft.world.level.ClipContext.Block.COLLIDER,net.minecraft.world.level.ClipContext.Fluid.NONE,this)).getType()==net.minecraft.world.phys.HitResult.Type.MISS;
    }
    private void selectAcousticNoise(){
        if(tickCount%4!=0||soundCandidates.isEmpty())return;
        unreachableSounds.entrySet().removeIf(x->x.getValue()<=tickCount);
        soundCandidates.entrySet().removeIf(x->tickCount-x.getValue().tick()>16);
        var ordered=soundCandidates.entrySet().stream().sorted((a,b)->Double.compare(b.getValue().priority(),a.getValue().priority())).limit(3).toList();
        for(var entry:ordered){
            var sample=entry.getValue();soundCandidates.remove(entry.getKey());
            var previous=targetMemory.current(tickCount);
            boolean same=previous!=null&&java.util.Objects.equals(previous.player(),sample.id())
                &&(sample.id()!=null||previous.position().distanceToSqr(sample.point())<4);
            if(previous!=null&&!same&&!DeadSilenceHearing.switchSource(acousticPriority,tickCount-acousticSampleTick,sample.priority()))continue;
            boolean moved=previous==null||previous.position().distanceToSqr(sample.point())>2.25;
            if((!same||moved)&&!reachableNoise(sample.point())){
                if(unreachableSounds.size()>=48)unreachableSounds.clear();
                unreachableSounds.put(entry.getKey(),tickCount+30);continue;
            }
            if(previous!=null&&sample.tick()<previous.tick())continue;
            if(!same){targetMemory.clear();repath=0;nextHuntRoute=0;}
            if(!targetMemory.observe(sample.id(),sample.point(),sample.tick(),PursuerTargetMemory.Sense.SOUND))continue;
            acousticPriority=sample.priority();acousticSampleTick=sample.tick();
            heard=sample.point();heardPlayer=sample.id();everEngaged=true;uninterested=0;
            if(moved||!same){
                resetSearch();acousticSearchSince=-1;roamIndex=0;roamGoal=null;
                roamRetry=0;roamStall=0;routeFailures=0;
                getNavigation().stop();repath=0;nextHuntRoute=0;
            }
            if(attackPose>0||lightMode!=0)return;
            attention.resumePursuit();
            entityData.set(TARGET_AGE,-1);
            entityData.set(INVESTIGATING,true);return;
        }
    }
    private boolean clearStrikeRay(Vec3 point){
        Vec3 origin=position().add(0,Math.min(1.4,getBbHeight()*0.48),0);
        return level().clip(new net.minecraft.world.level.ClipContext(origin,point,
            net.minecraft.world.level.ClipContext.Block.COLLIDER,net.minecraft.world.level.ClipContext.Fluid.NONE,this)).getType()==net.minecraft.world.phys.HitResult.Type.MISS;
    }
    private Vec3 strikePoint(LivingEntity target){
        var box=target.getBoundingBox();
        return new Vec3(Mth.clamp(getX(),box.minX,box.maxX),Mth.clamp(getY()+1.3,box.minY,box.maxY),Mth.clamp(getZ(),box.minZ,box.maxZ));
    }
    private boolean swipeReach(LivingEntity target,boolean facing){
        if(target==null||!target.isAlive()||target.level()!=level())return false;
        Vec3 point=strikePoint(target),delta=point.subtract(position());
        var box=target.getBoundingBox();
        if(delta.horizontalDistanceSqr()>3.0*3.0||box.minY>getY()+2.0||box.maxY<getY()-0.35)return false;
        if(facing){
            double yaw=Math.toRadians(lockedBodyYaw);
            Vec3 direction=new Vec3(-Math.sin(yaw),0,Math.cos(yaw));
            Vec3 toward=new Vec3(delta.x,0,delta.z);
            if(toward.lengthSqr()>0.16&&direction.dot(toward.normalize())<0.10)return false;
        }
        return clearStrikeRay(point)||clearStrikeRay(box.getCenter());
    }
    private void clearHuntEvidence(){
        targetMemory.clear();attention.clear();heard=null;heardPlayer=null;resetSearch();
        entityData.set(TARGET_AGE,-1);acousticPriority=0;repath=0;nextHuntRoute=0;
        acousticSearchSince=-1;roamIndex=0;roamGoal=null;roamRetry=0;routeFailures=0;
        getNavigation().stop();setRunIntent(false);
    }
    private boolean supportedAcousticStrike(LivingEntity source,Vec3 sample,int sampleAge){
        // A remembered block is an investigation goal, not a combat target.
        // The heard entity must still occupy the sampled area and be physically reachable.
        return eligibleAcoustic(source)&&sample!=null&&DeadSilenceHearing.freshForStrike(sampleAge)
            &&source.getBoundingBox().inflate(0.9).contains(sample.add(0,0.5,0))
            &&swipeReach(source,false)
            &&PursuerLightRules.canAttack(bodyLight(position()),bodyLight(source.position()),tolerance());
    }
    private boolean roam(Vec3 anchor){
        setRunIntent(false);
        if(!getNavigation().isDone()&&roamGoal!=null&&roamStall<8&&darkPath(getNavigation().getPath(),2))return true;
        getNavigation().stop();roamGoal=null;
        if(tickCount<roamRetry)return false;
        roamRetry=tickCount+4;
        // Keep walking to a succession of reachable waypoints. Near a sound, sweep
        // outward around its actual origin; otherwise roam through the encounter region.
        for(int attempt=0;attempt<8;attempt++){
            Vec3 destination;
            if(anchor!=null&&attempt<6){
                int index=roamIndex++;
                double angle=index*2.399963229728653; // distribute successive search points
                double radius=2+(index%3)*1.5;
                BlockPos q=BlockPos.containing(anchor.add(Math.cos(angle)*radius,0,Math.sin(angle)*radius));
                int dy=attempt%3==0?0:attempt%3==1?-1:1;
                q=q.above(dy);
                if(!level().hasChunkAt(q)||!level().hasChunkAt(q.below())||!level().getBlockState(q.below()).isSolidRender(level(),q.below()))continue;
                destination=Vec3.atBottomCenterOf(q);
            }else destination=DefaultRandomPos.getPos(this,7,3);
            if(destination==null||!inside(destination)||position().distanceToSqr(destination)<2.25
                    ||PursuerHuntRules.avoidPatrol(bodyLight(destination),tolerance()))continue;
            Path path=route(destination);
            if(path!=null&&getNavigation().moveTo(path,PursuerHuntRules.PATROL_SPEED)){
                roamGoal=destination;roamStall=0;return true;
            }
        }
        return false;
    }
    private void acousticSearch(Vec3 sample){
        if(acousticSearchSince<0){
            acousticSearchSince=tickCount;roamIndex=0;roamGoal=null;
            roamRetry=0;getNavigation().stop();
        }
        if(tickCount-acousticSearchSince>=DeadSilenceHearing.SEARCH_TICKS){
            unreachableSounds.put(soundKey(heardPlayer,sample),tickCount+12);
            clearHuntEvidence();entityData.set(INVESTIGATING,false);roam(null);return;
        }
        entityData.set(INVESTIGATING,true);roam(sample);
    }
    private void updateRoamMotion(){
        if(roamLastPosition!=null&&!getNavigation().isDone()&&position().distanceToSqr(roamLastPosition)<0.0004)roamStall++;
        else roamStall=0;
        roamLastPosition=position();
        if(roamStall>=8){
            getNavigation().stop();roamGoal=null;repath=0;nextHuntRoute=0;roamRetry=0;
        }
    }
    private void tickAcousticHunt(){
        entityData.set(VISUAL_CONFIRMED,false);updateEyes(false);
        selectAcousticNoise();attention.tick();
        var evidence=targetMemory.current(tickCount);
        if(evidence==null||tickCount-acousticSampleTick>=DeadSilenceHearing.MEMORY_TICKS){
            if(heard!=null)clearHuntEvidence();
            entityData.set(INVESTIGATING,false);roam(null);return;
        }
        Vec3 sample=evidence.position();
        LivingEntity source=resolveLiving(evidence.player());
        // Do not freeze to listen on every new sample: take the reaction while moving.
        if(targeting()){entityData.set(TARGET_AGE,-1);repath=0;}
        if(attention.phase()==PursuerAttention.Phase.TARGET)attention.resumePursuit();
        if(attackDelay==0&&supportedAcousticStrike(source,sample,tickCount-acousticSampleTick)){
            strikeSoundPosition=sample;strikeSampleTick=acousticSampleTick;
            pendingAttack=source.getUUID();
            faceBoundary(sample);lockedBodyYaw=yBodyRot;
            roamGoal=null;acousticSearchSince=-1;
            beginSwipe();return;
        }
        // During recovery or after a source vanishes, circle rather than swipe empty space.
        boolean atSound=position().subtract(sample).horizontalDistance()<=2.8&&Math.abs(sample.y-getY())<=1.6&&clearStrikeRay(sample.add(0,0.5,0));
        if(atSound||acousticSearchSince>=0){acousticSearch(sample);return;}
        if(evidence.player()!=null&&!eligibleAcoustic(source)&&tickCount-acousticSampleTick>12){acousticSearch(sample);return;}
        roamGoal=null;
        if(navigate(sample,PursuerHuntRules.RUN_SPEED)){setRunIntent(true);routeFailures=0;return;}
        // Failed routes should not leave the creature standing for the rest of the event.
        if(++routeFailures>=3||roamStall>=8){acousticSearch(sample);return;}
        roamRetry=0;
        acousticSearch(sample);
    }
    void hear(Vec3 source,ServerPlayer player){
        if(nightPatrol())return;
        if(acousticOnly()){hearAcoustic(source,player,55);return;}
        if(comparisonPreview())return;
        if(transforming()||repelling()||!isAlive()||tickCount<ignoreUntil)return;
        ensureBounds();
        if(!inside(source)||player!=null&&(player.isCreative()||player.isSpectator()||!player.isAlive()))return;
        if(focusedPlayer!=null&&visiblePlayer(resolve(focusedPlayer)))return;
        UUID id=player==null?null:player.getUUID();
        boolean newEvidence=!targetMemory.active(tickCount);
        if(!acousticOnly()&&id!=null&&!targetMemory.accepts(id,tickCount)){
            var old=targetMemory.current(tickCount);
            if(old==null||tickCount-old.tick()<20)return;
            targetMemory.clear();newEvidence=true;
        }
        if(!targetMemory.observe(id,source,tickCount,PursuerTargetMemory.Sense.SOUND))return;
        if(newEvidence)System.out.println("[WTY PURSUER SENSOR] HEARD distance="+String.format(java.util.Locale.ROOT,"%.1f",position().distanceTo(source)));
        lowerPosture();
        everEngaged=true;heard=source;heardPlayer=id;resetSearch();uninterested=0;
        // Sound refreshes evidence without interrupting a committed light reaction or attack.
        if(lightMode!=0||attackPose>0)return;
        boolean first=acousticOnly()?attention.hear(PursuerAttention.MIN_REACTION+random.nextInt(PursuerAttention.MAX_REACTION-PursuerAttention.MIN_REACTION+1)):attention.hearNormal();
        if(first){
            if(!acousticOnly())faceBoundary(source);
            lockedBodyYaw=yBodyRot;
            lockBody();
            entityData.set(TARGET_AGE,0);
        }
        if(attention.phase()==PursuerAttention.Phase.TARGET)updateHeadDirection();
        // Continued footsteps/voice refresh the remembered origin, never restart the reaction.
        entityData.set(INVESTIGATING,true);
    }
    private ServerPlayer resolve(UUID id){
        if(id==null||!(level() instanceof ServerLevel server))return null;
        return server.getServer().getPlayerList().getPlayer(id);
    }
    private boolean eligibleTarget(ServerPlayer p){
        return p!=null&&p.isAlive()&&!p.isCreative()&&!p.isSpectator()&&p.serverLevel()==level()&&inside(p.position());
    }
    private boolean visiblePlayer(ServerPlayer p){return sensors.track(p,this::eligibleTarget);}
    private boolean eligibleMemoryTarget(ServerPlayer p){
        if(!eligibleTarget(p))return false;
        if(targetMemory.accepts(p.getUUID(),tickCount))return true;
        var old=targetMemory.current(tickCount);
        return !acousticOnly()&&old!=null&&tickCount-old.tick()>=20&&!visiblePlayer(resolve(focusedPlayer));
    }
    private ServerPlayer senseTarget(){
        if(acousticOnly())return null;
        var evidence=targetMemory.current(tickCount);
        UUID known=evidence==null?null:evidence.player();
        // Previously confirmed identities may be reacquired only with real LOS and range.
        ServerPlayer tracked=known!=null?resolve(known):resolve(focusedPlayer);
        return sensors.visualTarget(tracked,resolve(known),true,acousticOnly()?this::eligibleMemoryTarget:this::eligibleTarget);
    }
    private void rememberSight(ServerPlayer p){
        var old=targetMemory.current(tickCount);
        if(!acousticOnly()&&!targetMemory.accepts(p.getUUID(),tickCount))targetMemory.clear();
        if(!targetMemory.observe(p.getUUID(),p.position(),tickCount,PursuerTargetMemory.Sense.SIGHT))return;
        if(old==null||old.sense()!=PursuerTargetMemory.Sense.SIGHT||!p.getUUID().equals(old.player()))
            System.out.println("[WTY PURSUER SENSOR] SEEN distance="+String.format(java.util.Locale.ROOT,"%.1f",distanceTo(p)));
        lowerPosture();
        everEngaged=true;focusedPlayer=heardPlayer=p.getUUID();heard=p.position();resetSearch();uninterested=0;
    }
    private void startStrike(LivingEntity target){
        pendingAttack=v9Preview()?target.getUUID():null;
        strikeSoundPosition=null;
        if(!v9Preview())target.hurt(damageSources().mobAttack(this),4.0f);
        faceBoundary(target.position());lockedBodyYaw=yBodyRot;
        beginSwipe();
    }
    private void beginSwipe(){
        holdPosition();
        attackPose=v9Preview()?V9_SWIPE_TICKS:16;entityData.set(ATTACK_POSE,attackPose);
        attackDelay=v9Preview()?Math.max(V9_SWIPE_TICKS+4,PursuerHuntRules.ATTACK_COOLDOWN):PursuerHuntRules.ATTACK_COOLDOWN;
    }
    private void resolveStrike(){
        var target=resolveLiving(pendingAttack);pendingAttack=null;
        if(acousticOnly()){
            // Revalidate at the authored impact: a moving source can still escape.
            if(supportedAcousticStrike(target,strikeSoundPosition,tickCount-strikeSampleTick)&&swipeReach(target,true))
                target.hurt(damageSources().mobAttack(this),4.0f);
            strikeSoundPosition=null;
            if(acousticSampleTick<=strikeSampleTick)clearHuntEvidence();
            return;
        }
        if(!(target instanceof ServerPlayer p)||!eligibleTarget(p)||!PursuerLightRules.canAttack(bodyLight(position()),playerLight(p),tolerance()))return;
        if(v9Preview()?swipeReach(p,true):PursuerHuntRules.attack(p.position().subtract(position()).horizontalDistance(),p.getY()-getY(),visiblePlayer(p)))
            p.hurt(damageSources().mobAttack(this),4.0f);
    }
    private boolean lightBlockedMovement;
    private int lightAt(BlockPos pos){return sensors.light(pos);}
    private int lightAt(Vec3 pos){return sensors.light(pos);}
    private int bodyLight(Vec3 pos){return sensors.bodyLight(pos);}
    private int playerLight(ServerPlayer p){return sensors.playerLight(p);}
    private boolean permittedSegment(Vec3 from,Vec3 to,int safe,int last){
        int steps=Math.max(1,(int)Math.ceil(from.distanceTo(to)/0.4));
        for(int i=1;i<=steps;i++){
            Vec3 sample=from.lerp(to,i/(double)steps);
            if(!inside(sample)||!level().hasChunkAt(BlockPos.containing(sample)))return false;
            if(level().getFluidState(BlockPos.containing(sample)).is(net.minecraft.tags.FluidTags.LAVA))return false;
            int next=bodyLight(sample);
            if(!nightPatrol()&&!PursuerLightRules.canMove(last,next,safe,PursuerAdaptation.repelThreshold()))return false;
            last=next;
        }
        return true;
    }
    // Vanilla steering and momentum can skip nodes. Enforce the same rule on actual movement.
    /** V9 ground stride uses blocks/tick, independently of the legacy navigation multiplier.
     * Never create motion while stationary, bypass collisions, or overshoot a nearby path node. */
    private Vec3 v9Stride(Vec3 motion){
        double horizontal=motion.horizontalDistance();
        if(horizontal<=0.000001)return motion;
        double limit=stalking()&&!runIntent?0.10:PursuerHuntRules.v9Step(runIntent);
        double step=Math.min(horizontal,limit);
        var path=getNavigation().getPath();
        if(onGround()&&!isInWater()&&!isInLava()&&!targeting()&&attackPose==0&&horizontal>0.008
                &&path!=null&&!getNavigation().isDone()&&path.getNextNodeIndex()<path.getNodeCount()){
            Vec3 offset=path.getEntityPosAtNode(this,path.getNextNodeIndex()).subtract(position());
            if(offset.x*motion.x+offset.z*motion.z>0)
                step=Math.min(limit,offset.horizontalDistance());
        }
        double factor=step/horizontal;
        return new Vec3(motion.x*factor,motion.y,motion.z*factor);
    }
    @Override public void move(MoverType type,Vec3 movement){
        if(!level().isClientSide&&comparisonPreview())return;
        if(!level().isClientSide&&lightMode==3&&!repelling()&&!transforming())return;
        if(!level().isClientSide&&type==MoverType.SELF&&lightMode==2){super.move(type,new Vec3(0,movement.y,0));return;}
        if(!level().isClientSide&&type==MoverType.SELF&&v9Preview()&&!repelling()&&!transforming())
            movement=v9Stride(movement);
        if(!level().isClientSide&&type==MoverType.SELF&&bounds!=null&&!repelling()&&!transforming()
                &&movement.horizontalDistanceSqr()>0.000001){
            Vec3 from=position();
            if(!permittedSegment(from,from.add(movement),tolerance(),bodyLight(from))){
                lightBlockedMovement=true;
                setDeltaMovement(0,getDeltaMovement().y,0);
                super.move(type,new Vec3(0,movement.y,0));
                return;
            }
        }
        super.move(type,movement);
    }
    private boolean darkPath(Path path){return darkPath(path,Integer.MAX_VALUE);}
    private boolean darkPath(Path path,int maxNodes){
        if(path==null||path.getNodeCount()==0)return false;
        int safe=tolerance(),last=bodyLight(position());
        Vec3 from=position();
        for(int i=path.getNextNodeIndex();i<path.getNodeCount()&&i-path.getNextNodeIndex()<maxNodes;i++){
            Vec3 point=path.getEntityPosAtNode(this,i);
            if(!permittedSegment(from,point,safe,last))return false;
            last=bodyLight(point);
            from=point;
        }
        return last<=safe||maxNodes!=Integer.MAX_VALUE;
    }
    private void patrol(){roam(null);}
    private void tickNightPatrol(){
        var server=(ServerLevel)level();
        var owner=server.getServer().getPlayerList().getPlayer(nightOwner);
        if(owner==null||owner.level()!=level()||!owner.isAlive()||owner.isSleeping()
                ||!NocturnalPresenceRules.night(server.getDayTime())){discard();return;}
        // This is ambient staging, not target acquisition: no sensory memory or attacks.
        entityData.set(VISUAL_CONFIRMED,false);entityData.set(EYE_LEVEL,0);
        entityData.set(INVESTIGATING,false);entityData.set(V9_STALKING,true);
        setRunIntent(false);updateRoamMotion();
        Vec3 anchor=owner.position();
        double distance=position().subtract(anchor).horizontalDistance();
        if(roamGoal!=null&&!getNavigation().isDone()&&roamStall<8
                &&roamGoal.subtract(anchor).horizontalDistance()<=20
                &&distance>=5&&darkPath(getNavigation().getPath(),2))return;
        getNavigation().stop();roamGoal=null;
        if(tickCount<roamRetry)return;
        roamRetry=tickCount+4;
        for(int i=0;i<8;i++){
            double angle=nightOrbitAngle+(0.55+i*0.65);
            double radius=8+(nightOrbitStep%3)*2;
            BlockPos base=BlockPos.containing(anchor.add(Math.cos(angle)*radius,0,Math.sin(angle)*radius));
            for(int dy:new int[]{0,-1,1,-2,2,-3,3}){
                var q=base.above(dy);
                if(!level().hasChunkAt(q)||!level().hasChunkAt(q.below())||!level().getBlockState(q.below()).isSolidRender(level(),q.below()))continue;
                Vec3 point=Vec3.atBottomCenterOf(q);
                if(!NocturnalPresenceRules.orbitDistance(point.subtract(anchor).horizontalDistance())||position().distanceToSqr(point)<4)continue;
                Path path=route(point);
                if(path!=null&&getNavigation().moveTo(path,PursuerHuntRules.PATROL_SPEED)){
                    roamGoal=point;roamStall=0;nightOrbitAngle=angle;nightOrbitStep++;return;
                }
            }
        }
        // If the player is inside a sealed structure or a narrow passage, keep
        // wandering along reachable ground rather than standing still or teleporting.
        roamRetry=0;roam(null);
    }
    private void clearBoundary(){boundaryAge=boundaryWait=clearLightTicks=0;boundaryVisited.clear();boundaryAnchor=null;lastBoundaryPosition=null;stalledTicks=0;failedLightEscapes=0;settledLight=-1;edgeRetry=0;roarTorch=null;roarPlayer=null;roarHand=null;leaveAfterFlee=false;lightMode(0);}
    private void abandon(){
        clearBoundary();targetMemory.clear();attention.clear();heard=null;heardPlayer=focusedPlayer=null;resetSearch();nextHuntRoute=0;
        entityData.set(VISUAL_CONFIRMED,false);entityData.set(INVESTIGATING,false);eyeGrace=0;entityData.set(EYE_LEVEL,0);
        getNavigation().stop();setRunIntent(false);ignoreUntil=tickCount+(acousticOnly()?200:20);roamGoal=null;roamRetry=tickCount+4;
        if(natural)discard();
    }
    private Path route(Vec3 target){
        if(!inside(target))return null;
        if(bodyLight(target)>tolerance()){routeLightBlocked=true;return null;}
        var path=getNavigation().createPath(BlockPos.containing(target.x,target.y,target.z),0);
        if(path==null||!path.canReach())return null;
        if(!darkPath(path)){routeLightBlocked=true;return null;}
        return path;
    }
    /** A hunt may use a useful partial route or approach a bright/unreachable target
     * from a reachable edge. All actual movement still obeys the light and collision rules. */
    private Path huntRoute(Vec3 target){
        if(!inside(target))return null;
        int safe=tolerance();
        double initial=position().distanceTo(target);
        Path direct=getNavigation().createPath(BlockPos.containing(target),0);
        if(usefulHuntPath(direct,target,initial,safe))return direct;
        Path best=null;double bestDistance=initial-0.35;int attempts=0;
        // Bounded alternative approach points; never load chunks or teleport.
        for(int radius:new int[]{2,4,6})for(int i=0;i<8;i++){
            double angle=i*Math.PI/4;
            BlockPos q=BlockPos.containing(target.add(Math.cos(angle)*radius,0,Math.sin(angle)*radius));
            for(int dy:new int[]{0,-1,1}){
                BlockPos at=q.above(dy);
                if(!level().hasChunkAt(at)||!level().getBlockState(at.below()).isSolidRender(level(),at.below()))continue;
                Vec3 point=Vec3.atBottomCenterOf(at);
                if(!inside(point)||bodyLight(point)>safe||point.distanceTo(target)>=bestDistance)continue;
                if(++attempts>12)return best;
                Path path=getNavigation().createPath(at,0);
                if(!usefulHuntPath(path,target,initial,safe))continue;
                double end=path.getEntityPosAtNode(this,path.getNodeCount()-1).distanceTo(target);
                if(end<bestDistance){best=path;bestDistance=end;}
                break;
            }
            if(best!=null&&bestDistance<=2.5)return best;
        }
        return best;
    }
    private boolean usefulHuntPath(Path path,Vec3 target,double initial,int safe){
        if(path==null||path.getNodeCount()<1)return false;
        Vec3 end=path.getEntityPosAtNode(this,path.getNodeCount()-1);
        return inside(end)&&bodyLight(end)<=safe&&end.distanceTo(target)<initial-0.35&&darkPath(path);
    }
    private void searchAroundEvidence(Vec3 anchor){
        if(searchAnchor==null||searchAnchor.distanceToSqr(anchor)>4){
            searchAnchor=anchor;roamIndex=0;roamGoal=null;roamRetry=0;
            getNavigation().stop();
        }
        entityData.set(INVESTIGATING,true);
        roam(searchAnchor);
    }
    private void holdPosition(){
        getNavigation().stop();setRunIntent(false);setSpeed(0);setDeltaMovement(0,getDeltaMovement().y,0);entityData.set(LOCOMOTION,0);
    }
    /** Prefer the lowest nonzero light on the reachable dark edge.
     * Distance breaks ties, so a stationary source never causes aimless wandering. */
    private boolean chooseBoundaryPoint(Vec3 anchor,boolean depart){
        Vec3 origin=position();
        int safe=tolerance(),current=bodyLight(origin);
        record Candidate(Vec3 point,int rank,double score){}
        var candidates=new java.util.ArrayList<Candidate>();
        var center=blockPosition();
        var checked=new java.util.HashSet<BlockPos>();
        for(int radius=1;radius<=8;radius++)for(int i=0;i<16;i++){
            double angle=i*Math.PI/8;
            for(int dy:new int[]{0,-1,1}){
                BlockPos q=center.offset((int)Math.round(Math.cos(angle)*radius),dy,(int)Math.round(Math.sin(angle)*radius));
                if(!checked.add(q)||!level().hasChunkAt(q)||!level().getBlockState(q.below()).isSolidRender(level(),q.below()))continue;
                Vec3 point=Vec3.atBottomCenterOf(q);
                if(!inside(point)||point.distanceTo(origin)<0.75)continue;
                int light=bodyLight(point);
                if(light>safe)continue;
                double delta=point.distanceTo(anchor)-origin.distanceTo(anchor);
                if(depart&&delta<0.5)continue;
                if(!depart&&current>0&&light>=current&&current<=safe)continue;
                if(!depart&&current==0&&light==0)continue;
                int rank=depart?0:PursuerLightRules.edgeRank(light,safe);
                double score=depart?delta-origin.distanceTo(point)*0.1:
                    -origin.distanceTo(point)-point.distanceTo(anchor)*0.12;
                candidates.add(new Candidate(point,rank,score));
            }
        }
        candidates.sort(java.util.Comparator.comparingInt(Candidate::rank)
                .thenComparing(java.util.Comparator.comparingDouble(Candidate::score).reversed()));
        int tried=0;
        for(var candidate:candidates){
            if(++tried>24)break;
            var path=route(candidate.point());
            if(path!=null&&getNavigation().moveTo(path,PursuerHuntRules.RUN_SPEED)){
                setRunIntent(true);return true;
            }
        }
        return false;
    }
    private void settleAtEdge(Vec3 anchor){
        holdPosition();lightMode(2);faceBoundary(anchor);
        settledLight=bodyLight(position());edgeRetry=0;
    }
    private void beginCorneredExit(Vec3 anchor){
        if(lightMode==3||repelling()||transforming())return;
        lowerPosture();
        holdPosition();faceBoundary(anchor);
        entityData.set(TARGET_AGE,-1);entityData.set(INVESTIGATING,false);
        attackPose=0;entityData.set(ATTACK_POSE,0);
        attention.clear();lightMode(3);
        // Terminal presentation owns the body; liquid motion and further decisions cannot interrupt it.
        setNoAi(true);setInvulnerable(true);setNoGravity(true);
        setDeltaMovement(Vec3.ZERO);clearFire();
        System.out.println("[WTY PURSUER] CORNERED -> ROAR -> EXIT");
    }
    private void tickCorneredExit(ServerLevel server){
        holdPosition();setDeltaMovement(Vec3.ZERO);clearFire();
        if(++modeAge>=(v9Preview()?V9_CORNERED_ROAR_TICKS:CORNERED_ROAR_TICKS)){
            server.sendParticles(ParticleTypes.SMOKE,getX(),getY()+1,getZ(),20,0.55,0.75,0.55,0.025);
            discard();
        }
    }
    private boolean failedEscape(Vec3 anchor){
        int own=bodyLight(position());
        if(own<=tolerance()){failedLightEscapes=0;return false;}
        if(!PursuerLightRules.cornered(false,own,tolerance(),++failedLightEscapes))return false;
        beginCorneredExit(anchor);return true;
    }
    private boolean relocateEdge(Vec3 anchor){
        holdPosition();lightMode(1);
        lastBoundaryPosition=position();stalledTicks=0;
        if(chooseBoundaryPoint(anchor,false))return true;
        if(failedEscape(anchor))return false;
        settleAtEdge(anchor);edgeRetry=20;
        return false;
    }
    private void faceBoundary(Vec3 point){
        Vec3 delta=point.subtract(position());
        if(delta.horizontalDistanceSqr()<0.0001)return;
        float yaw=(float)Math.toDegrees(Math.atan2(-delta.x,delta.z));
        setYRot(yaw);setYBodyRot(yaw);setYHeadRot(yaw);
    }
    private net.minecraft.world.InteractionHand findHeldTorch(ServerPlayer player){
        if(player==null||!visiblePlayer(player)||distanceToSqr(player)>PursuerHuntRules.ROAR_RANGE*PursuerHuntRules.ROAR_RANGE)return null;
        for(var hand:net.minecraft.world.InteractionHand.values()){
            var stack=player.getItemInHand(hand);
            if(wasthatyou.fragilelight.TorchMoisture.torch(stack)&&wasthatyou.fragilelight.TorchMoisture.light(stack)>0&&!player.isUnderWater())return hand;
        }
        return null;
    }
    private void affectHeldTorch(){
        var p=resolve(roarPlayer);
        if(p==null||roarHand==null||!visiblePlayer(p)||distanceToSqr(p)>PursuerHuntRules.ROAR_RANGE*PursuerHuntRules.ROAR_RANGE)return;
        var stack=p.getItemInHand(roarHand);
        if(!wasthatyou.fragilelight.TorchMoisture.torch(stack)||wasthatyou.fragilelight.TorchMoisture.light(stack)==0)return;
        p.setItemInHand(roarHand,wasthatyou.fragilelight.TorchMoisture.extinguish(stack));
        p.getInventory().setChanged();
        var level=(ServerLevel)level();
        var eye=p.getEyePosition();
        level.sendParticles(net.minecraft.core.particles.ParticleTypes.SMOKE,eye.x,eye.y-0.45,eye.z,8,0.20,0.15,0.20,0.02);
        System.out.println("[WTY PURSUER] roar extinguished held torch");
    }
    private BlockPos findRoarTorch(Vec3 anchor){
        var level=(ServerLevel)level();
        BlockPos center=BlockPos.containing(anchor),best=null;
        double nearest=Double.MAX_VALUE;
        for(int x=-3;x<=3;x++)for(int y=-2;y<=2;y++)for(int z=-3;z<=3;z++){
            var q=center.offset(x,y,z);
            if(!level.hasChunkAt(q)||!wasthatyou.fragilelight.TorchWeather.canExtinguish(level,q))continue;
            Vec3 point=Vec3.atCenterOf(q);
            double d=distanceToSqr(point);
            if(d>PursuerHuntRules.ROAR_RANGE*PursuerHuntRules.ROAR_RANGE||d>=nearest)continue;
            if(level.clip(new net.minecraft.world.level.ClipContext(getEyePosition(),point,
                    net.minecraft.world.level.ClipContext.Block.COLLIDER,net.minecraft.world.level.ClipContext.Fluid.NONE,this)).getType()
                    !=net.minecraft.world.phys.HitResult.Type.MISS)continue;
            nearest=d;best=q.immutable();
        }
        return best;
    }
    /** The light boundary is interruptible. A safe known destination takes precedence
     * over an ongoing retreat or wait, but never over the physical LIGHT REPEL. */
    private boolean resumeFromBoundary(ServerPlayer target,Vec3 anchor){
        var evidence=targetMemory.current(tickCount);
        int safe=tolerance(),own=bodyLight(position());
        int destinationLight=target!=null?playerLight(target):lightAt(anchor);
        if(evidence==null||own>safe||acousticOnly()&&destinationLight>safe)return false;
        boolean inReach=target!=null&&(v9Preview()?swipeReach(target,false):PursuerHuntRules.attack(
                target.position().subtract(position()).horizontalDistance(),target.getY()-getY(),true));
        boolean atEvidence=target==null&&position().distanceTo(anchor)<=1.1;
        routeLightBlocked=false;
        if(inReach&&!PursuerLightRules.canAttack(own,destinationLight,safe))inReach=false;
        Path path=inReach||atEvidence?null:huntRoute(anchor);
        if(!inReach&&!atEvidence&&path==null)return false;
        if(path!=null&&!getNavigation().moveTo(path,PursuerHuntRules.RUN_SPEED))return false;
        if(path==null)holdPosition();
        else {setDeltaMovement(0,getDeltaMovement().y,0);setRunIntent(true);}
        clearBoundary();
        attention.resumePursuit();
        entityData.set(TARGET_AGE,-1);
        entityData.set(INVESTIGATING,target==null);
        repath=path==null?0:PursuerHuntRules.REPATH_TICKS;
        routeFailures=0;
        System.out.println("[WTY PURSUER] LIGHT BOUNDARY -> "+(target==null?"INVESTIGATE":"PURSUE")+" own="+own+" target="+destinationLight);
        return true;
    }
    private void boundary(Vec3 anchor){
        lowerPosture();
        var target=senseTarget();
        boolean sees=target!=null;
        if(sees){rememberSight(target);anchor=heard;}
        else {
            var evidence=targetMemory.current(tickCount);
            if(evidence!=null)anchor=evidence.position();
            else if(boundaryAnchor!=null)anchor=boundaryAnchor;
        }
        boundaryAnchor=anchor;
        entityData.set(VISUAL_CONFIRMED,sees);updateEyes(sees);
        // Evaluate release BEFORE any retreat/wait branch can return. No arbitrary delay.
        if(lightMode!=0&&resumeFromBoundary(target,anchor))return;
        if(lightMode==0){
            holdPosition();entityData.set(TARGET_AGE,-1);
            attackPose=0;entityData.set(ATTACK_POSE,0);entityData.set(INVESTIGATING,false);
            // Enter the moving edge policy, not a random abandonment.
            relocateEdge(anchor);
            return;
        }
        modeAge++;boundaryAge++;
        if(lightMode==1||lightMode==4){
            if(lastBoundaryPosition!=null&&position().distanceToSqr(lastBoundaryPosition)<0.0004)stalledTicks++;
            else stalledTicks=0;
            lastBoundaryPosition=position();
            if(getNavigation().isDone()||lightBlockedMovement||stalledTicks>=12||modeAge>=100||!darkPath(getNavigation().getPath(),2)){
                holdPosition();
                if(lightMode==4){
                    if(bodyLight(position())>tolerance())beginCorneredExit(anchor);else abandon();
                    return;
                }
                if(failedEscape(anchor))return;
                // Light may have moved while running. Settle, then reassess after a short cooldown.
                settleAtEdge(anchor);
                edgeRetry=10;
            }else setRunIntent(true);
            return;
        }
        holdPosition();faceBoundary(anchor);
        int localLight=bodyLight(position());
        if(localLight<=tolerance())failedLightEscapes=0;
        if(edgeRetry>0)edgeRetry--;
        // React only to new illumination, never periodically orbit a stationary source.
        if(settledLight<0)settledLight=localLight;
        if(localLight<settledLight)settledLight=localLight;
        if(edgeRetry==0&&PursuerLightRules.edgeInvaded(settledLight,localLight,tolerance())){
            if(!relocateEdge(anchor)&&lightMode!=3&&localLight>tolerance()){
                // One bounded retry; a second failure while overexposed ends the manifestation.
                settledLight=localLight;edgeRetry=20;
            }
            return;
        }
        if(!sees&&!targetMemory.active(tickCount)&&boundaryAge>=PursuerAdaptation.boundaryTicks()){
            lightMode(4);lastBoundaryPosition=position();stalledTicks=0;
            if(!chooseBoundaryPoint(anchor,true)){
                if(bodyLight(position())>tolerance())beginCorneredExit(anchor);else abandon();
            }
        }
    }
    private boolean navigate(Vec3 destination,double speed){
        routeLightBlocked=false;
        if(--repath>0&&roamGoal==null&&!getNavigation().isDone()){
            if(darkPath(getNavigation().getPath(),2))return true;
            routeLightBlocked=true;holdPosition();return false;
        }
        if(tickCount<nextHuntRoute)return false;
        repath=PursuerHuntRules.REPATH_TICKS;
        var path=huntRoute(destination);
        if(path==null)nextHuntRoute=tickCount+8;
        if(path==null||!getNavigation().moveTo(path,speed)){holdPosition();return false;}
        roamGoal=null;routeFailures=0;return true;
    }
    private void pursueOrWait(Vec3 destination){
        if(tickCount<nextHuntRoute){roam(destination);return;}
        if(navigate(destination,PursuerHuntRules.RUN_SPEED)){setRunIntent(true);return;}
        if(routeLightBlocked&&acousticOnly()){boundary(destination);return;}
        // On a blocked approach, walk around the last evidence instead of staring at a wall.
        // The hunt is retried on its existing short cooldown.
        nextHuntRoute=Math.max(nextHuntRoute,tickCount+8);
        repath=0;entityData.set(INVESTIGATING,true);
        roam(destination);
    }
    private void checkAdaptation(int light){
        boolean moved=previousLightPosition!=null&&previousLightPosition.distanceToSqr(position())>0.0025;
        if(previousBodyLight>=0&&PursuerLightRules.adaptedTorchCrossing(previousBodyLight,light,tolerance(),moved,true)){
            var server=(ServerLevel)level();
            var feet=blockPosition();var chest=BlockPos.containing(getX(),getY()+1,getZ());
            if(wasthatyou.darkness.LightPlacement.torchReaches(server,feet,chest,light)){
                for(ServerPlayer witness:server.players()){
                    if(!eligibleTarget(witness)||witness.distanceToSqr(this)>24*24||!witness.hasLineOfSight(this))continue;
                    Vec3 dir=position().add(0,1.2,0).subtract(witness.getEyePosition());
                    if(dir.normalize().dot(witness.getLookAngle())>=0.65)
                        wasthatyou.darkness.DarknessMilestones.award(witness,"adaptation");
                }
            }
        }
        previousBodyLight=light;previousLightPosition=position();
    }
    @Override public void tick(){
        boolean server=!level().isClientSide;
        if(comparisonPreview()){
            if(server&&!ManifestationController.ownsComparison(this)){discard();return;}
            if(server){setDeltaMovement(Vec3.ZERO);setYRot(lockedBodyYaw);setYBodyRot(lockedBodyYaw);setYHeadRot(lockedBodyYaw);}
            super.tick();
            if(server){setDeltaMovement(Vec3.ZERO);setYRot(lockedBodyYaw);setYBodyRot(lockedBodyYaw);setYHeadRot(lockedBodyYaw);clearFire();}
            return;
        }
        if(server&&!transforming()&&!repelling()){
            if(lightMode==2||lightMode==3||uprightStage()>0||silenceIntro())holdPosition();
            else if(targeting())lockBody();
            else if(attackPose>0){lockBody();holdPosition();}
            else if(!getNavigation().isDone()&&!darkPath(getNavigation().getPath(),2))getNavigation().stop();
        }
        if(server){lightBlockedMovement=false;setSprinting(false);if(lightMode==3)setDeltaMovement(Vec3.ZERO);}
        Vec3 before=position();
        super.tick();
        if(!server)return;
        double horizontalMotion=position().subtract(before).horizontalDistance();
        entityData.set(LOCOMOTION,horizontalMotion>0.008&&!targeting()&&!repelling()&&!transforming()?(runIntent?2:1):0);
        if(visualReactionCooldown>0)visualReactionCooldown--;
        if(!ManifestationController.owns(this)){discard();return;}
        if(transforming()){
            setDeltaMovement(Vec3.ZERO);getNavigation().stop();
            int age=morphAge()+1;
            if(age>=MORPH_PREVIEW_END){discard();return;}
            entityData.set(MORPH_AGE,age);return;
        }
        if(silenceIntro()){
            lockBody();holdPosition();updateEyes(false);
            entityData.set(SILENCE_INTRO,entityData.get(SILENCE_INTRO)-1);return;
        }
        if(repelling()){tickRepulsion((ServerLevel)level());return;}
        if(lightMode==3){tickCorneredExit((ServerLevel)level());return;}
        ensureBounds();
        if(!inside(position())){discard();return;}
        int safe=tolerance();
        int ownLight=bodyLight(position());
        // Actual lava immersion is a trapped-body exit, not the scripted LIGHT REPEL.
        if(PursuerLightRules.cornered(isInLava()||level().getFluidState(blockPosition()).is(net.minecraft.tags.FluidTags.LAVA),ownLight,safe,0)){
            beginCorneredExit(boundaryAnchor!=null?boundaryAnchor:heard!=null?heard:position());
            return;
        }
        if(nightPatrol()){tickNightPatrol();return;}
        repelLightTicks=PursuerLightRules.directlyRepelled(ownLight,PursuerAdaptation.repelThreshold())?repelLightTicks+1:0;
        if(repelLightTicks>=3){
            wasthatyou.darkness.LightPlacement.awardPhysicalRepel((ServerLevel)level(),blockPosition(),BlockPos.containing(getX(),getY()+1,getZ()),PursuerAdaptation.repelThreshold());
            beginRepulsion(null,true);return;
        }
        checkAdaptation(ownLight);
        entityData.set(V9_STALKING,v9Preview()&&!acousticOnly()&&!runIntent&&!visualConfirmed()&&ownLight==0&&!level().canSeeSky(blockPosition()));
        // Existing event-based hearing remains authoritative for actions. Supplement footsteps
        // in normal roaming only; the special acoustic encounter keeps its original rules.
        if(!acousticOnly()&&tickCount>=ignoreUntil&&tickCount%PursuerHuntRules.HEARING_SAMPLE_TICKS==0){
            var step=sensors.walkingSound(this::eligibleMemoryTarget);
            if(step!=null)hear(step.position(),step.player());
        }
        safe=tolerance();
        if(lightMode!=0||ownLight>safe){boundary(boundaryAnchor!=null?boundaryAnchor:heard==null?position():heard);return;}
        if(lightBlockedMovement){getNavigation().stop();setRunIntent(false);repath=0;}
        if(attackDelay>0)attackDelay--;
        if(attackPose>0){
            attackPose--;entityData.set(ATTACK_POSE,attackPose);
            holdPosition();
            lockBody();
            if(v9Preview()&&attackPose==V9_SWIPE_TICKS-V9_SWIPE_IMPACT_TICK&&(pendingAttack!=null||acousticOnly()))resolveStrike();
            if(acousticOnly()){selectAcousticNoise();entityData.set(VISUAL_CONFIRMED,false);updateEyes(false);return;}
            var seen=senseTarget();
            boolean stillVisible=seen!=null;
            if(stillVisible)rememberSight(seen);
            entityData.set(VISUAL_CONFIRMED,stillVisible);updateEyes(stillVisible);
            return;
        }
        updateRoamMotion();
        if(acousticOnly()){tickAcousticHunt();return;}
        boolean wasTargeting=targeting();
        // Only a previously heard player can be visually confirmed; never scan through walls.
        if(BlackoutEvents.acousticAt((ServerLevel)level(),blockPosition())&&!acousticOnly())acousticOnly(true);
        ServerPlayer candidate=tickCount>=ignoreUntil?senseTarget():null;
        boolean confirmed=candidate!=null;
        boolean newlyConfirmed=confirmed&&eyeGrace==0&&visualReactionCooldown==0&&!targeting()&&attention.phase()==PursuerAttention.Phase.PATROL;
        entityData.set(VISUAL_CONFIRMED,confirmed);updateEyes(confirmed);
        if(confirmed){
            rememberSight(candidate);
            if(tickCount%20==0)PresenceMemory.get((ServerLevel)level()).observe(this,candidate,PresenceRules.mayLearn(PursuerAdaptation.day((ServerLevel)level())));
            if(newlyConfirmed){
                attention.confirmVisualNormal();faceBoundary(candidate.position());lockedBodyYaw=yBodyRot;
                lockBody();entityData.set(TARGET_AGE,0);visualReactionCooldown=45;
                updateHeadDirection();return;
            }
            if(attention.phase()==PursuerAttention.Phase.PATROL)attention.resumePursuit();else attention.hearNormal();
        }else focusedPlayer=null;
        attention.tick();
        if(!confirmed&&targetMemory.active(tickCount)&&attention.phase()==PursuerAttention.Phase.PATROL)
            attention.resumePursuit();
        if(attention.phase()==PursuerAttention.Phase.TARGET){
            lockBody();entityData.set(TARGET_AGE,attention.targetAge());updateHeadDirection();return;
        }
        if(wasTargeting){entityData.set(TARGET_AGE,-1);setNoAi(false);repath=0;}
        if(!targetMemory.active(tickCount)){
            if(everEngaged||heard!=null){
                // Expired evidence ends the hunt, not the manifestation.
                clearHuntEvidence();focusedPlayer=null;everEngaged=false;
            }
            clearBoundary();entityData.set(INVESTIGATING,false);
            // Ordinary idle time is no longer a despawn condition. The existing
            // owner/region retention, light exits and special events still apply.
            if(idlePosture())return;
            patrol();return;
        }
        var evidence=targetMemory.current(tickCount);
        heard=evidence.position();heardPlayer=evidence.player();
        if(heard==null){patrol();return;}

        ServerPlayer target=candidate;
        boolean visible=confirmed;
        if(visible){
            rememberSight(target);safe=tolerance();
            attention.hear(PursuerAttention.MIN_REACTION);
            double distance=distanceTo(target);
            int targetLight=playerLight(target);
            getLookControl().setLookAt(target,30,30);
            if(targetLight>safe&&acousticOnly()){boundary(heard);return;}
            double horizontal=target.position().subtract(position()).horizontalDistance();
            boolean inReach=v9Preview()?swipeReach(target,false):PursuerHuntRules.attack(horizontal,target.getY()-getY(),true);
            if(inReach&&PursuerLightRules.canAttack(ownLight,targetLight,safe)){
                clearBoundary();getNavigation().stop();setRunIntent(false);
                if(attackDelay==0&&PursuerLightRules.canAttack(ownLight,targetLight,safe)){
                    startStrike(target);
                }
            }else{
                pursueOrWait(heard);
            }
            return;
        }
        // Lost visual contact: investigate the last actual sample, not the live position through a wall.
        double distance=position().distanceTo(heard);
        getLookControl().setLookAt(heard.x,heard.y,heard.z,25,25);
        if(bodyLight(heard)>safe&&acousticOnly()){boundary(heard);return;}
        if(!acousticOnly()&&(distance<=1.1||searchAnchor!=null)){
            searchAroundEvidence(heard);
        }else if(distance>1.1){
            pursueOrWait(heard);
        }else{
            searchAroundEvidence(heard);
        }
    }
}
