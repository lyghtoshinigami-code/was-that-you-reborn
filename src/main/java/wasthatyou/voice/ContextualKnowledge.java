package wasthatyou.voice;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import java.util.*;

/** Context-specific hypotheses backed by observed short lexical entries. No PCM or new transcripts. */
final class ContextualKnowledge {
    static final int LIMIT=256, PER_WORD=6;
    private static final Set<String> FUNCTION=Set.of("a","o","as","os","de","da","do","das","dos","e","em","no","na","nos","nas","um","uma","que","se","eu","me","te","ele","ela","por","pra","para","com","é","sem","perto","longe","aqui","ali","lá");
    record Key(String word,String example) {}
    record Sense(Key key,SemanticStudy.Hypothesis hypothesis) {}
    record Candidate(Key key,int observations,SemanticStudy.Hypothesis previous) {
        String evidence() {
            var json=new JsonObject();
            json.addProperty("expression",key.word());
            json.addProperty("example",key.example());
            json.addProperty("occurrences",observations);
            return new Gson().toJson(json);
        }
    }
    enum Status { UNKNOWN, TENTATIVE, ESTABLISHED, AMBIGUOUS }
    record Resolution(Status status,String meaning,LanguageLexicon.Purpose purpose) {}
    private final Map<Key,SemanticStudy.Hypothesis> senses=new LinkedHashMap<>();
    private static String norm(String s){return LanguageLexicon.normalize(s).replaceAll("[^\\p{L} ]"," ").replaceAll("\\s+"," ").strip();}
    private static Set<String> cues(String text,String word){
        var set=new HashSet<>(Arrays.asList(norm(text).split(" ")));
        set.remove(word);set.removeAll(FUNCTION);set.remove("");return set;
    }
    private static boolean negative(String text){
        return Arrays.stream(norm(text).split(" ")).anyMatch(Set.of("não","nunca","nem","sem")::contains);
    }
    private static boolean valid(Key k) {
        return k!=null&&LanguageLexicon.eligible(k.word())&&!k.word().contains(" ")
                &&!FUNCTION.contains(k.word())&&LanguageLexicon.eligible(k.example())&&k.example().contains(" ")
                &&Arrays.asList(k.example().split(" ")).contains(k.word())&&!cues(k.example(),k.word()).isEmpty();
    }
    List<Sense> all(){return senses.entrySet().stream().map(e->new Sense(e.getKey(),e.getValue())).toList();}
    List<Sense> forWord(String word){return senses.entrySet().stream().filter(e->e.getKey().word().equals(word)).map(e->new Sense(e.getKey(),e.getValue())).toList();}
    int size(){return senses.size();}
    void clear(){senses.clear();}
    void discard(String expression){senses.keySet().removeIf(k->k.word().equals(expression)||k.example().equals(expression));}
    private boolean room(Key k) {
        return senses.containsKey(k)||(senses.size()<LIMIT&&forWord(k.word()).size()<PER_WORD);
    }
    private static int count(LanguageLexicon lex,String expression) {
        var entry=lex.entry(expression);return entry==null?0:entry.count();
    }
    boolean restore(LanguageLexicon lex,Key key,SemanticStudy.Hypothesis h){
        if(!valid(key)||h==null||!room(key)||count(lex,key.word())==0
                ||h.observations()<1||h.observations()>count(lex,key.example())
                ||!SemanticStudy.validGloss(h.gloss())||(h.gloss().isBlank()&&h.purpose()!=LanguageLexicon.Purpose.OTHER)
                ||h.purpose()==null||h.agreements()<1||h.agreements()>100
                ||h.revisions()<h.agreements()||h.revisions()>100000)return false;
        senses.put(key,h);return true;
    }
    boolean reviewDue(LanguageLexicon lex,String word){
        return forWord(word).stream().anyMatch(s->
                count(lex,s.key().example())-s.hypothesis().observations()>=(s.hypothesis().meaningUsable()?4:2));
    }
    Optional<Candidate> next(LanguageLexicon lex) {
        Candidate best=null;long bestScore=Long.MIN_VALUE;
        var perWord=new HashMap<String,Integer>();
        for(var key:senses.keySet())perWord.merge(key.word(),1,Integer::sum);
        for(var e:lex.entries()){
            if(!e.expression().contains(" ")||e.count()<2)continue;
            for(String word:new LinkedHashSet<>(Arrays.asList(e.expression().split(" ")))){
                var key=new Key(word,e.expression());
                if(!valid(key)||lex.entry(word)==null)continue;
                var old=senses.get(key);
                if(old==null&&(senses.size()>=LIMIT||perWord.getOrDefault(word,0)>=PER_WORD))continue;
                int delta=e.count()-(old==null?0:old.observations());
                if(delta<(old==null?2:old.meaningUsable()?4:2))continue;
                // Prefer review of uncertain interpretations; then repeated and recent evidence.
                long score=(old!=null&&!old.meaningUsable()?1000:0)+Math.min(delta,32)*10L
                        +Math.max(0,32-Math.min(32,lex.observationClock()-lex.lastObserved(e.expression())));
                if(best==null||score>bestScore){best=new Candidate(key,e.count(),old);bestScore=score;}
            }
        }
        return Optional.ofNullable(best);
    }
    boolean apply(LanguageLexicon lex,Candidate c,SemanticStudy.Answer answer) {
        if(c==null||answer==null||!valid(c.key())||!room(c.key())
                ||!Objects.equals(senses.get(c.key()),c.previous())
                ||count(lex,c.key().example())<c.observations()||count(lex,c.key().word())==0
                ||c.observations()<1||(c.previous()!=null&&c.observations()<=c.previous().observations())
                ||answer.purpose()==null||!SemanticStudy.validGloss(answer.gloss())||(answer.gloss().isBlank()&&answer.purpose()!=LanguageLexicon.Purpose.OTHER))return false;
        var old=c.previous();
        boolean agrees=old!=null&&!answer.gloss().isBlank()&&old.purpose()==answer.purpose()&&norm(old.gloss()).equals(norm(answer.gloss()));
        var h=new SemanticStudy.Hypothesis(answer.gloss(),answer.purpose(),c.observations(),
                agrees?Math.min(100,old.agreements()+1):1,old==null?1:Math.min(100000,old.revisions()+1));
        return restore(lex,c.key(),h);
    }
    Resolution resolve(String word,String context) {
        word=LanguageLexicon.normalize(word);
        var cue=cues(context,word);
        var options=forWord(word);
        int high=0;var best=new ArrayList<Sense>();
        for(var s:options){
            if(s.hypothesis().gloss().isBlank())continue;
            var overlap=new HashSet<>(cues(s.key().example(),word));overlap.retainAll(cue);
            int score=overlap.size();
            if(score==0)continue;
            // A shared cue is association, not certainty. Negation mismatch cannot establish a meaning.
            if(negative(context)!=negative(s.key().example()))continue;
            if(score>high){best.clear();high=score;}
            if(score==high)best.add(s);
        }
        if(best.isEmpty())return new Resolution(options.stream().filter(s->!s.hypothesis().gloss().isBlank()).map(s->s.hypothesis().purpose().name()+":"+norm(s.hypothesis().gloss())).distinct().count()>1?Status.AMBIGUOUS:Status.UNKNOWN,"",LanguageLexicon.Purpose.OTHER);
        var identities=new HashSet<String>();
        for(var s:best)identities.add(s.hypothesis().purpose().name()+":"+norm(s.hypothesis().gloss()));
        if(identities.size()>1)return new Resolution(Status.AMBIGUOUS,"",LanguageLexicon.Purpose.OTHER);
        var h=best.stream().map(Sense::hypothesis).max(Comparator.comparing(SemanticStudy.Hypothesis::meaningUsable).thenComparingDouble(SemanticStudy.Hypothesis::confidence)).orElseThrow();
        return new Resolution(h.meaningUsable()?Status.ESTABLISHED:Status.TENTATIVE,h.gloss(),h.purpose());
    }
}
