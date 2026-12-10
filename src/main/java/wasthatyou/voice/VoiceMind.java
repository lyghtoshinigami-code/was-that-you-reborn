package wasthatyou.voice;

import java.util.*;

/** Phase 2: bounded PT-BR comprehension and text realization. No audio or world actions. */
final class VoiceMind {
    private VoiceMind() {}
    enum Sense { FIND, OPINION, LOCATION, EXISTENCE, CONTEXTUAL, UNKNOWN }
    enum Goal { ACKNOWLEDGE, CLARIFY, QUESTION, GREET, FAREWELL, RESPECT_REFUSAL, REFLECT }
    record Topic(String lemma, String surface, NativeDictionary.Gender gender, boolean plural) {
        String definite() { return (gender == NativeDictionary.Gender.F ? (plural ? "as " : "a ") : (plural ? "os " : "o ")) + surface; }
        String about() { return "sobre " + definite(); }
    }
    record Frame(NativeDialogue.Understanding understanding, Topic topic, Sense sense, Goal goal, boolean valid) {}
    private static final Map<String,String> COLLOQUIAL = Map.ofEntries(
            Map.entry("cadê","onde está"), Map.entry("cê","você"), Map.entry("tá","está"),
            Map.entry("tô","estou"), Map.entry("pra","para"), Map.entry("bora","vamos"),
            Map.entry("gruta","caverna"), Map.entry("trilha","caminho"));
    private static final Set<String> HEDGES = Set.of("talvez","parece","possivelmente","provavelmente");
    private static final Set<String> NEGATIONS = Set.of("não","nunca","nem");
    private static final Set<String> LOCATION = Set.of("onde","cadê","aqui","ali","lá","perto","longe","dentro","fora");
    private static final Set<String> REFERENCE = Set.of("isso","isto","ela","ele","essa","esse","aquela","aquele","onde","cadê","lá","ali");
    static List<String> tokens(String text) {
        return Arrays.stream(LanguageLexicon.normalize(text).split("[^\\p{L}]+")).filter(s->!s.isBlank()).limit(20).toList();
    }
    private static Topic topic(List<String> words, LanguageLexicon lex) {
        Topic found=null;
        Topic learnedTopic=null;
        String context=String.join(" ",words);
        for (String token:words) {
            String alias=COLLOQUIAL.getOrDefault(token,token);
            var resolved=lex.contextual.resolve(token,context);
            if(resolved.status()==ContextualKnowledge.Status.AMBIGUOUS || resolved.status()==ContextualKnowledge.Status.TENTATIVE)continue;
            var word=NativeDictionary.lookup(alias);
            if(resolved.status()==ContextualKnowledge.Status.ESTABLISHED){
                // Only a grounded dictionary noun can enter the native topic grammar.
                // Other learned definitions remain hypotheses, visible through diagnostics.
                var contextual=NativeDictionary.lookup(resolved.meaning());
                if(resolved.purpose()==LanguageLexicon.Purpose.OBJECT && contextual!=null)word=contextual;
                else if(word!=null && word.part()==NativeDictionary.Part.NOUN)continue;
            }
            // Learned meanings can recognize a game noun only when the established
            // definition itself is an unambiguous dictionary noun, never arbitrary text.
            if(word==null && resolved.status()==ContextualKnowledge.Status.UNKNOWN) {
                var learned=lex.meaning(token);
                if(learned!=null && learned.meaningUsable() && learned.purpose()==LanguageLexicon.Purpose.OBJECT)
                    word=NativeDictionary.lookup(LanguageLexicon.normalize(learned.gloss()));
            }
            if(word==null || word.part()!=NativeDictionary.Part.NOUN || word.purpose()!=LanguageLexicon.Purpose.OBJECT
                    || word.gender()==NativeDictionary.Gender.NONE) continue;
            String surface=word.lemma();
            var inflected=NativeDictionary.lookup(alias);
            boolean plural=alias.endsWith("s") && !alias.equals(word.lemma())
                    && inflected!=null && inflected.lemma().equals(word.lemma());
            if(plural) surface=alias;
            found=new Topic(word.lemma(),surface,word.gender(),plural);
            if(resolved.status()==ContextualKnowledge.Status.ESTABLISHED)learnedTopic=found;
        }
        return learnedTopic!=null?learnedTopic:found;
    }
    static Frame analyze(String text, LanguageLexicon lex, Topic previous) {
        if(!LanguageLexicon.validObservation(text))
            return new Frame(new NativeDialogue.Understanding(LanguageLexicon.Purpose.OTHER,"",false,0,0,
                    NativeDialogue.Certainty.UNKNOWN),null,Sense.UNKNOWN,Goal.CLARIFY,false);
        var all=tokens(text);
        int contrast=all.lastIndexOf("mas");
        if(contrast<0) contrast=all.lastIndexOf("porém");
        var clause=contrast>=0 && contrast+1<all.size()?all.subList(contrast+1,all.size()):all;
        String clean=String.join(" ",clause);
        var canonical=clause.stream().map(s->COLLOQUIAL.getOrDefault(s,s)).toList();
        String normalized=String.join(" ",canonical);
        var raw=NativeDialogue.understand(text,lex);
        boolean question=LanguageLexicon.question(text,normalized);
        boolean opinion=clean.matches(".*\\b(?:acho|achava|acredito|penso) que\\b.*");
        boolean tentative=opinion || clause.stream().anyMatch(HEDGES::contains) || clean.contains("não sei se") || clean.contains("não tenho certeza");
        boolean negative=clause.stream().anyMatch(NEGATIONS::contains);
        var purpose=question?LanguageLexicon.Purpose.QUESTION:lex.purposeFor(clean);
        if(!question && (tentative || (negative && purpose==LanguageLexicon.Purpose.DISCOVERY)))
            purpose=LanguageLexicon.Purpose.DESCRIPTION;
        if(!question && !tentative && !negative && clean.matches(".*\\b(?:achei|encontrei|descobri)\\b.*"))
            purpose=LanguageLexicon.Purpose.DISCOVERY;
        var certainty=question?NativeDialogue.Certainty.UNKNOWN:tentative?NativeDialogue.Certainty.TENTATIVE:
                negative?NativeDialogue.Certainty.NEGATED:NativeDialogue.Certainty.ASSERTED;
        Topic target=topic(clause,lex);
        if(target==null && contrast>=0 && contrast+1<all.size() && clause.stream().anyMatch(REFERENCE::contains)) target=topic(all.subList(0,contrast),lex);
        if(target==null && (clause.stream().anyMatch(REFERENCE::contains) || purpose==LanguageLexicon.Purpose.AGREEMENT))
            target=previous;
        Sense sense=opinion?Sense.OPINION:purpose==LanguageLexicon.Purpose.DISCOVERY?Sense.FIND:
                clause.stream().anyMatch(LOCATION::contains)?Sense.LOCATION:
                clean.matches(".*\\b(?:tem|existe|há)\\b.*")?Sense.EXISTENCE:Sense.UNKNOWN;
        // Generic contextual resolution: learned evidence, not a list of words.
        if(sense==Sense.UNKNOWN && clause.stream().anyMatch(token->
                lex.contextual.resolve(token,clean).status()==ContextualKnowledge.Status.ESTABLISHED))
            sense=Sense.CONTEXTUAL;
        Goal goal=switch(purpose) {
            case GREETING -> Goal.GREET;
            case FAREWELL -> Goal.FAREWELL;
            case REFUSAL -> Goal.RESPECT_REFUSAL;
            case QUESTION -> Goal.QUESTION;
            case OTHER -> Goal.CLARIFY;
            default -> Goal.ACKNOWLEDGE;
        };
        return new Frame(new NativeDialogue.Understanding(purpose,target==null?"":target.lemma(),negative,
                raw.knownWords(),raw.totalWords(),certainty),target,sense,goal,true);
    }
    /** Generate alternatives from a semantic frame, never inventing a world fact. */
    static List<String> realize(Frame frame) {
        if(!frame.valid())return List.of("Não compreendi a frase.");
        var in=frame.understanding();
        Topic t=frame.topic();
        String about=t==null?"": " "+t.about();
        if(frame.goal()==Goal.GREET)return List.of("Olá.","Oi.","Olá, tudo bem?");
        if(frame.goal()==Goal.FAREWELL)return List.of("Até mais.","Até logo.","Tchau.");
        if(frame.goal()==Goal.RESPECT_REFUSAL)return List.of("Tudo bem.","Entendi.","Certo.");
        if(frame.goal()==Goal.QUESTION)return t==null?List.of("Ainda não sei responder.","Pode explicar melhor?"):
                List.of("Ainda não sei responder"+about+".","Preciso entender melhor "+t.definite()+".","Não tenho informação suficiente"+about+".");
        if(in.certainty()==NativeDialogue.Certainty.TENTATIVE)
            return List.of("Entendi que há dúvida"+about+".","Ainda não tenho certeza"+about+".","Preciso saber mais"+about+".");
        if(in.certainty()==NativeDialogue.Certainty.NEGATED)
            return t==null?List.of("Entendi que você negou isso.","Não vou tratar isso como confirmação."):
                    List.of("Entendi que você negou algo"+about+".","Entendi que não houve confirmação"+about+".");
        if(in.purpose()==LanguageLexicon.Purpose.DISCOVERY && t!=null)
            return List.of("Você mencionou "+t.definite()+".","Entendi seu relato"+about+".","Você falou que encontrou "+t.definite()+".");
        if(frame.goal()==Goal.CLARIFY)
            return t==null?List.of("Ainda não entendi.","Pode explicar melhor?"):List.of("Reconheci o assunto"+about+".","Quero entender melhor"+about+".");
        if(in.purpose()==LanguageLexicon.Purpose.AGREEMENT)
            return List.of("Certo.","Entendi.","Tudo bem.");
        if(in.purpose()==LanguageLexicon.Purpose.CALL)
            return List.of("Entendi o chamado.","Ouvi você me chamar.");
        if(in.purpose()==LanguageLexicon.Purpose.INVITE)
            return List.of("Entendi o convite.","Ouvi seu convite.");
        if(in.purpose()==LanguageLexicon.Purpose.WARNING)return List.of("Entendi o aviso.","Certo, vou considerar o aviso.");
        if(in.purpose()==LanguageLexicon.Purpose.WAIT)return List.of("Certo.","Entendi que você pediu para esperar.");
        return t==null?List.of(NativeDialogue.reply(in.purpose()),"Preciso entender melhor."):
                List.of("Entendi parte do que você disse"+about+".","Quero saber mais"+about+".");
    }
    static final class Session {
        private Topic topic;
        private final Deque<String> recent=new ArrayDeque<>();
        private int turns;
        private int corrections;
        int corrections(){return corrections;}
        private boolean ended;
        int turns(){return turns;}
        NativeDialogue.Turn respond(String text,LanguageLexicon lex) {
            var frame=analyze(text,lex,topic);
            if(ended)return new NativeDialogue.Turn("Diálogo encerrado.",frame.understanding(),true);
            boolean correction=frame.valid() && topic!=null && frame.topic()!=null &&
                    !topic.lemma().equals(frame.topic().lemma()) &&
                    (LanguageLexicon.normalize(text).startsWith("na verdade ")
                    || LanguageLexicon.normalize(text).startsWith("quer dizer ")
                    || LanguageLexicon.normalize(text).startsWith("corrigindo "));
            if(frame.valid() && frame.topic()!=null)topic=frame.topic();
            if(correction)corrections++;
            // The correction changes only this session's referent, not durable facts.
            var candidates=LanguageGenerator.validated(frame);
            String line=correction?"Entendi a correção: "+topic.definite()+".":ExpressionManager.chooseText(candidates, recent, lex.familiarWords());
            if(line.isBlank())line="Ainda não consegui entender.";
            if(!line.isBlank()){
                recent.addLast(line);
                if(recent.size()>4)recent.removeFirst();
            }
            turns++;
            ended=turns>=3 || frame.goal()==Goal.FAREWELL || frame.goal()==Goal.RESPECT_REFUSAL;
            return new NativeDialogue.Turn(line,frame.understanding(),ended);
        }
    }
}
