package wasthatyou.darkness.events;

import net.minecraft.world.entity.EntityType;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraft.server.level.ServerPlayer;

/** Blind manifestation: its only navigation objective is a short-lived acoustic sample. */
public final class ListeningEntity extends PathfinderMob {
    private static final EntityDataAccessor<Boolean> INVESTIGATING=SynchedEntityData.defineId(ListeningEntity.class,EntityDataSerializers.BOOLEAN);
    private Vec3 heard;
    private int memory,attackDelay,repath;
    private BlackoutRegion bounds;
    public ListeningEntity(EntityType<? extends ListeningEntity> type,Level level){super(type,level);}
    public static AttributeSupplier.Builder attributes(){
        return PathfinderMob.createMobAttributes().add(Attributes.MAX_HEALTH,40).add(Attributes.MOVEMENT_SPEED,0.26)
            .add(Attributes.ATTACK_DAMAGE,4).add(Attributes.FOLLOW_RANGE,16);
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder builder){super.defineSynchedData(builder);builder.define(INVESTIGATING,false);}
    public boolean investigating(){return entityData.get(INVESTIGATING);}
    @Override protected void registerGoals(){} // no player target, retaliation, visual sensing or random pursuit
    void bind(BlackoutRegion region){bounds=region;}
    void hear(Vec3 source){
        if(bounds==null||!bounds.contains((int)Math.floor(source.x),(int)Math.floor(source.y),(int)Math.floor(source.z)))return;
        heard=source;memory=100;repath=0;entityData.set(INVESTIGATING,true);
    }
    @Override public void tick(){
        super.tick();
        if(level().isClientSide)return;
        if(bounds==null||!bounds.contains(blockPosition().getX(),blockPosition().getY(),blockPosition().getZ())){discard();return;}
        if(attackDelay>0)attackDelay--;
        if(heard==null||--memory<=0){
            heard=null;entityData.set(INVESTIGATING,false);getNavigation().stop();setSprinting(false);return;
        }
        double distance=position().distanceTo(heard);
        getLookControl().setLookAt(heard.x,heard.y,heard.z,20,20);
        if(distance>0.9){
            boolean run=distance>4;setSprinting(run);
            if(--repath<=0){getNavigation().moveTo(heard.x,heard.y,heard.z,run?1.25:0.82);repath=10;}
        }else{getNavigation().stop();setSprinting(false);}
        // Physical contact only, while investigating; no tracking of a player's live position.
        if(attackDelay==0){
            for(ServerPlayer p:level().getEntitiesOfClass(ServerPlayer.class,getBoundingBox().inflate(0.22),
                    p->p.isAlive()&&!p.isCreative()&&!p.isSpectator())){
                p.hurt(damageSources().mobAttack(this),4.0f);attackDelay=25;break;
            }
        }
    }
}
