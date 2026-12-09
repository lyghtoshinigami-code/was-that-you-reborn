package wasthatyou;

import net.fabricmc.api.ModInitializer;
import wasthatyou.voice.VoiceRuntime;

public final class WasThatYou implements ModInitializer {
    @Override public void onInitialize() {
        VoiceRuntime.initialize();
        System.out.println("[WTY REBORN] THE VOICE | no entity or legacy planner");
    }
}
