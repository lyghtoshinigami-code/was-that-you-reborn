package wasthatyou.client;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import wasthatyou.voice.ConsentNet;

public final class WasThatYouClient implements ClientModInitializer {
    /** Held until the loading screens are gone, otherwise they would close ours. */
    private ConsentNet.Open pending;

    @Override public void onInitializeClient() {
        ClientPlayNetworking.registerGlobalReceiver(ConsentNet.Open.TYPE,(payload,context) -> pending=payload);
        ClientPlayConnectionEvents.DISCONNECT.register((handler,client) -> pending=null);
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (pending == null || client.player == null || client.screen != null) return;
            client.setScreen(new ConsentScreen(pending));
            pending=null;
        });
    }
}
