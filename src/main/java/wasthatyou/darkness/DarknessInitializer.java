package wasthatyou.darkness;

import net.fabricmc.api.ModInitializer;

public final class DarknessInitializer implements ModInitializer {
    @Override public void onInitialize() {
        DarknessRuntime.initialize();
        System.out.println("[WTY REBORN] THE DARKNESS initialized");
    }
}
