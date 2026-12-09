package wasthatyou.voice;

import de.maxhenkel.voicechat.api.VoicechatApi;
import de.maxhenkel.voicechat.api.VoicechatPlugin;
import de.maxhenkel.voicechat.api.VoicechatServerApi;

import de.maxhenkel.voicechat.api.events.EventRegistration;
import de.maxhenkel.voicechat.api.events.VoicechatServerStartedEvent;
import de.maxhenkel.voicechat.api.events.VoicechatServerStoppedEvent;

public final class WTYVoicePlugin implements VoicechatPlugin {

    private static volatile VoicechatServerApi serverApi;

    @Override
    public String getPluginId() {
        return "was-that-you";
    }

    @Override
    public void initialize(VoicechatApi api) {
        log("Voice Chat API initialized.");
        VoicePlayback.registerCommands();
        VoiceTranscription.initialize();
        VoiceListener.initialize();
        VoiceEcho.initialize();
        LanguageAcquisition.initialize();
        VoiceConsent.initialize();
    }

    @Override
    public void registerEvents(EventRegistration registration) {

        registration.registerEvent(
                VoicechatServerStartedEvent.class,
                this::onServerStarted
        );

        registration.registerEvent(
                VoicechatServerStoppedEvent.class,
                this::onServerStopped
        );

        VoiceListener.registerEvents(registration);
        VoiceEcho.registerEvents(registration);

        VoiceTranscription.registerEvents(registration);
        log("Voice events registered.");
    }

    private void onServerStarted(
            VoicechatServerStartedEvent event
    ) {

        serverApi = event.getVoicechat();

        log("Voice server connected.");
    }

    private void onServerStopped(
            VoicechatServerStoppedEvent event
    ) {

        VoicePlayback.stopAll();
        VoiceTranscription.clear();
        VoiceListener.clear();
        VoiceEcho.clear();
        LanguageAcquisition.clear();
        VoiceConsent.reset();
        serverApi = null;

        log("Voice server disconnected.");
    }

    public static VoicechatServerApi getServerApi() {
        return serverApi;
    }

    public static boolean isAvailable() {
        return serverApi != null;
    }

    private static void log(String message) {
        System.out.println("[WTY VOICE] " + message);
    }
}