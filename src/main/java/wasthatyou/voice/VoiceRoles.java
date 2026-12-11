package wasthatyou.voice;

import java.util.*;

/** Narrative roles, independent of audio storage and progression state.
 * Scene lines describe authored fictional performances, never player-voice montages. */
final class VoiceRoles {
    private VoiceRoles() {}
    enum EchoCategory {
        CALL(LanguageLexicon.Purpose.CALL),
        INVITE(LanguageLexicon.Purpose.INVITE),
        GREETING(LanguageLexicon.Purpose.GREETING),
        QUESTION(LanguageLexicon.Purpose.QUESTION),
        DISCOVERY(LanguageLexicon.Purpose.DISCOVERY),
        REACTION(LanguageLexicon.Purpose.SURPRISE,LanguageLexicon.Purpose.AGREEMENT,
                LanguageLexicon.Purpose.REFUSAL,LanguageLexicon.Purpose.WAIT,
                LanguageLexicon.Purpose.WARNING),
        FAREWELL(LanguageLexicon.Purpose.FAREWELL);
        final Set<LanguageLexicon.Purpose> purposes;
        EchoCategory(LanguageLexicon.Purpose... purposes){this.purposes=Set.of(purposes);}
        static EchoCategory parse(String raw){
            if(raw==null)return null;
            try{return valueOf(raw.toUpperCase(Locale.ROOT));}
            catch(IllegalArgumentException invalid){return null;}
        }
    }
    enum Scene {
        FIRST_COPY("first_copy","Eu sou real."),
        HOUSE_REPRODUCTION("house_reproduction","Eu fiz igual."),
        IDENTITY_CONFLICT("identity_conflict","Eu sou melhor que você."),
        RETURN("return","Eu voltei."),
        FALSE_ROOM("false_room","Você não devia estar aqui. Esse é o MEU LUGAR.");
        final String eventId, authoredLine;
        Scene(String eventId,String authoredLine){this.eventId=eventId;this.authoredLine=authoredLine;}
    }
    /** Fixed confrontation lines, assembled only by the explicit owner-only test command. */
    static final List<String> CONFRONTATION_LINES=List.of(
            "Eu sou real.","Eu sou melhor que você.","Eu voltei.","Esse lugar é meu.",
            "Você não devia estar aqui.","Eu fiz igual.","Esse é meu lugar.");
    /** Multiplayer: what the entity may say with an offline participant's own words. Edit freely. */
    static final List<String> IMPOSTOR_LINES=List.of(
            "sou eu","eu voltei","oi voltei","vem aqui","cadê você","me ajuda","abre a porta",
            "eu sou real","esse lugar é meu","você não devia estar aqui","eu lembro desse lugar");
    // The existing recorded-fragment catalog is a manual acoustic test,
    // not a narrative phrase catalog. No automatic delivery of player fragments.
    static boolean casualCopyAllowed(){return false;}
}
