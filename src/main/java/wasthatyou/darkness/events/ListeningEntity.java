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
import net.minecraft.world.entity.ai.control.MoveControl;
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
    private static final int V9_SWIPE_TICKS=PursuerHuntRules.SWIPE_TICKS;
    private static final int V10_SWIPE_TICKS=37;
    private int authoredSwipeTicks(){return PursuerV9Assets.v10Animations()?V10_SWIPE_TICKS:V9_SWIPE_TICKS;}
    private boolean authoredSwipeImpact(){return PursuerV9Assets.v10Animations()?attackPose==V10_SWIPE_TICKS-PursuerHuntRules.IMPACT_TICK:PursuerHuntRules.impact(attackPose);}
    private static final RawAnimation V9_STALK=RawAnimation.begin().thenLoop("animation.pursuer.true_darkness_stalk");
    private static final RawAnimation V9_REPEL_DARK=RawAnimation.begin().thenPlayAndHold("animation.pursuer.light_repel_true_darkness");
    private static final RawAnimation V9_STAND_UP=RawAnimation.begin().thenPlayAndHold("animation.pursuer.stand_up");
    private static final RawAnimation V9_STAND_IDLE=RawAnimation.begin().thenLoop("animation.pursuer.stand_idle");
    private static final RawAnimation V9_STAND_DOWN=RawAnimation.begin().thenPlayAndHold("animation.pursuer.stand_down");
    private static final RawAnimation V9_MORPH=RawAnimation.begin().thenPlay("animation.pursuer.stand_up").thenPlayAndHold("animation.pursuer.stand_idle");
    private static final RawAnimation[] TRAVERSAL_CLIPS=new RawAnimation[PursuerAnimationCatalog.COUNT+1];
    static {
        for(int id=1;id<TRAVERSAL_CLIPS.length;id++){
            String name="animation.pursuer."+PursuerAnimationCatalog.name(id);
            TRAVERSAL_CLIPS[id]=PursuerAnimationCatalog.loops(id)?
                    RawAnimation.begin().thenLoop(name):RawAnimation.begin().thenPlayAndHold(name);
        }
    }
    private static RawAnimation authoredClip(String name){return TRAVERSAL_CLIPS[PursuerAnimationCatalog.id(name)];}
    public static final int MORPH_END=104, MORPH_PREVIEW_END=304;
    @Override public AnimatableInstanceCache getAnimatableInstanceCache(){return geoCache;}
    @Override public void registerControllers(AnimatableManager.ControllerRegistrar controllers){
        controllers.add(new PursuerMobilityController(this,state->{
            var mobility=(PursuerMobilityController)state.getController();
            // Fixed rate per clip avoids jumping the GeckoLib clock when speed fluctuates.
            mobility.setAnimationSpeed(1.0);
            state.getController().transitionLength(repelling()||traversalPose()||v9Preview()&&attackPoseTicks()>0?0:3);
            if(grabScene()>0){
                mobility.transitionLength(grabScene()==PostGrab.HIGH?0:2);
                return state.setAndContinue(TRAVERSAL_CLIPS[grabScene()]);
            }
            if(comparisonPreview()){
                int clip=entityData.get(TRAVERSAL_PREVIEW);
                if(clip>0&&clip<TRAVERSAL_CLIPS.length&&PursuerV9Assets.traversalAnimations()&&(clip<=9||PursuerV9Assets.fullAnimations()))
                    return state.setAndContinue(TRAVERSAL_CLIPS[clip]);
                return state.setAndContinue(v10Model()?mobility.preview(IDLE):IDLE);
            }
            if(transforming())return state.setAndContinue(v9Preview()?V9_MORPH:MORPH);
            if(repelling())return state.setAndContinue(v9DarkRepel()?V9_REPEL_DARK:REPEL);
            if(lightRoaring()&&entityData.get(TERMINAL_VANISH)&&PursuerV9Assets.fullAnimations())return state.setAndContinue(authoredClip("shadow_vanish"));
            if(lightRoaring()||silenceIntro())return state.setAndContinue(ROAR);
            if(lightFleeing()&&entityData.get(LOCOMOTION)>0){
                if(v10Model())mobility.setAnimationSpeed(PursuerMotionPolicy.RUN_RATE);
                return state.setAndContinue(RUN);
            }
            if(entityData.get(LIGHT_BEHAVIOR)>0)return state.setAndContinue(IDLE);
            if(v9Preview()&&uprightStage()>0)return state.setAndContinue(uprightStage()==1?V9_STAND_UP:uprightStage()==2?V9_STAND_IDLE:V9_STAND_DOWN);
            if(entityData.get(ATTACK_POSE)>0)return state.setAndContinue(v9Preview()?V9_SWIPE:ATTACK);
            if(PursuerV9Assets.traversalAnimations()&&traversalStage()>=PursuerTraversalRules.ENTER){
                int clip=traversalStage()-1;
                if((traversalStage()==PursuerTraversalRules.CRAWL||traversalStage()==PursuerTraversalRules.FAST)&&motionSpeed()<0.02f)
                    mobility.setAnimationSpeed(0.03);
                return state.setAndContinue(TRAVERSAL_CLIPS[clip]);
            }
            if(v10Model()&&PursuerV9Assets.fullAnimations()){
                if(testingLight())return state.setAndContinue(authoredClip("testing_light"));
                if(physicalAnimation()>0){
                    // The real physics owns movement; the selected authored pose follows it.
                    mobility.setAnimationSpeed(1.0);
                    return state.setAndContinue(TRAVERSAL_CLIPS[physicalAnimation()]);
                }
                if(!acousticOnly()&&targeting())return state.setAndContinue(authoredClip(visualConfirmed()?"idle_uneasy":"idle_curiosity"));
            }
            if(targeting())return state.setAndContinue(v9Preview()?IDLE:visualConfirmed()?TARGET:LISTEN);
            int locomotion=entityData.get(LOCOMOTION);
            if(v10Model()&&PursuerV9Assets.fullAnimations()){
                int clip=entityData.get(FERAL_CLIP);
                if(clip>0&&clip<TRAVERSAL_CLIPS.length)return state.setAndContinue(TRAVERSAL_CLIPS[clip]);
            }
            if(v10Model()&&!PursuerV9Assets.fullAnimations()&&level().isClientSide&&AUTO_FERAL_TRANSITIONS){
                RawAnimation contact=mobility.select(this,locomotion);
                if(contact!=null)return state.setAndContinue(contact);
            }
            if(locomotion>0){
                boolean showRun=locomotion==2&&(!v10Model()||!RUN_AS_WALK);
                if(v10Model())mobility.setAnimationSpeed(showRun?PursuerMotionPolicy.RUN_RATE:
                        stalking()?PursuerMotionPolicy.STALK_RATE:PursuerMotionPolicy.WALK_RATE);
                return state.setAndContinue(showRun?RUN:stalking()&&!PursuerV9Assets.fullAnimations()?V9_STALK:WALK);
            }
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
    private static final EntityDataAccessor<Integer> TRAVERSAL_STAGE=SynchedEntityData.defineId(ListeningEntity.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> TRAVERSAL_PREVIEW=SynchedEntityData.defineId(ListeningEntity.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> GRAB_FRAME=SynchedEntityData.defineId(ListeningEntity.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> GRAB_PLAYER=SynchedEntityData.defineId(ListeningEntity.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<org.joml.Vector3f> GRAB_OFFSET=SynchedEntityData.defineId(ListeningEntity.class,EntityDataSerializers.VECTOR3);
    private int lastGrab,grabReady;
    private Vec3 grabStart,grabSafe,grabBlend;
    private boolean grabRunning;
    public int grabScene(){return entityData.get(GRAB_FRAME)>>>8;}
    public int grabAge(){return entityData.get(GRAB_FRAME)&255;}
    public int grabPlayer(){return entityData.get(GRAB_PLAYER);}
    public Vec3 grabPoint(int part){
        Vec3 p=GrabAnchors.at(grabScene(),grabAge(),part);
        return position().add(GrabAnchors.worldLocal(p).yRot((float)-Math.toRadians(yBodyRot)));
    }
    private Vec3 grabPosition(){
        var p=entityData.get(GRAB_OFFSET);
        return position().add(p.x(),p.y(),p.z());
    }
    private void setGrabPosition(Vec3 at){
        Vec3 d=at.subtract(position());
        entityData.set(GRAB_OFFSET,new org.joml.Vector3f((float)d.x,(float)d.y,(float)d.z));
    }
    private Vec3 grip(net.minecraft.world.entity.Entity rider){
        Vec3 to=grabPoint(0).add(0,-rider.getBbHeight()*.57,0);
        if(grabScene()==PostGrab.HIGH){
            if(grabBlend==null){
                grabBlend=rider.position();
                towerContact=PostGrab.contact(grabBlend.y-getY(),rider.getBbHeight());
            }
            int elapsed=grabAge()-towerContact;
            // Pull sideways off the support before lowering the player.
            if(elapsed<=3){
                Vec3 at=grabBlend.lerp(to,Mth.clamp(elapsed/3.0,0,1));
                return new Vec3(at.x,Math.max(grabBlend.y,at.y),at.z);
            }
            return to;
        }
        return grabBlend!=null&&grabAge()<5?grabBlend.lerp(to,grabAge()/5.0):to;
    }
    private boolean room(net.minecraft.world.entity.Entity rider,Vec3 pos){
        var box=rider.getBoundingBox().move(pos.subtract(rider.position()));
        return level().hasChunkAt(BlockPos.containing(pos))&&level().getWorldBorder().isWithinBounds(box)
            &&level().noCollision(rider,box)&&!level().containsAnyLiquid(box);
    }
    private Vec3 safeFloor(net.minecraft.world.entity.Entity rider,Vec3 near){
        if(near==null)return null;
        for(int d=0;d<=5;d++){
            Vec3 at=new Vec3(near.x,Math.floor(near.y+.05)-d,near.z);
            if(room(rider,at)&&!level().noCollision(rider,rider.getBoundingBox().move(at.subtract(rider.position())).move(0,-.06,0)))return at;
        }
        return null;
    }
    @Override public Vec3 getDismountLocationForPassenger(LivingEntity rider){
        if(grabScene()!=0){
            for(Vec3 at:new Vec3[]{rider.position(),grabSafe,grabStart}){
                Vec3 safe=safeFloor(rider,at);if(safe!=null)return safe;
            }
            for(int r=1;r<=4;r++)for(int i=0;i<8;i++){
                Vec3 safe=safeFloor(rider,position().add(r*Math.cos(i*Math.PI/4),2,r*Math.sin(i*Math.PI/4)));
                if(safe!=null)return safe;
            }
        }
        return super.getDismountLocationForPassenger(rider);
    }
    @Override protected void positionRider(net.minecraft.world.entity.Entity rider,net.minecraft.world.entity.Entity.MoveFunction move){
        if(grabScene()==0||rider.getId()!=grabPlayer()){
            if(level().isClientSide&&v10Model()&&rider instanceof net.minecraft.world.entity.player.Player)return;
            super.positionRider(rider,move);return;
        }
        Vec3 next=grabPosition();
        if(!level().isClientSide&&!grabPathClear(rider,next))return;
        move.accept(rider,next.x,next.y,next.z);
        rider.fallDistance=0;
    }
    private boolean grabPathClear(net.minecraft.world.entity.Entity rider,Vec3 at){
        Vec3 from=rider.position(),delta=at.subtract(from);
        int steps=Math.max(1,(int)Math.ceil(delta.length()/.20));
        Vec3 prev=from;
        for(int i=1;i<=steps;i++){
            Vec3 next=from.add(delta.scale(i/(double)steps));
            var box=rider.getBoundingBox().move(prev.subtract(from)).expandTowards(next.subtract(prev));
            if(!room(rider,next)||!level().noCollision(rider,box))return false;
            prev=next;
        }
        return true;
    }
    /** Follow the hand using short, checked moves. A blocked diagonal can be
     * routed along either horizontal axis before lowering the player. */
    private void followGrab(net.minecraft.world.entity.Entity rider){
        Vec3 from=rider.position(),goal=grip(rider),delta=goal.subtract(from);
        boolean reached=grabPathClear(rider,goal);
        Vec3 best=reached?goal:from;
        if(!reached){
            double step=Math.min(.45,delta.length());
            Vec3 toward=delta.lengthSqr()<1e-8?Vec3.ZERO:delta.normalize().scale(step);
            Vec3 horiz=new Vec3(delta.x,0,delta.z);
            if(horiz.lengthSqr()>1e-8)horiz=horiz.normalize().scale(Math.min(.45,horiz.length()));
            Vec3[] choices={from.add(toward),from.add(horiz),from.add(horiz.x,0,0),from.add(0,0,horiz.z),
                    from.add(0,Mth.clamp(delta.y,-.35,.35),0),
                    from.add(0,.25,0),from.add(horiz.z,0,-horiz.x),from.add(-horiz.z,0,horiz.x)};
            double rank=Double.POSITIVE_INFINITY;
            for(Vec3 candidate:choices){
                if(candidate.distanceToSqr(from)<1e-8||!grabPathClear(rider,candidate)
                        ||candidate.distanceToSqr(goal)>Math.max(4.84,from.distanceToSqr(goal)+.35))continue;
                double score=candidate.distanceToSqr(goal);
                if(score<rank){best=candidate;rank=score;}
            }
        }
        setGrabPosition(best);positionRider(rider);

    }
    private UUID towerTarget;
    private int towerContact;
    private boolean towerTargetAllowed(ServerPlayer p){
        return eligibleTarget(p)&&p.onGround()&&!p.isPassenger()&&!p.isSleeping()
                &&p.getBoundingBox().minY-getY()>PursuerHuntRules.SWIPE_MAX_BOTTOM
                &&PursuerLightRules.canAttack(bodyLight(position()),playerLight(p),tolerance());
    }
    private boolean tryTowerGrab(ServerPlayer p,double distance){
        if(!fullAnimationPack()||!GrabAnchors.ready()||nightPatrol()||acousticOnly()||isVehicle()
                ||tickCount<grabReady||!onGround()||!towerTargetAllowed(p))return false;
        int contactTick=PostGrab.contact(p.getBoundingBox().minY-getY(),p.getBbHeight());
        if(contactTick<0)return false;
        // Run to the base instead of trying to land on the player's narrow pillar.
        Vec3 wrist=GrabAnchors.at(PostGrab.HIGH,contactTick,0);
        if(distance>wrist.horizontalDistance()+PostGrab.FRONT_REACH+p.getBbWidth()*.71){
            Vec3 base=new Vec3(p.getX(),getY(),p.getZ());
            return directVisiblePursuit(base,true);
        }
        if(attackDelay>0){holdPosition();return true;}
        Vec3 delta=p.position().subtract(position());
        double targetYaw=Math.toDegrees(Math.atan2(-delta.x,delta.z));
        // Aim slightly to one side, so the descending wrist clears the column.
        towerContact=contactTick;
        double offset=Math.toDegrees(Math.atan2(wrist.x,-wrist.z));
        double side=PostGrab.sideAngle(distance,wrist.horizontalDistance());
        float aim=0;boolean found=false;double best=-Double.MAX_VALUE;
        for(double angle:new double[]{side,-side,side*.5,-side*.5,0}){
            float candidate=(float)(targetYaw+angle-offset);
            Vec3 contact=position().add(GrabAnchors.worldLocal(wrist).yRot((float)-Math.toRadians(candidate)));
            if(!canCatch(p,contact))continue;
            // Prefer a clear sideways pull, rather than repeatedly searching for a new approach.
            Vec3 pull=contact.add(0,-p.getBbHeight()*.57,0);
            pull=new Vec3(pull.x,Math.max(p.getY(),pull.y),pull.z);
            double score=(grabPathClear(p,pull)?10:0)+Math.abs(angle)*.02;
            if(score>best){best=score;aim=candidate;found=true;}
        }
        if(!found)return false;
        grabRunning=recentlyRunning();
        holdPosition();cancelStrike();entityData.set(FERAL_CLIP,0);
        lockedBodyYaw=aim;setYRot(aim);setYBodyRot(aim);setYHeadRot(aim);
        towerTarget=p.getUUID();
        entityData.set(GRAB_FRAME,PostGrab.HIGH<<8);
        return true;
    }
    private boolean canCatch(ServerPlayer p,Vec3 hand){
        var box=p.getBoundingBox();
        // At full extension the fingertips reach slightly beyond the sampled knuckles.
        Vec3 fingertip=hand.add(0,Math.clamp(box.minY+.03-hand.y,0,PostGrab.FINGER_REACH),0);
        Vec3 touch=new Vec3(Mth.clamp(fingertip.x,box.minX,box.maxX),
                Mth.clamp(fingertip.y,box.minY+.03,box.maxY-.03),Mth.clamp(fingertip.z,box.minZ,box.maxZ));
        if(!PostGrab.withinClaw(hand.subtract(touch).horizontalDistance(),hand.y-p.getY(),p.getBbHeight()))return false;
        return level().clip(new net.minecraft.world.level.ClipContext(fingertip,touch,
                net.minecraft.world.level.ClipContext.Block.COLLIDER,net.minecraft.world.level.ClipContext.Fluid.NONE,this))
                .getType()==net.minecraft.world.phys.HitResult.Type.MISS;
    }
    private boolean catchTowerPlayer(){
        ServerPlayer p=resolve(towerTarget);
        if(!towerTargetAllowed(p)
                ||!canCatch(p,grabPoint(0)))return false;
        Vec3 start=p.position(),safe=safeFloor(p,start);
        if(safe==null||!p.startRiding(this,true))return false;
        grabStart=grabBlend=start;grabSafe=safe;
        setGrabPosition(start);entityData.set(GRAB_PLAYER,p.getId());
        return true;
    }
    private boolean previewGrab(ServerPlayer p,int scene){
        if(grabScene()!=0||!fullAnimationPack()||!GrabAnchors.ready()||isVehicle()||p.isPassenger()||p.isSleeping()
                ||!onGround()||nightPatrol()||acousticOnly()||!eligibleTarget(p)||!swipeReach(p,true)
                ||!PursuerLightRules.canAttack(bodyLight(position()),playerLight(p),tolerance()))return false;
        Vec3 safe=safeFloor(p,p.position());if(safe==null)return false;
        if(!p.startRiding(this,true))return false;
        grabStart=grabBlend=p.position();grabSafe=safe;lastGrab=scene;
        setGrabPosition(grabStart);
        cancelStrike();holdPosition();entityData.set(FERAL_CLIP,0);
        entityData.set(GRAB_PLAYER,p.getId());entityData.set(GRAB_FRAME,scene<<8);
        return true;
    }
    private void releaseGrab(){
        var rider=getFirstPassenger();
        if(rider!=null&&rider.getId()==grabPlayer()){
            rider.stopRiding();rider.fallDistance=0;
        }
        entityData.set(GRAB_PLAYER,-1);
    }
    private void endGrab(){
        boolean missed=towerTarget!=null&&grabStart==null;
        releaseGrab();entityData.set(GRAB_FRAME,0);grabStart=grabSafe=grabBlend=null;
        grabReady=tickCount+(missed?40:200);attackDelay=25;
        towerTarget=null;
    }
    private void tickGrab(){
        int scene=grabScene(),age=grabAge()+1;
        if(!isAlive()||!ManifestationController.owns(this)){endGrab();return;}
        if(grabPlayer()<0&&(repelling()||transforming()||lightMode!=0||!onGround()||bodyLight(position())>tolerance())){
            endGrab();return;
        }
        if(scene==PostGrab.HIGH&&age<=towerContact){
            entityData.set(GRAB_FRAME,(scene<<8)|age);
            if(age==towerContact&&!catchTowerPlayer())endGrab();
            return;
        }
        if(!(getFirstPassenger() instanceof ServerPlayer p)||p.getId()!=grabPlayer()||!validPlayer(p)
                ||((ServerLevel)level()).getServer().getPlayerList().getPlayer(p.getUUID())!=p){endGrab();return;}
        Vec3 safe=safeFloor(p,p.position());if(safe!=null)grabSafe=safe;
        int next;
        if(scene==PostGrab.HIGH&&age>=PursuerAnimationCatalog.ticks(PostGrab.HIGH)){
            next=PostGrab.pick(lastGrab,grabRunning,bodyLight(position())==0,random.nextInt(12));
            lastGrab=next;towerTarget=null;
        }else next=PostGrab.next(scene,age);
        if(next==0){endGrab();return;}
        if(next!=scene){grabBlend=getFirstPassenger().position();age=0;}
        entityData.set(GRAB_FRAME,(next<<8)|age);
        followGrab(p);
    }

    private static final EntityDataAccessor<Integer> FERAL_CLIP=SynchedEntityData.defineId(ListeningEntity.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> PHYSICAL_ANIMATION=SynchedEntityData.defineId(ListeningEntity.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> TESTING_LIGHT=SynchedEntityData.defineId(ListeningEntity.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> TERMINAL_VANISH=SynchedEntityData.defineId(ListeningEntity.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> VERTICAL_SKILL=SynchedEntityData.defineId(ListeningEntity.class,EntityDataSerializers.BOOLEAN);
    public boolean verticalSkill(){return entityData.get(VERTICAL_SKILL);}
    public int physicalAnimation(){return entityData.get(PHYSICAL_ANIMATION);}
    public boolean testingLight(){return entityData.get(TESTING_LIGHT);}
    public int traversalStage(){return entityData.get(TRAVERSAL_STAGE);}
    public boolean traversalPose(){return grabScene()!=0||traversalStage()>=PursuerTraversalRules.ENTER||entityData.get(TRAVERSAL_PREVIEW)>0||physicalAnimation()>0||testingLight()||entityData.get(TERMINAL_VANISH);}
    void prepareTraversalPreview(int id){entityData.set(TRAVERSAL_PREVIEW,id);}
    private static final EntityDataAccessor<Integer> UPRIGHT_STAGE=SynchedEntityData.defineId(ListeningEntity.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> V9_STALKING=SynchedEntityData.defineId(ListeningEntity.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> V9_DARK_REPEL=SynchedEntityData.defineId(ListeningEntity.class,EntityDataSerializers.BOOLEAN);
    private int uprightTicks,uprightCooldown=80;
    private UUID lastStandSoundSource;
    private Vec3 lastStandSound;
    private int sensoryStandStarted;
    private boolean soundSearchReached;
    public int uprightStage(){return entityData.get(UPRIGHT_STAGE);}
    public double hearingMultiplier(){return PursuerHuntRules.hearingMultiplier(v10Model()&&uprightStage()==2);}
    public boolean stalking(){return v9Preview()&&entityData.get(V9_STALKING);}
    public boolean v9DarkRepel(){return v9Preview()&&entityData.get(V9_DARK_REPEL);}
    public int attackPoseTicks(){return entityData.get(ATTACK_POSE);}
    private void lowerPosture(){if(uprightStage()!=0){entityData.set(UPRIGHT_STAGE,0);uprightTicks=0;uprightCooldown=120;}}
    // Only rise while idle and with actual headroom. A fresh sensory event takes priority.
    private boolean idlePosture(){return idlePosture(false);}
    private boolean idlePosture(boolean forced){
        // V10 upright listening is a sensory event, never a periodic patrol idle.
        if(v10Model())return forced&&beginSensoryStand(null);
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
    /** Begin the authored stand cycle only on a sensory discovery, or explicit debug request. */
    private boolean beginSensoryStand(Vec3 focus){
        if(!v10Model()||uprightStage()!=0||!onGround()||lightMode!=0||repelling()||transforming()
                ||attackPose>0||silenceIntro()||isInWater()||isInLava()||bodyLight(position())>tolerance()
                ||!level().noCollision(this,getBoundingBox().expandTowards(0,0.85,0)))return false;
        holdPosition();
        if(targetMemory.active(tickCount))attention.resumePursuit();
        entityData.set(TARGET_AGE,-1);
        if(focus!=null)lookAtEvidence(focus);
        entityData.set(UPRIGHT_STAGE,1);uprightTicks=0;sensoryStandStarted=tickCount;
        if(TRACE_MOTION)System.out.println("[WTY PURSUER STAND] sensory focus="+focus);
        return true;
    }
    private boolean tickSensoryStand(){
        if(!v10Model()||uprightStage()==0)return false;
        if(!onGround()||!level().noCollision(this,getBoundingBox())||lightMode!=0||repelling()
                ||transforming()||isInWater()||isInLava()||attackPose>0){
            lowerPosture();return false;
        }
        holdPosition();
        int stage=uprightStage();
        var evidence=targetMemory.current(tickCount);
        boolean newClue=evidence!=null&&evidence.tick()>=sensoryStandStarted
                &&PursuerRoutePolicy.newStandSound(lastStandSound!=null,
                    java.util.Objects.equals(lastStandSoundSource,evidence.player()),
                    lastStandSound==null?Double.POSITIVE_INFINITY:lastStandSound.distanceToSqr(evidence.position()));
        // Keep the authored rise and descent; leave the listening loop early on a useful clue.
        if(++uprightTicks>=PursuerRoutePolicy.sensoryStandStageTicks(stage,newClue)){
            uprightTicks=0;
            if(stage==3){lowerPosture();return false;}
            entityData.set(UPRIGHT_STAGE,stage+1);
        }
        return true;
    }
    private boolean soundLocationReached(Vec3 origin){
        return origin!=null&&position().subtract(origin).horizontalDistance()<=2.8
                &&Math.abs(origin.y-getY())<=1.6&&clearStrikeRay(origin.add(0,0.5,0));
    }
    private boolean finishSoundInvestigation(){
        Vec3 origin=searchAnchor;
        UUID source=heardPlayer;
        boolean reached=soundSearchReached||soundLocationReached(origin);
        boolean newOrigin=PursuerRoutePolicy.newStandSound(lastStandSound!=null&&tickCount-sensoryStandStarted<PursuerTargetMemory.RETENTION_TICKS,
                java.util.Objects.equals(lastStandSoundSource,source),
                lastStandSound==null||origin==null?Double.POSITIVE_INFINITY:lastStandSound.distanceToSqr(origin));
        clearHuntEvidence();entityData.set(INVESTIGATING,false);everEngaged=false;
        if(reached&&newOrigin&&beginSensoryStand(origin)){
            lastStandSound=origin;lastStandSoundSource=source;return true;
        }
        return false;
    }
    private static final EntityDataAccessor<Boolean> V9_PREVIEW=SynchedEntityData.defineId(ListeningEntity.class,EntityDataSerializers.BOOLEAN);
    public boolean v9Preview(){return entityData.get(V9_PREVIEW);}
    public boolean v10Model(){return v9Preview()&&PursuerV9Assets.v10Animations();}
    public boolean fullAnimationPack(){return v10Model()&&PursuerV9Assets.fullAnimations();}
    void v9Preview(boolean value){
        entityData.set(V9_PREVIEW,value);
        var step=getAttribute(Attributes.STEP_HEIGHT);
        if(step!=null)step.setBaseValue(value?PursuerHuntRules.V9_STEP_HEIGHT:0.6);
        refreshDimensions();
    }
    @Override protected net.minecraft.world.entity.EntityDimensions getDefaultDimensions(net.minecraft.world.entity.Pose pose){
        if(entityData!=null&&v10Model())
            return net.minecraft.world.entity.EntityDimensions.scalable(PursuerTraversalRules.collisionWidth(traversalStage()),
                    PursuerTraversalRules.height(traversalStage()))
                    .withEyeHeight(PursuerTraversalRules.small(traversalStage())?1.35f:4.0f);
        if(entityData!=null&&v9Preview())
            return net.minecraft.world.entity.EntityDimensions.scalable(1.6f,uprightStage()==0?3.5f:4.35f).withEyeHeight(uprightStage()==0?2.85f:3.65f);
        return super.getDefaultDimensions(pose);
    }
    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> key){
        super.onSyncedDataUpdated(key);
        if(key.equals(GRAB_FRAME)&&level().isClientSide){
            if(grabScene()==0)grabBlend=null;
            else if(grabAge()==0&&getFirstPassenger()!=null)grabBlend=getFirstPassenger().position();
        }
        if(key.equals(V9_PREVIEW)||key.equals(UPRIGHT_STAGE)||key.equals(TRAVERSAL_STAGE))refreshDimensions();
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
    // Only the freshly spawned event owner receives the acoustic noise stream.
    void beginSilenceIntro(){
        entityData.set(ACOUSTIC_ONLY,true);
        entityData.set(SILENCE_INTRO,EncounterRules.SILENCE_INTRO_TICKS);
        holdPosition();lockedBodyYaw=yBodyRot;
    }
    private static final EntityDataAccessor<Integer> ATTACK_POSE=SynchedEntityData.defineId(ListeningEntity.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> LOCOMOTION=SynchedEntityData.defineId(ListeningEntity.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> MOTION_SPEED=SynchedEntityData.defineId(ListeningEntity.class,EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Boolean> VISUAL_CONFIRMED=SynchedEntityData.defineId(ListeningEntity.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> LIGHT_BEHAVIOR=SynchedEntityData.defineId(ListeningEntity.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> EYE_LEVEL=SynchedEntityData.defineId(ListeningEntity.class,EntityDataSerializers.INT);
    private final PursuerAttention attention=new PursuerAttention();
    private final PursuerSensors sensors=new PursuerSensors(this);
    private final PursuerLocalNavigator localNavigator=new PursuerLocalNavigator(this);
    private String routeRejection="none";
    private int rejectedTerrainRoutes,rejectedConstraintRoutes;
    private final PursuerTargetMemory<Vec3> targetMemory=new PursuerTargetMemory<>();
    private boolean everEngaged;
    private Vec3 searchAnchor;
    private int searchStarted=-1;
    private double searchHeading;
    private int nextHuntRoute;
    private void resetSearch(){searchAnchor=null;searchStarted=-1;soundSearchReached=false;}
    private void beginSoundSearch(Vec3 anchor){
        resetSearch();searchAnchor=anchor;searchStarted=tickCount;soundSearchReached=soundLocationReached(anchor);
        Vec3 offset=position().subtract(anchor);
        searchHeading=offset.horizontalDistanceSqr()>0.01?Math.atan2(offset.z,offset.x):Math.toRadians(getYRot()+90);
        roamIndex=0;roamGoal=null;roamRetry=0;plannedDestination=null;
        holdPosition();
    }
    private float lockedBodyYaw;
    private boolean runVisual;
    private int movingTicks, stationaryTicks;
    private static final boolean AUTO_TRAVERSAL=!"0".equals(System.getenv("WTY_PURSUER_TRAVERSAL"))
            &&(PursuerV9Assets.fullAnimations()||"1".equals(System.getenv("WTY_PURSUER_TRAVERSAL")));
    private final PursuerFeralAnimationState feralAnimations=new PursuerFeralAnimationState();
    private String traversalProbe="not tried";
    private int testingLightTicks;
    private PursuerVerticalPassage.Plan verticalPlan;
    private int verticalPhase,verticalRetry;
    private int lastRunningMotion=-1000;
    private Vec3 verticalExpected;
    private PursuerCrawlPassage.Plan crawlPlan;
    private int crawlStarted,crawlStageStarted,crawlRetry,crawlStall,crawlIndex,crawlWaitSince=-1,crawlRetarget;
    private java.util.List<Vec3> crawlWaypoints=java.util.List.of();
    private final java.util.ArrayList<Vec3> crawlTrail=new java.util.ArrayList<>();
    private boolean crawlReturning,crawlBlocked;
    private static final boolean AUTO_FERAL_TRANSITIONS=!"0".equals(System.getenv("WTY_PURSUER_FERAL_TRANSITIONS"))
            &&(PursuerV9Assets.fullAnimations()||"1".equals(System.getenv("WTY_PURSUER_FERAL_TRANSITIONS")));
    public static final boolean TRACE_MOTION="1".equals(System.getenv("WTY_PURSUER_TRACE"));
    private Vec3 gazePoint;
    private static final EntityDataAccessor<Float> GAZE_YAW=SynchedEntityData.defineId(ListeningEntity.class,EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> GAZE_PITCH=SynchedEntityData.defineId(ListeningEntity.class,EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> GAZE_WEIGHT=SynchedEntityData.defineId(ListeningEntity.class,EntityDataSerializers.FLOAT);
    private UUID repulsionOwner,heardPlayer,focusedPlayer,pendingAttack;
    private Vec3 heard;
    private int attackDelay,repath,visualReactionCooldown,repelLightTicks,attackPose;
    private BlackoutRegion bounds;
    private boolean temporary,natural;
    private UUID nightOwner;
    private boolean nightOrigin;
    private int nightThreatTicks;
    private double nightOrbitAngle;
    private int nightOrbitStep,nextObservation,observeUntil;
    private Vec3 observationPoint;
    private final PursuerRoutePolicy.Progress routeProgress=new PursuerRoutePolicy.Progress();
    private final PursuerRoutePolicy.FailedNodes failedNodes=new PursuerRoutePolicy.FailedNodes();
    private Path monitoredPath;
    private int monitoredNode=-1;
    private Vec3 plannedDestination,recoveryAnchor;
    private Vec3 edgeEscapeGoal;
    private int edgeEscapeUntil,edgeEscapeRetry,localRecoveryRetry;
    private Vec3 lastLocalRecovery;
    private final java.util.ArrayDeque<Vec3> recentCaveGoals=new java.util.ArrayDeque<>();
    private int caveSweep;
    private Vec3 shortDropGoal;
    private int shortDropUntil;
    private double shortDropStartY;
    private DescentCandidate descentCandidate;
    public record DescentCandidate(Vec3 takeoff,Vec3 landing,int dropBlocks,int sampledTick){}
    /** Advisory geometry only. Future descent skill must revalidate and own execution. */
    public Optional<DescentCandidate> pendingDescent(){
        if(level().isClientSide||repelling()||transforming()||targeting()||attackPose>0||lightMode!=0)return Optional.empty();
        return Optional.ofNullable(descentCandidate).filter(c->tickCount-c.sampledTick()<=20
            &&position().distanceToSqr(c.takeoff())<=1);
    }
    private double plannedSpeed;
    private int recoveryUntil;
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
    boolean nightEncounter(){return nightOrigin;}
    void beginNightPatrol(ServerPlayer owner){
        nightOrigin=true;nightThreatTicks=0;
        nightOwner=owner.getUUID();
        nextObservation=tickCount+60;
        nightOrbitAngle=Math.atan2(getZ()-owner.getZ(),getX()-owner.getX());
        entityData.set(V9_STALKING,true);
        entityData.set(EYE_LEVEL,0);
    }
    private int boundaryAge,ignoreUntil,previousBodyLight=-1,eyeGrace,lightMode,modeAge;
    private boolean runIntent;
    private boolean patrolSteered;
    private Vec3 directGoal;
    private int directRetryUntil;
    private String directReason="idle";
    private static final boolean RUN_AS_WALK="1".equals(System.getenv("WTY_PURSUER_RUN_AS_WALK"));
    private int routeFailures,stalledTicks,settledLight,edgeRetry,failedLightEscapes;
    private static final int CORNERED_ROAR_TICKS=64; // original authored duration plus transition
    private static final int V9_CORNERED_ROAR_TICKS=75; // V9.7: 3.6 seconds (72 ticks) plus transition
    private Vec3 lastBoundaryPosition;
    private Vec3 boundaryAnchor,lastBoundaryGoal;
    private int nextBoundaryRoute;
    private Vec3 previousLightPosition;
    void markNatural(){natural=true;}
    private int tolerance(){
        if(nightPatrol())return 15;
        int adapted=PursuerAdaptation.tolerance((ServerLevel)level());
        return targetMemory.active(tickCount)?PursuerLightRules.huntTolerance(adapted,PursuerAdaptation.repelThreshold(),acousticOnly()):adapted;
    }
    void markTemporary(){temporary=true;}
    @Override protected net.minecraft.world.entity.ai.navigation.PathNavigation createNavigation(Level level){
        return new PursuerGroundNavigation(this,level);
    }
    public ListeningEntity(EntityType<? extends ListeningEntity> type,Level level){
        super(type,level);
        moveControl=new MoveControl(this){
            @Override public void tick(){
                if(level.isClientSide||!v10Model()){super.tick();return;}
                if(verticalPlan!=null){operation=Operation.WAIT;setSpeed(0);setXxa(0);setZza(0);setDeltaMovement(Vec3.ZERO);return;}
                if(crawlPlan!=null&&!repelling()&&!transforming()&&lightMode==0){
                    operation=Operation.WAIT;tickCrawlSteering();return;
                }
                switch(driver()){
                    case VANILLA -> super.tick();
                    case HOLD -> {
                        operation=Operation.WAIT;
                        setSpeed(0);setZza(0);setXxa(0);
                    }
                    case DROP -> {operation=Operation.WAIT;tickShortDropSteering();}
                    case DIRECT -> {operation=Operation.WAIT;tickDirectSteering();}
                    case PATH -> {
                        operation=Operation.WAIT;
                        Vec3 next=getNavigation().getPath().getNextEntityPos(ListeningEntity.this);
                        tickPathSteering(next);
                    }
                }
            }
        };
        if(!level.isClientSide){
            v9Preview(true);
            if(v10Model())getNavigation().setMaxVisitedNodesMultiplier(1.5f);
        }
    }
    public static AttributeSupplier.Builder attributes(){
        return PathfinderMob.createMobAttributes().add(Attributes.MAX_HEALTH,40).add(Attributes.MOVEMENT_SPEED,0.26)
            .add(Attributes.ATTACK_DAMAGE,4).add(Attributes.FOLLOW_RANGE,PursuerHuntRules.ACTION_HEARING).add(Attributes.KNOCKBACK_RESISTANCE,1.0).add(Attributes.STEP_HEIGHT,0.6);
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder builder){super.defineSynchedData(builder);builder.define(COMPARISON_PREVIEW,false);builder.define(TRAVERSAL_STAGE,0);builder.define(TRAVERSAL_PREVIEW,0);builder.define(PHYSICAL_ANIMATION,0);builder.define(FERAL_CLIP,0);builder.define(GRAB_FRAME,0);builder.define(GRAB_PLAYER,-1);builder.define(GRAB_OFFSET,new org.joml.Vector3f());builder.define(VERTICAL_SKILL,false);builder.define(TESTING_LIGHT,false);builder.define(TERMINAL_VANISH,false);builder.define(V9_PREVIEW,false);builder.define(UPRIGHT_STAGE,0);builder.define(V9_STALKING,false);builder.define(V9_DARK_REPEL,false);builder.define(INVESTIGATING,false);builder.define(REPEL_AGE,-1);builder.define(TARGET_AGE,-1);builder.define(TARGET_YAW,0f);builder.define(GAZE_YAW,0f);builder.define(GAZE_PITCH,0f);builder.define(GAZE_WEIGHT,0f);builder.define(LOCAL_REPEL_SOUND,false);builder.define(MORPH_AGE,-1);builder.define(MORPH_PLAYER,Optional.empty());builder.define(ACOUSTIC_ONLY,false);builder.define(SILENCE_INTRO,0);builder.define(VISUAL_CONFIRMED,false);builder.define(LOCOMOTION,0);builder.define(MOTION_SPEED,0f);builder.define(ATTACK_POSE,0);builder.define(LIGHT_BEHAVIOR,0);builder.define(EYE_LEVEL,0);}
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
    /** Actual horizontal displacement, in blocks per second, replicated to the renderer. */
    public float motionSpeed(){return entityData.get(MOTION_SPEED);}
    private void setRunIntent(boolean value){runIntent=value;setSprinting(false);}
    private void clearDirectPursuit(){
        if(directGoal==null)return;
        directGoal=null;
        getMoveControl().setWantedPosition(getX(),getY(),getZ(),0);
        setSpeed(0);setZza(0);setXxa(0);
    }
    /** Direct mode has one owner of yaw and forward input; no path-node steering. */
    private void tickDirectSteering(){
        Vec3 delta=directGoal.subtract(position());
        double distance=delta.horizontalDistance();
        if(distance<0.05){setSpeed(0);setZza(0);setXxa(0);return;}
        float desired=(float)Math.toDegrees(Math.atan2(-delta.x,delta.z));
        float old=getYRot();
        float yaw=old+PursuerMotionPolicy.directTurnDelta(old,desired);
        setYRot(yaw);setYBodyRot(yaw);setYHeadRot(yaw);
        float error=Mth.wrapDegrees(desired-yaw);
        double speed=PursuerMotionPolicy.steeringSpeed(runIntent,error,distance);
        setXxa(0);setSpeed((float)(speed*getAttributeValue(Attributes.MOVEMENT_SPEED)));
        // Discard backward momentum only during a true reversal, not ordinary turns.
        if(Math.abs(error)>=90){
            Vec3 velocity=getDeltaMovement();
            setDeltaMovement(0,velocity.y,0);
        }
    }
    private PursuerMotionPolicy.Driver driver(){
        boolean locked=lightMode==2||lightMode==3||targeting()||attackPose>0||uprightStage()>0
                ||repelling()||transforming()||comparisonPreview()||silenceIntro();
        return PursuerMotionPolicy.driver(locked,isInWater()||isInLava(),shortDropGoal!=null,
                directGoal!=null,!getNavigation().isDone());
    }

    /** All accepted ground paths use the same steering, including the last few
     * millimeters of alignment before a turn in a two-block opening. */
    private void tickPathSteering(Vec3 waypoint){
        patrolSteered=true;
        Vec3 delta=waypoint.subtract(position());
        if(delta.horizontalDistanceSqr()<1e-8){
            setSpeed(0);setZza(0);setXxa(0);
            setDeltaMovement(0,getDeltaMovement().y,0);
            return;
        }
        float desired=(float)Math.toDegrees(Math.atan2(-delta.x,delta.z));
        float old=getYRot();
        float yaw=old+(runIntent?PursuerMotionPolicy.directTurnDelta(old,desired)
                :PursuerMotionPolicy.patrolTurnDelta(old,desired));
        setYRot(yaw);setYBodyRot(yaw);setYHeadRot(yaw);
        float error=Mth.wrapDegrees(desired-yaw);
        double speed=PursuerMotionPolicy.navigationSpeed(runIntent,stalking(),error);
        if(Math.abs(error)>=90){
            setDeltaMovement(0,getDeltaMovement().y,0);
            speed=0;
        }
        setXxa(0);setSpeed((float)(speed*getAttributeValue(Attributes.MOVEMENT_SPEED)));
    }
    private boolean followRoute(Path path,double speed){
        if(path==null||path.isDone()||shortDropGoal!=null)return false;
        if(!getNavigation().moveTo(path,speed))return false;
        clearDirectPursuit();
        return true;
    }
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
        cancelVertical(false);
        entityData.set(MORPH_PLAYER,Optional.of(player.getUUID()));
        entityData.set(MORPH_AGE,0);
        getNavigation().stop();setRunIntent(false);
        setNoAi(true);setInvulnerable(true);setNoGravity(true);setDeltaMovement(Vec3.ZERO);
    }
    public int targetAge(){return entityData.get(TARGET_AGE);}
    public boolean targeting(){return targetAge()>=0;}
    public float targetYaw(){return entityData.get(TARGET_YAW);}
    public float gazeYaw(){return entityData.get(GAZE_YAW);}
    public float gazePitch(){return entityData.get(GAZE_PITCH);}
    public float gazeWeight(){return entityData.get(GAZE_WEIGHT);}
    private void lookAtEvidence(Vec3 point){
        if(v10Model())gazePoint=point;
        else getLookControl().setLookAt(point.x,point.y,point.z,25,25);
    }
    private void updateGaze(){
        if(!v10Model())return;
        boolean active=gazePoint!=null&&!acousticOnly()&&!repelling()&&!transforming()
                &&!comparisonPreview()&&!silenceIntro()&&attackPose==0&&lightMode==0;
        float yaw=0,pitch=0;
        if(active){
            Vec3 delta=gazePoint.subtract(getEyePosition());
            if(delta.horizontalDistanceSqr()>0.0001){
                yaw=Mth.clamp(Mth.wrapDegrees((float)Math.toDegrees(Math.atan2(-delta.x,delta.z))-yBodyRot),-65f,65f);
            }
            pitch=Mth.clamp((float)-Math.toDegrees(Math.atan2(delta.y,Math.max(0.001,delta.horizontalDistance()))),
                    nightPatrol()?-55f:-35f,nightPatrol()?60f:45f);
        }
        entityData.set(GAZE_YAW,PursuerMotionPolicy.approach(gazeYaw(),yaw,8));
        entityData.set(GAZE_PITCH,PursuerMotionPolicy.approach(gazePitch(),pitch,6));
        entityData.set(GAZE_WEIGHT,PursuerMotionPolicy.approach(gazeWeight(),active?1:0,0.15f));
    }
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
        cancelVertical(false);stopTestingLight();entityData.set(PHYSICAL_ANIMATION,0);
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
    @Override public boolean shouldBeSaved(){return grabScene()==0&&!temporary&&crawlPlan==null&&verticalPlan==null&&!repelling()&&!transforming()&&!lightRoaring()&&super.shouldBeSaved();}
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
    private boolean canSampleSound(Vec3 source){
        // Territorial limits still constrain movement. Upright listening can
        // register a distant event outside an ordinary 64-block patrol box.
        boolean audibleArea=inside(source)||!acousticOnly()&&hearingMultiplier()>1;
        return PursuerPerception.canHear(true,audibleArea,position().distanceTo(source),
                PursuerHuntRules.ACTION_HEARING*hearingMultiplier());
    }
    private boolean inside(Vec3 pos){
        if(bounds==null)return false;
        if(AUTO_TRAVERSAL&&v10Model()&&PursuerV9Assets.fullAnimations()&&!acousticOnly()&&!nightPatrol()
                &&!BlackoutEvents.eventActive()){
            // Ordinary physical traversal has the dimension's real vertical range,
            // while fixed event territories and the horizontal roaming radius remain intact.
            return Math.abs((long)Mth.floor(pos.x)-bounds.x())<=bounds.radius()
                    &&Math.abs((long)Mth.floor(pos.z)-bounds.z())<=bounds.radius()
                    &&pos.y>=level().getMinBuildHeight()&&pos.y+getBbHeight()<=level().getMaxBuildHeight();
        }
        return bounds.contains(Mth.floor(pos.x),Mth.floor(pos.y),Mth.floor(pos.z));
    }
    private void ensureBounds(){
        if(bounds==null){var pos=blockPosition();bounds=new BlackoutRegion(pos.getX(),pos.getY(),pos.getZ(),PursuerHuntRules.ROAM_RADIUS,PursuerHuntRules.ROAM_HEIGHT);}
    }
    private void lockBody(){
        cancelShortDrop();clearDirectPursuit();edgeEscapeGoal=null;descentCandidate=null;
        getNavigation().stop();setRunIntent(false);setYRot(lockedBodyYaw);setYBodyRot(lockedBodyYaw);setYHeadRot(lockedBodyYaw);
        setDeltaMovement(0,getDeltaMovement().y,0);
    }
    private void updateHeadDirection(){
        if(heard==null)return;
        Vec3 delta=heard.subtract(position());
        if(delta.horizontalDistanceSqr()<0.01)return;
        float yaw=(float)Math.toDegrees(Math.atan2(-delta.x,delta.z));
        entityData.set(TARGET_YAW,Mth.clamp(Mth.wrapDegrees(yaw-lockedBodyYaw),-65f,65f));
    }
    boolean canHearVoice(ServerPlayer player){
        ensureBounds();
        return !nightPatrol()&&!acousticOnly()&&!repelling()&&!transforming()&&!lightRoaring()&&tickCount>=ignoreUntil
            &&eligibleMemoryTarget(player);
    }
    private double acousticPriority;
    private int acousticSampleTick=-10000,strikeSampleTick=-10000,nextNoiseCheck;
    private int roamRetry,roamStall,acousticSearchSince=-1,roamIndex;
    private Vec3 roamGoal;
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
        double priority=DeadSilenceHearing.priority(score,position().distanceTo(source)/hearingMultiplier());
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
        Path path=createSizedPath(point,1);
        if(caveNavigation()&&(path==null||!path.canReach()||!darkPath(path)))path=huntRoute(point);
        if(path==null||path.getNodeCount()==0||!darkPath(path))return false;
        Vec3 end=path.getEntityPosAtNode(this,path.getNodeCount()-1);
        if(v10Model())end=PursuerTerrain.groundPoint(this,end);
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
            boolean checkRoute=!same||previous.position().distanceToSqr(sample.point())>2.25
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
            if(!same||(acousticSearchSince>=0||roamGoal!=null)&&
                    (searchAnchor!=null?PursuerRoutePolicy.newSearchOrigin(searchAnchor.distanceToSqr(sample.point())):moved)){
                resetSearch();acousticSearchSince=-1;roamIndex=0;roamGoal=null;
                roamRetry=0;roamStall=0;routeFailures=0;
                if(lightMode==0)getNavigation().stop();
                repath=0;nextHuntRoute=0;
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
        pendingAttack=null;strikeSoundPosition=null;
        attackPose=0;entityData.set(ATTACK_POSE,0);
    }
    private void clearHuntEvidence(){
        cancelShortDrop();clearDirectPursuit();edgeEscapeGoal=null;descentCandidate=null;
        targetMemory.clear();attention.clear();heard=null;heardPlayer=focusedPlayer=null;resetSearch();
        entityData.set(VISUAL_CONFIRMED,false);
        entityData.set(INVESTIGATING,false);
        entityData.set(TARGET_AGE,-1);acousticPriority=0;repath=0;nextHuntRoute=0;
        acousticSearchSince=-1;roamIndex=0;roamGoal=null;roamRetry=0;routeFailures=0;
        plannedDestination=null;recoveryAnchor=null;recoveryUntil=0;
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
    private boolean caveNavigation(){
        return v10Model()&&!nightPatrol()&&!level().canSeeSky(blockPosition());
    }
    private record CaveGoal(Vec3 feet,double score){}
    private double caveRevisit(Vec3 feet){
        return recentCaveGoals.stream().anyMatch(p->p.distanceToSqr(feet)<16)?5:0;
    }
    private java.util.List<CaveGoal> caveGoals(Vec3 around,Vec3 target,boolean exploring){
        var options=new java.util.ArrayList<CaveGoal>();
        var visited=new java.util.HashSet<BlockPos>();
        double heading=target==null?Math.toRadians(getYRot()+90):Math.atan2(target.z-getZ(),target.x-getX());
        // Alternate the directions sampled on each planning attempt so one blocked
        // tunnel cannot monopolize the candidate budget.
        double phase=exploring?(caveSweep++%4)*Math.PI/16:0;
        int[] radii=exploring?new int[]{4,8,12}:new int[]{2,4,7};
        for(int radius:radii)for(int i=0;i<8;i++){
            double angle=heading+phase+i*Math.PI/4;
            Vec3 column=around.add(Math.cos(angle)*radius,0,Math.sin(angle)*radius);
            for(Vec3 feet:PursuerTerrain.floors(this,column,PursuerRoutePolicy.CAVE_FLOOR_BELOW,PursuerRoutePolicy.CAVE_FLOOR_ABOVE)){
                if(!visited.add(BlockPos.containing(feet).immutable())||!inside(feet)
                        ||bodyLight(feet)>tolerance()||failedNodes.contains(BlockPos.containing(feet).asLong(),tickCount)
                        ||position().distanceToSqr(feet)<2.25)continue;
                double score=exploring?PursuerRoutePolicy.caveGoalScore(position().distanceTo(feet),
                        feet.y-getY(),Math.cos(angle-heading),caveRevisit(feet)):
                        -feet.distanceTo(target)-0.05*position().distanceTo(feet);
                options.add(new CaveGoal(feet,score));
            }
        }
        options.sort(java.util.Comparator.comparingDouble(CaveGoal::score).reversed());
        return options;
    }
    private void rememberCaveGoal(Vec3 feet){
        recentCaveGoals.addLast(feet);
        while(recentCaveGoals.size()>6)recentCaveGoals.removeFirst();
    }
    private boolean roamCave(){
        for(var option:caveGoals(position(),null,true).stream().limit(PursuerRoutePolicy.CAVE_PATH_PROBES).toList()){
            Path path=route(option.feet());
            if(path==null||!followRoute(path,PursuerHuntRules.PATROL_SPEED))continue;
            roamGoal=PursuerTerrain.groundPoint(this,path.getEntityPosAtNode(this,path.getNodeCount()-1));
            roamStall=0;roamRetry=0;rememberCaveGoal(roamGoal);
            if(TRACE_MOTION)System.out.println("[WTY PURSUER CAVE] explore="+roamGoal);
            return true;
        }
        return false;
    }
    private Path localTerrainRoute(Vec3 target){
        if(!v10Model()||lightMode!=0)return null;
        int safe=tolerance();
        return localNavigator.plan(target,(from,to)->permittedLeg(from,to,safe));
    }
    private boolean startTerrainPatrol(Vec3 anchor){
        Path path=localTerrainRoute(anchor);
        if(path==null||!darkPath(path)||!followRoute(path,PursuerHuntRules.PATROL_SPEED))return false;
        roamGoal=PursuerTerrain.groundPoint(this,path.getEntityPosAtNode(this,path.getNodeCount()-1));
        roamStall=0;roamRetry=0;
        return true;
    }
    private int autonomousLeapRetry;
    private Vec3 lastAutonomousTakeoff;
    /** Optional terrain exploration, independent of any player or sound target. */
    private boolean tryAutonomousLeap(){
        if(!verticalAllowed()||verticalPlan!=null||!onGround()||tickCount<verticalRetry
                ||tickCount<autonomousLeapRetry||nightPatrol()||acousticOnly())return false;
        autonomousLeapRetry=tickCount+160+random.nextInt(81);
        Vec3 origin=position();
        var probe=PursuerVerticalPassage.world(this);
        if(!probe.stand(origin))return false;
        record Option(Vec3 point,double score){}
        var options=new java.util.ArrayList<Option>();
        double heading=Math.toRadians(getYRot()+90);
        for(int r:new int[]{3,5,8})for(int i=0;i<8;i++){
            double angle=heading+i*Math.PI/4;
            Vec3 column=origin.add(r*Math.cos(angle),0,r*Math.sin(angle));
            for(Vec3 floor:PursuerTerrain.floors(this,column,12,12)){
                double rise=Math.abs(floor.y-origin.y);
                if(rise<1.25||!inside(floor)||bodyLight(floor)>tolerance()
                        ||lastAutonomousTakeoff!=null&&floor.distanceToSqr(lastAutonomousTakeoff)<9)continue;
                double score=rise*.2+Math.cos(angle-heading)-r*.08+random.nextDouble()*.6;
                options.add(new Option(floor,score));
            }
        }
        options.sort(java.util.Comparator.comparingDouble(Option::score).reversed());
        for(var option:options.stream().limit(4).toList()){
            var plan=PursuerVerticalPassage.find(origin,option.point(),false,probe);
            if(plan==null||Math.abs(plan.landing().y-origin.y)<1.25)continue;
            lastAutonomousTakeoff=origin;
            return beginVerticalPlan(plan);
        }
        return false;
    }
    /** A body corner can rest on a ledge after both hooves have lost contact.
     * Try a small ordinary collision-resolved step to regain support, or clear
     * the lip so that vanilla gravity can take over. */
    private boolean recoverHoofOverhang(){
        if(!verticalAllowed()||verticalPlan!=null||!onGround()||grabScene()!=0)return false;
        Vec3 from=position();
        if(PursuerTerrain.hoofContacts(this,from)>0||!PursuerTerrain.bodySupported(this,from))return false;
        Vec3 best=null;double bestScore=Double.POSITIVE_INFINITY;
        for(double distance:new double[]{.15,.30,.45,.60,.75})for(int i=0;i<8;i++){
            double a=i*Math.PI/4;
            Vec3 next=from.add(Math.cos(a)*distance,0,Math.sin(a)*distance);
            if(!PursuerTerrain.verticalSweep(this,from,next)||!permittedLeg(from,next))continue;
            int contacts=PursuerTerrain.hoofContacts(this,next);
            boolean clearLip=!PursuerTerrain.bodySupported(this,next);
            if(contacts==0&&!clearLip)continue;
            if(clearLip&&contacts==0){
                // Do not deliberately step into an unverified pit or fluid.
                boolean landing=false;
                for(Vec3 floor:PursuerTerrain.floors(this,next,6,0)){
                    if(floor.y>=from.y-.1)continue;
                    Vec3 down=new Vec3(next.x,floor.y,next.z);
                    if(PursuerTerrain.flatAtHeight(this,down,down,getBbHeight())
                            &&PursuerTerrain.verticalSweep(this,next,down)&&permittedLeg(next,down)){
                        landing=true;break;
                    }
                }
                if(!landing)continue;
            }
            double score=distance+(contacts>0?0:.8);
            if(score<bestScore){best=next;bestScore=score;}
        }
        if(best==null)return false;
        holdPosition();
        Vec3 delta=best.subtract(from);
        super.move(MoverType.SELF,delta.scale(Math.min(1,.2/delta.length())));
        setDeltaMovement(0,Math.min(0,getDeltaMovement().y),0);
        return true;
    }
    private boolean roam(Vec3 anchor){
        clearDirectPursuit();
        if(continueEdgeEscape())return true;
        setRunIntent(false);
        if(!getNavigation().isDone()&&roamGoal!=null&&(anchor==null||roamGoal.distanceToSqr(anchor)<=36)
                &&roamStall<PursuerRoutePolicy.STALL_TICKS)return true;
        getNavigation().stop();roamGoal=null;
        if(tickCount<roamRetry)return false;
        roamRetry=tickCount+(v10Model()?PursuerRoutePolicy.V10_ROAM_RETRY_TICKS:PursuerRoutePolicy.ROAM_RETRY_TICKS);
        if(v10Model()&&anchor==null&&tryAutonomousLeap())return true;
        if(v10Model()&&anchor==null&&startTerrainPatrol(null))return true;
        if(anchor==null&&caveNavigation()&&roamCave())return true;
        // Keep walking to a succession of reachable waypoints. Near a sound, sweep
        // outward around its actual origin; otherwise roam through the encounter region.
        for(int attempt=0;attempt<8;attempt++){
            if(v10Model()&&anchor!=null&&searchAnchor!=null&&roamIndex>=PursuerRoutePolicy.SEARCH_MAX_POINTS)break;
            Vec3 destination;
            if(anchor!=null){
                int index=roamIndex++;
                double angle=v10Model()?PursuerRoutePolicy.sweepAngle(searchHeading,index):index*2.399963229728653;
                double radius=v10Model()?3.5:2+(index%3)*1.5;
                BlockPos q=BlockPos.containing(anchor.add(Math.cos(angle)*radius,0,Math.sin(angle)*radius));
                int dy=attempt%3==0?0:attempt%3==1?-1:1;
                q=q.above(dy);
                if(caveNavigation()){
                    var floors=PursuerTerrain.floors(this,Vec3.atBottomCenterOf(q),3,3);
                    destination=floors.stream().filter(f->inside(f)&&bodyLight(f)<=tolerance()).findFirst().orElse(null);
                }else{
                    if(!level().hasChunkAt(q)||!level().hasChunkAt(q.below())||!level().getBlockState(q.below()).isSolidRender(level(),q.below()))continue;
                    destination=Vec3.atBottomCenterOf(q);
                }
            }else{
                destination=DefaultRandomPos.getPos(this,v10Model()?10:7,3);
                if(v10Model()&&destination!=null&&attempt<5){
                    Vec3 d=destination.subtract(position());
                    float desired=(float)Math.toDegrees(Math.atan2(-d.x,d.z));
                    if(!PursuerMotionPolicy.preferPatrolGoal(d.horizontalDistance(),Mth.wrapDegrees(desired-getYRot())))continue;
                }
            }
            if(destination==null||!inside(destination)||position().distanceToSqr(destination)<2.25
                    ||!nightPatrol()&&PursuerHuntRules.avoidPatrol(bodyLight(destination),tolerance()))continue;
            Path path=route(destination);
            if(tryBeginVertical(destination,false,path,true)||tryBeginCrawl(destination,false,path,true))return true;
            if(path!=null&&followRoute(path,PursuerHuntRules.PATROL_SPEED)){
                roamGoal=v10Model()?PursuerTerrain.groundPoint(this,path.getEntityPosAtNode(this,path.getNodeCount()-1)):destination;roamStall=0;
                if(v10Model())roamRetry=0;
                return true;
            }
        }
        if(!v10Model()||anchor!=null)return false;
        if(tryEdgeEscape(null))return true;
        return tryLocalRecovery(null,false);
    }
    private void acousticSearch(Vec3 sample){
        if(v10Model()){
            if(acousticSearchSince<0||searchAnchor==null){beginSoundSearch(sample);acousticSearchSince=tickCount;}
            if(tickCount-acousticSearchSince>=DeadSilenceHearing.SEARCH_TICKS
                    ||roamIndex>=PursuerRoutePolicy.SEARCH_MAX_POINTS&&getNavigation().isDone()){
                unreachableSounds.put(soundKey(heardPlayer,sample),tickCount+12);
                if(!finishSoundInvestigation())roam(null);
                return;
            }
            entityData.set(INVESTIGATING,true);tickSoundSweep();return;
        }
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
        var path=getNavigation().getPath();
        if(path==null||getNavigation().isDone()||path.getNextNodeIndex()>=path.getNodeCount()){
            routeProgress.reset();monitoredPath=null;monitoredNode=-1;roamStall=0;return;
        }
        int node=path.getNextNodeIndex();
        Vec3 waypoint=path.getEntityPosAtNode(this,node);
        if(v10Model())waypoint=PursuerTerrain.groundPoint(this,waypoint);
        boolean advanced=path==monitoredPath&&node>monitoredNode;
        roamStall=routeProgress.sample(tickCount,BlockPos.containing(waypoint).asLong(),
                position().distanceTo(waypoint),advanced);
        monitoredPath=path;monitoredNode=node;
        if(roamStall<PursuerRoutePolicy.STALL_TICKS)return;
        edgeEscapeGoal=null;
        if(v10Model()&&onGround()&&!lightBlockedMovement&&lightMode==0&&uprightStage()==0&&attackPose==0
                &&horizontalCollision&&!PursuerTerrain.clear(this,waypoint)){
            localNavigator.failed(position(),waypoint);
        }
        if(!v10Model()&&!lightBlockedMovement&&lightMode==0)failedNodes.record(BlockPos.containing(waypoint).asLong(),tickCount);
        routeRejection="stall";
        if(nightPatrol())nightOrbitAngle+=Math.PI/2;
        getNavigation().stop();setRunIntent(false);roamGoal=null;plannedDestination=null;repath=0;
        roamRetry=tickCount+(v10Model()?PursuerRoutePolicy.V10_ROAM_RETRY_TICKS:PursuerRoutePolicy.ROAM_RETRY_TICKS);
        nextHuntRoute=Math.max(nextHuntRoute,tickCount+PursuerRoutePolicy.RETRY_TICKS);
        routeFailures++;
        routeProgress.reset();monitoredPath=null;monitoredNode=-1;
        if(v10Model()&&searchAnchor==null&&acousticSearchSince<0)tryEdgeEscape(heard);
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
        if(continueEdgeEscape())return;
        if(navigate(sample,v10Model()?PursuerHuntRules.PATROL_SPEED:PursuerHuntRules.RUN_SPEED)){
            if(verticalPlan==null&&crawlPlan==null)setRunIntent(!v10Model());return;
        }
        if(v10Model()&&routeFailures>=2&&tryEdgeEscape(sample))return;
        // Do not start orbiting an unreachable sample far away.
        if(routeFailures>=3&&(!v10Model()||position().distanceToSqr(sample)<=16)){acousticSearch(sample);return;}
        if(v10Model()&&routeFailures>0&&tryLocalRecovery(sample,false))return;
        holdPosition();
    }
    // Voice and operator probes always take the non-publishing path.
    void hear(Vec3 source,ServerPlayer player){
        hear(source,player,false);
    }
    void hearWorldSound(Vec3 source,ServerPlayer player){
        hear(source,player,true);
    }
    private void hear(Vec3 source,ServerPlayer player,boolean worldSound){
        if(nightPatrol()||grabScene()!=0)return;
        if(acousticOnly()){hearAcoustic(source,player,55);return;}
        if(comparisonPreview())return;
        if(transforming()||repelling()||!isAlive()||tickCount<ignoreUntil)return;
        ensureBounds();
        if(!canSampleSound(source)||player!=null&&!validPlayer(player))return;
        if(visualConfirmed()&&focusedPlayer!=null&&visiblePlayer(resolve(focusedPlayer)))return;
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
        if(!inside(source)){
            // A real, accepted upright sample is sufficient to re-center an
            // ordinary patrol. Never expand an event's fixed BLACKOUT bounds.
            BlockPos middle=BlockPos.containing(position().lerp(source,.5));
            bounds=new BlackoutRegion(middle.getX(),middle.getY(),middle.getZ(),
                    PursuerHuntRules.ROAM_RADIUS,PursuerHuntRules.ROAM_HEIGHT);
        }
        if(newEvidence&&TRACE_MOTION)System.out.println("[WTY PURSUER SENSOR] HEARD distance="+String.format(java.util.Locale.ROOT,"%.1f",position().distanceTo(source)));
        if(!v10Model())lowerPosture();
        everEngaged=true;heard=source;heardPlayer=id;
        // Repeated footsteps near the same search origin must not restart the sweep.
        if(newEvidence||searchAnchor!=null&&PursuerRoutePolicy.newSearchOrigin(searchAnchor.distanceToSqr(source))){
            if(searchAnchor!=null&&v10Model()){roamGoal=null;getNavigation().stop();roamRetry=0;}
            resetSearch();
        }
        // Sound refreshes evidence without interrupting a committed light reaction or attack.
        if(lightMode!=0||attackPose>0||crawlPlan!=null||verticalPlan!=null||testingLight())return;
        if(v10Model()&&uprightStage()>0){
            attention.resumePursuit();entityData.set(TARGET_AGE,-1);entityData.set(INVESTIGATING,true);return;
        }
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
    private boolean validPlayer(ServerPlayer p){
        return p!=null&&p.isAlive()&&!p.isCreative()&&!p.isSpectator()&&p.serverLevel()==level();
    }
    private boolean eligibleTarget(ServerPlayer p){
        return validPlayer(p)&&inside(p.position());
    }
    private boolean visiblePlayer(ServerPlayer p){return sensors.track(p,this::eligibleTarget);}
    private boolean eligibleMemoryTarget(ServerPlayer p){
        if(!validPlayer(p)||!canSampleSound(p.position()))return false;
        if(targetMemory.accepts(p.getUUID(),tickCount))return true;
        var old=targetMemory.current(tickCount);
        return !acousticOnly()&&old!=null&&tickCount-old.tick()>=20&&!visiblePlayer(resolve(focusedPlayer));
    }
    private ServerPlayer senseTarget(){
        if(acousticOnly())return null;
        var evidence=targetMemory.current(tickCount);
        UUID known=evidence==null?null:evidence.player();
        // Once line of sight breaks, reacquisition must pass the cone again.
        ServerPlayer remembered=resolve(known);
        ServerPlayer tracked=visualConfirmed()&&targetMemory.tracking(tickCount)?remembered:null;
        return sensors.visualTarget(tracked,remembered,true,this::eligibleTarget);
    }
    private void rememberSight(ServerPlayer p){
        var old=targetMemory.current(tickCount);
        if(!targetMemory.accepts(p.getUUID(),tickCount))targetMemory.clear();
        if(!targetMemory.observe(p.getUUID(),p.position(),tickCount,PursuerTargetMemory.Sense.SIGHT))return;
        if(TRACE_MOTION&&(old==null||old.sense()!=PursuerTargetMemory.Sense.SIGHT||!p.getUUID().equals(old.player())))
            System.out.println("[WTY PURSUER SENSOR] SEEN distance="+String.format(java.util.Locale.ROOT,"%.1f",distanceTo(p)));
        if(!v10Model())lowerPosture();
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
        pendingAttack=v9Preview()?target.getUUID():null;
        strikeSoundPosition=null;
        if(!v9Preview())target.hurt(damageSources().mobAttack(this),4.0f);
        faceBoundary(target.position());lockedBodyYaw=yBodyRot;
        beginSwipe();
    }
    private void beginSwipe(){
        holdPosition();
        attackPose=v9Preview()?authoredSwipeTicks():16;entityData.set(ATTACK_POSE,attackPose);
        attackDelay=v9Preview()?Math.max(authoredSwipeTicks()+4,PursuerHuntRules.ATTACK_COOLDOWN):PursuerHuntRules.ATTACK_COOLDOWN;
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
    private int lightAt(Vec3 pos){return sensors.light(pos);}
    private int bodyLight(Vec3 pos){return sensors.bodyLight(pos);}
    private int playerLight(ServerPlayer p){return sensors.playerLight(p);}
    private boolean permittedSegment(Vec3 from,Vec3 to,int safe,int last){
        Vec3 d=to.subtract(from);
        double radius=sensors.lightRadius();
        double t=0;
        while(t<1){
            double next=Math.min(PursuerLightRules.nextFace(from.y,d.y,t),
                    Math.min(PursuerLightRules.nextFootprintChange(from.x,d.x,radius,t),
                             PursuerLightRules.nextFootprintChange(from.z,d.z,radius,t)));
            // Every distinct open interval plus the exact endpoint (an integer
            // coordinate may already belong to a different voxel).
            Vec3 sample=from.lerp(to,(t+next)*.5);
            if(!validSample(sample))return false;
            if(!nightPatrol()){
                int light=bodyLight(sample);
                if(!PursuerLightRules.canMove(last,light,safe,PursuerAdaptation.repelThreshold()))return false;
                last=light;
            }
            t=next;
        }
        return validSample(to)&&(nightPatrol()||PursuerLightRules.canMove(last,bodyLight(to),safe,PursuerAdaptation.repelThreshold()));
    }
    private boolean validSample(Vec3 sample){
        BlockPos pos=BlockPos.containing(sample);
        return inside(sample)&&(v10Model()?PursuerTerrain.loaded(this,sample):level().hasChunkAt(pos))
                &&!level().getFluidState(pos).is(net.minecraft.tags.FluidTags.LAVA);
    }
    boolean permittedLeg(Vec3 from,Vec3 to){return permittedLeg(from,to,tolerance());}
    private boolean permittedLeg(Vec3 from,Vec3 to,int safe){
        int initial=nightPatrol()?0:bodyLight(from);
        if(Math.abs(from.y-to.y)<.05)return permittedSegment(from,to,safe,initial);
        Vec3 corner=to.y>from.y?new Vec3(from.x,to.y,from.z):new Vec3(to.x,from.y,to.z);
        return permittedSegment(from,corner,safe,initial)
                &&permittedSegment(corner,to,safe,nightPatrol()?0:bodyLight(corner));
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
    /** Constrain existing self motion to the committed centerline. Vertical
     * motion, collision, fall damage and step-up resolution remain vanilla. */
    private Vec3 v10Stride(Vec3 motion){
        if(crawlPlan!=null&&lightMode==0)return crawlStride(motion);
        if(isInWater()||isInLava())return motion;
        var driver=driver();
        if(!onGround()&&driver!=PursuerMotionPolicy.Driver.PATH)return motion;
        double horizontal=motion.horizontalDistance();
        double cap=stalking()&&!runIntent?PursuerMotionPolicy.STALK_STEP:runIntent?PursuerMotionPolicy.RUN_STEP:PursuerMotionPolicy.WALK_STEP;
        if(driver==PursuerMotionPolicy.Driver.PATH){
            Vec3 delta=getNavigation().getPath().getNextEntityPos(this).subtract(position());
            double distance=delta.horizontalDistance();
            if(distance<.0001)return new Vec3(0,motion.y,0);
            double scale=Math.min(distance,Math.min(horizontal,cap))/distance;
            return new Vec3(delta.x*scale,motion.y,delta.z*scale);
        }
        double factor=PursuerMotionPolicy.capFactor(horizontal,cap);
        return new Vec3(motion.x*factor,motion.y,motion.z*factor);
    }
    @Override public void move(MoverType type,Vec3 movement){
        if(!level().isClientSide&&comparisonPreview())return;
        // The vertical phases own their checked native collision move once per tick.
        if(!level().isClientSide&&verticalPlan!=null&&type==MoverType.SELF)return;
        if(!level().isClientSide&&lightMode==3&&!repelling()&&!transforming())return;
        if(!level().isClientSide&&type==MoverType.SELF&&lightMode==2){super.move(type,new Vec3(0,movement.y,0));return;}
        if(!level().isClientSide&&type==MoverType.SELF&&v9Preview()&&!repelling()&&!transforming())
            movement=v10Model()?v10Stride(movement):v9Stride(movement);
        if(!level().isClientSide&&type==MoverType.SELF&&bounds!=null&&!repelling()&&!transforming()
                &&movement.horizontalDistanceSqr()>0.000001){
            Vec3 from=position();
            if(!permittedSegment(from,from.add(movement),tolerance(),nightPatrol()?0:bodyLight(from))){
                lightBlockedMovement=true;
                setDeltaMovement(0,getDeltaMovement().y,0);
                super.move(type,new Vec3(0,movement.y,0));
                return;
            }
        }
        super.move(type,movement);
    }
    private record RouteCheck(PursuerRoutePolicy.RouteFault fault,Vec3 from,Vec3 to){}
    private boolean darkPath(Path path){return darkPath(path,Integer.MAX_VALUE);}
    private boolean darkPath(Path path,int maxNodes){
        return inspectRoute(path,maxNodes).fault()==PursuerRoutePolicy.RouteFault.NONE;
    }
    private RouteCheck inspectRoute(Path path,int maxNodes){
        var none=PursuerRoutePolicy.RouteFault.NONE;
        var constraint=PursuerRoutePolicy.RouteFault.CONSTRAINT;
        var terrain=PursuerRoutePolicy.RouteFault.TERRAIN;
        Vec3 from=position();
        if(path==null||path.getNodeCount()==0)return new RouteCheck(constraint,from,from);
        int safe=tolerance(),last=nightPatrol()?0:bodyLight(from);
        for(int i=path.getNextNodeIndex();i<path.getNodeCount()&&i-path.getNextNodeIndex()<maxNodes;i++){
            Vec3 point=path.getEntityPosAtNode(this,i);
            if(v10Model())point=PursuerTerrain.groundPoint(this,point);
            // Classify region/light/unloaded failures before learning a physical obstruction.
            if(!(v10Model()?permittedLeg(from,point,safe):permittedSegment(from,point,safe,last)))
                return new RouteCheck(constraint,from,point);
            if(v10Model()){
                if(!PursuerTerrain.unoccupied(this,from,point))return new RouteCheck(constraint,from,point);
                if(!PursuerTerrain.clear(this,point)
                        ||!isInWater()&&(!PursuerTerrain.supported(this,point)||!PursuerTerrain.passage(this,from,point)))
                    return new RouteCheck(terrain,from,point);
            }
            if(!nightPatrol())last=bodyLight(point);
            from=point;
        }
        return new RouteCheck(last<=safe||maxNodes!=Integer.MAX_VALUE?none:constraint,from,from);
    }
    private void validateActiveRoute(){
        var path=getNavigation().getPath();
        if(path==null||getNavigation().isDone())return;
        RouteCheck check=inspectRoute(path,2);
        if(check.fault()==PursuerRoutePolicy.RouteFault.NONE)return;
        boolean ordinary=lightMode==0&&!targeting()&&attackPose==0&&uprightStage()==0&&!silenceIntro();
        routeRejection=check.fault().name();
        if(check.fault()==PursuerRoutePolicy.RouteFault.TERRAIN)rejectedTerrainRoutes++;
        else rejectedConstraintRoutes++;
        if(v10Model()&&PursuerRoutePolicy.learnObstacle(check.fault(),ordinary)&&onGround()
                &&position().distanceToSqr(check.from())<.01){
            localNavigator.failed(check.from(),check.to());
            routeFailures++;
        }
        getNavigation().stop();
        roamGoal=null;plannedDestination=null;edgeEscapeGoal=null;
        repath=0;roamRetry=0;nextHuntRoute=0;
        // Clear movement left over from the cancelled waypoint, not the sensory evidence.
        setSpeed(0);setXxa(0);setZza(0);
        setDeltaMovement(0,getDeltaMovement().y,0);
        if(TRACE_MOTION)System.out.println("[WTY PURSUER ROUTE] reject="+routeRejection+" from="+check.from()+" to="+check.to());
    }
    private void patrol(){roam(null);}
    private void faceNightOwner(ServerPlayer owner){
        Vec3 delta=owner.position().subtract(position());
        if(delta.horizontalDistanceSqr()>0.01){
            float goal=(float)Math.toDegrees(Math.atan2(-delta.x,delta.z));
            float yaw=getYRot()+Mth.clamp(Mth.wrapDegrees(goal-getYRot()),-10f,10f);
            setYRot(yaw);setYBodyRot(yaw);setYHeadRot(yaw);
        }
        lookAtEvidence(owner.getEyePosition());
    }
    private void tickNightPatrol(){
        var server=(ServerLevel)level();
        var owner=server.getServer().getPlayerList().getPlayer(nightOwner);
        if(owner==null||owner.level()!=level()||!owner.isAlive()||owner.isSleeping()
                ||!NocturnalPresenceRules.night(server.getDayTime())){discard();return;}
        // Orbit normally, but a nearby visible player can provoke a real hunt.
        entityData.set(VISUAL_CONFIRMED,false);entityData.set(EYE_LEVEL,0);
        entityData.set(INVESTIGATING,false);entityData.set(V9_STALKING,true);
        setRunIntent(false);updateRoamMotion();
        if(shortDropGoal!=null)return;
        Vec3 anchor=owner.position();
        double distance=position().subtract(anchor).horizontalDistance();
        double actualDistance=distanceTo(owner);
        boolean clear=hasLineOfSight(owner);
        boolean close=NocturnalPresenceRules.closeFocus(actualDistance,clear);
        int repel=PursuerAdaptation.repelThreshold();
        int safe=PursuerLightRules.huntTolerance(PursuerAdaptation.tolerance(server),repel,false);
        int ownLight=bodyLight(position());
        boolean vulnerable=close&&validPlayer(owner)&&inside(anchor)
                &&!PursuerLightRules.directlyRepelled(ownLight,repel)
                &&PursuerLightRules.canAttack(ownLight,playerLight(owner),safe);
        nightThreatTicks=NocturnalPresenceRules.threatTicks(nightThreatTicks,close,vulnerable);
        if(close){
            // Close encounters bypass the ordinary observation cooldown.
            observationPoint=owner.getEyePosition();observeUntil=tickCount+40;
            nextObservation=observeUntil+100;
            roamGoal=null;holdPosition();faceNightOwner(owner);
            if(NocturnalPresenceRules.readyToHunt(nightThreatTicks)){
                nightOwner=null;nightThreatTicks=0;observationPoint=null;
                entityData.set(V9_STALKING,false);entityData.set(VISUAL_CONFIRMED,true);
                rememberSight(owner);
            }
            return;
        }
        if(!observing()&&tickCount>=nextObservation&&tickCount%10==0)observeNight(owner);
        if(observing()&&actualDistance<=18&&clear){
            observationPoint=owner.getEyePosition();
            roamGoal=null;holdPosition();faceNightOwner(owner);
            return;
        }
        observationPoint=null;
        if(clear&&actualDistance<=18&&v10Model())lookAtEvidence(owner.getEyePosition());
        if(continueEdgeEscape())return;
        if(roamGoal!=null&&!getNavigation().isDone()&&roamStall<PursuerRoutePolicy.STALL_TICKS
                &&roamGoal.subtract(anchor).horizontalDistance()<=20
                &&(distance>=5||roamGoal.distanceToSqr(anchor)>position().distanceToSqr(anchor))&&darkPath(getNavigation().getPath(),2))return;
        getNavigation().stop();roamGoal=null;
        if(tickCount<roamRetry)return;
        roamRetry=tickCount+(v10Model()?PursuerRoutePolicy.V10_ROAM_RETRY_TICKS:PursuerRoutePolicy.ROAM_RETRY_TICKS);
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
                if(tryBeginVertical(point,false,path,true)||tryBeginCrawl(point,false,path,true)){
                    nightOrbitAngle=angle;nightOrbitStep++;return;
                }
                if(path!=null&&followRoute(path,PursuerHuntRules.PATROL_SPEED)){
                    roamGoal=v10Model()?PursuerTerrain.groundPoint(this,path.getEntityPosAtNode(this,path.getNodeCount()-1)):point;roamStall=0;nightOrbitAngle=angle;nightOrbitStep++;
                    if(v10Model())roamRetry=0;
                    return;
                }
            }
        }
        // A blocked orbit must not become unrestricted wandering away from the owner.
        // Try short local legs that stay nearby (or reduce separation if already far).
        for(int i=0;i<4;i++){
            double angle=nightOrbitAngle+i*Math.PI/2;
            Vec3 point=position().add(Math.cos(angle)*4,0,Math.sin(angle)*4);
            double separation=point.subtract(anchor).horizontalDistance();
            if(separation>20&&separation>=distance)continue;
            Path path=route(point);
            if(path==null)continue;
            Vec3 end=PursuerTerrain.groundPoint(this,path.getEntityPosAtNode(this,path.getNodeCount()-1));
            double endDistance=end.subtract(anchor).horizontalDistance();
            if(endDistance>20&&endDistance>=distance||end.distanceToSqr(position())<4)continue;
            if(followRoute(path,PursuerHuntRules.PATROL_SPEED)){
                roamGoal=end;roamStall=0;nightOrbitAngle=angle;return;
            }
        }
        holdPosition();roamRetry=tickCount+NocturnalPresenceRules.RETRY_TICKS;
        if(clear&&actualDistance<=18)faceNightOwner(owner);
    }
    private void clearBoundary(){
        boundaryAge=nextBoundaryRoute=0;boundaryAnchor=lastBoundaryGoal=null;lastBoundaryPosition=null;
        stalledTicks=failedLightEscapes=edgeRetry=0;settledLight=-1;
        lightMode(0);
    }
    private void abandon(){
        cancelVertical(false);cancelShortDrop();clearDirectPursuit();edgeEscapeGoal=null;descentCandidate=null;
        clearBoundary();targetMemory.clear();attention.clear();heard=null;heardPlayer=focusedPlayer=null;resetSearch();nextHuntRoute=0;
        entityData.set(VISUAL_CONFIRMED,false);entityData.set(INVESTIGATING,false);eyeGrace=0;entityData.set(EYE_LEVEL,0);
        getNavigation().stop();setRunIntent(false);ignoreUntil=tickCount+(acousticOnly()?200:20);roamGoal=null;roamRetry=tickCount+(v10Model()?PursuerRoutePolicy.V10_ROAM_RETRY_TICKS:PursuerRoutePolicy.ROAM_RETRY_TICKS);
        if(natural)discard();
    }
    /** Full-footprint support for a recovery endpoint; normal pathfinding still
     * handles uneven ground and ordinary steps. Never load chunks to probe terrain. */
    private boolean recoveryFootprint(Vec3 at){
        if(!inside(at)||!level().hasChunkAt(BlockPos.containing(at)))return false;
        if(v10Model())return PursuerTerrain.stable(this,at);
        var box=getBoundingBox().move(at.subtract(position()));
        if(!level().noCollision(this,box))return false;
        double r=Math.max(0.15,getBbWidth()*0.5-0.15);
        for(double x:new double[]{-r,r})for(double z:new double[]{-r,r}){
            var foot=BlockPos.containing(at.add(x,-0.10,z));
            if(!level().hasChunkAt(foot)||level().getFluidState(foot).is(net.minecraft.tags.FluidTags.LAVA)
                    ||level().getBlockState(foot).getCollisionShape(level(),foot).isEmpty())return false;
        }
        return !level().noCollision(this,box.move(0,-0.12,0));
    }
    private boolean edgeAhead(Vec3 at){
        // Only classify a drop if the center is unsupported, not simply because a wall is present.
        var foot=BlockPos.containing(at.add(0,-0.15,0));
        var feet=BlockPos.containing(at);
        return inside(at)&&level().hasChunkAt(foot)&&level().hasChunkAt(feet)
            &&level().getBlockState(foot).getCollisionShape(level(),foot).isEmpty()
            &&level().getBlockState(feet).getCollisionShape(level(),feet).isEmpty();
    }
    private void probeDescent(Vec3 origin,Vec3 direction,Vec3 target){
        if(descentCandidate!=null)return;
        // Advisory only: no movement, no fall-damage change, no special animation.
        Vec3 lip=origin.add(direction.scale(3.0));
        if(!edgeAhead(lip))return;
        for(int drop=2;drop<=PursuerRoutePolicy.MAX_DESCENT_PROBE;drop++){
            Vec3 landing=lip.add(0,-drop,0);
            if(!inside(landing)||!level().hasChunkAt(BlockPos.containing(landing)))break;
            if(!recoveryFootprint(landing))continue;
            if(target!=null&&landing.distanceToSqr(target)>=origin.distanceToSqr(target))continue;
            var column=getBoundingBox().move(landing.subtract(origin)).expandTowards(0,drop,0);
            if(!level().noCollision(this,column)||!permittedSegment(origin,lip,tolerance(),bodyLight(origin))
                    ||!permittedSegment(lip,landing,tolerance(),bodyLight(lip)))break;
            descentCandidate=new DescentCandidate(origin,landing,drop,tickCount);
            if(TRACE_MOTION)System.out.println("[WTY PURSUER DESCENT] candidate="+descentCandidate);
            break;
        }
    }
    private void cancelShortDrop(){
        if(shortDropGoal==null)return;
        shortDropGoal=null;setSpeed(0);setXxa(0);setZza(0);
        setDeltaMovement(0,getDeltaMovement().y,0);
        getMoveControl().setWantedPosition(getX(),getY(),getZ(),0);
        nextHuntRoute=0;repath=0;
    }
    /** A small ledge is ordinary locomotion. Keep gravity and collision active. */
    private boolean shortDropAllowed(){
        return v10Model()&&lightMode==0&&!targeting()&&!repelling()&&!transforming()
            &&attackPose==0&&uprightStage()==0&&!silenceIntro()&&!isInWater()&&!isInLava();
    }
    private boolean continueShortDrop(){
        if(shortDropGoal==null)return false;
        if(!shortDropAllowed()||tickCount>=shortDropUntil||lightBlockedMovement
                ||getY()<shortDropGoal.y-0.5||!recoveryFootprint(shortDropGoal)){
            cancelShortDrop();return false;
        }
        if(onGround()&&getY()<shortDropStartY-0.5&&Math.abs(getY()-shortDropGoal.y)<=0.35
                &&position().subtract(shortDropGoal).horizontalDistance()<=0.85){
            if(TRACE_MOTION)System.out.println("[WTY PURSUER DESCENT] short drop completed at "+position());
            cancelShortDrop();return false;
        }
        setRunIntent(false);return true;
    }
    private void tickShortDropSteering(){
        patrolSteered=true;
        Vec3 delta=shortDropGoal.subtract(position());
        double distance=delta.horizontalDistance();
        Vec3 velocity=getDeltaMovement();
        if(distance<=0.35){
            setSpeed(0);setXxa(0);setZza(0);
            setDeltaMovement(0,velocity.y,0);return;
        }
        float desired=(float)Math.toDegrees(Math.atan2(-delta.x,delta.z));
        float yaw=getYRot()+PursuerMotionPolicy.patrolTurnDelta(getYRot(),desired);
        setYRot(yaw);setYBodyRot(yaw);setYHeadRot(yaw);
        float error=Mth.wrapDegrees(desired-yaw);
        double speed=PursuerMotionPolicy.patrolSpeed(false,error)*Math.min(1,distance/0.85);
        setXxa(0);setSpeed((float)(speed*getAttributeValue(Attributes.MOVEMENT_SPEED)));
        double radians=Math.toRadians(yaw),x=-Math.sin(radians),z=Math.cos(radians);
        double forward=Math.max(0,velocity.x*x+velocity.z*z);
        if(Math.abs(error)>35)forward*=0.25;
        setDeltaMovement(x*forward,velocity.y,z*forward);
    }
    private boolean tryShortDrop(Vec3 target){
        if(!shortDropAllowed()||!onGround())return false;
        Vec3 origin=position();
        Vec3 best=null;double bestRank=Double.NEGATIVE_INFINITY;
        for(int i=0;i<8;i++){
            double angle=i*Math.PI/4;
            Vec3 direction=new Vec3(Math.cos(angle),0,Math.sin(angle));
            for(double reach:new double[]{2.5,3.5,4.5}){
                Vec3 lip=origin.add(direction.scale(reach));
                if(!edgeAhead(lip))continue;
                for(int drop=1;drop<=PursuerRoutePolicy.ORDINARY_DROP_BLOCKS;drop++){
                    Vec3 landing=lip.add(0,-drop,0);
                    if(!recoveryFootprint(landing))continue;
                    if(!PursuerRoutePolicy.ordinaryDrop(origin.y-landing.y))continue;
                    if(target!=null&&landing.distanceToSqr(target)>=origin.distanceToSqr(target))continue;
                    if(!permittedSegment(origin,lip,tolerance(),bodyLight(origin))
                            ||!permittedSegment(lip,landing,tolerance(),bodyLight(lip)))continue;
                    var column=getBoundingBox().move(landing.subtract(origin)).expandTowards(0,drop,0);
                    if(!level().noCollision(this,column))continue;
                    boolean clear=true;
                    int samples=(int)Math.ceil(reach/0.35);
                    for(int j=1;j<=samples;j++){
                        Vec3 offset=direction.scale(reach*j/samples);
                        if(!level().noCollision(this,getBoundingBox().move(offset))){clear=false;break;}
                    }
                    if(!clear)continue;
                    double rank=target!=null?origin.distanceTo(target)-landing.distanceTo(target):
                        direction.dot(new Vec3(-Math.sin(Math.toRadians(getYRot())),0,Math.cos(Math.toRadians(getYRot()))));
                    rank-=reach*0.08+drop*0.05;
                    if(rank>bestRank){best=landing;bestRank=rank;}
                }
            }
        }
        if(best==null)return false;
        clearDirectPursuit();getNavigation().stop();edgeEscapeGoal=null;descentCandidate=null;
        roamGoal=null;plannedDestination=null;setRunIntent(false);
        shortDropGoal=best;shortDropStartY=getY();shortDropUntil=tickCount+PursuerRoutePolicy.ORDINARY_DROP_TIMEOUT;
        if(TRACE_MOTION)System.out.println("[WTY PURSUER DESCENT] ordinary drop to "+best);
        return true;
    }
    private boolean continueEdgeEscape(){
        if(edgeEscapeGoal==null)return false;
        if(tickCount>=edgeEscapeUntil||getNavigation().isDone()||lightMode!=0
                ||repelling()||transforming()||!darkPath(getNavigation().getPath(),2)){
            edgeEscapeGoal=null;roamGoal=null;getNavigation().stop();
            setRunIntent(false);nextHuntRoute=0;repath=0;return false;
        }
        return true;
    }
    private boolean tryEdgeEscape(Vec3 target){
        if(!v10Model()||tickCount<edgeEscapeRetry||!onGround()||lightMode!=0||targeting()
                ||repelling()||transforming()||attackPose>0||uprightStage()>0||isInWater()||isInLava())return false;
        edgeEscapeRetry=tickCount+PursuerRoutePolicy.EDGE_RETRY_TICKS;
        Vec3 origin=position(),away=Vec3.ZERO;
        descentCandidate=null;
        int edges=0;
        for(int i=0;i<8;i++){
            double angle=i*Math.PI/4;
            Vec3 direction=new Vec3(Math.cos(angle),0,Math.sin(angle));
            if(!edgeAhead(origin.add(direction.scale(1.75)))&&!edgeAhead(origin.add(direction.scale(2.5))))continue;
            edges++;away=away.subtract(direction);
            probeDescent(origin,direction,target);
        }
        if(edges==0)return false;
        if(tryBeginVertical(target))return true;
        if(tryShortDrop(target))return true;
        final Vec3 retreat=away.normalize();
        record Escape(Vec3 point,double rank){}
        var options=new java.util.ArrayList<Escape>();
        var visited=new java.util.HashSet<BlockPos>();
        for(int radius:new int[]{3,5,7})for(int i=0;i<8;i++){
            double angle=i*Math.PI/4;
            Vec3 d=new Vec3(Math.cos(angle),0,Math.sin(angle));
            BlockPos at=BlockPos.containing(origin.add(d.scale(radius)));
            if(!visited.add(at)||failedNodes.contains(at.asLong(),tickCount))continue;
            Vec3 point=Vec3.atBottomCenterOf(at);
            if(!recoveryFootprint(point)||(!nightPatrol()&&bodyLight(point)>tolerance()))continue;
            options.add(new Escape(point,PursuerRoutePolicy.edgeEscapeScore(d.dot(retreat),radius)));
        }
        options.sort(java.util.Comparator.comparingDouble(Escape::rank).reversed());
        for(var option:options.stream().limit(6).toList()){
            Path path=route(option.point());
            if(path==null||!recoveryFootprint(path.getEntityPosAtNode(this,path.getNodeCount()-1)))continue;
            // Keep the current gait controller and native collision handling.
            clearDirectPursuit();
            if(!followRoute(path,PursuerHuntRules.PATROL_SPEED))continue;
            edgeEscapeGoal=option.point();edgeEscapeUntil=tickCount+PursuerRoutePolicy.EDGE_ESCAPE_TICKS;
            roamGoal=edgeEscapeGoal;plannedDestination=null;roamStall=0;repath=0;
            routeProgress.reset();monitoredPath=null;monitoredNode=-1;setRunIntent(false);
            if(TRACE_MOTION)System.out.println("[WTY PURSUER EDGE] retreat="+edgeEscapeGoal+" edges="+edges);
            return true;
        }
        return false;
    }
    /** Bounded alternative path selection on flat or uneven supported terrain.
     * Keep the current evidence and let the native navigation complete a detour. */
    private boolean tryLocalRecovery(Vec3 target,boolean running){
        if(!v10Model()||tickCount<localRecoveryRetry||!onGround()||lightMode!=0
                ||targeting()||repelling()||transforming()||attackPose>0||uprightStage()>0
                ||isInWater()||isInLava())return false;
        localRecoveryRetry=tickCount+PursuerRoutePolicy.LOCAL_RECOVERY_RETRY;
        Vec3 origin=position();
        double heading=target==null?Math.toRadians(getYRot()+90):Math.atan2(target.z-origin.z,target.x-origin.x);
        record Option(Vec3 point,double rank){}
        var options=new java.util.ArrayList<Option>();
        var visited=new java.util.HashSet<BlockPos>();
        for(int radius:new int[]{4,7})for(int i=0;i<8;i++){
            double angle=heading+i*Math.PI/4;
            BlockPos base=BlockPos.containing(origin.add(Math.cos(angle)*radius,0,Math.sin(angle)*radius));
            if(caveNavigation()){
                for(Vec3 point:PursuerTerrain.floors(this,Vec3.atBottomCenterOf(base),6,4)){
                    if(!inside(point)||bodyLight(point)>tolerance()||failedNodes.contains(BlockPos.containing(point).asLong(),tickCount)
                            ||lastLocalRecovery!=null&&point.distanceToSqr(lastLocalRecovery)<9)continue;
                    double progress=target==null?0:origin.distanceTo(target)-point.distanceTo(target);
                    options.add(new Option(point,PursuerRoutePolicy.localRecoveryScore(progress,Math.cos(angle-heading),radius)-caveRevisit(point)));
                }
                continue;
            }
            for(int dy:new int[]{0,-1,1,-2,2,-3}){
                BlockPos at=base.above(dy);
                if(!visited.add(at)||failedNodes.contains(at.asLong(),tickCount))continue;
                Vec3 point=Vec3.atBottomCenterOf(at);
                if(lastLocalRecovery!=null&&point.distanceToSqr(lastLocalRecovery)<9)continue;
                if(!recoveryFootprint(point)||!nightPatrol()&&bodyLight(point)>tolerance())continue;
                double progress=target==null?0:origin.distanceTo(target)-point.distanceTo(target);
                options.add(new Option(point,PursuerRoutePolicy.localRecoveryScore(progress,Math.cos(angle-heading),radius)));
                break;
            }
        }
        options.sort(java.util.Comparator.comparingDouble(Option::rank).reversed());
        for(var option:options.stream().limit(6).toList()){
            Path path=route(option.point());
            if(path==null)continue;
            Vec3 end=PursuerTerrain.groundPoint(this,path.getEntityPosAtNode(this,path.getNodeCount()-1));
            if(caveNavigation()?(!PursuerTerrain.clear(this,end)||!PursuerTerrain.supported(this,end)):!recoveryFootprint(end))continue;
            clearDirectPursuit();
            if(!followRoute(path,running?PursuerHuntRules.RUN_SPEED:PursuerHuntRules.PATROL_SPEED))continue;
            // Use the same route lease as edge recovery; it prevents hunt replans
            // from cancelling a detour on the very next tick.
            edgeEscapeGoal=end;edgeEscapeUntil=tickCount+PursuerRoutePolicy.LOCAL_RECOVERY_TICKS;
            if(caveNavigation())rememberCaveGoal(end);
            lastLocalRecovery=origin;roamGoal=edgeEscapeGoal;plannedDestination=null;roamStall=0;
            routeProgress.reset();monitoredPath=null;monitoredNode=-1;
            setRunIntent(running);
            if(TRACE_MOTION)System.out.println("[WTY PURSUER RECOVERY] local goal="+edgeEscapeGoal+" target="+target);
            return true;
        }
        return false;
    }
    /** Convert a desired body center to the pathfinder's footprint anchor, not a player-sized block center. */
    private Path createSizedPath(Vec3 target,int accuracy){
        if(!v10Model())return getNavigation().createPath(BlockPos.containing(target),accuracy);
        var goals=new java.util.LinkedHashSet<BlockPos>();
        double offset=PursuerNavigationSize.nodeOffset(getBbWidth());
        int lowX=Mth.floor(target.x-offset),lowZ=Mth.floor(target.z-offset);
        for(int x=lowX;x<=lowX+1;x++)for(int z=lowZ;z<=lowZ+1;z++){
            BlockPos node=new BlockPos(x,Mth.ceil(target.y-1e-7),z);
            Vec3 center=new Vec3(x+offset,node.getY(),z+offset);
            if(!inside(center)||!PursuerTerrain.loaded(this,center))continue;
            center=PursuerTerrain.groundPoint(this,center);
            if(!inside(center)||!PursuerTerrain.clear(this,center)||!PursuerTerrain.supported(this,center))continue;
            if(!nightPatrol()&&bodyLight(center)>tolerance())continue;
            goals.add(node);
        }
        if(goals.isEmpty())return null;
        return getNavigation().createPath(goals,accuracy);
    }
    private Path route(Vec3 target){
        if(!inside(target)||!level().hasChunkAt(BlockPos.containing(target)))return null;
        if(!nightPatrol()&&bodyLight(target)>tolerance())return null;
        var path=createSizedPath(target,0);
        if(path==null||!path.canReach())return null;
        if(usesFailedNode(path))return null;
        if(!darkPath(path))return null;
        return path;
    }
    private boolean usesFailedNode(Path path){
        Vec3 from=position();
        for(int i=path.getNextNodeIndex();i<Math.min(path.getNodeCount(),path.getNextNodeIndex()+3);i++){
            Vec3 point=path.getEntityPosAtNode(this,i);
            if(v10Model()){
                if(localNavigator.retryLater(from,point))return true;
                from=point;
            }else if(point.distanceToSqr(position())>0.25&&failedNodes.contains(BlockPos.containing(point).asLong(),tickCount))return true;
        }
        return false;
    }
    /** A hunt may use a useful partial route or approach a bright/unreachable target
     * from a reachable edge. All actual movement still obeys the light and collision rules. */
    private Path huntRoute(Vec3 target){
        if(!inside(target)||!level().hasChunkAt(BlockPos.containing(target)))return null;
        int safe=tolerance();
        double initial=position().distanceTo(target);
        Path direct=createSizedPath(target,0);
        boolean useful=usefulHuntPath(direct,target,initial,safe);
        if(useful&&direct.canReach())return direct;
        if(v10Model()){
            Path local=localTerrainRoute(target);
            if(usefulHuntPath(local,target,initial,safe))return local;
        }
        if(caveNavigation()){
            // A reachable cave route may first descend or move away from the sound.
            // Rank the final body position, not the first step of that route.
            Path best=useful?direct:null;
            double bestDistance=best==null?initial-0.35:PursuerTerrain.groundPoint(this,
                    best.getEntityPosAtNode(this,best.getNodeCount()-1)).distanceTo(target);
            if(best!=null&&best.canReach()&&bestDistance<=2.8)return best;
            int attempts=0;
            for(var option:caveGoals(target,target,false)){
                if(option.feet().distanceTo(target)>=bestDistance)continue;
                if(++attempts>PursuerRoutePolicy.CAVE_PATH_PROBES)break;
                Path candidate=createSizedPath(option.feet(),0);
                if(!usefulHuntPath(candidate,target,initial,safe))continue;
                double distance=PursuerTerrain.groundPoint(this,candidate.getEntityPosAtNode(this,candidate.getNodeCount()-1)).distanceTo(target);
                if(distance<bestDistance){best=candidate;bestDistance=distance;}
                if(bestDistance<=2.5)break;
            }
            if(best!=null)return best;
        }
        if(useful)return direct;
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
                if(++attempts>(v10Model()?4:12))return best;
                Path path=createSizedPath(point,0);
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
        if(path==null||path.getNodeCount()<1||usesFailedNode(path))return false;
        Vec3 end=path.getEntityPosAtNode(this,path.getNodeCount()-1);
        if(v10Model())end=PursuerTerrain.groundPoint(this,end);
        return inside(end)&&bodyLight(end)<=safe&&end.distanceTo(target)<initial-0.35&&darkPath(path);
    }
    private void tickSoundSweep(){
        if(searchAnchor==null)return;
        soundSearchReached|=soundLocationReached(searchAnchor);
        if(tickCount-searchStarted<PursuerRoutePolicy.SEARCH_LISTEN_TICKS){holdPosition();return;}
        if(roamIndex>=PursuerRoutePolicy.SEARCH_MAX_POINTS&&getNavigation().isDone()){holdPosition();return;}
        roam(searchAnchor);
    }
    private void searchAroundEvidence(Vec3 anchor){
        targetMemory.endPursuit();
        if(v10Model()){
            if(searchAnchor==null){beginSoundSearch(anchor);}
            if(tickCount-searchStarted>=PursuerRoutePolicy.SEARCH_LIMIT_TICKS
                    ||roamIndex>=PursuerRoutePolicy.SEARCH_MAX_POINTS&&getNavigation().isDone()){
                if(!finishSoundInvestigation())roam(null);
                return;
            }
            entityData.set(INVESTIGATING,true);tickSoundSweep();return;
        }
        if(searchAnchor==null||searchAnchor.distanceToSqr(anchor)>4){
            searchAnchor=anchor;roamIndex=0;roamGoal=null;roamRetry=0;
            getNavigation().stop();
        }
        entityData.set(INVESTIGATING,true);
        roam(searchAnchor);
    }
    private void holdPosition(){
        cancelShortDrop();clearDirectPursuit();edgeEscapeGoal=null;
        getNavigation().stop();setRunIntent(false);runVisual=false;movingTicks=0;stationaryTicks=0;setSpeed(0);setDeltaMovement(0,getDeltaMovement().y,0);entityData.set(LOCOMOTION,0);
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
            if(path!=null&&followRoute(path,PursuerHuntRules.RUN_SPEED)){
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
        cancelVertical(false);stopTestingLight();entityData.set(PHYSICAL_ANIMATION,0);entityData.set(TERMINAL_VANISH,false);
        lowerPosture();
        holdPosition();faceBoundary(anchor);
        entityData.set(TARGET_AGE,-1);entityData.set(INVESTIGATING,false);
        cancelStrike();
        attention.clear();lightMode(3);
        // Terminal presentation owns the body; liquid motion and further decisions cannot interrupt it.
        setNoAi(true);setInvulnerable(true);setNoGravity(true);
        setDeltaMovement(Vec3.ZERO);clearFire();
        System.out.println("[WTY PURSUER] CORNERED -> ROAR -> EXIT");
    }
    private void tickCorneredExit(ServerLevel server){
        holdPosition();setDeltaMovement(Vec3.ZERO);clearFire();
        int roarTicks=v9Preview()?(PursuerV9Assets.v10Animations()?99:V9_CORNERED_ROAR_TICKS):CORNERED_ROAR_TICKS;
        int age=++modeAge;
        if(v10Model()&&PursuerV9Assets.fullAnimations()&&age>=roarTicks){
            entityData.set(TERMINAL_VANISH,true);
            if(age<roarTicks+PursuerAnimationCatalog.ticks(PursuerAnimationCatalog.id("shadow_vanish")))return;
        }
        if(age>=roarTicks){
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
        if(path!=null&&!followRoute(path,PursuerHuntRules.RUN_SPEED))return false;
        if(path==null)holdPosition();
        else {
            setDeltaMovement(0,getDeltaMovement().y,0);
            plannedDestination=anchor;
            plannedSpeed=PursuerHuntRules.RUN_SPEED;
            roamGoal=null;
            setRunIntent(true);
        }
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
        if(acousticOnly()){
            selectAcousticNoise();
            if(heard!=null&&tickCount-acousticSampleTick>=DeadSilenceHearing.MEMORY_TICKS){
                targetMemory.clear();attention.clear();heard=null;heardPlayer=null;
                resetSearch();acousticSearchSince=-1;acousticPriority=0;
            }
        }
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
    /** Short, straight chase on supported, unobstructed ground. The oversized V10
     * must not run toward successive offset block-node centers in open space. */
    private boolean directVisiblePursuit(Vec3 destination,boolean running){
        if(!v10Model()||!visualConfirmed()||acousticOnly()){directReason="ineligible";return false;}
        if(tickCount<directRetryUntil){directReason="path_cooldown";return false;}
        if(directGoal==null&&plannedDestination!=null&&!getNavigation().isDone()
                &&PursuerRoutePolicy.keepCommittedRoute(true,true,roamStall,plannedDestination.distanceToSqr(destination))){
            directReason="committed_path";return false;
        }
        Vec3 delta=destination.subtract(position());
        double distance=delta.horizontalDistance();
        if(!onGround()||isInWater()||isInLava()||Math.abs(delta.y)>0.25
                ||distance<=2.8||distance>PursuerHuntRules.SIGHT_RANGE){
            directReason="range_or_surface";return false;
        }
        // Check only the next local corridor, refreshing every server tick.
        double travel=Math.min(6.0,distance-2.7);
        Vec3 direction=new Vec3(delta.x/distance,0,delta.z/distance);
        Vec3 goal=position().add(direction.scale(travel));
        int safe=tolerance(),startLight=bodyLight(position());
        if(!permittedSegment(position(),goal,safe,startLight)){
            directReason="light_or_region";directRetryUntil=tickCount+8;return false;
        }
        if(!PursuerTerrain.unoccupied(this,position(),goal)||!PursuerTerrain.flatClear(this,position(),goal,true)){
            directReason="full_body_corridor";directRetryUntil=tickCount+8;return false;
        }
        if(directGoal==null){
            getNavigation().stop();roamGoal=null;plannedDestination=null;repath=0;
        }
        directGoal=goal;directReason="direct";
        setRunIntent(running);routeFailures=0;nextHuntRoute=0;
        return true;
    }
    private boolean navigate(Vec3 destination,double speed){
        clearDirectPursuit();
        if(repath>0)repath--;
        var oldPath=getNavigation().getPath();
        boolean valid=roamGoal==null&&plannedDestination!=null
                &&!getNavigation().isDone();
        double shift=valid?plannedDestination.distanceToSqr(destination):Double.POSITIVE_INFINITY;
        if(valid){
            // Evaluate both postures even when the standing planner found a detour.
            if(tryBeginVertical(destination,recentlyRunning(),oldPath,true))return true;
            if(tryBeginCrawl(destination,speed==PursuerHuntRules.RUN_SPEED,oldPath,true))return true;
            // Changing gait is not a new navigation objective.
            if(plannedSpeed!=speed){
                getNavigation().setSpeedModifier(speed);
                plannedSpeed=speed;
            }
            if(v10Model()){
                if(PursuerRoutePolicy.keepCommittedRoute(true,true,roamStall,shift))return true;
            }else if(PursuerRoutePolicy.keepRoute(repath,shift))return true;
        }
        if(tickCount<nextHuntRoute)
            return valid&&PursuerRoutePolicy.keepAfterFailedReplan(shift);
        repath=v10Model()&&visualConfirmed()?PursuerMotionPolicy.VISUAL_REPLAN_TICKS:PursuerRoutePolicy.REPLAN_TICKS;
        Path path=huntRoute(destination);
        if(tryBeginVertical(destination,recentlyRunning(),path,true))return true;
        if(tryBeginCrawl(destination,speed==PursuerHuntRules.RUN_SPEED,path,true))return true;
        if(path==null||!followRoute(path,speed)){
            nextHuntRoute=tickCount+(v10Model()?PursuerRoutePolicy.V10_HUNT_RETRY_TICKS:PursuerRoutePolicy.RETRY_TICKS);
            routeFailures++;
            // Do not destroy a usable path merely because a speculative update failed.
            if(valid&&getNavigation().getPath()==oldPath&&!getNavigation().isDone()
                    &&PursuerRoutePolicy.keepAfterFailedReplan(shift))return true;
            plannedDestination=null;holdPosition();return false;
        }
        plannedDestination=destination;plannedSpeed=speed;roamGoal=null;routeFailures=0;return true;
    }
    @Override public void jumpFromGround(){
        if(!v10Model())super.jumpFromGround();
    }
    /** One movement owner for authored vertical actions; no teleport or blocks altered. */
    private boolean verticalAllowed(){
        return AUTO_TRAVERSAL&&v10Model()&&PursuerV9Assets.fullAnimations()
                &&!targeting()&&!repelling()&&!transforming()
                &&!testingLight()&&lightMode==0&&attackPose==0&&uprightStage()==0&&crawlPlan==null
                &&!silenceIntro()&&!isInWater()&&!isInLava();
    }
    private boolean recentlyRunning(){return tickCount-lastRunningMotion<=5;}
    private boolean tryBeginVertical(Vec3 destination){return tryBeginVertical(destination,recentlyRunning());}
    private boolean tryBeginVertical(Vec3 destination,boolean running){
        return tryBeginVertical(destination,running,null,false);
    }
    private boolean tryBeginVertical(Vec3 destination,boolean running,Path ordinary,boolean compare){
        if(destination==null||!verticalAllowed()||verticalPlan!=null||!onGround()||tickCount<verticalRetry)return false;
        // Ordinary steps and an unobstructed short chase keep their normal gait.
        boolean levelGoal=Math.abs(destination.y-getY())<1.25;
        if(levelGoal&&compare&&ordinary!=null&&ordinary.canReach()&&ordinary.getNodeCount()>0
                &&ordinary.getEntityPosAtNode(this,ordinary.getNodeCount()-1).distanceTo(destination)<1.6
                &&ordinary.getNodeCount()<=position().distanceTo(destination)*1.35+2)return false;
        if(levelGoal&&position().distanceTo(destination)<.01)return false;
        verticalRetry=tickCount+16;
        var plan=PursuerVerticalPassage.find(position(),destination,running,PursuerVerticalPassage.world(this));
        if(plan==null){traversalProbe="vertical: no valid landing/clearance";return false;}
        if(compare&&ordinary!=null&&!ordinary.isDone()&&ordinary.getNodeCount()>0){
            Vec3 point=position();double cost=0;boolean sameEdge=false;
            for(int i=ordinary.getNextNodeIndex();i<ordinary.getNodeCount();i++){
                Vec3 next=PursuerTerrain.groundPoint(this,ordinary.getEntityPosAtNode(this,i));
                sameEdge|=PursuerVerticalPassage.sameVerticalLeg(plan,point,next);
                cost+=point.distanceTo(next);point=next;
            }
            double remaining=point.distanceTo(destination);
            if(!sameEdge&&!PursuerVerticalPassage.prefer(position(),plan,destination,cost,remaining,ordinary.canReach()&&remaining<=1.6)){
                traversalProbe="vertical: standing route shorter";return false;
            }
        }
        return beginVerticalPlan(plan);
    }
    private boolean beginVerticalPlan(PursuerVerticalPassage.Plan plan){
        traversalProbe="vertical: selected leap_impact height="+Math.abs(plan.landing().y-plan.entry().y);
        holdPosition();verticalPlan=plan;verticalPhase=0;verticalExpected=position();
        plannedDestination=null;roamGoal=null;routeFailures=0;roamStall=0;
        setNoGravity(true);setDeltaMovement(Vec3.ZERO);
        entityData.set(VERTICAL_SKILL,true);
        entityData.set(PHYSICAL_ANIMATION,PursuerVerticalPassage.CLIP);
        if(TRACE_MOTION)System.out.println("[WTY PURSUER VERTICAL] leap_impact "+plan.entry()+" -> "+plan.landing());
        return true;
    }
    private void cancelVertical(boolean landed){
        if(verticalPlan==null)return;
        verticalPlan=null;verticalExpected=null;verticalPhase=0;
        entityData.set(VERTICAL_SKILL,false);entityData.set(PHYSICAL_ANIMATION,0);
        setNoGravity(false);setDeltaMovement(Vec3.ZERO);setRunIntent(false);
        getNavigation().stop();plannedDestination=null;roamGoal=null;nextHuntRoute=0;repath=0;
        verticalRetry=tickCount+(landed?80:PursuerVerticalPassage.RETRY_TICKS);
        if(landed){routeFailures=0;fallDistance=0;}
        if(TRACE_MOTION)System.out.println("[WTY PURSUER VERTICAL] leap_impact "+(landed?"landed":"aborted")+" at "+position());
    }
    private void leapImpact(){
        if(!(level() instanceof ServerLevel world))return;
        double y=getY()+.12;
        world.explode(this,getX(),y,getZ(),1.5f,Level.ExplosionInteraction.NONE);
        world.sendParticles(ParticleTypes.CLOUD,getX(),y,getZ(),22,.85,.08,.85,.09);
        for(int i=0;i<12;i++){
            double angle=i*Math.PI/6;
            double x=getX()+Math.cos(angle)*.84,z=getZ()+Math.sin(angle)*.84;
            BlockPos floor=BlockPos.containing(x,getY()-.05,z);
            BlockState state=world.getBlockState(floor);
            if(state.getCollisionShape(world,floor).isEmpty())continue;
            world.sendParticles(new net.minecraft.core.particles.BlockParticleOption(ParticleTypes.BLOCK,state),
                    x,y,z,4,.18,.06,.18,.18);
        }
    }
    private void tickVertical(){
        if(verticalPlan==null)return;
        if(!verticalAllowed()||position().distanceToSqr(verticalExpected)>.0025){cancelVertical(false);return;}
        var plan=verticalPlan;
        var probe=PursuerVerticalPassage.world(this);
        int age=++verticalPhase;
        if(!probe.stand(plan.landing())||!probe.permitted(position(),position())
                ||age<=PursuerVerticalPassage.TAKEOFF&&!probe.stand(position())){
            cancelVertical(false);return;
        }
        Vec3 direction=plan.landing().subtract(plan.entry());
        if(direction.horizontalDistance()>.001){
            float yaw=(float)Math.toDegrees(Math.atan2(-direction.x,direction.z));
            setYRot(yaw);setYBodyRot(yaw);setYHeadRot(yaw);
        }
        setDeltaMovement(Vec3.ZERO);
        if(age>PursuerVerticalPassage.TAKEOFF&&age<=PursuerVerticalPassage.CONTACT){
            for(int i=1;i<=plan.subdivisions();i++){
                Vec3 next=plan.point(age,i),from=position();
                if(!probe.free(from,next)||!probe.permitted(from,next)){cancelVertical(false);return;}
                fallDistance=0;
                super.move(MoverType.SELF,next.subtract(from));
                if(position().distanceToSqr(next)>.000025||lightBlockedMovement){cancelVertical(false);return;}
            }
            if(age==PursuerVerticalPassage.CONTACT){
                fallDistance=0;
                super.move(MoverType.SELF,new Vec3(0,-.025,0));
                if(!onGround()||!probe.stand(position())||PursuerTerrain.hoofContacts(this,position())==0){cancelVertical(false);return;}
                leapImpact();
            }
            verticalExpected=position();
        }
        if(age>=PursuerVerticalPassage.END)cancelVertical(true);
    }
    /** Compare posture-aware and standing routes before committing either movement owner. */
    private boolean tryBeginCrawl(Vec3 destination,boolean fast){
        return tryBeginCrawl(destination,fast,null,false);
    }
    private boolean tryBeginCrawl(Vec3 destination,boolean fast,Path ordinary,boolean compare){
        if(!AUTO_TRAVERSAL||!PursuerV9Assets.traversalAnimations()||!v10Model()||crawlPlan!=null||verticalPlan!=null
                ||destination==null||tickCount<crawlRetry
                ||!onGround()||repelling()||transforming()||targeting()||attackPose>0||testingLight()||silenceIntro()
                ||uprightStage()>0||lightMode!=0||isInWater()||isInLava())return false;
        crawlRetry=tickCount+16;
        var plan=PursuerCrawlPassage.find(this,destination,fast);
        if(plan==null){traversalProbe="crawl: no better mixed route";return false;}
        if(compare&&!PursuerCrawlPassage.prefer(this,plan,ordinary,destination)){
            traversalProbe="crawl: standing route shorter";return false;
        }
        traversalProbe="crawl: selected mixed route "+plan.approach().size()+"+"+plan.low().size()+" cost="+Math.round(plan.cost()*10)/10.0;
        holdPosition();crawlPlan=plan;crawlStarted=tickCount;
        crawlWaypoints=plan.approach();crawlIndex=0;crawlTrail.clear();crawlWaitSince=-1;
        plannedDestination=null;roamGoal=null;routeFailures=0;roamStall=0;
        crawlReturning=false;crawlBlocked=false;crawlStall=0;
        setCrawlStage(PursuerTraversalRules.ALIGN);
        if(TRACE_MOTION)System.out.println("[WTY PURSUER CRAWL] entry="+plan.entry()+" exit="+plan.exit());
        return true;
    }
    private void setCrawlStage(int stage){
        if(traversalStage()!=stage){
            entityData.set(TRAVERSAL_STAGE,stage);crawlStageStarted=tickCount;
        }
    }
    private Vec3 crawlGoal(){
        return crawlWaypoints.isEmpty()?position():crawlWaypoints.get(Math.min(crawlIndex,crawlWaypoints.size()-1));
    }
    private boolean crawlStandingClear(){
        return PursuerTerrain.flatStanding(this,position(),position());
    }
    private void finishCrawl(){
        holdPosition();
        // Never resize a body while the standing volume is obstructed.
        if(PursuerTraversalRules.small(traversalStage())&&!crawlStandingClear()){
            waitLowForClearance();return;
        }
        setCrawlStage(PursuerTraversalRules.NONE);crawlPlan=null;crawlRetry=tickCount+4;
        crawlWaypoints=java.util.List.of();crawlTrail.clear();crawlIndex=0;crawlWaitSince=-1;
        nextHuntRoute=0;routeFailures=0;plannedDestination=null;roamGoal=null;
    }
    private void faceCrawl(Vec3 goal){
        Vec3 delta=goal.subtract(position());
        if(delta.horizontalDistanceSqr()<1e-8)return;
        float yaw=(float)Math.toDegrees(Math.atan2(-delta.x,delta.z));
        setYRot(yaw);setYBodyRot(yaw);setYHeadRot(yaw);patrolSteered=true;
    }
    private Vec3 crawlStep(){
        Vec3 delta=crawlGoal().subtract(position());
        double distance=delta.horizontalDistance();
        if(distance<=PursuerTraversalRules.ALIGN_EPS)return Vec3.ZERO;
        double factor=Math.min(distance,PursuerTraversalRules.step(traversalStage()))/distance;
        return new Vec3(delta.x*factor,0,delta.z*factor);
    }
    private boolean crawlLegClear(Vec3 step){
        Vec3 from=position(),to=from.add(step);
        // Dimension refresh may clear onGround for a physics tick. A supported,
        // checked floor leg is the source of truth during a low posture.
        return !isInWater()&&!isInLava()&&Math.abs(getY()-crawlPlan.entry().y)<.05
                &&PursuerTerrain.bodySupported(this,from)
                &&(PursuerTraversalRules.small(traversalStage())?
                    PursuerTerrain.flatCrawl(this,from,to):PursuerTerrain.flatStanding(this,from,to))
                &&permittedLeg(from,to);
    }
    private void tickCrawlSteering(){
        setSpeed(0);setZza(0);setXxa(0);
        if(!PursuerTraversalRules.moving(traversalStage())||crawlWaitSince>=0){
            setDeltaMovement(0,getDeltaMovement().y,0);return;
        }
        Vec3 step=crawlStep();
        if(!crawlLegClear(step)){crawlBlocked=true;setDeltaMovement(0,getDeltaMovement().y,0);return;}
        faceCrawl(crawlGoal());
        setDeltaMovement(step.x,getDeltaMovement().y,step.z);
    }
    private Vec3 crawlStride(Vec3 motion){
        if(!PursuerTraversalRules.moving(traversalStage())||crawlBlocked||crawlWaitSince>=0)return new Vec3(0,motion.y,0);
        Vec3 step=crawlStep();
        if(!crawlLegClear(step)){crawlBlocked=true;return new Vec3(0,motion.y,0);}
        double distance=step.horizontalDistance();
        if(distance<1e-8)return new Vec3(0,motion.y,0);
        double factor=Math.min(distance,motion.horizontalDistance())/distance;
        return new Vec3(step.x*factor,motion.y,step.z*factor);
    }
    private boolean advanceCrawlWaypoint(){
        if(position().subtract(crawlGoal()).horizontalDistance()>PursuerTraversalRules.ALIGN_EPS)return false;
        if(traversalStage()!=PursuerTraversalRules.ALIGN&&!crawlReturning){
            Vec3 reached=crawlGoal();
            if(crawlTrail.isEmpty()||crawlTrail.getLast().distanceToSqr(reached)>.00001)crawlTrail.add(reached);
        }
        crawlStarted=tickCount;crawlStall=0;
        if(crawlIndex+1<crawlWaypoints.size()){crawlIndex++;return false;}
        return true;
    }
    private void waitLowForClearance(){
        holdPosition();
        if(crawlWaitSince<0)crawlWaitSince=tickCount;
        crawlRetarget=tickCount+12;crawlBlocked=false;crawlStall=0;
        setCrawlStage(PursuerTraversalRules.CRAWL);
    }
    private void startCrawlReturn(){
        holdPosition();
        if(crawlStandingClear()){setCrawlStage(PursuerTraversalRules.EXIT);return;}
        if(crawlReturning||crawlTrail.isEmpty()){
            if(crawlTrail.isEmpty()){crawlReturning=true;crawlWaypoints=java.util.List.of(crawlPlan.entry());crawlIndex=0;}
            waitLowForClearance();return;
        }
        var reverse=new java.util.ArrayList<Vec3>(crawlTrail);
        java.util.Collections.reverse(reverse);
        crawlWaypoints=java.util.List.copyOf(reverse);crawlIndex=0;
        crawlReturning=true;crawlWaitSince=-1;crawlBlocked=false;crawlStall=0;crawlStarted=tickCount;
        setCrawlStage(PursuerTraversalRules.CRAWL);
    }
    private void tickTraversal(double horizontalMotion){
        int stage=traversalStage();
        if(crawlWaitSince<0&&tickCount-crawlStarted>PursuerTraversalRules.TIMEOUT_TICKS){
            if(crawlStandingClear())finishCrawl();else startCrawlReturn();
            return;
        }
        // Preserve each encounter's evidence rules; the route never supplies new evidence.
        if(acousticOnly()){selectAcousticNoise();attention.tick();}
        ServerPlayer seen=!acousticOnly()&&!nightPatrol()&&tickCount>=ignoreUntil?senseTarget():null;
        entityData.set(VISUAL_CONFIRMED,seen!=null);updateEyes(seen!=null);
        if(seen!=null){rememberSight(seen);targetMemory.commitVisualPursuit(tickCount);}
        else focusedPlayer=null;
        if(stage==PursuerTraversalRules.ALIGN){
            if(crawlBlocked||!onGround()){finishCrawl();return;}
            crawlStall=horizontalMotion<.001?crawlStall+1:0;
            if(advanceCrawlWaypoint()){
                holdPosition();
                faceCrawl(crawlPlan.low().getFirst());crawlStall=0;
                setCrawlStage(PursuerTraversalRules.ENTER);
            }else if(crawlStall>=12){finishCrawl();return;}
        }else if(stage==PursuerTraversalRules.ENTER){
            if(!crawlStandingClear()){finishCrawl();return;}
            if(tickCount-crawlStageStarted>=PursuerTraversalRules.ENTER_TICKS){
                Vec3 first=crawlPlan.low().getFirst();
                if(!PursuerTerrain.flatCrawl(this,position(),first)||!permittedLeg(position(),first)){finishCrawl();return;}
                crawlTrail.clear();crawlTrail.add(crawlPlan.entry());
                crawlWaypoints=crawlPlan.low();crawlIndex=0;crawlStarted=tickCount;
                setCrawlStage(crawlPlan.fast()?PursuerTraversalRules.FAST:PursuerTraversalRules.CRAWL);
                crawlBlocked=false;crawlStall=0;
            }
        }else if(stage==PursuerTraversalRules.EXIT){
            if(!crawlStandingClear()){waitLowForClearance();return;}
            if(tickCount-crawlStageStarted>=PursuerTraversalRules.EXIT_TICKS)finishCrawl();
        }else if(crawlWaitSince>=0){
            // A destination inside a tunnel is valid. Stay low there; replan only
            // against a real new sample, or retrace the verified way out.
            if(crawlStandingClear()){setCrawlStage(PursuerTraversalRules.EXIT);return;}
            var evidence=targetMemory.current(tickCount);
            Vec3 goal=nightPatrol()?null:evidence==null?null:evidence.position();
            if(!crawlReturning&&goal!=null&&goal.distanceToSqr(position())>2.25&&tickCount>=crawlRetarget){
                crawlRetarget=tickCount+20;
                var next=PursuerCrawlPassage.find(this,goal,crawlPlan.fast(),true);
                if(next!=null&&next.exit().distanceToSqr(position())>.10){
                    crawlPlan=next;crawlWaypoints=next.low();crawlIndex=0;crawlWaitSince=-1;
                    crawlStarted=tickCount;crawlStall=0;crawlBlocked=false;crawlReturning=false;return;
                }
            }
            // Retry only periodically. A temporary blockage or a ceiling does
            // not justify Shadow Vanish. Preserve the verified entrance trail.
            boolean shouldReturn=crawlReturning||goal==null&&tickCount-crawlWaitSince>=20
                    ||goal!=null&&goal.distanceToSqr(position())>2.25&&tickCount-crawlWaitSince>=60;
            if(shouldReturn&&(!crawlReturning||tickCount>=crawlRetarget)){
                crawlRetarget=tickCount+20;
                if(crawlReturning){
                    // Resume the same reverse path if its next segment is open.
                    if(crawlIndex<crawlWaypoints.size()&&position().distanceToSqr(crawlGoal())>.00001&&PursuerTerrain.flatCrawl(this,position(),crawlGoal())
                            &&permittedLeg(position(),crawlGoal())){
                        crawlWaitSince=-1;crawlStarted=tickCount;crawlStall=0;crawlBlocked=false;
                    }else{
                        Vec3 entry=crawlTrail.isEmpty()?crawlPlan.entry():crawlTrail.getFirst();
                        var retreat=PursuerCrawlPassage.find(this,entry,false,true);
                        if(retreat!=null&&retreat.exit().distanceToSqr(position())>.10){
                            crawlPlan=retreat;crawlWaypoints=retreat.low();crawlIndex=0;
                            crawlWaitSince=-1;crawlStarted=tickCount;crawlStall=0;crawlBlocked=false;
                        }
                    }
                }else startCrawlReturn();
            }
            return;
        }else{
            if(advanceCrawlWaypoint()){
                holdPosition();
                if(crawlStandingClear()){setCrawlStage(PursuerTraversalRules.EXIT);return;}
                if(crawlReturning){waitLowForClearance();return;}
                crawlWaitSince=tickCount;crawlRetarget=tickCount;
                setCrawlStage(PursuerTraversalRules.CRAWL);return;
            }
            crawlStall=horizontalMotion<.001?crawlStall+1:0;
            if(crawlBlocked||lightBlockedMovement||crawlStall>=12){startCrawlReturn();return;}
        }
        crawlBlocked=false;
    }
    private void pursueOrWait(Vec3 destination,boolean visiblePursuit){
        if(recoveryAnchor!=null&&(visiblePursuit||recoveryAnchor.distanceToSqr(destination)>16)){
            recoveryAnchor=null;recoveryUntil=0;routeFailures=0;nextHuntRoute=0;
            roamGoal=null;plannedDestination=null;getNavigation().stop();
        }
        if(recoveryAnchor!=null&&tickCount<recoveryUntil){
            if(roam(recoveryAnchor)||!v10Model())return;
            recoveryAnchor=null;recoveryUntil=0;
        }
        if(recoveryAnchor!=null){
            recoveryAnchor=null;roamGoal=null;getNavigation().stop();routeFailures=0;
        }
        // Occlusion changes perception, not the gait of an established pursuit.
        // Unknown positions still require normal navigation; direct movement still requires sight.
        boolean running=visiblePursuit||targetMemory.continuingPursuit(tickCount);
        boolean realRun=recentlyRunning();
        if(continueEdgeEscape())return;
        if(visiblePursuit&&position().subtract(destination).horizontalDistance()>=10
                &&tryBeginVertical(destination,true))return;
        if(visiblePursuit&&directVisiblePursuit(destination,running))return;
        clearDirectPursuit();
        double speed=running?PursuerHuntRules.RUN_SPEED:PursuerHuntRules.PATROL_SPEED;
        if(navigate(destination,speed)){if(crawlPlan==null&&verticalPlan==null)setRunIntent(running);return;}
        if(tryBeginVertical(destination,realRun))return;
        if(v10Model()&&routeFailures>=2&&tryEdgeEscape(destination))return;
        // A visible target is still a pursuit objective. Never replace it with a random sweep.
        if(!visiblePursuit&&routeFailures>=3&&(!v10Model()||position().distanceToSqr(destination)<=16)){
            recoveryAnchor=destination;recoveryUntil=tickCount+PursuerRoutePolicy.RECOVERY_TICKS;
            entityData.set(INVESTIGATING,true);
            if(roam(recoveryAnchor)||!v10Model())return;
            recoveryAnchor=null;recoveryUntil=0;
        }
        if(v10Model()&&routeFailures>0&&tryLocalRecovery(destination,running))return;
        holdPosition();
    }
    String diagnostics(){
        var evidence=targetMemory.current(tickCount);
        String state=repelling()?"REPEL":transforming()?"MORPH":silenceIntro()?"INTRO":
            lightMode!=0?"LIGHT "+lightMode:nightPatrol()?(observing()?"OBSERVE":"ORBIT"):
            attackPose>0?"SWIPE":uprightStage()>0?"STAND":searchAnchor!=null||acousticSearchSince>=0?"SEARCH":
            targeting()?"TARGET":evidence==null?"PATROL":visualConfirmed()?"PURSUE":targetMemory.continuingPursuit(tickCount)?"PURSUE_MEMORY":"INVESTIGATE";
        return (grabScene()>0?"POST_GRAB "+PursuerAnimationCatalog.name(grabScene())+" tick="+grabAge():state)+" assets=["+PursuerV9Assets.status()+"] autoTraversal="+AUTO_TRAVERSAL+" transitions="+AUTO_FERAL_TRANSITIONS+" feralClip="+PursuerAnimationCatalog.name(entityData.get(FERAL_CLIP))+" probe="+traversalProbe+" acoustic="+acousticOnly()+" stalk="+stalking()+" light="+bodyLight(position())+"/"+tolerance()
            +" evidence="+(evidence==null?"-":evidence.sense()+"@"+(tickCount-evidence.tick()))
            +" swipeRemaining="+attackPose+" stall="+roamStall+" route="+!getNavigation().isDone()
            +" routeFailures="+routeFailures+" rejected="+routeRejection+" terrainRejects="+rejectedTerrainRoutes+" constraintRejects="+rejectedConstraintRoutes+" recovery="+(recoveryAnchor!=null&&tickCount<recoveryUntil)
            +" vertical="+(verticalPlan==null?"-":"leap_impact:"+verticalPhase)+" clip="+PursuerAnimationCatalog.name(physicalAnimation())+" testingLight="+testingLight()+" traversal="+traversalStage()+" crawlNode="+crawlIndex+"/"+crawlWaypoints.size()+" crawlWait="+(crawlWaitSince>=0)+" crawlReturning="+crawlReturning+" body="+getBbWidth()+"x"+getBbHeight()+" failedNodes="+failedNodes.size(tickCount)+" driver="+driver()+" direct="+(directGoal!=null)+" directReason="+directReason+" directGoal="+directGoal+" patrolSteered="+patrolSteered+" edgeEscape="+edgeEscapeGoal+" shortDrop="+shortDropGoal+" descent="+pendingDescent().orElse(null);
    }
    // Operator probes use the normal checks and never read microphone data.
    boolean diagnose(ServerPlayer player,String action){
        if(grabScene()!=0||repelling()||transforming()||silenceIntro()||lightMode!=0||attackPose>0||crawlPlan!=null||verticalPlan!=null)return false;
        if(nightPatrol()){
            if(action.equals("vertical")||action.equals("crawl")){
                if(!player.getUUID().equals(nightOwner))return false;
                if(action.equals("vertical")){verticalRetry=0;return tryBeginVertical(player.position());}
                crawlRetry=0;return tryBeginCrawl(player.position(),false);
            }
            if(!action.equals("observe")||!player.getUUID().equals(nightOwner))return false;
            nextObservation=tickCount;
            return observeNight(player);
        }
        ensureBounds();
        if(!inside(player.position()))return false;
        if(PostGrab.isScene(PursuerAnimationCatalog.id(action))){
            if(!swipeReach(player,false)||!eligibleTarget(player))return false;
            faceBoundary(player.position());lockedBodyYaw=yBodyRot;
            return previewGrab(player,PursuerAnimationCatalog.id(action));
        }
        if(action.equals("noise")){
            if(acousticOnly()){
                hearAcoustic(player.position(),null,85);
                return soundCandidates.containsKey(player.blockPosition());
            }
            hear(player.position(),null);
            return heard!=null&&heard.equals(player.position());
        }
        if(action.equals("route"))return reachableNoise(player.position());
        if(action.equals("vertical")){verticalRetry=0;return tryBeginVertical(player.position());}
        if(action.equals("crawl")){crawlRetry=0;return tryBeginCrawl(player.position(),recentlyRunning());}
        if(acousticOnly())return false;
        switch(action){
            case "patrol","stand" -> {
                if(action.equals("stand")&&(!v9Preview()||!onGround()||bodyLight(position())>PursuerAdaptation.tolerance(player.serverLevel())
                        ||!level().noCollision(this,getBoundingBox().expandTowards(0,uprightStage()==0?0.85:0,0))))return false;
                clearHuntEvidence();lowerPosture();focusedPlayer=null;everEngaged=false;
                entityData.set(VISUAL_CONFIRMED,false);updateEyes(false);
                if(action.equals("stand")){
                    uprightCooldown=0;
                    if(!idlePosture(true))return false;
                    ignoreUntil=tickCount;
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
    private void stopTestingLight(){testingLightTicks=0;entityData.set(TESTING_LIGHT,false);}
    private void beginTestingLight(){
        if(!v10Model()||!PursuerV9Assets.fullAnimations()||testingLight()||!onGround()||targeting()
                ||crawlPlan!=null||verticalPlan!=null||shortDropGoal!=null||acousticOnly()||nightPatrol()||lightMode!=0||attackPose>0||uprightStage()>0)return;
        holdPosition();testingLightTicks=PursuerAnimationCatalog.ticks(PursuerAnimationCatalog.id("testing_light"));
        entityData.set(TESTING_LIGHT,true);entityData.set(PHYSICAL_ANIMATION,0);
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
                    if(dir.normalize().dot(witness.getLookAngle())>=0.65){
                        boolean first=!wasthatyou.darkness.DarknessMilestones.earned(witness,"adaptation");
                        wasthatyou.darkness.DarknessMilestones.award(witness,"adaptation");
                        if(first)beginTestingLight();
                    }
                }
            }
        }
        previousBodyLight=light;previousLightPosition=position();
    }
    private static final net.minecraft.core.particles.DustParticleOptions BLACK_MIST =
            new net.minecraft.core.particles.DustParticleOptions(new org.joml.Vector3f(.035f,.035f,.035f),1.45f);
    private void emitBodyMist(){
        if((tickCount+getId())%3!=0||!v10Model()||isInvisible()||comparisonPreview())return;
        double angle=random.nextDouble()*Math.PI*2;
        double radius=getBbWidth()*(.36+random.nextDouble()*.17);
        double dx=Math.cos(angle),dz=Math.sin(angle);
        double y=getY()+getBbHeight()*(.17+random.nextDouble()*.62);
        level().addParticle((tickCount+getId())%9==0?ParticleTypes.SMOKE:BLACK_MIST,getX()+dx*radius,y,getZ()+dz*radius,
                dx*.012,.012+random.nextDouble()*.013,dz*.012);
    }
    @Override public void tick(){
        if(level().isClientSide)emitBodyMist();
        if(!level().isClientSide&&grabScene()!=0){
            holdPosition();setYRot(lockedBodyYaw);setYBodyRot(lockedBodyYaw);setYHeadRot(lockedBodyYaw);
            super.tick();
            setYRot(lockedBodyYaw);setYBodyRot(lockedBodyYaw);setYHeadRot(lockedBodyYaw);
            tickGrab();return;
        }
        if(level().isClientSide||!v10Model()){tickPresence();return;}
        gazePoint=null;
        Vec3 traceBefore=TRACE_MOTION?position():null;
        try{tickPresence();}finally{if(!isRemoved()){
            updateGaze();
            updateFeralAnimation();
            if(TRACE_MOTION&&tickCount%5==0)traceMotion(traceBefore);
        }}
    }
    private void updateFeralAnimation(){
        if(!PursuerV9Assets.fullAnimations())return;
        boolean priority=comparisonPreview()||repelling()||transforming()||silenceIntro()
            ||lightMode!=0||attackPose>0||uprightStage()>0||targeting()||traversalPose()
            ||verticalPlan!=null||crawlPlan!=null||isInWater()||isInLava();
        int clip=feralAnimations.update(tickCount,entityData.get(LOCOMOTION),onGround(),getY(),
            motionSpeed(),getYRot(),priority,AUTO_FERAL_TRANSITIONS,stalking(),investigating(),
            entityData.get(LOCOMOTION)==0&&level().noCollision(this,getBoundingBox().expandTowards(0,.85,0)),getId());
        entityData.set(FERAL_CLIP,clip);
    }
    private void traceMotion(Vec3 before){
        Path path=getNavigation().getPath();
        int index=path==null?-1:path.getNextNodeIndex();
        int count=path==null?0:path.getNodeCount();
        Vec3 node=index>=0&&index<count?path.getEntityPosAtNode(this,index):null;
        Vec3 displacement=position().subtract(before);
        System.out.printf(java.util.Locale.ROOT,
            "[WTY PURSUER TRACE] id=%d tick=%d %s pos=%s moved=%s speed=%.3f velocity=%s yaw=%.1f body=%.1f head=%.1f gaze=%.1f,%.1f/%.2f motion=%d runIntent=%s ground=%s collision=%s lightBlocked=%s node=%d/%d waypoint=%s goal=%s evidencePos=%s retry=%d%n",
            getId(),tickCount,diagnostics(),position(),displacement,displacement.horizontalDistance()*20,
            getDeltaMovement(),getYRot(),yBodyRot,getYHeadRot(),gazeYaw(),gazePitch(),gazeWeight(),
            entityData.get(LOCOMOTION),runIntent,onGround(),horizontalCollision,lightBlockedMovement,
            index,count,node,plannedDestination,heard,Math.max(0,nextHuntRoute-tickCount));
    }
    private void tickPresence(){
        boolean server=!level().isClientSide;
        if(comparisonPreview()){
            if(server&&!ManifestationController.ownsComparison(this)){discard();return;}
            if(server){setDeltaMovement(Vec3.ZERO);setYRot(lockedBodyYaw);setYBodyRot(lockedBodyYaw);setYHeadRot(lockedBodyYaw);}
            super.tick();
            if(server){setDeltaMovement(Vec3.ZERO);setYRot(lockedBodyYaw);setYBodyRot(lockedBodyYaw);setYHeadRot(lockedBodyYaw);clearFire();}
            return;
        }
        if(server&&verticalPlan!=null&&!verticalAllowed())cancelVertical(false);
        if(server&&shortDropGoal!=null&&!shortDropAllowed())cancelShortDrop();
        if(server&&!transforming()&&!repelling()){
            if(directGoal!=null&&(lightMode!=0||!visualConfirmed()||targeting()||attackPose>0||uprightStage()>0||silenceIntro()))clearDirectPursuit();
            if(lightMode==2||lightMode==3||uprightStage()>0||silenceIntro()||testingLight())holdPosition();
            else if(targeting())lockBody();
            else if(attackPose>0){lockBody();holdPosition();}
            else validateActiveRoute();
        }
        if(server){lightBlockedMovement=false;setSprinting(false);if(lightMode==3)setDeltaMovement(Vec3.ZERO);}
        Vec3 before=position();
        boolean verticalTick=server&&verticalPlan!=null;
        if(verticalTick)setDeltaMovement(Vec3.ZERO);
        patrolSteered=false;
        super.tick();
        if(!server)return;
        if(verticalTick&&verticalPlan!=null)tickVertical();
        // BodyRotationControl may infer yaw from residual momentum; in direct mode
        // present the actual steering yaw without ever overwriting movement yaw.
        if((directGoal!=null||patrolSteered)&&!repelling()&&!transforming()){
            setYBodyRot(getYRot());setYHeadRot(getYRot());
        }
        double horizontalMotion=position().subtract(before).horizontalDistance();
        if(v10Model()){
            if(!verticalTick&&crawlPlan==null&&!repelling()&&!transforming()&&!targeting()&&!silenceIntro()&&lightMode==0&&uprightStage()==0&&attackPose==0)
                localNavigator.recordPosition();
            else localNavigator.breakObservation();
            // Falls and knockback never start a second jump animation.
            if(verticalPlan==null)entityData.set(PHYSICAL_ANIMATION,0);
            entityData.set(MOTION_SPEED,(float)(horizontalMotion*20));
            int previous=entityData.get(LOCOMOTION);
            if(horizontalMotion>=0.015){movingTicks=Math.min(4,movingTicks+1);stationaryTicks=0;}
            else{stationaryTicks=Math.min(5,stationaryTicks+1);movingTicks=0;}
            runVisual=PursuerMotionPolicy.runningVisual(runVisual,runIntent,horizontalMotion);
            int next=stationaryTicks>=5?0:movingTicks>=1?(runVisual?2:1):previous;
            if(!verticalTick&&next==2&&horizontalMotion>=.015)lastRunningMotion=tickCount;
            entityData.set(LOCOMOTION,!targeting()&&!repelling()&&!transforming()?next:0);
        }else entityData.set(LOCOMOTION,horizontalMotion>0.008&&!targeting()&&!repelling()&&!transforming()?(runIntent?2:1):0);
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
        int ownLight=nightPatrol()?0:bodyLight(position());
        // Actual lava immersion is a trapped-body exit, not the scripted LIGHT REPEL.
        if(PursuerLightRules.cornered(isInLava()||level().getFluidState(blockPosition()).is(net.minecraft.tags.FluidTags.LAVA),ownLight,safe,0)){
            beginCorneredExit(boundaryAnchor!=null?boundaryAnchor:heard!=null?heard:position());
            return;
        }
        if(nightPatrol()){
            var serverLevel=(ServerLevel)level();
            var owner=serverLevel.getServer().getPlayerList().getPlayer(nightOwner);
            if(owner==null||owner.level()!=level()||!owner.isAlive()||owner.isSleeping()
                    ||!NocturnalPresenceRules.night(serverLevel.getDayTime())){discard();return;}
            if(verticalTick||verticalPlan!=null)return;
            if(crawlPlan!=null){tickTraversal(horizontalMotion);return;}
            if(!continueShortDrop())tickNightPatrol();return;
        }
        repelLightTicks=PursuerLightRules.directlyRepelled(ownLight,PursuerAdaptation.repelThreshold())?repelLightTicks+1:0;
        if(repelLightTicks>=3){
            wasthatyou.darkness.LightPlacement.awardPhysicalRepel((ServerLevel)level(),blockPosition(),BlockPos.containing(getX(),getY()+1,getZ()),PursuerAdaptation.repelThreshold());
            beginRepulsion(null,true);return;
        }
        checkAdaptation(ownLight);
        // V10 only uses the slower stalk gait in its dedicated NIGHT STALKER mode.
        entityData.set(V9_STALKING,v9Preview()&&!v10Model()&&!acousticOnly()&&!runIntent&&!visualConfirmed()&&ownLight==0&&!level().canSeeSky(blockPosition()));
        // Existing event-based hearing remains authoritative for actions. Supplement footsteps
        // in normal roaming only; the special acoustic encounter keeps its original rules.
        if(!acousticOnly()&&!visualConfirmed()&&tickCount>=ignoreUntil&&tickCount%PursuerHuntRules.HEARING_SAMPLE_TICKS==0){
            var step=sensors.walkingSound(this::eligibleMemoryTarget);
            if(step!=null)hearWorldSound(step.position(),step.player());
        }
        safe=tolerance();
        if(lightMode!=0||ownLight>safe){
            cancelVertical(false);stopTestingLight();entityData.set(PHYSICAL_ANIMATION,0);
            if(crawlPlan!=null){
                if(!crawlStandingClear()){beginCorneredExit(position());return;}
                finishCrawl();
            }
            cancelShortDrop();boundary(boundaryAnchor!=null?boundaryAnchor:heard==null?position():heard);return;
        }
        if(verticalTick||verticalPlan!=null){
            if(acousticOnly()){selectAcousticNoise();attention.tick();}
            ServerPlayer seen=!acousticOnly()&&tickCount>=ignoreUntil?senseTarget():null;
            entityData.set(VISUAL_CONFIRMED,seen!=null);updateEyes(seen!=null);
            if(seen!=null){rememberSight(seen);targetMemory.commitVisualPursuit(tickCount);}
            else focusedPlayer=null;
            return;
        }
        if(crawlPlan!=null){tickTraversal(horizontalMotion);return;}
        if(testingLight()){
            holdPosition();
            if(--testingLightTicks<=0||!onGround()||isInWater()||isInLava())stopTestingLight();
            return;
        }
        if(lightBlockedMovement){edgeEscapeGoal=null;descentCandidate=null;clearDirectPursuit();directRetryUntil=tickCount+8;getNavigation().stop();setRunIntent(false);plannedDestination=null;repath=0;
            nextHuntRoute=Math.max(nextHuntRoute,tickCount+PursuerRoutePolicy.RETRY_TICKS);}
        if(attackDelay>0)attackDelay--;
        if(recoverHoofOverhang())return;
        if(continueShortDrop())return;
        if(attackPose>0){
            attackPose--;entityData.set(ATTACK_POSE,attackPose);
            holdPosition();
            lockBody();
            if(v9Preview()&&authoredSwipeImpact()&&pendingAttack!=null)resolveStrike();
            if(acousticOnly()){selectAcousticNoise();entityData.set(VISUAL_CONFIRMED,false);updateEyes(false);return;}
            var seen=senseTarget();
            boolean stillVisible=seen!=null;
            if(stillVisible)rememberSight(seen);
            entityData.set(VISUAL_CONFIRMED,stillVisible);updateEyes(stillVisible);
            return;
        }
        if(v10Model()&&uprightStage()>0){
            // Continue sensing during the pose; don't restart it on every sample.
            if(acousticOnly())selectAcousticNoise();
            else {
                ServerPlayer seen=tickCount>=ignoreUntil?senseTarget():null;
                entityData.set(VISUAL_CONFIRMED,seen!=null);updateEyes(seen!=null);
                if(seen!=null){
                    rememberSight(seen);lookAtEvidence(seen.getEyePosition());
                    // Sight supersedes acoustic sampling; no stand-up before a chase.
                    lowerPosture();attention.resumePursuit();entityData.set(TARGET_AGE,-1);
                }
            }
            if(tickSensoryStand())return;
        }
        updateRoamMotion();
        if(shortDropGoal!=null)return;
        if(acousticOnly()){tickAcousticHunt();return;}
        boolean wasTargeting=targeting();
        ServerPlayer candidate=tickCount>=ignoreUntil?senseTarget():null;
        boolean confirmed=candidate!=null;
        boolean allowReaction=eyeGrace==0&&visualReactionCooldown==0&&!wasTargeting;
        entityData.set(VISUAL_CONFIRMED,confirmed);updateEyes(confirmed);
        if(confirmed){
            if(v10Model())lookAtEvidence(candidate.getEyePosition());
            rememberSight(candidate);
            if(tickCount%20==0)PresenceMemory.get((ServerLevel)level()).observe(this,candidate,PresenceRules.mayLearn(PursuerAdaptation.day((ServerLevel)level())));
        }else focusedPlayer=null;
        var phase=attention.decideNormal(targetMemory.active(tickCount),confirmed,allowReaction);
        entityData.set(INVESTIGATING,!confirmed&&phase!=PursuerAttention.Phase.PATROL);
        if(phase==PursuerAttention.Phase.TARGET){
            if(!wasTargeting){
                lockedBodyYaw=yBodyRot;visualReactionCooldown=45;
            }
            lockBody();entityData.set(TARGET_AGE,attention.targetAge());updateHeadDirection();
            if(v10Model()&&!confirmed)lookAtEvidence(heard);
            return;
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
            targetMemory.commitVisualPursuit(tickCount);
            ServerPlayer target=candidate;
            safe=tolerance();
            int targetLight=playerLight(target);
            if(!v10Model())getLookControl().setLookAt(target,30,30);
            double horizontal=target.position().subtract(position()).horizontalDistance();
            if(tryTowerGrab(target,horizontal))return;
            boolean inReach=v9Preview()?swipeReach(target,false):PursuerHuntRules.attack(horizontal,target.getY()-getY(),true);
            if(inReach&&PursuerLightRules.canAttack(ownLight,targetLight,safe)){
                holdPosition();
                if(attackDelay==0&&turnForStrike(target.position())){
                    startStrike(target);
                }
            }else{
                pursueOrWait(heard, true);
            }
            return;
        }
        // Lost visual contact: investigate the last actual sample, not the live position through a wall.
        double distance=position().distanceTo(heard);
        lookAtEvidence(heard);
        boolean arrived=v10Model()?position().subtract(heard).horizontalDistance()<=2.8&&Math.abs(heard.y-getY())<=1.6&&clearStrikeRay(heard.add(0,0.5,0)):distance<=1.1;
        if(arrived||searchAnchor!=null)searchAroundEvidence(heard);
        else pursueOrWait(heard, false);
    }
}
