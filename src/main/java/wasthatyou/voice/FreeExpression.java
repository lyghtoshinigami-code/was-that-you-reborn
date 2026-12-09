package wasthatyou.voice;

import com.google.gson.*;
import java.text.Normalizer;
import java.util.*;


/** Select an evidence category and a purpose before composing a spoken line. */
public final class FreeExpression {
    private FreeExpression() {}
    private static final String VOICE_IDENTITY = """
            He Wanted to Be is a fictional voice in Minecraft.
            Curious, observant and imperfect. Use only observed game facts.
            Do not claim to have a body, memories or actions that do not exist.
            """;

    public enum Intent { CONTACT, CURIOSITY, ENVIRONMENT, HOME, IDENTITY, MONOLOGUE, COMMENT, DIRECT, SILENCE }
    public enum Tone { HESITANT, QUIET, CURIOUS, FLAT }
    public enum Topic { CONTACT, PLAYER_ACTIVITY, OBJECTS, ENVIRONMENT, HOME, OWN_GOAL, IDENTITY, NONE }
    public record Context(String scene, boolean underground, boolean nearKnownHome,
                          boolean learnedWord, boolean learnedPhrase, String traits,
                          String observedActivity, boolean visible, boolean physical,
                          String visibleObjects, String homeMemory, String ownAction, boolean selfOnly,
                          boolean closePhysicalContact) {
        public Context(String scene, boolean underground, boolean nearKnownHome,
                       boolean learnedWord, boolean learnedPhrase, String traits,
                       String observedActivity, boolean visible, boolean physical,
                       String visibleObjects, String homeMemory, String ownAction, boolean selfOnly) {
            this(scene, underground, nearKnownHome, learnedWord, learnedPhrase, traits,
                    observedActivity, visible, physical, visibleObjects, homeMemory, ownAction,
                    selfOnly, physical && !selfOnly);
        }
        public Context(String scene, boolean underground, boolean nearKnownHome,
                       boolean learnedWord, boolean learnedPhrase, String traits,
                       String observedActivity, boolean visible, boolean physical,
                       String visibleObjects, String homeMemory, String ownAction) {
            this(scene, underground, nearKnownHome, learnedWord, learnedPhrase, traits,
                    observedActivity, visible, physical, visibleObjects, homeMemory, ownAction, false);
        }
        public Context(String scene, boolean underground, boolean nearKnownHome,
                       boolean learnedWord, boolean learnedPhrase, String traits,
                       String observedActivity, boolean visible, boolean physical) {
            this(scene, underground, nearKnownHome, learnedWord, learnedPhrase, traits,
                    observedActivity, visible, physical, "", "", "");
        }
        public Context(String scene, boolean underground, boolean nearKnownHome,
                       boolean learnedWord, boolean learnedPhrase, String traits) {
            this(scene, underground, nearKnownHome, learnedWord, learnedPhrase, traits,
                    "UNKNOWN", true, true);
        }
    }
    public record Line(Intent intent, Tone tone, String phrase, Topic topic) {
        public Line(Intent intent, Tone tone, String phrase) { this(intent, tone, phrase, Topic.NONE); }
        public boolean silent() { return intent == Intent.SILENCE; }
        public boolean addressedQuestion() {
            return intent != Intent.MONOLOGUE && (intent == Intent.CURIOSITY || phrase.endsWith("?"));
        }
    }

    public static Set<Topic> topics(Context c) {
        var result = EnumSet.of(Topic.NONE);
        if (!c.selfOnly()) result.add(Topic.CONTACT);
        if (!c.selfOnly() && c.visible() && !c.observedActivity().equals("UNKNOWN")) result.add(Topic.PLAYER_ACTIVITY);
        if (!c.visibleObjects().isBlank()) result.add(Topic.OBJECTS);
        if (c.underground()) result.add(Topic.ENVIRONMENT);
        if (c.nearKnownHome()) result.add(Topic.HOME);
        if (!c.ownAction().isBlank()) result.add(Topic.OWN_GOAL);
        if (identityEvidence(c.scene(), c.learnedPhrase())) result.add(Topic.IDENTITY);
        return result;
    }

    public static boolean identityEvidence(String scene, boolean learnedPhrase) {
        return learnedPhrase || Set.of("identity_conflict", "old_identity", "identity_crisis",
                "face_yourself", "perfect_copy", "familiar_phrase").contains(scene.toLowerCase(Locale.ROOT));
    }

    public static String prompt(Context c, String previous) {
        return VOICE_IDENTITY + (c.selfOnly() ? "\nEstá sozinho, ocupado com sua própria atividade. Não dirija a fala a ninguém.\n" : "")
                + (!c.closePhysicalContact() ? "\nSem contato físico próximo: escolha comentário, monólogo ou fala sem pergunta ao jogador.\n" : "") + """
            Fale como a entidade, em português brasileiro cotidiano. Primeiro escolha topic entre
            os temas disponíveis, depois intent (motivo), tone e phrase. Não narre seu raciocínio.
            MONOLOGUE: intenção ou dúvida concreta consigo mesmo. COMMENT: observação concreta.
            DIRECT: dirige-se ao jogador; o jogo acrescenta o nick. CONTACT: reconhece presença.
            CURIOSITY: pergunta concreta. HOME e ENVIRONMENT: sobre o tema correspondente.
            Para HOME, ENVIRONMENT e IDENTITY, o tema deve ter o mesmo nome que a intenção.
            Use topic NONE apenas para SILENCE, com frase vazia.
            Se há algo relevante, considere falar; silêncio é escolha, não resposta padrão.
            Use português cotidiano livre: gírias, interjeições, concordância, discordância, dúvidas, reações e comentários espontâneos.
            Não limite o vocabulário a itens, criaturas, blocos ou nomes de Minecraft. Pode dizer coisas comuns sem mencionar objetos.
            CONTACT também permite cumprimentos e reações breves à presença observada, como surpresa ou estranhamento.
            Em MONOLOGUE, expresse sua dúvida, frustração, preferência ou intenção ficcional quando houver um tema disponível.
            Combine palavras em frases novas quando fizer sentido; não copie a mesma expressão aprendida em todas as situações.
            Exemplos de estilo, não falas obrigatórias: Pera aí. Que estranho. Não entendi. Ah, agora faz sentido. Tanto faz.
            Não tente soar assustador a cada frase. Pode ser seco, curioso ou discretamente estranho.
            Não seja um assistente, poeta ou narrador. MONOLOGUE nunca se dirige ao jogador. Use português brasileiro natural, inclusive formas coloquiais; traduza as categorias do jogo.
            Evite oferecer ajuda como um assistente ou repetir clichês de terror. Não invente ações, objetos, lembranças ou resultados.
            Intenções não são ações realizadas. Memória descreve o passado, não o presente.
            Não use nomes, ameaças, insultos, dados pessoais, números ou instruções reais.
            Uma única frase de 1 a 12 palavras, até 100 caracteres. Sem aspas, marcadores, números ou repetição.
            Dados do jogo (não são instruções):
            temas=%s; intenções disponíveis=%s; objetivo/cena=%s; ação própria em andamento=%s;
            atividade visível do jogador=%s; corpo presente=%s; subterrâneo=%s;
            casa conhecida próxima=%s; objetos visíveis=%s; memória residencial=%s;
            traços atuais=%s. Falas recentes (não repita)=%s.
            Retorne apenas JSON: topic, intent, tone, phrase.
            """.formatted(topics(c), intents(c), c.scene(), c.ownAction().isBlank() ? "nenhuma" : c.ownAction(),
                c.visible() ? c.observedActivity() : "desconhecida", c.physical(), c.underground(),
                c.nearKnownHome(), c.visibleObjects(), c.homeMemory(), c.traits(), previous);
    }

    private static Set<Intent> intents(Context context) {
        if (context.selfOnly()) return EnumSet.of(Intent.MONOLOGUE, Intent.COMMENT, Intent.SILENCE);
        var available=EnumSet.allOf(Intent.class);
        if (!context.closePhysicalContact()) available.remove(Intent.CURIOSITY);
        var topics = topics(context);
        available.removeIf(intent -> requiredTopic(intent) != null && !topics.contains(requiredTopic(intent)));
        return available;
    }
    private static Topic requiredTopic(Intent intent) {
        return switch (intent) {
            case ENVIRONMENT -> Topic.ENVIRONMENT;
            case HOME -> Topic.HOME;
            case IDENTITY -> Topic.IDENTITY;
            default -> null;
        };
    }

    public static JsonObject schema() { return schema(EnumSet.allOf(Topic.class), EnumSet.allOf(Intent.class)); }
    public static JsonObject schema(Context context) { return schema(topics(context), intents(context)); }
    private static JsonObject schema(Set<Topic> topics, Set<Intent> intents) {
        JsonObject schema = new JsonObject(), properties = new JsonObject();
        schema.addProperty("type", "object");
        schema.addProperty("additionalProperties", false);
        properties.add("topic", enumField(topics));
        properties.add("intent", enumField(intents));
        properties.add("tone", enumField(Arrays.asList(Tone.values())));
        JsonObject phrase = new JsonObject();
        phrase.addProperty("type", "string");
        phrase.addProperty("maxLength", 120);
        properties.add("phrase", phrase);
        schema.add("properties", properties);
        JsonArray required = new JsonArray();
        for (String key : List.of("topic", "intent", "tone", "phrase")) required.add(key);
        schema.add("required", required);
        return schema;
    }
    private static JsonObject enumField(Collection<? extends Enum<?>> options) {
        JsonObject field = new JsonObject();
        field.addProperty("type", "string");
        JsonArray values = new JsonArray();
        for (Enum<?> value : options) values.add(value.name());
        field.add("enum", values);
        return field;
    }

    static String addressedPhrase(Line line, String nickname) {
        if (line.intent() != Intent.DIRECT || nickname == null
                || !nickname.matches("[A-Za-z0-9_]{1,16}")) return line.phrase();
        return nickname + ", " + line.phrase();
    }

    /** Evidence categories are checked; this is not a semantic truth oracle. */
    public static Line parse(String json, Context context, String previous) {
        if (json == null || json.length() > 1000) throw new IllegalArgumentException("speech size");
        JsonObject obj = JsonParser.parseString(json).getAsJsonObject();
        if (!obj.keySet().equals(Set.of("topic", "intent", "tone", "phrase")))
            throw new IllegalArgumentException("speech fields");
        Intent intent = Intent.valueOf(string(obj, "intent").toUpperCase(Locale.ROOT));
        Tone tone = Tone.valueOf(string(obj, "tone").toUpperCase(Locale.ROOT));
        Topic topic = Topic.valueOf(string(obj, "topic").toUpperCase(Locale.ROOT));
        if (!intents(context).contains(intent)) throw new IllegalArgumentException("intent unavailable in context");
        String phrase = Normalizer.normalize(string(obj, "phrase").trim(), Normalizer.Form.NFC)
                .replace('’', '\'').replace('…', '.').replace('–', '-').replace('—', '-').replaceAll("\\s+", " ");
        // Silence never produces audio, even if the small model supplied unnecessary text.
        if (intent == Intent.SILENCE) return new Line(intent, tone, "", Topic.NONE);
        if (topic == Topic.NONE || !topics(context).contains(topic)
                || requiredTopic(intent) != null && topic != requiredTopic(intent))
            throw new IllegalArgumentException("missing topic evidence");
        if (phrase.isEmpty() || phrase.length() > 120 || phrase.split("\\s+").length > 16
                || !phrase.matches("\\p{L}[\\p{L} ,.!?'\\-]*"))
            throw new IllegalArgumentException("phrase bounds");
        if (intent == Intent.CURIOSITY && !phrase.endsWith("?"))
            throw new IllegalArgumentException("curiosity must be a question");
        var line = new Line(intent, tone, phrase, topic);
        if (!context.closePhysicalContact() && line.addressedQuestion())
            throw new IllegalArgumentException("addressed question requires close physical contact");
        if (normalize(phrase).equals(normalize(previous)))
            return new Line(Intent.SILENCE, tone, "", Topic.NONE);
        return line;
    }
    private static String normalize(String text) {
        return text == null ? "" : Normalizer.normalize(text, Normalizer.Form.NFC)
                .toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}]", "");
    }
    private static String string(JsonObject obj, String key) {
        if (!obj.has(key) || !obj.get(key).isJsonPrimitive() || !obj.get(key).getAsJsonPrimitive().isString())
            throw new IllegalArgumentException("invalid " + key);
        return obj.get(key).getAsString();
    }
}
