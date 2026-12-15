package wasthatyou.darkness.events;

import com.player2.playerengine.PlayerEngineController;
import com.player2.playerengine.TaskCatalogue;
import com.player2.playerengine.automaton.api.IBaritone;
import com.player2.playerengine.automaton.api.entity.*;
import com.player2.playerengine.player2api.Character;
import com.player2.playerengine.player2api.manager.ConversationManager;
import net.minecraft.server.level.ServerLevel;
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
            state="ready";target=null;retryAt=age;
            OtherPresenceConfig.log("EXTERNAL READY PlayerEngine 1.1.11 / local catalogue / movement-owner-v2 / observed-resources-v3");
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
        if(controller==null||target==null){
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
    void tick(ServerLevel l,int age){
        if(!active||controller==null)return;
        if(!l.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING)){
            if(target!=null){controller.stop();target=null;}
            state="permission_blocked";return;
        }
        try{
            interaction.update();inventory.updateItems();hunger.update(body);
            if(target!=null&&(count(target)>=targetCount||finished||age>=deadline)){
                boolean ok=count(target)>=targetCount;
                OtherPresenceConfig.log("EXTERNAL RESULT item="+target+" success="+ok);
                controller.stop();target=null;finished=false;retryAt=age+(ok?20:200);
            }
            if(target==null&&age>=retryAt){
                var wanted=next();
                if(wanted==null){state="milestones_complete";return;}
                targetCount=wanted==Items.TORCH?16:1;
                var task=TaskCatalogue.getItemTask(wanted,targetCount);
                if(task==null){state="unavailable_"+wanted;retryAt=age+200;return;}
                target=wanted;deadline=age+12000;finished=false;state="task_"+wanted;
                controller.runUserTask(task,()->finished=true);
                OtherPresenceConfig.log("EXTERNAL PLAN "+wanted+" count="+targetCount);
            }
            if(target!=null)controller.serverTick();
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
        target=null;finished=false;
    }
    void release(){active=false;inventory.clearContent();}
    String status(){return state+(controller==null?"":(" "+controller.getTaskRunner().statusReport));}
}
