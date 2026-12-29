package wasthatyou.darkness.client;

import java.nio.file.Files;
import java.util.Properties;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;
import org.lwjgl.glfw.GLFW;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.level.Level;
import wasthatyou.darkness.DarknessPayload;
import wasthatyou.darkness.DarknessIntroPayload;
import wasthatyou.darkness.LightRepelledPayload;
import wasthatyou.darkness.AtmosphereRules;
import wasthatyou.darkness.TerrorCues;
import wasthatyou.darkness.DarknessRules;
import wasthatyou.darkness.DarknessDomain;

public final class DarknessClient implements ClientModInitializer {
    private static boolean active,debugVisible;
    static boolean contactDebug() { return debugVisible; }
    private static DarknessPayload latest;
    private static KeyMapping debugKey;
    private static int exposure;
    private static double shownExposure;
    private static String visualMode = "full";
    private static boolean terrorSounds = true;
    private static boolean terrorTremor = true;
    private static boolean psychologicalMode = true;
    private static double nightOpen=wasthatyou.darkness.NightVisibility.DEFAULT_OPEN, nightCave=wasthatyou.darkness.NightVisibility.DEFAULT_CAVE, nightBlackout=wasthatyou.darkness.NightVisibility.DEFAULT_BLACKOUT, nightSilence=wasthatyou.darkness.NightVisibility.DEFAULT_SILENCE;

    @Override public void onInitializeClient() {
        loadOptions();
        EncounterClient.initialize();
        System.out.println("[WTY DARKNESS] ENCOUNTERS-1 enabled | visualMode="+visualMode);
        debugKey=KeyBindingHelper.registerKeyBinding(new KeyMapping("key.was-that-you.darkness_debug",GLFW.GLFW_KEY_F8,"category.was-that-you"));
        ClientPlayNetworking.registerGlobalReceiver(DarknessPayload.TYPE, (payload, context) -> {
            if(!visualMode.equals("off")&&!psychologicalMode)PresenceVisuals.onLightChange(latest,payload,visualMode.equals("reduced"));
            latest=payload;
            active = payload.active();
            exposure = Math.max(0, Math.min(DarknessRules.FATAL_TICKS, payload.exposure()));
            if (!active) shownExposure = 0;
            int audioExposure=payload.awaitingBody()?Math.min(exposure,TerrorCues.HUSH_TICK-1):exposure;
            TerrorFeedback.accept(active ? audioExposure : 0,active && terrorSounds&&!payload.physical(),
                    payload.band(),payload.tolerance(),payload.safeMin(),payload.partialPresence());
        });
        ClientPlayNetworking.registerGlobalReceiver(wasthatyou.darkness.PresencePulsePayload.TYPE,(payload,context)->context.client().execute(()->{
            if(terrorSounds&&inActiveWorld()&&latest!=null&&!latest.physical()&&!EncounterClient.silence())
                TerrorFeedback.abstractPulse(payload);
        }));
        ClientPlayNetworking.registerGlobalReceiver(wasthatyou.darkness.NearMissVisualPayload.TYPE,(payload,context)->context.client().execute(()->
            NearMissVisuals.accept(context.client(),!visualMode.equals("off")&&inActiveWorld()&&latest!=null&&!latest.physical()&&!EncounterClient.silence()?payload:wasthatyou.darkness.NearMissVisualPayload.stop(),!visualMode.equals("off"))));
        ClientPlayNetworking.registerGlobalReceiver(DarknessIntroPayload.TYPE,(payload,context)->{
            if(terrorSounds&&!psychologicalMode&&inActiveWorld()&&exposure>0&&(latest==null||!latest.physical()))TerrorFeedback.introduce();
        });
        ClientPlayNetworking.registerGlobalReceiver(LightRepelledPayload.TYPE, (payload, context) -> {
            if (terrorSounds && inActiveWorld()
                    && DarknessRules.lateExposure(payload.previousExposure())) {
                TerrorFeedback.lightRepelled(payload.origin());
            }
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            active = false; exposure = 0; shownExposure = 0; debugVisible=false;latest=null;PresenceVisuals.reset();
            TerrorFeedback.disconnect();NearMissVisuals.clear();
        });
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(client -> {
            NearMissVisuals.tick(client,!visualMode.equals("off")&&inActiveWorld()&&latest!=null&&!latest.physical()&&!EncounterClient.silence());
            while(debugKey.consumeClick()){if(client.player!=null&&client.screen==null)debugVisible=!debugVisible;}
            if (!inActiveWorld()) { shownExposure = 0; PresenceVisuals.reset(); TerrorFeedback.disconnect(); return; }
            shownExposure += (exposure - shownExposure) * 0.25;
            int audioExposure=latest!=null&&latest.awaitingBody()?Math.min(exposure,TerrorCues.HUSH_TICK-1):exposure;
            TerrorFeedback.tick(audioExposure,terrorSounds&&(latest==null||!latest.physical()));
            PresenceVisuals.tick(latest,shownExposure,terrorSounds);
        });
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(PostGrabEffects::tick);
        HudRenderCallback.EVENT.register((graphics,delta)->PostGrabEffects.render(graphics,visualMode));
        HudRenderCallback.EVENT.register((graphics, deltaTracker) -> {renderWarning(graphics);renderDebug(graphics);});
    }

    private static void renderDebug(GuiGraphics g){
        var mc=Minecraft.getInstance();
        if(!debugVisible||!inActiveWorld()||latest==null||mc.screen!=null||mc.options.hideGui)return;
        String domain=switch(latest.band()){
            case DarknessDomain.DARK -> "DARK";
            case DarknessDomain.CLOSE -> "CLOSE";
            case DarknessDomain.PERIPHERAL -> "PERIPHERAL";
            case DarknessDomain.DISTANT -> "DISTANT";
            default -> "SAFE";
        };
        String[] lines={"WTY | REFINEMENT-1",
            "Luz: "+latest.light()+" | "+domain,
            "Exposicao: "+latest.exposure()+"/"+DarknessRules.FATAL_TICKS+" ticks",
            "Fisico: "+latest.physical()+" | Aguardando: "+latest.awaitingBody(),
            "Tolerancia: "+latest.tolerance()+" | Presenca: "+(latest.partialPresence()?"ON":"OFF"),
            "VISUALS-2 | Vinheta: "+Math.round(PresenceVisuals.current()*100)+"% | Fumaca: "+PresenceVisuals.lastBurst()};
        int w=0;for(String line:lines)w=Math.max(w,mc.font.width(line));
        g.fill(5,5,15+w,15+lines.length*11,0xB0101115);
        for(int i=0;i<lines.length;i++)g.drawString(mc.font,lines[i],10,10+i*11,0xFFE8E8E8,false);
    }

    private static void loadOptions() {
        var file = FabricLoader.getInstance().getConfigDir().resolve("wty-darkness-client.properties");
        try {
            Files.createDirectories(file.getParent());
            if (!Files.exists(file)) Files.writeString(file,
                    "# Visual accessibility: full, reduced or off\nvisualMode=full\nterrorSounds=true\npsychologicalMode=true\nterrorTremor=true\nnightOpen=0.075\nnightCave=0.008\nnightBlackout=0.012\ndeadSilenceVisibility=0.14\n");
            var properties = new Properties();
            try (var reader = Files.newBufferedReader(file)) { properties.load(reader); }
            nightOpen=readVisual(properties,"nightOpen",0.075);
            nightCave=readVisual(properties,"nightCave",0.008);
            nightBlackout=readVisual(properties,"nightBlackout",0.012);
            nightSilence=readVisual(properties,"deadSilenceVisibility",wasthatyou.darkness.NightVisibility.DEFAULT_SILENCE);
            // Upgrade the previous shipped default, without overriding other custom settings.
            if(Math.abs(nightSilence-0.045)<0.000001)nightSilence=wasthatyou.darkness.NightVisibility.DEFAULT_SILENCE;
            String mode = properties.getProperty("visualMode", "full").strip();
            terrorSounds = Boolean.parseBoolean(properties.getProperty("terrorSounds","true"));
            psychologicalMode = Boolean.parseBoolean(properties.getProperty("psychologicalMode","true"));
            terrorTremor = Boolean.parseBoolean(properties.getProperty("terrorTremor","true"));
            if (mode.equals("full") || mode.equals("reduced") || mode.equals("off")) visualMode = mode;
        } catch (Exception ex) {
            System.err.println("[WTY DARKNESS] Could not read visual config: " + ex.getMessage());
        }
    }

    private static double readVisual(Properties p,String key,double fallback){
        try{return wasthatyou.darkness.NightVisibility.clamp(Double.parseDouble(p.getProperty(key,Double.toString(fallback))),fallback);}
        catch(NumberFormatException ex){return fallback;}
    }
    public static double nightFloor(int sky,long time,int encounter){
        return wasthatyou.darkness.NightVisibility.floor(sky,time,nightOpen,nightCave,encounter,nightBlackout,nightSilence);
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

    static boolean grabVisuals(){return !visualMode.equals("off");}
    public static boolean terrorSoundsEnabled(){return terrorSounds;}
    static boolean psychologicalMode(){return psychologicalMode;}
    public static float worldSoundGain(){return baseWorldSoundGain()*(terrorSounds?PostGrabEffects.gain():1f);}
    private static float baseWorldSoundGain() {
        if(terrorSounds&&inActiveWorld()&&EncounterClient.silence())return 1.55f;
        if(!terrorSounds||!inActiveWorld())return 1;
        float ordinary=(float)TerrorCues.worldGain(shownExposure);
        if(psychologicalMode)ordinary=.80f+.20f*ordinary;
        return Math.min(ordinary,TerrorFeedback.roarBackgroundGain());
    }
    public static float challengeSoundGain(){
        return terrorSounds&&inActiveWorld()?TerrorFeedback.challengeGain():1.0f;
    }
    public static float tremorStrength() {
        if(terrorTremor&&visualMode.equals("full")&&PostGrabEffects.active())return PostGrabEffects.shake();
        return terrorTremor && !psychologicalMode && visualMode.equals("full") && inActiveWorld()
                ? (float)TerrorCues.tremor(shownExposure) : 0;
    }

    private static void renderWarning(GuiGraphics g) {
        if (!inActiveWorld() || visualMode.equals("off") || Minecraft.getInstance().options.hideGui) return;
        double severity = PresenceVisuals.current()*(visualMode.equals("reduced")?0.40:1.0);
        if(psychologicalMode)severity*=.35;
        if(EncounterClient.silence())severity*=0.35;
        if(severity<0.003)return;
        int w = g.guiWidth(), h = g.guiHeight();
        int depth = (int)(Math.min(w,h)*(0.20+0.22*severity));
        if (depth < 1) return;
        // Non-flashing edge shading; the central world and HUD remain readable.
        for (int i = 0; i < 24; i++) {
            int outer = depth * i / 24, inner = depth * (i + 1) / 24;
            if (inner <= outer) continue;
            double falloff = 1.0 - i / 24.0;
            int alpha = (int)(250 * severity * Math.pow(falloff,1.25));
            int color = alpha << 24;
            g.fill(outer, outer, w - outer, inner, color);
            g.fill(outer, h - inner, w - outer, h - outer, color);
            g.fill(outer, inner, inner, h - inner, color);
            g.fill(w - inner, inner, w - outer, h - inner, color);
        }
    }
}
