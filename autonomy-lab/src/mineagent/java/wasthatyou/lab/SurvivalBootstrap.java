package wasthatyou.lab;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mineagent.api.agent.tool.ToolRegistry;
import com.mineagent.engine.MineAgentEngine;
import com.mineagent.api.task.TaskState;
import com.mineagent.tools.management.TaskStatusTool;
import com.google.gson.JsonParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import java.util.ArrayDeque;
import java.util.UUID;

/** Deterministic, inventory-verified early survival. Upstream owns movement and tools. */
final class SurvivalBootstrap {
    private long nextAction, submittedAt;
    private String pendingId, pendingTool;
    private String previousStock="";
    private String previousAction="";
    private int repeats, heading, explorationMisses;
    private final ArrayDeque<BlockPos> visits = new ArrayDeque<>();
    void reset() {
        nextAction=0; submittedAt=0; pendingId=null; pendingTool=null; previousStock=""; previousAction=""; repeats=0; heading=0; explorationMisses=0; visits.clear();
    }
    private static int count(ServerPlayer p, Item item) {
        int n=0;
        for(int i=0;i<p.getInventory().getContainerSize();i++) {
            var st=p.getInventory().getItem(i);
            if(st.is(item)&&(!st.isDamageableItem()||st.getMaxDamage()-st.getDamageValue()>1)) n+=st.getCount();
        }
        return n;
    }
    private static int tagged(ServerPlayer p, net.minecraft.tags.TagKey<Item> tag) {
        int n=0;
        for(int i=0;i<p.getInventory().getContainerSize();i++){
            var st=p.getInventory().getItem(i); if(st.is(tag))n+=st.getCount();
        }
        return n;
    }
    private static String plankRecipe(ServerPlayer p) {
        for(int i=0;i<p.getInventory().getContainerSize();i++){
            var st=p.getInventory().getItem(i); if(!st.is(ItemTags.LOGS))continue;
            var id=BuiltInRegistries.ITEM.getKey(st.getItem());
            if(!id.getNamespace().equals("minecraft"))continue;
            String name=id.getPath();
            if(name.startsWith("stripped_"))name=name.substring(9);
            for(String suffix:new String[]{"_log","_wood","_stem","_hyphae"}) {
                if(name.endsWith(suffix))return "minecraft:"+name.substring(0,name.length()-suffix.length())+"_planks";
            }
        }
        return null;
    }
    void tick(MineAgentEngine.CompanionState state,long ticks) {
        // One outstanding async command at a time; wait for the scheduler's
        // terminal receipt, not the arbitrary original 80-tick dispatch delay.
        if(pendingId!=null){
            var info=TaskStatusTool.getTaskInfo(state.companion.companionId(),pendingId);
            if(info==null){
                if(ticks-submittedAt<60 || state.loop.hasActiveExecutor())return;
                System.err.println("[WTY LAB] Missing scheduler receipt "+pendingId);
                nextAction=ticks+20;
            }else if(info.state==TaskState.SUCCESS||info.state==TaskState.FAILED||info.state==TaskState.CANCELLED){
                // Brief pickup window after mining; other successful actions
                // can transition on the next review. Failed work backs off.
                nextAction=ticks+(info.state==TaskState.SUCCESS?("auto_mine".equals(pendingTool)?8:4):12);
                if(info.state==TaskState.SUCCESS && !"auto_mine".equals(pendingTool)) {
                    repeats=0; previousAction="";
                }
            }else return;
            pendingId=null;pendingTool=null;
        }
        if(state.loop.hasActiveExecutor()||ticks<nextAction)return;
        var body=state.companion.serverPlayer();
        // Native survival chains retain priority. Do not initiate a mining
        // excursion when an immediate threat, drowning or critical health exists.
        if(body.getHealth()<8 || body.getAirSupply()<80 || body.isOnFire() || body.isInWater()){
            nextAction=ticks+60;return;
        }
        int logs=tagged(body,ItemTags.LOGS), planks=tagged(body,ItemTags.PLANKS);
        int sticks=count(body,Items.STICK), tables=count(body,Items.CRAFTING_TABLE);
        int cobble=count(body,Items.COBBLESTONE);
        boolean wood=count(body,Items.WOODEN_PICKAXE)>0;
        BlockPos table=nearTable(body);
        String stock=logs+"/"+planks+"/"+sticks+"/"+tables+"/"+cobble+"/"+wood+"/"+(table!=null);
        if(!stock.equals(previousStock)){previousStock=stock;repeats=0;previousAction="";}
        // Reserve enough wood for tools, crafting table and sticks. Use real
        // registered recipes and the upstream inventory transaction.
        // Pick up visible dropped resources before issuing another mining
        // command. The mining counter measures broken blocks, not possession.
        if((!wood&&logs<3)||(wood&&cobble<3)){
            var drop=body.serverLevel().getEntitiesOfClass(
                net.minecraft.world.entity.item.ItemEntity.class,body.getBoundingBox().inflate(6),
                e->e.isAlive() && body.hasLineOfSight(e) &&
                    (wood?e.getItem().is(Items.COBBLESTONE):e.getItem().is(ItemTags.LOGS)))
                .stream().min(java.util.Comparator.comparingDouble(e->body.distanceToSqr(e))).orElse(null);
            if(drop!=null && !("pickup".equals(previousAction)&&repeats>=2)){
                var args=new JsonObject();
                args.addProperty("item_id",BuiltInRegistries.ITEM.getKey(drop.getItem().getItem()).toString());
                args.addProperty("radius",6);args.addProperty("count",Math.min(64,drop.getItem().getCount()));
                dispatch(state,ticks,"collect_items",args,"pickup");return;
            }
        }
        if(wood && cobble<3){
            mine(state,ticks,"minecraft:stone",3-cobble);return;
        }
        int plankNeed=(table==null&&tables==0?4:0)+(sticks<2?2:0)+(wood?0:3);
        if(planks<plankNeed){
            String recipe=plankRecipe(body);
            if(logs>0&&recipe!=null){
                int batches=Math.min(logs,Math.max(1,(plankNeed-planks+3)/4));
                var a=new JsonObject();a.addProperty("recipe_id",recipe);a.addProperty("count",batches);
                // CraftTool desired_total refers to this exact species, not all planks.
                int exact=0;for(int i=0;i<body.getInventory().getContainerSize();i++){
                    var st=body.getInventory().getItem(i);
                    if(!st.isEmpty()&&BuiltInRegistries.ITEM.getKey(st.getItem()).toString().equals(recipe))exact+=st.getCount();
                }
                a.addProperty("desired_total",exact+batches*4);
                dispatch(state,ticks,"craft",a,recipe);return;
            }
            mine(state,ticks,"#minecraft:logs",Math.max(1,(plankNeed-planks+3)/4));return;
        }
        if(sticks<2){craft(state,ticks,"minecraft:stick",1,4);return;}
        if(table==null){
            if(tables==0){craft(state,ticks,"minecraft:crafting_table",1,1);return;}
            BlockPos target=placement(body);
            if(target==null){explore(state,ticks);return;}
            var args=new JsonObject();args.addProperty("mode","place");args.addProperty("block_type","minecraft:crafting_table");
            var positions=new JsonArray();var xyz=new JsonArray();xyz.add(target.getX());xyz.add(target.getY());xyz.add(target.getZ());
            positions.add(xyz);args.add("positions",positions);
            dispatch(state,ticks,"build",args,"place_table");return;
        }
        craft(state,ticks,wood?"minecraft:stone_pickaxe":"minecraft:wooden_pickaxe",1,1);
    }
    private void craft(MineAgentEngine.CompanionState state,long ticks,String recipe,int batches,int desired){
        var a=new JsonObject();a.addProperty("recipe_id",recipe);a.addProperty("count",batches);a.addProperty("desired_total",desired);
        // The supervisor has already checked local possession and visible table.
        a.addProperty("bypass_reuse_check",true);
        dispatch(state,ticks,"craft",a,recipe);
    }
    private void mine(MineAgentEngine.CompanionState s,long ticks,String id,int count){
        String key="mine:"+id;
        if(key.equals(previousAction)&&repeats>=1){explore(s,ticks);return;}
        var a=new JsonObject();a.addProperty("block_type",id);a.addProperty("count",Math.max(1,count));a.addProperty("radius",16);
        dispatch(s,ticks,"auto_mine",a,key);
    }
    private void dispatch(MineAgentEngine.CompanionState state,long ticks,String tool,JsonObject a,String key){
        nextAction=ticks+12;
        if(key.equals(previousAction))repeats++;else{previousAction=key;repeats=1;}
        String call="wty_bootstrap_"+UUID.randomUUID();
        System.out.println("[WTY LAB] DIRECT "+tool+" "+a+" attempt="+repeats);
        try {
            var registered=ToolRegistry.get(tool).orElseThrow();
            if(registered.dispatchesAsyncTask()){
                pendingId=call;pendingTool=tool;submittedAt=ticks;
            }
            registered.onServerCall(call,a,state.companion,reply->{
                System.out.println("[WTY LAB] DIRECT RECEIPT "+tool+" "+reply);
                var result=JsonParser.parseString(reply).getAsJsonObject();
                if(result.has("error")||(result.has("success")&&!result.get("success").getAsBoolean())){
                    pendingId=null;pendingTool=null;nextAction=ticks+20;
                }else if(!registered.dispatchesAsyncTask()){
                    nextAction=ticks+4;
                }
            });
        }catch(RuntimeException e){
            pendingId=null;pendingTool=null;nextAction=ticks+20;
            System.err.println("[WTY LAB] DIRECT FAILED "+tool+": "+e);
        }
    }
    private static BlockPos nearTable(ServerPlayer p){
        var l=p.serverLevel();var o=p.blockPosition();
        for(BlockPos pos:BlockPos.betweenClosed(o.offset(-3,-1,-3),o.offset(3,1,3))){
            if(l.isLoaded(pos)&&pos.distToCenterSqr(p.position())<=16&&l.getBlockState(pos).is(Blocks.CRAFTING_TABLE)
                &&VisibleBlocks.visible(l,o,pos))return pos.immutable();
        }return null;
    }
    private static BlockPos placement(ServerPlayer p){
        var o=p.blockPosition();var l=p.serverLevel();
        for(Direction d:Direction.Plane.HORIZONTAL){
            BlockPos pos=o.relative(d,2);
            if(l.isLoaded(pos)&&l.isLoaded(pos.below())&&l.getBlockState(pos).isAir()&&
               l.getBlockState(pos.above()).isAir()&&l.getBlockState(pos.below()).isFaceSturdy(l,pos.below(),Direction.UP)&&
               VisibleBlocks.visible(l,o,pos.below()))return pos;
        }return null;
    }
    private void explore(MineAgentEngine.CompanionState s,long ticks){
        var p=s.companion.serverPlayer();var l=p.serverLevel();var o=p.blockPosition();
        // Preserve visited places across failed searches. Try different ranges
        // and elevations instead of bouncing between two old destinations.
        if(visits.stream().noneMatch(v->v.distSqr(o)<9)){visits.addLast(o.immutable());}
        while(visits.size()>40)visits.removeFirst();
        BlockPos best=null;double score=Double.NEGATIVE_INFINITY;
        int start=heading++%16;
        for(int k=0;k<16;k++){
            double angle=((start+k)%16)*Math.PI/8;
            for(int radius:new int[]{6,10,14,3}){
                int dx=(int)Math.round(Math.cos(angle)*radius),dz=(int)Math.round(Math.sin(angle)*radius);
                for(int dy:new int[]{0,1,-1,2,-2,3,-3}){
                    BlockPos t=o.offset(dx,dy,dz);BlockPos floor=t.below();
                    if(!l.isLoaded(t)||!l.isLoaded(floor)||!l.isLoaded(t.above()))continue;
                    if(!l.getBlockState(t).isAir()||!l.getBlockState(t.above()).isAir()||
                        !l.getBlockState(floor).isFaceSturdy(l,floor,Direction.UP))continue;
                    double separation=visits.stream().mapToDouble(v->v.distSqr(t)).min().orElse(999);
                    if(separation<16)continue;
                    if(!VisibleBlocks.visible(l,o,floor))continue;
                    double value=Math.min(separation,225)-Math.abs(dy)*8-radius*0.25;
                    if(value>score){score=value;best=t.immutable();}
                }
            }
        }
        if(best!=null){
            visits.addLast(best);while(visits.size()>40)visits.removeFirst();
            explorationMisses=0;
            var a=new JsonObject();a.addProperty("goal_mode","xzy");a.addProperty("x",best.getX());a.addProperty("y",best.getY());a.addProperty("z",best.getZ());
            dispatch(s,ticks,"goto",a,"explore");return;
        }
        // Keep exclusions, but after a prolonged dead end gradually age out
        // one old entry instead of forgetting the entire history at once.
        if(++explorationMisses%4==0&&!visits.isEmpty())visits.removeFirst();
        previousAction="";repeats=0;nextAction=ticks+40;
        System.out.println("[WTY LAB] Bootstrap: no new visible safe destination; visited="+visits.size()+" misses="+explorationMisses);
    }
}
