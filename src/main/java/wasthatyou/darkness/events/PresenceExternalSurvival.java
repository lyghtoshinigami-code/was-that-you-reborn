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
    private int nextStart,deadline,retryAt;
    private Item target;
    private int targetCount=1;
    private final PresenceProgressGuard guard=new PresenceProgressGuard();
    private final Map<BlockPos,Integer> rejected=new HashMap<>();
    private Vec3 progressOrigin;
    private BlockPos lastMining;
    private int bestBreakStage=-1,lastInventoryHash,recoveryUntil,recoveryAttempts,nextGlance,glanceUntil;
    private boolean recovering,recoveryFinished;
    private BlockPos recoverySite;
    private Vec3 glanceTarget;
    private String lastTaskTree="";
    boolean rejected(BlockPos pos,int age){return rejected.getOrDefault(pos,0)>age;}
    void reject(BlockPos pos,int age){
        if(pos==null)return;
        rejected.put(pos.immutable(),age+600);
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
        lastInventoryHash=inventoryEvidence();
    }
    private boolean movementRequested(){
        var input=controller.getBaritone().getInputOverrideHandler();
        return input.isInputForcedDown(Input.MOVE_FORWARD)||input.isInputForcedDown(Input.MOVE_BACK)||
            input.isInputForcedDown(Input.MOVE_LEFT)||input.isInputForcedDown(Input.MOVE_RIGHT)||input.isInputForcedDown(Input.JUMP);
    }
    private BlockPos currentWorksite(){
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
    private void observeProgress(ServerLevel l,int age){
        if(age%5!=0)return;
        var chain=controller.getTaskRunner().getCurrentTaskChain();
        if(chain==null||!"User Tasks".equals(chain.getName())){
            resetEvidence(age);return;
        }
        var root=controller.getUserTaskChain().getCurrentTask();
        lastTaskTree=root==null?"":root.getTaskTree().replace('\n',' ');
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
        boolean slowWork=lastTaskTree.toLowerCase(java.util.Locale.ROOT).contains("smelt");
        var decision=guard.sample(age,moved||inventoryChanged||miningProgress,moving,planning||slowWork||body.isUsingItem());
        if(decision==PresenceProgressGuard.Decision.RECOVER)beginRecovery(l,age);
    }
    private BlockPos recoveryWaypoint(ServerLevel l,int age){
        BlockPos origin=body.blockPosition();
        Direction facing=body.getDirection();
        Direction[] order={facing.getOpposite(),facing.getClockWise(),facing.getCounterClockWise(),facing};
        for(int i=0;i<order.length;i++){
            var d=order[(i+Math.max(0,recoveryAttempts-1))%order.length];
            for(int distance=2;distance>=1;distance--){
                var q=origin.relative(d,distance);
                if(!l.hasChunkAt(q)||rejected(q,age)||!OtherPresenceEvents.validGround(l,q))continue;
                var delta=Vec3.atBottomCenterOf(q).subtract(body.position());
                if(!l.noCollision(body,body.getBoundingBox().move(delta)))continue;
                return q.immutable();
            }
        }
        return null;
    }
    private void beginRecovery(ServerLevel l,int age){
        var site=currentWorksite();
        if(site!=null){
            reject(site,age);
            controller.getBlockScanner().requestBlockUnreachable(site,1);
        }
        recoveryAttempts++;
        OtherPresenceConfig.log("EXTERNAL RECOVERY attempt="+recoveryAttempts+" site="+site+" tasks="+lastTaskTree);
        controller.stop();target=null;finished=false;body.externalOutcome(false);
        recoverySite=recoveryWaypoint(l,age);
        resetEvidence(age);
        if(recoverySite==null){
            retryAt=age+Math.min(100,20+recoveryAttempts*10);state="recovery_replan";return;
        }
        recovering=true;recoveryFinished=false;recoveryUntil=age+80;
        state="recovery_reposition";
        // Only reposition through the same upstream pathing owner, not native MoveControl.
        controller.runUserTask(new GetToBlockTask(recoverySite,false),()->recoveryFinished=true);
    }
    private void finishRecovery(int age){
        boolean reached=recoverySite!=null&&body.blockPosition().distSqr(recoverySite)<=1;
        if(!reached)reject(recoverySite,age);
        controller.stop();recovering=false;recoveryFinished=false;recoverySite=null;
        retryAt=age+Math.min(60,12+recoveryAttempts*6);state="recovery_replan";resetEvidence(age);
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
    private String state="inactive";
    PresenceExternalSurvival(OtherPresenceEntity body){
        this.body=body;inventory=new LivingEntityInventory(body);interaction=new LivingEntityInteractionManager(body);
    }
    boolean active(){return active;}
    boolean mayStart(int age){return age>=nextStart;}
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
            controller=new PlayerEngineController(IBaritone.KEY.get(body),identity,"wty-local");
            // Disable the conversational queue before the first tick and never send a greeting.
            ConversationManager.getOrCreateEventQueueData(controller).setEnabled(false);
            ConversationManager.despwnCompanion(body.getUUID());
            PlayerEngineController.staticAPIServices.remove(body.getUUID());
            controller.getBaritoneSettings().allowParkourPlace.set(false);
            controller.getBaritoneSettings().legitMine.set(true);
            controller.getBaritoneSettings().legitMineIncludeDiagonals.set(false);
            controller.getBaritoneSettings().forceInternalMining.set(false);
            controller.getBaritoneSettings().mineGoalUpdateInterval.set(0);
            controller.getBaritoneSettings().mineScanDroppedItems.set(false);
            state="ready";target=null;retryAt=age;recovering=false;recoveryAttempts=0;rejected.clear();resetEvidence(age);
            OtherPresenceConfig.log("EXTERNAL READY PlayerEngine 1.1.11 / local catalogue / movement-owner-v2 / observed-resources-v3 / presence-polish-v4");
            return true;
        }catch(RuntimeException|LinkageError e){
            halt();release();nextStart=age+200;state="start_failure_"+e.getClass().getSimpleName();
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
    private boolean betterPick(){return has(Items.DIAMOND_PICKAXE)||has(Items.NETHERITE_PICKAXE);}
    private Item next(){
        if(!betterPick()&&!has(Items.IRON_PICKAXE)){
            if(!has(Items.STONE_PICKAXE)&&!has(Items.WOODEN_PICKAXE))return Items.WOODEN_PICKAXE;
            if(!has(Items.STONE_PICKAXE))return Items.STONE_PICKAXE;
            if(count(Items.TORCH)<4)return Items.TORCH;
            return Items.IRON_PICKAXE;
        }
        if(!has(Items.IRON_AXE)&&!has(Items.DIAMOND_AXE)&&!has(Items.NETHERITE_AXE))return Items.IRON_AXE;
        if(!has(Items.IRON_CHESTPLATE)&&!has(Items.DIAMOND_CHESTPLATE)&&!has(Items.NETHERITE_CHESTPLATE))return Items.IRON_CHESTPLATE;
        if(!has(Items.IRON_LEGGINGS)&&!has(Items.DIAMOND_LEGGINGS)&&!has(Items.NETHERITE_LEGGINGS))return Items.IRON_LEGGINGS;
        if(!betterPick()){if(count(Items.TORCH)<4)return Items.TORCH;return Items.DIAMOND_PICKAXE;}
        return null;
    }
    // The upstream motor writes inputs directly to LivingEntity. PathfinderMob's
    // native MoveControl must not reset them on the next AI step.
    void applyMovement(){
        if(controller==null||(target==null&&!recovering)){
            body.setSpeed(0);body.setZza(0);body.setXxa(0);body.setJumping(false);return;
        }
        var input=controller.getBaritone().getInputOverrideHandler();
        var forward=com.player2.playerengine.automaton.api.utils.input.Input.MOVE_FORWARD;
        var back=com.player2.playerengine.automaton.api.utils.input.Input.MOVE_BACK;
        var left=com.player2.playerengine.automaton.api.utils.input.Input.MOVE_LEFT;
        var right=com.player2.playerengine.automaton.api.utils.input.Input.MOVE_RIGHT;
        var jump=com.player2.playerengine.automaton.api.utils.input.Input.JUMP;
        var sneak=com.player2.playerengine.automaton.api.utils.input.Input.SNEAK;
        boolean sneaking=input.isInputForcedDown(sneak);
        float scale=sneaking?.09f:.3f;
        body.setSpeed((float)body.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED));
        body.setZza(scale*((input.isInputForcedDown(forward)?1:0)-(input.isInputForcedDown(back)?1:0)));
        body.setXxa(scale*((input.isInputForcedDown(left)?1:0)-(input.isInputForcedDown(right)?1:0)));
        body.setShiftKeyDown(sneaking);
        body.setJumping(input.isInputForcedDown(jump));
    }
    void tick(ServerLevel l,int age,ServerPlayer player){
        if(!active||controller==null)return;
        if(!l.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING)){
            if(target!=null||recovering){controller.stop();target=null;recovering=false;}
            state="permission_blocked";return;
        }
        try{
            interaction.update();inventory.updateItems();hunger.update(body);
            if(age%40==0)rejected.entrySet().removeIf(x->x.getValue()<=age);
            if(recovering){
                if(recoveryFinished||age>=recoveryUntil)finishRecovery(age);
                else controller.serverTick();
                return;
            }
            if(target!=null&&(count(target)>=targetCount||finished||age>=deadline)){
                boolean ok=count(target)>=targetCount;
                OtherPresenceConfig.log("EXTERNAL RESULT item="+target+" success="+ok);
                controller.stop();target=null;finished=false;retryAt=age+(ok?20:200);
                body.externalOutcome(ok);if(ok)recoveryAttempts=0;resetEvidence(age);
            }
            if(target==null&&age>=retryAt){
                var wanted=next();
                if(wanted==null){state="milestones_complete";idleAttention(player,age);return;}
                targetCount=wanted==Items.TORCH?16:1;
                var task=TaskCatalogue.getItemTask(wanted,targetCount);
                if(task==null){state="unavailable_"+wanted;retryAt=age+200;return;}
                target=wanted;deadline=age+12000;finished=false;state="task_"+wanted;
                resetEvidence(age);glanceUntil=0;
                controller.runUserTask(task,()->finished=true);
                OtherPresenceConfig.log("EXTERNAL PLAN "+wanted+" count="+targetCount);
            }
            if(target!=null){controller.serverTick();observeProgress(l,age);}
            else idleAttention(player,age);
        }catch(RuntimeException|LinkageError e){
            OtherPresenceConfig.log("EXTERNAL runtime failure "+e);
            halt();state="runtime_failure_"+e.getClass().getSimpleName();
            // Do not switch back to native while the engine inventory owns the items.
        }
    }
    void halt(){
        if(controller!=null){
            try{controller.stop();}catch(RuntimeException|LinkageError e){OtherPresenceConfig.log("EXTERNAL stop "+e);}
            controller=null;
        }
        ConversationManager.despwnCompanion(body.getUUID());
        PlayerEngineController.staticAPIServices.remove(body.getUUID());
        target=null;finished=false;recovering=false;recoverySite=null;glanceUntil=0;
    }
    void release(){active=false;inventory.clearContent();}
    String status(){return state+" recovery="+recoveryAttempts+" rejected="+rejected.size()+" idle="+guard.idleTicks()+(controller==null?"":(" "+controller.getTaskRunner().statusReport))+" tasks="+lastTaskTree;}
}
