package wasthatyou.darkness.events;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/** Bounded combat state machine for the physical training body. */
final class PresenceCombatPlanner {
    private java.util.UUID targetId;
    private int selectedAt=-100,calledAt=-100,jumpAt=-100,guardAt=-100,guardUntil,guardNext,routeAt,shieldSlot=-1;
    private boolean jumping,guarding;
    private String phase="idle";
    private int enemies=1;
    private String weapon="HAND";
    private PresenceCombatTactics.Style style=PresenceCombatTactics.Style.SINGLE_BURST;
    private String mobType="unknown";
    private float previousHealth=-1;
    private int coverUntil,coverRetry;
    PresenceCombatTactics.Style style(){return style;}
    String mobType(){return mobType;}
    void outcome(ServerLevel l,String result){PresenceMemory.get(l).learnTactic(PresenceCombatTactics.key(mobType,style,result));}
    String status(int age){return age-calledAt>2?"idle":phase+"/"+weapon+" strategy="+style+" threats="+enemies;}
    static PresenceCombatRules.Weapon profile(ItemStack x){
        var kind=PresenceCombatRules.Kind.HAND;double damage=1,speed=4;
        if(x.getItem() instanceof net.minecraft.world.item.SwordItem){
            kind=PresenceCombatRules.Kind.SWORD;speed=1.6;
            damage=x.is(Items.NETHERITE_SWORD)?8:x.is(Items.DIAMOND_SWORD)?7:x.is(Items.IRON_SWORD)?6:x.is(Items.STONE_SWORD)?5:4;
        }else if(x.getItem() instanceof net.minecraft.world.item.AxeItem){
            kind=PresenceCombatRules.Kind.AXE;
            damage=x.is(Items.NETHERITE_AXE)?10:x.is(Items.WOODEN_AXE)||x.is(Items.GOLDEN_AXE)?7:9;
            speed=x.is(Items.WOODEN_AXE)||x.is(Items.STONE_AXE)?.8:x.is(Items.IRON_AXE)?.9:1;
        }
        return new PresenceCombatRules.Weapon(kind,damage,speed,x.isDamageableItem()?Math.max(0,x.getMaxDamage()-x.getDamageValue()):100);
    }
    static int cooldown(ItemStack x){return profile(x).cooldown();}
    int threats(OtherPresenceEntity b,ServerLevel l,LivingEntity target){
        int count=1;
        for(var mob:l.getEntitiesOfClass(Mob.class,b.getBoundingBox().inflate(6))){
            if(mob!=target&&mob instanceof Enemy&&mob.isAlive()&&mob.getTarget()==b&&b.perceives(mob))count++;
        }
        return Math.min(8,count);
    }
    boolean begin(OtherPresenceEntity b,ServerLevel l,SimpleContainer inv,LivingEntity target,int age,boolean hunt){
        calledAt=age;
        boolean changed=!target.getUUID().equals(targetId);
        if(changed){release(b,inv);targetId=target.getUUID();jumping=false;selectedAt=-100;routeAt=age;guardNext=age;coverUntil=0;coverRetry=age;previousHealth=b.getHealth();}
        enemies=threats(b,l,target);
        if(previousHealth>=0&&b.getHealth()<previousHealth)outcome(l,"hurt");
        previousHealth=b.getHealth();
        mobType=net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(target.getType()).getPath();
        boolean shield=b.getOffhandItem().is(Items.SHIELD),sword=b.getMainHandItem().getItem() instanceof net.minecraft.world.item.SwordItem;
        for(int i=0;i<inv.getContainerSize();i++){var stack=inv.getItem(i);shield|=stack.is(Items.SHIELD);sword|=stack.getItem() instanceof net.minecraft.world.item.SwordItem;}
        style=PresenceCombatTactics.select(mobType,hunt,enemies,b.getHealth()/b.getMaxHealth(),shield,sword,PresenceMemory.get(l)::tactic);
        if(!changed&&age-selectedAt<20)return false;
        selectedAt=age;
        var held=b.getMainHandItem();var w=profile(held);
        double best=weaponScore(w,hunt,target.getHealth());
        int slot=-1;
        for(int i=0;i<inv.getContainerSize();i++){
            var x=inv.getItem(i);
            if(x.isEmpty())continue;
            var candidate=profile(x);
            if(candidate.kind()==PresenceCombatRules.Kind.HAND)continue;
            double value=weaponScore(candidate,hunt,target.getHealth());
            if(value>best+.01){best=value;slot=i;}
        }
        if(slot>=0){
            var chosen=inv.getItem(slot);inv.setItem(slot,held);b.setItemSlot(EquipmentSlot.MAINHAND,chosen);inv.setChanged();
            jumping=false;
        }
        weapon=profile(b.getMainHandItem()).kind().name();
        return slot>=0;
    }
    private double weaponScore(PresenceCombatRules.Weapon w,boolean hunt,double hp){
        double score=PresenceCombatRules.score(w,hunt,enemies,hp,PresenceCombatTactics.allowsCritical(style));
        if(style==PresenceCombatTactics.Style.GROUP_SWEEP&&w.kind()==PresenceCombatRules.Kind.SWORD)score+=8;
        if(style==PresenceCombatTactics.Style.SPACING&&w.kind()==PresenceCombatRules.Kind.SWORD)score+=3;
        return score;
    }
    boolean criticalReady(OtherPresenceEntity b,ServerLevel l,LivingEntity target,int age,boolean hunt){
        var w=profile(b.getMainHandItem());
        boolean safe=!b.isInWater()&&!b.isInLava()&&!b.onClimbable()&&!b.isPassenger()&&!b.isSprinting();
        if(jumping){
            if(!safe||age-jumpAt>18){jumping=false;return true;}
            if(!b.onGround()&&b.fallDistance>0&&b.getDeltaMovement().y<0){phase="critical_fall";return true;}
            if(age-jumpAt>4&&b.onGround()){jumping=false;return true;}
            phase="critical_jump";return false;
        }
        if(PresenceCombatTactics.allowsCritical(style)&&w.kind()!=PresenceCombatRules.Kind.HAND&&age-jumpAt>30&&b.onGround()&&
            PresenceCombatRules.critical(hunt,enemies,target.getHealth(),w.damage(),safe&&b.getHealth()>b.getMaxHealth()*.55f&&l.noCollision(b,b.getBoundingBox().move(0,1.1,0)))){
            b.getNavigation().stop();b.setSprinting(false);b.getJumpControl().jump();jumpAt=age;jumping=true;phase="critical_jump";return false;
        }
        return true;
    }
    boolean consumeCritical(OtherPresenceEntity b){
        boolean result=jumping&&!b.onGround()&&b.fallDistance>0&&b.getDeltaMovement().y<0&&!b.isSprinting()&&!b.isInWater()&&!b.onClimbable();
        jumping=false;return result;
    }
    void phase(String value){phase=value;}
    boolean crowded(){return enemies>=2;}
    boolean shouldRetreat(OtherPresenceEntity b){return style==PresenceCombatTactics.Style.WITHDRAW;}
    boolean cover(OtherPresenceEntity b,ServerLevel l,LivingEntity target,int age){
        if(age<coverUntil&&!b.getNavigation().isDone()){phase="cover";return true;}
        if(age<coverRetry)return false;
        coverRetry=age+80;
        if(!reposition(b,l,target,age,true))return false;
        coverUntil=age+30;return true;
    }
    static boolean ranged(LivingEntity target){
        return target instanceof net.minecraft.world.entity.monster.AbstractSkeleton||target instanceof net.minecraft.world.entity.monster.Pillager||target instanceof net.minecraft.world.entity.monster.Blaze;
    }
    boolean guard(OtherPresenceEntity b,ServerLevel l,SimpleContainer inv,LivingEntity target,int age,boolean cooldown){
        if(!(target instanceof Enemy)||b.isInWater()||!b.combatLit(l)||jumping){release(b,inv);return false;}
        if(guarding){
            if(age<guardUntil&&b.getOffhandItem().is(Items.SHIELD)&&b.isUsingItem()){
                b.getNavigation().stop();b.lookAtPoint(target.getEyePosition());phase="shield_guard";return true;
            }
            release(b,inv);guardNext=age+16;return false;
        }
        if(age<guardNext||!cooldown&&style!=PresenceCombatTactics.Style.SHIELD_APPROACH||b.distanceToSqr(target)>100)return false;
        if(!b.getOffhandItem().is(Items.SHIELD)){
            for(int i=0;i<inv.getContainerSize();i++)if(inv.getItem(i).is(Items.SHIELD)){
                var old=b.getOffhandItem();b.setItemSlot(EquipmentSlot.OFFHAND,inv.getItem(i));inv.setItem(i,old);shieldSlot=i;inv.setChanged();break;
            }
        }
        if(!b.getOffhandItem().is(Items.SHIELD)||b.isUsingItem())return false;
        b.getNavigation().stop();b.lookAtPoint(target.getEyePosition());b.startUsingItem(InteractionHand.OFF_HAND);
        guarding=true;guardAt=age;guardUntil=age+14;phase="shield_guard";return true;
    }
    void release(OtherPresenceEntity b,SimpleContainer inv){
        if(guarding&&b.isUsingItem()&&b.getUseItem().is(Items.SHIELD))b.stopUsingItem();
        guarding=false;
        if(shieldSlot>=0){
            var old=inv.getItem(shieldSlot);
            if(old.isEmpty()||old.is(Items.TORCH)||old.is(Items.LANTERN)){
                inv.setItem(shieldSlot,b.getOffhandItem());b.setItemSlot(EquipmentSlot.OFFHAND,old);inv.setChanged();
            }else if(b.getOffhandItem().is(Items.SHIELD)){
                var left=inv.addItem(b.getOffhandItem().copy());b.setItemSlot(EquipmentSlot.OFFHAND,left);inv.setChanged();
            }
            shieldSlot=-1;
        }
    }
    void maintenance(OtherPresenceEntity b,SimpleContainer inv,int age){
        if(age-calledAt>1){release(b,inv);jumping=false;}
    }
    boolean reposition(OtherPresenceEntity b,ServerLevel l,LivingEntity target,int age,boolean cover){
        if(age<routeAt&&!b.getNavigation().isDone())return true;
        routeAt=age+12;
        var delta=b.position().subtract(target.position()).multiply(1,0,1).normalize();
        if(delta.horizontalDistanceSqr()<.01)return false;
        var side=new Vec3(-delta.z,0,delta.x);
        for(int sign:new int[]{age%2==0?1:-1,age%2==0?-1:1})for(int dist:new int[]{2,3,4}){
            var q=BlockPos.containing(b.position().add(side.scale(sign*dist)).add(delta.scale(1)));
            if(!OtherPresenceEvents.validGround(l,q)||!l.getFluidState(q).isEmpty()||!l.getFluidState(q.below()).isEmpty())continue;
            if(cover){
                var eye=Vec3.atBottomCenterOf(q).add(0,b.getEyeHeight(),0);
                var hit=l.clip(new net.minecraft.world.level.ClipContext(target.getEyePosition(),eye,net.minecraft.world.level.ClipContext.Block.COLLIDER,net.minecraft.world.level.ClipContext.Fluid.NONE,b));
                if(hit.getType()==net.minecraft.world.phys.HitResult.Type.MISS)continue;
            }
            var path=b.getNavigation().createPath(q,0);
            if(path!=null&&path.canReach()&&b.getNavigation().moveTo(path,.8)){phase=cover?"cover":"strafe";return true;}
        }
        return false;
    }
}
