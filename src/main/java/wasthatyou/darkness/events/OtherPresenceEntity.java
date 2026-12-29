package wasthatyou.darkness.events;
import java.util.UUID;
import wasthatyou.darkness.events.PresenceAdvisor.Route;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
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
public final class OtherPresenceEntity extends PathfinderMob implements
    com.player2.playerengine.automaton.api.entity.IAutomatone,
    com.player2.playerengine.automaton.api.entity.IInventoryProvider,
    com.player2.playerengine.automaton.api.entity.IInteractionManagerProvider,
    com.player2.playerengine.automaton.api.entity.IHungerManagerProvider {
    private final PresenceExternalSurvival external=new PresenceExternalSurvival(this);
    boolean externalEnabled(){return external!=null&&external.active();}
    public boolean externalPresentation(){return getEntityData().get(EXTERNAL_PRESENTATION);}
    public boolean externalRelaxed(){return getEntityData().get(EXTERNAL_RELAXED);}
    void setExternalRelaxed(boolean value){if(getEntityData().get(EXTERNAL_RELAXED)!=value)getEntityData().set(EXTERNAL_RELAXED,value);}
    boolean externalRejectedWorksite(BlockPos pos){return externalEnabled()&&external.rejected(pos,age);}
    void externalRejectWorksite(BlockPos pos){if(externalEnabled())external.reject(pos,age);}
    void externalOutcome(boolean success){temperament.result(success);}
    private void alignExternalBody(){
        // Physical view yaw remains untouched; torso follows actual displacement
        // on relaxed travel and otherwise turns toward the interaction.
        float desired=getYRot();
        if(externalRelaxed()){
            double dx=getX()-xo,dz=getZ()-zo;
            if(dx*dx+dz*dz>.0016){
                float travel=(float)Math.toDegrees(Math.atan2(-dx,dz));
                desired+=net.minecraft.util.Mth.clamp(net.minecraft.util.Mth.wrapDegrees(travel-desired),-40f,40f);
            }
        }
        float diff=net.minecraft.util.Mth.wrapDegrees(desired-yBodyRot);
        float limit=externalRelaxed()?9f:15f;
        setYBodyRot(yBodyRot+net.minecraft.util.Mth.clamp(diff*.42f,-limit,limit));
        setYHeadRot(getYRot());
    }
    public java.util.Map<BlockPos,net.minecraft.world.level.block.state.BlockState> externalObservedBlocks(){return externalEnabled()?playerVision.externalSnapshot():java.util.Map.of();}
    public boolean externalObserveNearby(BlockPos pos){return externalEnabled()&&level() instanceof ServerLevel l&&playerVision.observeNearby(this,l,pos,age);}
    public boolean externalPerceivesDrop(net.minecraft.world.entity.item.ItemEntity drop){return externalEnabled()&&distanceToSqr(drop)<=256d*256d&&perceives(drop);}
    @Override public com.player2.playerengine.automaton.api.entity.LivingEntityInventory getLivingInventory(){return external.inventory;}
    @Override public com.player2.playerengine.automaton.api.entity.LivingEntityInteractionManager getInteractionManager(){return external.interaction;}
    @Override public com.player2.playerengine.automaton.api.entity.LivingEntityHungerManager getHungerManager(){return external.hunger;}
    @Override public net.minecraft.world.item.ItemStack getItemBySlot(net.minecraft.world.entity.EquipmentSlot slot){
        if(!externalEnabled())return super.getItemBySlot(slot);
        if(slot==net.minecraft.world.entity.EquipmentSlot.MAINHAND)return external.inventory.getMainHandStack();
        if(slot==net.minecraft.world.entity.EquipmentSlot.OFFHAND)return external.inventory.offHand.get(0);
        if(slot.getType()==net.minecraft.world.entity.EquipmentSlot.Type.HUMANOID_ARMOR)return external.inventory.armor.get(slot.getIndex());
        return super.getItemBySlot(slot);
    }
    @Override public void setItemSlot(net.minecraft.world.entity.EquipmentSlot slot,net.minecraft.world.item.ItemStack stack){
        if(!externalEnabled()){super.setItemSlot(slot,stack);return;}
        if(slot==net.minecraft.world.entity.EquipmentSlot.MAINHAND)external.inventory.setItem(external.inventory.selectedSlot,stack);
        else if(slot==net.minecraft.world.entity.EquipmentSlot.OFFHAND)external.inventory.offHand.set(0,stack);
        else if(slot.getType()==net.minecraft.world.entity.EquipmentSlot.Type.HUMANOID_ARMOR)external.inventory.armor.set(slot.getIndex(),stack);
        else super.setItemSlot(slot,stack);
    }
    @Override public Iterable<net.minecraft.world.item.ItemStack> getArmorSlots(){
        return externalEnabled()?external.inventory.armor:super.getArmorSlots();
    }
    @Override public Iterable<net.minecraft.world.item.ItemStack> getHandSlots(){
        return externalEnabled()?java.util.List.of(getMainHandItem(),getOffhandItem()):super.getHandSlots();
    }
    private void stopExternal(ServerLevel l,boolean save){
        if(!externalEnabled()){if(external.hasController())external.halt();return;}
        int food=external.hunger.getFoodLevel();external.halt();
        if(save)flushCarried();
        external.release();playerVision.clearExternal();getEntityData().set(EXTERNAL_PRESENTATION,false);setExternalRelaxed(false);
        if(save){PresenceMemory.get(l).restoreInventory(inventory,this);survival.acceptExternalHunger(food);}
    }
    private int nextExternalLease;
    private final PresenceHybridPolicy hybridPolicy=new PresenceHybridPolicy();
    private String hybridLeaseKey="";
    private PresenceProgression.Stage progressionLease;
    private int nextProgressionReview,progressionWindow;
    private String progressionStatus="unassessed";
    boolean hybridRejected(BlockPos pos){return playerVision.rejected(pos,age)||rejectedRoutes.getOrDefault(pos,0)>age;}
    void hybridReject(BlockPos pos){playerVision.reject(pos,age);}
    private BlockPos hybridBrush;
    private int hybridBrushUntil;
    private boolean tryProgression(ServerLevel l){
        if(!solo||instruction!=PresenceTraining.Intent.FREE||age<nextProgressionReview||age<progressionWindow)return false;
        nextProgressionReview=age+10;
        var stage=PresenceProgression.next(PresenceProgressionInventory.read(this,inventory));
        progressionStatus=stage.name();
        if(!PresenceProgression.canInterrupt(stage,playerBrain.goal().name())||
            age<nextExternalLease||!external.mayStart(age)||externalEnabled()||mineReturning||returningHome||
            survival.portable.busy()||isUsingItem()||isInWater()||isInLava()||isOnFire()||visionDark||
            survival.hunger()<=6||getHealth()<getMaxHealth()*.5f||
            !l.getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_MOBGRIEFING))return false;
        String key="progress:"+stage.name();
        if(!hybridPolicy.available(key,age))return false;
        var item=PresenceProgressionInventory.item(stage);
        if(item==null)return false;
        // Pause optional native work, do not erase the intention on executor failure.
        if(!startHybridLease(l,key))return false;
        progressionLease=stage;
        external.assign(item,stage==PresenceProgression.Stage.TORCHES?8:1,age);
        external.extendLease(age,PresenceProgression.essential(stage)?4800:6000);
        OtherPresenceConfig.log("HYBRID PROGRESSION stage="+stage+" prior="+playerBrain.goal()+" stock="+progressionStatus);
        return true;
    }
    private boolean tryExternalLease(ServerLevel l,PresenceKnowledge step){
        if(age<nextExternalLease||!external.mayStart(age)||externalEnabled()||mineReturning||returningHome||
            survival.portable.busy()||isUsingItem()||isInWater()||isInLava()||isOnFire()||visionDark||
            !l.getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_MOBGRIEFING))return false;
        var key=step==null?"":step.name();
        if(!hybridPolicy.available(key,age))return false;
        var request=PresenceHybridRequest.forStep(step,Math.max(playerBrain.failureCount(playerBrain.goal()),hybridPolicy.nativeFailures(key)),mineTargetStock-mineStock());
        if(request==null)return false;
        if(!startHybridLease(l,key))return false;
        external.assign(request.item(),request.additional(),age);
        OtherPresenceConfig.log("HYBRID DELEGATE goal="+playerBrain.goal()+" step="+step+" item="+request.item());
        return true;
    }
    private boolean startHybridLease(ServerLevel l,String key){
        interruptMotion(l);woodPath=null;
        if(!external.start(inventory,survival.hunger(),age)){nextExternalLease=age+200;return false;}
        hybridLeaseKey=key;progressionLease=null;playerBrain.suspend(age);
        getEntityData().set(EXTERNAL_PRESENTATION,true);
        inventory.clearContent();
        for(var slot:new net.minecraft.world.entity.EquipmentSlot[]{net.minecraft.world.entity.EquipmentSlot.MAINHAND,net.minecraft.world.entity.EquipmentSlot.OFFHAND,net.minecraft.world.entity.EquipmentSlot.HEAD,net.minecraft.world.entity.EquipmentSlot.CHEST,net.minecraft.world.entity.EquipmentSlot.LEGS,net.minecraft.world.entity.EquipmentSlot.FEET})super.setItemSlot(slot,net.minecraft.world.item.ItemStack.EMPTY);
        return true;
    }
    private boolean tryRouteAssist(ServerLevel l,BlockPos waypoint){
        var goal=playerBrain.goal();
        if(goal!=PresencePlayerBrain.Goal.EXPLORE&&goal!=PresencePlayerBrain.Goal.WOOD&&
            goal!=PresencePlayerBrain.Goal.COLLECT&&goal!=PresencePlayerBrain.Goal.OBSERVE_MOB)return false;
        if(waypoint==null||age<nextExternalLease||externalEnabled()||!external.mayStart(age)||
            mineReturning||returningHome||visionDark||isUsingItem()||isInWater()||isInLava()||
            !l.getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_MOBGRIEFING)||
            !l.hasChunkAt(waypoint)||!OtherPresenceEvents.validGround(l,waypoint)||
            blockPosition().distSqr(waypoint)<4||blockPosition().distSqr(waypoint)>48*48||hybridRejected(waypoint))return false;
        String key="route:"+goal.name();
        if(!hybridPolicy.available(key,age)||!startHybridLease(l,key))return false;
        external.assignRoute(waypoint,age);
        OtherPresenceConfig.log("HYBRID ROUTE ASSIST goal="+goal+" waypoint="+waypoint);
        return true;
    }
    private void yieldExternal(ServerLevel l,boolean success,String reason){
        BlockPos brush=external.obstruction();
        var stage=progressionLease;progressionLease=null;
        boolean route=external.routeLease();BlockPos waypoint=external.routeDestination();
        int food=external.hunger.getFoodLevel();
        external.pauseForNative();flushCarried();external.release();
        getEntityData().set(EXTERNAL_PRESENTATION,false);setExternalRelaxed(false);
        PresenceMemory.get(l).restoreInventory(inventory,this);survival.acceptExternalHunger(food);
        stopInputs();progressWatch.reset();resumeWork();nextExternalLease=age+20;
        boolean preempted=reason.startsWith("native_");
        if(stage!=null&&success){
            var next=PresenceProgression.next(PresenceProgressionInventory.read(this,inventory));
            success=next!=stage; // Real usable equipment or light, not a callback alone.
            if(!success)reason="progression_receipt_unverified";
        }
        hybridPolicy.externalResult(hybridLeaseKey,age,success,preempted);hybridLeaseKey="";
        if(stage!=null){
            progressionStatus=PresenceProgression.next(PresenceProgressionInventory.read(this,inventory)).name();
            progressionWindow=age+(success?(PresenceProgression.essential(stage)?20:240):preempted?60:80);
            OtherPresenceConfig.log("HYBRID PROGRESSION RESULT stage="+stage+" success="+success+" next="+progressionStatus+" reason="+reason);
            if(success){
                // A new tool changes the strategic state. Replan optional work from
                // the inventory rather than falsely report the native goal complete.
                playerBrain.interrupt();PresenceMemory.get(l).experience().clearIntent();
                cancelWood(l);woodPath=null;exploreTarget=null;visualGuide=null;leisureTarget=null;
                resourceTarget=null;foodTarget=null;lastResult="progression_receipt";stopInputs();return;
            }
        }
        OtherPresenceConfig.log("HYBRID NATIVE goal="+playerBrain.goal()+" success="+success+" reason="+reason);
        if(success&&!route&&(playerBrain.goal()!=PresencePlayerBrain.Goal.MINE||mineStock()>=mineTargetStock)){
            lastResult="external_receipt";endPlayerGoal(l,true);
        }else{
            progressOrigin=position();progressAge=age;woodProbeAt=age;nextRoute=age;woodPath=null;
            if(route&&success){lastResult="route_assisted";return;}
            if(route&&!preempted&&brush==null&&waypoint!=null){rejectedRoutes.put(waypoint,age+200);hybridReject(waypoint);}
            if(brush!=null){hybridBrush=brush;hybridBrushUntil=age+100;brushCleared=0;}
            if(reason.equals("route_stalled")||reason.equals("lease_timeout")||reason.equals("water_return")){lastRouteFailure=age;recovery.requestProbe(this,age);}
        }
    }
    private boolean hybridNativePriority(ServerLevel l,ServerPlayer p){
        if(isOnFire()||isInLava()||getHealth()<getMaxHealth()*.5f||external.hunger.getFoodLevel()<=6||
            temperament.anger().target(age)!=null||temperament.wantsGesture(age))return true;
        if(isInWater()&&getAirSupply()<100)return true;
        if(external.routeLease()&&!lit(l,BlockPos.containing(getEyePosition())))return true;
        if(age%10!=0)return false;
        for(var mob:l.getEntitiesOfClass(net.minecraft.world.entity.Mob.class,getBoundingBox().inflate(5)))
            if(mob instanceof net.minecraft.world.entity.monster.Enemy&&mob.isAlive()&&perceives(mob))return true;
        return false;
    }
    private void externalTick(ServerLevel l,ServerPlayer p){
        if(l.getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_MOBGRIEFING)){
            for(var item:l.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,getBoundingBox().inflate(.8))){
                if(item.isRemoved()||item.hasPickUpDelay())continue;
                var stack=item.getItem();int before=stack.getCount();
                external.inventory.insertStack(stack);
                int acquired=before-stack.getCount();
                if(acquired>0){take(item,acquired);if(stack.isEmpty())item.discard();else item.setItem(stack);}
            }
        }
        playerVision.externalTick(this,l,age);
        external.tick(l,age,p);planPhase="external_engine";
        if(external.leaseDone()){boolean ok=external.leaseSuccess();String reason=external.leaseReason();yieldExternal(l,ok,reason);return;}
        flushCarried();
        if(age%100==0)OtherPresenceConfig.log("EXTERNAL STATE "+external.status()+" observed="+externalObservedBlocks().size()+" "+inventorySummary().replace('\n',' '));
    }

    // Unlike Monster and Player, the PathfinderMob base does not advance
    // the vanilla hand-swing clock for this humanoid. Advance it on both sides.
    @Override public void aiStep(){
        if(!level().isClientSide&&externalEnabled())external.applyMovement();
        super.aiStep();
        updateSwingTime();
    }
    void swingBlock(){swing(net.minecraft.world.InteractionHand.MAIN_HAND);}
    private PresenceRules.Mode mode=PresenceRules.Mode.PERIPHERAL;
    private UUID subject;
    private int lifetime,age,exitAge,looked;
    private boolean exiting;
    private Path passingPath;
    private boolean training,ambientPresence;
    private PresenceHabits.Habit ambientHabit;
    private int ambientRetreatUntil,nextAmbientMove,nextAmbientRelocation;
    private static final net.minecraft.network.syncher.EntityDataAccessor<Boolean> PLAYER_TURN =
        net.minecraft.network.syncher.SynchedEntityData.defineId(OtherPresenceEntity.class,net.minecraft.network.syncher.EntityDataSerializers.BOOLEAN);
    private static final net.minecraft.network.syncher.EntityDataAccessor<Boolean> EXTERNAL_PRESENTATION =
        net.minecraft.network.syncher.SynchedEntityData.defineId(OtherPresenceEntity.class,net.minecraft.network.syncher.EntityDataSerializers.BOOLEAN);
    private static final net.minecraft.network.syncher.EntityDataAccessor<Boolean> EXTERNAL_RELAXED =
        net.minecraft.network.syncher.SynchedEntityData.defineId(OtherPresenceEntity.class,net.minecraft.network.syncher.EntityDataSerializers.BOOLEAN);
    private static final net.minecraft.network.syncher.EntityDataAccessor<Boolean> PERIPHERAL_SCENE =
        net.minecraft.network.syncher.SynchedEntityData.defineId(OtherPresenceEntity.class,net.minecraft.network.syncher.EntityDataSerializers.BOOLEAN);
    public boolean peripheralScene(){return getEntityData().get(PERIPHERAL_SCENE);}
    @Override protected void defineSynchedData(net.minecraft.network.syncher.SynchedEntityData.Builder builder){
        super.defineSynchedData(builder);builder.define(PLAYER_TURN,false);builder.define(EXTERNAL_PRESENTATION,false);builder.define(EXTERNAL_RELAXED,false);builder.define(PERIPHERAL_SCENE,false);
    }
    private boolean playerTurn(){return getEntityData().get(PLAYER_TURN);}
    @Override protected net.minecraft.world.entity.ai.control.BodyRotationControl createBodyControl(){
        return new net.minecraft.world.entity.ai.control.BodyRotationControl(this){
            @Override public void clientTick(){
                if(externalPresentation())return;
                if(!playerTurn()){super.clientTick();return;}
                setYBodyRot(getYRot());setYHeadRot(getYRot());
            }
        };
    }
    private void alignPlayerYaw(){
        setYBodyRot(getYRot());setYHeadRot(getYRot());
    }
    private void rotatePlayer(Vec3 desired){
        var delta=desired.subtract(getEyePosition());
        if(delta.lengthSqr()<.0001)return;
        float yaw=(float)(Math.atan2(delta.z,delta.x)*180/Math.PI)-90f;
        float pitch=(float)(-Math.atan2(delta.y,delta.horizontalDistance())*180/Math.PI);
        float current=getYRot();
        float diff=net.minecraft.util.Mth.wrapDegrees(yaw-current);
        // Camera yaw is independent of the path follower's movement vector.
        setYRot(current+net.minecraft.util.Mth.clamp(diff,-30f,30f));
        setXRot(net.minecraft.util.Mth.clamp(getXRot()+net.minecraft.util.Mth.clamp(pitch-getXRot(),-22f,22f),-90f,90f));
        alignPlayerYaw();
    }
    private PresenceTraining.Intent instruction=PresenceTraining.Intent.FREE,previousInstruction=PresenceTraining.Intent.FREE;
    private int instructionUntil,requestSerial,requestTick=-1000;
    private final net.minecraft.world.SimpleContainer inventory=new net.minecraft.world.SimpleContainer(36){
        @Override public boolean stillValid(net.minecraft.world.entity.player.Player player){
            return player instanceof ServerPlayer p&&trainingFor(p)&&ManifestationController.owns(OtherPresenceEntity.this)&&p.level()==OtherPresenceEntity.this.level()&&inventoryRestored;
        }
        @Override public void stopOpen(net.minecraft.world.entity.player.Player player){
            if(isAlive()&&ManifestationController.owns(OtherPresenceEntity.this))flushCarried();
        }
    };
    boolean openCarriedInventory(ServerPlayer player){
        if(!trainingFor(player)||!ManifestationController.owns(this)||!(level() instanceof ServerLevel server)||player.level()!=server)return false;
        if(!inventoryRestored){PresenceMemory.get(server).restoreInventory(inventory,this);inventoryRestored=true;}
        if(externalEnabled()){player.sendSystemMessage(net.minecraft.network.chat.Component.literal(inventorySummary()));return true;}
        return player.openMenu(new net.minecraft.world.SimpleMenuProvider(
            (id,playerInventory,viewer)->inventory.stillValid(viewer)?
                new net.minecraft.world.inventory.ChestMenu(net.minecraft.world.inventory.MenuType.GENERIC_9x4,id,playerInventory,inventory,4):null,
            net.minecraft.network.chat.Component.literal("The Other Presence - Inventário")
        )).isPresent();
    }
    private boolean inventoryRestored;
    private int lessonSamples,lessonStartSkills,lastLessonSkillCount;
    private BlockPos lessonFocus;
    private int lessonFocusUntil;
    private final PresenceSurvival survival=new PresenceSurvival();
    private final PresenceCognition cognition=new PresenceCognition();
    private final PresencePlayerBrain playerBrain=cognition.brain;
    private final PresenceExpedition expedition=new PresenceExpedition();
    private final PresenceControl control=playerBrain.control();
    private final PresenceEngineering engineering=new PresenceEngineering();
    private final PresenceHouseProject houseProject=new PresenceHouseProject();
    private BlockPos dropOrigin;
    private int dropUntil,dropEarliest,nextDropRoute;
    private final java.util.Map<Integer,Integer> failedDrops=new java.util.HashMap<>();
    private int trackedDropId=-1,dropProgressAge;
    private Vec3 dropProgress;
    private boolean spectatorExperiment;
    private final PresenceTemperament temperament=new PresenceTemperament();
    private final PresenceTraversal traversal=new PresenceTraversal();
    private boolean angerResponding;
    private int mineExitFailures;
    private double mineExitRemaining=Double.POSITIVE_INFINITY;
    private BlockPos mineExitWaypoint;
    private BlockPos lastLitPosition;
    private int nextLightAction;
    private boolean visionDark;
    private boolean autonomousMining,solo,returningHome;
    private int nextHomeRoute,lastHomeVisit,homeRetry,homeProgressAge;
    private Vec3 homeProgress;
    private BlockPos foodTarget;
    private net.minecraft.world.entity.LivingEntity leisureTarget;
    private int leisureUntil;
    private final java.util.Random freeChoiceRandom=new java.util.Random();
    private net.minecraft.world.entity.item.ItemEntity resourceTarget;
    private Vec3 resourceProgress;
    private int resourceProgressAge;
    private boolean brainMining(){return instruction==PresenceTraining.Intent.MINE||autonomousMining;}
    private Vec3 gaze;
    private int gazeUntil;
    private Vec3 smoothedGaze;
    private Vec3 progressOrigin,exploreTarget;
    private int progressAge,planDeadline,nextRoute,actionStarted,woodProbeAt;
    private boolean regrouping;
    private PresenceLocomotion.Gait gait=PresenceLocomotion.Gait.IDLE;
    private Vec3 previousPlayerSample;
    private boolean previousPlayerGround=true;
    private int lastHop=-100,nextGaitSample;
    private int nextHabitChoice,walkUntil,nextScan,scanUntil;
    private boolean sprintHabit;
    private Vec3 scanGaze;
    private int workBatch,workDone,initialLogs;
    private boolean awaitingLogs;
    private boolean seekingStone,seekingIron,seekingDiamond,seekingCoal;
    private boolean oreTrip(){return seekingIron||seekingDiamond;}
    private final PresenceAutonomy autonomy=new PresenceAutonomy();
    private final PresenceFarm farm=new PresenceFarm();
    private PresenceIronPlan.Task ironTask=PresenceIronPlan.Task.NONE;
    private final PresenceDynamicPriority priorities=cognition.dps;
    private int nextPriorityReview;
    private int stationMoves;
    private int nextNaturalGesture;
    private final PresencePlayerVision playerVision=new PresencePlayerVision();
    private BlockPos visualGuide;
    private double visualGuideStart;
    private int visualApproachAt;
    private BlockPos priorityOre;
    private int priorityOreUntil;
    private PresenceStrategy.Objective strategicObjective=PresenceStrategy.Objective.STONE_TOOLS;
    private PresenceSpatialMemory.Site resumeSite;
    private BlockPos activeSite;
    private int resumeIndex,resumeRetry,resumeSince,mineSearchUntil;
    private Vec3 resumeProgress;
    private boolean siteChecked;
    private int mineStartStock,mineTargetStock,stairDepth,stairStarted,stairRouteAt;
    private BlockPos mineEntrance,stairFoot,stairDig;
    private final java.util.ArrayDeque<BlockPos> mineReturnTrail=new java.util.ArrayDeque<>();
    private boolean mineReturning;
    private int mineReturnRetry,mineReturnProgressAge,mineReturnCooldown;
    private Vec3 mineReturnProgress;
    private int exploredLegs,nextOpportunityScan,nextCaveSearch,opportunityUntil;
    private final PresenceProgressWatch progressWatch=new PresenceProgressWatch();
    private int replanStreak,lastReplan=-1000;
    private BlockPos replanRegion;
    private final java.util.Map<BlockPos,Integer> rejectedRoutes=new java.util.HashMap<>();
    private PresencePlayerBrain.Goal noticedOpportunity=PresencePlayerBrain.Goal.NONE;
    private BlockPos caveTarget,noticedCave;
    private int noticedCaveUntil;
    private final java.util.Map<BlockPos,Integer> caveFrontiers=new java.util.HashMap<>();
    private double caveRemaining;
    private int caveLegs,caveSlice,frontierPass;
    private Vec3 caveProgress;
    private int caveProgressAge,caveRouteAt;
    private final java.util.Map<BlockPos,Integer> recentCaves=new java.util.HashMap<>();
    private final java.util.ArrayDeque<BlockPos> visitedRegions=new java.util.ArrayDeque<>();
    private net.minecraft.core.Direction stairHeading;
    private final java.util.Set<BlockPos> rejectedStairSteps=new java.util.HashSet<>();
    private final java.util.Map<BlockPos,Integer> abandonedMineSites=new java.util.HashMap<>();
    private BlockPos workOrigin;
    private int lastProgressLog;
    private Vec3 gaitSamplePosition;
    private double measuredTravel;
    private int gaitSamples,bodyTurnUntil;
    private BlockPos brushTarget;
    private int brushTicks,brushCleared;
    private double locomotionSpeed=.25;
    private String gaitContext="travel";
    private int learnedWalk,learnedRun,learnedHop,learnedSneak;
    private String lastResult="none",planPhase="idle";
    private final java.util.Map<BlockPos,Integer> failedWood=new java.util.HashMap<>();
    private final java.util.ArrayDeque<BlockPos> recentExplore=new java.util.ArrayDeque<>();
    void enableTraining(){training=true;getEntityData().set(PLAYER_TURN,true);alignPlayerYaw();lifetime=Integer.MAX_VALUE;}
    void enableAutonomousTraining(){enableTraining();solo=true;}
    void stopTrainingNow(){flushCarried();requestExit();discard();}
    boolean trainingFor(ServerPlayer p){return training&&!exiting&&p.getUUID().equals(subject)&&isAlive();}
    boolean rememberHome(ServerPlayer p){
        if(!trainingFor(p)||p.level()!=level()||!OtherPresenceEvents.validGround(p.serverLevel(),p.blockPosition()))return false;
        PresenceMemory.get(p.serverLevel()).rememberHome(p.serverLevel(),p.blockPosition());
        lastHomeVisit=age;homeRetry=0;return true;
    }
    boolean soloMode(ServerPlayer p,boolean enabled){
        if(!trainingFor(p)||p.level()!=level())return false;
        // The independent experiment can begin without a predefined home.
        spectatorExperiment=false;
        if(externalEnabled())yieldExternal(p.serverLevel(),false,"native_mode");
        interruptMotion(p.serverLevel());
        solo=enabled;++requestSerial;instruction=PresenceTraining.Intent.FREE;regrouping=false;returningHome=false;
        if(autonomousMining)queueMineReturn();
        resetMinePlan();caveTarget=null;dropOrigin=null;
        playerBrain.interrupt();autonomousMining=false;resourceTarget=null;foodTarget=null;
        survival.pauseForLesson(this);cancelWood(p.serverLevel());woodPath=null;exploreTarget=null;
        getNavigation().stop();lastHomeVisit=age;homeRetry=0;return true;
    }
    boolean soloActive(){return training&&(solo||spectatorExperiment)&&!exiting&&isAlive();}
    boolean trainingActive(){return training&&!exiting&&isAlive();}
    public boolean playerLikeTarget(){return soloActive()&&ManifestationController.owns(this);}
    String diagnostics(){
        return String.format(java.util.Locale.ROOT,"training=%s action=%s instruction=%s curiosity=%.2f caution=%.2f confidence=%.2f boredom=%.2f persistence=%.2f wood=%s route=%s head=%s inventory=%s phase=%s result=%s failedTargets=%d gait=%s context=%s habits=%d/%d/%d/%d",
            training,curiosity.action,instruction,curiosity.curiosity,curiosity.caution,curiosity.confidence,curiosity.boredom,curiosity.persistence,woodTarget,!getNavigation().isDone(),gaze,inventory,planPhase,lastResult,failedWood.size(),gait,gaitContext,learnedWalk,learnedRun,learnedHop,learnedSneak)+" progression="+progressionStatus+" survival="+survival.status()+" brain="+playerBrain.status(age)+" solo="+solo+" home="+(level() instanceof ServerLevel l?PresenceMemory.get(l).home(l):null)+" affect="+temperament.status()+String.format(java.util.Locale.ROOT," anger=%.2f angerTarget=%s",temperament.anger().level(age),temperament.anger().target(age))+" dark="+visionDark+" house="+houseProject.status()+" mine="+(autonomousMining?(seekingCoal?"coal":seekingDiamond?"diamond":seekingStone?"stone":"ore")+":"+mineStock()+"/"+mineTargetStock+" stairs="+stairDepth+" next="+stairFoot:"none")+" strategy="+(level() instanceof ServerLevel ml?PresenceMemory.get(ml).spatial().status():"none")+" autonomy="+autonomy.status()+" farm="+farm.status()+" advisor="+expedition.status()+" step="+cognition.step()+" swimming="+waterTravel.status()+" engineering="+engineering.status()+" dps="+priorities.status()+" ironTask="+ironTask+" vision="+playerVision.status()+" torches="+torchSupply()+" cave="+caveTarget+" discoveredCave="+noticedCave+" caveLegs="+caveLegs+" traversal="+traversal.status()+" recovery="+recovery.status()+" replans="+progressWatch.repairs()+" mineReturn="+mineReturning+" returning="+returningHome+" lastHomeNight="+(level() instanceof ServerLevel sl?PresenceMemory.get(sl).lastHomeNight():-1);
    }
    boolean startLesson(ServerPlayer p){
        if(!trainingFor(p)||!ManifestationController.owns(this))return false;
        ++requestSerial; // Ignore pending asynchronous interpretations.
        applyInstruction(p,PresenceTraining.Intent.OBSERVE);
        return true;
    }
    boolean stopLesson(ServerPlayer p){
        if(!trainingFor(p)||instruction!=PresenceTraining.Intent.OBSERVE)return false;
        ++requestSerial;
        finishLesson(p.serverLevel(),p);
        return true;
    }
    private void finishLesson(ServerLevel level,ServerPlayer p){
        int learned=Math.max(0,PresenceMemory.get(level).skillCount()-lessonStartSkills);
        finishInstruction(level,lessonSamples>0);
        lessonFocus=null;
        p.sendSystemMessage(net.minecraft.network.chat.Component.literal("WTY: observação concluída | amostras visíveis: "+lessonSamples+" | novos conhecimentos: "+learned));
    }
    private void watchLesson(ServerLevel level,ServerPlayer p){
        planPhase="observe_lesson";
        double distance=distanceToSqr(p);
        if(distance>36||!perceives(p)){
            // Reacquire only from a visible subject or its recent witnessed position.
            if(age%15==0){
                if(perceives(p))getNavigation().moveTo(p,.85);
                else if(lastObserved!=null&&age-lastObservedAge<=100)
                    getNavigation().moveTo(lastObserved.x,lastObserved.y,lastObserved.z,.8);
                else getNavigation().stop();
            }
        }else if(distance<9){
            getNavigation().stop();
        }else getNavigation().stop();
        if(!perceives(p))return;
        lastObserved=p.position();lastObservedAge=age;
        if(age%10==0)lessonSamples++;
        if(lessonFocus!=null&&age<=lessonFocusUntil&&visibleBlock(level,lessonFocus)){
            lookAtPoint(Vec3.atCenterOf(lessonFocus));return;
        }
        // Follow the demonstrated action, not just the player's face.
        if(p.swinging||p.isUsingItem()){
            var hit=p.pick(5.0,0.0f,false);
            if(hit instanceof net.minecraft.world.phys.BlockHitResult blockHit&&hit.getType()==net.minecraft.world.phys.HitResult.Type.BLOCK&&visibleBlock(level,blockHit.getBlockPos())){
                lookAtPoint(blockHit.getLocation());return;
            }
            lookAtPoint(p.getEyePosition().add(p.getLookAngle().scale(1.0)));
        }else lookAtPoint(p.getEyePosition());
        if(age%20==0){
            int count=PresenceMemory.get(level).skillCount();
            if(count>lastLessonSkillCount){
                OtherPresenceConfig.log("LESSON new knowledge="+(count-lastLessonSkillCount));
                lastLessonSkillCount=count;
            }
        }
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
        if(externalEnabled())yieldExternal(p.serverLevel(),false,"native_instruction");
        if(instruction!=PresenceTraining.Intent.FREE)previousInstruction=instruction;
        if(autonomousMining)queueMineReturn();
        resetMinePlan();caveTarget=null;dropOrigin=null;
        playerBrain.interrupt();autonomousMining=false;resourceTarget=null;foodTarget=null;returningHome=false;
        interruptMotion(p.serverLevel());survival.pauseForLesson(this);
        instruction=intent;instructionUntil=age+(intent==PresenceTraining.Intent.OBSERVE?1200:600);
        if(intent==PresenceTraining.Intent.OBSERVE){lessonSamples=0;lessonStartSkills=PresenceMemory.get(p.serverLevel()).skillCount();lastLessonSkillCount=lessonStartSkills;lessonFocus=null;lastObserved=null;survival.pauseForLesson(this);}
        cancelWood(p.serverLevel());getNavigation().stop();exploreTarget=null;regrouping=false;gazeUntil=0;curiosity.nextDecision=age;
        OtherPresenceConfig.log("TRAINING intent="+intent+" "+diagnostics());
        p.sendSystemMessage(net.minecraft.network.chat.Component.literal("WTY: intenção recebida: "+intent));
    }
    void lookAtPoint(Vec3 point){
        gaze=point;gazeUntil=age+12;
    }
    private boolean aimPending;
    boolean aimPending(){return aimPending;}
    private net.minecraft.world.phys.BlockHitResult crosshairRay(ServerLevel l,double reach){
        var eye=getEyePosition();
        var end=eye.add(calculateViewVector(getXRot(),getYHeadRot()).scale(reach));
        return l.clip(new net.minecraft.world.level.ClipContext(eye,end,net.minecraft.world.level.ClipContext.Block.OUTLINE,net.minecraft.world.level.ClipContext.Fluid.NONE,this));
    }
    private net.minecraft.world.phys.BlockHitResult rayTo(ServerLevel l,Vec3 point){
        return l.clip(new net.minecraft.world.level.ClipContext(getEyePosition(),point,net.minecraft.world.level.ClipContext.Block.OUTLINE,net.minecraft.world.level.ClipContext.Fluid.NONE,this));
    }
    private boolean hitBlock(net.minecraft.world.phys.BlockHitResult hit,BlockPos pos){
        return hit.getType()==net.minecraft.world.phys.HitResult.Type.BLOCK&&hit.getBlockPos().equals(pos);
    }
    private void aimAt(Vec3 point){
        getNavigation().stop();
        lookAtPoint(point);
        aimPending=true;
    }
    boolean aimBlock(ServerLevel l,BlockPos pos){
        if(!training){lookAtPoint(Vec3.atCenterOf(pos));return true;}
        if(!l.hasChunkAt(pos))return false;
        var shape=l.getBlockState(pos).getShape(l,pos);
        if(shape.isEmpty())return false;
        var point=shape.bounds().getCenter().add(pos.getX(),pos.getY(),pos.getZ());
        if(getEyePosition().distanceToSqr(point)>20.25||!hitBlock(rayTo(l,point),pos))return false;
        var hit=crosshairRay(l,4.5);
        if(hitBlock(hit,pos)){lookAtPoint(point);return true;}
        aimAt(point);return false;
    }
    net.minecraft.world.level.block.state.BlockState orientedPlacement(ServerLevel l,net.minecraft.world.level.block.state.BlockState state,BlockPos pos){
        var hit=crosshairRay(l,4.5);
        var face=hit.getType()==net.minecraft.world.phys.HitResult.Type.BLOCK&&hit.getBlockPos().relative(hit.getDirection()).equals(pos)?hit.getDirection():net.minecraft.core.Direction.UP;
        return PresencePlacement.orient(state,getDirection(),face);
    }
    boolean aimPlacement(ServerLevel l,BlockPos pos){return aimPlacement(l,pos,null);}
    private boolean aimPlacement(ServerLevel l,BlockPos pos,Direction requiredFace){
        if(!training){lookAtPoint(Vec3.atCenterOf(pos));return true;}
        if(!l.hasChunkAt(pos)||!l.getBlockState(pos).isAir())return false;
        var current=crosshairRay(l,4.5);
        if(current.getType()==net.minecraft.world.phys.HitResult.Type.BLOCK&&current.getBlockPos().relative(current.getDirection()).equals(pos)
                &&(requiredFace==null||requiredFace==current.getDirection()))return true;
        // A block is placed against an actual neighboring face, never into thin air.
        Vec3 best=null;double distance=20.25;
        for(var dir:net.minecraft.core.Direction.values()){
            if(requiredFace!=null&&dir.getOpposite()!=requiredFace)continue;
            var support=pos.relative(dir);
            if(!l.hasChunkAt(support)||l.getBlockState(support).getShape(l,support).isEmpty())continue;
            var face=dir.getOpposite();
            var point=Vec3.atCenterOf(support).add(face.getStepX()*.499,face.getStepY()*.499,face.getStepZ()*.499);
            double d=getEyePosition().distanceToSqr(point);if(d>distance)continue;
            var hit=rayTo(l,point);
            if(!hitBlock(hit,support)||hit.getDirection()!=face)continue;
            best=point;distance=d;
        }
        if(best!=null)aimAt(best);
        return false;
    }
    boolean aimEntity(ServerLevel l,net.minecraft.world.entity.LivingEntity target){
        if(!training)return true;
        var eye=getEyePosition();
        var point=target.getBoundingBox().getCenter();
        var end=eye.add(calculateViewVector(getXRot(),getYHeadRot()).scale(3));
        var box=target.getBoundingBox();
        var intersection=box.clip(eye,end);
        if(box.contains(eye)||intersection.isPresent()){
            double distance=box.contains(eye)?0:eye.distanceToSqr(intersection.get());
            var block=crosshairRay(l,3);
            if(block.getType()==net.minecraft.world.phys.HitResult.Type.MISS||eye.distanceToSqr(block.getLocation())>=distance){
                boolean obstructed=false;
                for(var other:l.getEntities(this,getBoundingBox().inflate(4))){
                    if(other==target||!other.isPickable())continue;
                    var otherBox=other.getBoundingBox();var hit=otherBox.clip(eye,end);
                    if(otherBox.contains(eye)||hit.isPresent()&&eye.distanceToSqr(hit.get())<distance){obstructed=true;break;}
                }
                if(!obstructed){lookAtPoint(point);return true;}
            }
        }
        aimAt(point);return false;
    }
    private void observePlayerGait(ServerLevel level,ServerPlayer p){
        if(!perceives(p)||distanceToSqr(p)>40*40||p.getAbilities().flying||p.isPassenger()||p.isSpectator()){
            previousPlayerSample=null;previousPlayerGround=true;return;
        }
        Vec3 now=p.position();
        if(previousPlayerSample!=null){
            Vec3 delta=now.subtract(previousPlayerSample);
            if(delta.lengthSqr()<4&&delta.horizontalDistanceSqr()>.0004){
                String context=delta.horizontalDistanceSqr()>.025?"travel":"local";
                if(p.isShiftKeyDown())context="local";
                boolean hop=previousPlayerGround&&!p.onGround()&&delta.y>.12&&p.isSprinting();
                String observed=hop?"run_jump":p.isShiftKeyDown()?"crouch":p.isSprinting()?"run":"walk";
                if(hop||age%10==0&&p.onGround())PresenceMemory.get(level).observeLocomotion(level,subject,context,observed);
            }
        }
        previousPlayerSample=now;previousPlayerGround=p.onGround();
    }
    private void updateLocomotion(ServerLevel level,ServerPlayer p){
        var path=getNavigation().getPath();
        boolean moving=path!=null&&!getNavigation().isDone()&&path.getNextNodeIndex()<path.getNodeCount();
        boolean urgent=regrouping||instruction==PresenceTraining.Intent.FOLLOW||instruction==PresenceTraining.Intent.COME;
        boolean cautious=curiosity.action==PresenceCuriosity.Action.RETREAT||(!urgent&&woodTarget!=null&&distanceToSqr(Vec3.atCenterOf(woodTarget))<16);
        Vec3 ahead=moving?path.getEntityPosAtNode(this,path.getNextNodeIndex()).subtract(position()):Vec3.ZERO;
        boolean safeRun=moving&&!isInWater()&&!isInLava()&&Math.abs(ahead.y)<.6;
        if(safeRun){
            Vec3 dir=ahead.multiply(1,0,1).normalize();
            for(double d:new double[]{.7,1.4}){
                Vec3 offset=dir.scale(d);
                if(!level.hasChunkAt(BlockPos.containing(position().add(offset)))||!level.noCollision(this,getBoundingBox().move(offset))||level.noCollision(this,getBoundingBox().move(offset.x,-.6,offset.z))){safeRun=false;break;}
            }
        }
        gaitContext=cautious?"local":"travel";
        if(age>=nextGaitSample){
            nextGaitSample=age+20;var memory=PresenceMemory.get(level);
            learnedWalk=memory.locomotionSamples(subject,gaitContext,"walk");
            learnedRun=memory.locomotionSamples(subject,gaitContext,"run");
            learnedHop=memory.locomotionSamples(subject,gaitContext,"run_jump");
            learnedSneak=memory.locomotionSamples(subject,"local","crouch");
        }
        boolean working=woodTarget!=null&&getEyePosition().distanceToSqr(Vec3.atCenterOf(woodTarget))<20||resourceTarget!=null&&distanceToSqr(resourceTarget)<9||planPhase.equals("harvest_food");
        boolean longTrip=moving&&(path.getNodeCount()-path.getNextNodeIndex()>5||distanceToSqr(Vec3.atBottomCenterOf(path.getTarget()))>36);
        boolean ledge=false;
        if(moving&&ahead.horizontalDistanceSqr()>.01&&Math.abs(ahead.y)<.6){
            var dir=ahead.multiply(1,0,1).normalize();
            var step=BlockPos.containing(position().add(dir.scale(.85)));
            if(level.hasChunkAt(step)&&level.getBlockState(step.below()).getCollisionShape(level,step.below()).isEmpty()&&level.getBlockState(step.below(2)).getCollisionShape(level,step.below(2)).isEmpty())ledge=true;
        }
        if(age>=nextHabitChoice){
            nextHabitChoice=age+40+freeChoiceRandom.nextInt(100);
            sprintHabit=survival.hunger()>6&&freeChoiceRandom.nextDouble()<(learnedRun+learnedHop>learnedWalk?.8:.6);
            if(freeChoiceRandom.nextInt(5)==0)walkUntil=age+20+freeChoiceRandom.nextInt(30);
        }
        var next=training?PresenceLocomotion.player(moving,regrouping||planPhase.equals("survival"),working||planPhase.equals("inspect_cave")||planPhase.equals("return_from_mine"),ledge,safeRun&&survival.hunger()>6,longTrip,sprintHabit,age<walkUntil&&!planPhase.equals("survival")):PresenceLocomotion.choose(moving,urgent,cautious,safeRun,learnedWalk,learnedRun,learnedHop,learnedSneak);
        if(next!=gait){measuredTravel=0;gaitSamples=0;gait=next;OtherPresenceConfig.log("LOCOMOTION gait="+gait+" context="+gaitContext+" learned="+learnedWalk+"/"+learnedRun+"/"+learnedHop+"/"+learnedSneak);}
        // Player movement attributes are not blocks/tick. Vanilla travel and friction
        // convert .10 into walking speed and apply the sprint modifier exactly once.
        double desiredSpeed=training?(isInWater()?.10:PresenceLocomotion.playerBaseSpeed(gait)):PresenceLocomotion.speed(gait);
        locomotionSpeed=training?desiredSpeed:locomotionSpeed+(desiredSpeed-locomotionSpeed)*.25;
        var attribute=getAttribute(Attributes.MOVEMENT_SPEED);if(attribute!=null)attribute.setBaseValue(locomotionSpeed);
        boolean forwardTravel=!training||!moving||PresenceMovementInput.project(ahead.x,ahead.z,getYRot()).forward()>.7;
        setSprinting(traversal.sprint()||forwardTravel&&(gait==PresenceLocomotion.Gait.RUN||gait==PresenceLocomotion.Gait.RUN_JUMP));
        setShiftKeyDown(gait==PresenceLocomotion.Gait.CROUCH);
        // In solo practice, ordinary navigation handles steps. Occasional sprint
        // hops are spaced far apart, on actual flat unobstructed travel only.
        if(training&&!traversal.active()&&PresenceStability.sprintHop(isSprinting(),longTrip,safeRun&&!ledge,working,onGround(),survival.hunger(),age-lastHop,PresenceMovementInput.project(ahead.x,ahead.z,getYRot()).forward())&&level.noCollision(this,getBoundingBox().move(0,.9,0))){
            lastHop=age;
            // Occasionally mistime an optional flat-ground sprint hop; never required navigation jumps.
            if(!solo||freeChoiceRandom.nextInt(12)!=0)getJumpControl().jump();
        }
        if(!training&&gait==PresenceLocomotion.Gait.RUN_JUMP&&safeRun&&onGround()&&age-lastHop>=12&&ahead.horizontalDistanceSqr()>.5&&level.noCollision(this,getBoundingBox().move(0,.75,0))){
            lastHop=age;getJumpControl().jump();
        }
    }
    private void updateAttention(){
        Vec3 desired=age<=gazeUntil?gaze:null;
        if(desired==null&&!getNavigation().isDone()){
            var path=getNavigation().getPath();
            if(path!=null&&path.getNextNodeIndex()<path.getNodeCount()){
                int i=path.getNextNodeIndex();
                var next=path.getEntityPosAtNode(this,Math.min(i+2,path.getNodeCount()-1));
                desired=next.add(0,1.4,0);
            }
        }
        if(training&&age>gazeUntil&&instruction==PresenceTraining.Intent.FREE&&!(desired!=null&&(gait==PresenceLocomotion.Gait.RUN||gait==PresenceLocomotion.Gait.RUN_JUMP))){
            if(age>=nextScan){
                nextScan=age+14+freeChoiceRandom.nextInt(35);
                scanUntil=age+8+freeChoiceRandom.nextInt(13);
                Vec3 forward=desired==null?getLookAngle().multiply(1,0,1):desired.subtract(getEyePosition()).multiply(1,0,1);
                if(forward.horizontalDistanceSqr()<.01)forward=new Vec3(0,0,1);
                forward=forward.normalize();
                double angle=(freeChoiceRandom.nextDouble()-.5)*(desired==null?3.1:1.65);
                double x=forward.x*Math.cos(angle)-forward.z*Math.sin(angle),z=forward.x*Math.sin(angle)+forward.z*Math.cos(angle);
                scanGaze=getEyePosition().add(x*5,(freeChoiceRandom.nextDouble()-.65)*2.8,z*5);
            }
            if(age<scanUntil&&scanGaze!=null)desired=scanGaze;
            else if(desired==null){Vec3 direction=scanGaze==null?getLookAngle():scanGaze.subtract(getEyePosition());desired=getEyePosition().add(direction.normalize().scale(4));}
        }
        if(training){
            if(desired!=null)rotatePlayer(desired);
            else alignPlayerYaw();
            smoothedGaze=null;
            return;
        }
        if(desired==null){smoothedGaze=null;return;}
        smoothedGaze=smoothedGaze==null?desired:smoothedGaze.lerp(desired,.20);
        getLookControl().setLookAt(smoothedGaze.x,smoothedGaze.y,smoothedGaze.z,8,7);
    }
    // Move real inventory items into equipment slots; never manufacture a visual copy.
    private boolean observedTorch;
    private void equipObservedTorch(ServerLevel level,ServerPlayer player){
        var torch=net.minecraft.world.item.Items.TORCH;
        var memory=PresenceMemory.get(level);
        boolean seen=player!=null&&hasLineOfSight(player)&&distanceToSqr(player)<=144&&player.getOffhandItem().is(torch);
        if(seen&&!observedTorch)memory.learnSkill(player.getOffhandItem(),"carry_light");
        observedTorch=seen;
        if(!getOffhandItem().isEmpty())return;
        for(int i=0;i<inventory.getContainerSize();i++){
            var stack=inventory.getItem(i);
            if(!stack.is(torch)||(!training&&memory.skill(stack,"carry_light")==0))continue;
            setItemSlot(net.minecraft.world.entity.EquipmentSlot.OFFHAND,stack.split(1));
            inventory.setChanged();memory.learnSkill(getOffhandItem(),"carry_light");
            break;
        }
    }
    void equipForTerrain(ServerLevel l,net.minecraft.world.level.block.state.BlockState state){equipWoodTool(l,state);}
    boolean engineerToward(ServerLevel l,BlockPos target){return engineering.plan(this,l,target,age,traversal);}
    private void equipWoodTool(ServerLevel level,net.minecraft.world.level.block.state.BlockState state){
        var memory=PresenceMemory.get(level);String action=PresenceMemory.miningAction(state);
        boolean mining=brainMining()&&!training;
        boolean needsCorrect=state.requiresCorrectToolForDrops();
        float best=(mining&&!knownHarvestTool(level,state,getMainHandItem())||training&&needsCorrect&&!getMainHandItem().isCorrectToolForDrops(state))?0:getMainHandItem().getDestroySpeed(state);
        int slot=-1;
        for(int i=0;i<inventory.getContainerSize();i++){
            var stack=inventory.getItem(i);
            if(stack.isEmpty()||(!training&&memory.skill(stack,action)==0)||(mining&&!knownHarvestTool(level,state,stack))||(training&&needsCorrect&&!stack.isCorrectToolForDrops(state)))continue;
            float speed=stack.getDestroySpeed(state);
            var current=slot<0?getMainHandItem():inventory.getItem(slot);
            if(speed>best||speed==best&&speed>1&&stack.getMaxDamage()-stack.getDamageValue()>current.getMaxDamage()-current.getDamageValue()){best=speed;slot=i;}
        }
        if(slot<0)return;
        var old=getMainHandItem();
        var tool=inventory.getItem(slot);
        inventory.setItem(slot,old);
        setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND,tool);
    }
    // Vanilla Player.aiStep uses a 1.0 / 0.5 / 1.0 expanded box for item contact.
    // Keep the inventory transaction independent from the visual targeting ray.
    private net.minecraft.world.phys.AABB pickupBox(){return getBoundingBox().inflate(1.0,.5,1.0);}
    private boolean touchingDrop(net.minecraft.world.entity.item.ItemEntity item){
        return pickupBox().intersects(item.getBoundingBox());
    }
    private boolean clearPickupContact(ServerLevel level,net.minecraft.world.entity.item.ItemEntity item){
        if(getBoundingBox().intersects(item.getBoundingBox()))return true;
        var at=item.getBoundingBox().getCenter();
        var from=new Vec3(getX(),Math.max(getBoundingBox().minY+.1,Math.min(getBoundingBox().maxY-.1,at.y)),getZ());
        var hit=level.clip(new net.minecraft.world.level.ClipContext(from,at,net.minecraft.world.level.ClipContext.Block.COLLIDER,net.minecraft.world.level.ClipContext.Fluid.NONE,this));
        return hit.getType()==net.minecraft.world.phys.HitResult.Type.MISS;
    }
    private int pickupDrop(ServerLevel level,net.minecraft.world.entity.item.ItemEntity item){
        if(!level.getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_MOBGRIEFING)||!item.isAlive()||item.hasPickUpDelay()||!worthwhileDrop(item.getItem())||!touchingDrop(item)||!clearPickupContact(level,item))return 0;
        var before=item.getItem();int count=before.getCount();
        var remainder=inventory.addItem(before.copy());int taken=count-remainder.getCount();
        if(taken<=0)return 0;
        take(item,taken);
        if(remainder.isEmpty())item.discard();else item.setItem(remainder);
        inventory.setChanged();
        OtherPresenceConfig.log("PICKUP count="+taken+" item="+before.getItem());
        return taken;
    }
    private int pickupNearby(ServerLevel level){
        if(!level.getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_MOBGRIEFING))return 0;
        int total=0;
        for(var item:level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,pickupBox()))total+=pickupDrop(level,item);
        return total;
    }
    private boolean doorInteraction(ServerLevel level,boolean open){
        BlockPos origin=blockPosition();
        for(BlockPos q:BlockPos.betweenClosed(origin.offset(-2,-1,-2),origin.offset(2,2,2))){
            var state=level.getBlockState(q);
            if(!(state.getBlock() instanceof net.minecraft.world.level.block.DoorBlock door)||state.is(net.minecraft.world.level.block.Blocks.IRON_DOOR)||!visibleBlock(level,q)||state.getValue(net.minecraft.world.level.block.DoorBlock.OPEN)==open||distanceToSqr(Vec3.atCenterOf(q))>9)continue;
            if(!aimBlock(level,q))return false;
            lookAtPoint(Vec3.atCenterOf(q));swing(net.minecraft.world.InteractionHand.MAIN_HAND);
            door.setOpen(this,level,state,q,open);
            PresenceMemory.get(level).learnActivity(level,subject,q,open?"door_open_practiced":"door_close_practiced");return true;
        }
        return false;
    }
    boolean placePracticeBlock(ServerLevel level){
        if(!level.getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_MOBGRIEFING))return false;
        for(int i=0;i<inventory.getContainerSize();i++){
            var stack=inventory.getItem(i);
            if(!(stack.getItem() instanceof net.minecraft.world.item.BlockItem item))continue;
            var place=item.getBlock().defaultBlockState();
            if(!place.is(net.minecraft.tags.BlockTags.LOGS)&&!place.is(net.minecraft.tags.BlockTags.PLANKS)&&!place.is(net.minecraft.world.level.block.Blocks.COBBLESTONE))continue;
            for(var dir:net.minecraft.core.Direction.Plane.HORIZONTAL){
                BlockPos q=blockPosition().relative(dir,2);
                if(!level.hasChunkAt(q)||!level.getBlockState(q).isAir()||!level.getBlockState(q.below()).isSolidRender(level,q.below())||!visibleBlock(level,q)||!level.getEntities(this,new net.minecraft.world.phys.AABB(q)).isEmpty())continue;
                if(!place.canSurvive(level,q))continue;
                if(!aimPlacement(level,q))return false;
                var held=getMainHandItem();inventory.setItem(i,held);
                setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND,stack);
                lookAtPoint(Vec3.atCenterOf(q));swing(net.minecraft.world.InteractionHand.MAIN_HAND);
                if(level.setBlockAndUpdate(q,orientedPlacement(level,place,q))){
                    PresenceMemory.get(level).placedWood(level,q,false);
                    PresenceMemory.get(level).learnSkill(stack,"place");
                    stack.shrink(1);inventory.setChanged();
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
        cancelWood(level);getNavigation().stop();gazeUntil=0;
    }
    private boolean guidedTick(ServerLevel level,ServerPlayer p){
        if(instruction==PresenceTraining.Intent.FREE)return false;
        if(age>=instructionUntil){if(instruction==PresenceTraining.Intent.OBSERVE)finishLesson(level,p);else finishInstruction(level,instruction==PresenceTraining.Intent.WAIT||instruction==PresenceTraining.Intent.FOLLOW);return false;}
        switch(instruction){
            case COME,FOLLOW -> {
                if(distanceToSqr(p)>16){
                    if(age%15==0||getNavigation().isDone())getNavigation().moveTo(p,distanceToSqr(p)>100?1.25:0.9);
                }else{getNavigation().stop();if(instruction==PresenceTraining.Intent.COME)finishInstruction(level,true);}
                lookAtPoint(p.getEyePosition());
            }
            case WOOD,MINE -> {if(!workWood(level))finishInstruction(level,false);}
            case OBSERVE -> watchLesson(level,p);
            case WAIT -> {getNavigation().stop();}
            case OPEN,CLOSE -> {boolean ok=doorInteraction(level,instruction==PresenceTraining.Intent.OPEN);if(ok||!aimPending)finishInstruction(level,ok);}
            case PICKUP -> finishInstruction(level,pickupNearby(level)>0);
            case PLACE,BUILD -> {boolean ok=placePracticeBlock(level);if(ok||!aimPending)finishInstruction(level,ok);}
            case CRAFT -> {boolean ok=survival.craft(this,level,inventory,true);if(ok||!aimPending)finishInstruction(level,ok);}
            case DEPOSIT -> {boolean ok=survival.deposit(this,level,inventory);if(ok||!aimPending)finishInstruction(level,ok);}
            case SMELT -> {int result=survival.smelt(this,level,inventory);if(result!=0)finishInstruction(level,result>0);}
            case EAT -> {int result=survival.eat(this,level,inventory,true);if(result!=0)finishInstruction(level,result>0);}
            case DEFEND,SPAR -> {int result=survival.fight(this,level,inventory,p,instruction==PresenceTraining.Intent.SPAR,true);if(result!=0)finishInstruction(level,result>0);}
            default -> {instruction=PresenceTraining.Intent.FREE;return false;}
        }
        return true;
    }

    private final PresenceCuriosity curiosity=new PresenceCuriosity();
    private BlockPos woodTarget;
    private int breakTicks,woodRetry;
    private net.minecraft.world.level.block.state.BlockState breakingState;
    private int lastBreakContact=-100,lastRouteFailure=-1000;
    private BlockPos observedWood;
    private int observedWoodAge;
    void observeBlockBreak(ServerLevel level,ServerPlayer player,BlockPos pos,net.minecraft.world.level.block.state.BlockState state){
        if(exiting||!player.getUUID().equals(subject)||player.isCreative()||!perceives(player)||distanceToSqr(Vec3.atCenterOf(pos))>40*40)return;
        var hit=level.clip(new net.minecraft.world.level.ClipContext(getEyePosition(),Vec3.atCenterOf(pos),net.minecraft.world.level.ClipContext.Block.COLLIDER,net.minecraft.world.level.ClipContext.Fluid.NONE,this));
        if(hit.getType()!=net.minecraft.world.phys.HitResult.Type.MISS&&!hit.getBlockPos().equals(pos))return;
        if(instruction==PresenceTraining.Intent.OBSERVE){lessonFocus=pos.immutable();lessonFocusUntil=age+30;}
        var memory=PresenceMemory.get(level);
        memory.learnSkill(player.getMainHandItem(),PresenceMemory.miningAction(state));
        memory.learnSkill(player.getMainHandItem(),blockSkill(state));
        if(state.is(net.minecraft.tags.BlockTags.LOGS)){
            memory.learnActivity(level,subject,pos,"wood_break_seen");
            observedWood=pos.immutable();observedWoodAge=age;
        }
    }
    private boolean lit(ServerLevel level,BlockPos pos){
        if(!training)return true;
        if(!level.hasChunkAt(pos))return false;
        if(level.getMaxLocalRawBrightness(pos)>=4)return true;
        if(solo&&level.dimension().equals(Level.OVERWORLD)&&level.canSeeSky(pos)&&level.getBlockState(pos).getCollisionShape(level,pos).isEmpty())return true;
        for(var dir:net.minecraft.core.Direction.values()){
            var adjacent=pos.relative(dir);
            if(level.hasChunkAt(adjacent)&&(level.getMaxLocalRawBrightness(adjacent)>=4||solo&&level.dimension().equals(Level.OVERWORLD)&&level.canSeeSky(adjacent)&&level.getBlockState(adjacent).getCollisionShape(level,adjacent).isEmpty()))return true;
        }
        return false;
    }
    boolean perceptionLit(ServerLevel l,BlockPos q){return lit(l,q);}
    boolean perceptionNaturalWood(ServerLevel l,BlockPos q){return naturalWood(l,q);}
    boolean combatLit(ServerLevel l){return lit(l,BlockPos.containing(getEyePosition()));}
    boolean perceives(net.minecraft.world.entity.Entity target){
        if(!hasLineOfSight(target))return false;
        if(!training||!(level() instanceof ServerLevel level))return true;
        return lit(level,target.blockPosition())||lit(level,BlockPos.containing(target.getEyePosition()));
    }
    boolean visibleBlock(ServerLevel level,BlockPos pos){
        if(!lit(level,pos))return false;
        var hit=level.clip(new net.minecraft.world.level.ClipContext(getEyePosition(),Vec3.atCenterOf(pos),net.minecraft.world.level.ClipContext.Block.OUTLINE,net.minecraft.world.level.ClipContext.Fluid.NONE,this));
        return hit.getType()==net.minecraft.world.phys.HitResult.Type.MISS||hit.getBlockPos().equals(pos);
    }
    private boolean naturalWood(ServerLevel level,BlockPos pos){
        return PresenceMemory.get(level).woodOrigin().naturalLog(level,pos);
    }
    private static String blockSkill(net.minecraft.world.level.block.state.BlockState state){
        return "mined_"+net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock());
    }
    private boolean knownHarvestTool(ServerLevel level,net.minecraft.world.level.block.state.BlockState state,net.minecraft.world.item.ItemStack stack){
        return !stack.isEmpty()&&stack.isCorrectToolForDrops(state)&&stack.getDestroySpeed(state)>1&&(training||PresenceMemory.get(level).skill(stack,blockSkill(state))>0);
    }
    private boolean practiceTarget(ServerLevel level,BlockPos pos){
        // Do not remove blocks supporting the body, including ore beneath its feet.
        var box=getBoundingBox();
        if(pos.getY()<blockPosition().getY()&&pos.getX()+1>box.minX&&pos.getX()<box.maxX&&pos.getZ()+1>box.minZ&&pos.getZ()<box.maxZ)return false;
        var home=solo?PresenceMemory.get(level).home(level):null;
        if(!training&&home!=null&&Math.abs(pos.getY()-home.getY())<=3&&Math.abs(pos.getX()-home.getX())<=5&&Math.abs(pos.getZ()-home.getZ())<=5)return false;
        if(training){
            if(!canBreakResource(level,pos))return false;
            if(!brainMining())return naturalWood(level,pos);
            // Physical ability is broad; autonomous mining needs a resource
            // objective or an explicitly planned access step.
            if(autonomousMining)return pos.equals(stairDig)||wantedMineBlock(level,pos);
            return true;
        }
        if(!brainMining())return naturalWood(level,pos);
        if(!level.hasChunkAt(pos))return false;
        var state=level.getBlockState(pos);
        if(!state.is(net.minecraft.tags.BlockTags.MINEABLE_WITH_PICKAXE)||state.hasBlockEntity()||state.getDestroySpeed(level,pos)<=0)return false;
        if(!net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock()).getNamespace().equals("minecraft"))return false;
        if(autonomousMining&&orePriority(state)==0&&!state.is(net.minecraft.world.level.block.Blocks.STONE)&&!state.is(net.minecraft.world.level.block.Blocks.DEEPSLATE))return false;
        if(autonomousMining&&orePriority(state)==0&&carriedCount(x->x.is(net.minecraft.world.item.Items.COBBLESTONE)||x.is(net.minecraft.world.item.Items.COBBLED_DEEPSLATE))>=12)return false;
        if(knownHarvestTool(level,state,getMainHandItem()))return true;
        for(int i=0;i<inventory.getContainerSize();i++)if(knownHarvestTool(level,state,inventory.getItem(i)))return true;
        return false;
    }
    private boolean canBreakResource(ServerLevel level,BlockPos pos){
        if(!level.hasChunkAt(pos)||!level.getWorldBorder().isWithinBounds(pos))return false;
        var state=level.getBlockState(pos);
        if(training&&instruction==PresenceTraining.Intent.FREE&&(state.hasBlockEntity()||!state.getFluidState().isEmpty()
                ||state.getBlock() instanceof net.minecraft.world.level.block.FallingBlock))return false;
        if(state.isAir()||state.getDestroySpeed(level,pos)<0||!state.getFluidState().isEmpty()&&state.getCollisionShape(level,pos).isEmpty())return false;
        var box=getBoundingBox();
        if(pos.getY()<blockPosition().getY()&&pos.getX()+1>box.minX&&pos.getX()<box.maxX&&pos.getZ()+1>box.minZ&&pos.getZ()<box.maxZ)return false;
        var memory=PresenceMemory.get(level);
        if(training&&instruction==PresenceTraining.Intent.FREE&&(memory.woodOrigin().placed(level,pos)||state.is(net.minecraft.tags.BlockTags.PLANKS)))return false;
        var home=solo?memory.home(level):null;
        if(home!=null&&Math.abs(pos.getY()-home.getY())<=3&&Math.abs(pos.getX()-home.getX())<=2&&Math.abs(pos.getZ()-home.getZ())<=2)return false;
        if(farm.protects(level,pos)||houseProject.protects(level,pos)||protectsMineFloor(pos)||memory.spatial().protects(level,pos)||pos.equals(memory.workFurnace(level))||pos.equals(memory.workTable(level))||pos.equals(memory.storage(level)))return false;
        if(!state.requiresCorrectToolForDrops())return true;
        if(getMainHandItem().isCorrectToolForDrops(state))return true;
        for(int i=0;i<inventory.getContainerSize();i++)if(inventory.getItem(i).isCorrectToolForDrops(state))return true;
        return false;
    }
    private boolean stoneMaterial(net.minecraft.world.level.block.state.BlockState state){
        return state.is(net.minecraft.world.level.block.Blocks.STONE)||state.is(net.minecraft.world.level.block.Blocks.DEEPSLATE)||
            state.is(net.minecraft.world.level.block.Blocks.COBBLESTONE)||state.is(net.minecraft.world.level.block.Blocks.COBBLED_DEEPSLATE);
    }
    private int mineStock(){
        if(seekingCoal)return carriedCount(x->x.is(net.minecraft.world.item.Items.COAL));
        if(seekingDiamond)return carriedCount(x->x.is(net.minecraft.world.item.Items.DIAMOND));
        if(seekingIron)return carriedCount(x->x.is(net.minecraft.world.item.Items.RAW_IRON)||x.is(net.minecraft.world.item.Items.IRON_INGOT));
        if(seekingStone)return carriedCount(x->x.is(net.minecraft.world.item.Items.COBBLESTONE)||x.is(net.minecraft.world.item.Items.COBBLED_DEEPSLATE));
        return carriedCount(x->x.is(net.minecraft.world.item.Items.COAL)||x.is(net.minecraft.world.item.Items.RAW_IRON)||x.is(net.minecraft.world.item.Items.RAW_COPPER)||x.is(net.minecraft.world.item.Items.RAW_GOLD)||x.is(net.minecraft.world.item.Items.DIAMOND)||x.is(net.minecraft.world.item.Items.EMERALD)||x.is(net.minecraft.world.item.Items.REDSTONE)||x.is(net.minecraft.world.item.Items.LAPIS_LAZULI));
    }
    private boolean wantedMineBlock(ServerLevel level,BlockPos pos){
        var state=level.getBlockState(pos);
        // Do not punch random holes in the walking surface for ordinary stone.
        if(seekingCoal)return isCoal(state);
        if(seekingDiamond)return isDiamond(state);
        if(seekingIron)return isIron(state);
        return PresenceActionRules.mineCandidate(seekingStone,stoneMaterial(state),orePriority(state)>0,pos.getY()>=blockPosition().getY());
    }
    private boolean protectsMineFloor(BlockPos pos){
        for(var step:mineReturnTrail)if(step.below().equals(pos))return true;
        return stairFoot!=null&&stairFoot.below().equals(pos);
    }
    private void queueMineReturn(){
        if(mineReturnTrail.isEmpty())return;
        mineReturning=true;mineReturnProgress=position();mineReturnProgressAge=age;mineReturnRetry=age;mineExitFailures=0;mineExitWaypoint=null;mineExitRemaining=Double.POSITIVE_INFINITY;
    }
    private boolean alternateMineExit(ServerLevel l){
        var it=mineReturnTrail.descendingIterator();
        if(it.hasNext())it.next();
        int attempts=0;
        while(it.hasNext()&&attempts++<6){
            var old=it.next();
            if(!OtherPresenceEvents.validGround(l,old))continue;
            var path=getNavigation().createPath(old,0);
            if(path==null||!path.canReach()||!getNavigation().moveTo(path,.8))continue;
            while(!mineReturnTrail.isEmpty()&&!mineReturnTrail.peekLast().equals(old))mineReturnTrail.removeLast();
            mineReturnProgress=position();mineReturnProgressAge=age;mineReturnCooldown=0;
            OtherPresenceConfig.log("MINE alternate exit waypoint="+old);return true;
        }
        return false;
    }
    private boolean blockedMineExit(ServerLevel l){
        mineExitFailures++;
        if(mineExitFailures>=3&&onGround()&&l.canSeeSky(blockPosition())&&OtherPresenceEvents.validGround(l,blockPosition())){
            mineReturning=false;mineReturnTrail.clear();mineExitWaypoint=null;mineExitRemaining=Double.POSITIVE_INFINITY;mineReturnCooldown=0;resetMinePlan();getNavigation().stop();recovery.cancel(this,l);
            OtherPresenceConfig.log("MINE already outside; discard stale exit trail");return false;
        }
        getNavigation().stop();
        if(alternateMineExit(l)){mineExitWaypoint=null;return true;}
        // If the recorded entrance is no longer reachable, seek a visible, reachable surface exit.
        if(mineExitFailures>=2){
            var origin=blockPosition();int tried=0;
            for(int r=2;r<=12;r+=2)for(var direction:Direction.Plane.HORIZONTAL)for(int dy:new int[]{0,2,4,6,8}){
                var q=origin.relative(direction,r).above(dy);
                if(!l.hasChunkAt(q)||!l.canSeeSky(q)||!OtherPresenceEvents.validGround(l,q)||!caveSight(l,q))continue;
                if(++tried>8)break;
                var path=getNavigation().createPath(q,0);
                if(path!=null&&path.canReach()&&getNavigation().moveTo(path,.8)){
                    mineReturnTrail.clear();mineReturnTrail.add(q.immutable());mineExitWaypoint=null;mineReturnProgressAge=age;mineReturnCooldown=0;
                    OtherPresenceConfig.log("MINE visible alternate surface exit="+q);return true;
                }
            }
        }
        getNavigation().stop();lastRouteFailure=age;mineReturnCooldown=age+100;mineReturnProgressAge=age;
        recovery.requestProbe(this,age);
        return false;
    }
    private boolean returnFromMine(ServerLevel l){
        if(!mineReturning||age<mineReturnCooldown)return false;
        while(!mineReturnTrail.isEmpty()){
            var step=mineReturnTrail.peekLast();var point=Vec3.atBottomCenterOf(step);
            if(Math.abs(getY()-point.y)<.5&&distanceToSqr(point)<1.1){mineReturnTrail.removeLast();getNavigation().stop();mineReturnProgress=position();mineReturnProgressAge=age;continue;}
            planPhase="return_from_mine";
            double remaining=distanceToSqr(point);
            if(!step.equals(mineExitWaypoint)){mineExitWaypoint=step.immutable();mineExitRemaining=remaining;mineReturnProgressAge=age;}
            else if(remaining+.25<mineExitRemaining){mineExitRemaining=remaining;mineReturnProgress=position();mineReturnProgressAge=age;mineExitFailures=0;}
            if(age-mineReturnProgressAge>100){
                return blockedMineExit(l);
            }
            if(getNavigation().isDone()&&age>=mineReturnRetry){
                mineReturnRetry=age+12;
                if(!OtherPresenceEvents.validGround(l,step))return engineerToward(l,step)||blockedMineExit(l);
                var path=getNavigation().createPath(step,0);
                if(path==null||!path.canReach()||!getNavigation().moveTo(path,.8)){
                    if(engineerToward(l,step)||traversal.start(this,traversal.evaluate(this,l,step,age),age))return true;
                    return blockedMineExit(l);
                }
            }
            return true;
        }
        mineReturning=false;mineReturnProgress=null;mineReturnCooldown=0;
        resetMinePlan();getNavigation().stop();
        OtherPresenceConfig.log("MINE return trail completed");
        return false;
    }
    private void rememberMine(ServerLevel l,BlockPos end){
        if(activeSite==null)return;
        var memory=PresenceMemory.get(l);
        memory.spatial().remember(l,activeSite,end,stairHeading,stairDepth,mineReturnTrail,mineEntrance==null);memory.setDirty();
    }
    // Reuse the actual remembered route before considering a new excavation.
    private boolean resumeMine(ServerLevel l){
        var memory=PresenceMemory.get(l);
        if(!siteChecked){
            siteChecked=true;
            for(var site:memory.spatial().candidates(l,blockPosition(),seekingIron).stream().limit(6).toList()){
                if(oreTrip()&&!PresenceMiningRecovery.reuse(site.iron(),site.failures(),site.cave(),site.depth()))continue;
                if(!OtherPresenceEvents.validGround(l,site.entry())){memory.spatial().failed(l,site.entry());memory.setDirty();continue;}
                var route=getNavigation().createPath(site.entry(),0);
                if(distanceToSqr(Vec3.atBottomCenterOf(site.entry()))>1.1&&(route==null||!route.canReach())){memory.spatial().failed(l,site.entry());memory.setDirty();continue;}
                resumeSite=site;resumeIndex=0;resumeRetry=age;resumeSince=age;resumeProgress=position();
                OtherPresenceConfig.log("MINE reuse "+site.entry()+" depth="+site.depth());break;
            }
        }
        if(resumeSite==null)return false;
        var trail=resumeSite.trail();
        if(resumeIndex>=trail.size()){
            activeSite=resumeSite.entry();mineEntrance=resumeSite.cave()?null:activeSite;
            stairHeading=resumeSite.heading().isEmpty()?null:net.minecraft.core.Direction.byName(resumeSite.heading());
            stairDepth=resumeSite.depth();resumeSite=null;woodProbeAt=age;getNavigation().stop();return false;
        }
        var next=trail.get(resumeIndex);var point=Vec3.atBottomCenterOf(next);
        planPhase="resume_known_mine";
        if(distanceToSqr(point)<1.1&&Math.abs(getY()-point.y)<.5){
            if(mineReturnTrail.isEmpty()||!mineReturnTrail.peekLast().equals(next))mineReturnTrail.addLast(next);
            activeSite=resumeSite.entry();resumeIndex++;resumeSince=age;resumeProgress=position();getNavigation().stop();return true;
        }
        if(position().distanceToSqr(resumeProgress)>.16){resumeSince=age;resumeProgress=position();}
        if(age-resumeSince<=100&&!OtherPresenceEvents.validGround(l,next)&&engineerToward(l,next))return true;
        if(age-resumeSince>100||!OtherPresenceEvents.validGround(l,next)||(!lit(l,next)&&torchSupply()<2)){
            memory.spatial().failed(l,resumeSite.entry());memory.setDirty();activeSite=null;resumeSite=null;
            lastResult="remembered_mine_blocked";endPlayerGoal(l,false);return true;
        }
        if(age>=resumeRetry&&getNavigation().isDone()){
            resumeRetry=age+15;var route=getNavigation().createPath(next,0);
            if(route==null||!route.canReach()||!getNavigation().moveTo(route,.8)){
                if(engineerToward(l,next))return true;
                memory.spatial().failed(l,resumeSite.entry());memory.setDirty();activeSite=null;resumeSite=null;
                lastResult="remembered_mine_unreachable";endPlayerGoal(l,false);
            }
        }
        return true;
    }
    private void resetMinePlan(){
        expedition.reset();rejectedStairSteps.clear();
        mineEntrance=null;stairFoot=null;stairDig=null;stairHeading=null;stairDepth=0;stairStarted=0;stairRouteAt=0;
        resumeSite=null;activeSite=null;siteChecked=false;
    }
    private boolean stairAir(ServerLevel level,BlockPos pos){
        return level.hasChunkAt(pos)&&level.getFluidState(pos).isEmpty()&&level.getBlockState(pos).getCollisionShape(level,pos).isEmpty();
    }
    private boolean feasibleStair(ServerLevel level,BlockPos foot){
        if(!level.hasChunkAt(foot.below())||!level.getBlockState(foot.below()).isSolidRender(level,foot.below())||!level.getFluidState(foot.below()).isEmpty())return false;
        for(int y=0;y<3;y++){
            var q=foot.above(y);
            if(!level.hasChunkAt(q)||!level.getFluidState(q).isEmpty()||(!stairAir(level,q)&&!PresenceEngineering.removable(this,level,q)))return false;
        }
        return true;
    }
    private net.minecraft.core.Direction stairCandidate(ServerLevel level){
        if((!seekingStone&&!oreTrip())||mineReturning||stairDepth>=(oreTrip()?40:PresenceActionRules.MAX_STAIR_STEPS)||!onGround())return null;
        if(oreTrip()&&torchSupply()<2)return null;
        var origin=blockPosition();
        abandonedMineSites.entrySet().removeIf(x->x.getValue()<=age);
        if(mineEntrance==null){
            for(var q:abandonedMineSites.keySet())if(q.distSqr(origin)<64)return null;
            if(PresenceMemory.get(level).spatial().nearKnown(level,origin))return null;
        }
        var directions=new java.util.ArrayList<Direction>();
        if(stairHeading!=null)directions.add(stairHeading);
        for(var d:Direction.Plane.HORIZONTAL)if(d!=stairHeading)directions.add(d);
        for(var d:directions){
            var foot=origin.relative(d).below();
            if(rejectedStairSteps.contains(foot)||mineReturnTrail.contains(foot)||!feasibleStair(level,foot))continue;
            // At least the first obstructing block must be actually visible.
            boolean seen=false;
            for(int y=2;y>=0;y--){var q=foot.above(y);if(!stairAir(level,q)){seen=visibleBlock(level,q);break;}}
            if(!seen&& !OtherPresenceEvents.validGround(level,foot))continue;
            return d;
        }
        return null;
    }
    private boolean beginStair(ServerLevel level){
        var direction=stairCandidate(level);
        if(direction==null)return false;
        var origin=blockPosition();
        if(mineEntrance==null){mineEntrance=origin.immutable();if(mineReturnTrail.isEmpty())mineReturnTrail.addLast(mineEntrance);}
        stairHeading=direction;stairFoot=origin.relative(direction).below();stairStarted=age;stairRouteAt=age;
        activeSite=mineEntrance;rememberMine(level,origin);
        OtherPresenceConfig.log("MINE staircase entrance="+mineEntrance+" step="+stairFoot+" depth="+stairDepth);
        return true;
    }

    private java.util.List<Route> alternatives(ServerLevel level,java.util.List<Route> options,
                                               int sites,int productive,long anchor){
        if(options.size()<2){expedition.changedOptions();return options;}
        int fuel=carriedCount(x->x.is(net.minecraft.world.item.Items.COAL)||x.is(net.minecraft.world.item.Items.CHARCOAL));
        return expedition.consider(level.dimension().location().toString(),anchor,cognition,
            survival.strategicStock(this,inventory),fuel,(int)getHealth(),survival.hunger(),
            level.canSeeSky(blockPosition()),visionDark,sites,productive,temperament.disposition(),
            PresenceMemory.get(level).experience(),options,age);
    }

    // Six interleaved sight sectors, whether the optional planner is present or absent.
    // A visible, accessible ore vein takes precedence over all route proposals.
    private boolean surveyEntrance(ServerLevel level){
        if(!expedition.surveyDue(age))return true;
        planPhase="survey_entrance";
        if((seekingDiamond?observedDiamond(level):observedIron(level))&&workWood(level))return true;
        if(noticedCave!=null&&(age>=noticedCaveUntil||!level.hasChunkAt(noticedCave)
                ||!OtherPresenceEvents.validGround(level,noticedCave)))noticedCave=null;
        nextCaveSearch=age;
        var entrance=findCaveEntrance(level);
        if(entrance!=null&&(noticedCave==null||blockPosition().distSqr(entrance.pos())<blockPosition().distSqr(noticedCave))){
            expedition.changedOptions();
            noticedCave=entrance.pos();noticedCaveUntil=age+600;
        }
        var sites=PresenceMemory.get(level).spatial().candidates(level,blockPosition(),true).stream()
            .filter(site->PresenceMiningRecovery.reuse(site.iron(),site.failures(),site.cave(),site.depth())).limit(6).toList();
        int productive=(int)sites.stream().filter(site->site.iron()>0).count();
        var routes=PresenceExpedition.entrances(noticedCave!=null,!sites.isEmpty(),productive>0,stairCandidate(level)!=null);
        var order=productive==0?routes:alternatives(level,routes,sites.size(),productive,blockPosition().asLong());
        if(routes.isEmpty()&&!expedition.surveyed(age))return true;
        if(!routes.isEmpty()&&noticedCave==null&&productive==0&&!expedition.surveyed(age))return true;
        for(var route:order){
            boolean started=switch(route){
                case CAVE -> approachCave(level);
                case TRAIL -> resumeMine(level);
                case STAIR -> beginStair(level);
                default -> false;
            };
            if(started)return true;
            expedition.refused(route);
        }
        siteChecked=true;
        return false;
    }

    private boolean preferReturn(ServerLevel level){
        if(!oreTrip()||activeSite==null||mineEntrance!=null)return false;
        boolean partial=mineStock()>mineStartStock;
        // A healthy empty expedition should use its remaining light and frontier budget.
        if(!partial&&torchSupply()>=4&&survival.hunger()>8&&getHealth()>=getMaxHealth()*.55f)return false;
        if(!PresenceExpedition.reviewFrontier(caveLegs,partial,torchSupply(),mineReturnTrail.size()))return false;
        var order=alternatives(level,java.util.List.of(Route.FRONTIER,Route.RETURN),1,partial?1:0,activeSite.asLong());
        return order.getFirst()==Route.RETURN;
    }

    // A descending step clears headroom first, then the next tread.
    // Its supporting floor is never broken. Walk onto it before extending.
    private boolean retryStair(ServerLevel level){
        if(stairFoot!=null)rejectedStairSteps.add(stairFoot.immutable());
        OtherPresenceConfig.log("MINE stair recovery reason="+lastResult+" at="+blockPosition()+" rejected="+stairFoot);
        cancelWood(level);woodPath=null;stairDig=null;stairFoot=null;getNavigation().stop();
        if(rejectedStairSteps.size()>=16||!onGround())return false;
        return beginStair(level);
    }
    private int stairFailure(String reason){lastResult=reason;return -1;}
    private int tickStair(ServerLevel level){
        if(stairFoot==null)return -1;
        if(age-stairStarted>360)return stairFailure("stair_step_timeout");
        if(!level.getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_MOBGRIEFING))return stairFailure("stair_permission");
        if(!feasibleStair(level,stairFoot))return stairFailure("stair_support_or_obstruction");
        if(stairDig!=null&&woodTarget!=null){
            if(!workWood(level))return -1;
            if(woodTarget==null){stairDig=null;woodProbeAt=age;planPhase="mine_stair"; }
            return 0;
        }
        stairDig=null;
        for(int y=2;y>=0;y--){
            var q=stairFoot.above(y);
            if(stairAir(level,q))continue;
            if(!visibleBlock(level,q)||!canBreakResource(level,q)||getEyePosition().distanceToSqr(Vec3.atCenterOf(q))>16)return stairFailure("stair_block_not_accessible");
            stairDig=q.immutable();woodTarget=stairDig;woodPath=null;breakTicks=0;breakingState=null;
            progressOrigin=position();progressAge=age;planDeadline=age+360;nextRoute=age;
            return 0;
        }
        if(!lit(level,stairFoot)&&torchSupply()<2)return stairFailure("stair_insufficient_light");
        if(!OtherPresenceEvents.validGround(level,stairFoot))return stairFailure("stair_tread_invalid");
        var destination=Vec3.atBottomCenterOf(stairFoot);
        planPhase="mine_stair_step";
        if(Math.abs(getY()-destination.y)<.45&&distanceToSqr(destination)<.8){
            mineReturnTrail.addLast(stairFoot.immutable());rememberDrop(stairFoot);stairDepth++;rememberMine(level,stairFoot);stairFoot=null;stairDig=null;woodProbeAt=age;getNavigation().stop();
            return 1;
        }
        if(age>=stairRouteAt&&getNavigation().isDone()){
            stairRouteAt=age+12;
            var path=getNavigation().createPath(stairFoot,0);
            if(path==null||!path.canReach()||!getNavigation().moveTo(path,.8)){
                if(traversal.start(this,traversal.evaluate(this,level,stairFoot,age),age))return 0;
                return stairFailure("stair_tread_path_unavailable");
            }
        }
        return 0;
    }
    private int resourcePriority(net.minecraft.world.level.block.state.BlockState state){
        int ore=orePriority(state);
        if(ore>0)return ore;
        var blocks=net.minecraft.world.level.block.Blocks.STONE;
        if(state.is(blocks)||state.is(net.minecraft.world.level.block.Blocks.DEEPSLATE)||state.is(net.minecraft.world.level.block.Blocks.COBBLESTONE))return 35;
        if(state.is(net.minecraft.tags.BlockTags.MINEABLE_WITH_SHOVEL))return 8;
        if(state.is(net.minecraft.tags.BlockTags.LOGS))return 6;
        return 1;
    }
    private int orePriority(net.minecraft.world.level.block.state.BlockState state){
        var id=net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock());
        if(!id.getNamespace().equals("minecraft"))return 0;
        String name=id.getPath();
        if(name.startsWith("deepslate_"))name=name.substring(10);
        return switch(name){
            case "diamond_ore" -> 120;
            case "iron_ore" -> carriedCount(x->x.is(net.minecraft.world.item.Items.RAW_IRON)||x.is(net.minecraft.world.item.Items.IRON_INGOT))<12?105:55;
            case "coal_ore" -> carriedCount(x->x.is(net.minecraft.world.item.Items.COAL)||x.is(net.minecraft.world.item.Items.CHARCOAL))<12?95:40;
            case "gold_ore","emerald_ore" -> 75;
            case "redstone_ore","lapis_ore","copper_ore" -> 45;
            default -> 0;
        };
    }
    private void cancelWood(ServerLevel level){
        if(brushTarget!=null)level.destroyBlockProgress(getId(),brushTarget,-1);
        brushTarget=null;brushTicks=0;brushCleared=0;
        if(woodTarget!=null)level.destroyBlockProgress(getId(),woodTarget,-1);
        woodTarget=null;breakTicks=0;breakingState=null;
    }
    private boolean removableBrush(ServerLevel level,BlockPos pos,BlockPos target){
        if(!training||!level.hasChunkAt(pos)||pos.distSqr(target)>9)return false;
        return PresenceEngineering.removable(this,level,pos);
    }
    private net.minecraft.world.phys.BlockHitResult resourceRay(ServerLevel level,Vec3 eye,BlockPos target){
        return level.clip(new net.minecraft.world.level.ClipContext(eye,Vec3.atCenterOf(target),net.minecraft.world.level.ClipContext.Block.OUTLINE,net.minecraft.world.level.ClipContext.Fluid.NONE,this));
    }
    private boolean accessibleResource(ServerLevel level,Vec3 eye,BlockPos target){
        if(!lit(level,target))return false;
        var hit=resourceRay(level,eye,target);
        return hit.getType()==net.minecraft.world.phys.HitResult.Type.MISS||hit.getBlockPos().equals(target)||removableBrush(level,hit.getBlockPos(),target);
    }
    private boolean clearResourceBrush(ServerLevel level,BlockPos target){
        var hit=resourceRay(level,getEyePosition(),target);
        if(hit.getType()==net.minecraft.world.phys.HitResult.Type.MISS||hit.getBlockPos().equals(target))return false;
        return clearBrushAt(level,hit.getBlockPos(),target);
    }
    private boolean clearBrushAt(ServerLevel level,BlockPos pos,BlockPos target){
        if(!level.getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_MOBGRIEFING)||!lit(level,pos)||!removableBrush(level,pos,target)||brushCleared>=5||getEyePosition().distanceToSqr(Vec3.atCenterOf(pos))>16)return false;
        if(!pos.equals(brushTarget)){if(brushTarget!=null)level.destroyBlockProgress(getId(),brushTarget,-1);brushTarget=pos.immutable();brushTicks=0;}
        getNavigation().stop();planPhase="clear_obstruction";lastBreakContact=age;
        if(!aimBlock(level,pos)){if(brushTicks>0){level.destroyBlockProgress(getId(),pos,-1);brushTicks=0;}return aimPending;}
        var state=level.getBlockState(pos);
        if(brushTicks==0)equipWoodTool(level,state);
        if(state.requiresCorrectToolForDrops()&&!getMainHandItem().isCorrectToolForDrops(state))return false;
        if(brushTicks%6==0)swingBlock();
        int needed=PresenceActionRules.breakTicks(state.getDestroySpeed(level,pos),getMainHandItem().getDestroySpeed(state),!state.requiresCorrectToolForDrops()||getMainHandItem().isCorrectToolForDrops(state),onGround(),isEyeInFluid(net.minecraft.tags.FluidTags.WATER));
        if(needed>1200)return false;
        level.destroyBlockProgress(getId(),pos,Math.min(9,brushTicks*10/needed));
        if(++brushTicks>=needed){
            level.destroyBlockProgress(getId(),pos,-1);
            var tool=getMainHandItem();var be=level.getBlockEntity(pos);
            if(level.destroyBlock(pos,false,this)){PresenceMemory.get(level).removedWood(level,pos);net.minecraft.world.level.block.Block.dropResources(state,level,pos,be,this,tool);if(tool.getDestroySpeed(state)>1)tool.hurtAndBreak(1,this,net.minecraft.world.entity.EquipmentSlot.MAINHAND);brushCleared++;PresenceMemory.get(level).learnActivity(level,subject,pos,"cleared_obstruction");}
            brushTarget=null;brushTicks=0;
        }
        return true;
    }
    private Path woodPath;
    String houseWood(ServerLevel level){return houseProject.wantedWood(level);}
    boolean needsHousePlanks(ServerLevel level){return houseProject.needsPlanks(this,level);}
    private boolean hasHouseTimber(ServerLevel level){String family=houseWood(level);return carriedCount(x->PresenceBuildingPalette.matches(x,family,true))>0;}
    private boolean chooseWood(ServerLevel level){
        if(age<woodProbeAt)return false;
        woodProbeAt=age+40;failedWood.entrySet().removeIf(e->e.getValue()<=age);
        if(!level.getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_MOBGRIEFING)){lastResult="mobgriefing_disabled";return false;}
        BlockPos origin=blockPosition();
        var candidates=new java.util.ArrayList<BlockPos>();
        int radius=training&&solo?12:training&&!brainMining()?16:10;
        int below=training&&solo?6:2,above=training&&solo?8:4;
        for(BlockPos q:BlockPos.betweenClosed(origin.offset(-radius,-below,-radius),origin.offset(radius,above,radius))){
            if(!level.hasChunkAt(q)||failedWood.containsKey(q))continue;
            if(!brainMining()&&!level.getBlockState(q).is(net.minecraft.tags.BlockTags.LOGS))continue;
            if(autonomousMining&&!wantedMineBlock(level,q))continue;
            if(!lit(level,q)||((!training||solo||brainMining())&&!visibleBlock(level,q))||!practiceTarget(level,q))continue;
            candidates.add(q.immutable());
        }
        String preferred=training&&!brainMining()?houseWood(level):"";
        candidates.sort(java.util.Comparator.comparingDouble(q->distanceToSqr(Vec3.atCenterOf(q))-(preferred.isEmpty()||!preferred.equals(PresenceBuildingPalette.family(level.getBlockState(q)))?0:180)-(brainMining()?(training?resourcePriority(level.getBlockState(q)):orePriority(level.getBlockState(q)))*2.0:0)+(observedWood!=null&&age-observedWoodAge<1200?Vec3.atCenterOf(q).distanceToSqr(Vec3.atCenterOf(observedWood))*.08:0)));
        int checked=0,paths=0;
        for(BlockPos q:candidates){
            if(++checked>(training?16:6))break;
            Path path=null;
            if((training?getEyePosition().distanceToSqr(Vec3.atCenterOf(q))>16:distanceToSqr(Vec3.atCenterOf(q))>6.25)||!accessibleResource(level,getEyePosition(),q)){
                for(var dir:net.minecraft.core.Direction.Plane.HORIZONTAL){
                    for(int dy:new int[]{0,-1,1}){
                        BlockPos stand=q.relative(dir).above(dy);
                        if(!OtherPresenceEvents.validGround(level,stand))continue;
                        if(training){
                            var eye=Vec3.atBottomCenterOf(stand).add(0,getEyeHeight(),0);
                            if(eye.distanceToSqr(Vec3.atCenterOf(q))>16)continue;
                            if(!accessibleResource(level,eye,q))continue;
                        }
                        if(solo&&paths++>=12)break;
                        Path candidate=getNavigation().createPath(stand,0);
                        if(candidate!=null&&candidate.canReach()){path=candidate;break;}
                    }
                    if(path!=null)break;
                }
                if(path==null&&!engineerToward(level,q)){failedWood.put(q,age+600);continue;}
            }
            woodTarget=q;woodPath=path;breakTicks=0;planDeadline=age+(training?1400:400);
            progressOrigin=position();progressAge=age;nextRoute=age;planPhase="approach";
            OtherPresenceConfig.log("PLAN wood selected="+q+" candidates="+candidates.size());
            return true;
        }
        lastResult=brainMining()?(candidates.isEmpty()?"no_visible_mine_resource":"no_reachable_mine_resource"):(candidates.isEmpty()?"no_visible_wood":"no_reachable_wood");
        OtherPresenceConfig.log("PLAN rejected wood reason="+lastResult+" candidates="+candidates.size());
        return false;
    }
    private boolean failWood(ServerLevel level,String reason){
        if(woodTarget!=null)failedWood.put(woodTarget.immutable(),age+600);
        if(reason.equals("navigation_stalled")||reason.equals("route_unavailable"))lastRouteFailure=age;
        lastResult=reason;planPhase="failed";
        OtherPresenceConfig.log("RESULT wood failed reason="+reason+" target="+woodTarget);
        cancelWood(level);woodPath=null;getNavigation().stop();woodRetry=age+200;
        return false;
    }
    private boolean workWood(ServerLevel level){
        if(woodTarget==null&&!chooseWood(level))return false;
        if(engineering.active()||traversal.active())return true;
        if(!level.hasChunkAt(woodTarget)||!practiceTarget(level,woodTarget)||!lit(level,woodTarget))return failWood(level,"target_changed_or_dark");
        if(!level.getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_MOBGRIEFING))return failWood(level,"mobgriefing_disabled");
        if(age>=planDeadline)return failWood(level,"plan_timeout");
        Vec3 at=Vec3.atCenterOf(woodTarget);
        if(training&&getEyePosition().distanceToSqr(at)<=16&&!visibleBlock(level,woodTarget)&&clearResourceBrush(level,woodTarget))return true;
        if((training?getEyePosition().distanceToSqr(at)>16:distanceToSqr(at)>6.25)||!visibleBlock(level,woodTarget)){
            planPhase="approach";
            if(breakTicks>0){level.destroyBlockProgress(getId(),woodTarget,-1);breakTicks=0;breakingState=null;}
            if(position().distanceToSqr(progressOrigin)>.16){progressOrigin=position();progressAge=age;}
            if(age-progressAge>65){
                if(engineerToward(level,woodTarget))return true;
                return failWood(level,"navigation_stalled");
            }
            if(age>=nextRoute&&getNavigation().isDone()){
                nextRoute=age+20;
                if(woodPath==null){for(var dir:net.minecraft.core.Direction.Plane.HORIZONTAL){var stand=woodTarget.relative(dir);if(!OtherPresenceEvents.validGround(level,stand))continue;var path=getNavigation().createPath(stand,0);if(path!=null&&path.canReach()){woodPath=path;break;}}}
                if(woodPath==null||!getNavigation().moveTo(woodPath,.9)){
                    if(engineerToward(level,woodTarget))return true;
                    return failWood(level,"route_unavailable");
                }
                woodPath=null;
            }
            return true;
        }
        var currentState=level.getBlockState(woodTarget);
        if(breakingState!=currentState){breakTicks=0;breakingState=currentState;level.destroyBlockProgress(getId(),woodTarget,-1);}
        if(breakTicks==0){equipWoodTool(level,currentState);OtherPresenceConfig.log("BODY breaking wood="+woodTarget);}
        planPhase="breaking";getNavigation().stop();lastBreakContact=age;
        if(!aimBlock(level,woodTarget)){if(breakTicks>0){level.destroyBlockProgress(getId(),woodTarget,-1);breakTicks=0;}if(aimPending)return true;return failWood(level,"crosshair_occluded");}
        if(training&&currentState.requiresCorrectToolForDrops()&&!getMainHandItem().isCorrectToolForDrops(currentState))
            return failWood(level,"harvest_tool_unavailable");
        if(breakTicks%6==0)swingBlock();
        int requiredTicks=PresenceActionRules.breakTicks(currentState.getDestroySpeed(level,woodTarget),getMainHandItem().getDestroySpeed(currentState),!currentState.requiresCorrectToolForDrops()||getMainHandItem().isCorrectToolForDrops(currentState),onGround(),isEyeInFluid(net.minecraft.tags.FluidTags.WATER));
        if(requiredTicks>(training?1200:300))return failWood(level,"too_hard");
        level.destroyBlockProgress(getId(),woodTarget,Math.min(9,breakTicks*10/requiredTicks));
        if(++breakTicks>=requiredTicks){
            boolean mining=brainMining();
            BlockPos broken=woodTarget;cancelWood(level);woodPath=null;
            var state=level.getBlockState(broken);
            var tool=getMainHandItem();
            var blockEntity=level.getBlockEntity(broken);
            boolean harvest=!state.requiresCorrectToolForDrops()||tool.isCorrectToolForDrops(state);
            boolean success=level.destroyBlock(broken,false,this);
            if(success){
                PresenceMemory.get(level).removedWood(level,broken);
                if(harvest)net.minecraft.world.level.block.Block.dropResources(state,level,broken,blockEntity,this,tool);
                if(training&&harvest&&stairDig==null)rememberDrop(broken);
                PresenceMemory.get(level).learnSkill(tool,PresenceMemory.miningAction(state));
                PresenceMemory.get(level).learnSkill(tool,blockSkill(state));
                if(mining&&activeSite!=null&&(stoneMaterial(state)||state.is(net.minecraft.world.level.block.Blocks.IRON_ORE)||state.is(net.minecraft.world.level.block.Blocks.DEEPSLATE_IRON_ORE))){var mem=PresenceMemory.get(level);mem.spatial().yield(level,activeSite,!stoneMaterial(state));mem.setDirty();}
                if(mining&&orePriority(state)>0)PresenceMemory.get(level).learnActivity(level,subject,broken,"ore_mined_"+net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath());
                if(tool.getDestroySpeed(state)>1)tool.hurtAndBreak(1,this,net.minecraft.world.entity.EquipmentSlot.MAINHAND);
                PresenceMemory.get(level).learnActivity(level,subject,broken,mining?"mining_practiced":"wood_break_practiced");
            }
            lastResult=success?(mining?"mining_completed":"wood_completed"):"break_rejected";planPhase="complete";
            OtherPresenceConfig.log("RESULT wood success="+success+" target="+broken);
            if(training&&(instruction==PresenceTraining.Intent.WOOD||instruction==PresenceTraining.Intent.MINE))finishInstruction(level,success);
            else {curiosity.result(success);curiosity.action=PresenceCuriosity.Action.WATCH;}
            woodRetry=age+160;curiosity.nextDecision=age+40;return true;
        }
        return true;
    }
    private boolean nearbyUsefulWood(ServerLevel l){
        var origin=blockPosition();
        for(var q:BlockPos.betweenClosed(origin.offset(-12,-6,-12),origin.offset(12,8,12))){
            if(!l.hasChunkAt(q)||!l.getBlockState(q).is(net.minecraft.tags.BlockTags.LOGS)||failedWood.getOrDefault(q,0)>age)continue;
            if(visibleBlock(l,q)&&naturalWood(l,q)&&canBreakResource(l,q))return true;
        }
        return false;
    }
    private int torchSupply(){
        return carriedCount(x->x.is(net.minecraft.world.item.Items.TORCH))+(getOffhandItem().is(net.minecraft.world.item.Items.TORCH)?getOffhandItem().getCount():0);
    }
    private boolean ironExpedition(){
        if(!solo||!training)return false;
        var stock=survival.strategicStock(this,inventory);
        return stock.pick()>=2&&PresenceStrategy.missingIron(PresenceStrategy.objective(stock),stock)>0;
    }
    private record CaveRoute(BlockPos pos,Path path){}
    private boolean caveSight(ServerLevel l,BlockPos q){
        // Recognize an opening by a clear ray through air, even if its interior
        // is dark. Ore selection continues to use normal illuminated visibility.
        var eye=getEyePosition();
        for(double height:new double[]{1.15,1.65}){
            var point=Vec3.atBottomCenterOf(q).add(0,height,0);
            var hit=l.clip(new net.minecraft.world.level.ClipContext(eye,point,net.minecraft.world.level.ClipContext.Block.COLLIDER,net.minecraft.world.level.ClipContext.Fluid.NONE,this));
            if(hit.getType()==net.minecraft.world.phys.HitResult.Type.MISS)return true;
        }
        return false;
    }
    private int caveShape(ServerLevel l,BlockPos q){
        if(!l.hasChunkAt(q)||!OtherPresenceEvents.validGround(l,q)||!l.getFluidState(q).isEmpty()||!l.getFluidState(q.above()).isEmpty()||!l.getFluidState(q.below()).isEmpty())return 0;
        boolean covered=!l.canSeeSky(q.above());
        int rock=0,open=0;
        var floor=q.below();
        if(stoneMaterial(l.getBlockState(floor))||l.getBlockState(floor).is(net.minecraft.tags.BlockTags.BASE_STONE_OVERWORLD))rock+=2;
        for(var dir:net.minecraft.core.Direction.Plane.HORIZONTAL){
            var side=q.relative(dir);
            if(!l.hasChunkAt(side))continue;
            var state=l.getBlockState(side);
            if(stoneMaterial(state)||state.is(net.minecraft.tags.BlockTags.BASE_STONE_OVERWORLD))rock+=2;
            if(l.getBlockState(side).getCollisionShape(l,side).isEmpty()&&l.getBlockState(side.above()).getCollisionShape(l,side.above()).isEmpty())open++;
        }
        for(int y=2;y<=6;y++){
            var roof=q.above(y);
            if(l.hasChunkAt(roof)&&(stoneMaterial(l.getBlockState(roof))||l.getBlockState(roof).is(net.minecraft.tags.BlockTags.BASE_STONE_OVERWORLD))){rock+=3;break;}
        }
        // Large caves often have no roof within six blocks; entrances can see sky.
        if(open==0||rock<2)return 0;
        if(!covered&&q.getY()>=blockPosition().getY()-2&&rock<4)return 0;
        return rock+(covered?4:0)+open;
    }
    private CaveRoute findCaveEntrance(ServerLevel l){return findCaveEntrance(l,false);}
    private CaveRoute findCaveEntrance(ServerLevel l,boolean deeper){
        if(age<nextCaveSearch)return null;
        nextCaveSearch=age+(deeper?25:60);
        recentCaves.entrySet().removeIf(x->x.getValue()<=age);
        caveFrontiers.entrySet().removeIf(x->x.getValue()<=age);
        var origin=blockPosition();
        var candidates=new java.util.ArrayList<BlockPos>();
        var scores=new java.util.HashMap<BlockPos,Double>();
        int torches=torchSupply();
        boolean iron=oreTrip()||ironExpedition();
        // Interleave the rings across scans. Each pass visits at most 420 ground samples.
        int slice=Math.floorMod(caveSlice++,6),column=0;
        for(int r=2;r<=(deeper?12:18);r+=2)for(int dx=-r;dx<=r;dx+=2)for(int dz=-r;dz<=r;dz+=2){
            if(Math.max(Math.abs(dx),Math.abs(dz))!=r||column++%6!=slice)continue;
            for(int dy:new int[]{-1,-2,-4,-6,0,1,2}){
                var q=origin.offset(dx,dy,dz);
                int shape=caveShape(l,q);
                if(shape==0||(!lit(l,q)&&torches<2)||!caveSight(l,q))continue;
                boolean recent=false;
                if(deeper){
                    for(var old:mineReturnTrail)if(old.distSqr(q)<9){recent=true;break;}
                    if(!recent)for(var old:caveFrontiers.keySet())if(old.distSqr(q)<9){recent=true;break;}
                }else for(var old:recentCaves.keySet())if(old.distSqr(q)<25){recent=true;break;}
                if(recent)continue;
                double score=shape*6-Math.sqrt(origin.distSqr(q))*1.5+Math.max(0,-dy)*3;
                if(iron&&l.dimension().equals(net.minecraft.world.level.Level.OVERWORLD))score+=seekingDiamond?Math.max(0,60-Math.abs(q.getY()+54))*.6:PresenceStrategy.ironAltitudeScore(q.getY())*2;
                if(deeper&&l.canSeeSky(q.above()))score-=25;
                candidates.add(q.immutable());scores.put(q.immutable(),score);
            }
        }
        candidates.sort(java.util.Comparator.comparingDouble(q->-scores.get(q)));
        int attempts=0;
        for(var q:candidates){
            if(++attempts>5)break;
            var path=getNavigation().createPath(q,0);
            if(path!=null&&path.canReach()&&path.getNodeCount()>1)return new CaveRoute(q,path);
            if(traversal.evaluate(this,l,q,age)!=null)return new CaveRoute(q,null);
        }
        return null;
    }
    private void recordCaveStep(ServerLevel l,boolean force){
        if(mineReturnTrail.isEmpty())return;
        var q=blockPosition();
        if(!OtherPresenceEvents.validGround(l,q))return;
        var previous=mineReturnTrail.peekLast();
        if(previous.equals(q)||(!force&&previous.distSqr(q)<4))return;
        if(mineReturnTrail.size()>=46)return;
        mineReturnTrail.addLast(q.immutable());
        if(activeSite!=null)rememberMine(l,q);
    }
    private boolean approachCave(ServerLevel l){return approachCave(l,false);}
    private boolean approachCave(ServerLevel l,boolean deeper){
        if(caveTarget==null){
            CaveRoute candidate=null;
            if(!deeper&&noticedCave!=null&&age<noticedCaveUntil){
                var q=noticedCave;
                if(l.hasChunkAt(q)&&OtherPresenceEvents.validGround(l,q)&&(lit(l,q)||torchSupply()>=2)){
                    var path=getNavigation().createPath(q,0);
                    if(path!=null&&path.canReach())candidate=new CaveRoute(q,path);
                    else if(traversal.evaluate(this,l,q,age)!=null)candidate=new CaveRoute(q,null);
                }
                noticedCave=null;
            }
            if(candidate==null)candidate=findCaveEntrance(l,deeper);
            if(candidate==null)return false;
            if(candidate.path()==null){
                if(!engineerToward(l,candidate.pos())&&!traversal.start(this,traversal.evaluate(this,l,candidate.pos(),age),age))return false;
            }
            else if(!getNavigation().moveTo(candidate.path(),.75))return false;
            caveTarget=candidate.pos();caveProgress=position();caveProgressAge=age;caveRouteAt=age+15;
            caveRemaining=distanceToSqr(Vec3.atBottomCenterOf(caveTarget));
            if(mineReturnTrail.isEmpty())mineReturnTrail.addLast(blockPosition().immutable());
            if(activeSite==null)activeSite=mineReturnTrail.peekFirst();
            siteChecked=true;
            OtherPresenceConfig.log("MINE "+(deeper?"cave frontier ":"cave entrance ")+caveTarget);
        }
        planPhase="inspect_cave";
        lookAtPoint(Vec3.atBottomCenterOf(caveTarget).add(0,1,0));
        recordCaveStep(l,false);
        var point=Vec3.atBottomCenterOf(caveTarget);
        double remaining=distanceToSqr(point);
        if(remaining<1.2&&Math.abs(getY()-point.y)<.6){
            caveFrontiers.put(caveTarget,age+2400);
            recentCaves.put(caveTarget,age+2400);
            recordCaveStep(l,true);
            activeSite=mineReturnTrail.peekFirst();rememberMine(l,blockPosition());
            caveLegs++;frontierPass=0;caveTarget=null;getNavigation().stop();woodProbeAt=age;nextCaveSearch=age;return true;
        }
        if(remaining+.25<caveRemaining){caveRemaining=remaining;caveProgress=position();caveProgressAge=age;}
        if(age-caveProgressAge>140||mineReturnTrail.size()>=46){
            recentCaves.put(caveTarget,age+1200);caveTarget=null;getNavigation().stop();return false;
        }
        if(age>=caveRouteAt&&getNavigation().isDone()){
            caveRouteAt=age+15;var path=getNavigation().createPath(caveTarget,0);
            if(path==null||!path.canReach()||!getNavigation().moveTo(path,.75)){
                if(engineerToward(l,caveTarget)||traversal.start(this,traversal.evaluate(this,l,caveTarget,age),age))return true;
                recentCaves.put(caveTarget,age+1200);caveTarget=null;return false;}
        }
        return true;
    }
    private void explore(ServerLevel level){
        if(exploreTarget!=null){
            if(!getNavigation().isDone()&&age<planDeadline){
                if(position().distanceToSqr(progressOrigin)>.16){progressOrigin=position();progressAge=age;}
                if(age-progressAge<65)return;
            }
            lastResult=position().distanceToSqr(exploreTarget)<4?"explore_arrived":"explore_ended";
            if(visualGuide!=null){
                if(!lastResult.equals("explore_arrived")||position().distanceTo(Vec3.atCenterOf(visualGuide))>visualGuideStart-2)playerVision.reject(visualGuide,age);
                visualGuide=null;
            }
            recentExplore.addLast(BlockPos.containing(exploreTarget));
            while(recentExplore.size()>24)recentExplore.removeFirst();
            if(training&&lastResult.equals("explore_arrived")){visitedRegions.addLast(blockPosition().immutable());while(visitedRegions.size()>48)visitedRegions.removeFirst();var mem=PresenceMemory.get(level);mem.spatial().visit(level,blockPosition());mem.setDirty();}
            exploreTarget=null;getNavigation().stop();curiosity.nextDecision=age+30;
            OtherPresenceConfig.log("RESULT "+lastResult);return;
        }
        if(age<curiosity.nextDecision-30||age%20!=0)return;
        rejectedRoutes.entrySet().removeIf(x->x.getValue()<=age);
        Vec3 best=null;Path bestRoute=null;double score=-Double.MAX_VALUE;
        boolean timber=training&&solo&&(cognition.plan()!=null&&cognition.plan().next()==PresenceKnowledge.LOG||survival.foodNeedsFuel(this,inventory));
        boolean foodSearch=training&&solo&&survival.hunger()<=6&&!survival.hasCookableFood(this,inventory);
        var dependency=cognition.plan()==null?PresenceKnowledge.OTHER:cognition.plan().next();
        boolean stationSearch=training&&solo&&(dependency==PresenceKnowledge.SET_KILN||dependency==PresenceKnowledge.SET_TABLE||playerBrain.goal()==PresencePlayerBrain.Goal.FURNACE||playerBrain.goal()==PresencePlayerBrain.Goal.STATION);
        boolean farmSearch=training&&solo&&(autonomy.farmSurvey()||dependency==PresenceKnowledge.SEEDS||dependency==PresenceKnowledge.SOW);
        boolean shelterSearch=training&&solo&&!foodSearch&&!timber&&autonomy.shelterSurvey();
        boolean fuelSearch=training&&solo&&cognition.plan()!=null&&cognition.plan().steps().contains(PresenceKnowledge.COAL);
        boolean seekCave=training&&solo&&!timber&&!foodSearch&&!shelterSearch&&!stationSearch&&!farmSearch&&(ironExpedition()||dependency==PresenceKnowledge.DIAMOND);
        BlockPos guide=null;
        if(training&&solo&&!stationSearch&&!foodSearch&&!farmSearch&&!shelterSearch){
            var chain=cognition.plan()==null?java.util.List.<PresenceKnowledge>of():cognition.plan().steps();
            if(timber)guide=playerVision.nearest(this,level,PresencePlayerVision.Kind.TIMBER,age);
            else if(fuelSearch||chain.contains(PresenceKnowledge.COAL))guide=playerVision.nearest(this,level,PresencePlayerVision.Kind.COAL,age);
            else if(chain.contains(PresenceKnowledge.DIAMOND))guide=playerVision.nearest(this,level,PresencePlayerVision.Kind.DIAMOND,age);
            else if(seekCave)guide=playerVision.nearest(this,level,PresencePlayerVision.Kind.IRON,age);
            if(guide==null&&seekCave&&!timber)guide=playerVision.nearest(this,level,PresencePlayerVision.Kind.ROCK,age);
        }
        for(int i=0;i<(training?12:5);i++){
            Vec3 q=guide!=null&&i<6?DefaultRandomPos.getPosTowards(this,20,6,Vec3.atCenterOf(guide),Math.PI/3):DefaultRandomPos.getPos(this,training?20:10,training?5:3);if(q==null||q.distanceToSqr(position())<4||training&&!lit(level,BlockPos.containing(q)))continue;
            if(training&&rejectedRoutes.keySet().stream().anyMatch(old->old.distSqr(BlockPos.containing(q))<16))continue;
            double value=position().distanceToSqr(q)*.05;
            var candidatePos=BlockPos.containing(q);
            if(stationSearch){if(!PresenceSurvival.stationWorksite(level,candidatePos))continue;value-=position().distanceToSqr(q)*.08;}
            if(timber&&level.canSeeSky(candidatePos))value+=18;
            if(fuelSearch){
                if(level.canSeeSky(candidatePos))value+=24;
                for(var d:Direction.Plane.HORIZONTAL){var wall=candidatePos.relative(d);if(level.hasChunkAt(wall)&&stoneMaterial(level.getBlockState(wall)))value+=8;}
            }
            if(farmSearch){
                if(level.canSeeSky(candidatePos))value+=15;
                if(level.getBlockState(candidatePos.below()).is(net.minecraft.world.level.block.Blocks.GRASS_BLOCK))value+=12;
                for(var cell:BlockPos.betweenClosed(candidatePos.offset(-3,-1,-3),candidatePos.offset(3,0,3)))if(level.hasChunkAt(cell)&&level.getFluidState(cell).is(net.minecraft.tags.FluidTags.WATER))value+=1;
            }
            if(shelterSearch){
                var pos=BlockPos.containing(q);
                if(level.canSeeSky(pos))value+=20;
                for(int dx=-2;dx<=2;dx++)for(int dz=-2;dz<=2;dz++){
                    var cell=pos.offset(dx,0,dz);
                    if(level.hasChunkAt(cell)&&OtherPresenceEvents.validGround(level,cell)&&level.getFluidState(cell).isEmpty())value+=2;
                    else value-=3;
                }
            }
            if(foodSearch){
                var pos=BlockPos.containing(q);
                if(level.canSeeSky(pos))value+=25;
                if(level.getBlockState(pos.below()).is(net.minecraft.world.level.block.Blocks.GRASS_BLOCK))value+=15;
            }
            if(seekCave){
                var pos=BlockPos.containing(q);
                if(level.dimension().equals(net.minecraft.world.level.Level.OVERWORLD))value+=PresenceStrategy.ironAltitudeScore(pos.getY())*2;
                if(caveSight(level,pos)){
                    value+=caveShape(level,pos)*5+Math.max(0,blockPosition().getY()-pos.getY())*2;
                    if(!level.canSeeSky(pos.above()))value+=8;
                }
            }
            if(training){for(var past:visitedRegions)value-=Math.max(0,196-q.distanceToSqr(Vec3.atBottomCenterOf(past)))*.18;value-=PresenceMemory.get(level).spatial().noveltyPenalty(level,BlockPos.containing(q));}
            for(BlockPos past:recentExplore)value-=Math.max(0,36-q.distanceToSqr(Vec3.atBottomCenterOf(past)))*.15;
            if(observedWood!=null&&age-observedWoodAge<1200)value-=q.distanceToSqr(Vec3.atCenterOf(observedWood))*.015;
            if(timber&&observedWood!=null&&age-observedWoodAge<1200)
                value-=q.distanceToSqr(Vec3.atCenterOf(observedWood))*.04;
            if(guide!=null){
                var point=Vec3.atCenterOf(guide);
                double gain=position().distanceTo(point)-q.distanceTo(point);
                value+=PresenceVisualAttention.guideBonus(gain);
            }
            if(value>score){
                var candidate=getNavigation().createPath(BlockPos.containing(q),0);
                if(candidate!=null&&candidate.canReach()){best=q;bestRoute=candidate;score=value;}
            }
        }
        if(bestRoute!=null&&getNavigation().moveTo(bestRoute,.85)){
            exploreTarget=best;progressOrigin=position();progressAge=age;planDeadline=age+(training?480:240);planPhase=stationSearch?"seek_station_ground":timber?"seek_timber":foodSearch?"seek_food":farmSearch?"seek_farm":shelterSearch?"seek_house_site":fuelSearch?"seek_exposed_fuel":seekCave?"seek_ore_region":"survey";
            visualGuide=guide;visualGuideStart=guide==null?0:position().distanceTo(Vec3.atCenterOf(guide));
            OtherPresenceConfig.log("PLAN "+planPhase+" dependency="+dependency+" target="+best+" visualGuide="+guide);
        }else if(training&&solo&&traversal.start(this,traversal.nearby(this,level,age,seekCave),age)){
            if(guide!=null)playerVision.reject(guide,age);
            planPhase="terrain_traversal";lastResult="traversal_started";progressOrigin=position();progressAge=age;
        }else {if(guide!=null)playerVision.reject(guide,age);curiosity.nextDecision=age+50;lastResult="explore_no_route";lastRouteFailure=age;}
    }
    String inventorySummary(){
        var shown=externalEnabled()?external.snapshot():inventory;
        var out=new StringBuilder("WTY | inventário (somente leitura)");
        int used=0;
        for(int i=0;i<shown.getContainerSize();i++){
            var stack=shown.getItem(i);if(stack.isEmpty())continue;
            used++;out.append("\n").append(i+1).append(": ").append(stack.getHoverName().getString()).append(" x").append(stack.getCount());
            if(stack.isDamageableItem())out.append(" [").append(stack.getMaxDamage()-stack.getDamageValue()).append("/").append(stack.getMaxDamage()).append("]");
        }
        out.append("\nSlots: ").append(used).append("/36");
        for(var slot:new net.minecraft.world.entity.EquipmentSlot[]{net.minecraft.world.entity.EquipmentSlot.MAINHAND,net.minecraft.world.entity.EquipmentSlot.OFFHAND,net.minecraft.world.entity.EquipmentSlot.HEAD,net.minecraft.world.entity.EquipmentSlot.CHEST,net.minecraft.world.entity.EquipmentSlot.LEGS,net.minecraft.world.entity.EquipmentSlot.FEET}){
            var stack=getItemBySlot(slot);
            out.append("\n").append(slot.getName()).append(": ").append(stack.isEmpty()?"vazio":stack.getHoverName().getString()+" x"+stack.getCount());
        }
        return out.append("\nVida: ").append(getHealth()).append("/").append(getMaxHealth()).append(" | Fome: ").append(externalEnabled()?external.hunger.getFoodLevel():survival.hunger()).append("/20 | Objetivo: ").append(externalEnabled()?external.status():playerBrain.goal()).toString();
    }
    private int carriedCount(java.util.function.Predicate<net.minecraft.world.item.ItemStack> test){
        int count=test.test(getMainHandItem())?getMainHandItem().getCount():0;
        for(int i=0;i<inventory.getContainerSize();i++)if(test.test(inventory.getItem(i)))count+=inventory.getItem(i).getCount();
        return count;
    }
    private boolean hasSpaceFor(net.minecraft.world.item.ItemStack stack){
        for(int i=0;i<inventory.getContainerSize();i++){
            var s=inventory.getItem(i);
            if(s.isEmpty()||net.minecraft.world.item.ItemStack.isSameItemSameComponents(s,stack)&&s.getCount()<s.getMaxStackSize())return true;
        }
        return false;
    }
    void rememberDrop(BlockPos pos){dropOrigin=pos.immutable();dropEarliest=age+10;dropUntil=age+180;nextDropRoute=age;trackedDropId=-1;}
    private boolean worthwhileDrop(net.minecraft.world.item.ItemStack stack){
        if(!training||!solo)return true;
        if(stack.is(net.minecraft.world.item.Items.DIRT)&&carriedCount(x->x.is(net.minecraft.world.item.Items.DIRT))>=24)return false;
        return true;
    }
    private boolean eligibleDrop(net.minecraft.world.entity.item.ItemEntity item){
        return item.isAlive()&&worthwhileDrop(item.getItem())&&hasSpaceFor(item.getItem())&&failedDrops.getOrDefault(item.getId(),0)<=age;
    }
    private boolean routeToDrop(ServerLevel level,net.minecraft.world.entity.item.ItemEntity item){
        var center=item.blockPosition();
        Path best=null;double score=Double.MAX_VALUE;
        for(int dy:new int[]{0,-1,1})for(int dx=-1;dx<=1;dx++)for(int dz=-1;dz<=1;dz++){
            var stand=center.offset(dx,dy,dz);
            if(!OtherPresenceEvents.validGround(level,stand))continue;
            var at=Vec3.atBottomCenterOf(stand);
            var shift=at.subtract(position());
            if(!pickupBox().move(shift).intersects(item.getBoundingBox()))continue;
            // The destination must actually permit item contact, not just be a nearby node.
            var from=at.add(0,Math.max(.1,Math.min(getBbHeight()-.1,item.getY()+.1-at.y)),0);
            var hit=level.clip(new net.minecraft.world.level.ClipContext(from,item.getBoundingBox().getCenter(),net.minecraft.world.level.ClipContext.Block.COLLIDER,net.minecraft.world.level.ClipContext.Fluid.NONE,this));
            if(hit.getType()!=net.minecraft.world.phys.HitResult.Type.MISS)continue;
            var path=getNavigation().createPath(stand,0);
            if(path==null||!path.canReach())continue;
            double d=at.distanceToSqr(item.position())+.1*path.getNodeCount();
            if(d<score){best=path;score=d;}
        }
        return best!=null&&getNavigation().moveTo(best,1.0);
    }
    private int pursueDrop(ServerLevel level,net.minecraft.world.entity.item.ItemEntity target){
        if(target==null||!eligibleDrop(target))return -1;
        if(trackedDropId!=target.getId()){
            trackedDropId=target.getId();dropProgress=position();dropProgressAge=age;nextDropRoute=age;
        }
        if(position().distanceToSqr(dropProgress)>.09){dropProgress=position();dropProgressAge=age;}
        if(age-dropProgressAge>65){
            failedDrops.put(target.getId(),age+200);getNavigation().stop();gazeUntil=0;return -1;
        }
        lookAtPoint(target.position());
        if(touchingDrop(target)&&!target.hasPickUpDelay()){
            if(pickupDrop(level,target)>0){getNavigation().stop();trackedDropId=-1;return 1;}
        }
        if(getNavigation().isDone()&&age>=nextDropRoute){
            nextDropRoute=age+12;
            if(!routeToDrop(level,target)&&age-dropProgressAge>25){
                failedDrops.put(target.getId(),age+200);getNavigation().stop();gazeUntil=0;return -1;
            }
        }
        return 0;
    }
    private boolean collectBrokenDrops(ServerLevel level){
        if(dropOrigin==null)return false;
        if(age>=dropUntil){dropOrigin=null;getNavigation().stop();return false;}
        if(age<dropEarliest){getNavigation().stop();return true;}
        net.minecraft.world.entity.item.ItemEntity target=null;double best=100;
        boolean waiting=false;
        for(var item:level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,new net.minecraft.world.phys.AABB(dropOrigin).inflate(4))){
            if(!eligibleDrop(item)||!perceives(item)&&!touchingDrop(item))continue;
            if(item.hasPickUpDelay()){waiting=true;continue;}
            double d=distanceToSqr(item);if(d<best){best=d;target=item;}
        }
        if(target==null){if(waiting)return true;dropOrigin=null;getNavigation().stop();return false;}
        planPhase="collect_mined_drop";
        int result=pursueDrop(level,target);
        if(result<0){dropOrigin=null;trackedDropId=-1;return false;}
        return true;
    }
    private net.minecraft.world.entity.item.ItemEntity visibleResource(ServerLevel level){
        net.minecraft.world.entity.item.ItemEntity best=null;double bestDistance=100;
        for(var item:level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,getBoundingBox().inflate(10))){
            if(!eligibleDrop(item)||item.hasPickUpDelay()||!perceives(item)&&!touchingDrop(item))continue;
            double d=distanceToSqr(item);if(d<bestDistance){best=item;bestDistance=d;}
        }
        return best;
    }
    private void endPlayerGoal(ServerLevel level,boolean success){
        traversal.cancel(this);
        var goal=playerBrain.goal();
        if(goal!=PresencePlayerBrain.Goal.NONE){
            if(!lastResult.equals("external_receipt"))hybridPolicy.nativeResult(cognition.step()==null?"":cognition.step().name(),success);
            temperament.result(success);
            if(solo){
                var memory=PresenceMemory.get(level);
                cognition.finish(age,measuredStock(goal),success,lastResult,memory.experience());
                autonomy.finish(age,success,memory.experience(),level.dimension().location().toString(),level.getGameTime());
                farm.resetAttempt();
                memory.setDirty();
            }
            PresenceMemory.get(level).learnActivity(level,subject,BlockPos.ZERO,"player_goal_"+goal.name().toLowerCase(java.util.Locale.ROOT)+(success?"_success":"_failed"));
            OtherPresenceConfig.log("PLAYER GOAL "+goal+" success="+success+" result="+lastResult);
        }
        if(goal==PresencePlayerBrain.Goal.MINE){
            boolean depleted=lastResult.equals("cave_resources_exhausted")||lastResult.equals("mine_no_viable_resource")||lastResult.equals("mine_stair_blocked");
            if((!success||depleted)&&activeSite!=null){var mem=PresenceMemory.get(level);mem.spatial().failed(level,activeSite);mem.setDirty();}
            if(oreTrip()&&(!success||depleted)&&mineStock()<mineTargetStock){
                mineSearchUntil=age+160;
                if(activeSite!=null)abandonedMineSites.put(activeSite.immutable(),age+2400);
                else abandonedMineSites.put(blockPosition().immutable(),age+600);
            }
        }
        if(goal==PresencePlayerBrain.Goal.MINE){queueMineReturn();resetMinePlan();caveTarget=null;}
        if(goal==PresencePlayerBrain.Goal.SMELT&&!success)survival.resetWorkAttempt();
        playerBrain.finish(age,success);visualGuide=null;autonomousMining=false;seekingDiamond=false;seekingCoal=false;resourceTarget=null;foodTarget=null;leisureTarget=null;
        cancelWood(level);woodPath=null;exploreTarget=null;getNavigation().stop();
    }
    private boolean homeRoutine(ServerLevel level){
        if(!solo)return false;
        var memory=PresenceMemory.get(level);
        var home=memory.home(level);
        if(home==null)return false;
        long day=Math.floorDiv(level.getDayTime(),24000L);
        long last=memory.lastHomeNight();
        if(last==Long.MIN_VALUE||last>day){memory.recordHomeNight(day);last=day;}
        var destination=Vec3.atBottomCenterOf(home);
        boolean atHome=distanceToSqr(destination)<=2.25&&Math.abs(getY()-destination.y)<1;
        long dayTime=Math.floorMod(level.getDayTime(),24000L);
        boolean night=dayTime>=13000&&dayTime<23000;
        if(atHome){
            lastHomeVisit=age;returningHome=false;
            // Arrival is evidence of a visit, not a reason to suspend every task until sunrise.
            if(night||day-last>=2)memory.recordHomeNight(day);
            return false;
        }
        // Start on the second day's morning to leave time for a long return.
        boolean due=day-last>=2||(day-last>=1&&dayTime>=11000&&distanceToSqr(destination)>160*160);
        if(!returningHome&&(!due||age<homeRetry||playerBrain.goal()!=PresencePlayerBrain.Goal.NONE))return false;
        if(!returningHome){
            returningHome=true;homeProgress=position();homeProgressAge=age;nextHomeRoute=age;
            if(autonomousMining&&!mineReturnTrail.isEmpty()){lastResult="return_home_after_mine";endPlayerGoal(level,false);returningHome=false;return true;}
            playerBrain.interrupt();autonomousMining=false;resourceTarget=null;foodTarget=null;cancelWood(level);woodPath=null;exploreTarget=null;getNavigation().stop();
            OtherPresenceConfig.log("HOME returning to "+home);
        }
        planPhase="return_home";
        if(position().distanceToSqr(homeProgress)>.16){homeProgress=position();homeProgressAge=age;}
        if(age-homeProgressAge>160){
            returningHome=false;homeRetry=age+200;getNavigation().stop();lastResult="home_route_unavailable";return false;
        }
        if(age>=nextHomeRoute&&getNavigation().isDone()){
            nextHomeRoute=age+20;
            var path=level.hasChunkAt(home)?getNavigation().createPath(home,0):null;
            if(path!=null&&path.canReach())getNavigation().moveTo(path,1.0);
            else{
                // If the whole route exceeds the current navigation range, choose a reachable local step.
                Vec3 waypoint=null;double best=position().distanceToSqr(destination);
                for(int i=0;i<8;i++){
                    Vec3 sample=DefaultRandomPos.getPos(this,12,5);
                    if(sample==null||!level.hasChunkAt(BlockPos.containing(sample)))continue;
                    double d=sample.distanceToSqr(destination);
                    if(d+4<best){best=d;waypoint=sample;}
                }
                if(waypoint!=null)getNavigation().moveTo(waypoint.x,waypoint.y,waypoint.z,.9);
            }
        }
        return true;
    }
    private final PresenceTerrainRecovery recovery=new PresenceTerrainRecovery();
    net.minecraft.world.SimpleContainer recoveryInventory(){return inventory;}
    private void superviseProgress(ServerLevel l,boolean automatic,boolean recovering){
        if(!training||instruction!=PresenceTraining.Intent.FREE){progressWatch.reset();return;}
        var goal=playerBrain.goal();
        boolean waiting=isUsingItem()||!automatic&&!recovering&&(planPhase.equals("home_rest")||planPhase.equals("await_home_night")||goal==PresencePlayerBrain.Goal.REST||
            planPhase.equals("gesture")||goal==PresencePlayerBrain.Goal.OBSERVE_MOB&&getNavigation().isDone());
        var path=getNavigation().getPath();
        BlockPos destination=path!=null&&!getNavigation().isDone()?path.getTarget():null;
        if(automatic||recovering||visionDark){ /* Only the active controller's path is relevant. */ }
        else if(mineReturning&&!mineReturnTrail.isEmpty())destination=mineReturnTrail.peekLast();
        else if(!automatic&&!recovering&&woodTarget!=null)destination=woodTarget;
        else if(caveTarget!=null)destination=caveTarget;
        else if(exploreTarget!=null)destination=BlockPos.containing(exploreTarget);
        else if(returningHome)destination=PresenceMemory.get(l).home(l);
        else if(resourceTarget!=null&&resourceTarget.isAlive())destination=resourceTarget.blockPosition();
        else if(foodTarget!=null)destination=foodTarget;
        String action=automatic?"survival":recovering?"recovery":mineReturning?"mine_exit":returningHome?"home":regrouping?"regroup":
            goal!=PresencePlayerBrain.Goal.NONE?goal.name():visionDark?"darkness":dropOrigin!=null?"pickup":destination!=null?"travel":"idle";
        double remaining=destination==null?Double.POSITIVE_INFINITY:Math.sqrt(distanceToSqr(Vec3.atBottomCenterOf(destination)));
        int work=recovering?recovery.workProgress():Math.max(survival.portable.progress(),Math.max(breakTicks,brushTicks));
        int limit=goal==PresencePlayerBrain.Goal.SMELT&&survival.smeltingWork()&&getNavigation().isDone()?2250:action.equals("idle")?180:120;
        if(!progressWatch.stalled(age,action,String.valueOf(destination),getX(),getY(),getZ(),remaining,work,limit,waiting))return;
        var here=blockPosition();
        if(replanRegion!=null&&here.distSqr(replanRegion)<25&&age-lastReplan<600)replanStreak++;
        else replanStreak=1;
        lastReplan=age;replanRegion=here.immutable();lastRouteFailure=age;
        if(automatic){stopInputs();survival.replanMovement();return;}
        if(visionDark&&!recovering&&!mineReturning){
            stopInputs();lastLitPosition=null;recovery.requestProbe(this,age);return;
        }
        if(recovering){recovery.cancel(this,l);recovery.requestProbe(this,age);return;}
        if(solo&&path!=null&&tryRouteAssist(l,path.getTarget()))return;
        if(destination!=null&&replanStreak>=2)noticeBlockingAnimal(l,destination);
        if(destination!=null)rejectedRoutes.put(destination.immutable(),age+600);
        if(woodTarget!=null)failedWood.put(woodTarget.immutable(),age+600);
        if(caveTarget!=null)recentCaves.put(caveTarget.immutable(),age+1200);
        if(resourceTarget!=null)failedDrops.put(resourceTarget.getId(),age+200);
        getNavigation().stop();
        if(getMoveControl() instanceof PresenceMoveControl control)control.clearInput();
        OtherPresenceConfig.log("WATCHDOG replan action="+action+" target="+destination+" attempt="+replanStreak);
        PresenceMemory.get(l).learnTactic("stalled_"+action.toLowerCase(java.util.Locale.ROOT));
        if(goal!=PresencePlayerBrain.Goal.NONE){lastResult="watchdog_replan";endPlayerGoal(l,false);}
        houseProject.rejectTarget(age);
        dropOrigin=null;trackedDropId=-1;returningHome=false;homeRetry=age+160;regrouping=false;
        gazeUntil=0;aimPending=false;cancelWood(l);woodPath=null;exploreTarget=null;caveTarget=null;
        if(mineReturning){mineReturnCooldown=age+40;mineReturnProgressAge=age;}
        planPhase="replanning";
        if(recovering)recovery.cancel(this,l);
        if(mineReturning||recovering||replanStreak>=2||visionDark)recovery.requestProbe(this,age);
    }
    private void noticeBlockingAnimal(ServerLevel l,BlockPos destination){
        var direction=Vec3.atBottomCenterOf(destination).subtract(position());
        var path=getNavigation().getPath();
        if(path!=null&&!getNavigation().isDone()&&path.getNextNodeIndex()<path.getNodeCount()){
            var node=path.getNextNode();direction=new Vec3(node.x+.5,node.y,node.z+.5).subtract(position());
        }
        if(direction.lengthSqr()<.04)return;
        var ahead=position().add(direction.normalize().scale(Math.min(1.4,direction.length())));
        var corridor=getBoundingBox().move(ahead.subtract(position())).inflate(.15);
        net.minecraft.world.entity.animal.Animal blocker=null;double distance=4;
        for(var mob:l.getEntitiesOfClass(net.minecraft.world.entity.animal.Animal.class,corridor)){
            if(!mob.isAlive()||!perceives(mob))continue;
            double d=distanceToSqr(mob);
            if(d<distance){distance=d;blocker=mob;}
        }
        if(blocker!=null)temperament.obstructed(blocker.getUUID(),age);
    }
    private boolean angerTick(ServerLevel l){
        var anger=temperament.anger();var id=anger.target(age);
        if(id==null){if(angerResponding){getNavigation().stop();angerResponding=false;}return false;}
        var entity=l.getEntity(id);
        if(!(entity instanceof net.minecraft.world.entity.LivingEntity target)||!target.isAlive()||distanceToSqr(target)>36||!perceives(target)){
            if(anger.isAttacker(id,age))anger.resolveAttack();else anger.resolveBlock(age);
            if(angerResponding)getNavigation().stop();angerResponding=false;return false;
        }
        boolean attacker=anger.isAttacker(id,age);
        if(attacker&&(!(target instanceof ServerPlayer player)||player.isCreative()||player.isSpectator()||!l.getServer().isPvpAllowed())){
            anger.resolveAttack();angerResponding=false;return false;
        }
        if(!attacker&&(!(target instanceof net.minecraft.world.entity.animal.Animal)||distanceToSqr(target)>4)){
            anger.resolveBlock(age);angerResponding=false;return false;
        }
        if(!angerResponding){
            lastResult="provocation_interrupt";
            recovery.cancel(this,l);getNavigation().stop();angerResponding=true;
            OtherPresenceConfig.log("ANGER response target="+target.getType()+" provoked="+attacker);
        }
        planPhase=attacker?"anger_defense":"anger_obstruction";
        int result=survival.respondToProvocation(this,l,inventory,target,attacker);
        if(result!=0){
            if(attacker)anger.resolveAttack();else anger.resolveBlock(age);
            angerResponding=false;getNavigation().stop();mineReturnCooldown=age;mineReturnProgressAge=age;mineExitWaypoint=null;
        }
        return true;
    }
    boolean recoveryMayProbe(){return PresenceActionRules.recoveryMayProbe(!getNavigation().isDone()||age-lastRouteFailure<160||mineReturning||planPhase.equals("too_dark"),age-lastBreakContact<10||stairFoot!=null&&autonomousMining||isUsingItem()||planPhase.equals("build_home")||planPhase.equals("smelt"),planPhase.equals("home_rest")||planPhase.equals("free_rest")||planPhase.equals("await_home_night"));}
    boolean mayRecoverBreak(ServerLevel l,BlockPos p){return canBreakResource(l,p);}
    void interruptForRecovery(ServerLevel level){
        lastResult="trapped";woodPath=null;getNavigation().stop();
    }
    private boolean manageDarkness(ServerLevel level){
        visionDark=!lit(level,BlockPos.containing(getEyePosition()));
        if(!visionDark){lastLitPosition=blockPosition().immutable();return false;}
        if(age<nextLightAction){
            if(mineReturning)return returnFromMine(level);
            return planPhase.equals("return_to_light")&&!getNavigation().isDone();
        }
        nextLightAction=age+40;
        if(level.getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_MOBGRIEFING)){
            var hand=getMainHandItem().is(net.minecraft.world.item.Items.TORCH)?getMainHandItem():getOffhandItem();
            int slot=-1;
            if(!hand.is(net.minecraft.world.item.Items.TORCH)){
                for(int i=0;i<inventory.getContainerSize();i++)if(inventory.getItem(i).is(net.minecraft.world.item.Items.TORCH)){slot=i;break;}
            }
            if(hand.is(net.minecraft.world.item.Items.TORCH)||slot>=0){
                var origin=blockPosition();
                for(int height=0;height<=1;height++)for(var dir:Direction.Plane.HORIZONTAL){
                    var q=origin.relative(dir).above(height);
                    if(!level.hasChunkAt(q)||!level.getWorldBorder().isWithinBounds(q)||!level.getBlockState(q).isAir())continue;
                    for(var face:Direction.values()){
                        if(face==Direction.DOWN||!level.hasChunkAt(q.relative(face.getOpposite())))continue;
                        var state=face==Direction.UP?net.minecraft.world.level.block.Blocks.TORCH.defaultBlockState():
                            net.minecraft.world.level.block.Blocks.WALL_TORCH.defaultBlockState()
                                .setValue(net.minecraft.world.level.block.WallTorchBlock.FACING,face);
                        if(!state.canSurvive(level,q))continue;
                        if(!aimPlacement(level,q,face)){if(aimPending){nextLightAction=age+1;return true;}continue;}
                        if(!level.setBlockAndUpdate(q,state))continue;
                        boolean main=slot>=0||hand==getMainHandItem();
                        if(slot>=0)inventory.getItem(slot).shrink(1);else hand.shrink(1);
                        inventory.setChanged();lookAtPoint(Vec3.atCenterOf(q));
                        swing(main?net.minecraft.world.InteractionHand.MAIN_HAND:net.minecraft.world.InteractionHand.OFF_HAND);
                        PresenceMemory.get(level).learnTactic("darkness_lit");planPhase="place_light";return true;
                    }
                }
            }
        }
        if(training&&survival.craftLight(this,level,inventory)){nextLightAction=age+10;planPhase="craft_light_from_inventory";return true;}
        // Return only to a location that was actually seen in light.
        if(autonomousMining&&!mineReturnTrail.isEmpty()){lastResult="mine_light_lost";endPlayerGoal(level,false);}
        if(mineReturning&&!mineReturnTrail.isEmpty())return returnFromMine(level);
        if(lastLitPosition!=null&&level.hasChunkAt(lastLitPosition)){
            var path=getNavigation().createPath(lastLitPosition,0);
            if(path!=null&&path.canReach()){
                getNavigation().moveTo(path,.8);planPhase="return_to_light";return true;
            }
        }
        return false;
    }
    private record PriorityChoice(PresencePlayerBrain.Goal goal,PresenceIronPlan.Task ironTask,
        PresenceStrategy.Stock stock,boolean pick,net.minecraft.world.entity.item.ItemEntity drop,
        BlockPos crop,net.minecraft.world.entity.LivingEntity nearbyMob,net.minecraft.world.entity.LivingEntity huntMob,
        PresenceIronPlan.Plan plan,PresenceKnowledge step){}
    private boolean observedIron(ServerLevel l){
        if(priorityOre!=null&&age<priorityOreUntil&&l.hasChunkAt(priorityOre)&&distanceToSqr(Vec3.atCenterOf(priorityOre))<196&&
            isIron(l.getBlockState(priorityOre))&&visibleBlock(l,priorityOre)&&canBreakResource(l,priorityOre))return true;
        priorityOre=null;
        var origin=blockPosition();double bestOre=Double.MAX_VALUE;
        for(var q:BlockPos.betweenClosed(origin.offset(-12,-6,-12),origin.offset(12,8,12))){
            if(!l.hasChunkAt(q)||!isIron(l.getBlockState(q))||failedWood.getOrDefault(q,0)>age)continue;
            if(!visibleBlock(l,q)||!canBreakResource(l,q))continue;
            double distance=getEyePosition().distanceToSqr(Vec3.atCenterOf(q));
            if(distance<bestOre){bestOre=distance;priorityOre=q.immutable();priorityOreUntil=age+120;}
        }
        return priorityOre!=null;
    }
    private static boolean isCoal(net.minecraft.world.level.block.state.BlockState state){
        return state.is(net.minecraft.world.level.block.Blocks.COAL_ORE)||state.is(net.minecraft.world.level.block.Blocks.DEEPSLATE_COAL_ORE);
    }
    private boolean observedCoal(ServerLevel l){
        var origin=blockPosition();
        for(var q:BlockPos.betweenClosed(origin.offset(-12,-6,-12),origin.offset(12,8,12))){
            if(l.hasChunkAt(q)&&isCoal(l.getBlockState(q))&&failedWood.getOrDefault(q,0)<=age&&visibleBlock(l,q)&&canBreakResource(l,q))return true;
        }
        return false;
    }
    private static boolean isDiamond(net.minecraft.world.level.block.state.BlockState state){
        return state.is(net.minecraft.world.level.block.Blocks.DIAMOND_ORE)||state.is(net.minecraft.world.level.block.Blocks.DEEPSLATE_DIAMOND_ORE);
    }
    private boolean observedDiamond(ServerLevel l){
        var origin=blockPosition();
        for(var q:BlockPos.betweenClosed(origin.offset(-12,-6,-12),origin.offset(12,8,12))){
            if(l.hasChunkAt(q)&&isDiamond(l.getBlockState(q))&&visibleBlock(l,q)&&canBreakResource(l,q)&&failedWood.getOrDefault(q,0)<=age)return true;
        }
        return false;
    }
    private static boolean isIron(net.minecraft.world.level.block.state.BlockState state){
        return state.is(net.minecraft.world.level.block.Blocks.IRON_ORE)||state.is(net.minecraft.world.level.block.Blocks.DEEPSLATE_IRON_ORE);
    }
    private PriorityChoice priorityChoice(ServerLevel level,PresencePlayerBrain.Goal running){
        var stock=survival.strategicStock(this,inventory);
        var objective=PresenceStrategy.objective(stock);
        int logs=stock.logs(),planks=stock.planks(),sticks=stock.sticks(),stone=stock.stone();
        boolean pick=stock.pick()>0;
        boolean table=carriedCount(x->x.is(net.minecraft.world.item.Items.CRAFTING_TABLE))>0;
        boolean nearbyTable=survival.knowsCraftingTable(this,level);
        boolean permitted=level.getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_MOBGRIEFING);
        var drop=permitted?visibleResource(level):null;
        int hunger=survival.hunger();
        boolean hungry=solo&&hunger<17&&carriedCount(x->x.has(net.minecraft.core.component.DataComponents.FOOD))<3;
        var crop=permitted&&hungry?survival.findFood(this,level):null;
        boolean upgrade=survival.wantsUpgrade(this,inventory),smelt=survival.needsSmelting(this,level,inventory),furnace=survival.shouldPlaceFurnace(this,level,inventory);
        var nearbyMob=solo?survival.findLeisureMob(this,level,false):null;
        var huntMob=solo?(hungry?survival.findFoodMob(this,level):survival.findLeisureMob(this,level,true)):null;
        if(!solo){
            var goal=playerBrain.choose(age,logs,planks,sticks,stone,pick,table,nearbyTable,drop!=null,permitted,crop!=null,upgrade,smelt,furnace);
            return new PriorityChoice(goal,PresenceIronPlan.Task.NONE,stock,pick,drop,crop,nearbyMob,huntMob,null,PresenceKnowledge.OTHER);
        }
        var memory=PresenceMemory.get(level);
        boolean ironMissing=permitted&&stock.pick()>=2&&PresenceStrategy.missingIron(objective,stock)>0;
        boolean ore=ironMissing&&observedIron(level);
        if(noticedCave!=null&&age>=noticedCaveUntil)noticedCave=null;
        if(permitted&&pick&&torchSupply()>=2&&noticedCave==null&&age>=nextCaveSearch&&
                (running==PresencePlayerBrain.Goal.EXPLORE||ironMissing)){
            var cave=findCaveEntrance(level);
            if(cave!=null){noticedCave=cave.pos();noticedCaveUntil=age+600;mineSearchUntil=age;}
        }
        if(ore)mineSearchUntil=age;
        boolean surfaceOre=ore&&priorityOre!=null&&level.canSeeSky(blockPosition())&&!visionDark;
        boolean visibleCoal=permitted&&stock.pick()>=1&&stock.torches()<8&&observedCoal(level);
        var plan=survival.progression(this,level,inventory,stock,objective,
            !ore&&(!level.dimension().equals(Level.OVERWORLD)||noticedCave==null&&age<mineSearchUntil),surfaceOre,visibleCoal);
        // A failed charcoal workstation must not be the only route to light.
        // Search the surface during its cooldown; the next perception can pick real coal or exposed iron.
        if(stock.pick()>=2&&stock.torches()<4&&!visibleCoal&&!surfaceOre&&stock.rawIron()==0&&
            (plan.next()==PresenceKnowledge.CHARCOAL||plan.next()==PresenceKnowledge.SET_KILN)&&
            playerBrain.failureCount(plan.next().goal)>=2&&!playerBrain.available(plan.next().goal,age)){
            var chain=new java.util.ArrayList<PresenceKnowledge>();chain.add(PresenceKnowledge.SCOUT);chain.add(PresenceKnowledge.COAL);chain.addAll(plan.steps());
            plan=new PresenceIronPlan.Plan(plan.objective(),chain);
        }
        boolean project=permitted&&pick&&houseProject.wantsWork(this,level,age);
        boolean treeVisible=permitted&&pick&&nearbyUsefulWood(level);
        boolean buildReady=project&&houseProject.canBuild(this,level);
        boolean boardsNeeded=project&&houseProject.needsPlanks(this,level)&&hasHouseTimber(level);
        boolean diamondVisible=permitted&&stock.pick()>=3&&observedDiamond(level);
        if(permitted&&stock.pick()>=2&&!visionDark)farm.survey(this,level,age);
        var autonomousView=new PresenceAutonomy.View(age,permitted,!visionDark&&getHealth()>=getMaxHealth()*.55f&&!isInWater(),hungry,hunger<=6,
            ore,diamondVisible,memory.houseComplete(level),memory.houseSite(level)!=null,buildReady,boardsNeeded,treeVisible,
            farm.hasGrass(),farm.hasPlot(),carriedCount(x->x.getItem() instanceof net.minecraft.world.item.HoeItem)>0,
            carriedCount(x->x.is(net.minecraft.world.item.Items.WHEAT_SEEDS)),carriedCount(x->x.is(net.minecraft.world.item.Items.WHEAT)),
            carriedCount(x->x.has(net.minecraft.core.component.DataComponents.FOOD)),carriedCount(x->x.is(net.minecraft.world.item.Items.DIAMOND)),
            table,nearbyTable,carriedCount(x->x.is(net.minecraft.world.item.Items.FURNACE))>0,survival.hasKnownFurnace(this,level),
            carriedCount(x->x.is(net.minecraft.world.item.Items.COAL)||x.is(net.minecraft.world.item.Items.CHARCOAL)),stock);
        if(!hungry||crop==null)plan=autonomy.propose(autonomousView,plan,memory.experience(),level.dimension().location().toString(),level.getGameTime(),!playerBrain.available(plan.next().goal,age),farm.full());
        else plan=autonomy.baseline(plan);
        // A genuinely observed distant resource becomes an approach objective, not a remote mining action.
        if(permitted&&!visionDark&&!hungry&&running==PresencePlayerBrain.Goal.NONE&&age>=visualApproachAt){
            var next=plan.next();
            boolean surface=level.canSeeSky(blockPosition());
            boolean distantIron=next==PresenceKnowledge.ORE&&noticedCave==null&&PresenceVisualAttention.detour(next.name(),ore,playerVision.nearest(this,level,PresencePlayerVision.Kind.IRON,age)!=null,surface,false);
            boolean distantDiamond=next==PresenceKnowledge.DIAMOND&&PresenceVisualAttention.detour(next.name(),diamondVisible,playerVision.nearest(this,level,PresencePlayerVision.Kind.DIAMOND,age)!=null,surface,false);
            boolean distantCoal=(next==PresenceKnowledge.CHARCOAL||next==PresenceKnowledge.SET_KILN)&&PresenceVisualAttention.detour(next.name(),visibleCoal,playerVision.nearest(this,level,PresencePlayerVision.Kind.COAL,age)!=null,surface,playerBrain.failureCount(next.goal)>=2&&!playerBrain.available(next.goal,age));
            if(distantIron||distantDiamond||distantCoal){
                var chain=new java.util.ArrayList<PresenceKnowledge>();chain.add(PresenceKnowledge.SCOUT);
                if(distantCoal)chain.add(PresenceKnowledge.COAL);
                chain.addAll(plan.steps());plan=autonomy.baseline(new PresenceIronPlan.Plan(plan.objective(),chain));
            }
        }
        boolean ironDrop=drop!=null&&(drop.getItem().is(net.minecraft.world.item.Items.RAW_IRON)||
            drop.getItem().is(net.minecraft.world.item.Items.IRON_INGOT));
        boolean foodPrep=hungry&&(survival.hasCookableFood(this,inventory)||carriedCount(x->x.is(net.minecraft.world.item.Items.WHEAT))>=3);
        var need=permitted?survival.survivalGoal(this,level,inventory,pick,table,nearbyTable,stone,logs,planks,sticks):PresencePlayerBrain.Goal.NONE;
        boolean tree=permitted&&(plan.next()==PresenceKnowledge.LOG||need==PresencePlayerBrain.Goal.WOOD||objective==PresenceStrategy.Objective.MAINTAIN)
            &&(treeVisible||nearbyUsefulWood(level));
        var view=new PresenceCognition.Perception(age,level.dimension().location().toString(),stock,plan,permitted,
            hunger,hungry,getHealth()<getMaxHealth()*.55f,visionDark,crop!=null,huntMob!=null,nearbyMob!=null,
            drop!=null,ironDrop,tree,noticedCave!=null,ore||plan.next()==PresenceKnowledge.DIAMOND&&diamondVisible,buildReady,project,
            boardsNeeded,survival.canStore(this,level,inventory),
            smelt,furnace,upgrade,table,nearbyTable,need,foodPrep,workDone>0||breakTicks>0||!getNavigation().isDone());
        var chosen=cognition.choose(view,memory.experience(),temperament::weight);
        return new PriorityChoice(chosen.goal(),chosen.task(),stock,pick,drop,crop,nearbyMob,huntMob,plan,chosen.step());
    }
    private int measuredStock(PresencePlayerBrain.Goal goal) {
        if(goal==PresencePlayerBrain.Goal.MINE)return mineStock();
        if(goal==PresencePlayerBrain.Goal.WOOD)return carriedCount(x->x.is(net.minecraft.tags.ItemTags.LOGS));
        if(goal==PresencePlayerBrain.Goal.SMELT)return carriedCount(x->x.is(net.minecraft.world.item.Items.CHARCOAL)||x.is(net.minecraft.world.item.Items.IRON_INGOT));
        return 0;
    }
    private boolean relocateStation(ServerLevel level){
        if(stationMoves>=3)return false;
        if(age%20!=0)return true;
        stationMoves++;curiosity.nextDecision=age;lastResult="station_relocating";explore(level);
        return exploreTarget!=null||traversal.active()||stationMoves<3;
    }
    private void playerTick(ServerLevel level,ServerPlayer p){
        if(solo){
            var task=playerBrain.goal();
            boolean scanning=task==PresencePlayerBrain.Goal.EXPLORE;
            boolean working=task!=PresencePlayerBrain.Goal.NONE&&task!=PresencePlayerBrain.Goal.REST&&!scanning;
            playerVision.tick(this,level,age,PresenceVisualAttention.rays(age,scanning,working||survival.portable.busy()||breakTicks>0));
        }
        if(!survival.portable.busy()&&homeRoutine(level))return;
        if(playerBrain.expired(age)){lastResult="goal_timeout";endPlayerGoal(level,playerBrain.goal()==PresencePlayerBrain.Goal.MINE?mineStock()>mineStartStock:playerBrain.goal()==PresencePlayerBrain.Goal.WOOD&&workDone>0);if(mineReturning)return;}
        PriorityChoice selected=null;
        // Review only tasks that can be safely interrupted. Physical work and
        // the mine-return trail keep their existing executor and emergency rules.
        if(solo&&instruction==PresenceTraining.Intent.FREE&&playerBrain.goal()!=PresencePlayerBrain.Goal.NONE&&age>=nextPriorityReview){
            nextPriorityReview=age+40;
            var current=playerBrain.goal();
            boolean interruptible=current==PresencePlayerBrain.Goal.EXPLORE||current==PresencePlayerBrain.Goal.REST||
                current==PresencePlayerBrain.Goal.OBSERVE_MOB;
            if(interruptible){
                var choice=priorityChoice(level,current);
                if(priorities.shouldSwitch(current,choice.goal(),age,true)){
                    priorities.switched(current,choice.goal(),age);selected=choice;
                    OtherPresenceConfig.log("DPS SWITCH "+current+" -> "+choice.goal()+" "+priorities.status());
                    // A voluntary change of intention is neither a failure nor a success.
                    playerBrain.interrupt();cancelWood(level);woodPath=null;exploreTarget=null;visualGuide=null;leisureTarget=null;
                    resourceTarget=null;foodTarget=null;getNavigation().stop();lastResult="priority_switch";
                }
            }
        }
        if(playerBrain.goal()==PresencePlayerBrain.Goal.NONE){
            if(!playerBrain.ready(age)){planPhase="reflect";return;}
            var choice=selected==null?priorityChoice(level,PresencePlayerBrain.Goal.NONE):selected;
            // Stations are worksite infrastructure. Never break them between choosing and dispatching a dependency.
            if(solo)survival.portable.settle(this,level,age);
            var stock=choice.stock();
            int logs=stock.logs(),planks=stock.planks(),sticks=stock.sticks(),stone=stock.stone();
            boolean pick=choice.pick();
            var drop=choice.drop();var crop=choice.crop();
            var nearbyMob=choice.nearbyMob();var huntMob=choice.huntMob();
            var goal=choice.goal();
            strategicObjective=PresenceStrategy.objective(stock);
            ironTask=choice.ironTask();
            leisureTarget=goal==PresencePlayerBrain.Goal.HUNT?huntMob:goal==PresencePlayerBrain.Goal.OBSERVE_MOB?nearbyMob:null;
            leisureUntil=age+(solo&&goal==PresencePlayerBrain.Goal.REST?20:60+freeChoiceRandom.nextInt(100));
            stationMoves=0;
            if(goal==PresencePlayerBrain.Goal.FOOD){foodTarget=crop;resourceProgress=position();resourceProgressAge=age;}
            if(solo){var mem=PresenceMemory.get(level);if(mem.spatial().plan(strategicObjective.name(),goal.name(),PresenceStrategy.ironRequired(strategicObjective,stock),stock.iron()+stock.rawIron()))mem.setDirty();}
            if(!solo)playerBrain.start(goal,age);nextPriorityReview=age+40;cancelWood(level);woodPath=null;exploreTarget=null;getNavigation().stop();
            if(goal==PresencePlayerBrain.Goal.COLLECT){resourceTarget=drop;resourceProgress=position();resourceProgressAge=age;}
            resetMinePlan();caveTarget=null;exploredLegs=0;caveLegs=frontierPass=0;caveFrontiers.clear();
            if(goal==PresencePlayerBrain.Goal.MINE)nextCaveSearch=age;
            if(goal==PresencePlayerBrain.Goal.MINE){
                autonomousMining=true;
                seekingDiamond=solo&&choice.step()==PresenceKnowledge.DIAMOND;
                seekingCoal=solo&&choice.step()==PresenceKnowledge.COAL;
                seekingIron=!seekingCoal&&!seekingDiamond&&(ironTask==PresenceIronPlan.Task.IRON||ironTask==PresenceIronPlan.Task.NONE&&solo&&stock.pick()>=2&&PresenceStrategy.missingIron(strategicObjective,stock)>0&&stone>=8);
                seekingStone=!seekingCoal&&!oreTrip()&&(ironTask==PresenceIronPlan.Task.STONE||stone<12);
                mineStartStock=mineStock();mineTargetStock=seekingIron?mineStartStock+Math.min(8,Math.max(1,PresenceStrategy.missingIron(strategicObjective,stock))):ironTask==PresenceIronPlan.Task.STONE?Math.max(8,mineStartStock+1):PresenceActionRules.mineTarget(seekingStone,mineStartStock);
                if(ironTask==PresenceIronPlan.Task.STONE&&stock.pick()<2)mineTargetStock=3;
                if(seekingIron)mineTargetStock=PresenceKnowledge.nextIronCost(stock,survival.nextArmorCost(this,inventory));
                if(seekingDiamond)mineTargetStock=mineStartStock+Math.max(1,(stock.pick()<4||stock.axe()<4?3:2)-mineStartStock);
                if(seekingCoal)mineTargetStock=mineStartStock+2;
                woodProbeAt=age;
            }
            if(solo){
                var memory=PresenceMemory.get(level);
                autonomy.start(choice.plan(),choice.step());
                cognition.begin(age,level.dimension().location().toString(),choice.plan(),goal,choice.step(),measuredStock(goal),memory.experience());
                memory.setDirty();
            }
            workDone=0;workOrigin=blockPosition();initialLogs=logs;awaitingLogs=false;
            workBatch=goal==PresencePlayerBrain.Goal.WOOD?(logs<3?3:2):goal==PresencePlayerBrain.Goal.MINE?(stone<8?4:2):1;
            if(solo&&goal==PresencePlayerBrain.Goal.WOOD)workBatch=ironTask==PresenceIronPlan.Task.WOOD?Math.min(workBatch,2):workBatch;
            if(goal==PresencePlayerBrain.Goal.WOOD)woodProbeAt=age;
            if(goal==PresencePlayerBrain.Goal.EXPLORE){curiosity.nextDecision=age;lastResult="explore_planning";
                if(solo&&choice.plan()!=null&&choice.plan().next()==PresenceKnowledge.SCOUT)visualApproachAt=age+200;
            }
            OtherPresenceConfig.log("PLAYER PLAN "+goal+" logs="+logs+" planks="+planks+" sticks="+sticks+" stone="+stone+" pick="+pick+" policy=worksite-focus-v8 step="+choice.step()+" chain="+(choice.plan()==null?"guided":choice.plan().steps())+" rawIron="+stock.rawIron()+" iron="+stock.iron()+" torches="+torchSupply());
            if(solo&&instruction==PresenceTraining.Intent.FREE&&tryExternalLease(level,choice.step()))return;
        }
        switch(playerBrain.goal()){
            case COLLECT -> {
                planPhase="collect";
                if(resourceTarget==null||!resourceTarget.isAlive()){
                    lastResult="resource_gone";endPlayerGoal(level,false);return;
                }
                if(!perceives(resourceTarget)&&!touchingDrop(resourceTarget)){endPlayerGoal(level,false);return;}
                int result=pursueDrop(level,resourceTarget);
                if(result!=0){lastResult=result>0?"collected":"drop_unreachable";endPlayerGoal(level,result>0);}
            }
            case FOOD -> {
                if(solo&&(cognition.step()==PresenceKnowledge.SEEDS||cognition.step()==PresenceKnowledge.SOW)){
                    planPhase=cognition.step()==PresenceKnowledge.SEEDS?"gather_seeds":"plant_wheat";
                    int result=farm.tick(this,level,age,cognition.step());
                    if(result!=0){lastResult=result>0?planPhase+"_done":"farm_unavailable";endPlayerGoal(level,result>0);}
                    return;
                }
                planPhase="harvest_food";
                if(foodTarget==null||!survival.ripeFood(level,foodTarget)||!visibleBlock(level,foodTarget)){endPlayerGoal(level,false);return;}
                if(distanceToSqr(Vec3.atCenterOf(foodTarget))<=6.25){boolean ok=survival.harvestFood(this,level,inventory,foodTarget);if(!ok&&aimPending)return;lastResult=ok?"food_harvested":"food_unavailable";endPlayerGoal(level,ok);return;}
                if(position().distanceToSqr(resourceProgress)>.16){resourceProgress=position();resourceProgressAge=age;}
                if(age-resourceProgressAge>80){endPlayerGoal(level,false);return;}
                if(age%15==0||getNavigation().isDone()){
                    for(var dir:net.minecraft.core.Direction.Plane.HORIZONTAL){
                        var stand=foodTarget.relative(dir);
                        if(!OtherPresenceEvents.validGround(level,stand))continue;
                        var path=getNavigation().createPath(stand,0);
                        if(path!=null&&path.canReach()&&getNavigation().moveTo(path,.85))break;
                    }
                }
                lookAtPoint(Vec3.atCenterOf(foodTarget));
            }
            case MINE -> {
                // A visible coal task must not inherit the iron expedition controller.
                if(seekingCoal){
                    if(mineStock()>=mineTargetStock){lastResult="coal_target_met";endPlayerGoal(level,true);return;}
                    if(woodTarget==null&&age<woodProbeAt)return;
                    if(!workWood(level)){lastResult=mineStock()>mineStartStock?"coal_partial":"coal_unreachable";endPlayerGoal(level,mineStock()>mineStartStock);return;}
                    if(woodTarget==null)woodProbeAt=age+10;
                    return;
                }
                if(oreTrip()&&!mineReturnTrail.isEmpty()&&torchSupply()<4&&survival.craftLight(this,level,inventory)){
                    planPhase="replenish_expedition_light";return;
                }
                var reason=PresenceExpedition.stop(mineStock(),mineTargetStock,!mineReturnTrail.isEmpty(),
                    oreTrip(),torchSupply(),survival.hunger(),getHealth()/getMaxHealth());
                if(reason!=null){
                    lastResult=reason;endPlayerGoal(level,mineStock()>=mineTargetStock);return;
                }
                if(solo&&seekingIron&&woodTarget==null&&stairFoot==null&&caveTarget==null&&activeSite==null&&priorityOre!=null&&age<priorityOreUntil&&age>=woodProbeAt){
                    if(observedIron(level)&&workWood(level))return;
                    priorityOre=null;
                }
                if(solo&&woodTarget==null&&stairFoot==null&&caveTarget==null){
                    if(resumeSite!=null){if(resumeMine(level))return;}
                    else if(activeSite==null&&!siteChecked){
                        if(oreTrip()?surveyEntrance(level):resumeMine(level))return;
                    }
                }
                if(caveTarget!=null){
                    // Forecast the next fork without interrupting the current path.
                    if(age%20==0)preferReturn(level);
                    if(approachCave(level))return;
                    if(caveTarget!=null){recentCaves.put(caveTarget.immutable(),age+1200);caveTarget=null;}
                    getNavigation().stop();
                    if(beginStair(level))return;
                    lastResult="cave_route_failed";endPlayerGoal(level,mineStock()>mineStartStock);return;
                }
                if(stairFoot!=null){
                    int result=tickStair(level);
                    if(result<0){
                        if(retryStair(level))return;
                        OtherPresenceConfig.log("MINE staircase exhausted reason="+lastResult);
                        lastResult="mine_stair_blocked";endPlayerGoal(level,mineStock()>mineStartStock);
                    }
                    return;
                }
                if(woodTarget==null&&age<woodProbeAt)return;
                if(frontierPass>0||!workWood(level)){
                    if(solo&&activeSite==null&&approachCave(level))return;
                    if(!mineReturnTrail.isEmpty()&&stairDepth==0&&mineEntrance==null){
                        if(caveLegs<16&&mineReturnTrail.size()<42&&torchSupply()>=2){
                            if(age<nextCaveSearch){planPhase="survey_cave";return;}
                            if(preferReturn(level)){
                                boolean partial=mineStock()>mineStartStock;
                                lastResult=partial?"return_partial_yield":"cave_resources_exhausted";
                                endPlayerGoal(level,partial);return;
                            }
                            if(approachCave(level,true))return;
                            if(++frontierPass<6){nextCaveSearch=age+4;woodProbeAt=nextCaveSearch;planPhase="survey_cave";return;}
                        }
                        lastResult="cave_resources_exhausted";endPlayerGoal(level,mineStock()>mineStartStock);return;
                    }
                    if(beginStair(level))return;
                    lastResult="mine_no_viable_resource";endPlayerGoal(level,mineStock()>mineStartStock);return;
                }
                if(woodTarget==null){woodProbeAt=age+8;planPhase="continue_mining";}
            }
            case WOOD -> {
                // Breaking timber is not acquisition. DROPS owns the body before this check.
                if(awaitingLogs){
                    awaitingLogs=false;
                    int gained=measuredStock(PresencePlayerBrain.Goal.WOOD)-initialLogs;
                    boolean collected=gained>workDone;
                    workDone=Math.max(0,gained);
                    if(!collected||workDone>=workBatch||workOrigin.distSqr(blockPosition())>256){
                        lastResult=collected?"logs_acquired":"logs_not_recovered";
                        endPlayerGoal(level,workDone>0);return;
                    }
                }
                if(woodTarget==null&&age<woodProbeAt)return;
                if(!workWood(level)){endPlayerGoal(level,workDone>0);return;}
                if(woodTarget==null){awaitingLogs=true;woodProbeAt=age+8;planPhase="verify_gathering";}
            }
            case CRAFT -> {
                planPhase="craft";
                var step=solo?cognition.step():PresenceKnowledge.OTHER;
                boolean bench=step.bench()||step==PresenceKnowledge.OTHER&&survival.needsTableForCraft(this,level,inventory);
                if(bench&&!survival.hasCraftingTable(this,level)&&survival.knowsCraftingTable(this,level)){
                    planPhase="return_to_crafting_table";
                    if(age%15==0||getNavigation().isDone()){if(!survival.approachCraftingTable(this,level)){lastResult="table_route_unavailable";endPlayerGoal(level,false);}}
                    return;
                }
                if(bench&&!survival.hasCraftingTable(this,level)){lastResult="craft_station_lost";endPlayerGoal(level,false);return;}
                boolean ok=survival.craftStep(this,level,inventory,step);
                if(!ok&&aimPending)return;lastResult=ok?"crafted":"craft_unavailable";endPlayerGoal(level,ok);
            }
            case FURNACE -> {
                if(solo&&exploreTarget!=null){explore(level);return;}
                planPhase="place_furnace";boolean ok=survival.placeFurnace(this,level,inventory);if(!ok&&aimPending)return;
                if(!ok&&solo&&relocateStation(level))return;
                lastResult=ok?"furnace_placed":"furnace_unavailable";endPlayerGoal(level,ok);
            }
            case SMELT -> {
                planPhase="smelt";int result=survival.smelt(this,level,inventory,solo?cognition.step():PresenceKnowledge.OTHER);if(result!=0){lastResult=result>0?"smelted":"smelt_unavailable";endPlayerGoal(level,result>0);}
            }
            case STATION -> {
                if(solo&&exploreTarget!=null){explore(level);return;}
                planPhase="place_station";boolean ok=survival.placeCraftingTable(this,level,inventory);
                if(!ok&&aimPending)return;
                if(!ok&&solo&&relocateStation(level))return;
                lastResult=ok?"station_placed":"station_unavailable";endPlayerGoal(level,ok);
            }
            case BUILD -> {
                if(solo&&houseProject.wantsWork(this,level,age)){
                    planPhase="build_home";int result=houseProject.tick(this,level,age);
                    if(result!=0){lastResult=result>0?"house_progress":"house_waiting";endPlayerGoal(level,result>0);}
                }else if(solo){lastResult="no_valid_house_project";endPlayerGoal(level,false);}
                else{planPhase="free_build";boolean ok=placePracticeBlock(level);if(!ok&&aimPending)return;lastResult=ok?"built":"build_unavailable";endPlayerGoal(level,ok);}
            }
            case STORE -> {
                planPhase="free_store";boolean ok=survival.deposit(this,level,inventory);if(!ok&&aimPending)return;lastResult=ok?"stored":"storage_unavailable";endPlayerGoal(level,ok);
            }
            case OBSERVE_MOB -> {
                planPhase="observe_mob";
                if(leisureTarget==null||!leisureTarget.isAlive()||distanceToSqr(leisureTarget)>196||!perceives(leisureTarget)){endPlayerGoal(level,false);return;}
                lookAtPoint(leisureTarget.getEyePosition());
                if(distanceToSqr(leisureTarget)>16){if(age%15==0||getNavigation().isDone())getNavigation().moveTo(leisureTarget,.75);}
                else getNavigation().stop();
                if(age>=leisureUntil){lastResult="mob_observed";endPlayerGoal(level,true);}
            }
            case HUNT -> {
                planPhase="free_mob_combat";
                int result=survival.leisureCombat(this,level,inventory,leisureTarget);
                if(result!=0){lastResult=result>0?"mob_encounter_completed":"mob_encounter_ended";endPlayerGoal(level,result>0);}
            }
            case REST -> {
                planPhase="free_rest";getNavigation().stop();
                if(age>=leisureUntil){lastResult="rested";endPlayerGoal(level,true);}
                else if(solo&&p!=null&&!p.isSpectator()&&age>=nextNaturalGesture&&distanceToSqr(p)<9&&perceives(p)){
                    nextNaturalGesture=age+1200+freeChoiceRandom.nextInt(1200);
                    if(freeChoiceRandom.nextInt(3)==0){lookAtPoint(p.getEyePosition());swing(net.minecraft.world.InteractionHand.MAIN_HAND);}
                }
            }
            case EXPLORE -> {
                boolean had=exploreTarget!=null;
                explore(level);
                if(had&&exploreTarget==null)endPlayerGoal(level,lastResult.equals("explore_arrived"));else if(!had&&exploreTarget==null&&lastResult.equals("explore_no_route"))endPlayerGoal(level,false);
            }
            case NONE -> {}
        }
    }
    // Bounded native encounters: observation and learned imitation, not a survival planner.
    private void psychologicalTick(ServerLevel level,ServerPlayer p){
        if(p==null)return;
        if(directlySeen(p)||distanceToSqr(p)<64){
            cancelWood(level);
            planPhase="psychological_retreat";
            curiosity.action=PresenceCuriosity.Action.RETREAT;
            curiosity.nextDecision=age+100;
            if(getNavigation().isDone()&&age%20==0)moveHidden(level);
            return;
        }
        if(PursuerAdaptation.day(level)<7){
            planPhase="psychological_watch";
            if(hasLineOfSight(p))lookAtPoint(p.getEyePosition());
            if(age%100==0&&getNavigation().isDone()&&!hasLineOfSight(p))moveHidden(level);
            return;
        }
        curiosityTick(level,p);
    }

    private void curiosityTick(ServerLevel level,ServerPlayer p){
        boolean seen=directlySeen(p);
        var memory=PresenceMemory.get(level);
        int knowledge=memory.activityKnowledge(subject,"wood_break_seen")+memory.activityKnowledge(subject,"wood_break_practiced");
        curiosity.tick(seen,distanceTo(p),knowledge,age);
        if(curiosity.action==PresenceCuriosity.Action.IMITATE&&woodTarget!=null){
            if(!workWood(level)){curiosity.result(false);curiosity.action=PresenceCuriosity.Action.WATCH;curiosity.nextDecision=age+50;}
            return;
        }
        if(curiosity.action==PresenceCuriosity.Action.EXPLORE&&exploreTarget!=null){explore(level);return;}
        if(age>=curiosity.nextDecision){
            var old=curiosity.action;
            boolean ready=knowledge>0&&age>=woodRetry&&chooseWood(level);
            curiosity.decide(random.nextDouble()*6.28,ready,knowledge,seen&&!training);
            curiosity.nextDecision=age+100+random.nextInt(100);
            if(curiosity.action!=PresenceCuriosity.Action.IMITATE){cancelWood(level);woodPath=null;}
            if(old!=curiosity.action){
                getNavigation().stop();exploreTarget=null;actionStarted=age;
                OtherPresenceConfig.log("DECISION "+old+" -> "+curiosity.action+" wood="+knowledge+" feasible="+ready);
            }
        }
        switch(curiosity.action){
            case WATCH -> {planPhase="watch";if(hasLineOfSight(p)&&age%40<24)lookAtPoint(p.getEyePosition());}
            case REST -> {planPhase="rest";getNavigation().stop();}
            case EXPLORE -> explore(level);
            case RETREAT -> {planPhase="retreat";if(getNavigation().isDone()&&age%20==0)moveHidden(level);}
            case IMITATE -> {if(!workWood(level)){curiosity.result(false);curiosity.action=PresenceCuriosity.Action.WATCH;curiosity.nextDecision=age+50;}}
        }
    }

    private Vec3 lastObserved;
    private int lastObservedAge=-100;
    public OtherPresenceEntity(EntityType<? extends OtherPresenceEntity> type,Level level){super(type,level);setPersistenceRequired();
        lookControl=new net.minecraft.world.entity.ai.control.LookControl(this){
            @Override public void tick(){if(!externalEnabled()&&!playerTurn())super.tick();}
        };
        moveControl=new PresenceMoveControl(this);
        jumpControl=new net.minecraft.world.entity.ai.control.JumpControl(this){
            @Override public void tick(){if(!externalEnabled())super.tick();}
        };
        if(getNavigation() instanceof net.minecraft.world.entity.ai.navigation.GroundPathNavigation nav){nav.setCanOpenDoors(true);nav.setCanFloat(true);}}
    public static AttributeSupplier.Builder attributes(){return PathfinderMob.createMobAttributes().add(Attributes.MAX_HEALTH,20).add(Attributes.MOVEMENT_SPEED,0.25).add(Attributes.FOLLOW_RANGE,40).add(Attributes.ATTACK_DAMAGE,2);}
    @Override protected void registerGoals(){
        goalSelector.addGoal(0,new net.minecraft.world.entity.ai.goal.FloatGoal(this));
        if(getNavigation() instanceof net.minecraft.world.entity.ai.navigation.GroundPathNavigation nav){
            nav.setCanOpenDoors(true);
            goalSelector.addGoal(1,new net.minecraft.world.entity.ai.goal.OpenDoorGoal(this,true){
                @Override public boolean canUse(){return !externalEnabled()&&soloActive()&&super.canUse();}
                @Override public boolean canContinueToUse(){return !externalEnabled()&&soloActive()&&super.canContinueToUse();}
            });
        }
    }
    // Player-like traversal: small or crowded mobs must not body-block this
    // experiment. Blocks, physical hitboxes, damage and combat knockback remain.
    @Override public boolean isPushable(){return !playerTurn()&&super.isPushable();}
    @Override public void push(net.minecraft.world.entity.Entity other){
        if(!playerTurn())super.push(other);
    }
    @Override public boolean hurt(net.minecraft.world.damagesource.DamageSource source,float amount){
        boolean applied=super.hurt(source,amount);
        if(applied&&trainingActive()&&source.getEntity() instanceof ServerPlayer attacker&&!attacker.isCreative()&&!attacker.isSpectator())
            temperament.provoked(attacker.getUUID(),age);
        return applied;
    }
    @Override public boolean shouldBeSaved(){return false;}
    void flushCarried(){
        if(inventoryRestored&&level() instanceof ServerLevel l)PresenceMemory.get(l).storeInventory(externalEnabled()?external.snapshot():inventory,this);
    }
    @Override public void die(net.minecraft.world.damagesource.DamageSource source){
        if((externalEnabled()||external.hasController())&&level() instanceof ServerLevel l)stopExternal(l,true);
        if(inventoryRestored&&level() instanceof ServerLevel l){
            // Death is different from a manifestation ending; do not resurrect dropped equipment.
            if(l.getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_DOMOBLOOT)){
                for(int i=0;i<inventory.getContainerSize();i++){var stack=inventory.getItem(i);if(!stack.isEmpty())spawnAtLocation(stack.copy());}
            }
            inventory.clearContent();PresenceMemory.get(l).clearInventory();inventoryRestored=false;
        }
        super.die(source);
    }
    void configure(ServerPlayer p,PresenceRules.Mode m,int ticks,Path path){subject=p.getUUID();mode=m;lifetime=ticks;passingPath=path;}
    void configureAmbient(ServerPlayer p){
        configure(p,PresenceRules.Mode.CURIOSITY,Integer.MAX_VALUE,null);
        ambientPresence=true;getEntityData().set(PLAYER_TURN,true);alignPlayerYaw();
    }
    private OtherManifestations.Scene manifestationScene;
    private int sceneAge,sceneOutsideTicks,glimpseLifetime;
    private boolean sceneActionDone;
    void configureManifestation(ServerPlayer player,OtherManifestations.Scene scene){
        configure(player,PresenceRules.Mode.WATCHER,600,null);
        ambientPresence=true;manifestationScene=scene;getEntityData().set(PERIPHERAL_SCENE,true);
        glimpseLifetime=scene.profile().passive()?40+random.nextInt(61):scene.profile()==OtherManifestations.Profile.WATCHER?DreadRules.glimpseDuration(random::nextInt):scene.profile().duration();
        var tool=scene.profile().tool();
        if(tool!=null){
            var slot=net.minecraft.world.entity.EquipmentSlot.MAINHAND;
            setItemSlot(slot,new net.minecraft.world.item.ItemStack(tool));
            setDropChance(slot,0f);
        }
        setCanPickUpLoot(false);
    }
    String manifestationProfile(){return manifestationScene==null?"legacy":manifestationScene.profile().name();}
    boolean specializedManifestation(){return manifestationScene!=null;}
    boolean nearMissFor(ServerPlayer p){return manifestationScene!=null&&manifestationScene.profile().nearMiss()&&p.getUUID().equals(subject);}
    private void manifestationTick(ServerLevel level,ServerPlayer player){
        if(player==null||player.isCreative()||player.isSleeping()||player.distanceToSqr(this)>80*80||BlackoutEvents.eventActive()||!ManifestationController.free()){discard();return;}
        // The very first tick of a direct glance ends the scene, before work or movement.
        for(var viewer:level.players()){
            if(!viewer.isAlive()||viewer.isSpectator())continue;
            Vec3 delta=getEyePosition().subtract(viewer.getEyePosition());
            if(delta.lengthSqr()<64*64&&PresenceRules.manifestationDirect(delta.normalize().dot(viewer.getLookAngle()))
                    &&viewer.hasLineOfSight(this)){
                OtherPresenceConfig.log("MANIFESTATION perceived "+manifestationProfile());
                discard();return;
            }
        }
        sceneAge++;age++;
        if(OtherManifestations.peripheralView(level,player,position()))sceneOutsideTicks=0;
        else if(++sceneOutsideTicks>=8){discard();return;}
        if(!manifestationScene.profile().passive()&&sceneAge%20==0&&hasLineOfSight(player))
            PresenceMemory.get(level).observe(this,player,PresenceRules.mayLearn(PursuerAdaptation.day(level)));
        var scene=manifestationScene;
        boolean work=scene.profile().leavesTrace();
        if(scene.profile().passive()){
            Vec3 end=Vec3.atBottomCenterOf(scene.target());
            if(sceneAge==1){rotatePlayer(end);if(scene.profile()==OtherManifestations.Profile.PASSIVE_WALK&&!getNavigation().moveTo(end.x,end.y,end.z,.75)){discard();return;}}
            if(scene.profile()==OtherManifestations.Profile.PASSIVE_STILL)getNavigation().stop();
            else if(distanceToSqr(end)<.65||sceneAge>=8&&getNavigation().isDone()){discard();return;}
        }else if(scene.profile().nearMiss()){
            Vec3 end=Vec3.atBottomCenterOf(scene.target());
            if(sceneAge==1){rotatePlayer(end);if(!getNavigation().moveTo(end.x,end.y,end.z,1.15)){discard();return;}}
            if(distanceToSqr(end)<.65||sceneAge>=4&&getNavigation().isDone()){discard();return;}
        }else if(work&&!sceneActionDone){
            getNavigation().stop();
            Vec3 target=Vec3.atCenterOf(scene.target());
            rotatePlayer(target);
            if(sceneAge>=15&&sceneAge%12==0)swingBlock();
            if(sceneAge>=55){
                OtherManifestations.completeScene(level,this,scene);
                sceneActionDone=true;
            }
        }else if(scene.profile()==OtherManifestations.Profile.EXPLORER){
            if(sceneAge%40==1&&getNavigation().isDone()){
                Vec3 spot=DefaultRandomPos.getPos(this,6,2);
                if(spot!=null&&OtherPresenceEvents.validGround(level,BlockPos.containing(spot)))getNavigation().moveTo(spot.x,spot.y,spot.z,.85);
            }
        }else if(hasLineOfSight(player)&&getNavigation().isDone()){
            rotatePlayer(player.getEyePosition());
        }
        if(sceneAge>=glimpseLifetime||player.distanceToSqr(this)<16||isInLava()||isInWater()){
            discard();
        }
    }
    boolean ambientPresence(){return ambientPresence;}
    private boolean ambientDirectlySeen(ServerLevel l){
        for(var viewer:l.players())if(viewer.isAlive()&&!viewer.isSpectator()&&directlySeen(viewer))return true;
        return false;
    }
    private boolean ambientRoute(ServerLevel level,ServerPlayer owner,boolean retreat){
        int routes=0;Path fallback=null;
        double current=distanceTo(owner);
        for(int i=0;i<12;i++){
            Vec3 q=DefaultRandomPos.getPos(this,10,3);
            if(q==null||!OtherPresenceEvents.validGround(level,BlockPos.containing(q)))continue;
            double distance=q.distanceTo(owner.position());
            if(distance<PresenceHabits.NEAR||distance>(retreat?56:PresenceHabits.RELOCATE))continue;
            boolean hidden=OtherPresenceEvents.outsideView(level,q,this);
            if(retreat&&current<PresenceHabits.NEAR&&distance<=current)continue;
            if(!hidden&&(!retreat||distance<current+2))continue;
            if(++routes>4)break;
            Path path=getNavigation().createPath(BlockPos.containing(q),0);
            if(path==null||!path.canReach())continue;
            if(!hidden){if(fallback==null)fallback=path;continue;}
            boolean clear=true;
            if(!retreat)for(int k=1;k<path.getNodeCount();k+=2){
                var node=path.getNode(k);
                if(!OtherPresenceEvents.outsideView(level,new Vec3(node.x+.5,node.y,node.z+.5),this)){clear=false;break;}
            }
            if(clear&&getNavigation().moveTo(path,retreat?1.15:.80))return true;
        }
        return fallback!=null&&getNavigation().moveTo(fallback,1.15);
    }
    private void ambientTick(ServerLevel level,ServerPlayer p){
        age++;aimPending=false;
        if(p==null||p.isCreative()){if(inventoryRestored)flushCarried();discard();return;}
        if(!inventoryRestored){PresenceMemory.get(level).restoreInventory(inventory,this);inventoryRestored=true;}
        double distance=distanceTo(p);
        if(distance>PresenceHabits.RELOCATE&&age>=nextAmbientRelocation){
            nextAmbientRelocation=age+100;
            if(OtherPresenceEvents.outsideView(level,position(),this)){
                cancelWood(level);
                if(OtherPresenceEvents.relocateAmbient(p,this)){
                    ambientHabit=null;nextAmbientMove=age+20;distance=distanceTo(p);
                }else if(distance>PresenceHabits.LOST){flushCarried();discard();return;}
            }
        }
        boolean threatened=distance<PresenceHabits.NEAR||ambientDirectlySeen(level);
        if(threatened)ambientRetreatUntil=age+100;
        if(age<ambientRetreatUntil){
            if(ambientHabit!=null){cancelWood(level);getNavigation().stop();ambientHabit=null;}
            planPhase="ambient_retreat";curiosity.action=PresenceCuriosity.Action.RETREAT;
            if(!getNavigation().isDone()&&age>nextAmbientMove+120)getNavigation().stop();
            if(getNavigation().isDone()&&age>=nextAmbientMove){nextAmbientMove=age+20;ambientRoute(level,p,true);}
        }else{
            var memory=PresenceMemory.get(level);
            boolean learned=memory.activityKnowledge(subject,"wood_break_seen")+memory.activityKnowledge(subject,"wood_break_practiced")>0;
            var habit=p.isSleeping()||BlackoutEvents.eventActive()?PresenceHabits.Habit.REST:
                PresenceHabits.at(level.getDayTime(),subject.getMostSignificantBits()^subject.getLeastSignificantBits(),PursuerAdaptation.day(level),learned);
            if(habit!=ambientHabit){
                cancelWood(level);getNavigation().stop();ambientHabit=habit;nextAmbientMove=age;
            }
            planPhase="ambient_"+habit.name().toLowerCase(java.util.Locale.ROOT);
            curiosity.action=switch(habit){case WALK,INSPECT->PresenceCuriosity.Action.EXPLORE;case WATCH->PresenceCuriosity.Action.WATCH;case REST->PresenceCuriosity.Action.REST;case IMITATE->PresenceCuriosity.Action.IMITATE;};
            if(habit!=PresenceHabits.Habit.IMITATE&&!getNavigation().isDone()&&age>nextAmbientMove+120)getNavigation().stop();
            switch(habit){
                case WALK,INSPECT -> {
                    if(getNavigation().isDone()&&age>=nextAmbientMove){
                        nextAmbientMove=age+60+random.nextInt(80);
                        if(habit==PresenceHabits.Habit.INSPECT&&random.nextBoolean()){
                            // Look at ordinary terrain rather than tracking the player every time.
                            double a=random.nextDouble()*Math.PI*2;
                            lookAtPoint(position().add(Math.cos(a)*4,.7,Math.sin(a)*4));
                        }else ambientRoute(level,p,false);
                    }
                }
                case WATCH -> {
                    if(!p.isSleeping()&&visibleTo(p)&&distance<40&&age%40<20){
                        lookAtPoint(p.getEyePosition());
                        if(age%20==0)memory.observe(this,p,PresenceRules.mayLearn(PursuerAdaptation.day(level)));
                    }else if(getNavigation().isDone()&&age>=nextAmbientMove){nextAmbientMove=age+80;ambientRoute(level,p,false);}
                }
                case REST -> {getNavigation().stop();}
                case IMITATE -> {
                    if(!OtherPresenceEvents.outsideView(level,position(),this)){cancelWood(level);getNavigation().stop();}
                    else if(age>=nextAmbientMove||woodTarget!=null){
                        if(!workWood(level)){cancelWood(level);nextAmbientMove=age+160;}
                    }
                }
            }
            // Learn only from actions actually seen, and only during occasional attention.
            if(habit!=PresenceHabits.Habit.REST&&habit!=PresenceHabits.Habit.IMITATE&&age%80==0&&visibleTo(p))
                memory.observe(this,p,PresenceRules.mayLearn(PursuerAdaptation.day(level)));
        }
        updateLocomotion(level,p);updateAttention();
        if(ambientHabit==PresenceHabits.Habit.IMITATE&&age%10==0)pickupNearby(level);
        if(age%100==0)flushCarried();
    }
    public void requestExit(){if(!exiting){if((externalEnabled()||external.hasController())&&level() instanceof ServerLevel l)stopExternal(l,true);expedition.reset();exiting=true;setSprinting(false);setShiftKeyDown(false);getNavigation().stop();if(level() instanceof ServerLevel l)cancelWood(l);}}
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
    private void stopInputs(){
        getNavigation().stop();
        if(getMoveControl() instanceof PresenceMoveControl move)move.clearInput();
        gazeUntil=0;
    }
    private void interruptMotion(ServerLevel l){
        expedition.reset();
        traversal.cancel(this);engineering.cancel(this,l);recovery.cancel(this,l);stopInputs();
    }
    private void pauseWork(ServerLevel l){
        survival.portable.pause(this,l);
        playerBrain.suspend(age);
        if(woodTarget!=null)l.destroyBlockProgress(getId(),woodTarget,-1);
        if(brushTarget!=null)l.destroyBlockProgress(getId(),brushTarget,-1);
        breakTicks=brushTicks=0;breakingState=null;woodPath=null;
    }
    private void resumeWork(){
        int elapsed=playerBrain.resume(age);
        if(elapsed==0)return;
        // Keep the purpose. Revalidate the actual resource and rebuild paths from the current body.
        planDeadline+=elapsed;stairStarted+=elapsed;leisureUntil+=elapsed;
        progressAge=caveProgressAge=resumeSince=resourceProgressAge=age;
        nextRoute=caveRouteAt=resumeRetry=stairRouteAt=age;
        progressOrigin=resumeProgress=resourceProgress=position();
        if(exploreTarget!=null&&getNavigation().isDone()){
            exploreTarget=null;curiosity.nextDecision=age;
        }
        nextPriorityReview=age+40;
    }
    private final PresenceWaterTravel waterTravel=new PresenceWaterTravel();
    private void trainingTick(ServerLevel l,ServerPlayer p){
        if(!visionDark&&!isInWater())lastLitPosition=blockPosition().immutable();
        boolean guided=instruction!=PresenceTraining.Intent.FREE&&p!=null;
        boolean danger=!guided&&survival.needsControl(this,l,inventory);
        boolean response=angerResponding||temperament.anger().target(age)!=null;
        boolean recoveryReady=!guided&&!danger&&!response&&!traversal.active()&&!engineering.active()
            &&recovery.wantsControl(this,l,age);
        boolean gesture=!survival.portable.busy()&&temperament.wantsGesture(age)&&!ironExpedition()&&switch(playerBrain.goal()){
            case NONE,EXPLORE,REST,OBSERVE_MOB -> true;
            default -> false;
        };
        var input=new PresenceControl.Inputs(guided,danger,response,traversal.active(),engineering.active(),
            recoveryReady,visionDark,dropOrigin!=null,gesture,mineReturning);
        var next=PresenceControl.select(input);
        if(!isInWater())waterTravel.reset();
        if(!guided&&!danger&&!response&&!traversal.active()&&!engineering.active()&&waterTravel.needs(this))next=PresenceControl.Owner.WATER;
        var previous=control.owner();
        boolean changed=control.claim(age,next);
        if(changed){
            if(next==PresenceControl.Owner.SURVIVAL||next==PresenceControl.Owner.RESPONSE||next==PresenceControl.Owner.GUIDED)
                interruptMotion(l);
            else if(next!=PresenceControl.Owner.ENGINEERING&&next!=PresenceControl.Owner.TRAVERSAL
                    &&next!=PresenceControl.Owner.RECOVERY&&!(previous==PresenceControl.Owner.LIGHT&&mineReturning))
                stopInputs();
            if(next!=PresenceControl.Owner.WORK)pauseWork(l);
            if(previous==PresenceControl.Owner.SURVIVAL||previous==PresenceControl.Owner.RESPONSE
                    ||previous==PresenceControl.Owner.ENGINEERING||previous==PresenceControl.Owner.TRAVERSAL){
                mineReturnProgressAge=age;mineExitWaypoint=null;homeProgressAge=age;
            }
        }
        switch(next){
            case GUIDED -> guidedTick(l,p);
            case SURVIVAL -> {survival.autonomous(this,l,inventory,p,age,true);planPhase="survival";}
            case RESPONSE -> angerTick(l);
            case WATER -> {waterTravel.tick(this,l,age);planPhase="swim_to_shore";}
            case TRAVERSAL -> {traversal.tick(this,l,age);planPhase="terrain_traversal";}
            case ENGINEERING -> {engineering.tick(this,l,age);planPhase="engineering";}
            case RECOVERY -> {recovery.tick(this,l,age);planPhase="escape_terrain";}
            case LIGHT -> {
                if(!manageDarkness(l)&&getNavigation().isDone())planPhase="too_dark";
            }
            case DROPS -> collectBrokenDrops(l);
            case GESTURE -> {temperament.gesture(this,age,true);planPhase="gesture";}
            case RETURN -> {if(!returnFromMine(l)&&mineReturning)planPhase="mine_exit_blocked";}
            case WORK -> {
                resumeWork();
                if(hybridBrush!=null){
                    if(age<hybridBrushUntil&&l.hasChunkAt(hybridBrush)&&!l.isEmptyBlock(hybridBrush)&&clearBrushAt(l,hybridBrush,hybridBrush))return;
                    if(brushTarget!=null)l.destroyBlockProgress(getId(),brushTarget,-1);
                    brushTarget=null;brushTicks=0;hybridBrush=null;
                }
                if(!solo&&p!=null&&distanceToSqr(p)>48*48&&!regrouping){
                    regrouping=true;playerBrain.interrupt();autonomousMining=false;resourceTarget=null;
                    cancelWood(l);exploreTarget=null;stopInputs();
                }
                if(regrouping&&(solo||p==null||distanceToSqr(p)<12*12)){
                    regrouping=false;stopInputs();curiosity.action=PresenceCuriosity.Action.WATCH;curiosity.nextDecision=age+40;
                }
                if(regrouping){planPhase="regroup";if(age%20==0)getNavigation().moveTo(p,1.1);}
                else if(!tryProgression(l))playerTick(l,p);
            }
        }
        // Ownership may have changed during WORK. Do not let native inventory
        // or equipment routines run against the external inventory this tick.
        if(externalEnabled())return;
        if(age%10==0&&!isUsingItem()&&(next==PresenceControl.Owner.WORK||next==PresenceControl.Owner.RETURN)){
            equipObservedTorch(l,p);survival.equipArmor(this,l,inventory);
        }
        if(next==PresenceControl.Owner.WORK||next==PresenceControl.Owner.RETURN||next==PresenceControl.Owner.RECOVERY
                ||next==PresenceControl.Owner.SURVIVAL||next==PresenceControl.Owner.LIGHT)
            superviseProgress(l,next==PresenceControl.Owner.SURVIVAL,next==PresenceControl.Owner.RECOVERY);
        else progressWatch.reset();
    }

    @Override public void tick(){
        super.tick();
        if(externalPresentation())alignExternalBody();
        else if(playerTurn()){
            alignPlayerYaw();
            if(level().isClientSide){yBodyRotO=yRotO;yHeadRotO=yRotO;}
        }
        if(!(level() instanceof ServerLevel level))return;
        if(!ManifestationController.owns(this)){if(externalEnabled()||external.hasController())stopExternal(level,false);discard();return;}
        ServerPlayer p=subject==null?null:level.getServer().getPlayerList().getPlayer(subject);
        spectatorExperiment=training&&p!=null&&p.isSpectator()&&p.level()==level;
        if(p!=null&&(!p.isAlive()||p.level()!=level||p.isSpectator()))p=null;
        if(manifestationScene!=null){manifestationTick(level,p);return;}
        if(ambientPresence){ambientTick(level,p);return;}
        if(!training&&(p==null||p.distanceToSqr(this)>80*80)){flushCarried();discard();return;}
        // Spectators are not an observation subject, but the training body stays alive.
        if(spectatorExperiment&&!solo){solo=true;OtherPresenceConfig.log("TRAINING spectator independent mode enabled");}
        if(p==null&&instruction!=PresenceTraining.Intent.FREE){instruction=PresenceTraining.Intent.FREE;survival.pauseForLesson(this);cancelWood(level);getNavigation().stop();}
        age++;aimPending=false;
        if(mode==PresenceRules.Mode.CURIOSITY&&!exiting){
            if(!inventoryRestored){PresenceMemory.get(level).restoreInventory(inventory,this);inventoryRestored=true;}
            if(externalEnabled()){
                if(training&&solo&&instruction==PresenceTraining.Intent.FREE){
                    if(p!=null&&age%20==0&&perceives(p))PresenceMemory.get(level).observe(this,p,true);
                    temperament.tick(this,level,p,age,!lit(level,BlockPos.containing(getEyePosition())));
                    if(p!=null)observePlayerGait(level,p);
                    if(!hybridNativePriority(level,p)){externalTick(level,p);return;}
                    yieldExternal(level,false,"native_priority");
                }else yieldExternal(level,false,"native_instruction");
            }
            if(p!=null&&age%20==0&&perceives(p))PresenceMemory.get(level).observe(this,p,true);
            if(age%100==0)failedDrops.entrySet().removeIf(x->x.getValue()<=age);
            if(age%10==0&&instruction!=PresenceTraining.Intent.OBSERVE&&dropOrigin==null&&playerBrain.goal()!=PresencePlayerBrain.Goal.COLLECT)pickupNearby(level);
            if(p!=null)survival.observe(this,level,p);
            survival.advanceAge(age,this);
            if(training)survival.combatMaintenance(this,inventory,age);
            if(training){visionDark=!lit(level,BlockPos.containing(getEyePosition()));temperament.tick(this,level,p,age,visionDark);}
            if(training)trainingTick(level,p);
            else {
                if(Boolean.getBoolean("wty.otherSurvivalPlaytest"))psychologicalTick(level,p);
                else if(!survival.autonomous(this,level,inventory,p,age,false))curiosityTick(level,p);
                if(age%10==0)equipObservedTorch(level,p);
            }
            if(externalEnabled()){flushCarried();return;}
            if(p!=null)observePlayerGait(level,p);
            updateLocomotion(level,p);
            if(training&&control.owner()==PresenceControl.Owner.GESTURE)setShiftKeyDown(temperament.crouching(age));
            updateAttention();
            flushCarried();
            if(age%100==0)OtherPresenceConfig.log("STATE "+diagnostics());
            if(!training&&age>=lifetime){cancelWood(level);requestExit();}
            return;
        }
        if(exiting&&woodTarget!=null)cancelWood(level);
        if(mode==PresenceRules.Mode.PERIPHERAL&&!exiting){
            getNavigation().stop();if(directlySeen(p))looked++;else looked=0;
            if(looked>=2){OtherPresenceConfig.log("PERIPHERAL noticed");if(Boolean.getBoolean("wty.otherSurvivalPlaytest"))requestExit();else {discard();return;}}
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
