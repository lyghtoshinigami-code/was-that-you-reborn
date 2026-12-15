package wasthatyou.darkness.events;

import com.player2.playerengine.PlayerEngineController;
import com.player2.playerengine.TaskCatalogue;
import com.player2.playerengine.automaton.api.IBaritone;
import com.player2.playerengine.automaton.api.entity.*;
import com.player2.playerengine.player2api.Character;
import com.player2.playerengine.player2api.manager.ConversationManager;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import com.player2.playerengine.tasks.base.Task;
import com.player2.playerengine.tasks.movement.GetToBlockTask;
import com.player2.playerengine.automaton.api.utils.input.Input;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.*;
import net.minecraft.world.level.GameRules;

/** Experimental, mutually exclusive task owner. No player2 companion or chat integration. */
final class PresenceExternalSurvival {
    private final OtherPresenceEntity body;
    final LivingEntityInventory inventory;
    final LivingEntityInteractionManager interaction;
    final LivingEntityHungerManager hunger=new LivingEntityHungerManager();
    private PlayerEngineController controller;
    private boolean active,finished;
    private boolean leaseDone,leaseSuccess,leaseDisabled;
    private BlockPos leaseDestination;
    private boolean routeSubmitted,routeSettings;
    private boolean savedBreak,savedPlace;
    private long leaseSerial;
    private Item leaseItem;
    private int leaseCount,leaseUntil;
    private BlockPos obstruction;
    private String leaseReason="";
    private int nextStart,deadline,retryAt;
    private Item target;
    private int targetCount=1;
    private final PresenceProgressGuard guard=new PresenceProgressGuard();
    private final PresenceTravelRhythm rhythm=new PresenceTravelRhythm();
    private final Map<BlockPos,Integer> rejected=new HashMap<>();
    private Vec3 progressOrigin;
    private BlockPos lastMining;
    private int bestBreakStage=-1,lastInventoryHash,recoveryUntil,recoveryAttempts,nextGlance,glanceUntil;
    private boolean recovering,recoveryFinished;
    private BlockPos recoverySite;
    private Vec3 glanceTarget;
    private String lastTaskTree="";
    private final java.util.ArrayDeque<BlockPos> trail=new java.util.ArrayDeque<>();
    private BlockPos trappedOrigin;
    private int crouchedSince=-1,escapeFailures;
    private boolean escapingPit;
    private BlockPos lastDryFooting,waterEntry;
    private int wetSince=-1,shoreRetryAt;
    private boolean shoreReturn;
    private final PresenceRuntimeRetry fault=new PresenceRuntimeRetry();
    private String executionStage="inactive";
    private boolean faultSuspended;
    boolean rejected(BlockPos pos,int age){return rejected.getOrDefault(pos,0)>age||body.hybridRejected(pos);}
    void reject(BlockPos pos,int age){
        if(pos==null)return;
        rejected.put(pos.immutable(),age+600);body.hybridReject(pos);
        if(rejected.size()>128)rejected.remove(rejected.keySet().iterator().next());
    }
    private int inventoryEvidence(){
        // Ignore selected hotbar slot and swaps. Only quantity/type changes count.
        int hash=0;
        for(var stack:inventory.main)if(!stack.isEmpty())hash+=31*Item.getId(stack.getItem())*stack.getCount()+stack.getCount();
        for(var stack:inventory.armor)if(!stack.isEmpty())hash+=31*Item.getId(stack.getItem())*stack.getCount()+stack.getCount();
        for(var stack:inventory.offHand)if(!stack.isEmpty())hash+=31*Item.getId(stack.getItem())*stack.getCount()+stack.getCount();
        return hash;
    }
    private void resetEvidence(int age){
        guard.reset(age);progressOrigin=body.position();lastMining=null;bestBreakStage=-1;
        lastInventoryHash=inventoryEvidence();crouchedSince=-1;
    }
    private boolean movementRequested(){
        var input=controller.getBaritone().getInputOverrideHandler();
        return input.isInputForcedDown(Input.MOVE_FORWARD)||input.isInputForcedDown(Input.MOVE_BACK)||
            input.isInputForcedDown(Input.MOVE_LEFT)||input.isInputForcedDown(Input.MOVE_RIGHT)||input.isInputForcedDown(Input.JUMP);
    }
    private BlockPos currentWorksite(){
        if(leaseDestination!=null)return leaseDestination;
        var root=controller.getUserTaskChain().getCurrentTask();
        if(root==null)return null;
        final BlockPos[] result={null};
        root.thisOrChildSatisfies(task->{
            if(task instanceof PresenceProspectTask prospect)result[0]=prospect.currentWorksite();
            else if(task instanceof com.player2.playerengine.tasks.resources.MineAndCollectTask.MineOrCollectTask mining&&mining.miningPos()!=null)result[0]=mining.miningPos();
            return false;
        });
        return result[0];
    }
    private void recordTrail(ServerLevel l){
        var pos=body.blockPosition();
        if(!body.onGround()||!OtherPresenceEvents.validGround(l,pos)||pos.equals(trail.peekLast()))return;
        trail.addLast(pos.immutable());while(trail.size()>48)trail.removeFirst();
    }
    private boolean shoreBudget(ServerLevel l,int age){
        var pos=body.blockPosition();
        if(!body.isInWater()){
            wetSince=-1;waterEntry=null;
            if(body.onGround()&&PresenceLandSurvey.dryFooting(l,pos))lastDryFooting=pos.immutable();
            return false;
        }
        if(wetSince<0){wetSince=age;waterEntry=pos.immutable();}
        if(age<shoreRetryAt||recovering)return false;
        return age-wetSince>=120||waterEntry.distSqr(pos)>=144;
    }
    private void returnToShore(ServerLevel l,int age){
        var pos=body.blockPosition();
        var site=lastDryFooting;
        if(site==null||site.distSqr(pos)>1024||!PresenceLandSurvey.dryFooting(l,site)||rejected(site,age))
            site=PresenceLandSurvey.nearbyShore(l,pos,q->rejected(q,age));
        if(site==null){
            // Do not cancel the only possible swimming route in open water.
            shoreRetryAt=age+100;
            OtherPresenceConfig.log("EXTERNAL SHORE no known dry footing near "+pos);return;
        }
        var old=currentWorksite();if(old!=null&&!old.equals(site))reject(old,age);
        controller.stop();clearPhysicalInputs();target=null;finished=false;
        recoverySite=site;recovering=true;shoreReturn=true;escapingPit=false;
        recoveryFinished=false;recoveryUntil=age+400;
        state="return_to_shore";
        controller.runUserTask(new PresenceEscapeTask(site),()->recoveryFinished=true);
        OtherPresenceConfig.log("EXTERNAL SHORE return from="+pos+" to="+site);
    }
    private boolean openStep(ServerLevel l,BlockPos q,int age){
        if(!l.hasChunkAt(q)||rejected(q,age)||!OtherPresenceEvents.validGround(l,q))return false;
        if(!l.getFluidState(q).isEmpty()||!l.getFluidState(q.above()).isEmpty())return false;
        return l.noCollision(body,body.getBoundingBox().move(Vec3.atBottomCenterOf(q).subtract(body.position())));
    }
    private boolean inPocket(ServerLevel l,int age){
        var origin=body.blockPosition();
        if(body.isInWater()||body.isInLava()||!body.onGround())return false;
        for(var d:Direction.Plane.HORIZONTAL)if(openStep(l,origin.relative(d),age))return false;
        return true;
    }
    private void clearPhysicalInputs(){
        if(controller!=null)controller.getBaritone().getInputOverrideHandler().clearAllKeys();
        rhythm.reset();body.setExternalRelaxed(false);
        body.setShiftKeyDown(false);body.setSprinting(false);body.setJumping(false);
        body.setXxa(0);body.setZza(0);body.setSpeed(0);
        body.setXRot(net.minecraft.util.Mth.clamp(body.getXRot(),-25f,25f));
    }
    private void observeProgress(ServerLevel l,int age){
        if(age%5!=0)return;
        recordTrail(l);
        var chain=controller.getTaskRunner().getCurrentTaskChain();
        if(chain!=null&&!"User Tasks".equals(chain.getName())){
            resetEvidence(age);return;
        }
        // Upstream debug strings can dereference partially initialized subtasks.
        // Class names are sufficient for watchdog classification; do not execute
        // arbitrary task debug methods in the control loop.
        var root=controller.getUserTaskChain().getCurrentTask();
        var names=new java.util.StringJoiner(" > ");
        if(root!=null)root.thisOrChildSatisfies(task->{names.add(task.getClass().getSimpleName());return false;});
        lastTaskTree=names.toString();
        boolean moved=progressOrigin==null||progressOrigin.distanceToSqr(body.position())>=.16;
        if(moved)progressOrigin=body.position();
        int stock=inventoryEvidence();boolean inventoryChanged=stock!=lastInventoryHash;lastInventoryHash=stock;
        BlockPos mining=interaction.isMining()?interaction.getMiningPos():null;
        int stage=interaction.getBlockBreakingProgress();
        boolean miningProgress=false;
        if(mining!=null&&mining.equals(lastMining)&&stage>bestBreakStage){miningProgress=true;bestBreakStage=stage;}
        if(!java.util.Objects.equals(mining,lastMining)){lastMining=mining;bestBreakStage=stage;}
        boolean moving=movementRequested();
        boolean planning=controller.getBaritone().getPathingBehavior().getInProgress().isPresent();
        boolean slowWork=lastTaskTree.substring(lastTaskTree.lastIndexOf(">")+1).toLowerCase(java.util.Locale.ROOT).contains("smelt");
        boolean progress=moved||inventoryChanged||miningProgress;
        boolean crouchedDown=body.isShiftKeyDown()&&body.getXRot()>45;
        if(progress||!crouchedDown)crouchedSince=-1;
        else if(crouchedSince<0)crouchedSince=age;
        boolean trapped=inPocket(l,age);
        var decision=guard.sample(age,progress,moving,planning||slowWork||body.isUsingItem());
        if(decision==PresenceProgressGuard.Decision.RECOVER||
            (crouchedSince>=0&&age-crouchedSince>=(trapped?60:100)&&!body.isUsingItem()&&!slowWork))
            {obstruction=findObstruction(l);finishLease(false,obstruction!=null?"vegetation_blocked":"route_stalled");}
    }
    private BlockPos findObstruction(ServerLevel l){
        var origin=body.blockPosition();
        BlockPos best=null;double distance=Double.MAX_VALUE;
        for(var q:BlockPos.betweenClosed(origin.offset(-1,0,-1),origin.offset(1,2,1))){
            if(!l.hasChunkAt(q))continue;
            var state=l.getBlockState(q);
            if(!state.is(net.minecraft.world.level.block.Blocks.VINE)&&!state.is(net.minecraft.tags.BlockTags.LEAVES)&&
                !state.is(net.minecraft.world.level.block.Blocks.TALL_GRASS)&&!state.is(net.minecraft.world.level.block.Blocks.SHORT_GRASS))continue;
            if(!body.visibleBlock(l,q)||!PresenceEngineering.removable(body,l,q))continue;
            double d=body.getEyePosition().distanceToSqr(Vec3.atCenterOf(q));
            if(d<distance){best=q.immutable();distance=d;}
        }
        return best;
    }
    private BlockPos recoveryWaypoint(ServerLevel l,int age){
        BlockPos origin=body.blockPosition();
        Direction facing=body.getDirection();
        Direction[] order={facing.getOpposite(),facing.getClockWise(),facing.getCounterClockWise(),facing};
        // Prefer a real exit already traversed, or a step up rather than another descent.
        if(escapingPit){
            for(int dy=1;dy<=2;dy++)for(var d:order){
                var q=origin.relative(d).above(dy);
                if(openStep(l,q,age))return q.immutable();
            }
            var it=trail.descendingIterator();
            while(it.hasNext()){
                var q=it.next();
                if(q.getY()>=origin.getY()&&q.distSqr(origin)>=4&&q.distSqr(origin)<=144&&openStep(l,q,age))return q;
            }
        }
        for(int i=0;i<order.length;i++){
            var d=order[(i+Math.max(0,recoveryAttempts-1))%order.length];
            for(int distance=2;distance>=1;distance--){
                for(int dy=0;dy<=1;dy++){
                    var q=origin.relative(d,distance).above(dy);
                    if(openStep(l,q,age))return q.immutable();
                }
            }
        }
        // A sealed pocket has no standable side. Request a short uphill excavation
        // through ordinary terrain using the external motor, never a teleport.
        if(escapingPit){
            for(int i=0;i<order.length;i++){
                var d=order[(i+escapeFailures)%order.length];
                var q=origin.relative(d).above();
                if(rejected(q,age)||!l.hasChunkAt(q)||!l.hasChunkAt(q.above()))continue;
                if(!l.getBlockState(q.below()).isFaceSturdy(l,q.below(),Direction.UP))continue;
                if(escapeTerrain(l,q)&&escapeTerrain(l,q.above()))return q.immutable();
            }
        }
        return null;
    }
    private boolean escapeTerrain(ServerLevel l,BlockPos pos){
        if(!l.hasChunkAt(pos)||!l.getFluidState(pos).isEmpty()||l.getBlockEntity(pos)!=null)return false;
        var s=l.getBlockState(pos);
        return s.isAir()||s.is(net.minecraft.tags.BlockTags.BASE_STONE_OVERWORLD)||
            s.is(net.minecraft.tags.BlockTags.DIRT)||s.is(net.minecraft.world.level.block.Blocks.GRAVEL);
    }
    private void beginRecovery(ServerLevel l,int age,boolean pocket){
        var site=currentWorksite();
        if(site!=null){
            reject(site,age);
            controller.getBlockScanner().requestBlockUnreachable(site,1);
        }
        recoveryAttempts++;
        escapingPit=pocket;trappedOrigin=body.blockPosition();escapeFailures=0;
        OtherPresenceConfig.log("EXTERNAL RECOVERY attempt="+recoveryAttempts+" pocket="+pocket+" origin="+trappedOrigin+" site="+site+" tasks="+lastTaskTree);
        controller.stop();clearPhysicalInputs();target=null;finished=false;body.externalOutcome(false);
        resetEvidence(age);
        startEscapeLeg(l,age);
    }
    private void startEscapeLeg(ServerLevel l,int age){
        recoverySite=recoveryWaypoint(l,age);
        if(recoverySite==null){
            recovering=false;escapingPit=false;
            retryAt=age+Math.min(100,20+recoveryAttempts*10);state="recovery_no_exit";
            OtherPresenceConfig.log("EXTERNAL ESCAPE no viable waypoint origin="+body.blockPosition());return;
        }
        recovering=true;recoveryFinished=false;recoveryUntil=age+(escapingPit?240:100);
        state=escapingPit?"recovery_escape":"recovery_reposition";
        controller.runUserTask(new PresenceEscapeTask(recoverySite),()->recoveryFinished=true);
        OtherPresenceConfig.log("EXTERNAL ESCAPE goal="+recoverySite+" attempt="+escapeFailures);
    }
    private void finishRecovery(ServerLevel l,int age){
        boolean reached=recoverySite!=null&&body.blockPosition().equals(recoverySite);
        if(shoreReturn){shoreReturn=false;shoreRetryAt=age+(reached?40:100);OtherPresenceConfig.log("EXTERNAL SHORE result="+reached);}
        if(!reached)reject(recoverySite,age);
        controller.stop();clearPhysicalInputs();recovering=false;recoveryFinished=false;recoverySite=null;
        if(escapingPit&&++escapeFailures<4&&inPocket(l,age)){
            startEscapeLeg(l,age);return;
        }
        escapingPit=false;
        retryAt=age+Math.min(60,12+recoveryAttempts*6);state="recovery_replan";resetEvidence(age);
        OtherPresenceConfig.log("EXTERNAL ESCAPE result="+reached+" from="+trappedOrigin+" now="+body.blockPosition());
    }
    private void idleAttention(ServerPlayer p,int age){
        if(age>=nextGlance&&p!=null&&!p.isSpectator()&&body.distanceToSqr(p)<=144&&body.perceives(p)){
            glanceTarget=p.getEyePosition();glanceUntil=age+12;
            nextGlance=age+100+Math.floorMod(body.getId()+age,80);
        }
        if(age>=glanceUntil||glanceTarget==null)return;
        var delta=glanceTarget.subtract(body.getEyePosition());
        float yaw=(float)(Math.atan2(delta.z,delta.x)*180/Math.PI)-90f;
        float pitch=(float)(-Math.atan2(delta.y,delta.horizontalDistance())*180/Math.PI);
        body.setYRot(body.getYRot()+net.minecraft.util.Mth.clamp(net.minecraft.util.Mth.wrapDegrees(yaw-body.getYRot()),-12f,12f));
        body.setXRot(body.getXRot()+net.minecraft.util.Mth.clamp(pitch-body.getXRot(),-9f,9f));
    }
    private void reportFault(String where,Throwable error){
        OtherPresenceConfig.log("EXTERNAL FAULT stage="+where+" pos="+body.blockPosition()+" item="+target+" tasks="+lastTaskTree+" error="+error);
        // Keep the complete Java stack in latest.log, even when caught.
        var trace=new java.io.StringWriter();
        error.printStackTrace(new java.io.PrintWriter(trace));
        for(String line:trace.toString().split("\\R"))OtherPresenceConfig.log("EXTERNAL TRACE "+line);
    }
    private void suspendAfterFault(int age,Throwable error){
        reportFault(executionStage,error);
        fault.failed(age);
        // Stop the task, not the owning inventory/controller. Reusing the same
        // controller avoids registering duplicate event subscribers.
        boolean stopped=true;
        try{controller.stop();}catch(RuntimeException|LinkageError cleanup){
            stopped=false;reportFault("fault_cleanup_stop",cleanup);
        }
        try{clearPhysicalInputs();}catch(RuntimeException|LinkageError cleanup){
            stopped=false;reportFault("fault_cleanup_input",cleanup);
        }
        target=null;finished=false;recovering=false;escapingPit=false;shoreReturn=false;recoveryFinished=false;recoverySite=null;
        if(!stopped||error instanceof LinkageError){
            faultSuspended=true;state="fault_quarantined_"+error.getClass().getSimpleName();
            return;
        }
        state="fault_retry_"+error.getClass().getSimpleName();
        retryAt=fault.retryAt();
        // Keep real equipment, observation memory and the recent trail unchanged.
        OtherPresenceConfig.log("EXTERNAL RETRY scheduled tick="+retryAt+" failures="+fault.failures());
    }
    private String state="inactive";
    PresenceExternalSurvival(OtherPresenceEntity body){
        this.body=body;inventory=new LivingEntityInventory(body);interaction=new PresencePlacementInteraction(body);
    }
    boolean active(){return active;}
    boolean mayStart(int age){return !leaseDisabled&&age>=nextStart;}
    boolean hasController(){return controller!=null;}
    boolean leaseDone(){return leaseDone;}
    boolean leaseSuccess(){return leaseSuccess;}
    String leaseReason(){return leaseReason;}
    BlockPos obstruction(){return obstruction;}
    void assign(Item item,int additional,int age){
        leaseSerial++;leaseDestination=null;routeSubmitted=false;
        leaseItem=item;leaseCount=count(item)+additional;leaseUntil=age+2400;
        leaseDone=false;leaseSuccess=false;leaseReason="";obstruction=null;
    }
    void extendLease(int age,int duration){leaseUntil=age+Math.max(2400,Math.min(6000,duration));}
    void assignRoute(BlockPos destination,int age){
        leaseSerial++;leaseDestination=destination.immutable();routeSubmitted=false;
        leaseItem=null;leaseCount=0;leaseUntil=age+360;leaseDone=false;leaseSuccess=false;leaseReason="";obstruction=null;
    }
    boolean routeLease(){return leaseDestination!=null;}
    BlockPos routeDestination(){return leaseDestination;}
    private void restoreRouteSettings(){
        if(!routeSettings||controller==null)return;
        controller.getBaritoneSettings().allowBreak.set(savedBreak);
        controller.getBaritoneSettings().allowPlace.set(savedPlace);
        routeSettings=false;
    }
    private void finishLease(boolean success,String reason){leaseDone=true;leaseSuccess=success;leaseReason=reason;}
    void pauseForNative(){
        leaseSerial++;
        if(controller!=null){
            try{controller.stop();}catch(RuntimeException|LinkageError error){leaseDisabled=true;reportFault("handoff_stop",error);}
            try{controller.getBaritone().getPathingBehavior().forceCancel();clearPhysicalInputs();}catch(RuntimeException|LinkageError error){leaseDisabled=true;reportFault("handoff_input",error);}
        }
        target=null;finished=false;recovering=false;escapingPit=false;shoreReturn=false;recoverySite=null;glanceUntil=0;
        restoreRouteSettings();leaseItem=null;leaseDestination=null;routeSubmitted=false;leaseDone=false;fault.reset();
    }
    boolean start(SimpleContainer old,int food,int age){
        // Stage the transfer before changing authority; if the extra native hand cannot fit,
        // leave the original inventory untouched rather than lose or duplicate items.
        inventory.clearContent();inventory.selectedSlot=0;
        for(int i=0;i<36;i++)inventory.main.set(i,old.getItem(i).copy());
        var hand=body.getMainHandItem().copy();
        if(!hand.isEmpty()){
            inventory.insertStack(hand);
            if(!hand.isEmpty()){inventory.clearContent();nextStart=age+200;state="migration_full";OtherPresenceConfig.log("EXTERNAL "+state);return false;}
        }
        inventory.offHand.set(0,body.getOffhandItem().copy());
        for(var slot:new EquipmentSlot[]{EquipmentSlot.FEET,EquipmentSlot.LEGS,EquipmentSlot.CHEST,EquipmentSlot.HEAD})
            inventory.armor.set(slot.getIndex(),body.getItemBySlot(slot).copy());
        hunger.setFoodLevel(food);
        active=true;
        try{
            var identity=new Character("The Other Presence","Presence","","Local survival experiment","",new String[0]);
            if(controller==null)controller=new PlayerEngineController(IBaritone.KEY.get(body),identity,"wty-local");
            // Disable the conversational queue before the first tick and never send a greeting.
            ConversationManager.getOrCreateEventQueueData(controller).setEnabled(false);
            ConversationManager.despwnCompanion(body.getUUID());
            PlayerEngineController.staticAPIServices.remove(body.getUUID());
            controller.getBaritoneSettings().allowParkourPlace.set(false);
            controller.getBaritoneSettings().allowDownward.set(false);
            controller.getBaritoneSettings().legitMine.set(true);
            controller.getBaritoneSettings().legitMineIncludeDiagonals.set(false);
            controller.getBaritoneSettings().forceInternalMining.set(false);
            controller.getBaritoneSettings().mineGoalUpdateInterval.set(0);
            controller.getBaritoneSettings().mineScanDroppedItems.set(false);
            state="ready";target=null;retryAt=age;recovering=false;recoveryAttempts=0;rejected.entrySet().removeIf(x->x.getValue()<=age);trail.clear();escapingPit=false;lastDryFooting=waterEntry=null;wetSince=-1;shoreRetryAt=0;shoreReturn=false;fault.reset();faultSuspended=false;resetEvidence(age);
            OtherPresenceConfig.log("EXTERNAL READY PlayerEngine 1.1.11 / local catalogue / movement-owner-v2 / observed-resources-v3 / presence-polish-v4 / pocket-escape-v5 / runtime-recovery-v6 / entity-placement-v7 / organic-travel-v8 / shore-awareness-v9 / native-authority-v10 / cooperative-execution-v11 / progression-authority-v12");
            return true;
        }catch(RuntimeException|LinkageError e){
            reportFault("start",e);leaseDisabled=true;halt();release();nextStart=age+200;state="start_failure_"+e.getClass().getSimpleName();
            OtherPresenceConfig.log("EXTERNAL "+state+" "+e);return false;
        }
    }
    SimpleContainer snapshot(){
        var copy=new SimpleContainer(36);
        for(int i=0;i<36;i++)if(i!=inventory.selectedSlot)copy.setItem(i,inventory.main.get(i).copy());
        // WTY persists selected hand separately, preventing a duplicate on reload.
        return copy;
    }
    int count(Item item){
        int count=0;
        for(var stack:inventory.main)if(stack.is(item))count+=stack.getCount();
        for(var stack:inventory.armor)if(stack.is(item))count+=stack.getCount();
        var off=inventory.offHand.get(0);if(off.is(item))count+=off.getCount();
        return count;
    }
    boolean has(Item item){return count(item)>0;}
    // The upstream motor writes inputs directly to LivingEntity. PathfinderMob's
    // native MoveControl must not reset them on the next AI step.
    // Only modulate speed on ordinary, loaded, supported, flat walking segments.
    // Keep exact upstream inputs on jumps, ledges, swimming, mining, bridging,
    // sprinting, tight turns and recovery. Never insert another navigator.
    private boolean relaxedTravel(float forward,float strafe,boolean precise){
        if(precise||recovering||forward<=0||strafe!=0||!body.onGround()||
            body.isInWater()||body.isInLava()||body.isSprinting()||
            !(body.level() instanceof ServerLevel l))return false;
        var executor=controller.getBaritone().getPathingBehavior().getCurrent();
        if(executor==null)return false;
        var positions=executor.getPath().positions();
        int i=executor.getPosition();
        if(i<0||i+1>=positions.size())return false;
        var from=positions.get(i);var to=positions.get(i+1);
        if(from.getY()!=to.getY())return false;
        var delta=Vec3.atBottomCenterOf(to).subtract(body.position());
        if(Math.abs(delta.y)>.22||delta.horizontalDistanceSqr()<.36)return false;
        var direction=delta.multiply(1,0,1).normalize();
        double yaw=Math.toRadians(body.getYRot());
        if(direction.dot(new Vec3(-Math.sin(yaw),0,Math.cos(yaw)))<.94)return false;
        if(i+2<positions.size()){
            var after=positions.get(i+2);
            if(after.getY()!=to.getY())return false;
            var next=Vec3.atBottomCenterOf(after).subtract(Vec3.atBottomCenterOf(to)).normalize();
            if(next.dot(direction)<.90)return false;
        }
        for(double d:new double[]{.4,.8}){
            var offset=direction.scale(d);
            var q=BlockPos.containing(body.position().add(offset));
            if(!l.hasChunkAt(q)||!l.hasChunkAt(q.below())||
                !l.noCollision(body,body.getBoundingBox().move(offset))||
                l.noCollision(body,body.getBoundingBox().move(offset.x,-.22,offset.z))||
                !l.getFluidState(q).isEmpty())return false;
        }
        return true;
    }
    void applyMovement(){
        if(controller==null||faultSuspended||(target==null&&!recovering&&!routeSubmitted)){
            rhythm.reset();body.setExternalRelaxed(false);
            body.setSpeed(0);body.setZza(0);body.setXxa(0);body.setJumping(false);body.setShiftKeyDown(false);body.setSprinting(false);return;
        }
        var input=controller.getBaritone().getInputOverrideHandler();
        var forward=com.player2.playerengine.automaton.api.utils.input.Input.MOVE_FORWARD;
        var back=com.player2.playerengine.automaton.api.utils.input.Input.MOVE_BACK;
        var left=com.player2.playerengine.automaton.api.utils.input.Input.MOVE_LEFT;
        var right=com.player2.playerengine.automaton.api.utils.input.Input.MOVE_RIGHT;
        var jump=com.player2.playerengine.automaton.api.utils.input.Input.JUMP;
        var sneak=com.player2.playerengine.automaton.api.utils.input.Input.SNEAK;
        boolean sneaking=input.isInputForcedDown(sneak),jumping=input.isInputForcedDown(jump);
        float f=(input.isInputForcedDown(forward)?1:0)-(input.isInputForcedDown(back)?1:0);
        float s=(input.isInputForcedDown(left)?1:0)-(input.isInputForcedDown(right)?1:0);
        boolean precise=sneaking||jumping||input.isInputForcedDown(Input.SPRINT)||
            input.isInputForcedDown(Input.CLICK_LEFT)||input.isInputForcedDown(Input.CLICK_RIGHT)||interaction.isMining()||body.isUsingItem();
        boolean relaxed=relaxedTravel(f,s,precise);
        // Automatone calculates timings against its own input magnitude. Keep
        // the proven V2 physical contract; naturality remains visual.
        float scale=sneaking?.09f:.3f;
        body.setExternalRelaxed(relaxed);
        body.setSpeed((float)body.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED));
        body.setZza(scale*f);body.setXxa(scale*s);
        body.setShiftKeyDown(sneaking);
        body.setJumping(jumping);
    }
    void tick(ServerLevel l,int age,ServerPlayer player){
        if(!active||leaseDone)return;
        if(controller==null||faultSuspended){finishLease(false,"controller_unavailable");return;}
        if(age>=leaseUntil){finishLease(false,"lease_timeout");return;}
        try{
            executionStage="permission";
            if(!l.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING)){
                if(target!=null||recovering){controller.stop();clearPhysicalInputs();target=null;recovering=false;escapingPit=false;shoreReturn=false;}
                state="permission_blocked";finishLease(false,"permission_blocked");return;
            }
            executionStage="interaction_update";interaction.update();
            executionStage="inventory_update";inventory.updateItems();
            executionStage="hunger_update";hunger.update(body);
            if(age%40==0)rejected.entrySet().removeIf(x->x.getValue()<=age);
            if(age%5==0&&shoreBudget(l,age)){finishLease(false,"water_return");return;}
            if(leaseDestination!=null){
                executionStage="route_assist";
                if(body.blockPosition().equals(leaseDestination)){finishLease(true,"route_arrived");return;}
                if(finished){finishLease(false,"route_incomplete");return;}
                if(!routeSubmitted){
                    var settings=controller.getBaritoneSettings();
                    savedBreak=settings.allowBreak.get();savedPlace=settings.allowPlace.get();routeSettings=true;
                    settings.allowBreak.set(false);settings.allowPlace.set(false);
                    routeSubmitted=true;resetEvidence(age);
                    long generation=leaseSerial;
                    controller.runUserTask(new PresenceEscapeTask(leaseDestination),()->{if(generation==leaseSerial)finished=true;});
                }
                controller.serverTick();observeProgress(l,age);return;
            }
            if(recovering){
                executionStage="escape";
                if(recoveryFinished||age>=recoveryUntil)finishRecovery(l,age);
                else controller.serverTick();
                return;
            }
            if(target!=null&&(count(target)>=targetCount||finished||age>=deadline)){
                executionStage="complete_task";
                boolean ok=count(target)>=targetCount;
                OtherPresenceConfig.log("EXTERNAL RESULT item="+target+" success="+ok);
                finishLease(ok,ok?"item_received":"task_incomplete");return;
            }
            if(target==null&&age>=retryAt){
                executionStage="select_task";
                var wanted=leaseItem;
                if(wanted==null){finishLease(false,"missing_request");return;}
                targetCount=leaseCount;
                if(count(wanted)>=targetCount){finishLease(true,"already_received");return;}
                executionStage="create_catalogue_task";
                var task=TaskCatalogue.getItemTask(wanted,targetCount);
                if(task==null){finishLease(false,"unavailable_catalogue");return;}
                target=wanted;deadline=age+12000;finished=false;state="task_"+wanted;
                resetEvidence(age);glanceUntil=0;
                executionStage="submit_task";
                long generation=leaseSerial;
                controller.runUserTask(task,()->{if(generation==leaseSerial)finished=true;});
                OtherPresenceConfig.log("EXTERNAL PLAN "+wanted+" count="+targetCount);
            }
            if(target!=null){
                executionStage="engine_tick";controller.serverTick();
                executionStage="progress_watchdog";observeProgress(l,age);
            }else{
                executionStage="idle_attention";idleAttention(player,age);
            }
        }catch(RuntimeException|LinkageError error){
            reportFault(executionStage,error);
            if(error instanceof LinkageError)leaseDisabled=true;
            finishLease(false,"runtime_"+error.getClass().getSimpleName());
        }
    }
    void halt(){
        leaseSerial++;
        if(controller!=null){
            try{controller.stop();clearPhysicalInputs();}catch(RuntimeException|LinkageError e){OtherPresenceConfig.log("EXTERNAL stop "+e);}
            restoreRouteSettings();controller=null;
        }
        leaseDestination=null;routeSubmitted=false;leaseItem=null;
        ConversationManager.despwnCompanion(body.getUUID());
        PlayerEngineController.staticAPIServices.remove(body.getUUID());
        target=null;finished=false;recovering=false;escapingPit=false;recoverySite=null;glanceUntil=0;fault.reset();faultSuspended=false;
    }
    void release(){active=false;inventory.clearContent();}
    String status(){return state+" lease="+(leaseDestination==null?leaseItem+"/"+leaseCount:"route:"+leaseDestination)+" stage="+executionStage+" faults="+fault.failures()+" retry="+fault.retryAt()+" recovery="+recoveryAttempts+" rejected="+rejected.size()+" idle="+guard.idleTicks()+(controller==null?"":(" "+controller.getTaskRunner().statusReport))+" tasks="+lastTaskTree;}
}
