package wasthatyou.darkness.client;

import java.nio.file.Files;
import java.util.Properties;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.level.Level;
import wasthatyou.darkness.DarknessPayload;
import wasthatyou.darkness.LightRepelledPayload;
import wasthatyou.darkness.AtmosphereRules;
import wasthatyou.darkness.TerrorCues;
import wasthatyou.darkness.DarknessRules;
import wasthatyou.darkness.DarknessDomain;

public final class DarknessClient implements ClientModInitializer {
    private static boolean active;
    private static int exposure;
    private static double shownExposure;
    private static String visualMode = "full";
    private static boolean terrorSounds = true;
    private static boolean terrorTremor = true;

    @Override public void onInitializeClient() {
        loadOptions();
        ClientPlayNetworking.registerGlobalReceiver(DarknessPayload.TYPE, (payload, context) -> {
            active = payload.active();
            exposure = Math.max(0, Math.min(DarknessRules.FATAL_TICKS, payload.exposure()));
            if (!active) shownExposure = 0;
            TerrorFeedback.accept(active ? exposure : 0,active && terrorSounds,
                    payload.band(),payload.tolerance(),payload.safeMin(),payload.partialPresence());
        });
        ClientPlayNetworking.registerGlobalReceiver(LightRepelledPayload.TYPE, (payload, context) -> {
            if (terrorSounds && inActiveWorld()
                    && DarknessRules.lateExposure(payload.previousExposure())) {
                TerrorFeedback.lightRepelled();
            }
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            active = false; exposure = 0; shownExposure = 0;
            TerrorFeedback.disconnect();
        });
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (!inActiveWorld()) { shownExposure = 0; TerrorFeedback.disconnect(); return; }
            shownExposure += (exposure - shownExposure) * 0.25;
            TerrorFeedback.tick(exposure,terrorSounds);
        });
        HudRenderCallback.EVENT.register((graphics, deltaTracker) -> renderWarning(graphics));
    }

    private static void loadOptions() {
        var file = FabricLoader.getInstance().getConfigDir().resolve("wty-darkness-client.properties");
        try {
            Files.createDirectories(file.getParent());
            if (!Files.exists(file)) Files.writeString(file,
                    "# Visual accessibility: full, reduced or off\nvisualMode=full\nterrorSounds=true\nterrorTremor=true\n");
            var properties = new Properties();
            try (var reader = Files.newBufferedReader(file)) { properties.load(reader); }
            String mode = properties.getProperty("visualMode", "full").strip();
            terrorSounds = Boolean.parseBoolean(properties.getProperty("terrorSounds","true"));
            terrorTremor = Boolean.parseBoolean(properties.getProperty("terrorTremor","true"));
            if (mode.equals("full") || mode.equals("reduced") || mode.equals("off")) visualMode = mode;
        } catch (Exception ex) {
            System.err.println("[WTY DARKNESS] Could not read visual config: " + ex.getMessage());
        }
    }

    private static boolean inActiveWorld() {
        var client = Minecraft.getInstance();
        return active && client.player != null && client.level != null &&
                client.level.dimension().equals(Level.OVERWORLD);
    }

    public static double lightingStrength() {
        if (!inActiveWorld()) return 0.0;
        return switch (visualMode) { case "off" -> 0.0; case "reduced" -> 0.65; default -> 1.0; };
    }

    public static double visualExposure() { return inActiveWorld() ? shownExposure : 0; }

    public static float worldSoundGain() {
        return terrorSounds && inActiveWorld() ? (float)TerrorCues.worldGain(shownExposure) : 1;
    }
    public static float tremorStrength() {
        return terrorTremor && visualMode.equals("full") && inActiveWorld()
                ? (float)TerrorCues.tremor(shownExposure) : 0;
    }

    private static void renderWarning(GuiGraphics g) {
        if (!inActiveWorld() || visualMode.equals("off") || shownExposure < 2) return;
        double severity = AtmosphereRules.warning(shownExposure,visualMode.equals("reduced"));
        int w = g.guiWidth(), h = g.guiHeight();
        int depth = Math.min(w, h) / 5;
        if (depth < 1) return;
        // Non-flashing edge shading; the central world and HUD remain readable.
        for (int i = 0; i < 24; i++) {
            int outer = depth * i / 24, inner = depth * (i + 1) / 24;
            if (inner <= outer) continue;
            double falloff = 1.0 - i / 24.0;
            int alpha = (int)(190 * severity * falloff * falloff);
            int color = alpha << 24;
            g.fill(outer, outer, w - outer, inner, color);
            g.fill(outer, h - inner, w - outer, h - outer, color);
            g.fill(outer, inner, inner, h - inner, color);
            g.fill(w - inner, inner, w - outer, h - inner, color);
        }
    }
}
