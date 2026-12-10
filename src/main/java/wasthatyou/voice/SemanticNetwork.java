package wasthatyou.voice;

import java.util.*;

/** Read-only semantic projection of the existing bounded, persisted textual lexicon.
 * Co-occurrence is evidence of association, not a synonym or a world fact. */
final class SemanticNetwork {
    enum Relation { DICTIONARY_LEMMA, ESTABLISHED_HYPOTHESIS, CO_OCCURRENCE }
    enum Knowledge { UNKNOWN, OBSERVED, TENTATIVE, ESTABLISHED, DICTIONARY }
    record Link(String target, Relation relation, int evidence) {}
    record Concept(String expression, Knowledge knowledge, List<Link> links, boolean reviewDue) {}
    private static final Set<String> FUNCTION = Set.of("a","o","as","os","de","do","da","dos","das","em","no","na","e","que","um","uma","eu","você","me","te","se","por","para","pra","não");
    private SemanticNetwork() {}
    static Concept inspect(LanguageLexicon lex,String expression) {
        String key=LanguageLexicon.normalize(expression);
        if(!LanguageLexicon.eligible(key))return new Concept("",Knowledge.UNKNOWN,List.of(),false);
        var entries=lex.entries();
        var entry=entries.stream().filter(e->e.expression().equals(key)).findFirst().orElse(null);
        var base=NativeDictionary.lookup(key);
        var learned=lex.meaning(key);
        Knowledge state=base!=null?Knowledge.DICTIONARY:learned!=null?
                (learned.meaningUsable()?Knowledge.ESTABLISHED:Knowledge.TENTATIVE):
                entry!=null?Knowledge.OBSERVED:Knowledge.UNKNOWN;
        var contextual=lex.contextual.forWord(key);
        if(base==null && contextual.stream().anyMatch(s->s.hypothesis().meaningUsable()))state=Knowledge.ESTABLISHED;
        else if(base==null && state!=Knowledge.ESTABLISHED &&
                contextual.stream().anyMatch(s->!s.hypothesis().gloss().isBlank()))state=Knowledge.TENTATIVE;
        var links=new ArrayList<Link>();
        if(base!=null && !base.lemma().equals(key))
            links.add(new Link(base.lemma(),Relation.DICTIONARY_LEMMA,0));
        if(learned!=null && learned.meaningUsable() && !learned.gloss().isBlank())
            links.add(new Link(learned.gloss(),Relation.ESTABLISHED_HYPOTHESIS,learned.observations()));
        for(var s:lex.contextual.forWord(key)){
            if(s.hypothesis().meaningUsable())
                links.add(new Link(s.hypothesis().gloss(),Relation.ESTABLISHED_HYPOTHESIS,s.hypothesis().observations()));
        }
        var related=new HashMap<String,Integer>();
        // Count the strongest observed short expression for each neighbor, rather
        // than summing overlapping n-grams from the same utterance as new evidence.
        for(var e:entries) {
            if(!e.expression().contains(" ") || !(" "+e.expression()+" ").contains(" "+key+" "))continue;
            for(String token:e.expression().split(" ")) {
                if(Arrays.asList(key.split(" ")).contains(token)||FUNCTION.contains(token))continue;
                related.merge(token,e.count(),Math::max);
            }
        }
        related.entrySet().stream().sorted(Map.Entry.<String,Integer>comparingByValue().reversed()
                .thenComparing(Map.Entry::getKey)).limit(8)
                .forEach(e->links.add(new Link(e.getKey(),Relation.CO_OCCURRENCE,e.getValue())));
        boolean due=lex.contextual.reviewDue(lex,key) || (entry!=null && learned!=null && entry.count()-learned.observations()>=(learned.meaningUsable()?4:2));
        return new Concept(key,state,List.copyOf(links),due);
    }
    record Assessment(int known,int observed,int uncertain,int unknown,boolean ambiguous,boolean reviewDue) {}
    static Assessment assess(LanguageLexicon lex,String text,VoiceMind.Frame frame) {
        int known=0,observed=0,uncertain=0,unknown=0; boolean due=false;
        if(!frame.valid())return new Assessment(0,0,0,0,true,false);
        // Only one pass over entries for per-token metacognition.
        var entries=new HashMap<String,LanguageLexicon.Entry>();
        for(var e:lex.entries())entries.put(e.expression(),e);
        for(String token:new LinkedHashSet<>(VoiceMind.tokens(text))) {
            if(FUNCTION.contains(token))continue;
            var base=NativeDictionary.lookup(token);
            var hypothesis=lex.meaning(token);
            var entry=entries.get(token);
            var resolved=lex.contextual.resolve(token,text);
            if(resolved.status()==ContextualKnowledge.Status.AMBIGUOUS ||
                    resolved.status()==ContextualKnowledge.Status.TENTATIVE)uncertain++;
            else if(resolved.status()==ContextualKnowledge.Status.ESTABLISHED ||
                    base!=null || (hypothesis!=null&&hypothesis.meaningUsable()))known++;
            else if(hypothesis!=null)uncertain++;
            else if(entry!=null)observed++;
            else unknown++;
            if(lex.contextual.reviewDue(lex,token)||(entry!=null&&hypothesis!=null&&entry.count()-hypothesis.observations()>=(hypothesis.meaningUsable()?4:2)))due=true;
        }
        boolean ambiguous=VoiceMind.tokens(text).stream().anyMatch(token->
                lex.contextual.resolve(token,text).status()==ContextualKnowledge.Status.AMBIGUOUS);
        return new Assessment(known,observed,uncertain,unknown,ambiguous,due);
    }
}
