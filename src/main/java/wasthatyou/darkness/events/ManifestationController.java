package wasthatyou.darkness.events;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.world.entity.Entity;

/** One physical identity per server, including debug bodies. */
public final class ManifestationController {
    public enum Form { NONE, PURSUER, HUMANOID }
    private static Entity body;
    private ManifestationController(){}
    public static void initialize(){
        ServerLifecycleEvents.SERVER_STARTED.register(s->body=null);
        ServerLifecycleEvents.SERVER_STOPPING.register(s->stop());
        ServerEntityEvents.ENTITY_LOAD.register((entity,world)->{
            if(!(entity instanceof ListeningEntity)&&!(entity instanceof OtherPresenceEntity))return;
            if(BlackoutEvents.eventActive()&&body!=entity){entity.discard();return;}
            if(body!=null&&body.isAlive()&&body!=entity){entity.discard();return;}
            body=entity;
        });
        ServerEntityEvents.ENTITY_UNLOAD.register((entity,world)->{if(body==entity)body=null;});
    }
    public static Form form(){return body==null||!body.isAlive()?Form.NONE:body instanceof ListeningEntity?Form.PURSUER:Form.HUMANOID;}
    static ListeningEntity normalListener(){
        return body instanceof ListeningEntity mob&&mob.isAlive()&&!mob.acousticOnly()&&!mob.repelling()&&!mob.transforming()&&!mob.lightRoaring()?mob:null;
    }
    public static boolean free(){return form()==Form.NONE;}
    public static boolean owns(Entity e){return body==e&&e.isAlive();}
    public static void requestHumanoidExit(){if(body instanceof OtherPresenceEntity other&&other.isAlive())other.requestExit();}
    public static void stop(){if(body!=null)body.discard();body=null;}
}
