package wasthatyou.darkness.events;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.FurnaceBlockEntity;
import net.minecraft.world.phys.Vec3;

/** Small, bounded Minecraft action executor. Recipe validity and inventory quantities are authoritative. */
final class PresenceSurvival {
    private int age, hunger=20, lastObservedAttack=-1, nextAction, nextHit, eatingCount;
    private ItemStack eating=ItemStack.EMPTY;
    private ItemStack observedFood=ItemStack.EMPTY;
    private BlockPos furnace;
    private int furnaceRouteAt,tableRouteAt,furnaceJobSince=-1;
    private BlockPos blockedTable;
    private int blockedTableUntil;
    boolean smeltingWork(){return furnace!=null;}
    void resetWorkAttempt(){furnace=null;furnaceJobSince=-1;furnaceRouteAt=0;tableRouteAt=0;}
    private BlockPos rejectedFurnace;
    private int rejectedFurnaceUntil;
    PresenceIronPlan.Plan progression(OtherPresenceEntity b,ServerLevel l,SimpleContainer inv,PresenceStrategy.Stock stock,PresenceStrategy.Objective objective,boolean search){
        return progression(b,l,inv,stock,objective,search,false);
    }
    PresenceIronPlan.Plan progression(OtherPresenceEntity b,ServerLevel l,SimpleContainer inv,PresenceStrategy.Stock stock,PresenceStrategy.Objective objective,boolean search,boolean exposedOre){
        return progression(b,l,inv,stock,objective,search,exposedOre,false);
    }
    PresenceIronPlan.Plan progression(OtherPresenceEntity b,ServerLevel l,SimpleContainer inv,PresenceStrategy.Stock stock,PresenceStrategy.Objective objective,boolean search,boolean exposedOre,boolean visibleCoal){
        if(objective==PresenceStrategy.Objective.MAINTAIN) return new PresenceIronPlan.Plan(objective,List.of());
        boolean tools=objective==PresenceStrategy.Objective.IRON_TOOLS;
        int cost=PresenceKnowledge.nextIronCost(stock, nextArmorCost(b,inv));
        var known=knownFurnace(b,l);
        var f=known!=null&&l.getBlockEntity(known) instanceof FurnaceBlockEntity furnaceEntity?furnaceEntity:null;
        boolean ready=f!=null&&(!f.getItem(1).isEmpty()||l.getBlockState(known).getValue(net.minecraft.world.level.block.AbstractFurnaceBlock.LIT));
        return PresenceIronPlan.resolve(stock,new PresenceIronPlan.Supply(stock.logs(),stock.planks(),stock.sticks(),stock.stone(),stock.torches(),total(b,inv,PresenceSurvival::coal),stock.rawIron(),stock.iron(),cost,tools,knowsCraftingTable(b,l),total(b,inv,x->x.is(Items.CRAFTING_TABLE))>0,known!=null,total(b,inv,x->x.is(Items.FURNACE))>0,f!=null&&!f.getItem(2).isEmpty(),f!=null&&!f.getItem(0).isEmpty(),ready,search),exposedOre,visibleCoal);
    }
    boolean hasFuel(OtherPresenceEntity b,SimpleContainer inv){return total(b,inv,this::fuel)>0;}
    boolean foodNeedsFuel(OtherPresenceEntity b,SimpleContainer inv){return hunger<17&&hasCookableFood(b,inv)&&!hasFuel(b,inv);}
    boolean retainFurnaceForFood(OtherPresenceEntity b,SimpleContainer inv){return hunger<17&&hasCookableFood(b,inv);}
    private BlockPos ownFurnace(ServerLevel l){
        var pos=PresenceMemory.get(l).workFurnace(l);
        if(pos!=null&&l.hasChunkAt(pos)&&!(l.getBlockEntity(pos) instanceof FurnaceBlockEntity)){PresenceMemory.get(l).rememberFurnace(l,null);return null;}
        return pos;
    }
    boolean hasKnownFurnace(OtherPresenceEntity b,ServerLevel l){return knownFurnace(b,l)!=null;}
    private BlockPos knownFurnace(OtherPresenceEntity b,ServerLevel l){
        var own=ownFurnace(l);
        if(own!=null&&l.hasChunkAt(own)&&(!b.soloActive()||PresenceMemory.get(l).ownsFurnace(l,own))&&b.distanceToSqr(Vec3.atCenterOf(own))<=64*64&&!(own.equals(rejectedFurnace)&&age<rejectedFurnaceUntil))return own;
        // Free survival never adopts another player's furnace as its portable property.
        if(b.soloActive())return null;
        return nearby(b,l,p->!(p.equals(rejectedFurnace)&&age<rejectedFurnaceUntil)&&l.getBlockEntity(p) instanceof FurnaceBlockEntity f&&f.getItem(0).isEmpty()&&f.getItem(2).isEmpty());
    }
    private boolean approachStation(OtherPresenceEntity b,ServerLevel l,BlockPos station,double speed){
        if(!b.getNavigation().isDone())return true;
        for(var dir:net.minecraft.core.Direction.Plane.HORIZONTAL)for(int dy:new int[]{0,-1,1}){
            var stand=station.relative(dir).above(dy);
            if(!OtherPresenceEvents.validGround(l,stand))continue;
            var path=b.getNavigation().createPath(stand,0);
            if(path!=null&&path.canReach()&&b.getNavigation().moveTo(path,speed))return true;
        }
        return b.engineerToward(l,station);
    }
    private final PresenceCombatPlanner combat=new PresenceCombatPlanner();
    void combatMaintenance(OtherPresenceEntity b,SimpleContainer inv,int tick){combat.maintenance(b,inv,tick);}
    private LivingEntity combatTarget;
    private int nextThreatScan,nextRetreat,kiteUntil;
    private Creeper retreatingCreeper;
    private float retreatHealth;
    private String last="idle";
    final PresencePortableStations portable=new PresencePortableStations();
    private BlockPos rememberedTable;
    private String tableDimension="";
    private int lastTableScan=-1000,lastTableCraft=-1000;
    void pauseForLesson(OtherPresenceEntity body){
        if(body.isUsingItem())body.stopUsingItem();
        combat.release(body,body.recoveryInventory());eating=ItemStack.EMPTY;combatTarget=null;retreatingCreeper=null;kiteUntil=0;
    }
    private int exertion;
    void advanceAge(int tick,OtherPresenceEntity body){
        age=tick;
        int effort=body.isSprinting()?4:body.getDeltaMovement().horizontalDistanceSqr()>.0025||body.isInWater()?2:1;
        if(body.swinging)effort++;
        exertion+=effort;
        if(exertion>=2400){exertion-=2400;hunger=Math.max(0,hunger-1);}
    }
    int hunger(){return hunger;}
    void acceptExternalHunger(int value){hunger=Math.max(0,Math.min(20,value));}
    String status(){return "stations="+portable.status()+",hunger="+hunger+",last="+last+",furnace="+furnace+",combat="+combat.status(age)+",attackReady="+Math.max(0,nextHit-age);}
    private static boolean permitted(ServerLevel level){return level.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING);}
    private static int find(SimpleContainer inventory,Predicate<ItemStack> test){
        for(int i=0;i<inventory.getContainerSize();i++)if(!inventory.getItem(i).isEmpty()&&test.test(inventory.getItem(i)))return i;
        return -1;
    }
    private static int count(SimpleContainer inventory,Predicate<ItemStack> test){
        int n=0;for(int i=0;i<inventory.getContainerSize();i++)if(test.test(inventory.getItem(i)))n+=inventory.getItem(i).getCount();return n;
    }
    private static void equip(OtherPresenceEntity body,SimpleContainer inventory,int slot){
        ItemStack chosen=inventory.getItem(slot);
        inventory.setItem(slot,body.getMainHandItem());body.setItemSlot(EquipmentSlot.MAINHAND,chosen);
    }
    private static void animate(OtherPresenceEntity body,BlockPos at){
        body.lookAtPoint(Vec3.atCenterOf(at));body.swing(InteractionHand.MAIN_HAND);
    }
    private static BlockPos nearby(OtherPresenceEntity body,ServerLevel level,Predicate<BlockPos> predicate){
        var at=body.blockPosition();BlockPos best=null;double distance=10;
        for(BlockPos p:BlockPos.betweenClosed(at.offset(-3,-1,-3),at.offset(3,2,3))){
            double d=body.distanceToSqr(Vec3.atCenterOf(p));
            if(d>=distance||!level.hasChunkAt(p)||!predicate.test(p)||!body.visibleBlock(level,p))continue;
            best=p.immutable();distance=d;
        }
        return best;
    }
    void observe(OtherPresenceEntity body,ServerLevel level,ServerPlayer player){
        if(!body.perceives(player)||body.distanceToSqr(player)>144){observedFood=ItemStack.EMPTY;return;}
        var memory=PresenceMemory.get(level);
        var using=player.getUseItem();
        if(player.isUsingItem()&&using.has(DataComponents.FOOD)){
            if(observedFood.isEmpty()||!ItemStack.isSameItemSameComponents(observedFood,using))memory.learnSkill(using,"eat");
            observedFood=using.copyWithCount(1);
        }else observedFood=ItemStack.EMPTY;
        if(player.getLastHurtMobTimestamp()!=lastObservedAttack){
            lastObservedAttack=player.getLastHurtMobTimestamp();
            var target=player.getLastHurtMob();
            if(target instanceof Monster&&body.perceives(target)&&body.distanceToSqr(target)<256)
                memory.learnSkill(player.getMainHandItem(),"melee");
        }
    }
    private static int foodScore(ItemStack x,Predicate<ItemStack> usable,boolean desperate){
        if(!usable.test(x))return -1;
        if(!desperate&&(rawFood(x)||x.is(Items.ROTTEN_FLESH)))return -1;
        var food=x.get(DataComponents.FOOD);
        return food==null?-1:food.nutrition()*10+(rawFood(x)?0:5);
    }
    int eat(OtherPresenceEntity body,ServerLevel level,SimpleContainer inventory,boolean instructed){
        var memory=PresenceMemory.get(level);
        if(!eating.isEmpty()){
            if(body.isUsingItem()){body.getNavigation().stop();return 0;}
            var held=body.getMainHandItem();
            boolean consumed=!ItemStack.isSameItemSameComponents(eating,held)||held.getCount()<eatingCount;
            if(consumed){
                var food=eating.get(DataComponents.FOOD);
                if(food!=null){hunger=Math.min(20,hunger+food.nutrition());body.heal(Math.min(4,food.nutrition()/2f));}
                memory.learnSkill(eating,"eat");last="ate";
            }
            eating=ItemStack.EMPTY;return consumed?1:-1;
        }
        Predicate<ItemStack> usable=s->s.has(DataComponents.FOOD)&&(instructed||memory.skill(s,"eat")>0)&&!s.is(Items.POISONOUS_POTATO)&&!s.is(Items.SPIDER_EYE)&&!s.is(Items.PUFFERFISH);
        boolean desperate=PresenceSurvivalRules.urgentFood(hunger,body.getHealth(),body.getMaxHealth());
        int slot=-1,best=foodScore(body.getMainHandItem(),usable,desperate);
        for(int i=0;i<inventory.getContainerSize();i++){
            int score=foodScore(inventory.getItem(i),usable,desperate);
            if(score>best){best=score;slot=i;}
        }
        if(best<0)return -1;
        if(slot>=0)equip(body,inventory,slot);
        var held=body.getMainHandItem();
        eating=held.copyWithCount(1);eatingCount=held.getCount();body.getNavigation().stop();
        body.startUsingItem(InteractionHand.MAIN_HAND);last="eating";return 0;
    }
    private boolean recipe(OtherPresenceEntity body,ServerLevel level,SimpleContainer inventory,int w,int h,List<Predicate<ItemStack>> pattern,Predicate<ItemStack> desired,boolean instructed){
        int[] used=new int[inventory.getContainerSize()];
        var stacks=new ArrayList<ItemStack>();
        for(var ingredient:pattern){
            if(ingredient==null){stacks.add(ItemStack.EMPTY);continue;}
            int slot=-1;for(int i=0;i<used.length;i++){
                var item=inventory.getItem(i);
                if(!item.isEmpty()&&item.getCount()>used[i]&&ingredient.test(item)){slot=i;break;}
            }
            if(slot<0)return false;
            used[slot]++;stacks.add(inventory.getItem(slot).copyWithCount(1));
        }
        var input=CraftingInput.of(w,h,stacks);
        var match=level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING,input,level);
        if(match.isEmpty())return false;
        var recipe=match.get().value();var out=recipe.assemble(input,level.registryAccess());
        if(out.isEmpty()||!desired.test(out))return false;
        var memory=PresenceMemory.get(level);String skill="craft_"+match.get().id();
        if(!instructed&&memory.skill(out,skill)==0)return false;
        var trial=new SimpleContainer(inventory.getContainerSize());
        for(int i=0;i<used.length;i++){var stack=inventory.getItem(i).copy();stack.shrink(used[i]);trial.setItem(i,stack);}
        if(!trial.addItem(out.copy()).isEmpty())return false;
        for(var remainder:recipe.getRemainingItems(input))if(!remainder.isEmpty()&&!trial.addItem(remainder.copy()).isEmpty())return false;
        for(int i=0;i<used.length;i++)inventory.setItem(i,trial.getItem(i));
        inventory.setChanged();memory.learnSkill(out,skill);body.swing(InteractionHand.MAIN_HAND);last="crafted "+out.getItem();return true;
    }
    boolean ripeFood(ServerLevel level,BlockPos pos){
        if(!level.hasChunkAt(pos))return false;
        var state=level.getBlockState(pos);
        return (state.is(Blocks.CARROTS)||state.is(Blocks.POTATOES)||state.is(Blocks.WHEAT)||state.is(Blocks.BEETROOTS))&&state.getBlock() instanceof net.minecraft.world.level.block.CropBlock crop&&crop.isMaxAge(state);
    }
    BlockPos findFood(OtherPresenceEntity body,ServerLevel level){
        BlockPos best=null;double distance=81;
        var origin=body.blockPosition();
        for(BlockPos pos:BlockPos.betweenClosed(origin.offset(-8,-2,-8),origin.offset(8,2,8))){
            double d=body.distanceToSqr(Vec3.atCenterOf(pos));
            if(d<distance&&ripeFood(level,pos)&&body.visibleBlock(level,pos)){best=pos.immutable();distance=d;}
        }
        return best;
    }
    boolean harvestFood(OtherPresenceEntity body,ServerLevel level,SimpleContainer inventory,BlockPos pos){
        if(!permitted(level)||!ripeFood(level,pos)||!body.visibleBlock(level,pos)||body.distanceToSqr(Vec3.atCenterOf(pos))>6.25)return false;
        if(!body.aimBlock(level,pos))return false;
        var state=level.getBlockState(pos);
        var crop=(net.minecraft.world.level.block.CropBlock)state.getBlock();
        var seed=state.is(Blocks.CARROTS)?Items.CARROT:state.is(Blocks.POTATOES)?Items.POTATO:state.is(Blocks.WHEAT)?Items.WHEAT_SEEDS:Items.BEETROOT_SEEDS;
        var drops=net.minecraft.world.level.block.Block.getDrops(state,level,pos,null,body,ItemStack.EMPTY);
        boolean replanted=false;
        var harvested=new ArrayList<ItemStack>();
        for(var raw:drops){
            var stack=raw.copy();
            if(!replanted&&stack.is(seed)){stack.shrink(1);replanted=true;}
            if(!stack.isEmpty())harvested.add(stack);
        }
        if(!replanted||harvested.isEmpty()||!level.setBlockAndUpdate(pos,crop.getStateForAge(0)))return false;
        for(var stack:harvested)net.minecraft.world.level.block.Block.popResource(level,pos,stack);
        body.rememberDrop(pos);animate(body,pos);last="harvested_and_replanted";return true;
    }
    private static int armorScore(ItemStack stack){
        if(!(stack.getItem() instanceof net.minecraft.world.item.ArmorItem armor))return -1;
        return armor.getDefense()*100+Math.max(0,stack.getMaxDamage()-stack.getDamageValue())/20;
    }
    void equipArmor(OtherPresenceEntity body,ServerLevel level,SimpleContainer inventory){
        for(int i=0;i<inventory.getContainerSize();i++){
            var candidate=inventory.getItem(i);
            if(!(candidate.getItem() instanceof net.minecraft.world.item.ArmorItem armor))continue;
            var slot=armor.getEquipmentSlot();var old=body.getItemBySlot(slot);
            if(armorScore(candidate)<=armorScore(old))continue;
            if(candidate.getCount()!=1)continue;
            inventory.setItem(i,old);body.setItemSlot(slot,candidate);
            PresenceMemory.get(level).learnSkill(candidate,"equip_armor");inventory.setChanged();
        }
    }
    private static boolean coal(ItemStack x){return x.is(Items.COAL)||x.is(Items.CHARCOAL);}
    private static boolean timber(ItemStack x){return x.is(ItemTags.LOGS)&&!x.isEmpty();}
    private static boolean rawFood(ItemStack x){return x.is(Items.BEEF)||x.is(Items.PORKCHOP)||x.is(Items.CHICKEN)||x.is(Items.MUTTON)||x.is(Items.RABBIT)||x.is(Items.COD)||x.is(Items.SALMON)||x.is(Items.POTATO);}
    private static boolean rawOre(ItemStack x){return x.is(Items.RAW_IRON)||x.is(Items.RAW_GOLD)||x.is(Items.RAW_COPPER);}
    private static int total(OtherPresenceEntity b,SimpleContainer inv,Predicate<ItemStack> test){
        return count(inv,test)+(test.test(b.getMainHandItem())?b.getMainHandItem().getCount():0)+(test.test(b.getOffhandItem())?b.getOffhandItem().getCount():0);
    }
    boolean hasCookableFood(OtherPresenceEntity b,SimpleContainer inv){return total(b,inv,PresenceSurvival::rawFood)>0;}
    boolean needsLight(OtherPresenceEntity b,SimpleContainer inv){
        return total(b,inv,x->x.is(Items.TORCH))<8;
    }
    private boolean charcoalNeeded(OtherPresenceEntity b,SimpleContainer inv){
        return needsLight(b,inv)&&total(b,inv,PresenceSurvival::coal)<3;
    }
    private boolean basicCraftNeeded(OtherPresenceEntity b,SimpleContainer inv){
        int sticks=total(b,inv,x->x.is(Items.STICK)),planks=total(b,inv,x->x.is(ItemTags.PLANKS));
        int iron=total(b,inv,x->x.is(Items.IRON_INGOT)),stone=total(b,inv,x->x.is(Items.COBBLESTONE)||x.is(Items.COBBLED_DEEPSLATE));
        return total(b,inv,x->x.is(Items.WHEAT))>=3||
            iron>=1&&planks>=6&&total(b,inv,x->x.is(Items.SHIELD))==0||
            iron>=3&&sticks>=2&&bestTier(b,inv,PresenceSurvival::axeTier)<3||
            stone>=1&&sticks>=2&&total(b,inv,x->x.is(Items.WOODEN_SHOVEL)||x.is(Items.STONE_SHOVEL)||x.is(Items.IRON_SHOVEL)||x.is(Items.DIAMOND_SHOVEL)||x.is(Items.NETHERITE_SHOVEL))==0;
    }
    private boolean wantsFurnace(OtherPresenceEntity b,SimpleContainer inv){
        return charcoalNeeded(b,inv)||total(b,inv,PresenceSurvival::rawOre)>0||total(b,inv,PresenceSurvival::rawFood)>0;
    }
    private boolean fuel(ItemStack x){
        return coal(x)||x.is(ItemTags.PLANKS)||timber(x);
    }
    private boolean usefulSmeltingInput(OtherPresenceEntity b,SimpleContainer inv,ItemStack stack){
        return rawOre(stack)||rawFood(stack)||charcoalNeeded(b,inv)&&timber(stack);
    }
    private boolean putHeldAway(OtherPresenceEntity b,SimpleContainer inv){
        var held=b.getMainHandItem();
        if(held.isEmpty())return true;
        var remainder=inv.addItem(held.copy());
        b.setItemSlot(EquipmentSlot.MAINHAND,remainder);
        inv.setChanged();return remainder.isEmpty();
    }
    // Emergency light can be crafted using known carried materials, without
    // locating hidden blocks or needing a crafting station.
    boolean craftLight(OtherPresenceEntity b,ServerLevel l,SimpleContainer inv){
        if(!needsLight(b,inv)||total(b,inv,PresenceSurvival::coal)==0)return false;
        putHeldAway(b,inv);
        if(count(inv,x->x.is(Items.STICK))==0){
            if(count(inv,x->x.is(ItemTags.PLANKS))<2&&recipe(b,l,inv,1,1,List.of(PresenceSurvival::timber),x->x.is(ItemTags.PLANKS),true))return true;
            return recipe(b,l,inv,1,2,List.of(x->x.is(ItemTags.PLANKS),x->x.is(ItemTags.PLANKS)),x->x.is(Items.STICK),true);
        }
        return recipe(b,l,inv,1,2,List.of(PresenceSurvival::coal,x->x.is(Items.STICK)),x->x.is(Items.TORCH),true);
    }
    // One dependency at a time, with fallback to the ordinary autonomous planner.
    PresencePlayerBrain.Goal survivalGoal(OtherPresenceEntity b,ServerLevel l,SimpleContainer inv,boolean pick,boolean table,boolean nearTable,int stone,int logs,int planks,int sticks){
        var G=PresencePlayerBrain.Goal.NONE;
        if(!pick)return G;
        if(hunger<17&&hasCookableFood(b,inv)){
            if(needsSmelting(b,l,inv))return PresencePlayerBrain.Goal.SMELT;
            if(!hasFuel(b,inv))return PresencePlayerBrain.Goal.WOOD;
            if(shouldPlaceFurnace(b,l,inv))return PresencePlayerBrain.Goal.FURNACE;
        }
        if(needsLight(b,inv)&&total(b,inv,PresenceSurvival::coal)>0){
            if(sticks>0||planks>=2||logs>0)return PresencePlayerBrain.Goal.CRAFT;
            return PresencePlayerBrain.Goal.WOOD;
        }
        if(wantsFurnace(b,inv)||needsSmelting(b,l,inv)){
            if(needsSmelting(b,l,inv))return PresencePlayerBrain.Goal.SMELT;
            if(shouldPlaceFurnace(b,l,inv))return PresencePlayerBrain.Goal.FURNACE;
            boolean station=knownFurnace(b,l)!=null;
            if(!station&&total(b,inv,x->x.is(Items.FURNACE))==0){
                if(stone<8)return PresencePlayerBrain.Goal.MINE;
                if(nearTable)return PresencePlayerBrain.Goal.CRAFT;
                if(table)return PresencePlayerBrain.Goal.STATION;
                if(planks>=4||logs>0)return PresencePlayerBrain.Goal.CRAFT;
                return PresencePlayerBrain.Goal.WOOD;
            }
            if(!hasFuel(b,inv)||charcoalNeeded(b,inv)&&(logs==0||total(b,inv,this::fuel)<2))return PresencePlayerBrain.Goal.WOOD;
        }
        if(wantsUpgrade(b,inv)||basicCraftNeeded(b,inv)){
            if(nearTable)return PresencePlayerBrain.Goal.CRAFT;
            if(table)return PresencePlayerBrain.Goal.STATION;
            if(planks>=4||logs>0)return PresencePlayerBrain.Goal.CRAFT;
        }
        if(storageNeeded(b,l,inv)){
            if(nearby(b,l,p->ownedChest(l,p))!=null)return PresencePlayerBrain.Goal.STORE;
            if(total(b,inv,x->x.is(Items.CHEST))>0)return PresencePlayerBrain.Goal.STORE;
            if(planks>=8&&nearTable)return PresencePlayerBrain.Goal.CRAFT;
            if(table&&!nearTable)return PresencePlayerBrain.Goal.STATION;
            if(logs>0||planks>=4&&!nearTable)return PresencePlayerBrain.Goal.CRAFT;
        }
        return G;
    }
    boolean needsSmelting(OtherPresenceEntity body,ServerLevel level,SimpleContainer inventory){
        var own=ownFurnace(level);
        if(own!=null&&level.hasChunkAt(own)&&body.distanceToSqr(Vec3.atCenterOf(own))<=64*64&&level.getBlockEntity(own) instanceof FurnaceBlockEntity f){
            if(!f.getItem(2).isEmpty())return true;
            if(!f.getItem(0).isEmpty())return !f.getItem(1).isEmpty()||hasFuel(body,inventory)||level.getBlockState(own).getValue(net.minecraft.world.level.block.AbstractFurnaceBlock.LIT);
        }
        return wantsFurnace(body,inventory)&&total(body,inventory,x->usefulSmeltingInput(body,inventory,x))>0&&hasFuel(body,inventory)&&knownFurnace(body,level)!=null;
    }
    boolean shouldPlaceFurnace(OtherPresenceEntity body,ServerLevel level,SimpleContainer inventory){
        return PresenceStationCommitment.canPlace(total(body,inventory,x->x.is(Items.FURNACE))>0,knownFurnace(body,level)!=null,total(body,inventory,x->usefulSmeltingInput(body,inventory,x))>0,hasFuel(body,inventory));
    }
    private static boolean stationGround(ServerLevel level,BlockPos pos){
        return level.hasChunkAt(pos)&&level.hasChunkAt(pos.below())&&level.getWorldBorder().isWithinBounds(pos)&&level.getBlockState(pos).isAir()&&level.getFluidState(pos).isEmpty()&&level.getBlockState(pos.below()).isSolidRender(level,pos.below());
    }
    static boolean stationWorksite(ServerLevel level,BlockPos stand){
        if(!OtherPresenceEvents.validGround(level,stand)||!level.getFluidState(stand).isEmpty())return false;
        for(var d:net.minecraft.core.Direction.Plane.HORIZONTAL)if(stationGround(level,stand.relative(d)))return true;
        return false;
    }
    private static java.util.List<BlockPos> stationPositions(OtherPresenceEntity body,ServerLevel level){
        var origin=body.blockPosition();var candidates=new java.util.ArrayList<BlockPos>();
        for(var q:BlockPos.betweenClosed(origin.offset(-3,-2,-3),origin.offset(3,1,3))){
            if(!stationGround(level,q)||body.getEyePosition().distanceToSqr(Vec3.atCenterOf(q))>16||body.getBoundingBox().intersects(new net.minecraft.world.phys.AABB(q))||!body.visibleBlock(level,q)||!level.getEntities(body,new net.minecraft.world.phys.AABB(q)).isEmpty())continue;
            candidates.add(q.immutable());
        }
        candidates.sort(java.util.Comparator.comparingDouble(q->body.getEyePosition().distanceToSqr(Vec3.atCenterOf(q))));
        return candidates;
    }
    boolean placeFurnace(OtherPresenceEntity body,ServerLevel level,SimpleContainer inventory){
        if(!permitted(level)||body.soloActive()&&knownFurnace(body,level)!=null)return false;
        putHeldAway(body,inventory);int slot=find(inventory,x->x.is(Items.FURNACE));if(slot<0)return false;
        for(var pos:stationPositions(body,level)){
            if(!body.aimPlacement(level,pos)){if(body.aimPending())return false;continue;}
            equip(body,inventory,slot);animate(body,pos);
            if(!level.setBlockAndUpdate(pos,body.orientedPlacement(level,Blocks.FURNACE.defaultBlockState(),pos)))return false;
            PresenceMemory.get(level).placedWorkFurnace(level,pos);
            body.getMainHandItem().shrink(1);inventory.setChanged();last="furnace_placed";return true;
        }
        return false;
    }
    private void rememberTable(ServerLevel level,BlockPos pos){rememberedTable=pos.immutable();tableDimension=level.dimension().location().toString();}
    boolean hasCraftingTable(OtherPresenceEntity body,ServerLevel level){
        var p=nearby(body,level,q->level.getBlockState(q).is(Blocks.CRAFTING_TABLE));
        if(p==null)return false;
        rememberTable(level,p);return true;
    }
    boolean knowsCraftingTable(OtherPresenceEntity body,ServerLevel level){
        var memory=PresenceMemory.get(level);var saved=memory.workTable(level);
        if(saved!=null&&level.hasChunkAt(saved)&&!level.getBlockState(saved).is(Blocks.CRAFTING_TABLE)){memory.rememberWorkTable(level,null);saved=null;}
        if(hasCraftingTable(body,level))return true;
        if(saved!=null&&level.hasChunkAt(saved)&&level.getBlockState(saved).is(Blocks.CRAFTING_TABLE)&&body.distanceToSqr(Vec3.atCenterOf(saved))<64*64&&!(saved.equals(blockedTable)&&age<blockedTableUntil)){rememberTable(level,saved);return true;}
        if(rememberedTable!=null&&!(rememberedTable.equals(blockedTable)&&age<blockedTableUntil)&&tableDimension.equals(level.dimension().location().toString())&&body.distanceToSqr(Vec3.atCenterOf(rememberedTable))<32*32&&level.hasChunkAt(rememberedTable)&&level.getBlockState(rememberedTable).is(Blocks.CRAFTING_TABLE))return true;
        if(age-lastTableScan<60)return false;
        lastTableScan=age;
        var origin=body.blockPosition();BlockPos best=null;double distance=12*12;
        for(var q:BlockPos.betweenClosed(origin.offset(-12,-3,-12),origin.offset(12,3,12))){
            if(!level.hasChunkAt(q)||!level.getBlockState(q).is(Blocks.CRAFTING_TABLE)||!body.visibleBlock(level,q)||q.equals(blockedTable)&&age<blockedTableUntil)continue;
            double d=body.distanceToSqr(Vec3.atCenterOf(q));if(d<distance){best=q.immutable();distance=d;}
        }
        if(best!=null){rememberTable(level,best);return true;}
        return false;
    }
    boolean approachCraftingTable(OtherPresenceEntity body,ServerLevel level){
        if(!knowsCraftingTable(body,level)||rememberedTable==null)return false;
        body.lookAtPoint(Vec3.atCenterOf(rememberedTable));
        if(approachStation(body,level,rememberedTable,.85))return true;
        blockedTable=rememberedTable;blockedTableUntil=age+400;rememberedTable=null;
        return false;
    }
    boolean needsTableForCraft(OtherPresenceEntity body,ServerLevel level,SimpleContainer inventory){
        int logs=count(inventory,x->x.is(ItemTags.LOGS)),planks=count(inventory,x->x.is(ItemTags.PLANKS)),sticks=count(inventory,x->x.is(Items.STICK));
        if(logs>0&&planks<12||planks>=2&&sticks<2)return false;
        if(needsLight(body,inventory)&&total(body,inventory,PresenceSurvival::coal)>0&&(sticks>0||planks>=2||logs>0))return false;
        boolean furnace=total(body,inventory,x->x.is(Items.FURNACE))==0&&count(inventory,x->x.is(Items.COBBLESTONE)||x.is(Items.COBBLED_DEEPSLATE))>=8&&wantsFurnace(body,inventory)&&nearby(body,level,p->level.getBlockEntity(p) instanceof FurnaceBlockEntity)==null;
        boolean chest=storageNeeded(body,level,inventory)&&total(body,inventory,x->x.is(Items.CHEST))==0&&nearby(body,level,p->ownedChest(level,p))==null;
        return bestTier(body,inventory,PresenceSurvival::pickTier)==0||wantsUpgrade(body,inventory)||furnace||chest||basicCraftNeeded(body,inventory);
    }
    boolean placeCraftingTable(OtherPresenceEntity body,ServerLevel level,SimpleContainer inventory){
        if(!permitted(level))return false;
        // An already available station satisfies the intention without placing a duplicate.
        if(knowsCraftingTable(body,level))return true;
        putHeldAway(body,inventory);int slot=find(inventory,s->s.is(Items.CRAFTING_TABLE));if(slot<0)return false;
        for(var pos:stationPositions(body,level)){
            if(!body.aimPlacement(level,pos)){if(body.aimPending())return false;continue;}
            equip(body,inventory,slot);animate(body,pos);
            if(!level.setBlockAndUpdate(pos,Blocks.CRAFTING_TABLE.defaultBlockState()))return false;
            PresenceMemory.get(level).placedWorkTable(level,pos);
            body.getMainHandItem().shrink(1);inventory.setChanged();rememberTable(level,pos);last="station_placed";return true;
        }
        return false;
    }
    private static int swordTier(ItemStack stack){
        if(stack.isEmpty())return 0;
        if(stack.is(Items.NETHERITE_SWORD))return 5;
        if(stack.is(Items.DIAMOND_SWORD))return 4;
        if(stack.is(Items.IRON_SWORD))return 3;
        if(stack.is(Items.STONE_SWORD))return 2;
        if(stack.is(Items.WOODEN_SWORD)||stack.is(Items.GOLDEN_SWORD))return 1;
        return stack.getItem() instanceof SwordItem?2:0;
    }
    private static int pickTier(ItemStack stack){
        if(stack.isEmpty())return 0;
        if(stack.is(Items.NETHERITE_PICKAXE))return 5;
        if(stack.is(Items.DIAMOND_PICKAXE))return 4;
        if(stack.is(Items.IRON_PICKAXE))return 3;
        if(stack.is(Items.STONE_PICKAXE))return 2;
        if(stack.is(Items.WOODEN_PICKAXE)||stack.is(Items.GOLDEN_PICKAXE))return 1;
        return stack.is(ItemTags.PICKAXES)?2:0;
    }
    private static int bestTier(OtherPresenceEntity body,SimpleContainer inventory,java.util.function.ToIntFunction<ItemStack> tier){
        var held=body.getMainHandItem();
        int best=PresenceSurvivalRules.usableTool(held.getMaxDamage(),held.getDamageValue())?tier.applyAsInt(held):0;
        for(int i=0;i<inventory.getContainerSize();i++){
            var stack=inventory.getItem(i);
            if(PresenceSurvivalRules.usableTool(stack.getMaxDamage(),stack.getDamageValue()))best=Math.max(best,tier.applyAsInt(stack));
        }
        return best;
    }
    private static int axeTier(ItemStack stack){
        if(stack.is(Items.NETHERITE_AXE))return 5;
        if(stack.is(Items.DIAMOND_AXE))return 4;
        if(stack.is(Items.IRON_AXE))return 3;
        if(stack.is(Items.STONE_AXE))return 2;
        if(stack.is(Items.WOODEN_AXE)||stack.is(Items.GOLDEN_AXE))return 1;
        return 0;
    }
    PresenceStrategy.Stock strategicStock(OtherPresenceEntity b,SimpleContainer inv){
        int armor=0;
        for(var slot:new EquipmentSlot[]{EquipmentSlot.CHEST,EquipmentSlot.LEGS,EquipmentSlot.HEAD,EquipmentSlot.FEET}){
            int defense=slot==EquipmentSlot.CHEST?6:slot==EquipmentSlot.LEGS?5:2;
            if(armorScore(b.getItemBySlot(slot))<defense*100&&find(inv,x->x.getItem() instanceof net.minecraft.world.item.ArmorItem a&&a.getEquipmentSlot()==slot&&armorScore(x)>=defense*100)<0)
                armor+=slot==EquipmentSlot.CHEST?8:slot==EquipmentSlot.LEGS?7:slot==EquipmentSlot.HEAD?5:4;
        }
        return new PresenceStrategy.Stock(bestTier(b,inv,PresenceSurvival::pickTier),bestTier(b,inv,PresenceSurvival::swordTier),bestTier(b,inv,PresenceSurvival::axeTier),armor,
            total(b,inv,x->x.is(Items.IRON_INGOT)),total(b,inv,x->x.is(Items.RAW_IRON)),
            total(b,inv,x->x.is(Items.COBBLESTONE)||x.is(Items.COBBLED_DEEPSLATE)),total(b,inv,x->x.is(ItemTags.LOGS)),
            total(b,inv,x->x.is(ItemTags.PLANKS)),total(b,inv,x->x.is(Items.STICK)),total(b,inv,x->x.is(Items.TORCH)));
    }
    int nextArmorCost(OtherPresenceEntity b,SimpleContainer inv){
        int minimum=9;
        for(var slot:new EquipmentSlot[]{EquipmentSlot.CHEST,EquipmentSlot.LEGS,EquipmentSlot.HEAD,EquipmentSlot.FEET}){
            int defense=slot==EquipmentSlot.CHEST?6:slot==EquipmentSlot.LEGS?5:2;
            if(armorScore(b.getItemBySlot(slot))>=defense*100||find(inv,x->x.getItem() instanceof net.minecraft.world.item.ArmorItem a&&a.getEquipmentSlot()==slot&&armorScore(x)>=defense*100)>=0)continue;
            minimum=Math.min(minimum,slot==EquipmentSlot.CHEST?8:slot==EquipmentSlot.LEGS?7:slot==EquipmentSlot.HEAD?5:4);
        }
        return minimum;
    }
    private boolean armorNeeded(OtherPresenceEntity b,SimpleContainer inv){
        int iron=total(b,inv,x->x.is(Items.IRON_INGOT));
        if(bestTier(b,inv,PresenceSurvival::pickTier)<3)return false;
        for(var slot:new EquipmentSlot[]{EquipmentSlot.CHEST,EquipmentSlot.LEGS,EquipmentSlot.HEAD,EquipmentSlot.FEET}){
            int cost=slot==EquipmentSlot.CHEST?8:slot==EquipmentSlot.LEGS?7:slot==EquipmentSlot.HEAD?5:4;
            int defense=slot==EquipmentSlot.CHEST?6:slot==EquipmentSlot.LEGS?5:2;
            if(iron>=cost&&armorScore(b.getItemBySlot(slot))<defense*100&&find(inv,x->x.getItem() instanceof net.minecraft.world.item.ArmorItem armor&&armor.getEquipmentSlot()==slot&&armorScore(x)>=defense*100)<0)return true;
        }
        return false;
    }
    private boolean craftArmor(OtherPresenceEntity b,ServerLevel l,SimpleContainer inv,boolean instructed){
        if(bestTier(b,inv,PresenceSurvival::pickTier)<3)return false;
        Predicate<ItemStack> i=x->x.is(Items.IRON_INGOT);
        for(var slot:new EquipmentSlot[]{EquipmentSlot.CHEST,EquipmentSlot.LEGS,EquipmentSlot.HEAD,EquipmentSlot.FEET}){
            int defense=slot==EquipmentSlot.CHEST?6:slot==EquipmentSlot.LEGS?5:2;
            if(armorScore(b.getItemBySlot(slot))>=defense*100||find(inv,x->x.getItem() instanceof net.minecraft.world.item.ArmorItem armor&&armor.getEquipmentSlot()==slot&&armorScore(x)>=defense*100)>=0)continue;
            List<Predicate<ItemStack>> pattern=switch(slot){
                case CHEST -> java.util.Arrays.asList(i,null,i,i,i,i,i,i,i);
                case LEGS -> java.util.Arrays.asList(i,i,i,i,null,i,i,null,i);
                case HEAD -> java.util.Arrays.asList(i,i,i,i,null,i);
                case FEET -> java.util.Arrays.asList(i,null,i,i,null,i);
                default -> java.util.List.of();
            };
            int height=slot==EquipmentSlot.HEAD||slot==EquipmentSlot.FEET?2:3;
            if(recipe(b,l,inv,3,height,pattern,x->x.getItem() instanceof net.minecraft.world.item.ArmorItem armor&&armor.getEquipmentSlot()==slot,instructed))return true;
        }
        return false;
    }
    boolean wantsUpgrade(OtherPresenceEntity body,SimpleContainer inventory){
        int sword=bestTier(body,inventory,PresenceSurvival::swordTier),pick=bestTier(body,inventory,PresenceSurvival::pickTier);
        int wood=total(body,inventory,x->x.is(ItemTags.PLANKS)),stone=total(body,inventory,x->x.is(Items.COBBLESTONE)||x.is(Items.COBBLED_DEEPSLATE));
        int iron=total(body,inventory,x->x.is(Items.IRON_INGOT)),diamond=total(body,inventory,x->x.is(Items.DIAMOND));
        if(pick<4&&diamond>=3||sword<4&&diamond>=2||bestTier(body,inventory,PresenceSurvival::axeTier)<4&&diamond>=3)return true;
        int axe=bestTier(body,inventory,PresenceSurvival::axeTier);
        return sword==0&&wood>=2||pick==0&&wood>=3||sword<2&&stone>=2||pick<2&&stone>=3||sword<3&&iron>=2||pick<3&&iron>=3||axe<1&&wood>=3||axe<2&&stone>=3||axe<3&&iron>=3||armorNeeded(body,inventory);
    }
    /** Perform only the requested recipe. A different successful craft cannot complete this step. */
    boolean craftStep(OtherPresenceEntity b,ServerLevel l,SimpleContainer inv,PresenceKnowledge step){
        if(step==PresenceKnowledge.OTHER)return craft(b,l,inv,true);
        if(step.goal!=PresencePlayerBrain.Goal.CRAFT||!permitted(l))return false;
        if(step.bench()){
            var table=nearby(b,l,q->l.getBlockState(q).is(Blocks.CRAFTING_TABLE));
            if(table==null||!b.aimBlock(l,table))return false;
        }
        putHeldAway(b,inv);
        Predicate<ItemStack> p=x->x.is(ItemTags.PLANKS),s=x->x.is(Items.STICK),
            c=x->x.is(Items.COBBLESTONE)||x.is(Items.COBBLED_DEEPSLATE),i=x->x.is(Items.IRON_INGOT);
        return switch(step){
            case BOARDS -> recipe(b,l,inv,1,1,List.of(PresenceSurvival::timber),p,true);
            case STICKS -> recipe(b,l,inv,1,2,List.of(p,p),s,true);
            case STONE_HOE -> recipe(b,l,inv,2,3,java.util.Arrays.asList(c,c,null,s,null,s),x->x.is(Items.STONE_HOE),true);
            case BREAD -> recipe(b,l,inv,3,1,List.of(x->x.is(Items.WHEAT),x->x.is(Items.WHEAT),x->x.is(Items.WHEAT)),x->x.is(Items.BREAD),true);
            case DIAMOND_PICK -> recipe(b,l,inv,3,3,java.util.Arrays.asList(x->x.is(Items.DIAMOND),x->x.is(Items.DIAMOND),x->x.is(Items.DIAMOND),null,s,null,null,s,null),x->x.is(Items.DIAMOND_PICKAXE),true);
            case DIAMOND_SWORD -> recipe(b,l,inv,1,3,List.of(x->x.is(Items.DIAMOND),x->x.is(Items.DIAMOND),s),x->x.is(Items.DIAMOND_SWORD),true);
            case DIAMOND_AXE -> recipe(b,l,inv,2,3,java.util.Arrays.asList(x->x.is(Items.DIAMOND),x->x.is(Items.DIAMOND),x->x.is(Items.DIAMOND),s,null,s),x->x.is(Items.DIAMOND_AXE),true);
            case TABLE -> PresenceStability.canReplace(total(b,inv,x->x.is(Items.CRAFTING_TABLE)),knowsCraftingTable(b,l),portable.pendingTable())&&recipe(b,l,inv,2,2,List.of(p,p,p,p),x->x.is(Items.CRAFTING_TABLE),true);
            case TORCH -> recipe(b,l,inv,1,2,List.of(PresenceSurvival::coal,s),x->x.is(Items.TORCH),true);
            case KILN -> PresenceStability.canReplace(total(b,inv,x->x.is(Items.FURNACE)),knownFurnace(b,l)!=null,portable.pendingFurnace())&&recipe(b,l,inv,3,3,
                java.util.Arrays.asList(c,c,c,c,null,c,c,c,c),x->x.is(Items.FURNACE),true);
            case WOOD_PICK,STONE_PICK,IRON_PICK -> {
                var material=step==PresenceKnowledge.WOOD_PICK?p:step==PresenceKnowledge.STONE_PICK?c:i;
                var expected=step==PresenceKnowledge.WOOD_PICK?Items.WOODEN_PICKAXE:
                    step==PresenceKnowledge.STONE_PICK?Items.STONE_PICKAXE:Items.IRON_PICKAXE;
                yield recipe(b,l,inv,3,3,java.util.Arrays.asList(material,material,material,null,s,null,null,s,null),x->x.is(expected),true);
            }
            case IRON_SWORD -> recipe(b,l,inv,1,3,List.of(i,i,s),x->x.is(Items.IRON_SWORD),true);
            case IRON_AXE -> recipe(b,l,inv,2,3,java.util.Arrays.asList(i,i,i,s,null,s),x->x.is(Items.IRON_AXE),true);
            case ARMOR -> craftArmor(b,l,inv,true);
            default -> false;
        };
    }
    boolean craft(OtherPresenceEntity body,ServerLevel level,SimpleContainer inventory,boolean instructed){
        // Put the held stack back if space exists so recipes can use all carried ingredients.
        putHeldAway(body,inventory);
        if(craftLight(body,level,inventory))return true;
        Predicate<ItemStack> log=s->s.is(ItemTags.LOGS),plank=s->s.is(ItemTags.PLANKS),stick=s->s.is(Items.STICK),stone=s->s.is(Items.COBBLESTONE)||s.is(Items.COBBLED_DEEPSLATE);
        String houseWood=body.houseWood(level);
        if(!houseWood.isEmpty()&&body.needsHousePlanks(level)){
            Predicate<ItemStack> timber=x->PresenceBuildingPalette.matches(x,houseWood,true);
            Predicate<ItemStack> boards=x->PresenceBuildingPalette.matches(x,houseWood,false);
            if(count(inventory,timber)>8&&recipe(body,level,inventory,1,1,List.of(timber),boards,instructed))return true;
        }
        if(count(inventory,plank)<12&&recipe(body,level,inventory,1,1,List.of(log),plank,instructed))return true;
        if(count(inventory,stick)<2&&recipe(body,level,inventory,1,2,List.of(plank,plank),stick,instructed))return true;
        Predicate<ItemStack> coal=x->x.is(Items.COAL)||x.is(Items.CHARCOAL);
        if(needsLight(body,inventory)&&recipe(body,level,inventory,1,2,List.of(coal,stick),x->x.is(Items.TORCH),instructed))return true;
        if(needsTableForCraft(body,level,inventory)&&PresenceStability.canReplace(total(body,inventory,x->x.is(Items.CRAFTING_TABLE)),knowsCraftingTable(body,level),portable.pendingTable())&&age-lastTableCraft>=240&&recipe(body,level,inventory,2,2,List.of(plank,plank,plank,plank),x->x.is(Items.CRAFTING_TABLE),instructed)){lastTableCraft=age;return true;}
        var table=nearby(body,level,p->level.getBlockState(p).is(Blocks.CRAFTING_TABLE));
        if(table==null)return false;
        if(!body.aimBlock(level,table))return false;
        body.lookAtPoint(Vec3.atCenterOf(table));
        if(total(body,inventory,x->x.is(Items.WHEAT))>=3&&recipe(body,level,inventory,3,1,List.of(x->x.is(Items.WHEAT),x->x.is(Items.WHEAT),x->x.is(Items.WHEAT)),x->x.is(Items.BREAD),instructed))return true;
        if(wantsFurnace(body,inventory)&&PresenceStability.canReplace(total(body,inventory,x->x.is(Items.FURNACE)),knownFurnace(body,level)!=null,portable.pendingFurnace())&&recipe(body,level,inventory,3,3,java.util.Arrays.asList(stone,stone,stone,stone,null,stone,stone,stone,stone),x->x.is(Items.FURNACE),instructed))return true;
        if(storageNeeded(body,level,inventory)&&total(body,inventory,x->x.is(Items.CHEST))==0&&nearby(body,level,p->ownedChest(level,p))==null&&recipe(body,level,inventory,3,3,java.util.Arrays.asList(plank,plank,plank,plank,null,plank,plank,plank,plank),x->x.is(Items.CHEST),instructed))return true;
        int pick=bestTier(body,inventory,PresenceSurvival::pickTier),sword=bestTier(body,inventory,PresenceSurvival::swordTier);
        Predicate<ItemStack> iron=x->x.is(Items.IRON_INGOT);
        Predicate<ItemStack> diamond=x->x.is(Items.DIAMOND);
        if(pick<4&&recipe(body,level,inventory,3,3,java.util.Arrays.asList(diamond,diamond,diamond,null,stick,null,null,stick,null),x->x.is(Items.DIAMOND_PICKAXE),instructed))return true;
        if(sword<4&&recipe(body,level,inventory,1,3,List.of(diamond,diamond,stick),x->x.is(Items.DIAMOND_SWORD),instructed))return true;
        if(pick<3&&recipe(body,level,inventory,3,3,java.util.Arrays.asList(iron,iron,iron,null,stick,null,null,stick,null),x->x.is(Items.IRON_PICKAXE),instructed))return true;
        if(pick<2&&recipe(body,level,inventory,3,3,java.util.Arrays.asList(stone,stone,stone,null,stick,null,null,stick,null),x->x.is(Items.STONE_PICKAXE),instructed))return true;
        if(pick<1&&recipe(body,level,inventory,3,3,java.util.Arrays.asList(plank,plank,plank,null,stick,null,null,stick,null),x->x.is(Items.WOODEN_PICKAXE),instructed))return true;
        if(sword<3&&recipe(body,level,inventory,1,3,List.of(iron,iron,stick),x->x.is(Items.IRON_SWORD),instructed))return true;
        if(sword<2&&recipe(body,level,inventory,1,3,List.of(stone,stone,stick),x->x.is(Items.STONE_SWORD),instructed))return true;
        if(sword<1&&recipe(body,level,inventory,1,3,List.of(plank,plank,stick),x->x.is(Items.WOODEN_SWORD),instructed))return true;
        if(bestTier(body,inventory,PresenceSurvival::axeTier)<4&&recipe(body,level,inventory,2,3,java.util.Arrays.asList(diamond,diamond,diamond,stick,null,stick),x->x.is(Items.DIAMOND_AXE),instructed))return true;
        if(bestTier(body,inventory,PresenceSurvival::axeTier)<3&&recipe(body,level,inventory,2,3,java.util.Arrays.asList(iron,iron,iron,stick,null,stick),x->x.is(Items.IRON_AXE),instructed))return true;
        if(bestTier(body,inventory,PresenceSurvival::axeTier)<2&&recipe(body,level,inventory,2,3,java.util.Arrays.asList(stone,stone,stone,stick,null,stick),x->x.is(Items.STONE_AXE),instructed))return true;
        if(bestTier(body,inventory,PresenceSurvival::axeTier)<1&&recipe(body,level,inventory,2,3,java.util.Arrays.asList(plank,plank,plank,stick,null,stick),x->x.is(Items.WOODEN_AXE),instructed))return true;
        if(total(body,inventory,x->x.is(Items.SHIELD))==0&&recipe(body,level,inventory,3,3,java.util.Arrays.asList(plank,iron,plank,plank,plank,plank,null,plank,null),x->x.is(Items.SHIELD),instructed))return true;
        if(craftArmor(body,level,inventory,instructed))return true;
        if(total(body,inventory,x->x.is(Items.STONE_SHOVEL)||x.is(Items.IRON_SHOVEL)||x.is(Items.DIAMOND_SHOVEL)||x.is(Items.NETHERITE_SHOVEL))==0&&recipe(body,level,inventory,1,3,List.of(stone,stick,stick),x->x.is(Items.STONE_SHOVEL),instructed))return true;
        if(total(body,inventory,x->x.is(Items.BREAD))<4&&recipe(body,level,inventory,3,1,List.of(x->x.is(Items.WHEAT),x->x.is(Items.WHEAT),x->x.is(Items.WHEAT)),x->x.is(Items.BREAD),instructed))return true;
        return false;
    }
    boolean deposit(OtherPresenceEntity body,ServerLevel level,SimpleContainer inventory){
        if(!permitted(level))return false;
        var pos=nearby(body,level,p->body.soloActive()?ownedChest(level,p):level.getBlockEntity(p) instanceof ChestBlockEntity);
        if(pos==null&&body.soloActive()){
            putHeldAway(body,inventory);int chestSlot=find(inventory,x->x.is(Items.CHEST));
            var home=PresenceMemory.get(level).home(level);
            if(chestSlot<0||home==null)return false;
            for(var dir:net.minecraft.core.Direction.Plane.HORIZONTAL){
                var q=home.relative(dir);var state=Blocks.CHEST.defaultBlockState();
                if(!level.hasChunkAt(q)||!level.getBlockState(q).isAir()||!body.visibleBlock(level,q)||body.distanceToSqr(Vec3.atCenterOf(q))>10||!level.getEntities(body,new net.minecraft.world.phys.AABB(q)).isEmpty()||body.getBoundingBox().intersects(new net.minecraft.world.phys.AABB(q)))continue;
                if(!state.canSurvive(level,q))continue;
                if(!body.aimPlacement(level,q))return false;
                equip(body,inventory,chestSlot);
                if(level.setBlockAndUpdate(q,body.orientedPlacement(level,state,q))){body.getMainHandItem().shrink(1);inventory.setChanged();PresenceMemory.get(level).rememberStorage(level,q);animate(body,q);last="chest_placed";return true;}
            }
            return false;
        }
        if(pos==null||!(level.getBlockEntity(pos) instanceof ChestBlockEntity chest))return false;
        if(!body.aimBlock(level,pos))return false;
        int slot=find(inventory,x->body.soloActive()?surplus(body,level,inventory,x)>0:x.is(ItemTags.LOGS)||x.is(ItemTags.PLANKS)||x.is(Items.COBBLESTONE));
        if(slot<0)return false;
        var stack=inventory.getItem(slot);
        int amount=body.soloActive()?surplus(body,level,inventory,stack):1;
        for(int i=0;i<chest.getContainerSize();i++){
            var existing=chest.getItem(i);
            if(!chest.canPlaceItem(i,stack)||(!existing.isEmpty()&&(!ItemStack.isSameItemSameComponents(existing,stack)||existing.getCount()>=existing.getMaxStackSize())))continue;
            int move=Math.min(amount,existing.isEmpty()?stack.getMaxStackSize():existing.getMaxStackSize()-existing.getCount());
            if(move<=0)continue;
            if(existing.isEmpty())chest.setItem(i,stack.split(move));else{existing.grow(move);stack.shrink(move);}
            chest.setChanged();inventory.setChanged();animate(body,pos);last="deposited";return true;
        }
        return false;
    }
    int smelt(OtherPresenceEntity body,ServerLevel level,SimpleContainer inventory){
        return smelt(body,level,inventory,PresenceKnowledge.OTHER);
    }
    int smelt(OtherPresenceEntity body,ServerLevel level,SimpleContainer inventory,PresenceKnowledge step){
        if(!permitted(level))return -1;
        var pos=knownFurnace(body,level);
        if(pos==null||!(level.getBlockEntity(pos) instanceof FurnaceBlockEntity f)){furnace=null;furnaceJobSince=-1;return -1;}
        if(!pos.equals(furnace)){furnace=pos;furnaceJobSince=age;}
        if(body.distanceToSqr(Vec3.atCenterOf(pos))>10||!body.visibleBlock(level,pos)){
            if(age>=furnaceRouteAt){furnaceRouteAt=age+15;if(!approachStation(body,level,pos,.85)){rejectedFurnace=pos.immutable();rejectedFurnaceUntil=age+600;return -1;}}
            return 0;
        }
        body.getNavigation().stop();
        if(!body.aimBlock(level,pos))return body.aimPending()?0:-1;
        boolean owned=pos.equals(ownFurnace(level))&&(!body.soloActive()||PresenceMemory.get(level).ownsFurnace(level,pos));
        if(!f.getItem(2).isEmpty()){
            if(!owned)return -1;
            var result=f.getItem(2);
            var remainder=inventory.addItem(result.copy());
            int moved=result.getCount()-remainder.getCount();
            if(moved<=0)return -1;
            f.setItem(2,remainder);f.setChanged();inventory.setChanged();animate(body,pos);
            last="collected_smelting_output";
            if(!f.getItem(0).isEmpty())return 0;
            furnace=null;furnaceJobSince=-1;return 1;
        }
        if(!f.getItem(0).isEmpty()){
            if(!owned)return -1;
            if(!level.getBlockState(pos).getValue(net.minecraft.world.level.block.AbstractFurnaceBlock.LIT)&&f.getItem(1).isEmpty()){
                putHeldAway(body,inventory);
                int j=find(inventory,this::fuel);
                if(j<0||!f.canPlaceItem(1,inventory.getItem(j)))return -1;
                f.setItem(1,inventory.getItem(j).split(1));f.setChanged();inventory.setChanged();animate(body,pos);
            }
            return age-furnaceJobSince>2200?-1:0;
        }
        putHeldAway(body,inventory);
        if(step==PresenceKnowledge.TEND)return -1;
        // Use a whole fuel batch, not a single ore for eight items' worth of coal.
        for(int pass=0;pass<3;pass++)for(int i=0;i<inventory.getContainerSize();i++){
            var stack=inventory.getItem(i);if(stack.isEmpty()||!usefulSmeltingInput(body,inventory,stack))continue;
            if(step==PresenceKnowledge.REFINE&&!stack.is(Items.RAW_IRON))continue;
            if(step==PresenceKnowledge.CHARCOAL&&!stack.is(ItemTags.LOGS_THAT_BURN))continue;
            boolean makingCharcoal=(step==PresenceKnowledge.CHARCOAL||charcoalNeeded(body,inventory))&&timber(stack);
            int priority=rawFood(stack)&&hunger<17?0:makingCharcoal?1:2;
            if(pass!=priority)continue;
            var input=new SingleRecipeInput(stack.copyWithCount(1));
            var match=level.getRecipeManager().getRecipeFor(RecipeType.SMELTING,input,level);
            if(match.isEmpty()||!f.canPlaceItem(0,stack))continue;
            var output=match.get().value().assemble(input,level.registryAccess());
            if(output.isEmpty()||makingCharcoal&&!output.is(Items.CHARCOAL)
                    ||step==PresenceKnowledge.REFINE&&!output.is(Items.IRON_INGOT))continue;
            int fuelSlot=-1,best=-1;
            boolean burning=level.getBlockState(pos).getValue(net.minecraft.world.level.block.AbstractFurnaceBlock.LIT);
            if(f.getItem(1).isEmpty()&&!burning){
                for(int j=0;j<inventory.getContainerSize();j++){
                    var fs=inventory.getItem(j);
                    if(fs.isEmpty()||j==i&&fs.getCount()<2||!fuel(fs)||!f.canPlaceItem(1,fs))continue;
                    int score=coal(fs)?(makingCharcoal?1:4):fs.is(ItemTags.PLANKS)?3:2;
                    if(makingCharcoal&&coal(fs))continue;
                    if(score>best){best=score;fuelSlot=j;}
                }
                if(fuelSlot<0)continue;
            }
            var fs=fuelSlot>=0?inventory.getItem(fuelSlot):f.getItem(1);
            int batch=PresenceSurvivalRules.smeltBatch(stack.getCount(),fuelSlot==i,coal(fs),makingCharcoal);
            // A plank or log supplies 300 ticks, enough to guarantee just one normal operation.
            if(step!=PresenceKnowledge.OTHER&&!coal(fs))batch=Math.min(1,batch);
            if(batch<=0)continue;
            var productInput=stack.split(batch);
            if(fuelSlot>=0)f.setItem(1,inventory.getItem(fuelSlot).split(1));
            f.setItem(0,productInput);f.setChanged();
            if(!body.soloActive())PresenceMemory.get(level).rememberFurnace(level,pos);
            inventory.setChanged();furnace=pos;furnaceJobSince=age;animate(body,pos);last=makingCharcoal?"making_charcoal":"smelting_batch";return 0;
        }
        furnace=null;furnaceJobSince=-1;return -1;
    }
    // Native player sweep feedback, once per confirmed sword hit.
    // Cosmetic only: no extra area damage, no particles on mining swings.
    private boolean meleeHit(OtherPresenceEntity body,ServerLevel level,LivingEntity target){
        boolean critical=body.trainingActive()&&combat.consumeCritical(body);
        boolean sweep=body.trainingActive()&&body.getMainHandItem().getItem() instanceof SwordItem&&PresenceCombatRules.sweep(body.onGround(),body.isSprinting(),critical,PresenceCombatRules.Kind.SWORD);
        // Keep the vanilla Mob attack pipeline, including enchantments and armor.
        var attribute=body.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE);
        var critId=net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("wasthatyou","training_critical");
        if(critical&&attribute!=null)attribute.addTransientModifier(new net.minecraft.world.entity.ai.attributes.AttributeModifier(critId,.5,net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        boolean hit;
        try{hit=body.doHurtTarget(target);}finally{if(critical&&attribute!=null)attribute.removeModifier(critId);}
        if(hit&&critical){
            level.sendParticles(net.minecraft.core.particles.ParticleTypes.CRIT,target.getX(),target.getY()+target.getBbHeight()*.5,target.getZ(),8,.25,.3,.25,.1);
            level.playSound(null,body.getX(),body.getY(),body.getZ(),net.minecraft.sounds.SoundEvents.PLAYER_ATTACK_CRIT,net.minecraft.sounds.SoundSource.PLAYERS,1f,1f);
        }
        if(hit&&sweep&&body.getMainHandItem().getItem() instanceof SwordItem){
            var delta=target.position().subtract(body.position());
            var direction=new Vec3(delta.x,0,delta.z).normalize();
            if(direction.lengthSqr()<.001){
                double yaw=Math.toRadians(body.getYRot());
                direction=new Vec3(-Math.sin(yaw),0,Math.cos(yaw));
            }
            level.sendParticles(net.minecraft.core.particles.ParticleTypes.SWEEP_ATTACK,
                body.getX()+direction.x,body.getY()+body.getBbHeight()*.5,body.getZ()+direction.z,
                0,direction.x,0,direction.z,0);
            level.playSound(null,body.getX(),body.getY(),body.getZ(),
                net.minecraft.sounds.SoundEvents.PLAYER_ATTACK_SWEEP,net.minecraft.sounds.SoundSource.PLAYERS,1f,1f);
        }
        if(hit&&sweep&&body.getMainHandItem().getItem() instanceof SwordItem&&target instanceof Enemy){
            // No friendly fire on passive animals or players from an autonomous sweep.
            for(var mob:level.getEntitiesOfClass(Mob.class,target.getBoundingBox().inflate(1,.25,1))){
                if(mob==target||mob==body||!(mob instanceof Enemy)||!mob.isAlive()||mob.getTarget()!=body||body.distanceToSqr(mob)>9||!body.perceives(mob))continue;
                mob.hurt(level.damageSources().mobAttack(body),1f);
            }
        }
        return hit;
    }
    private int plannedFight(OtherPresenceEntity body,ServerLevel level,SimpleContainer inventory,LivingEntity target,boolean hunt){
        var memory=PresenceMemory.get(level);
        if(!target.isAlive()||target.level()!=level||!body.perceives(target)){combat.release(body,inventory);return -1;}
        if(combat.begin(body,level,inventory,target,age,hunt))nextHit=Math.max(nextHit,age+PresenceCombatPlanner.cooldown(body.getMainHandItem()));
        String type=net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(target.getType()).getPath();
        body.lookAtPoint(target.getEyePosition());
        if(target instanceof Creeper creeper){combat.release(body,inventory);combat.phase("creeper");return kite(body,level,creeper);}
        if(combat.shouldRetreat(body)){
            combat.release(body,inventory);
            if(hunt){combat.phase("abandon_hunt");return -1;}
            retreat(body,target,8);combat.phase("retreat");return 0;
        }
        if(combat.guard(body,level,inventory,target,age,age<nextHit))return 0;
        if(!body.isWithinMeleeAttackRange(target)){
            if(combat.style()==PresenceCombatTactics.Style.COVER_APPROACH&&combat.cover(body,level,target,age))return 0;
            if(age%10==0||body.getNavigation().isDone())body.getNavigation().moveTo(target,.9);
            combat.phase("approach");return 0;
        }
        if(age<nextHit){
            // Hold ground against an ordinary isolated mob. Space out only when the selected tactic requires it.
            if(PresenceCombatTactics.wantsSpacing(combat.style())&&target instanceof Enemy){
                if(!combat.reposition(body,level,target,age,false))body.getNavigation().stop();
            }else body.getNavigation().stop();
            combat.phase("cooldown");return 0;
        }
        body.getNavigation().stop();body.setSprinting(false);
        if(!body.aimEntity(level,target)||!combat.criticalReady(body,level,target,age,hunt))return 0;
        nextHit=age+PresenceCombatPlanner.cooldown(body.getMainHandItem());
        body.swing(InteractionHand.MAIN_HAND);
        if(meleeHit(body,level,target)){
            memory.learnSkill(body.getMainHandItem(),"melee");
            memory.learnTactic("combat_"+type+"_"+PresenceCombatPlanner.profile(body.getMainHandItem()).kind().name().toLowerCase(java.util.Locale.ROOT)+"_hit");
            combat.outcome(level,"hit");last=hunt?"planned_hunt":"planned_defense";combat.phase("hit");
            if(!target.isAlive()){memory.learnTactic("combat_"+type+"_defeated");combat.outcome(level,"win");combat.release(body,inventory);return 1;}
        }else {memory.learnTactic("combat_"+type+"_miss");combat.outcome(level,"miss");}
        return 0;
    }
    private void equipBestSword(OtherPresenceEntity body,SimpleContainer inventory,PresenceMemory memory,boolean freeUse){
        int best=swordTier(body.getMainHandItem()),slot=-1;
        for(int i=0;i<inventory.getContainerSize();i++){
            var candidate=inventory.getItem(i);
            int tier=swordTier(candidate);
            if(tier>best&&(freeUse||memory.skill(candidate,"melee")>0)){best=tier;slot=i;}
        }
        if(slot>=0)equip(body,inventory,slot);
    }
    void replanMovement(){nextRetreat=0;nextAction=0;}
    private int disengageUntil;
    private LivingEntity disengagingFrom;
    private void retreat(OtherPresenceEntity body,LivingEntity danger,double desired){
        if(age<nextRetreat&&!body.getNavigation().isDone())return;
        nextRetreat=age+8;
        net.minecraft.world.level.pathfinder.Path best=null;double current=body.distanceToSqr(danger),score=current;
        for(int i=0;i<14;i++){
            Vec3 pos=net.minecraft.world.entity.ai.util.DefaultRandomPos.getPos(body,8,3);
            if(pos==null)continue;
            double d=pos.distanceToSqr(danger.position());
            if(d>score){var route=body.getNavigation().createPath(BlockPos.containing(pos),0);if(route!=null&&route.canReach()){score=d;best=route;}}
        }
        if(best!=null)body.getNavigation().moveTo(best,1.1);
    }
    private int kite(OtherPresenceEntity body,ServerLevel level,Creeper creeper){
        var memory=PresenceMemory.get(level);
        double distance=body.distanceToSqr(creeper);
        double safe=6+Math.min(3,memory.tactic("creeper_failed")*.25)+(creeper.isPowered()?3:0);
        boolean swelling=creeper.getSwellDir()>0;
        boolean withdraw=swelling||age<kiteUntil||body.getHealth()<6;
        if(withdraw&&(distance<safe*safe||age<kiteUntil)){
            if(retreatingCreeper!=creeper){retreatingCreeper=creeper;retreatHealth=body.getHealth();}
            retreat(body,creeper,safe);last="creeper_retreat";return 0;
        }
        if(retreatingCreeper==creeper&&!swelling&&distance>=safe*safe){
            memory.learnTactic(body.getHealth()+.01f>=retreatHealth?"creeper_escape":"creeper_failed");
            retreatingCreeper=null;
        }
        if(swelling||body.getHealth()<6){body.getNavigation().stop();last="creeper_keep_distance";return 0;}
        if(!body.isWithinMeleeAttackRange(creeper)||!body.perceives(creeper)){
            if(age%8==0||body.getNavigation().isDone())body.getNavigation().moveTo(creeper,1.05);
            last="creeper_approach";return 0;
        }
        if(age<nextHit){retreat(body,creeper,safe);return 0;}
        body.getNavigation().stop();if(!body.aimEntity(level,creeper))return 0;nextHit=age+PresenceCombatPlanner.cooldown(body.getMainHandItem());body.swing(InteractionHand.MAIN_HAND);
        if(meleeHit(body,level,creeper)){
            memory.learnSkill(body.getMainHandItem(),"melee");
            if(!creeper.isAlive()){memory.learnTactic("creeper_defeated");retreatingCreeper=null;combatTarget=null;last="creeper_defeated";return 1;}
        }
        kiteUntil=age+16;retreatingCreeper=creeper;retreatHealth=body.getHealth();retreat(body,creeper,safe);last="creeper_hit_and_retreat";return 0;
    }
    private boolean activeThreat(OtherPresenceEntity body,ServerLevel level){
        if(combatTarget instanceof Mob mob&&mob instanceof Enemy&&mob.isAlive()&&body.distanceToSqr(mob)<144&&body.perceives(mob)&&mob.getTarget()==body)return true;
        if(age<nextThreatScan)return false;
        nextThreatScan=age+10;
        Mob nearest=null;double best=144;
        for(Mob mob:level.getEntitiesOfClass(Mob.class,body.getBoundingBox().inflate(12))){
            if(!(mob instanceof Enemy)||!mob.isAlive()||mob.getTarget()!=body||!body.perceives(mob))continue;
            double d=body.distanceToSqr(mob);if(d<best){best=d;nearest=mob;}
        }
        if(nearest==null)return false;
        combatTarget=nearest;return true;
    }
    private boolean ownedChest(ServerLevel l,BlockPos p){
        return p.equals(PresenceMemory.get(l).storage(l))&&l.getBlockEntity(p) instanceof ChestBlockEntity;
    }
    private int surplus(OtherPresenceEntity b,ServerLevel l,SimpleContainer inv,ItemStack x){
        if(x.isEmpty())return 0;
        if(x.is(Items.DIRT)||x.is(Items.COBBLESTONE)||x.is(Items.COBBLED_DEEPSLATE)||x.is(Items.GRANITE)||x.is(Items.ANDESITE)||x.is(Items.DIORITE)){
            int reserve=x.is(Items.DIRT)?16:32;
            return Math.min(x.getCount(),Math.max(0,total(b,inv,y->y.is(x.getItem()))-reserve));
        }
        if(x.is(ItemTags.LOGS)||x.is(ItemTags.PLANKS)){
            if(b.needsHousePlanks(l)||!b.houseWood(l).isEmpty())return 0;
            return Math.min(x.getCount(),Math.max(0,total(b,inv,y->y.is(x.getItem()))-32));
        }
        for(var tier:java.util.List.<java.util.function.ToIntFunction<ItemStack>>of(PresenceSurvival::pickTier,PresenceSurvival::axeTier,PresenceSurvival::swordTier)){
            int own=tier.applyAsInt(x);
            if(own>0&&bestTier(b,inv,tier)>own&&total(b,inv,y->tier.applyAsInt(y)>=own)>2)return x.getCount();
        }
        return 0;
    }
    private boolean storageNeeded(OtherPresenceEntity b,ServerLevel l,SimpleContainer inv){
        var home=PresenceMemory.get(l).home(l);
        if(home==null||b.distanceToSqr(Vec3.atCenterOf(home))>36)return false;
        for(int i=0;i<inv.getContainerSize();i++)if(surplus(b,l,inv,inv.getItem(i))>0)return true;
        return false;
    }
    boolean canStore(OtherPresenceEntity b,ServerLevel l,SimpleContainer inv){
        return storageNeeded(b,l,inv)&&(nearby(b,l,p->ownedChest(l,p))!=null||total(b,inv,x->x.is(Items.CHEST))>0);
    }
    private boolean leisureCandidate(OtherPresenceEntity body,LivingEntity target,boolean combat){
        if(target==body||!target.isAlive()||target instanceof OtherPresenceEntity||target instanceof ListeningEntity||target instanceof net.minecraft.world.entity.player.Player||!body.perceives(target))return false;
        if(!combat)return target instanceof Mob;
        // Fictional sandbox interactions: animals, villagers, and ordinary hostile mobs.
        return target instanceof net.minecraft.world.entity.animal.Animal||
            target instanceof net.minecraft.world.entity.npc.Villager||target instanceof Enemy;
    }
    LivingEntity findFoodMob(OtherPresenceEntity body,ServerLevel level){
        if(body.getHealth()<body.getMaxHealth()*.35f)return null;
        LivingEntity best=null;double distance=144;
        for(var target:level.getEntitiesOfClass(LivingEntity.class,body.getBoundingBox().inflate(12))){
            if(!leisureCandidate(body,target,true))continue;
            var type=target.getType();
            if(type!=net.minecraft.world.entity.EntityType.COW&&type!=net.minecraft.world.entity.EntityType.PIG&&type!=net.minecraft.world.entity.EntityType.SHEEP&&type!=net.minecraft.world.entity.EntityType.CHICKEN&&type!=net.minecraft.world.entity.EntityType.RABBIT&&type!=net.minecraft.world.entity.EntityType.MOOSHROOM)continue;
            double d=body.distanceToSqr(target);if(d<distance){best=target;distance=d;}
        }
        return best;
    }
    LivingEntity findLeisureMob(OtherPresenceEntity body,ServerLevel level,boolean combat){
        if(combat&&body.getHealth()<body.getMaxHealth()*.5f)return null;
        LivingEntity best=null;double distance=144;
        for(var target:level.getEntitiesOfClass(LivingEntity.class,body.getBoundingBox().inflate(12))){
            if(!leisureCandidate(body,target,combat)||combat&&target instanceof Enemy)continue;
            double d=body.distanceToSqr(target);if(d<distance){best=target;distance=d;}
        }
        return best;
    }
    int respondToProvocation(OtherPresenceEntity body,ServerLevel level,SimpleContainer inventory,LivingEntity target,boolean attacker){
        if(!target.isAlive()||target.level()!=level||!body.perceives(target))return -1;
        if(body.getHealth()<body.getMaxHealth()*.45f){
            if(attacker){retreat(body,target,6);return 0;}
            return -1;
        }
        equipBestSword(body,inventory,PresenceMemory.get(level),true);
        body.lookAtPoint(target.getEyePosition());
        if(!body.isWithinMeleeAttackRange(target)){
            if(!attacker)return -1; // never chase an incidental animal
            if(age%10==0||body.getNavigation().isDone())body.getNavigation().moveTo(target,.85);
            return 0;
        }
        body.getNavigation().stop();
        if(age<nextHit||!body.aimEntity(level,target))return 0;
        nextHit=age+20;body.swing(InteractionHand.MAIN_HAND);
        if(meleeHit(body,level,target)){
            PresenceMemory.get(level).learnSkill(body.getMainHandItem(),"melee");
            last=attacker?"provoked_defense":"obstruction_response";
            // One response to obstruction, and a bounded response to actual attacks.
            return 1;
        }
        return -1;
    }
    int leisureCombat(OtherPresenceEntity body,ServerLevel level,SimpleContainer inventory,LivingEntity target){
        if(!body.soloActive()||target==null||!permitted(level)||target.level()!=level||!target.isAlive()||body.distanceToSqr(target)>196||!leisureCandidate(body,target,true))return -1;
        if(body.trainingActive())return plannedFight(body,level,inventory,target,!(target instanceof Enemy));
        if(body.getHealth()<body.getMaxHealth()*.55f){retreat(body,target,8);return 0;}
        equipBestSword(body,inventory,PresenceMemory.get(level),true);
        body.lookAtPoint(target.getEyePosition());
        if(target instanceof Creeper creeper)return kite(body,level,creeper);
        if(target instanceof Enemy&&age<nextHit){retreat(body,target,4);return 0;}
        if(!body.isWithinMeleeAttackRange(target)){
            if(age%10==0||body.getNavigation().isDone())body.getNavigation().moveTo(target,1.0);
            return 0;
        }
        body.getNavigation().stop();if(age<nextHit||!body.aimEntity(level,target))return 0;
        nextHit=age+20;body.swing(InteractionHand.MAIN_HAND);
        if(meleeHit(body,level,target)){
            PresenceMemory.get(level).learnSkill(body.getMainHandItem(),"melee");
            last="free_mob_interaction";
            if(!target.isAlive())return 1;
        }
        return 0;
    }
    int fight(OtherPresenceEntity body,ServerLevel level,SimpleContainer inventory,ServerPlayer player,boolean spar,boolean instructed){
        if(spar){if(player==null)return -1;combatTarget=player;}
        else if(combatTarget==null||!combatTarget.isAlive()||body.distanceToSqr(combatTarget)>144||!(combatTarget instanceof Enemy)){
            combatTarget=null;
            if(body.getLastHurtByMob() instanceof Mob m&&m instanceof Enemy&&m.isAlive()&&body.distanceToSqr(m)<144&&body.perceives(m))combatTarget=m;
            if(combatTarget==null&&instructed){
                double best=144;
                for(Monster m:level.getEntitiesOfClass(Monster.class,body.getBoundingBox().inflate(12))){
                    double d=body.distanceToSqr(m);
                    if(m.isAlive()&&d<best&&body.perceives(m)){combatTarget=m;best=d;}
                }
            }
        }
        var target=combatTarget;
        if(target==null||!target.isAlive()||target.level()!=level||body.distanceToSqr(target)>144)return -1;
        if(spar&&(player.isCreative()||player.isSpectator()||player.getHealth()<=6))return -1;
        if(!spar&&body.trainingActive()){
            int result=plannedFight(body,level,inventory,target,false);if(result!=0)combatTarget=null;return result;
        }
        var memory=PresenceMemory.get(level);
        if(!spar)equipBestSword(body,inventory,memory,instructed||body.soloActive());
        if(!body.perceives(target)){body.getNavigation().stop();combatTarget=null;return -1;}
        body.lookAtPoint(target.getEyePosition());
        if(!spar&&body.soloActive()&&target instanceof Creeper creeper)return kite(body,level,creeper);
        if(!spar&&body.soloActive()&&body.getHealth()<body.getMaxHealth()*.55f){
            retreat(body,target,8);last="combat_retreat";return 0;
        }
        if(!spar&&body.soloActive()&&age<nextHit){retreat(body,target,4);return 0;}
        if(!body.isWithinMeleeAttackRange(target)||!body.perceives(target)){
            if(age%10==0)body.getNavigation().moveTo(target,1.1);return 0;
        }
        body.getNavigation().stop();
        if(age<nextHit||!body.aimEntity(level,target))return 0;nextHit=age+20;
        body.swing(InteractionHand.MAIN_HAND);
        if(spar){boolean ok=target.hurt(level.damageSources().mobAttack(body),1f);combatTarget=null;return ok?1:-1;}
        boolean hit=meleeHit(body,level,target);
        if(hit){memory.learnSkill(body.getMainHandItem(),"melee");last="melee";if(!target.isAlive()){combatTarget=null;return 1;}}
        return 0;
    }
    boolean needsControl(OtherPresenceEntity b,ServerLevel l,SimpleContainer inv){
        if(!eating.isEmpty()||b.isOnFire()||b.isInLava())return true;
        if(b.soloActive()&&(disengagingFrom!=null||activeThreat(b,l)))return true;
        if(b.getLastHurtByMob() instanceof Mob m&&m instanceof Enemy&&m.isAlive()
                &&b.distanceToSqr(m)<100&&b.perceives(m)&&b.tickCount-b.getLastHurtByMobTimestamp()<100)return true;
        if(age<nextAction||hunger>=17&&b.getHealth()>=b.getMaxHealth()-4)return false;
        boolean urgent=PresenceSurvivalRules.urgentFood(hunger,b.getHealth(),b.getMaxHealth());
        boolean food=total(b,inv,s->foodScore(s,x->x.has(DataComponents.FOOD)&&!x.is(Items.POISONOUS_POTATO)
            &&!x.is(Items.SPIDER_EYE)&&!x.is(Items.PUFFERFISH),urgent)>=0)>0;
        if(!food)nextAction=age+40;
        return food;
    }

    boolean autonomous(OtherPresenceEntity body,ServerLevel level,SimpleContainer inventory,ServerPlayer player,int tick,boolean training){
        if(!eating.isEmpty()){eat(body,level,inventory,false);nextAction=age+20;return true;}
        if(body.isOnFire()||body.isInLava()){
            if(tick>=nextAction){nextAction=tick+30;var away=net.minecraft.world.entity.ai.util.DefaultRandomPos.getPos(body,7,3);
                if(away!=null)body.getNavigation().moveTo(away.x,away.y,away.z,1.2);}
            last="escape_hazard";return true;
        }
        if(body.soloActive()&&disengagingFrom!=null){
            if(disengagingFrom.isAlive()&&disengagingFrom.level()==level&&body.distanceToSqr(disengagingFrom)<36&&age<disengageUntil&&body.getHealth()<body.getMaxHealth()*.45f){body.lookAtPoint(disengagingFrom.getEyePosition());retreat(body,disengagingFrom,8);return true;}
            disengagingFrom=null;
        }
        if(body.soloActive()&&activeThreat(body,level)){
            if(combatTarget!=null&&body.getHealth()<body.getMaxHealth()*.35f){combat.release(body,inventory);disengagingFrom=combatTarget;disengageUntil=age+80;retreat(body,combatTarget,6);return true;}
            return fight(body,level,inventory,player,false,false)==0;
        }
        if(body.getLastHurtByMob() instanceof Mob m&&m instanceof Enemy&&m.isAlive()&&body.distanceToSqr(m)<100&&body.perceives(m)&&body.tickCount-body.getLastHurtByMobTimestamp()<100){
            combatTarget=m;return fight(body,level,inventory,player,false,false)==0;
        }
        if(tick<nextAction)return false;
        if(hunger<17||body.getHealth()<body.getMaxHealth()-4){
            int result=eat(body,level,inventory,training);if(result==0)return true;
        }
        nextAction=tick+100;
        // The player brain owns ordinary work; this layer only preempts for survival.
        return false;
    }
}
