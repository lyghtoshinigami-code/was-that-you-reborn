package wasthatyou.voice.client;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;
import wasthatyou.voice.ConsentPackets;

public final class VoiceConsentClient implements ClientModInitializer {
    private static ConsentPackets.State pending;
    @Override public void onInitializeClient(){
        KeyMapping key=KeyBindingHelper.registerKeyBinding(new KeyMapping(
            "key.was-that-you.voice_permissions",GLFW.GLFW_KEY_O,"category.was-that-you"));
        ClientPlayNetworking.registerGlobalReceiver(ConsentPackets.State.TYPE,(state,context)->{
            context.client().execute(()->{
                var mc=context.client();
                if(mc.screen instanceof VoiceConsentScreen screen){screen.receive(state);return;}
                if(state.open())pending=state;
            });
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler,client)->pending=null);
        ClientTickEvents.END_CLIENT_TICK.register(client->{
            while(key.consumeClick()){
                if(client.player!=null && client.screen==null &&
                        ClientPlayNetworking.canSend(ConsentPackets.Request.TYPE))
                    ClientPlayNetworking.send(new ConsentPackets.Request(ConsentPackets.OPEN,false));
            }
            if(pending!=null && client.player!=null && client.level!=null && client.screen==null){
                var state=pending;pending=null;client.setScreen(new VoiceConsentScreen(state));
            }
        });
    }
}
