package wasthatyou.voice;

import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class VoiceConsentTest {
    @Test void freshWorldDoesNotAuthorizeMicrophone() {
        var tag = new VoiceConsent().save(new CompoundTag(),null);
        assertFalse(tag.getBoolean("decided"));
        assertFalse(tag.getBoolean("echo"));
        assertFalse(tag.getBoolean("language"));
        assertFalse(tag.getBoolean("talk"));
    }
    @Test void explicitConsentSurvivesSave() {
        var tag = new CompoundTag();
        tag.putInt("version",1);
        for (String key : new String[]{"decided","echo","language","talk"}) tag.putBoolean(key,true);
        assertEquals(tag,VoiceConsent.load(tag,null).save(new CompoundTag(),null));
    }
    @Test void explicitAmbientPreferenceSurvivesSaveAndRevocation() {
        var tag = new CompoundTag();
        tag.putInt("version",1);
        for (String key : new String[]{"decided","echo","language","talk"}) tag.putBoolean(key,true);
        tag.putInt("ambientMode",2);
        var consent = VoiceConsent.load(tag,null);
        assertEquals(tag,consent.save(new CompoundTag(),null));
        assertTrue(consent.updatePreference(VoiceConsent.Feature.TALK,false));
        assertEquals(0,consent.save(new CompoundTag(),null).getInt("ambientMode"));
        tag.putInt("ambientMode",99);
        assertEquals(0,VoiceConsent.load(tag,null).save(new CompoundTag(),null).getInt("ambientMode"));
    }
    @Test void revokedEchoCannotRestoreDependentFeatures() {
        var tag = new CompoundTag();
        tag.putInt("version",1);
        tag.putBoolean("decided",true);
        tag.putBoolean("language",true);
        tag.putBoolean("talk",true);
        var restored = VoiceConsent.load(tag,null).save(new CompoundTag(),null);
        assertFalse(restored.getBoolean("echo"));
        assertFalse(restored.getBoolean("language"));
        assertFalse(restored.getBoolean("talk"));
    }

    @Test void manualOptInRequiresEachPreviousFeatureAndRevocationCascades() {
        var consent = new VoiceConsent();
        assertFalse(consent.updatePreference(VoiceConsent.Feature.LANGUAGE, true));
        assertFalse(consent.updatePreference(VoiceConsent.Feature.TALK, true));
        assertFalse(consent.isDirty());
        assertTrue(consent.updatePreference(VoiceConsent.Feature.ECHO, true));
        assertFalse(consent.updatePreference(VoiceConsent.Feature.TALK, true));
        assertTrue(consent.updatePreference(VoiceConsent.Feature.LANGUAGE, true));
        assertTrue(consent.updatePreference(VoiceConsent.Feature.TALK, true));
        assertTrue(consent.updatePreference(VoiceConsent.Feature.LANGUAGE, false));
        var saved = consent.save(new CompoundTag(), null);
        assertTrue(saved.getBoolean("echo"));
        assertFalse(saved.getBoolean("language"));
        assertFalse(saved.getBoolean("talk"));
    }

    @Test void unsupportedPreferenceCannotAuthorizeAManualCapture() {
        var original = new CompoundTag();
        original.putInt("version", 99);
        var consent = VoiceConsent.load(original, null);
        assertFalse(consent.updatePreference(VoiceConsent.Feature.ECHO, true));
        assertFalse(consent.isDirty());
    }
}
