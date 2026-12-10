package wasthatyou.voice;

import java.util.Arrays;
import java.util.Set;

/** Bounded diagnostic of intent recognition, not open-ended conversation. */
final class NativeDialogue {
    private NativeDialogue() {}
    // Only ordinary game subjects, never player names, personal details, or arbitrary text.
    private static final Set<String> TOPICS = Set.of("casa","caverna","vila","madeira","pedra",
            "ferro","ouro","carvão","diamante","água","porta","baú","cama","tocha","rio","floresta",
            "ponte","celeiro","ovelha","galinha","vaca","árvore","minério","inventário");
    enum Certainty { UNKNOWN, TENTATIVE, NEGATED, ASSERTED }
    record Understanding(LanguageLexicon.Purpose purpose, String topic, boolean negative,
                         int knownWords, int totalWords, Certainty certainty) {}
    static Understanding understand(String text, LanguageLexicon lex) {
        if (!LanguageLexicon.safeInput(text))
            return new Understanding(LanguageLexicon.Purpose.OTHER,"",false,0,0,Certainty.UNKNOWN);
        var tokens = Arrays.stream(LanguageLexicon.normalize(text).split("[^\\p{L}]+"))
                .filter(s -> !s.isBlank()).limit(20).toList();
        String topic = "";
        int known = 0;
        for (String token : tokens) {
            var word = NativeDictionary.lookup(token);
            if (word != null) {
                known++;
                if (TOPICS.contains(word.lemma())) topic = word.lemma();
            } else {
                var learned = lex.meaning(token);
                if (learned != null && learned.meaningUsable()) known++;
            }
        }
        // A contrasting clause can replace the topic, but do not claim that a
        // reported event actually occurred. Interpret only the speaker's statement.
        String clause = LanguageLexicon.normalize(text);
        int contrast = clause.lastIndexOf(" mas ");
        if (contrast >= 0) clause = clause.substring(contrast + 5);
        var clauseTokens = Arrays.stream(clause.split("[^\\p{L}]+")).filter(s -> !s.isBlank()).toList();
        boolean negative = clauseTokens.stream().anyMatch(Set.of("não","nunca","nem")::contains);
        boolean tentative = clauseTokens.stream().anyMatch(Set.of("talvez","acho","parece","possivelmente")::contains)
                || clause.contains("não sei se") || clause.contains("não tenho certeza");
        var purpose = lex.purposeFor(contrast >= 0 ? clause : text);
        var certainty = purpose == LanguageLexicon.Purpose.QUESTION || tokens.isEmpty() ? Certainty.UNKNOWN
                : tentative ? Certainty.TENTATIVE : negative ? Certainty.NEGATED : Certainty.ASSERTED;
        return new Understanding(purpose,topic,negative,known,tokens.size(),certainty);
    }
    record Turn(String text, Understanding input, boolean ended) {}
    static final class Session {
        private String topic = "";
        private int turns;
        private boolean ended;
        int turns() { return turns; }
        Turn respond(String text, LanguageLexicon lex) {
            var input = understand(text,lex);
            if (ended) return new Turn("Diálogo encerrado.",input,true);
            if (!input.topic().isEmpty()) topic = input.topic();
            String response = reply(input.purpose());
            if (input.purpose() == LanguageLexicon.Purpose.QUESTION && !topic.isEmpty())
                response = "Sobre " + topic + ": ainda não tenho informação suficiente para responder.";
            else if (!input.topic().isEmpty() && input.certainty() == Certainty.TENTATIVE)
                response = "Entendi que há dúvida sobre " + topic + ".";
            else if (!input.topic().isEmpty() && input.certainty() == Certainty.NEGATED)
                response = "Entendi a negação sobre " + topic + ".";
            else if (input.purpose() == LanguageLexicon.Purpose.DISCOVERY && !topic.isEmpty())
                response = "Entendi que você mencionou " + topic + ".";
            else if (input.purpose() == LanguageLexicon.Purpose.OTHER && !input.topic().isEmpty())
                response = "Reconheci o assunto: " + topic + ". Ainda não compreendi a frase inteira.";
            else if (input.purpose() == LanguageLexicon.Purpose.AGREEMENT && !topic.isEmpty())
                response = "Certo. O assunto continua sendo " + topic + ".";
            turns++;
            ended = turns >= 3 || input.purpose() == LanguageLexicon.Purpose.FAREWELL
                    || input.purpose() == LanguageLexicon.Purpose.REFUSAL;
            return new Turn(response,input,ended);
        }
    }
    static String reply(LanguageLexicon.Purpose purpose) {
        return switch (purpose) {
            case GREETING -> "Olá.";
            case FAREWELL -> "Até mais.";
            case AGREEMENT -> "Entendi.";
            case REFUSAL -> "Tudo bem.";
            case WAIT -> "Certo.";
            case QUESTION -> "Ainda não sei responder a essa pergunta.";
            case CALL, INVITE -> "Entendi que você está me chamando. Ainda não posso me mover.";
            case DISCOVERY -> "Entendi que você encontrou algo.";
            case SURPRISE -> "Isso parece ter surpreendido você.";
            case WARNING -> "Entendi o aviso.";
            case OBJECT, DESCRIPTION, ACTION -> "Entendi parte do que você disse.";
            case OTHER -> "Ainda não compreendi o sentido.";
        };
    }
}
