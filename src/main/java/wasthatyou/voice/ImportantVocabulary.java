package wasthatyou.voice;

import java.util.*;

/** Bounded long-term textual knowledge derived from ordinary observed game language.
 * No PCM, recording identifiers, audio paths or reconstruction instructions. */
final class ImportantVocabulary {
    static final int PER_SECTION=12;
    static final int MIN_OBSERVATIONS=1;
    enum Section {
        CONTACT("Chamados e cumprimentos"), RESPONSE("Respostas"),
        QUESTION("Dúvidas"), REACTION("Reações"), ORIENTATION("Orientação"),
        ACTION("Ações"), ENVIRONMENT("Ambiente");
        final String label;
        Section(String label){this.label=label;}
    }
    private static final Set<String> RESPONSES=Set.of("sim","não","talvez","tá bom","tudo bem","sei lá","tanto faz","pode ser");
    private static final Set<String> QUESTIONS=Set.of("onde","como","quando","quem","qual","por que","não sei","não entendi","não tenho certeza","como assim");
    private static final Set<String> CONTACT=Set.of("ei","oi","olá","opa","psiu","e aí","vem aqui","vem cá","pera aí","espera aí");
    private static final Set<String> ORIENTATION=Set.of("aqui","ali","lá","perto","longe","dentro","fora","atrás","na frente","acima","abaixo","direita","esquerda");
    private static final Set<String> REACTIONS=Set.of("ah","oh","nossa","caramba","que estranho","que legal","que coisa");
    private ImportantVocabulary(){}
    static boolean priority(String expression) {
        return CONTACT.contains(expression)||RESPONSES.contains(expression)||QUESTIONS.contains(expression)
                ||ORIENTATION.contains(expression)||REACTIONS.contains(expression);
    }
    static Section section(String expression) {
        if(!LanguageLexicon.eligible(expression)||!LanguageLexicon.safeInput(expression))return null;
        if(CONTACT.contains(expression))return Section.CONTACT;
        if(RESPONSES.contains(expression))return Section.RESPONSE;
        if(QUESTIONS.contains(expression))return Section.QUESTION;
        if(ORIENTATION.contains(expression))return Section.ORIENTATION;
        if(REACTIONS.contains(expression))return Section.REACTION;
        var word=NativeDictionary.lookup(expression);
        if(word==null)return null; // no arbitrary names, unusual utterances or uncertain hypotheses
        return switch(word.purpose()) {
            case CALL, INVITE, WAIT, GREETING, FAREWELL -> Section.CONTACT;
            case AGREEMENT, REFUSAL -> Section.RESPONSE;
            case QUESTION -> Section.QUESTION;
            case SURPRISE -> Section.REACTION;
            case ACTION -> word.part()==NativeDictionary.Part.VERB?Section.ACTION:null;
            case OBJECT -> word.part()==NativeDictionary.Part.NOUN?Section.ENVIRONMENT:null;
            default -> null;
        };
    }
    static Map<Section,List<LanguageLexicon.Entry>> select(Collection<LanguageLexicon.Entry> entries,
                                                            java.util.function.ToLongFunction<String> lastObserved) {
        var grouped=new EnumMap<Section,List<LanguageLexicon.Entry>>(Section.class);
        for(var entry:entries) {
            if(entry.count()<MIN_OBSERVATIONS)continue;
            var section=section(entry.expression());
            if(section!=null)grouped.computeIfAbsent(section,k->new ArrayList<>()).add(entry);
        }
        // Frequency, distinct game contexts, recency; a repeated token inside one
        // utterance is still only one observation in LanguageLexicon.
        var rank=Comparator.<LanguageLexicon.Entry>comparingInt(e->priority(e.expression())?0:1)
                .thenComparing(Comparator.comparingInt((LanguageLexicon.Entry e)->Math.min(64,e.count())).reversed())
                .thenComparing(Comparator.comparingInt((LanguageLexicon.Entry e)->e.contexts().size()).reversed())
                .thenComparing(Comparator.comparingLong((LanguageLexicon.Entry e)->lastObserved.applyAsLong(e.expression())).reversed())
                .thenComparing(LanguageLexicon.Entry::expression);
        grouped.replaceAll((section,list)->list.stream().sorted(rank).limit(PER_SECTION).toList());
        return Collections.unmodifiableMap(grouped);
    }
}
