package wasthatyou.darkness.events;
import java.util.UUID;
import net.minecraft.core.BlockPos;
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

/** Quiet observer: no attack goals, speech, imitation, or block changes. */
public final class OtherPresenceEntity extends PathfinderMob {
    private PresenceRules.Mode mode=PresenceRules.Mode.PERIPHERAL;
    private UUID subject;
    private int lifetime,age,exitAge,looked;
    private boolean exiting;
    private Path passingPath;
    private Vec3 lastObserved;
    private int lastObservedAge=-100;
    public OtherPresenceEntity(EntityType<? extends OtherPresenceEntity> type,Level level){super(type,level);setPersistenceRequired();}
    public static AttributeSupplier.Builder attributes(){return PathfinderMob.createMobAttributes().add(Attributes.MAX_HEALTH,20).add(Attributes.MOVEMENT_SPEED,0.25).add(Attributes.FOLLOW_RANGE,40);}
    @Override protected void registerGoals(){}
    @Override public boolean shouldBeSaved(){return false;}
    void configure(ServerPlayer p,PresenceRules.Mode m,int ticks,Path path){subject=p.getUUID();mode=m;lifetime=ticks;passingPath=path;}
    public void requestExit(){if(!exiting){exiting=true;getNavigation().stop();}}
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
    @Override public void tick(){
        super.tick();if(!(level() instanceof ServerLevel level))return;
        if(!ManifestationController.owns(this)){discard();return;}
        ServerPlayer p=subject==null?null:level.getServer().getPlayerList().getPlayer(subject);
        if(p==null||!p.isAlive()||p.level()!=level||p.isSpectator()||p.distanceToSqr(this)>80*80){discard();return;}
        age++;
        if(mode==PresenceRules.Mode.PERIPHERAL&&!exiting){
            getNavigation().stop();if(directlySeen(p))looked++;else looked=0;
            if(looked>=2){OtherPresenceConfig.log("PERIPHERAL noticed");discard();return;}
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
