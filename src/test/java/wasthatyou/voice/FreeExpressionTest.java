package wasthatyou.voice;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class FreeExpressionTest {
    private static final FreeExpression.Context CONTACT =
            new FreeExpression.Context("broken_language", false, false, false, false, "CURIOSITY=0.85");
    private static final FreeExpression.Context OBSERVED =
            new FreeExpression.Context("EXPLORE_REGION", false, true, false, false,
                    "CURIOSITY=0.85", "WALKING", true, true, "DOOR,BED",
                    "visits=2, features={door=1}", "OBSERVE");
    private static String line(String topic, String intent, String tone, String phrase) {
        return new com.google.gson.Gson().toJson(java.util.Map.of("topic",topic,"intent",intent,"tone",tone,"phrase",phrase));
    }
    @Test void supportsGroundedPortugueseSpeech() {
        var result = FreeExpression.parse(line("PLAYER_ACTIVITY", "CURIOSITY", "CURIOUS", "Aonde você vai?"), OBSERVED, "");
        assertEquals("Aonde você vai?", result.phrase());
        assertEquals(FreeExpression.Topic.PLAYER_ACTIVITY, result.topic());
        assertEquals(FreeExpression.Tone.CURIOUS, result.tone());
        assertTrue(FreeExpression.prompt(OBSERVED, "").contains("DOOR,BED"));
        assertTrue(FreeExpression.prompt(OBSERVED, "").contains("OBSERVE"));
    }
    @Test void supportsMonologueCommentAndDirectAddress() {
        var self = FreeExpression.parse(line("OWN_GOAL", "MONOLOGUE", "QUIET", "Preciso olhar melhor."), OBSERVED, "");
        assertEquals("Preciso olhar melhor.", FreeExpression.addressedPhrase(self, "WTYDev"));
        var comment = FreeExpression.parse(line("OBJECTS", "COMMENT", "FLAT", "Uma porta."), OBSERVED, "");
        assertEquals("Uma porta.", FreeExpression.addressedPhrase(comment, "WTYDev"));
        var direct = FreeExpression.parse(line("HOME", "DIRECT", "CURIOUS", "Você mora aqui?"), OBSERVED, "");
        assertEquals("WTYDev, Você mora aqui?", FreeExpression.addressedPhrase(direct, "WTYDev"));
        assertEquals(direct.phrase(), FreeExpression.addressedPhrase(direct, "invalid name"));
    }
    @Test void rejectsUnsupportedEvidenceAndIdentityRambles() {
        for (String topic : java.util.List.of("HOME","ENVIRONMENT","OBJECTS","PLAYER_ACTIVITY","OWN_GOAL","IDENTITY"))
            assertThrows(IllegalArgumentException.class, () -> FreeExpression.parse(
                    line(topic,"COMMENT","QUIET","Preciso entender."), CONTACT, ""));
        assertThrows(IllegalArgumentException.class, () -> FreeExpression.parse(
                line("CONTACT","IDENTITY","FLAT","Quem sou eu?"), CONTACT, ""));
        var identity = new FreeExpression.Context("identity_conflict", false, false, false, false, "");
        assertEquals(FreeExpression.Topic.IDENTITY, FreeExpression.parse(
                line("IDENTITY","IDENTITY","FLAT","Não sou igual a ele."), identity, "").topic());
    }
    @Test void silenceAndDuplicatesNeverProduceAudio() {
        assertTrue(FreeExpression.parse(line("NONE","SILENCE","FLAT",""), CONTACT, "").silent());
        assertEquals("", FreeExpression.parse(line("CONTACT","SILENCE","FLAT","Texto desnecessário."), CONTACT, "").phrase());
        assertTrue(FreeExpression.parse(line("CONTACT","CONTACT","QUIET","Olá!"), CONTACT, "olá.").silent());
    }
    @Test void rejectsMalformedOrUnboundedSpeech() {
        assertThrows(IllegalArgumentException.class, () -> FreeExpression.parse(
                line("CONTACT","CONTACT","LOUD","Olá"), CONTACT, ""));
        assertThrows(IllegalArgumentException.class, () -> FreeExpression.parse(
                line("CONTACT","CONTACT","FLAT","<speak>Olá</speak>"), CONTACT, ""));
        assertThrows(IllegalArgumentException.class, () -> FreeExpression.parse(
                line("CONTACT","CONTACT","FLAT","palavra ".repeat(19)), CONTACT, ""));
        assertThrows(IllegalArgumentException.class, () -> FreeExpression.parse(
                line("CONTACT","CURIOSITY","QUIET","Eu sei tudo."), CONTACT, ""));
    }
    @Test void schemaAdvertisesOnlyAvailableTopics() {
        var schema = FreeExpression.schema(CONTACT);
        var props = schema.getAsJsonObject("properties");
        var topics = props.getAsJsonObject("topic").getAsJsonArray("enum").toString();
        assertTrue(topics.contains("CONTACT"));
        assertFalse(topics.contains("IDENTITY"));
        assertFalse(topics.contains("OBJECTS"));
        var intents = props.getAsJsonObject("intent").getAsJsonArray("enum");
        assertFalse(intents.toString().contains("HOME"));
        assertFalse(intents.toString().contains("IDENTITY"));
        assertFalse(intents.toString().contains("ENVIRONMENT"));
        assertTrue(intents.toString().contains("MONOLOGUE"));
        assertTrue(intents.toString().contains("DIRECT"));
    }

    @Test void independentActivityDoesNotInventPlayerContact() {
        var alone = new FreeExpression.Context("residence_EXPLORE", false, true, false, false,
                "CURIOSITY=0.85", "UNKNOWN", false, true, "", "visits=2", "EXPLORE", true);
        assertFalse(FreeExpression.topics(alone).contains(FreeExpression.Topic.CONTACT));
        assertTrue(FreeExpression.topics(alone).contains(FreeExpression.Topic.OWN_GOAL));
        assertEquals(FreeExpression.Intent.MONOLOGUE, FreeExpression.parse(
                line("OWN_GOAL","MONOLOGUE","QUIET","Preciso olhar o outro lado."), alone, "").intent());
        assertThrows(IllegalArgumentException.class, () -> FreeExpression.parse(
                line("HOME","DIRECT","QUIET","Você mora aqui?"), alone, ""));
        var intents = FreeExpression.schema(alone).getAsJsonObject("properties").getAsJsonObject("intent");
        assertFalse(intents.toString().contains("DIRECT"));
    }

    @Test void virtualPresenceCannotProposeAddressedQuestions() {
        var virtual=new FreeExpression.Context("free_observation",false,false,false,false,"",
                "WALKING",true,false);
        var intents=FreeExpression.schema(virtual).getAsJsonObject("properties")
                .getAsJsonObject("intent").getAsJsonArray("enum");
        assertFalse(intents.toString().contains("CURIOSITY"));
        assertThrows(IllegalArgumentException.class,()->FreeExpression.parse(
                line("CONTACT","DIRECT","QUIET","Você está aqui?"),virtual,""));
        assertEquals("Estou aqui.",FreeExpression.parse(
                line("CONTACT","CONTACT","QUIET","Estou aqui."),virtual,"").phrase());
    }

    @Test void aDistantBodyDoesNotMakeAQuestionEligible() {
        var context = new FreeExpression.Context("identity_conflict", false, false, false, false,
                "", "WALKING", true, true, "", "", "", false, false);
        assertTrue(FreeExpression.topics(context).contains(FreeExpression.Topic.IDENTITY));
        assertThrows(IllegalArgumentException.class, () -> FreeExpression.parse(
                line("CONTACT", "CONTACT", "QUIET", "Você está aqui?"), context, ""));
        var observed = FreeExpression.parse(line("IDENTITY", "COMMENT", "QUIET", "Não sou igual a ele."), context, "");
        assertFalse(observed.addressedQuestion());
    }
}
