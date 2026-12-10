package wasthatyou.voice;

import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class VoiceRolesTest {
    @Test void echoCategoriesAreDistinctAndDoNotTreatUnclassifiedSpeechAsAnInvite(){
        var seen=EnumSet.noneOf(LanguageLexicon.Purpose.class);
        for(var category:VoiceRoles.EchoCategory.values()){
            for(var purpose:category.purposes)assertTrue(seen.add(purpose),purpose.name());
        }
        assertFalse(seen.contains(LanguageLexicon.Purpose.OTHER));
        assertEquals(Set.of(LanguageLexicon.Purpose.INVITE),VoiceRoles.EchoCategory.INVITE.purposes);
        assertEquals(VoiceRoles.EchoCategory.INVITE,VoiceRoles.EchoCategory.parse("invite"));
        assertNull(VoiceRoles.EchoCategory.parse("unknown"));
    }
    @Test void copyIsNotACasualConversationRouteAndScenesHaveUniqueIds(){
        assertFalse(VoiceRoles.casualCopyAllowed());
        var ids=new HashSet<String>();
        for(var scene:VoiceRoles.Scene.values()){
            assertTrue(ids.add(scene.eventId));
            assertFalse(scene.authoredLine.isBlank());
        }
        assertEquals("false_room",VoiceRoles.Scene.FALSE_ROOM.eventId);
        assertEquals("Você não devia estar aqui. Esse é o MEU LUGAR.",VoiceRoles.Scene.FALSE_ROOM.authoredLine);
    }
}
