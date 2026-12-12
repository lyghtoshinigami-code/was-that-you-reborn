package wasthatyou.darkness;

import net.fabricmc.api.ModInitializer;

public final class DarknessInitializer implements ModInitializer {
    @Override public void onInitialize() {
        wasthatyou.fragilelight.FragileLight.initialize();
        AdvancementIcons.initialize();
        DarknessRuntime.initialize();
        System.out.println("[WTY REBORN] THE DARKNESS initialized");
    }
}
