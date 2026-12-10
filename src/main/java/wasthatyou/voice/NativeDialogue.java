package wasthatyou.voice;

/** Bounded diagnostic of intent recognition, not open-ended conversation. */
final class NativeDialogue {
    private NativeDialogue() {}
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
