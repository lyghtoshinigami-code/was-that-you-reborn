package wasthatyou.darkness.events;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.world.entity.Entity;

/** One active physical identity per server; inert comparison previews are separate. */
public final class ManifestationController {
    public enum Form { NONE, PURSUER, HUMANOID }
    private static Entity body;
    private static final java.util.Set<ListeningEntity> comparisons=new java.util.HashSet<>();
    private ManifestationController(){}
    public static void initialize(){
        ServerLifecycleEvents.SERVER_STARTING.register(s->{body=null;comparisons.clear();});
        ServerLifecycleEvents.SERVER_STOPPING.register(s->{PresenceSoloChunks.clear();stop();});
        ServerEntityEvents.ENTITY_LOAD.register((entity,world)->{
            if(!(entity instanceof ListeningEntity)&&!(entity instanceof OtherPresenceEntity))return;
            if(entity instanceof ListeningEntity mob&&mob.comparisonPreview()){
                if(form()!=Form.NONE||BlackoutEvents.eventActive()||comparisons.size()>=2){mob.discard();return;}
                comparisons.add(mob);return;
            }
            if(!comparisons.isEmpty()){entity.discard();return;}
            if(BlackoutEvents.eventActive()&&body!=entity){entity.discard();return;}
            if(body!=null&&body.isAlive()&&body!=entity){entity.discard();return;}
            body=entity;
        });
        ServerEntityEvents.ENTITY_UNLOAD.register((entity,world)->{if(body==entity)body=null;comparisons.remove(entity);});
    }
    public static Form form(){return body==null||!body.isAlive()?Form.NONE:body instanceof ListeningEntity?Form.PURSUER:Form.HUMANOID;}
    static OtherPresenceEntity trainingBody(net.minecraft.server.level.ServerPlayer player){return body instanceof OtherPresenceEntity other&&other.trainingFor(player)&&owns(other)?other:null;}
    static OtherPresenceEntity soloBody(){return body instanceof OtherPresenceEntity other&&other.playerLikeTarget()?other:null;}
    static ListeningEntity listener(){
        return body instanceof ListeningEntity mob&&owns(mob)?mob:null;
    }
    static ListeningEntity normalListener(){
        return body instanceof ListeningEntity mob&&mob.isAlive()&&!mob.nightPatrol()&&!mob.acousticOnly()&&!mob.repelling()&&!mob.transforming()&&!mob.lightRoaring()?mob:null;
    }
    static boolean availableForEvent(){
        var mob=listener();
        return free()||mob!=null&&mob.nightPatrol()&&!mob.lightRoaring();
    }
    public static boolean free(){return form()==Form.NONE&&comparisons.isEmpty();}
    static boolean ownsComparison(ListeningEntity mob){return comparisons.contains(mob)&&mob.isAlive();}
    public static boolean owns(Entity e){return body==e&&e.isAlive();}
    public static void requestHumanoidExit(){if(body instanceof OtherPresenceEntity other&&other.isAlive()&&!other.trainingActive())other.requestExit();}
    public static void stop(){if(body instanceof OtherPresenceEntity other&&other.isAlive())other.flushCarried();if(body!=null)body.discard();body=null;for(var mob:new java.util.ArrayList<>(comparisons))mob.discard();comparisons.clear();}
}
