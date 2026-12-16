package wasthatyou.darkness.client;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import software.bernie.geckolib.animation.AnimationController;
import wasthatyou.darkness.events.ListeningEntity;
import wasthatyou.darkness.events.PursuerMobilityController;
import wasthatyou.darkness.events.PursuerJawContacts;

/** Use the actual current GeckoLib clip and its authored jaw track. No timer-based clatter. */
final class PursuerJawAudio {
    private record Clip(double duration,boolean loop,List<Double> contacts){}
    private record Cursor(String clip,double clipTick,double sampleTick){}
    private static final Map<UUID,Cursor> cursors=new HashMap<>();
    private static final Map<ResourceLocation,Map<String,Clip>> banks=new HashMap<>();
    private static ClientLevel world;
    private static ResourceManager resources;
    private PursuerJawAudio(){}
    static void reset(){cursors.clear();banks.clear();world=null;resources=null;}
    private static double x(JsonElement value){
        if(value==null||value.isJsonNull())return Double.NaN;
        if(value.isJsonArray()&&value.getAsJsonArray().size()>0){
            JsonElement first=value.getAsJsonArray().get(0);
            return first.isJsonPrimitive()&&first.getAsJsonPrimitive().isNumber()?first.getAsDouble():Double.NaN;
        }
        if(value.isJsonObject()){
            var obj=value.getAsJsonObject();
            return x(obj.has("post")?obj.get("post"):obj.has("vector")?obj.get("vector"):obj.get("pre"));
        }
        return Double.NaN;
    }
    private static Map<String,Clip> load(ResourceManager manager,ResourceLocation path){
        var result=new HashMap<String,Clip>();
        var resource=manager.getResource(path);
        if(resource.isEmpty())return result;
        try(var reader=resource.get().openAsReader()){
            var animations=JsonParser.parseReader(reader).getAsJsonObject().getAsJsonObject("animations");
            for(var entry:animations.entrySet()){
                var clip=entry.getValue().getAsJsonObject();
                var bones=clip.getAsJsonObject("bones");
                if(bones==null||!bones.has("jaw"))continue;
                var rotation=bones.getAsJsonObject("jaw").get("rotation");
                if(rotation==null||!rotation.isJsonObject())continue;
                var keys=new ArrayList<PursuerJawContacts.Key>();
                for(var key:rotation.getAsJsonObject().entrySet()){
                    try{
                        double tick=Double.parseDouble(key.getKey())*20.0;
                        double opening=x(key.getValue());
                        if(Double.isFinite(tick)&&Double.isFinite(opening))
                            keys.add(new PursuerJawContacts.Key(tick,opening));
                    }catch(NumberFormatException ignored){}
                }
                keys.sort(java.util.Comparator.comparingDouble(PursuerJawContacts.Key::tick));
                if(keys.isEmpty())continue;
                double length=clip.has("animation_length")?clip.get("animation_length").getAsDouble()*20.0:keys.getLast().tick();
                boolean loop=clip.has("loop")&&clip.get("loop").isJsonPrimitive()&&"true".equals(clip.get("loop").getAsString());
                var contacts=PursuerJawContacts.contacts(keys,loop);
                if(!contacts.isEmpty())result.put(entry.getKey(),new Clip(length,loop,contacts));
            }
            if(ListeningEntity.TRACE_MOTION)System.out.println("[WTY PURSUER JAW] loaded "+result.size()+" jaw-contact tracks");
        }catch(Exception error){
            System.err.println("[WTY PURSUER JAW] Could not read jaw tracks: "+error);
        }
        return result;
    }
    static void sample(ListeningEntity mob,long instance,ResourceLocation resource,float partial){
        Minecraft mc=Minecraft.getInstance();
        if(mc.level!=world||mc.getResourceManager()!=resources){
            reset();world=mc.level;resources=mc.getResourceManager();
        }
        UUID id=mob.getUUID();
        if(mc.level==null||mc.player==null||!DarknessClient.terrorSoundsEnabled()||mc.isPaused()
                ||mob.distanceToSqr(mc.player)>32*32){
            cursors.remove(id);return;
        }
        // Entity ages restart between manifestations. Use one clock across UUIDs.
        double now=mc.level.getGameTime()+partial;
        if(cursors.size()>=32&&!cursors.containsKey(id)){
            cursors.entrySet().removeIf(entry->now-entry.getValue().sampleTick()>40);
            if(cursors.size()>=32)cursors.remove(cursors.keySet().iterator().next());
        }
        var manager=mob.getAnimatableInstanceCache().<ListeningEntity>getManagerForId(instance);
        if(!(manager.getAnimationControllers().get("presence") instanceof PursuerMobilityController controller)){
            cursors.remove(id);return;
        }
        var current=controller.getCurrentAnimation();
        if(current==null||controller.getAnimationState()!=AnimationController.State.RUNNING){
            cursors.remove(id);return;
        }
        String name=current.animation().name();
        Clip clip=banks.computeIfAbsent(resource,path->load(resources,path)).get(name);
        if(clip==null){cursors.remove(id);return;}
        double tick=controller.clipTick();
        if(!Double.isFinite(tick)||tick<0){cursors.remove(id);return;}
        Cursor old=cursors.put(id,new Cursor(name,tick,now));
        if(old==null||!old.clip().equals(name)||now<old.sampleTick()||now-old.sampleTick()>5)return;
        boolean looped=tick<old.clipTick()&&clip.loop()&&old.clipTick()>=clip.duration()-6;
        if(tick<old.clipTick()&&!looped)return; // a restarted clip is not a closure
        int contacts=PursuerJawContacts.crossed(clip.contacts(),old.clipTick(),tick,clip.duration(),looped);
        for(int i=0;i<contacts;i++)PursuerAudio.jawImpact(mc,mob);
        if(contacts>0&&ListeningEntity.TRACE_MOTION)
            System.out.println("[WTY PURSUER JAW] "+name+" tick="+tick+" contacts="+contacts);
    }
}
