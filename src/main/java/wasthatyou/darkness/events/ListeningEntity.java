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
    private static final RawAnimation V9_SILENT_IDLE=RawAnimation.begin().thenLoop("animation.pursuer.silent_idle");
    private static final RawAnimation V9_SILENT_WALK=RawAnimation.begin().thenLoop("animation.pursuer.silent_walk");
    private static final RawAnimation V9_SILENT_RUN=RawAnimation.begin().thenLoop("animation.pursuer.silent_run");
    private static final RawAnimation V9_SILENT_INVESTIGATE=RawAnimation.begin().thenPlayAndHold("animation.pursuer.silent_investigate");
    private enum AdvancedAttack {
        NONE("",0,0,0), BITE("attack_bite",25,12,0), POUNCE("attack_pounce",29,19,0),
        BREAKER("attack_shield_breaker",36,18,0), COMBO("attack_shield_combo",58,18,41),
        LEFT("run_swipe_left",18,13,0), RIGHT("run_swipe_right",18,13,0),
        LUNGE("run_lunge",18,16,0), GAP("escape_jump",37,0,0),
        HOOK("tower_hook",44,16,26), GRAB("tower_grab",72,26,0), BOOST("run_lunge",18,0,0);
        final RawAnimation clip;
        final int duration,impact,second;
        AdvancedAttack(String name,int duration,int impact,int second){
            this.clip=name.isEmpty()?null:RawAnimation.begin().thenPlayAndHold("animation.pursuer."+name);
            this.duration=duration;this.impact=impact;this.second=second;
        }
        boolean tower(){return this==HOOK||this==GRAB;}
        boolean runningSwipe(){return this==LEFT||this==RIGHT;}
        boolean traversal(){return this==GAP||this==BOOST;}
        boolean mobile(){return runningSwipe()||traversal()||this==LUNGE||this==POUNCE;}
    }
    private static final AdvancedAttack[] ADVANCED_VALUES=AdvancedAttack.values();
    private static final EntityDataAccessor<Integer> ADVANCED_ATTACK=SynchedEntityData.defineId(ListeningEntity.class,EntityDataSerializers.INT);
    private AdvancedAttack advancedAttack(){int id=entityData.get(ADVANCED_ATTACK);return id>=0&&id<ADVANCED_VALUES.length?ADVANCED_VALUES[id]:AdvancedAttack.NONE;}
    private int advancedSequence,nextAdvanceProbe,nextGapProbe,nextBoostProbe;
    // A flat-ground burst supplements galloping; it is not a replacement for locomotion.
    private static final int BURST_RUN_TICKS=30,BURST_RECOVERY_TICKS=100;
    private int groundedRunTicks;
    private Vec3 leapFrom,leapTo;
    private int leapFlight,leapAge;
    private double leapHeight;
    private boolean authoredMotion;
    // 1.6 s authored clip, impact during the forward swipe at 0.65 s.
    private static final int V9_SWIPE_TICKS=PursuerHuntRules.SWIPE_TICKS;
    private static final RawAnimation V9_STALK=RawAnimation.begin().thenLoop("animation.pursuer.true_darkness_stalk");
    private static final RawAnimation V9_REPEL_DARK=RawAnimation.begin().thenPlayAndHold("animation.pursuer.light_repel_true_darkness");
    private static final RawAnimation V9_STAND_UP=RawAnimation.begin().thenPlayAndHold("animation.pursuer.stand_up");
    private static final RawAnimation V9_STAND_IDLE=RawAnimation.begin().thenLoop("animation.pursuer.stand_idle");
    private static final RawAnimation V9_STAND_DOWN=RawAnimation.begin().thenPlayAndHold("animation.pursuer.stand_down");
    private static final RawAnimation V9_MORPH=RawAnimation.begin().thenPlayAndHold("animation.pursuer.teaser_transform");
    public static final int MORPH_END=104, MORPH_PREVIEW_END=304;
    public static final int TEASER_MORPH_END=170, TEASER_PREVIEW_END=370;
    @Override public AnimatableInstanceCache getAnimatableInstanceCache(){return geoCache;}
    @Override public void registerControllers(AnimatableManager.ControllerRegistrar controllers){
        controllers.add(new AnimationController<ListeningEntity>(this,"presence",3,state->{
            state.getController().transitionLength(transforming()||repelling()||v9Preview()&&attackPoseTicks()>0?0:3);
            if(comparisonPreview())return state.setAndContinue(IDLE);
            if(transforming())return state.setAndContinue(v9Preview()?V9_MORPH:MORPH);
            if(repelling())return state.setAndContinue(v9DarkRepel()?V9_REPEL_DARK:REPEL);
            if(entityData.get(LIGHT_BEHAVIOR)==5)return state.setAndContinue(DISCOVERY);
            if(crawling())return state.setAndContinue(CRAWL);
            if(entityData.get(LIGHT_BEHAVIOR)==6)return state.setAndContinue(entityData.get(LOCOMOTION)>0?WALK:IDLE);
            if(lightRoaring()||silenceIntro())return state.setAndContinue(ROAR);
            if(lightFleeing()&&entityData.get(LOCOMOTION)>0)return state.setAndContinue(RUN);
            if(entityData.get(LIGHT_BEHAVIOR)>0)return state.setAndContinue(IDLE);
            if(v9Preview()&&uprightStage()>0)return state.setAndContinue(uprightStage()==1?V9_STAND_UP:uprightStage()==2?V9_STAND_IDLE:V9_STAND_DOWN);
            if(entityData.get(ATTACK_POSE)>0){
                var style=advancedAttack();
                return state.setAndContinue(v9Preview()&&style!=AdvancedAttack.NONE?style.clip:v9Preview()?V9_SWIPE:ATTACK);
            }
            if(v9Preview()&&acousticOnly()){
                int silentMotion=entityData.get(LOCOMOTION);
                if(silentMotion>0)return state.setAndContinue(silentMotion==2?V9_SILENT_RUN:V9_SILENT_WALK);
                return state.setAndContinue(investigating()?V9_SILENT_INVESTIGATE:V9_SILENT_IDLE);
            }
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
        if(uprightStage()!=0&&(!onGround()||!level().noCollision(this,getBoundingBox()))){
            lowerPosture();return false;
        }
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
        if(entityData!=null&&v9Preview()&&crawling())return net.minecraft.world.entity.EntityDimensions.scalable(1.6f,1.85f).withEyeHeight(1.25f);
        if(entityData!=null&&v9Preview())
            return net.minecraft.world.entity.EntityDimensions.scalable(1.6f,uprightStage()==0?3.5f:4.35f).withEyeHeight(uprightStage()==0?2.85f:3.65f);
        return super.getDefaultDimensions(pose);
    }
    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> key){
        super.onSyncedDataUpdated(key);
        if(key.equals(V9_PREVIEW)||key.equals(UPRIGHT_STAGE)||key.equals(CRAWLING))refreshDimensions();
    }
    private static final EntityDataAccessor<Boolean> INVESTIGATING=SynchedEntityData.defineId(ListeningEntity.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> REPEL_AGE=SynchedEntityData.defineId(ListeningEntity.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> TARGET_AGE=SynchedEntityData.defineId(ListeningEntity.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> TARGET_PITCH=SynchedEntityData.defineId(ListeningEntity.class,EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> TARGET_YAW=SynchedEntityData.defineId(ListeningEntity.class,EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Boolean> LOCAL_REPEL_SOUND=SynchedEntityData.defineId(ListeningEntity.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> MORPH_AGE=SynchedEntityData.defineId(ListeningEntity.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<Optional<UUID>> MORPH_PLAYER=SynchedEntityData.defineId(ListeningEntity.class,EntityDataSerializers.OPTIONAL_UUID);
    private static final EntityDataAccessor<Boolean> ACOUSTIC_ONLY=SynchedEntityData.defineId(ListeningEntity.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> SILENCE_INTRO=SynchedEntityData.defineId(ListeningEntity.class,EntityDataSerializers.INT);
    public boolean silenceIntro(){return entityData.get(SILENCE_INTRO)>0;}
    // Only the freshly spawned event owner receives the acoustic noise stream.
    void beginSilenceIntro(){
        entityData.set(ACOUSTIC_ONLY,true);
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
    private Vec3 searchAnchor;
    private int nextHuntRoute;
    private void resetSearch(){searchAnchor=null;}
    private float lockedBodyYaw;
    private UUID repulsionOwner,heardPlayer,focusedPlayer,pendingAttack;
    private Vec3 heard;
    private int attackDelay,repath,visualReactionCooldown,repelLightTicks,attackPose;
    private BlackoutRegion bounds;
    private boolean temporary,natural;
    private UUID nightOwner;
    private double nightOrbitAngle;
    private int nightOrbitStep,nextObservation,observeUntil;
    private Vec3 observationPoint;
    private Vec3 failedWaypoint;
    private int avoidUntil;
    boolean observing(){return observationPoint!=null&&tickCount<observeUntil;}
    boolean observeNight(ServerPlayer owner){
        if(!nightPatrol()||!owner.getUUID().equals(nightOwner)||owner.level()!=level())return false;
        double distance=position().subtract(owner.position()).horizontalDistance();
        if(!NocturnalPresenceRules.canObserve(distance,hasLineOfSight(owner),nextObservation-tickCount))return false;
        observationPoint=owner.getEyePosition();
        observeUntil=tickCount+30+random.nextInt(31);
        nextObservation=observeUntil+100+random.nextInt(81);
        roamGoal=null;
        holdPosition();
        return true;
    }
    boolean nightPatrol(){return nightOwner!=null;}
    void beginNightPatrol(ServerPlayer owner){
        nightOwner=owner.getUUID();
        nextObservation=tickCount+60;
        nightOrbitAngle=Math.atan2(getZ()-owner.getZ(),getX()-owner.getX());
        entityData.set(V9_STALKING,true);
        entityData.set(EYE_LEVEL,0);
    }
    private int boundaryAge,ignoreUntil,eyeGrace,lightMode,modeAge;
    private boolean runIntent;
    private int routeFailures,stalledTicks,settledLight,edgeRetry,failedLightEscapes;
    private static final int CORNERED_ROAR_TICKS=64; // original authored duration plus transition
    private static final int V9_CORNERED_ROAR_TICKS=75; // V9.7: 3.6 seconds (72 ticks) plus transition
    private Vec3 lastBoundaryPosition;
    private Vec3 boundaryAnchor,lastBoundaryGoal;
    private int nextBoundaryRoute;
    private UUID discoveryWitness;
    private int discoveryAge, discoveryRetry;
    private Vec3 discoveryGoal;
    private int discoveryApproachAge;
    private Vec3 discoveryStart, discoveryLast;
    private int discoveryStall;
    private static final int DISCOVERY_TICKS=168;
    private static final EntityDataAccessor<Boolean> CRAWLING=SynchedEntityData.defineId(ListeningEntity.class,EntityDataSerializers.BOOLEAN);
    private static final RawAnimation CRAWL=RawAnimation.begin().thenLoop("animation.pursuer.crawl_2x2");
    private static final RawAnimation DISCOVERY=RawAnimation.begin().thenPlayAndHold("animation.pursuer.testing_light");
    void markNatural(){natural=true;}
    private int tolerance(){
        var world=(ServerLevel)level();
        return lightMode==6||lightMode==5?3:PursuerAdaptation.tolerance(world);
    }
    void markTemporary(){temporary=true;}
    public ListeningEntity(EntityType<? extends ListeningEntity> type,Level level){super(type,level);if(!level.isClientSide)v9Preview(true);}
    public static AttributeSupplier.Builder attributes(){
        return PathfinderMob.createMobAttributes().add(Attributes.MAX_HEALTH,40).add(Attributes.MOVEMENT_SPEED,0.26)
            .add(Attributes.ATTACK_DAMAGE,4).add(Attributes.FOLLOW_RANGE,PursuerHuntRules.ACTION_HEARING).add(Attributes.KNOCKBACK_RESISTANCE,1.0).add(Attributes.STEP_HEIGHT,0.6);
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder builder){super.defineSynchedData(builder);builder.define(COMPARISON_PREVIEW,false);builder.define(V9_PREVIEW,false);builder.define(UPRIGHT_STAGE,0);builder.define(V9_STALKING,false);builder.define(V9_DARK_REPEL,false);builder.define(INVESTIGATING,false);builder.define(REPEL_AGE,-1);builder.define(TARGET_AGE,-1);builder.define(TARGET_YAW,0f);builder.define(TARGET_PITCH,0f);builder.define(HEAD_TRACK,false);builder.define(LOCAL_REPEL_SOUND,false);builder.define(MORPH_AGE,-1);builder.define(MORPH_PLAYER,Optional.empty());builder.define(ACOUSTIC_ONLY,false);builder.define(SILENCE_INTRO,0);builder.define(VISUAL_CONFIRMED,false);builder.define(LOCOMOTION,0);builder.define(ATTACK_POSE,0);builder.define(ADVANCED_ATTACK,0);builder.define(LIGHT_BEHAVIOR,0);builder.define(EYE_LEVEL,0);builder.define(CRAWLING,false);}
    public boolean acousticOnly(){return entityData.get(ACOUSTIC_ONLY);}
    public boolean restingPose(){
        return entityData.get(LOCOMOTION)==0&&entityData.get(LIGHT_BEHAVIOR)==0
            &&uprightStage()==0&&!silenceIntro()&&!targeting()&&!visualConfirmed();
    }
    public boolean visualConfirmed(){return entityData.get(VISUAL_CONFIRMED);}
    public float eyeIntensity(float partialTick){
        return acousticOnly()||repelling()||transforming()?0:entityData.get(EYE_LEVEL)/20f;
    }
    public boolean runningAnimation(){return entityData.get(LOCOMOTION)==2;}
    private void setRunIntent(boolean value){runIntent=value;setSprinting(false);}
    public boolean testingLight(){return entityData.get(LIGHT_BEHAVIOR)==5;}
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
    private static final EntityDataAccessor<Boolean> HEAD_TRACK=SynchedEntityData.defineId(ListeningEntity.class,EntityDataSerializers.BOOLEAN);
    public boolean headTracking(){return entityData.get(HEAD_TRACK);}
    public int hearingMultiplier(){return uprightStage()==1||uprightStage()==2?3:1;}
    public float targetPitch(){return entityData.get(TARGET_PITCH);}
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
        cancelStrike();entityData.set(LOCOMOTION,0);
    }
    @Override public void addAdditionalSaveData(net.minecraft.nbt.CompoundTag tag){
        super.addAdditionalSaveData(tag);
        if(leapFrom!=null)tag.putBoolean("NoGravity",false);
    }
    @Override public boolean shouldBeSaved(){return !temporary&&!repelling()&&!transforming()&&!lightRoaring()&&lightMode!=5&&super.shouldBeSaved();}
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
    private void aimHeadAt(Vec3 point){
        entityData.set(HEAD_TRACK,true);
        Vec3 delta=point.subtract(getEyePosition());
        float yaw=(float)Math.toDegrees(Math.atan2(-delta.x,delta.z));
        entityData.set(TARGET_YAW,Mth.clamp(Mth.wrapDegrees(yaw-yBodyRot),-100f,100f));
        entityData.set(TARGET_PITCH,Mth.clamp((float)-Math.toDegrees(Math.atan2(delta.y,delta.horizontalDistance())),-65f,65f));
    }
    private void updateHeadDirection(){
        if(acousticOnly()||repelling()||transforming()||lightMode!=0||nightPatrol()){
            entityData.set(HEAD_TRACK,false);return;
        }
        var evidence=targetMemory.current(tickCount);
        var player=resolve(focusedPlayer);
        if(player!=null&&visiblePlayer(player)){aimHeadAt(player.getEyePosition());return;}
        if(evidence!=null){aimHeadAt(evidence.position().add(0,evidence.player()!=null?1.4:0.5,0));return;}
        entityData.set(HEAD_TRACK,false);
    }
    private boolean audibleTerritory(Vec3 source){
        if(inside(source))return true;
        return hearingMultiplier()>1&&position().distanceTo(source)<=PursuerHuntRules.ACTION_HEARING*hearingMultiplier();
    }
    boolean canHearVoice(ServerPlayer player){
        ensureBounds();
        return !nightPatrol()&&!acousticOnly()&&!repelling()&&!transforming()&&!lightRoaring()&&tickCount>=ignoreUntil
            &&eligibleHearingTarget(player)&&PursuerPerception.canHear(true,true,position().distanceTo(player.position()),PursuerHuntRules.ACTION_HEARING*hearingMultiplier());
    }
    private double acousticPriority;
    private int acousticSampleTick=-10000,strikeSampleTick=-10000,nextNoiseCheck;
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
            if(previous!=null&&sample.tick()<previous.tick())continue;
            boolean checkRoute=!same||previous.position().distanceToSqr(sample.point())>0.01
                ||tickCount>=nextNoiseCheck;
            if(checkRoute&&!reachableNoise(sample.point())){
                if(unreachableSounds.size()>=48)unreachableSounds.clear();
                unreachableSounds.put(entry.getKey(),tickCount+30);continue;
            }
            if(checkRoute)nextNoiseCheck=tickCount+20;
            if(!same){targetMemory.clear();repath=0;nextHuntRoute=0;}
            if(!targetMemory.observe(sample.id(),sample.point(),sample.tick(),PursuerTargetMemory.Sense.SOUND))continue;
            acousticPriority=sample.priority();acousticSampleTick=sample.tick();
            heard=sample.point();heardPlayer=sample.id();everEngaged=true;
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
        double yaw=Math.toRadians(lockedBodyYaw);
        double dot=facing?new Vec3(-Math.sin(yaw),0,Math.cos(yaw)).dot(new Vec3(delta.x,0,delta.z).normalize()):1;
        return PursuerHuntRules.swipe(delta.horizontalDistanceSqr(),box.minY-getY(),box.maxY-getY(),dot)
            &&clearStrikeRay(point);
    }
    private void cancelStrike(){
        leapRoamGoal=null;clearTowerGrip();endAuthoredLeap();entityData.set(ADVANCED_ATTACK,0);
        pendingAttack=null;strikeSoundPosition=null;
        attackPose=0;entityData.set(ATTACK_POSE,0);
    }
    private void clearHuntEvidence(){
        targetMemory.clear();attention.clear();heard=null;heardPlayer=null;resetSearch();
        entityData.set(INVESTIGATING,false);
        entityData.set(TARGET_AGE,-1);acousticPriority=0;repath=0;nextHuntRoute=0;
        acousticSearchSince=-1;roamIndex=0;roamGoal=null;roamRetry=0;routeFailures=0;
        getNavigation().stop();setRunIntent(false);
    }
    private boolean supportedAcousticStrike(LivingEntity source,Vec3 sample,int sampleAge){
        // A remembered block is an investigation goal, not a combat target.
        // The heard entity must still occupy the sampled area and be physically reachable.
        return eligibleAcoustic(source)&&sample!=null&&DeadSilenceHearing.freshForStrike(sampleAge)
            &&source.getBoundingBox().inflate(0.9).contains(sample.add(0,0.5,0))
            &&(v9Preview()||getBoundingBox().inflate(0.22).intersects(source.getBoundingBox()))
            &&swipeReach(source,false)
            &&PursuerLightRules.canAttack(bodyLight(position()),bodyLight(source.position()),tolerance());
    }
    private boolean roam(Vec3 anchor){
        setRunIntent(false);
        if(!getNavigation().isDone()&&roamGoal!=null&&roamStall<8&&darkPath(getNavigation().getPath(),2))return true;
        getNavigation().stop();roamGoal=null;
        if(tickCount<roamRetry)return false;
        roamRetry=tickCount+20;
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
            if(path==null&&tryRouteLeap(destination,true)){roamGoal=destination;roamStall=0;return true;}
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
        Path path=getNavigation().getPath();
        if(path==null||getNavigation().isDone()){
            progressPath=null;progressOrigin=null;progressNode=-1;roamStall=0;return;
        }
        int node=path.getNextNodeIndex();
        if(progressOrigin==null||path!=progressPath||node!=progressNode||position().distanceToSqr(progressOrigin)>=0.16){
            progressPath=path;progressOrigin=position();progressNode=node;progressSince=tickCount;roamStall=0;return;
        }
        if(tickCount-progressSince<30)return;
        failedWaypoint=path.getEntityPosAtNode(this,node);
        avoidUntil=tickCount+100;
        getNavigation().stop();roamGoal=null;navigationGoal=null;repath=0;
        navigationReplanAt=tickCount+12;nextHuntRoute=tickCount+12;roamRetry=tickCount+12;
        progressOrigin=null;progressPath=null;roamStall=8;
        System.out.println("[WTY PURSUER] NAVIGATION stalled; backing off failed waypoint");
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
        // Resolve a silent emitter only for local collision, never to guide navigation.
        int age=tickCount-acousticSampleTick;
        LivingEntity source=DeadSilenceHearing.checkContact(age,attackDelay,position().distanceToSqr(sample))
            ?resolveLiving(evidence.player()):null;
        // Do not freeze to listen on every new sample: take the reaction while moving.
        if(targeting()){entityData.set(TARGET_AGE,-1);repath=0;}
        if(attention.phase()==PursuerAttention.Phase.TARGET)attention.resumePursuit();
        if(source!=null&&supportedAcousticStrike(source,sample,age)){
            if(!turnForStrike(sample))return;
            strikeSoundPosition=sample;strikeSampleTick=acousticSampleTick;
            pendingAttack=source.getUUID();
            faceBoundary(sample);lockedBodyYaw=yBodyRot;
            roamGoal=null;acousticSearchSince=-1;
            beginSwipe();
            if(!v9Preview())resolveStrike();
            return;
        }
        // During recovery or after a source vanishes, circle rather than swipe empty space.
        boolean atSound=position().subtract(sample).horizontalDistance()<=(v9Preview()?2.8:0.9)&&Math.abs(sample.y-getY())<=1.6&&clearStrikeRay(sample.add(0,0.5,0));
        if(atSound||acousticSearchSince>=0){acousticSearch(sample);return;}
        if(tickCount<nextHuntRoute)return;
        if(navigate(sample,PursuerHuntRules.RUN_SPEED)){setRunIntent(true);routeFailures=0;return;}
        // Failed routes should not leave the creature standing for the rest of the event.
        if(++routeFailures>=3||roamStall>=8){acousticSearch(sample);return;}
    }
    // Voice and operator probes always take the non-publishing path.
    void hear(Vec3 source,ServerPlayer player){
        hear(source,player,false);
    }
    void hearWorldSound(Vec3 source,ServerPlayer player){
        hear(source,player,true);
    }
    private void hear(Vec3 source,ServerPlayer player,boolean worldSound){
        if(nightPatrol())return;
        if(acousticOnly()){hearAcoustic(source,player,55);return;}
        if(comparisonPreview())return;
        if(transforming()||repelling()||!isAlive()||tickCount<ignoreUntil)return;
        ensureBounds();
        if(!audibleTerritory(source)||player!=null&&(player.isCreative()||player.isSpectator()||!player.isAlive()))return;
        if(focusedPlayer!=null&&visiblePlayer(resolve(focusedPlayer)))return;
        UUID id=player==null?null:player.getUUID();
        boolean newEvidence=!targetMemory.active(tickCount);
        if(id!=null&&!targetMemory.accepts(id,tickCount)){
            var old=targetMemory.current(tickCount);
            if(old==null||tickCount-old.tick()<20)return;
            targetMemory.clear();newEvidence=true;
        }
        if(!targetMemory.observe(id,source,tickCount,PursuerTargetMemory.Sense.SOUND))return;
        if(worldSound && player!=null && level() instanceof ServerLevel server)
            wasthatyou.awakening.fabric.MindInitializer.acceptedSound(server,source);
        if(newEvidence)System.out.println("[WTY PURSUER SENSOR] HEARD distance="+String.format(java.util.Locale.ROOT,"%.1f",position().distanceTo(source)));
        lowerPosture();
        everEngaged=true;heard=source;heardPlayer=id;resetSearch();aimHeadAt(source.add(0,player!=null?1.4:0.5,0));
        // Sound refreshes evidence without interrupting a committed light reaction or attack.
        if(lightMode!=0||attackPose>0)return;
        boolean first=attention.hearNormal();
        if(first){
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
    private boolean eligibleHearingTarget(ServerPlayer p){
        if(p==null||!p.isAlive()||p.isCreative()||p.isSpectator()||p.serverLevel()!=level()||!audibleTerritory(p.position()))return false;
        if(targetMemory.accepts(p.getUUID(),tickCount))return true;
        var old=targetMemory.current(tickCount);
        return old!=null&&tickCount-old.tick()>=20&&!visiblePlayer(resolve(focusedPlayer));
    }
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
        ServerPlayer tracked=evidence!=null&&evidence.sense()==PursuerTargetMemory.Sense.SIGHT
            ?resolve(known):resolve(focusedPlayer);
        return sensors.visualTarget(tracked,resolve(known),true,this::eligibleTarget);
    }
    private void rememberSight(ServerPlayer p){
        var old=targetMemory.current(tickCount);
        if(!targetMemory.accepts(p.getUUID(),tickCount))targetMemory.clear();
        if(!targetMemory.observe(p.getUUID(),p.position(),tickCount,PursuerTargetMemory.Sense.SIGHT))return;
        if(old==null||old.sense()!=PursuerTargetMemory.Sense.SIGHT||!p.getUUID().equals(old.player()))
            System.out.println("[WTY PURSUER SENSOR] SEEN distance="+String.format(java.util.Locale.ROOT,"%.1f",distanceTo(p)));
        lowerPosture();
        everEngaged=true;focusedPlayer=heardPlayer=p.getUUID();heard=p.position();resetSearch();
    }
    private boolean turnForStrike(Vec3 point){
        Vec3 delta=point.subtract(position());
        if(delta.horizontalDistanceSqr()<0.01)return true;
        float desired=(float)Math.toDegrees(Math.atan2(-delta.x,delta.z));
        float turn=Mth.wrapDegrees(desired-yBodyRot);
        if(Math.abs(turn)<=30)return true;
        holdPosition();
        float yaw=yBodyRot+Mth.clamp(turn,-30f,30f);
        setYRot(yaw);setYBodyRot(yaw);setYHeadRot(yaw);
        return false;
    }
    private void startStrike(LivingEntity target){
        if(v9Preview()&&!acousticOnly()&&!nightPatrol()&&target instanceof ServerPlayer p){
            AdvancedAttack style=AdvancedAttack.NONE;
            if(p.isBlocking())style=(advancedSequence&1)==0?AdvancedAttack.BREAKER:AdvancedAttack.COMBO;
            // Running swipes start before contact so their authored impact meets the target.
            else if(strikePoint(p).subtract(position()).horizontalDistance()<=1.35)style=AdvancedAttack.BITE;
            if(style!=AdvancedAttack.NONE){beginAdvanced(style,p,p.position());return;}
        }
        pendingAttack=v9Preview()?target.getUUID():null;
        strikeSoundPosition=null;
        if(!v9Preview())target.hurt(damageSources().mobAttack(this),4.0f);
        faceBoundary(target.position());lockedBodyYaw=yBodyRot;
        beginSwipe();
    }
    private void beginSwipe(){
        entityData.set(ADVANCED_ATTACK,0);
        holdPosition();
        attackPose=v9Preview()?V9_SWIPE_TICKS:16;entityData.set(ATTACK_POSE,attackPose);
        attackDelay=v9Preview()?Math.max(V9_SWIPE_TICKS+4,PursuerHuntRules.ATTACK_COOLDOWN):PursuerHuntRules.ATTACK_COOLDOWN;
    }
    private UUID retaliationMob;
    private int retaliationUntil;
    @Override public boolean hurt(net.minecraft.world.damagesource.DamageSource source,float amount){
        boolean hit=super.hurt(source,amount);
        if(hit&&!level().isClientSide&&source.getEntity() instanceof net.minecraft.world.entity.Mob mob&&mob!=this&&!(mob instanceof ListeningEntity)&&!(mob instanceof OtherPresenceEntity)){
            retaliationMob=mob.getUUID();retaliationUntil=tickCount+300;
        }
        return hit;
    }
    private boolean retaliateMob(){
        if(retaliationMob==null||tickCount>=retaliationUntil)return false;
        var mob=resolveLiving(retaliationMob);
        if(mob==null||!mob.isAlive()||!inside(mob.position())){retaliationMob=null;return false;}
        if(bodyLight(mob.position())>tolerance())return false;
        if(!hasLineOfSight(mob))return false;
        aimHeadAt(mob.getEyePosition());
        if(!crawling()&&swipeReach(mob,false)){
            if(attackDelay<=0&&turnForStrike(mob.position()))startStrike(mob);
            else holdPosition();
        }else pursueOrWait(mob.position());
        return true;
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
        if(target instanceof net.minecraft.world.entity.Mob mob&&mob.getUUID().equals(retaliationMob)&&PursuerLightRules.canAttack(bodyLight(position()),bodyLight(mob.position()),tolerance())){
            if(swipeReach(mob,true))mob.hurt(damageSources().mobAttack(this),4.0f);
            return;
        }
        if(!(target instanceof ServerPlayer p)||!eligibleTarget(p)||!PursuerLightRules.canAttack(bodyLight(position()),playerLight(p),tolerance()))return;
        if(v9Preview()?swipeReach(p,true):PursuerHuntRules.attack(p.position().subtract(position()).horizontalDistance(),p.getY()-getY(),visiblePlayer(p)))
            p.hurt(damageSources().mobAttack(this),4.0f);
    }
    // Authored combat is restricted to ordinary V9 pursuit. No observer or legacy authority changes.
    private void beginAdvanced(AdvancedAttack style,ServerPlayer victim,Vec3 facing){
        clearTowerGrip();holdPosition();lowerPosture();faceBoundary(facing);lockedBodyYaw=yBodyRot;
        pendingAttack=victim==null?null:victim.getUUID();strikeSoundPosition=null;
        advancedSequence++;entityData.set(ADVANCED_ATTACK,style.ordinal());
        attackPose=style.duration;entityData.set(ATTACK_POSE,attackPose);
        if(style.mobile()){
            attackDelay=0; // An active clip is the only attack gate while running.
            setRunIntent(true);
        }else attackDelay=Math.max(style.duration+8,PursuerHuntRules.ATTACK_COOLDOWN);
        System.out.println("[WTY PURSUER] ADVANCED "+style+" duration="+style.duration);
    }
    private static final double[][] HOOK_HAND={
        {-1.4623,0.3463,2.3662,-1.4066,0.2537,2.9400,-1.5611,0.2627,3.0013,-1.6979,0.2441,2.9085},
        {-1.4623,0.3463,2.3662,-1.4089,0.4448,2.9444,-1.5631,0.4812,2.9952,-1.7002,0.4352,2.9129},
        {-1.4623,0.3463,2.3662,-1.4074,0.5989,2.8929,-1.5608,0.6541,2.9276,-1.6987,0.5893,2.8614},
        {-1.4623,0.3463,2.3662,-1.4046,0.6926,2.8300,-1.5573,0.7574,2.8504,-1.6959,0.6830,2.7985},
        {-1.4623,0.3463,2.3662,-1.4032,0.7237,2.8014,-1.5556,0.7914,2.8159,-1.6945,0.7141,2.7700},
        {-1.4641,0.3377,2.3658,-1.4032,0.6887,2.8249,-1.5594,0.7532,2.8440,-1.7010,0.6773,2.7933},
        {-1.4790,0.3333,2.3853,-1.4048,0.6080,2.8973,-1.5703,0.6643,2.9290,-1.7207,0.5945,2.8673},
        {-1.5215,0.3899,2.4330,-1.4138,0.5306,2.9977,-1.5903,0.5748,3.0482,-1.7559,0.5213,2.9743},
        {-1.5989,0.6053,2.4570,-1.4603,0.5315,3.0336,-1.6483,0.5573,3.1019,-1.8313,0.5382,3.0164},
        {-1.7158,0.9609,2.4726,-1.5732,0.6696,2.9799,-1.7725,0.6801,3.0563,-1.9686,0.7078,2.9710},
        {-1.8210,1.3492,2.5316,-1.6915,0.9207,2.9385,-1.8935,0.9390,3.0318,-2.0966,1.0167,2.9711},
        {-1.8486,2.1797,2.8358,-1.7356,1.7838,3.2825,-1.9413,1.8353,3.3807,-2.1480,1.9308,3.3164},
        {-1.6651,3.3902,2.9598,-1.4857,3.1931,3.5081,-1.7014,3.2633,3.5974,-1.9290,3.3146,3.5161},
        {-1.4488,4.4414,2.6870,-1.1766,4.4715,3.2329,-1.3964,4.5496,3.3265,-1.6443,4.5461,3.2675},
        {-1.3377,5.0656,2.2809,-1.0140,5.2374,2.7696,-1.2318,5.3244,2.8680,-1.4865,5.2934,2.8398},
        {-1.1732,5.2959,2.1229,-0.8187,5.4715,2.5865,-1.0265,5.5629,2.6967,-1.2808,5.5349,2.6854},
        {-0.9412,5.5232,1.9637,-0.5439,5.6858,2.3942,-0.7355,5.7812,2.5226,-0.9878,5.7601,2.5342},
        {-0.7499,5.6860,1.8271,-0.3153,5.8239,2.2269,-0.4900,5.9200,2.3730,-0.7385,5.9055,2.4050},
        {-0.6321,5.6919,1.8621,-0.1784,5.7793,2.2530,-0.3413,5.8673,2.4137,-0.5866,5.8583,2.4549},
        {-0.4232,5.3874,2.1929,0.0487,5.3641,2.5698,-0.0997,5.4298,2.7520,-0.3421,5.4301,2.8028},
        {-0.1865,4.9218,2.5007,0.2924,4.7732,2.8370,0.1589,4.8103,3.0364,-0.0792,4.8217,3.0992},
        {-0.2934,4.7685,2.5980,0.1564,4.5505,2.9332,0.0174,4.5682,3.1278,-0.2199,4.5846,3.1799},
        {-0.7065,4.8524,2.5618,-0.3415,4.5503,2.9238,-0.5013,4.5506,3.0914,-0.7340,4.5797,3.1072},
        {-1.1013,4.8263,2.5291,-0.8247,4.4239,2.8585,-0.9990,4.3987,2.9930,-1.2190,4.4422,2.9811},
        {-1.5048,4.1507,2.7812,-1.2975,3.6185,2.8826,-1.4774,3.5431,2.9601,-1.6803,3.6044,2.9481},
        {-1.9398,2.9132,2.8113,-1.7317,2.4540,2.5453,-1.9007,2.3524,2.5311,-2.0908,2.4091,2.5455},
        {-2.1396,2.0086,2.5031,-1.8899,1.7292,2.0801,-2.0425,1.6351,2.0113,-2.2309,1.6669,2.0364},
        {-2.1577,1.6291,2.3337,-1.8794,1.3439,1.9274,-2.0324,1.2462,1.8524,-2.2271,1.2770,1.8668},
        {-2.1237,1.3990,2.2538,-1.8437,1.0018,1.9400,-2.0130,0.8978,1.8827,-2.2163,0.9457,1.8775},
        {-2.0805,1.2554,2.2143,-1.8227,0.7509,2.0539,-2.0132,0.6473,2.0272,-2.2235,0.7094,1.9975},
        {-2.0339,1.1212,2.1947,-1.7847,0.5787,2.1883,-1.9884,0.4781,2.1862,-2.2045,0.5378,2.1328},
        {-1.9698,0.9407,2.1760,-1.7197,0.4143,2.3315,-1.9296,0.3150,2.3420,-2.1464,0.3568,2.2590},
        {-1.8687,0.7618,2.1785,-1.6594,0.3207,2.5386,-1.8734,0.2313,2.5558,-2.0767,0.2405,2.4369},
        {-1.7486,0.6279,2.2078,-1.6307,0.3525,2.7340,-1.8471,0.2909,2.7555,-2.0281,0.2632,2.6187},
        {-1.6413,0.5332,2.2420,-1.5952,0.4659,2.8366,-1.8078,0.4434,2.8610,-1.9733,0.3859,2.7340},
        {-1.5691,0.4665,2.2848,-1.5471,0.5860,2.8654,-1.7491,0.5975,2.8881,-1.9071,0.5213,2.7841},
        {-1.5316,0.4137,2.3273,-1.5075,0.6492,2.8654,-1.6988,0.6816,2.8840,-1.8530,0.5980,2.8004},
        {-1.5180,0.3658,2.3498,-1.4871,0.6425,2.8656,-1.6713,0.6839,2.8834,-1.8234,0.6002,2.8093},
        {-1.5069,0.3307,2.3554,-1.4695,0.6194,2.8636,-1.6474,0.6660,2.8831,-1.7973,0.5848,2.8136},
        {-1.4944,0.3124,2.3519,-1.4512,0.5909,2.8659,-1.6233,0.6400,2.8895,-1.7708,0.5633,2.8210},
        {-1.4828,0.3087,2.3461,-1.4350,0.5568,2.8765,-1.6018,0.6057,2.9065,-1.7467,0.5353,2.8359},
        {-1.4741,0.3135,2.3459,-1.4230,0.5131,2.8976,-1.5851,0.5589,2.9355,-1.7274,0.4964,2.8606},
        {-1.4679,0.3238,2.3514,-1.4150,0.4536,2.9242,-1.5733,0.4925,2.9708,-1.7130,0.4405,2.8900},
        {-1.4640,0.3365,2.3596,-1.4101,0.3702,2.9448,-1.5658,0.3973,2.9998,-1.7036,0.3595,2.9124},
        {-1.4623,0.3463,2.3662,-1.4066,0.2537,2.9400,-1.5611,0.2627,3.0013,-1.6979,0.2441,2.9085}
    };
    private static final double[][] GRAB_HAND={
        {-1.4623,0.3463,2.3662,-1.4066,0.2537,2.9400,-1.5611,0.2627,3.0013,-1.6979,0.2441,2.9085},
        {-1.4623,0.3463,2.3662,-1.4079,0.3238,2.9499,-1.5624,0.3433,3.0086,-1.6992,0.3142,2.9185},
        {-1.4623,0.3463,2.3662,-1.4086,0.3838,2.9508,-1.5630,0.4119,3.0060,-1.6999,0.3743,2.9193},
        {-1.4623,0.3463,2.3662,-1.4089,0.4254,2.9472,-1.5631,0.4591,2.9996,-1.7001,0.4158,2.9157},
        {-1.4623,0.3463,2.3662,-1.4089,0.4408,2.9450,-1.5631,0.4766,2.9962,-1.7001,0.4312,2.9135},
        {-1.4641,0.3377,2.3658,-1.4053,0.4069,2.9486,-1.5629,0.4387,3.0015,-1.7032,0.3956,2.9170},
        {-1.4790,0.3333,2.3853,-1.4013,0.3353,2.9721,-1.5667,0.3573,3.0301,-1.7166,0.3218,2.9421},
        {-1.5215,0.3899,2.4330,-1.4110,0.2823,3.0074,-1.5856,0.2919,3.0736,-1.7502,0.2731,2.9840},
        {-1.5989,0.6053,2.4570,-1.4672,0.3302,2.9706,-1.6522,0.3238,3.0414,-1.8316,0.3368,2.9533},
        {-1.7158,0.9609,2.4726,-1.5931,0.5309,2.8719,-1.7893,0.5151,2.9406,-1.9780,0.5684,2.8626},
        {-1.8210,1.3492,2.5316,-1.7328,0.8313,2.8236,-1.9338,0.8288,2.9045,-2.1249,0.9247,2.8542},
        {-1.8486,2.1797,2.8358,-1.7849,1.7011,3.1965,-1.9899,1.7331,3.2859,-2.1823,1.8431,3.2280},
        {-1.6651,3.3902,2.9598,-1.5252,3.0995,3.4710,-1.7370,3.1513,3.5590,-1.9516,3.2163,3.4774},
        {-1.4488,4.4414,2.6870,-1.2023,4.3867,3.2376,-1.4155,4.4503,3.3347,-1.6531,4.4579,3.2697},
        {-1.3377,5.0656,2.2809,-1.0296,5.1719,2.7922,-1.2402,5.2484,2.8953,-1.4869,5.2251,2.8592},
        {-1.1730,5.2956,2.1229,-0.8309,5.4215,2.6065,-1.0327,5.5050,2.7198,-1.2807,5.4829,2.7016},
        {-0.9333,5.4981,1.9839,-0.5501,5.6222,2.4355,-0.7380,5.7155,2.5619,-0.9862,5.7023,2.5640},
        {-0.7254,5.5445,2.0146,-0.3160,5.6291,2.4510,-0.4925,5.7205,2.5924,-0.7396,5.7153,2.6070},
        {-0.5485,5.4713,2.2117,-0.1231,5.4918,2.6398,-0.2937,5.5568,2.8004,-0.5392,5.5456,2.8235},
        {-0.3174,5.2122,2.4889,0.1188,5.1659,2.9035,-0.0483,5.1948,3.0769,-0.2922,5.1723,3.1031},
        {-0.1359,4.8991,2.6778,0.3035,4.8346,3.0861,0.1360,4.8336,3.2610,-0.1054,4.7930,3.2836},
        {-0.1200,4.8689,2.6749,0.2838,4.6707,3.0482,0.1414,4.6353,3.2063,-0.0752,4.6102,3.2157},
        {-0.2158,5.0664,2.4673,0.0412,4.6517,2.6988,-0.0570,4.5946,2.8198,-0.2152,4.6332,2.8312},
        {-0.3455,5.2706,2.1547,-0.1931,4.8160,2.3703,-0.2841,4.7726,2.4858,-0.4143,4.8417,2.4991},
        {-0.4089,5.3643,1.9748,-0.2943,4.9076,2.2069,-0.3878,4.8755,2.3233,-0.5113,4.9550,2.3336},
        {-0.4097,5.2632,1.9468,-0.3454,4.7948,2.1752,-0.4401,4.7732,2.2930,-0.5534,4.8665,2.3057},
        {-0.4128,4.9820,1.9248,-0.4081,4.5131,2.1615,-0.4966,4.5093,2.2862,-0.5924,4.6201,2.3039},
        {-0.4163,4.5877,1.9061,-0.4467,4.1244,2.1525,-0.5237,4.1333,2.2846,-0.6037,4.2553,2.3081},
        {-0.4190,4.1542,1.8916,-0.4688,3.6895,2.1327,-0.5355,3.7020,2.2704,-0.6039,3.8297,2.3015},
        {-0.4206,3.7519,1.8798,-0.4869,3.2793,2.1016,-0.5491,3.2891,2.2419,-0.6103,3.4186,2.2808},
        {-0.4212,3.4498,1.8706,-0.4989,2.9703,2.0739,-0.5627,2.9763,2.2139,-0.6222,3.1057,2.2570},
        {-0.4214,3.3159,1.8651,-0.4926,2.8357,2.0696,-0.5607,2.8412,2.2077,-0.6249,2.9694,2.2483},
        {-0.4151,3.2941,1.8629,-0.4715,2.8181,2.0817,-0.5431,2.8253,2.2181,-0.6135,2.9521,2.2529},
        {-0.3999,3.2798,1.8618,-0.4481,2.8072,2.0899,-0.5215,2.8157,2.2254,-0.5952,2.9416,2.2568},
        {-0.3819,3.2693,1.8614,-0.4241,2.7987,2.0949,-0.4981,2.8079,2.2301,-0.5737,2.9332,2.2598},
        {-0.3669,3.2595,1.8613,-0.4037,2.7895,2.0974,-0.4776,2.7988,2.2328,-0.5546,2.9235,2.2620},
        {-0.3606,3.2470,1.8615,-0.3922,2.7768,2.0981,-0.4659,2.7856,2.2338,-0.5440,2.9098,2.2633},
        {-0.3605,3.2273,1.8950,-0.3838,2.7526,2.1247,-0.4588,2.7584,2.2604,-0.5401,2.8809,2.2913},
        {-0.3601,3.2043,1.9658,-0.3702,2.7217,2.1816,-0.4478,2.7218,2.3168,-0.5342,2.8412,2.3503},
        {-0.3596,3.1873,2.0281,-0.3567,2.6989,2.2327,-0.4358,2.6942,2.3676,-0.5267,2.8106,2.4034},
        {-0.3637,3.1856,2.0380,-0.3538,2.6970,2.2423,-0.4322,2.6914,2.3777,-0.5244,2.8067,2.4141},
        {-0.4006,3.2030,1.9953,-0.3816,2.7205,2.2130,-0.4587,2.7176,2.3493,-0.5523,2.8325,2.3833},
        {-0.4500,3.2380,1.9300,-0.4220,2.7667,2.1701,-0.4981,2.7690,2.3069,-0.5932,2.8840,2.3362},
        {-0.4806,3.2887,1.8715,-0.4492,2.8308,2.1359,-0.5243,2.8402,2.2731,-0.6195,2.9562,2.2969},
        {-0.4125,3.4816,1.8326,-0.3778,3.0512,2.1388,-0.4483,3.0743,2.2764,-0.5413,3.1931,2.2917},
        {-0.1971,3.9482,1.7947,-0.1451,3.5723,2.1621,-0.2098,3.6149,2.2967,-0.3028,3.7332,2.2968},
        {0.0452,4.4499,1.7626,0.1191,4.1075,2.1563,0.0534,4.1553,2.2874,-0.0452,4.2670,2.2791},
        {0.1877,4.7407,1.7467,0.2695,4.3971,2.1368,0.2010,4.4401,2.2675,0.0990,4.5476,2.2592},
        {-0.2058,4.6963,2.0314,-0.1884,4.2922,2.3685,-0.2868,4.3101,2.4856,-0.3918,4.4147,2.4720},
        {-1.2680,4.4703,2.4968,-1.1224,4.0042,2.7027,-1.2444,3.9327,2.7706,-1.3853,3.9828,2.7410},
        {-2.5780,3.8436,2.0889,-2.4475,3.6589,2.6202,-2.6198,3.5478,2.6464,-2.7616,3.4699,2.5146},
        {-3.4803,2.9543,1.2951,-3.7329,2.8728,1.8367,-3.9188,2.7612,1.7295,-3.9669,2.6488,1.5165},
        {-3.6901,2.3434,0.8508,-3.8560,2.0151,1.3276,-4.0344,1.9203,1.1972,-4.0917,1.8911,0.9617},
        {-3.5750,1.6422,0.2369,-3.4221,1.1658,0.5685,-3.5781,1.0327,0.4485,-3.6942,1.0404,0.2373},
        {-3.2077,1.0415,-0.2011,-2.8191,0.6498,0.0313,-2.9195,0.4757,-0.0909,-3.0585,0.4534,-0.2836},
        {-2.8467,0.6244,-0.3570,-2.3553,0.3569,-0.1445,-2.4042,0.1642,-0.2694,-2.5360,0.1070,-0.4596},
        {-2.7460,0.3963,-0.0135,-2.2516,0.1104,0.1661,-2.3029,-0.0702,0.0258,-2.4377,-0.1102,-0.1659},
        {-2.6882,0.5316,0.8962,-2.2767,0.0997,0.9501,-2.4103,-0.0463,0.8261,-2.5904,-0.0303,0.6729},
        {-2.3729,0.9773,1.8138,-2.0874,0.4503,1.8202,-2.2862,0.3387,1.7750,-2.4982,0.3912,1.6859},
        {-2.0339,1.1212,2.1947,-1.7827,0.5771,2.2205,-1.9910,0.4770,2.2230,-2.2106,0.5348,2.1644},
        {-1.8812,0.9794,2.2469,-1.6167,0.4495,2.3476,-1.8200,0.3446,2.3587,-2.0377,0.3873,2.2895},
        {-1.7585,0.7958,2.2616,-1.5103,0.3091,2.5137,-1.7095,0.2059,2.5279,-1.9139,0.2254,2.4291},
        {-1.6581,0.6442,2.2728,-1.4804,0.2483,2.6895,-1.6798,0.1638,2.7106,-1.8636,0.1595,2.5890},
        {-1.5862,0.5323,2.2822,-1.4795,0.2677,2.8105,-1.6786,0.2153,2.8432,-1.8476,0.1916,2.7193},
        {-1.5450,0.4531,2.3079,-1.4745,0.3202,2.8870,-1.6681,0.2980,2.9282,-1.8289,0.2604,2.8133},
        {-1.5249,0.3938,2.3391,-1.4656,0.3429,2.9304,-1.6522,0.3393,2.9754,-1.8081,0.2954,2.8694},
        {-1.5128,0.3470,2.3539,-1.4562,0.3312,2.9460,-1.6366,0.3372,2.9932,-1.7891,0.2926,2.8927},
        {-1.5001,0.3181,2.3540,-1.4444,0.3177,2.9448,-1.6186,0.3300,2.9942,-1.7674,0.2871,2.8977},
        {-1.4867,0.3083,2.3476,-1.4311,0.3071,2.9368,-1.5994,0.3230,2.9888,-1.7448,0.2835,2.8948},
        {-1.4763,0.3109,2.3449,-1.4207,0.3003,2.9324,-1.5837,0.3177,2.9870,-1.7260,0.2823,2.8945},
        {-1.4690,0.3208,2.3495,-1.4134,0.2942,2.9348,-1.5722,0.3113,2.9918,-1.7119,0.2805,2.9001},
        {-1.4644,0.3346,2.3583,-1.4089,0.2824,2.9399,-1.5649,0.2970,2.9992,-1.7027,0.2715,2.9073},
        {-1.4623,0.3463,2.3662,-1.4066,0.2537,2.9400,-1.5611,0.2627,3.0013,-1.6979,0.2441,2.9085}
    };
    // Baked at 20 Hz from the V9.7 rig and the supplied tower clips.
    // Local samples are palm + three digit tips, not a body-radius attack.
    private Vec3 towerGripOffset;
    private boolean towerGrip;
    private int towerGripStart=-1,towerBlockedTicks;
    private static final double HAND_RADIUS=0.38;
    private static final double GRIP_STEP=1.25;
    private static final int GRIP_MIN_TICKS=7,GRIP_BLOCKED_LIMIT=8;
    private double[][] handTrack(AdvancedAttack style){return style==AdvancedAttack.HOOK?HOOK_HAND:GRAB_HAND;}
    private Vec3 towerHand(AdvancedAttack style,int age,int point,float yaw){
        double[][] samples=handTrack(style);
        double[] row=samples[Mth.clamp(age,0,samples.length-1)];
        int i=point*3;double angle=Math.toRadians(yaw),c=Math.cos(angle),s=Math.sin(angle);
        return position().add(row[i]*c-row[i+2]*s,row[i+1],row[i]*s+row[i+2]*c);
    }
    private boolean handPointContact(ServerPlayer p,Vec3 hand){
        var box=p.getBoundingBox();
        Vec3 contact=new Vec3(Mth.clamp(hand.x,box.minX,box.maxX),Mth.clamp(hand.y,box.minY,box.maxY),Mth.clamp(hand.z,box.minZ,box.maxZ));
        if(hand.distanceToSqr(contact)>HAND_RADIUS*HAND_RADIUS||!level().hasChunkAt(BlockPos.containing(hand)))return false;
        return level().clip(new net.minecraft.world.level.ClipContext(hand,contact,net.minecraft.world.level.ClipContext.Block.COLLIDER,
            net.minecraft.world.level.ClipContext.Fluid.NONE,this)).getType()==net.minecraft.world.phys.HitResult.Type.MISS;
    }
    private boolean handContact(ServerPlayer p,AdvancedAttack style,int age,float yaw){
        // Sweep the actual palm and finger segments between animation samples.
        // Fast motion can cross a player between two 20 Hz poses.
        for(int frame=0;frame<=4;frame++){
            double t=frame*0.25;
            Vec3 palm=towerHand(style,age-1,0,yaw).lerp(towerHand(style,age,0,yaw),t);
            if(handPointContact(p,palm))return true;
            for(int i=1;i<4;i++){
                Vec3 tip=towerHand(style,age-1,i,yaw).lerp(towerHand(style,age,i,yaw),t);
                for(int j=1;j<=3;j++)if(handPointContact(p,palm.lerp(tip,j/3.0)))return true;
            }
        }
        return false;
    }
    private Vec3 gripAnchor(AdvancedAttack style,int age){
        Vec3 palm=towerHand(style,age,0,lockedBodyYaw);
        Vec3 fingers=towerHand(style,age,1,lockedBodyYaw).add(towerHand(style,age,2,lockedBodyYaw))
            .add(towerHand(style,age,3,lockedBodyYaw)).scale(1.0/3);
        return palm.lerp(fingers,0.5);
    }
    private Float towerAim(ServerPlayer p,boolean facing){
        if(!eligibleTarget(p))return null;
        Vec3 delta=p.position().subtract(position());
        if(delta.y<1.75||delta.y>6.5||delta.horizontalDistance()>4.0)return null;
        AdvancedAttack style=delta.y>2.8?AdvancedAttack.GRAB:AdvancedAttack.HOOK;
        float base=facing?lockedBodyYaw:(float)Math.toDegrees(Math.atan2(-delta.x,delta.z));
        int last=style==AdvancedAttack.HOOK?24:30;
        // Preview contact only to decide whether to attempt; actual hit is verified every tick.
        for(float offset:facing?new float[]{0}:new float[]{0,-15,15,-30,30,-45,45}){
            float yaw=base+offset;
            for(int age=10;age<=last;age++)if(handContact(p,style,age,yaw))return yaw;
        }
        return null;
    }
    private boolean towerReach(ServerPlayer p,boolean facing){return towerAim(p,facing)!=null;}
    private void clearTowerGrip(){
        towerGrip=false;towerGripOffset=null;towerGripStart=-1;towerBlockedTicks=0;
    }
    private boolean gripPathClear(ServerPlayer p,Vec3 from,Vec3 to){
        double distance=from.distanceTo(to);
        int steps=Math.max(1,(int)Math.ceil(distance/0.18));
        for(int i=1;i<=steps;i++){
            Vec3 at=from.lerp(to,i/(double)steps);
            var box=p.getBoundingBox().move(at.subtract(p.position()));
            if(!inside(at)||!inside(new Vec3(box.minX,box.minY,box.minZ))
                    ||!inside(new Vec3(box.maxX,box.maxY,box.maxZ)))return false;
            for(double x:new double[]{box.minX,box.maxX})
                for(double z:new double[]{box.minZ,box.maxZ})
                    if(!level().hasChunkAt(BlockPos.containing(x,at.y,z)))return false;
            // Holding the victim necessarily overlaps the creature's own body.
            // Test solid block shapes, not the Pursuer's entity collision.
            if(level().getBlockCollisions(p,box).iterator().hasNext())return false;
        }
        return true;
    }
    private Vec3 gripStep(Vec3 from,Vec3 desired){
        Vec3 delta=desired.subtract(from);
        return delta.lengthSqr()<=GRIP_STEP*GRIP_STEP?desired:from.add(delta.normalize().scale(GRIP_STEP));
    }
    private Vec3 gripDestination(ServerPlayer p,Vec3 from,Vec3 desired){
        Vec3 direct=gripStep(from,desired);
        if(gripPathClear(p,from,direct))return direct;
        // A player standing on a tower must clear the edge before descending.
        // Trying the diagonal first used to release the grip against the tower.
        Vec3 lateral=gripStep(from,new Vec3(desired.x,Math.max(from.y,desired.y),desired.z));
        if(lateral.distanceToSqr(from)>0.0001&&gripPathClear(p,from,lateral))return lateral;
        Vec3 flat=gripStep(from,new Vec3(desired.x,from.y,desired.z));
        if(flat.distanceToSqr(from)>0.0001&&gripPathClear(p,from,flat))return flat;
        // Look for a nearby free space on either side of the hand. Keep the
        // correction bounded so it cannot drag a victim through a solid tower.
        double bestDistance=Double.POSITIVE_INFINITY;
        Vec3 best=null;
        for(double rise:new double[]{0.0,0.45,0.9}){
            for(double radius:new double[]{0.45,0.9}){
                for(int j=0;j<8;j++){
                    double angle=j*Math.PI/4;
                    Vec3 goal=desired.add(Math.cos(angle)*radius,rise,Math.sin(angle)*radius);
                    Vec3 candidate=gripStep(from,goal);
                    double score=candidate.distanceToSqr(desired)+rise*0.2;
                    if(candidate.distanceToSqr(from)>0.0001&&score<bestDistance
                            &&gripPathClear(p,from,candidate)){
                        best=candidate;bestDistance=score;
                    }
                }
            }
        }
        if(best!=null&&best.distanceToSqr(desired)<from.distanceToSqr(desired)+0.75)return best;
        // Lift a little, then try the lateral route on the next sample.
        Vec3 lift=from.add(0,0.45,0);
        if(from.y<desired.y+1.0&&gripPathClear(p,from,lift))return lift;
        return null;
    }
    private void releaseTowerGrip(ServerPlayer p,AdvancedAttack style,int age){
        clearTowerGrip();pendingAttack=null;
        // Apply the hit once, at the release, rather than knocking the victim
        // away on the very tick the hand catches them.
        p.hurt(damageSources().mobAttack(this),4.0f);
        if(p.isAlive()){
            p.setDeltaMovement(Vec3.ZERO);
            p.fallDistance=0;
            authoredImpulse(p,style==AdvancedAttack.HOOK?1.25:1.45,0.48);
        }
        System.out.println("[WTY PURSUER] HAND_RELEASE "+style+" age="+age);
    }
    private void tickTowerGrip(AdvancedAttack style,int age){
        if(!(resolveLiving(pendingAttack) instanceof ServerPlayer p)||!eligibleTarget(p)
                ||!PursuerLightRules.canAttack(bodyLight(position()),playerLight(p),tolerance())){
            if(towerGrip)System.out.println("[WTY PURSUER] HAND_RELEASE ineligible_or_light");
            clearTowerGrip();pendingAttack=null;return;
        }
        int contactEnd=style==AdvancedAttack.HOOK?24:30;
        int release=style==AdvancedAttack.HOOK?26:51;
        Vec3 anchor=gripAnchor(style,age);
        if(!towerGrip){
            if(age<10||age>contactEnd||!handContact(p,style,age,lockedBodyYaw))return;
            towerGrip=true;towerGripStart=age;towerBlockedTicks=0;
            // Hold the torso between the palm and fingers, not the original
            // foot position at the edge of the tower.
            double torso=p.getBbHeight()*0.58;
            Vec3 offset=p.position().add(0,torso,0).subtract(anchor);
            towerGripOffset=new Vec3(Mth.clamp(offset.x,-0.30,0.30),
                Mth.clamp(offset.y,-0.25,0.25)-torso,Mth.clamp(offset.z,-0.30,0.30));
            System.out.println("[WTY PURSUER] HAND_CONTACT "+style+" age="+age);
        }
        if(age>=Math.max(release,towerGripStart+GRIP_MIN_TICKS)){
            releaseTowerGrip(p,style,age);return;
        }
        Vec3 desired=anchor.add(towerGripOffset),from=p.position();
        if(from.distanceToSqr(desired)>16){
            clearTowerGrip();pendingAttack=null;
            System.out.println("[WTY PURSUER] HAND_RELEASE outside_grip");return;
        }
        Vec3 next=gripDestination(p,from,desired);
        if(next==null){
            // A brief obstruction is not a missed grab. Never force a player
            // through blocks; cancel only if there is no safe route for several ticks.
            if(++towerBlockedTicks>=GRIP_BLOCKED_LIMIT){
                clearTowerGrip();pendingAttack=null;
                System.out.println("[WTY PURSUER] HAND_RELEASE blocked");return;
            }
            next=from;
        }else towerBlockedTicks=0;
        p.setDeltaMovement(Vec3.ZERO);p.fallDistance=0;
        // Server-authoritative position while the clip owns the temporary grip.
        // No permanent player flags or mounts to clean up on cancellation.
        p.connection.teleport(next.x,next.y,next.z,p.getYRot(),p.getXRot());
        p.hurtMarked=true;
    }
    // A second contact never inherits permission from the first. The player can escape.
    private boolean hookReleaseReach(ServerPlayer p){
        Vec3 delta=p.position().subtract(position());
        if(delta.horizontalDistance()>3.5||delta.y< -0.5||delta.y>4.25)return false;
        Vec3 shoulder=position().add(0,2.65,0);
        var box=p.getBoundingBox();
        Vec3 contact=new Vec3(Mth.clamp(getX(),box.minX,box.maxX),Mth.clamp(getY()+2.65,box.minY,box.maxY),Mth.clamp(getZ(),box.minZ,box.maxZ));
        return shoulder.distanceToSqr(contact)<=3.5*3.5&&level().clip(new net.minecraft.world.level.ClipContext(shoulder,contact,
            net.minecraft.world.level.ClipContext.Block.COLLIDER,net.minecraft.world.level.ClipContext.Fluid.NONE,this)).getType()==net.minecraft.world.phys.HitResult.Type.MISS;
    }
    private void authoredImpulse(ServerPlayer p,double horizontal,double vertical){
        Vec3 away=new Vec3(p.getX()-getX(),0,p.getZ()-getZ());
        if(away.horizontalDistanceSqr()<0.001){
            double yaw=Math.toRadians(lockedBodyYaw);
            away=new Vec3(-Math.sin(yaw),0,Math.cos(yaw));
        }
        away=away.normalize();
        p.push(away.x*horizontal,vertical,away.z*horizontal);
        p.hurtMarked=true;
    }
    private void advancedImpact(AdvancedAttack style,boolean last){
        var target=resolveLiving(pendingAttack);
        if(last)pendingAttack=null;
        if(!(target instanceof ServerPlayer p)||!eligibleTarget(p)||!PursuerLightRules.canAttack(bodyLight(position()),playerLight(p),tolerance())){
            if(!last)pendingAttack=null;
            return;
        }
        // HOOK uses a confirmed first contact, then a separate release. No teleport or forced mount.
        if(style==AdvancedAttack.HOOK&&last){
            if(!hookReleaseReach(p))return;
            authoredImpulse(p,1.25,0.48);
            System.out.println("[WTY PURSUER] TOWER_HOOK_RELEASE");
            return;
        }
        if(style.tower()? !towerReach(p,true): !swipeReach(p,true)){
            if(!last)pendingAttack=null;
            return;
        }
        if((style==AdvancedAttack.BREAKER||style==AdvancedAttack.COMBO&&!last)&&p.isBlocking()){
            p.stopUsingItem();p.getCooldowns().addCooldown(net.minecraft.world.item.Items.SHIELD,60);
            System.out.println("[WTY PURSUER] SHIELD_DISABLED");
        }
        boolean hit=p.hurt(damageSources().mobAttack(this),style==AdvancedAttack.COMBO?2.0f:4.0f);
        if(style==AdvancedAttack.COMBO&&last&&hit){
            authoredImpulse(p,0.15,0.95);
            System.out.println("[WTY PURSUER] SHIELD_COMBO_LAUNCH");
        }
        if(style==AdvancedAttack.HOOK&&!last&&!hit)pendingAttack=null;
        if(hit&&style.tower()){
            Vec3 pull=new Vec3(getX()-p.getX(),0,getZ()-p.getZ()).normalize().scale(0.40);
            p.push(pull.x,0,pull.z);p.hurtMarked=true;
            if(style==AdvancedAttack.HOOK)System.out.println("[WTY PURSUER] TOWER_HOOK_CONTACT");
        }
        System.out.println("[WTY PURSUER] ADVANCED_IMPACT "+style+" hit="+hit);
    }
    // Navigation-owned leap destination: no player reference or combat cooldown.
    private Vec3 leapRoamGoal;
    private boolean tryRouteLeap(Vec3 goal,boolean roaming){
        if(goal==null||!mobilityReady()||targeting()||uprightStage()!=0)return false;
        if(!inside(goal)||!level().hasChunkAt(BlockPos.containing(goal)))return false;
        // Patrol uses the authored walk unless terrain actually needs a crossing.
        // Flat bursts are reserved for sustained fast navigation (including sound investigation).
        if(!tryGapLeap(goal))return false;
        leapRoamGoal=roaming?goal:null;
        System.out.println("[WTY PURSUER] ROUTE_LEAP mode="+(roaming?"ROAM":"NAVIGATE"));
        return true;
    }
    private boolean mobilityReady(){
        return v9Preview()&&!crawling()&&!acousticOnly()&&!nightPatrol()&&!comparisonPreview()&&!repelling()&&!transforming()
            &&!silenceIntro()&&lightMode==0&&attackPose==0&&onGround()&&!isInWater()&&!isInLava();
    }
    private boolean advancedReady(){return mobilityReady()&&attackDelay==0;}
    private boolean mobilePose(){return attackPose>0&&advancedAttack().mobile();}
    private boolean runningSegment(Vec3 from,Vec3 to){
        if(!stableLanding(to)||!permittedSegment(from,to,tolerance(),bodyLight(from)))return false;
        int steps=Math.max(1,(int)Math.ceil(from.distanceTo(to)/0.25));
        for(int i=1;i<=steps;i++)if(!stableLanding(from.lerp(to,i/(double)steps)))return false;
        return true;
    }
    private boolean advanceRunningSwipe(){
        // Track only a target the existing sensor still confirms; never steer through walls.
        if(pendingAttack!=null&&resolveLiving(pendingAttack) instanceof ServerPlayer p&&visiblePlayer(p)){
            Vec3 delta=p.position().subtract(position());
            if(delta.horizontalDistanceSqr()>0.16){
                float desired=(float)Math.toDegrees(Math.atan2(-delta.x,delta.z));
                lockedBodyYaw+=Mth.clamp(Mth.wrapDegrees(desired-lockedBodyYaw),-25f,25f);
                setYRot(lockedBodyYaw);setYBodyRot(lockedBodyYaw);setYHeadRot(lockedBodyYaw);
            }
        }
        double yaw=Math.toRadians(lockedBodyYaw);
        double speed=PursuerHuntRules.v9Step(true);
        Vec3 from=position(),next=from.add(-Math.sin(yaw)*speed,0,Math.cos(yaw)*speed);
        if(!runningSegment(from,next)){cancelStrike();return false;}
        authoredMotion=true;
        try{move(MoverType.SELF,next.subtract(from));}finally{authoredMotion=false;}
        if(position().distanceToSqr(next)>0.01){cancelStrike();return false;}
        setRunIntent(true);entityData.set(LOCOMOTION,2);setDeltaMovement(Vec3.ZERO);
        return true;
    }
    private boolean loadedBody(Vec3 at){
        var box=getBoundingBox().move(at.subtract(position()));
        for(double x:new double[]{box.minX,box.maxX-0.0001})for(double z:new double[]{box.minZ,box.maxZ-0.0001})
            if(!level().hasChunkAt(BlockPos.containing(x,at.y,z)))return false;
        return inside(at);
    }
    private boolean solidFloor(Vec3 at){
        BlockPos below=BlockPos.containing(at.x,at.y-0.08,at.z);
        return level().hasChunkAt(below)&&level().getBlockState(below).isSolidRender(level(),below);
    }
    private boolean stableLanding(Vec3 at){
        if(!loadedBody(at)||Math.abs(at.y-Math.rint(at.y))>0.12)return false;
        double half=getBbWidth()*0.5-0.05;
        if(!solidFloor(at))return false;
        for(double x:new double[]{-half,half})for(double z:new double[]{-half,half})
            if(!solidFloor(at.add(x,0,z)))return false;
        return bodyLight(at)<=tolerance()&&level().noCollision(this,getBoundingBox().move(at.subtract(position())))
            &&level().getFluidState(BlockPos.containing(at)).isEmpty();
    }
    private Vec3 arcPoint(Vec3 from,Vec3 to,double height,double t){
        double rise=to.y-from.y;
        // Tall ascents clear the rim before moving across; descents clear the edge before falling.
        double horizontal=rise>2.0?t*t:rise< -2.0?1-(1-t)*(1-t):t;
        return new Vec3(Mth.lerp(horizontal,from.x,to.x),Mth.lerp(t,from.y,to.y)+4*height*t*(1-t),Mth.lerp(horizontal,from.z,to.z));
    }
    private boolean clearLeap(Vec3 end,double height){
        Vec3 from=position();
        if(!stableLanding(from)||!stableLanding(end))return false;
        int steps=Math.max(18,(int)Math.ceil((from.distanceTo(end)+height*2)*4));
        Vec3 prior=from;
        for(int i=1;i<=steps;i++){
            Vec3 next=arcPoint(from,end,height,i/(double)steps);
            if(!loadedBody(next)||!level().noCollision(this,getBoundingBox().move(next.subtract(from)))
                    ||!permittedSegment(prior,next,tolerance(),bodyLight(prior)))return false;
            prior=next;
        }
        return true;
    }
    private void beginAuthoredLeap(AdvancedAttack style,ServerPlayer target,Vec3 landing,double height,int flight){
        beginAdvanced(style,target,landing);
        groundedRunTicks=0;
        nextBoostProbe=Math.max(nextBoostProbe,tickCount+flight+BURST_RECOVERY_TICKS);
        leapFrom=position();leapTo=landing;leapHeight=height;leapFlight=flight;leapAge=0;
        if(style==AdvancedAttack.GAP){attackPose=Math.max(attackPose,flight+1);entityData.set(ATTACK_POSE,attackPose);}
        setNoGravity(true);setDeltaMovement(Vec3.ZERO);
    }
    private void endAuthoredLeap(){
        if(leapFrom==null)return;
        leapFrom=null;leapTo=null;leapFlight=0;leapAge=0;
        if(!repelling()&&!transforming()&&!lightRoaring())setNoGravity(false);
        setDeltaMovement(Vec3.ZERO);fallDistance=0;
    }
    private boolean advanceAuthoredLeap(){
        if(leapFrom==null)return true;
        Vec3 next=arcPoint(leapFrom,leapTo,leapHeight,Math.min(1.0,(++leapAge)/(double)leapFlight));
        Vec3 here=position();
        if(!loadedBody(next)||!permittedSegment(here,next,tolerance(),bodyLight(here))
                ||!level().noCollision(this,getBoundingBox().move(next.subtract(here)))){
            abortTraversal();return false;
        }
        authoredMotion=true;
        try{move(MoverType.SELF,next.subtract(here));}finally{authoredMotion=false;}
        setDeltaMovement(Vec3.ZERO);fallDistance=0;
        if(position().distanceToSqr(next)>0.04){abortTraversal();return false;}
        if(leapAge>=leapFlight){
            if(!stableLanding(position())){abortTraversal();return false;}
            boolean heavyLanding=advancedAttack()==AdvancedAttack.GAP;
            float impactPower=(float)Math.max(1.5,Math.min(3.0,1.2+leapFrom.distanceTo(leapTo)*0.10+leapHeight*0.15));
            endAuthoredLeap();
            if(level() instanceof ServerLevel server){
                if(heavyLanding){
                    // Vanilla explosion damage, knockback, sound and particles; NONE preserves terrain and creates no fire.
                    var launched=server.getEntitiesOfClass(ServerPlayer.class,getBoundingBox().inflate(impactPower*2),p->p.isAlive()&&!p.isSpectator()&&!p.isCreative()&&p.distanceToSqr(this)<=impactPower*impactPower*4&&hasLineOfSight(p));
                    server.explode(this,getX(),getY()+0.15,getZ(),impactPower,false,Level.ExplosionInteraction.NONE);
                    for(var p:launched){
                        if(!p.isAlive())continue;
                        Vec3 velocity=p.getDeltaMovement();
                        p.setDeltaMovement(velocity.x,0.82,velocity.z);p.hurtMarked=true;
                    }
                    server.sendParticles(ParticleTypes.CLOUD,getX(),getY()+0.2,getZ(),32,0.95,0.12,0.95,0.10);
                }
                BlockPos floor=BlockPos.containing(getX(),getY()-0.08,getZ());
                BlockState block=server.getBlockState(floor);
                if(!block.isAir())server.sendParticles(new net.minecraft.core.particles.BlockParticleOption(ParticleTypes.BLOCK,block),
                    getX(),getY()+0.12,getZ(),28,0.62,0.10,0.62,0.12);
                server.sendParticles(ParticleTypes.POOF,getX(),getY()+0.10,getZ(),8,0.45,0.05,0.45,0.06);
            }
        }
        return true;
    }
    private void abortTraversal(){
        cancelStrike();setNoGravity(false);setNoAi(false);getNavigation().stop();
        navigationGoal=null;roamGoal=null;progressPath=null;progressOrigin=null;
        nextGapProbe=Math.max(nextGapProbe,tickCount+100);navigationReplanAt=tickCount+5;nextHuntRoute=tickCount+5;roamRetry=tickCount+5;
        setDeltaMovement(0,Math.min(0,getDeltaMovement().y),0);
    }
    private void finishMobilePose(){
        Vec3 resumeRoam=leapRoamGoal;leapRoamGoal=null;
        endAuthoredLeap();pendingAttack=null;strikeSoundPosition=null;
        attackPose=0;entityData.set(ATTACK_POSE,0);entityData.set(ADVANCED_ATTACK,0);
        attackDelay=0;entityData.set(TARGET_AGE,-1);
        repath=0;nextHuntRoute=tickCount;roamGoal=null;
        if(resumeRoam!=null&&!targetMemory.active(tickCount)){
            // A patrol leap does not invent a hunt or a target.
            setRunIntent(false);roamStall=0;roamRetry=tickCount;
            if(position().distanceToSqr(resumeRoam)>2.25){
                Path path=route(resumeRoam);
                if(path!=null&&getNavigation().moveTo(path,PursuerHuntRules.PATROL_SPEED))roamGoal=resumeRoam;
            }
            return;
        }
        attention.resumePursuit();
        visualReactionCooldown=Math.max(visualReactionCooldown,20);setRunIntent(true);
        if(targetMemory.active(tickCount)&&heard!=null&&navigate(heard,PursuerHuntRules.RUN_SPEED))setRunIntent(true);
    }
    private boolean tryAdvancedPursuit(ServerPlayer target){
        if(!mobilityReady()||!eligibleTarget(target))return false;
        // A blocking target in actual melee reach is the one stationary combo exception.
        // Normal pursuit, leap traversal and running swipes retain V3 behaviour.
        if(advancedReady()&&target.isBlocking()&&swipeReach(target,false)
                &&PursuerLightRules.canAttack(bodyLight(position()),playerLight(target),tolerance())){
            if(!turnForStrike(target.position()))return true;
            beginAdvanced(AdvancedAttack.COMBO,target,target.position());return true;
        }
        // Combat selects attacks only; traversal is evaluated by navigation.
        if(!PursuerLightRules.canAttack(bodyLight(position()),playerLight(target),tolerance()))return false;
        Float aim=advancedReady()?towerAim(target,false):null;
        if(aim!=null){
            beginAdvanced(target.getY()-getY()>2.8?AdvancedAttack.GRAB:AdvancedAttack.HOOK,target,target.position());
            lockedBodyYaw=aim;setYRot(aim);setYBodyRot(aim);setYHeadRot(aim);return true;
        }
        // Flat advances are handled by tryRouteLeap.
        Vec3 delta=target.position().subtract(position());
        double distance=delta.horizontalDistance();
        if(!advancedReady()||distance<0.15||distance>3.6||Math.abs(delta.y)>0.8)return false;
        Vec3 direction=new Vec3(delta.x,0,delta.z).normalize();
        if(distance>=2.5&&distance<3.6&&advancedSequence%4==3&&tickCount>=nextBoostProbe){
            Vec3 landing=position().add(direction.scale(Math.max(1.0,distance-1.2)));
            if(runningSegment(position(),landing)&&clearLeap(landing,1.0)){
                beginAuthoredLeap(AdvancedAttack.LUNGE,target,landing,1.0,10);return true;
            }
        }
        // Do not demand an entire straight runway: revalidate the actual next step.
        if(!runningSegment(position(),position().add(direction.scale(RUN_STEP))))return false;
        beginAdvanced((advancedSequence&1)==0?AdvancedAttack.LEFT:AdvancedAttack.RIGHT,target,target.position());
        return true;
    }
    private record LeapShortcut(Vec3 landing,double height,int flight,double span){}
    private static final double RUN_STEP=PursuerHuntRules.v9Step(true);
    private boolean blockedGround(Vec3 at){
        return !solidFloor(at)||!level().noCollision(this,getBoundingBox().move(at.subtract(position())));
    }
    private LeapShortcut probeShortcut(Vec3 destination,Vec3 direction){
        Vec3 from=position();double first=-1,last=-1;boolean bank=false;
        // Gap depth is deliberately never sampled: only the takeoff plane and far bank matter.
        int maxSamples=(int)Math.ceil(Math.min(24.0,Math.max(14.0,from.distanceTo(destination)+2.0))*4);
        for(int sample=1;sample<=maxSamples;sample++){
            double d=sample*0.25;
            if(first<0&&d>3.75)return null;
            Vec3 at=from.add(direction.scale(d));
            if(!loadedBody(at))return null;
            if(!solidFloor(at)){
                if(bank)return null;
                if(first<0)first=d;
                last=d;
                if(last-first+0.25>22.0)return null;
                continue;
            }
            if(first<0)continue;
            bank=true;
            if(!stableLanding(at))continue;
            if(at.distanceTo(destination)>=from.distanceTo(destination)-0.35)return null;
            int flight=Math.max(8,(int)Math.ceil(d/0.62));
            double arc=Math.max(1.45,d*0.15);
            for(double height:new double[]{arc,arc+0.6,arc+1.2})
                if(clearLeap(at,height))return new LeapShortcut(at,height,flight,last-first+0.25);
            if(d-last>getBbWidth()*0.5+1.5)return null;
        }
        return null;
    }
    private double shortcutSaving(LeapShortcut leap,Path path,Vec3 destination){
        double best=Double.NEGATIVE_INFINITY;
        Vec3 start=position(),previous=start;
        double walked=0;
        if(path!=null){
            int first=path.getNextNodeIndex(),end=Math.min(path.getNodeCount(),first+64);
            for(int i=first;i<end;i++){
                Vec3 node=path.getEntityPosAtNode(this,i);
                walked+=previous.distanceTo(node);previous=node;
                double join=leap.landing.distanceTo(node);
                if(join<=7.0&&Math.abs(leap.landing.y-node.y)<=0.12&&runningSegment(leap.landing,node))
                    best=Math.max(best,walked/RUN_STEP-(leap.flight+join/RUN_STEP));
            }
            if(best>0)return best;
            // A short local detour can have no node within the initial join radius.
            // Compare the same destination only if the onward leg is actually supported.
            double remaining=leap.landing.distanceTo(previous);
            if(path.canReach()&&end==path.getNodeCount()&&remaining<=12.0
                    &&Math.abs(previous.y-leap.landing.y)<=0.12&&runningSegment(leap.landing,previous))
                return Math.max(best,walked/RUN_STEP-(leap.flight+remaining/RUN_STEP));
            if(Double.isFinite(best))return best;
            // If the route immediately turns away from a verified crossing, prefer the
            // locally useful crossing. This is a bounded heuristic, not global A* optimality.
            if(first+1<end){
                Vec3 step=path.getEntityPosAtNode(this,first+1).subtract(start);
                Vec3 crossing=leap.landing.subtract(start);
                if(step.horizontalDistanceSqr()>0.01&&step.normalize().dot(crossing.normalize())<0.45
                        &&crossing.horizontalDistance()>=2.0)return 1.0;
            }
            if(path.canReach()||previous.distanceTo(destination)<=leap.landing.distanceTo(destination))return best;
        }
        double progress=start.distanceTo(destination)-leap.landing.distanceTo(destination);
        if(progress>=1.5)return Math.max(best,1.0+progress/RUN_STEP);
        return best;
    }
    private LeapShortcut probeRecoveryLeap(Vec3 destination,Vec3 direction){
        Vec3 from=position();
        double initial=from.distanceTo(destination);
        if(direction.horizontalDistanceSqr()<0.01)direction=new Vec3(0,0,1);
        record Landing(Vec3 at,double score){}
        var options=new java.util.ArrayList<Landing>();
        var seen=new java.util.HashSet<BlockPos>();
        double reach=Math.min(24.0,Math.max(4.0,destination.subtract(from).horizontalDistance()+2.0));
        double verticalReach=Math.min(64.0,Math.max(12.0,Math.abs(destination.y-from.y)+8.0));
        for(double d=0.75;d<=reach;d+=1.0){
            for(double angle:new double[]{0,0.4,-0.4,0.85,-0.85,1.57,-1.57,3.14}){
                Vec3 probe=from.add(direction.yRot((float)angle).scale(d));
                int low=Math.max(level().getMinBuildHeight(),Mth.floor(from.y-verticalReach));
                int high=Math.min(level().getMaxBuildHeight()-3,Mth.floor(from.y+verticalReach));
                for(int y=low;y<=high;y++){
                    BlockPos q=BlockPos.containing(probe.x,y,probe.z);
                    if(!seen.add(q)||!level().hasChunkAt(q))continue;
                    Vec3 at=Vec3.atBottomCenterOf(q);
                    double travel=at.distanceTo(from),progress=initial-at.distanceTo(destination);
                    if(travel<1.4||at.subtract(from).horizontalDistance()>reach||Math.abs(at.y-from.y)>verticalReach||progress<0.5||!stableLanding(at))continue;
                    // A supported flat segment should be walked, never jumped.
                    if(Math.abs(at.y-from.y)<0.9&&runningSegment(from,at))continue;
                    options.add(new Landing(at,progress*2.0-travel*0.20-Math.abs(at.y-from.y)*0.12));
                }
            }
        }
        options.sort(java.util.Comparator.comparingDouble(Landing::score).reversed());
        int checked=0;
        for(var option:options){
            if(++checked>24)break;
            Vec3 at=option.at();
            double horizontal=at.subtract(from).horizontalDistance();
            double rise=Math.abs(at.y-from.y);
            double base=Math.max(1.25,Math.max(horizontal*0.16,rise*0.28+0.65));
            for(double height:at.y<from.y?new double[]{1.25,Math.max(2.0,horizontal*0.18),base,rise*0.55+1}:new double[]{base,base+1.0,base+3.0,rise*0.65+1.0}){
                if(!clearLeap(at,height))continue;
                int flight=Math.max(10,(int)Math.ceil(Math.max(horizontal/0.55,(rise+height*4)/0.65)));
                return new LeapShortcut(at,height,flight,Math.max(1.0,horizontal));
            }
        }
        return null;
    }
    private boolean directTerrainObstruction(Vec3 destination){
        Vec3 delta=destination.subtract(position());
        if(delta.horizontalDistanceSqr()<0.04)return Math.abs(delta.y)>2;
        Vec3 dir=new Vec3(delta.x,0,delta.z).normalize();
        double range=Math.min(3.0,delta.horizontalDistance());
        for(double d=0.5;d<=range;d+=0.5){
            Vec3 at=position().add(dir.scale(d));
            if(!loadedBody(at))return false;
            var box=getBoundingBox().move(at.subtract(position()));
            // Collision shapes detect fences, walls and other non-full blocks as well.
            if(!level().noCollision(this,box.move(0,1.05,0)))return true;
            if(!solidFloor(at)&&Math.abs(delta.y)>2)return true;
        }
        return false;
    }
    private boolean tryGapLeap(Vec3 destination){
        if(!mobilityReady()||tickCount<nextGapProbe)return false;
        nextGapProbe=tickCount+40;
        if(!stableLanding(position()))return false;
        Vec3 toward=destination.subtract(position());
        if(toward.horizontalDistance()<1.5&&Math.abs(toward.y)<1.25)return false;
        Vec3 direction=new Vec3(toward.x,0,toward.z).normalize();
        // Prefer direct and cardinal crossings; include small angular variations.
        Vec3[] probes={direction,new Vec3(Math.signum(toward.x),0,0),new Vec3(0,0,Math.signum(toward.z)),
            direction.yRot(0.30f),direction.yRot(-0.30f)};
        java.util.ArrayList<LeapShortcut> candidates=new java.util.ArrayList<>(5);
        for(Vec3 dir:probes){
            if(dir.horizontalDistanceSqr()<0.5)continue;
            var candidate=probeShortcut(destination,dir);
            if(candidate!=null)candidates.add(candidate);
        }
        Path ordinary=huntRoute(destination);
        // On an obstructed or stalled route, consider changes of elevation as well as gaps.
        boolean terrainNeed=directTerrainObstruction(destination)||Math.abs(toward.y)>3.0;
        if(ordinary==null||!ordinary.canReach()||roamStall>=8||terrainNeed){
            LeapShortcut recovery=probeRecoveryLeap(destination,direction);
            if(recovery!=null)candidates.add(recovery);
        }
        if(candidates.isEmpty())return false;
        LeapShortcut best=null;double saving=ordinary!=null&&ordinary.canReach()&&!terrainNeed?12.0:0.0;
        for(var candidate:candidates){
            double score=shortcutSaving(candidate,ordinary,destination);
            // A verified direct crossing remains useful even when vanilla proposes a descent.
            if((ordinary==null||!ordinary.canReach()||terrainNeed)&&candidate.span>=1.0&&candidate.landing.distanceTo(destination)<position().distanceTo(destination)-0.75)
                score=Math.max(score,1.0+candidate.span);
            if(score>saving){saving=score;best=candidate;}
        }
        if(best==null)return false;
        beginAuthoredLeap(AdvancedAttack.GAP,null,best.landing,best.height,best.flight);
        // Keep gap traversal responsive; never reset the optional flat-burst recovery.
        nextGapProbe=tickCount+best.flight+80;
        System.out.println("[WTY PURSUER] SHORTCUT span="+best.span+" routePreference="+saving);
        return true;
    }
    private boolean tryForwardBurst(Vec3 destination){
        if(!mobilityReady()||!runIntent||groundedRunTicks<BURST_RUN_TICKS
                ||getNavigation().isDone()||tickCount<nextBoostProbe)return false;
        Vec3 toward=destination.subtract(position());
        double distance=toward.horizontalDistance();
        // Only a long, nearly level route warrants a burst. The route, not a
        // player's position or visibility, owns the destination.
        if(distance<9.0||Math.abs(toward.y)>1.0)return false;
        nextBoostProbe=tickCount+12;
        Vec3 dir=new Vec3(toward.x,0,toward.z).normalize();
        double maxTravel=Math.min(7.0,distance-0.35);
        for(double travel=maxTravel;travel>=4.5;travel-=0.75){
            Vec3 landing=position().add(dir.scale(travel));
            if(!runningSegment(position(),landing)||!clearLeap(landing,1.25))continue;
            int flight=Mth.clamp((int)Math.ceil(travel/0.62),6,14);
            beginAuthoredLeap(AdvancedAttack.BOOST,null,landing,1.25,flight);
            System.out.println("[WTY PURSUER] FORWARD_BURST travel="+travel+" flight="+flight+" recovery="+BURST_RECOVERY_TICKS);
            return true;
        }
        return false;
    }
    private Vec3 navigationGoal, progressOrigin;
    private int navigationReplanAt, progressSince, progressNode=-1;
    private Path progressPath;
    private boolean lightBlockedMovement;
    private int unsupportedTicks;
    private boolean unsupportedBody(){return !onGround()&&!isInWater()&&!isInLava()&&level().noCollision(this,getBoundingBox().move(0,-0.12,0));}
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
            if(!PursuerLightRules.canMove(last,next,safe,PursuerAdaptation.repelThreshold()))return false;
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
        double limit=crawling()?0.20:stalking()&&!runIntent?0.10:PursuerHuntRules.v9Step(runIntent);
        double step=crawling()&&onGround()?Math.max(Math.min(horizontal,limit),Math.min(horizontal*1.7,limit)):Math.min(horizontal,limit);
        var path=getNavigation().getPath();
        if(onGround()&&!isInWater()&&!isInLava()&&!targeting()&&attackPose==0&&horizontal>0.008
                &&path!=null&&!getNavigation().isDone()&&path.getNextNodeIndex()<path.getNodeCount()){
            Vec3 offset=path.getEntityPosAtNode(this,path.getNextNodeIndex()).subtract(position());
            if(offset.x*motion.x+offset.z*motion.z>0)
                step=Math.min(step,offset.horizontalDistance());
        }
        double factor=step/horizontal;
        return new Vec3(motion.x*factor,motion.y,motion.z*factor);
    }
    @Override public void move(MoverType type,Vec3 movement){
        if(!level().isClientSide&&comparisonPreview())return;
        if(!level().isClientSide&&lightMode==3&&!repelling()&&!transforming()){
            if(movement.y<0)super.move(type,new Vec3(0,movement.y,0));
            return;
        }
        if(!level().isClientSide&&type==MoverType.SELF&&(lightMode==2||lightMode==5)){super.move(type,new Vec3(0,movement.y,0));return;}
        if(!level().isClientSide&&type==MoverType.SELF&&mobilePose()&&!authoredMotion)
            movement=new Vec3(0,leapFrom!=null?0:movement.y,0);
        if(!level().isClientSide&&type==MoverType.SELF&&v9Preview()&&!authoredMotion&&!repelling()&&!transforming())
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
        if(!observing()&&tickCount>=nextObservation&&tickCount%10==0)observeNight(owner);
        if(observing()&&distance>=5&&distance<=18){
            holdPosition();
            getLookControl().setLookAt(observationPoint.x,observationPoint.y,observationPoint.z,12,10);
            return;
        }
        observationPoint=null;
        if(roamGoal!=null&&!getNavigation().isDone()&&roamStall<8
                &&roamGoal.subtract(anchor).horizontalDistance()<=20
                &&(distance>=5||roamGoal.distanceToSqr(anchor)>position().distanceToSqr(anchor))&&darkPath(getNavigation().getPath(),2))return;
        getNavigation().stop();roamGoal=null;
        if(tickCount<roamRetry)return;
        roamRetry=tickCount+4;
        int attempts=0;
        orbit: for(int i=0;i<8;i++){
            double angle=nightOrbitAngle+(0.55+i*0.65);
            double radius=8+(nightOrbitStep%3)*2;
            BlockPos base=BlockPos.containing(anchor.add(Math.cos(angle)*radius,0,Math.sin(angle)*radius));
            for(int dy:new int[]{0,-1,1,-2,2,-3,3}){
                var q=base.above(dy);
                if(!level().hasChunkAt(q)||!level().hasChunkAt(q.below())||!level().getBlockState(q.below()).isSolidRender(level(),q.below()))continue;
                Vec3 point=Vec3.atBottomCenterOf(q);
                if(!NocturnalPresenceRules.orbitDistance(point.subtract(anchor).horizontalDistance())||position().distanceToSqr(point)<4)continue;
                if(++attempts>6)break orbit;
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
    private void clearBoundary(){
        boundaryAge=nextBoundaryRoute=0;boundaryAnchor=lastBoundaryGoal=null;lastBoundaryPosition=null;
        stalledTicks=failedLightEscapes=edgeRetry=0;settledLight=-1;
        lightMode(0);
    }
    private void abandon(){
        clearBoundary();targetMemory.clear();attention.clear();heard=null;heardPlayer=focusedPlayer=null;resetSearch();nextHuntRoute=0;
        entityData.set(VISUAL_CONFIRMED,false);entityData.set(INVESTIGATING,false);eyeGrace=0;entityData.set(EYE_LEVEL,0);
        getNavigation().stop();setRunIntent(false);ignoreUntil=tickCount+(acousticOnly()?200:20);roamGoal=null;roamRetry=tickCount+4;
        if(natural)discard();
    }
    public boolean crawling(){return entityData.get(CRAWLING);}
    private int crawlUntil;
    private boolean standingRoom(Vec3 at){
        double scale=getScale(), half=0.8*scale;
        var box=new net.minecraft.world.phys.AABB(at.x-half,at.y,at.z-half,at.x+half,at.y+3.5*scale,at.z+half);
        return level().noCollision(this,box);
    }
    private void crawl(boolean value){
        if(crawling()==value)return;
        if(value){lowerPosture();setRunIntent(false);crawlUntil=tickCount+20;}
        entityData.set(CRAWLING,value);
    }
    private Path createCrawlAwarePath(BlockPos goal){
        var nav=getNavigation();
        Path normal=nav.createPath(goal,0);
        if(!v9Preview()||crawling()||attackPose>0||lightMode==5||repelling()||transforming()||normal!=null&&normal.canReach())return normal;
        crawl(true);
        // The node evaluator snapshots the actual entity dimensions when constructing a path.
        nav.stop();
        Path low=nav.createPath(goal,0);
        if(low!=null&&low.canReach()&&darkPath(low))return low;
        if(standingRoom(position()))crawl(false);
        return normal;
    }
    private void updateCrawl(){
        if(!crawling())return;
        if(tickCount<crawlUntil||!standingRoom(position()))return;
        Path path=getNavigation().getPath();
        if(path!=null&&!path.isDone()){
            for(int i=path.getNextNodeIndex();i<path.getNodeCount();i++)
                if(!standingRoom(path.getEntityPosAtNode(this,i)))return;
        }
        crawl(false);
    }
    private Path route(Vec3 target){
        if(!inside(target)||!level().hasChunkAt(BlockPos.containing(target)))return null;
        if(bodyLight(target)>tolerance())return null;
        var path=createCrawlAwarePath(BlockPos.containing(target.x,target.y,target.z));
        if(path==null||!path.canReach())return null;
        if(failedWaypoint!=null&&tickCount<avoidUntil){
            for(int i=path.getNextNodeIndex();i<Math.min(path.getNodeCount(),path.getNextNodeIndex()+3);i++)
                if(path.getEntityPosAtNode(this,i).distanceToSqr(failedWaypoint)<0.25)return null;
        }
        if(!darkPath(path))return null;
        return path;
    }
    /** A hunt may use a useful partial route or approach a bright/unreachable target
     * from a reachable edge. All actual movement still obeys the light and collision rules. */
    private Path huntRoute(Vec3 target){
        if(!inside(target)||!level().hasChunkAt(BlockPos.containing(target)))return null;
        int safe=tolerance();
        double initial=position().distanceTo(target);
        Path direct=createCrawlAwarePath(BlockPos.containing(target));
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
                Path path=createCrawlAwarePath(at);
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
        if(failedWaypoint!=null&&tickCount<avoidUntil){
            for(int i=path.getNextNodeIndex();i<Math.min(path.getNodeCount(),path.getNextNodeIndex()+3);i++)
                if(path.getEntityPosAtNode(this,i).distanceToSqr(failedWaypoint)<0.25)return false;
        }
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
                int rank=light;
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
        if(bodyLight(position())>tolerance()){relocateEdge(anchor);return;}
        holdPosition();lightMode(2);faceBoundary(anchor);
        settledLight=bodyLight(position());edgeRetry=0;
    }
    private void beginCorneredExit(Vec3 anchor){
        if(lightMode==3||repelling()||transforming())return;
        lowerPosture();
        holdPosition();faceBoundary(anchor);
        entityData.set(TARGET_AGE,-1);entityData.set(INVESTIGATING,false);
        cancelStrike();
        attention.clear();lightMode(3);
        // Terminal presentation owns the body; liquid motion and further decisions cannot interrupt it.
        setNoAi(true);setInvulnerable(true);setNoGravity(false);
        setDeltaMovement(0,Math.min(0,getDeltaMovement().y),0);clearFire();
        System.out.println("[WTY PURSUER] CORNERED -> ROAR -> EXIT");
    }
    private void tickCorneredExit(ServerLevel server){
        holdPosition();setNoGravity(false);clearFire();
        if(unsupportedBody())super.move(MoverType.SELF,new Vec3(0,-0.24,0));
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
        if(bodyLight(position())>tolerance()){beginCorneredExit(anchor);return false;}
        settleAtEdge(anchor);edgeRetry=20;
        return false;
    }
    private void faceBoundary(Vec3 point){
        Vec3 delta=point.subtract(position());
        if(delta.horizontalDistanceSqr()<0.0001)return;
        float yaw=(float)Math.toDegrees(Math.atan2(-delta.x,delta.z));
        setYRot(yaw);setYBodyRot(yaw);setYHeadRot(yaw);
    }
    /** The light boundary is interruptible. A safe known destination takes precedence
     * over an ongoing retreat or wait, but never over the physical LIGHT REPEL. */
    private boolean resumeFromBoundary(ServerPlayer target,Vec3 anchor){
        var evidence=targetMemory.current(tickCount);
        int safe=tolerance(),own=bodyLight(position());
        int destinationLight=target!=null?playerLight(target):lightAt(anchor);
        if(!PursuerLightRules.canResumeHunt(evidence!=null,own,destinationLight,safe))return false;
        boolean inReach=target!=null&&(v9Preview()?swipeReach(target,false):PursuerHuntRules.attack(
                target.position().subtract(position()).horizontalDistance(),target.getY()-getY(),true));
        boolean atEvidence=target==null&&position().distanceTo(anchor)<=1.1;
        if(!inReach&&!atEvidence&&tickCount<nextBoundaryRoute&&lastBoundaryGoal!=null
                &&lastBoundaryGoal.distanceToSqr(anchor)<1)return false;
        Path path=inReach||atEvidence?null:huntRoute(anchor);
        if(path==null&&!atEvidence&&!inReach){
            nextBoundaryRoute=tickCount+4;
            lastBoundaryGoal=anchor;
            return false;
        }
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
        if(bodyLight(position())>tolerance()&&lightMode==2){relocateEdge(anchor);return;}
        if(lightMode!=0&&resumeFromBoundary(target,anchor))return;
        if(lightMode==0){
            holdPosition();entityData.set(TARGET_AGE,-1);
            cancelStrike();entityData.set(INVESTIGATING,false);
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
        if(PursuerLightRules.shouldDepart(boundaryAge,PursuerAdaptation.boundaryTicks(),targetMemory.active(tickCount))){
            lightMode(4);lastBoundaryPosition=position();stalledTicks=0;
            if(!chooseBoundaryPoint(anchor,true)){
                if(bodyLight(position())>tolerance())beginCorneredExit(anchor);else abandon();
            }
        }
    }
    private boolean navigate(Vec3 destination,double speed){
        boolean active=roamGoal==null&&!getNavigation().isDone()&&darkPath(getNavigation().getPath(),2);
        if(active&&(tickCount<navigationReplanAt||navigationGoal!=null&&navigationGoal.distanceToSqr(destination)<2.25))return true;
        if(tickCount<nextHuntRoute||tickCount<navigationReplanAt)return active;
        navigationReplanAt=tickCount+15;
        Path path=huntRoute(destination);
        if(path!=null&&getNavigation().moveTo(path,speed)){
            navigationGoal=destination;roamGoal=null;routeFailures=0;return true;
        }
        if(active)return true;
        nextHuntRoute=tickCount+20;
        holdPosition();return false;
    }
    private void pursueOrWait(Vec3 destination){
        if(tickCount>=nextGapProbe&&directTerrainObstruction(destination)&&tryRouteLeap(destination,false))return;
        boolean walking=navigate(destination,PursuerHuntRules.RUN_SPEED);
        if(walking){setRunIntent(true);return;}
        if(tryRouteLeap(destination,false))return;
        if(playerLightBlocked(destination)){
            boundary(destination);return;
        }
        if(tickCount<nextHuntRoute&&tickCount<navigationReplanAt)return;
        entityData.set(INVESTIGATING,true);
        if(++routeFailures>=3){searchAroundEvidence(destination);routeFailures=0;}
    }
    private boolean playerLightBlocked(Vec3 destination){return lightAt(destination)>tolerance();}
    String diagnostics(){
        var evidence=targetMemory.current(tickCount);
        String state=repelling()?"REPEL":transforming()?"MORPH":silenceIntro()?"INTRO":
            lightMode!=0?"LIGHT "+lightMode:nightPatrol()?(observing()?"OBSERVE":"ORBIT"):
            attackPose>0?"SWIPE":uprightStage()>0?"STAND":searchAnchor!=null||acousticSearchSince>=0?"SEARCH":
            targeting()?"TARGET":evidence==null?"PATROL":visualConfirmed()?"PURSUE":"INVESTIGATE";
        return state+" acoustic="+acousticOnly()+" stalk="+stalking()+" light="+bodyLight(position())+"/"+tolerance()
            +" evidence="+(evidence==null?"-":evidence.sense()+"@"+(tickCount-evidence.tick()))
            +" attack="+advancedAttack()+" swipeRemaining="+attackPose+" stall="+roamStall+" route="+!getNavigation().isDone();
    }
    // Operator probes use the normal checks and never read microphone data.
    boolean diagnose(ServerPlayer player,String action){
        if(repelling()||transforming()||silenceIntro()||lightMode!=0||attackPose>0)return false;
        if(nightPatrol()){
            if(!action.equals("observe")||!player.getUUID().equals(nightOwner))return false;
            nextObservation=tickCount;
            return observeNight(player);
        }
        ensureBounds();
        if(!inside(player.position()))return false;
        if(action.equals("noise")){
            if(acousticOnly()){
                hearAcoustic(player.position(),null,85);
                return soundCandidates.containsKey(player.blockPosition());
            }
            hear(player.position(),null);
            return heard!=null&&heard.equals(player.position());
        }
        if(action.equals("route"))return reachableNoise(player.position());
        if(acousticOnly())return false;
        switch(action){
            case "patrol","stand" -> {
                if(action.equals("stand")&&(!v9Preview()||!onGround()||bodyLight(position())>PursuerAdaptation.tolerance(player.serverLevel())
                        ||!level().noCollision(this,getBoundingBox().expandTowards(0,uprightStage()==0?0.85:0,0))))return false;
                clearHuntEvidence();lowerPosture();focusedPlayer=null;everEngaged=false;
                entityData.set(VISUAL_CONFIRMED,false);updateEyes(false);
                if(action.equals("stand")){
                    uprightCooldown=0;
                    if(!idlePosture())return false;
                    ignoreUntil=tickCount+96;
                }else{
                    ignoreUntil=tickCount+60;uprightCooldown=60;patrol();
                }
                return true;
            }
            case "search" -> {
                if(targeting())return false;
                var evidence=targetMemory.current(tickCount);
                if(evidence==null||visiblePlayer(resolve(evidence.player())))return false;
                searchAroundEvidence(evidence.position());return true;
            }
            case "sight","swipe" -> {
                if(!sensors.acquire(player,this::eligibleTarget))return false;
                if(action.equals("swipe")){
                    if(!v9Preview()||attackDelay>0||!swipeReach(player,false)
                        ||!PursuerLightRules.canAttack(bodyLight(position()),playerLight(player),tolerance())
                        ||!turnForStrike(player.position()))return false;
                    rememberSight(player);attention.resumePursuit();entityData.set(TARGET_AGE,-1);
                    startStrike(player);
                }else{
                    rememberSight(player);attention.clear();visualReactionCooldown=eyeGrace=0;
                    entityData.set(TARGET_AGE,-1);
                }
                ignoreUntil=tickCount;
                return true;
            }
            default -> {return false;}
        }
    }
    private boolean discoveryWitnessValid(ServerPlayer p){
        if(p==null||p.serverLevel()!=level()||!eligibleTarget(p)||p.distanceToSqr(this)>144||!p.hasLineOfSight(this))return false;
        Vec3 dir=position().add(0,1.2,0).subtract(p.getEyePosition());
        if(dir.normalize().dot(p.getLookAngle())<0.50)return false;
        int light=playerLight(p);
        return light>PursuerAdaptation.tolerance(p.serverLevel())&&
            wasthatyou.darkness.LightPlacement.torchReaches(p.serverLevel(),p.blockPosition(),BlockPos.containing(p.getEyePosition()),Math.min(light,2));
    }
    private void stopDiscovery(){
        discoveryWitness=null;discoveryAge=0;discoveryGoal=null;discoveryStart=null;discoveryLast=null;discoveryStall=0;discoveryApproachAge=0;discoveryRetry=tickCount+240;
        clearBoundary();holdPosition();setNoAi(false);
    }
    private void beginDiscoveryClip(ServerPlayer witness){
        if(crawling()&&!standingRoom(position())){stopDiscovery();return;}
        if(crawling())crawl(false);
        cancelStrike();lowerPosture();holdPosition();faceBoundary(witness.position());
        clearHuntEvidence();setNoAi(true);lockedBodyYaw=yBodyRot;
        discoveryWitness=witness.getUUID();discoveryAge=0;discoveryGoal=null;
        entityData.set(TARGET_AGE,-1);entityData.set(INVESTIGATING,false);entityData.set(LOCOMOTION,0);
        lightMode(5);System.out.println("[WTY] DISCOVERY started at light "+bodyLight(position()));
    }
    private boolean tickDiscovery(ServerLevel world,int ownLight){
        if(lightMode==6){
            var witness=world.getServer().getPlayerList().getPlayer(discoveryWitness);
            if(!PursuerAdaptation.available(world)||!discoveryWitnessValid(witness)||ownLight>3||++discoveryApproachAge>100){
                stopDiscovery();return true;
            }
            if(discoveryGoal!=null&&position().distanceToSqr(discoveryGoal)<=0.64&&ownLight>=2&&onGround()){
                beginDiscoveryClip(witness);return true;
            }
            if(discoveryLast!=null&&position().distanceToSqr(discoveryLast)<0.0001)discoveryStall++;else discoveryStall=0;
            discoveryLast=position();
            if(getNavigation().isDone()||lightBlockedMovement||discoveryStall>=16){stopDiscovery();return true;}
            return true;
        }
        if(lightMode==5){
            var witness=world.getServer().getPlayerList().getPlayer(discoveryWitness);
            if(!PursuerAdaptation.available(world)||!discoveryWitnessValid(witness)||ownLight>3||unsupportedBody()){
                stopDiscovery();return true;
            }
            holdPosition();lockBody();entityData.set(LOCOMOTION,0);
            if(++discoveryAge>=DISCOVERY_TICKS){
                if(PursuerAdaptation.complete(world)){
                    wasthatyou.darkness.DarknessMilestones.award(witness,"adaptation");
                    System.out.println("[WTY] DISCOVERY completed; persistent tolerance="+PursuerAdaptation.tolerance(world));
                }
                stopDiscovery();
                clearHuntEvidence();ignoreUntil=tickCount+40;
            }
            return true;
        }
        if(tickCount<discoveryRetry||tickCount%10!=0||acousticOnly()||nightPatrol()||!v9Preview()
            ||attackPose>0||ownLight>3||!onGround()||!PursuerAdaptation.available(world))return false;
        for(ServerPlayer witness:world.players()){
            if(!discoveryWitnessValid(witness))continue;
            cancelStrike();lowerPosture();holdPosition();clearHuntEvidence();clearBoundary();setNoAi(false);
            entityData.set(TARGET_AGE,-1);entityData.set(INVESTIGATING,false);
            discoveryWitness=witness.getUUID();discoveryApproachAge=0;discoveryStart=position();discoveryLast=position();discoveryStall=0;
            lightMode(6);
            Vec3 origin=position();
            var candidates=new java.util.ArrayList<Vec3>();
            var center=blockPosition();
            for(int dx=-6;dx<=6;dx++)for(int dz=-6;dz<=6;dz++)for(int dy=-1;dy<=1;dy++){
                var q=center.offset(dx,dy,dz);
                if(!level().hasChunkAt(q)||!level().getBlockState(q.below()).isSolidRender(level(),q.below()))continue;
                var at=Vec3.atBottomCenterOf(q);
                if(!inside(at)||at.distanceToSqr(witness.position())>=origin.distanceToSqr(witness.position())||bodyLight(at)!=3)continue;
                if(!level().noCollision(this,getBoundingBox().move(at.subtract(origin))))continue;
                candidates.add(at);
            }
            candidates.sort(java.util.Comparator.comparingDouble((Vec3 at)->at.distanceToSqr(witness.position())+origin.distanceToSqr(at)*0.35));
            int attempts=0;
            for(Vec3 at:candidates){
                if(++attempts>12)break;
                var path=route(at);
                if(path!=null&&getNavigation().moveTo(path,0.8)){
                    discoveryGoal=at;setRunIntent(false);return true;
                }
            }
            stopDiscovery();return true;
        }
        return false;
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
            if(lightMode==5){holdPosition();lockBody();}
            else if(lightMode==6){if(!getNavigation().isDone()&&!darkPath(getNavigation().getPath(),2))getNavigation().stop();}
            else if(lightMode==2||lightMode==3||uprightStage()>0||silenceIntro())holdPosition();
            else if(targeting())lockBody();
            else if(attackPose>0&&!mobilePose()){lockBody();holdPosition();}
            else if(!getNavigation().isDone()&&!darkPath(getNavigation().getPath(),2))getNavigation().stop();
        }
        if(server){lightBlockedMovement=false;setSprinting(false);if(mobilePose()&&leapFrom!=null)setDeltaMovement(Vec3.ZERO);
            if(!repelling()&&!transforming()&&leapFrom==null&&isNoGravity())setNoGravity(false);
        }
        Vec3 before=position();
        super.tick();
        if(!server)return;
        updateHeadDirection();
        double horizontalMotion=position().subtract(before).horizontalDistance();
        // Count actual ordinary ground travel, not an attack animation or an
        // authored leap. Idle, patrol, targeting and light reactions reset it.
        if(runIntent&&attackPose==0&&leapFrom==null&&onGround()
                &&!getNavigation().isDone()&&!targeting()&&!repelling()&&!transforming()
                &&lightMode==0&&uprightStage()==0&&!silenceIntro()&&horizontalMotion>0.03)
            groundedRunTicks=Math.min(BURST_RUN_TICKS,groundedRunTicks+1);
        else groundedRunTicks=0;
        entityData.set(LOCOMOTION,horizontalMotion>0.008&&!targeting()&&!repelling()&&!transforming()?(runIntent?2:1):0);
        if(visualReactionCooldown>0)visualReactionCooldown--;
        if(!ManifestationController.owns(this)){discard();return;}
        if(transforming()){
            setDeltaMovement(Vec3.ZERO);getNavigation().stop();
            int age=morphAge()+1;
            if(age>=(v9Preview()?TEASER_PREVIEW_END:MORPH_PREVIEW_END)){discard();return;}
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
        // Gravity is physical, not a voluntary step into light. Land before choosing an escape route.
        if(unsupportedBody()&&leapFrom==null){
            if(lightMode==5||lightMode==6)stopDiscovery();
            cancelStrike();lowerPosture();holdPosition();setNoGravity(false);setNoAi(false);
            entityData.set(TARGET_AGE,-1);
            super.move(MoverType.SELF,new Vec3(0,-0.20,0));
            if(++unsupportedTicks>=40){beginCorneredExit(position());unsupportedTicks=0;}
            return;
        }
        unsupportedTicks=0;
        updateCrawl();
        int safe=tolerance();
        int ownLight=bodyLight(position());
        // Actual lava immersion is a trapped-body exit, not the scripted LIGHT REPEL.
        if(PursuerLightRules.cornered(isInLava()||level().getFluidState(blockPosition()).is(net.minecraft.tags.FluidTags.LAVA),ownLight,safe,0)){
            beginCorneredExit(boundaryAnchor!=null?boundaryAnchor:heard!=null?heard:position());
            return;
        }
        if(nightPatrol()){
            if(ownLight>safe||lightMode!=0){
                if(towerGrip||advancedAttack()!=AdvancedAttack.NONE||leapFrom!=null)cancelStrike();
                if(ownLight<=safe){clearBoundary();holdPosition();return;}
                boundary(boundaryAnchor!=null?boundaryAnchor:position());return;
            }
            tickNightPatrol();return;
        }
        repelLightTicks=PursuerLightRules.directlyRepelled(ownLight,PursuerAdaptation.repelThreshold())?repelLightTicks+1:0;
        if(repelLightTicks>=3){
            wasthatyou.darkness.LightPlacement.awardPhysicalRepel((ServerLevel)level(),blockPosition(),BlockPos.containing(getX(),getY()+1,getZ()),PursuerAdaptation.repelThreshold());
            beginRepulsion(null,true);return;
        }
        if(tickDiscovery((ServerLevel)level(),ownLight))return;
        if(ownLight>safe&&lightMode==2){relocateEdge(boundaryAnchor!=null?boundaryAnchor:position());return;}
        entityData.set(V9_STALKING,v9Preview()&&!acousticOnly()&&!runIntent&&!visualConfirmed()&&ownLight==0&&!level().canSeeSky(blockPosition()));
        // Existing event-based hearing remains authoritative for actions. Supplement footsteps
        // in normal roaming only; the special acoustic encounter keeps its original rules.
        if(!acousticOnly()&&!visualConfirmed()&&tickCount>=ignoreUntil&&tickCount%PursuerHuntRules.HEARING_SAMPLE_TICKS==0){
            var step=sensors.walkingSound(this::eligibleHearingTarget);
            if(step!=null)hearWorldSound(step.position(),step.player());
        }
        safe=tolerance();
        if(lightMode!=0||ownLight>safe){
            if(towerGrip||advancedAttack()!=AdvancedAttack.NONE||leapFrom!=null)cancelStrike();
            boundary(boundaryAnchor!=null?boundaryAnchor:heard==null?position():heard);return;
        }
        if(lightBlockedMovement){getNavigation().stop();setRunIntent(false);repath=0;navigationGoal=null;navigationReplanAt=tickCount+8;}
        if(attackDelay>0)attackDelay--;
        if(attackPose>0){
            attackPose--;entityData.set(ATTACK_POSE,attackPose);
            var style=advancedAttack();
            if(!style.mobile()){holdPosition();lockBody();}
            if(style!=AdvancedAttack.NONE){
                boolean inFlight=leapFrom!=null;
                if(!advanceAuthoredLeap())return;
                if(style.runningSwipe()&&!advanceRunningSwipe())return;
                int age=style.duration-attackPose;
                if(style.runningSwipe()){
                    // One validated contact per clip; no separate cooldown and no stationary wind-down.
                    if(age>=3&&pendingAttack!=null&&resolveLiving(pendingAttack) instanceof ServerPlayer p
                            &&visiblePlayer(p)&&swipeReach(p,true))advancedImpact(style,true);
                }else if(style.tower())tickTowerGrip(style,age);
                else if(pendingAttack!=null&&(age==style.impact||style.second>0&&age==style.second))
                    advancedImpact(style,style.second==0||age==style.second);
                if(style.mobile()&&(attackPose==0||inFlight&&leapFrom==null)){
                    if(style==AdvancedAttack.LUNGE&&inFlight&&leapFrom==null&&pendingAttack!=null)advancedImpact(style,true);
                    finishMobilePose();return;
                }
                if(attackPose==0){clearTowerGrip();endAuthoredLeap();pendingAttack=null;entityData.set(ADVANCED_ATTACK,0);}
            }else if(v9Preview()&&PursuerHuntRules.impact(attackPose)&&pendingAttack!=null)resolveStrike();
            if(acousticOnly()){selectAcousticNoise();entityData.set(VISUAL_CONFIRMED,false);updateEyes(false);return;}
            var seen=senseTarget();
            boolean stillVisible=seen!=null;
            if(stillVisible)rememberSight(seen);
            entityData.set(VISUAL_CONFIRMED,stillVisible);updateEyes(stillVisible);
            return;
        }
        updateRoamMotion();
        if(!acousticOnly()&&retaliateMob())return;
        if(acousticOnly()){tickAcousticHunt();return;}
        boolean wasTargeting=targeting();
        ServerPlayer candidate=tickCount>=ignoreUntil?senseTarget():null;
        boolean confirmed=candidate!=null;
        boolean allowReaction=eyeGrace==0&&visualReactionCooldown==0&&!wasTargeting;
        entityData.set(VISUAL_CONFIRMED,confirmed);updateEyes(confirmed);
        if(confirmed){
            rememberSight(candidate);
            if(tickCount%20==0)PresenceMemory.get((ServerLevel)level()).observe(this,candidate,PresenceRules.mayLearn(PursuerAdaptation.day((ServerLevel)level())));
        }else focusedPlayer=null;
        var phase=attention.decideNormal(targetMemory.active(tickCount),confirmed,allowReaction);
        entityData.set(INVESTIGATING,!confirmed&&phase!=PursuerAttention.Phase.PATROL);
        if(phase==PursuerAttention.Phase.TARGET){
            if(!wasTargeting){
                lockedBodyYaw=yBodyRot;visualReactionCooldown=45;
            }
            lockBody();entityData.set(TARGET_AGE,attention.targetAge());updateHeadDirection();return;
        }
        if(wasTargeting){entityData.set(TARGET_AGE,-1);setNoAi(false);repath=0;}
        if(phase==PursuerAttention.Phase.PATROL){
            if(everEngaged||heard!=null){
                // Expired evidence ends the hunt, not the manifestation.
                clearHuntEvidence();focusedPlayer=null;everEngaged=false;
            }
            entityData.set(INVESTIGATING,false);
            // Ordinary idle time is no longer a despawn condition. The existing
            // owner/region retention, light exits and special events still apply.
            if(idlePosture())return;
            patrol();return;
        }
        var evidence=targetMemory.current(tickCount);
        heard=evidence.position();heardPlayer=evidence.player();
        if(heard==null){patrol();return;}

        if(confirmed){
            ServerPlayer target=candidate;
            safe=tolerance();
            int targetLight=playerLight(target);
            getLookControl().setLookAt(target,30,30);aimHeadAt(target.getEyePosition());
            double horizontal=target.position().subtract(position()).horizontalDistance();
            boolean inReach=v9Preview()?swipeReach(target,false):PursuerHuntRules.attack(horizontal,target.getY()-getY(),true);
            if(v9Preview()){
                // Ordinary pursuit never falls back to a stationary swipe or bite.
                if(!tryAdvancedPursuit(target))pursueOrWait(heard);
            }else if(inReach&&PursuerLightRules.canAttack(ownLight,targetLight,safe)){
                if(attackDelay==0&&turnForStrike(target.position()))startStrike(target);
                else holdPosition();
            }else pursueOrWait(heard);
            return;
        }
        // Lost visual contact: investigate the last actual sample, not the live position through a wall.
        double distance=position().distanceTo(heard);
        getLookControl().setLookAt(heard.x,heard.y,heard.z,25,25);
        if(distance<=1.1||searchAnchor!=null)searchAroundEvidence(heard);
        else pursueOrWait(heard);
    }
}
