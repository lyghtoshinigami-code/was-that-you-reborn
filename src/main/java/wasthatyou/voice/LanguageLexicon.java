package wasthatyou.voice;

import java.text.Normalizer;
import java.util.*;
import java.util.regex.Pattern;

/** Counts observations, not meanings proven by a single utterance. No audio or long transcripts. */
final class LanguageLexicon {
    static final int LIMIT = 2048;
    private int studySequence, promptCursor;
    // Logical clock advances only on recognized, valid observations, not idle time.
    private long observations;
    private static final long STALE_OBSERVATIONS=256;
    private final Map<String,Long> lastObserved=new HashMap<>();
    long observationClock(){return observations;}
    long lastObserved(String expression){return lastObserved.getOrDefault(expression,observations);}
    void restoreClock(long clock){observations=Math.max(0,Math.min(clock,Long.MAX_VALUE-1000000));}
    void restoreLastObserved(String expression,long at){
        if(entries.containsKey(expression))lastObserved.put(expression,Math.max(0,Math.min(at,observations)));
    }
    private double retention(Entry e){
        double freshness=Math.max(0,1-(observations-lastObserved(e.expression()))/(double)STALE_OBSERVATIONS);
        return freshness*(Math.log1p(Math.min(32,e.count()))
                +(meanings.containsKey(e.expression())&&meanings.get(e.expression()).meaningUsable()?1.25:0));
    }
    boolean markUsed(String phrase){
        if(!safeInput(phrase))return false;
        String clean=normalize(phrase).replaceAll("[^\\p{L} ]"," ").replaceAll("\\s+"," ").strip();
        var tokens=new LinkedHashSet<>(Arrays.asList(clean.split(" ")));
        tokens.add(clean);
        boolean changed=false;
        for(String expression:tokens)if(entries.containsKey(expression)){
            lastObserved.put(expression,observations);changed=true;
        }
        return changed;
    }
    private void discard(String expression){entries.remove(expression);meanings.remove(expression);lastObserved.remove(expression);contextual.discard(expression);}
    Map<ImportantVocabulary.Section,List<Entry>> importantVocabulary(){
        return ImportantVocabulary.select(entries.values(),this::lastObserved);
    }
    private Set<String> protectedVocabulary(){
        var result=new HashSet<String>();
        // A priority expression may be protected on its first observation.
        // Ordinary vocabulary needs repeated evidence before becoming exempt
        // from expiry; a recent use still refreshes its normal retention clock.
        importantVocabulary().values().forEach(list->list.forEach(e->{
            if(e.count()>=2 || ImportantVocabulary.priority(e.expression()))
                result.add(e.expression());
        }));
        return result;
    }
    private void expire(){
        var protectedWords=protectedVocabulary();
        entries.values().stream().filter(e->observations-lastObserved(e.expression())>=STALE_OBSERVATIONS)
                .filter(e->!protectedWords.contains(e.expression()))
                .map(Entry::expression).toList().forEach(this::discard);
    }
    enum Purpose { CALL, INVITE, SURPRISE, QUESTION, WAIT, DISCOVERY, GREETING, FAREWELL, AGREEMENT, REFUSAL, WARNING, DESCRIPTION, OBJECT, ACTION, OTHER }
    enum Context { MOVING, MINING, IDLE, UNDERGROUND, OTHER }
    record Entry(String expression, int count, Map<Purpose,Integer> purposes, Map<Context,Integer> contexts) {
        Purpose bestPurpose() {
            return purposes.entrySet().stream().filter(e -> e.getKey() != Purpose.OTHER)
                    .max(Comparator.<Map.Entry<Purpose,Integer>>comparingInt(Map.Entry::getValue)
                            .thenComparing(e -> e.getKey().name())).map(Map.Entry::getKey).orElse(Purpose.OTHER);
        }
        double confidence() {
            return purposes.getOrDefault(bestPurpose(), 0) / (double)Math.max(3, count);
        }
    }
    private final LinkedHashMap<String, Entry> entries = new LinkedHashMap<>();
    private final Map<String, SemanticStudy.Hypothesis> meanings = new HashMap<>();
    final ContextualKnowledge contextual = new ContextualKnowledge();
    Entry entry(String expression) { return entries.get(expression); }
    private static final Pattern WORD = Pattern.compile("[\\p{L}]{1,24}");
    private static final Set<String> STOP = Set.of("a","o","as","os","de","da","do","das","dos","um","uma","e","é","em","no","na","nos","nas","por","pra","para","que","se","eu","me","te","ele","ela","isso","esse","essa");
    private static final Pattern PRIVATE = Pattern.compile("(?iu)\\b(senha|telefone|celular|cpf|endereço|email|e-mail|rg|pix|meu nome|moro em|conta|login)\\b");
    static String normalize(String s) {
        return Normalizer.normalize(s == null ? "" : s, Normalizer.Form.NFC).strip().toLowerCase(Locale.ROOT);
    }
    static boolean eligible(String s) {
        return s != null && !s.isBlank() && s.length() <= 64 && s.split(" ").length <= 5
                && Arrays.stream(s.split(" ")).allMatch(w -> WORD.matcher(w).matches())
                && !PRIVATE.matcher(s).find();
    }
    // ASR often omits punctuation. Restrict implicit questions to recognizable
    // interrogative beginnings, not every occurrence of a word such as "como".
    static boolean question(String original,String clean) {
        if (original != null && original.contains("?")) return true;
        return clean.matches("^(?:onde|cadê|quando|como|qual|quais|quanto|quantos|quanta|quantas|por que|o que|quem)(?: .+)?$")
                || clean.matches("^(?:será que|você sabe|cê sabe|alguém sabe)(?: .+)?$");
    }
    static Purpose classify(String original, String clean) {
        var known = NativeDictionary.lookup(clean);
        // A fixed expression's meaning is stronger evidence than a keyword match.
        if (question(original,clean)) return Purpose.QUESTION;
        if (known != null && known.part() == NativeDictionary.Part.PHRASE) return known.purpose();
        // A negated or uncertain assertion must not become an invitation or a discovery.
        if (clean.matches("^(?:não|nunca) (?:achei|encontrei|vi|encontro|acho|vejo)(?: .*)?$")
                || clean.matches("^(?:talvez|acho que|não sei se|será)(?: .+)?$"))
            return Purpose.DESCRIPTION;
        if (clean.matches("^não (?:vem|venha|vá|vai|quero|preciso)(?: .*)?$"))
            return Purpose.REFUSAL;
        if (Set.of("oi","olá","opa").contains(clean)) return Purpose.GREETING;
        if (Set.of("sim","claro","com certeza").contains(clean)) return Purpose.AGREEMENT;
        if (Set.of("não","nem pensar","não quero","não obrigado").contains(clean)) return Purpose.REFUSAL;
        String padded = " " + clean + " ";
        if (padded.contains(" pera ") || padded.contains(" espera ") || padded.contains(" aguarda ")) return Purpose.WAIT;
        if (padded.contains(" cuidado ") || padded.contains(" atenção ")) return Purpose.WARNING;
        if (Set.of("vem aqui","vem cá","venha aqui","venha cá","chega aqui","chega cá").contains(clean)) return Purpose.CALL;
        if (padded.contains(" vem ") || padded.contains(" venha ") || padded.contains(" bora ")) return Purpose.INVITE;
        if (padded.contains(" olha ") || padded.contains(" achei ") || padded.contains(" encontrei ")) return Purpose.DISCOVERY;
        if (padded.contains(" que porra ") || padded.contains(" nossa ") || padded.contains(" caramba ")) return Purpose.SURPRISE;
        if (padded.startsWith(" ô ") || padded.startsWith(" ei ") || padded.startsWith(" opa ") || padded.startsWith(" alô ")) return Purpose.CALL;
        if (clean.startsWith("não sei ") || clean.startsWith("sei ")) return Purpose.DESCRIPTION;
        // Recognize whole everyday utterances without requiring a game-object noun.
        if (Set.of("bom dia","boa tarde","boa noite","e aí","fala aí","oi","olá").contains(clean)) return Purpose.GREETING;
        if (Set.of("até mais","até logo","falou","tchau").contains(clean)) return Purpose.FAREWELL;
        if (Set.of("beleza","faz sentido","pode ser","entendi","ah entendi","fechou","é verdade").contains(clean)) return Purpose.AGREEMENT;
        if (Set.of("nem pensar","não quero","deixa pra lá","não obrigado").contains(clean)) return Purpose.REFUSAL;
        if (Set.of("que estranho","que legal","que coisa","não entendi","sei lá","tanto faz",
                "isso é estranho","está diferente","tá diferente","que barulho").contains(clean)) return Purpose.DESCRIPTION;
        if (Set.of("aqui","ali","lá","perto","longe","dentro","fora","atrás","na frente").contains(clean)) return Purpose.DESCRIPTION;
        if (Set.of("casa","baú","porta","cama","madeira","pedra","ferro","água","caverna","vila","tocha",
                "celeiro","ponte","rio","árvore","ovelhas","picareta").contains(clean)) return Purpose.OBJECT;
        if (Set.of("volta","voltar","entra","entrar","sai","sair","anda","andar","pegar","guardar",
                "minerar","construir","dormir","seguir","buscar","fica aqui","volta aqui").contains(clean)) return Purpose.ACTION;
        return Purpose.OTHER;
    }
    /** A word inside a sentence is lexical evidence, not an utterance intent. */
    static Purpose lexicalPurpose(String word) {
        var base = NativeDictionary.lookup(word);
        if (base != null) return base.purpose();
        var p = classify(word,word);
        return Set.of(Purpose.OBJECT,Purpose.ACTION,Purpose.DESCRIPTION).contains(p) ? p : Purpose.OTHER;
    }
    static boolean safeInput(String transcript) {
        return transcript != null && transcript.length() <= 240 && !PRIVATE.matcher(transcript).find()
                && !transcript.matches("(?s).*[0-9@:/\\\\].*");
    }
    private static String cleanObservation(String transcript) {
        if (!safeInput(transcript)) return "";
        String clean = normalize(transcript).replaceAll("[^\\p{L} ]", " ").replaceAll("\\s+", " ").strip();
        if (clean.isBlank()) return "";
        String[] words = clean.split(" ");
        return words.length > 20 || Arrays.stream(words).anyMatch(w -> !WORD.matcher(w).matches()) ? "" : clean;
    }
    static boolean validObservation(String transcript) { return !cleanObservation(transcript).isEmpty(); }
    void observe(String transcript, Context context) {
        String clean = cleanObservation(transcript);
        if (clean.isEmpty()) return;
        String[] words = clean.split(" ");
        observations++;
        expire();
        Purpose purpose = classify(transcript, clean);
        Set<String> observed = new LinkedHashSet<>();
        // Short utterances and words are distinct observations; long transcripts never persist.
        if (words.length <= 5 && (words.length > 1 || !STOP.contains(clean))) observed.add(clean);
        // Preserve priority textual evidence first when a long utterance fills
        // the bounded observation budget. No audio alignment or extraction.
        for(int i=0;i<words.length;i++) {
            for(int n=Math.min(4,words.length-i);n>=1;n--) {
                String expression=String.join(" ",Arrays.copyOfRange(words,i,i+n));
                if(ImportantVocabulary.priority(expression))observed.add(expression);
            }
        }
        for (String word : words) if (word.length() >= 2 && !STOP.contains(word)) observed.add(word);
        // Preserve short local contexts as separate evidence, even inside a longer sentence.
        // The function of a full sentence must not be assigned to every shorter expression.
        for (int i=0;i+1<words.length && observed.size()<18;i++) {
            if (STOP.contains(words[i]) && STOP.contains(words[i+1])) continue;
            observed.add(words[i]+" "+words[i+1]);
        }
        observed.stream().filter(LanguageLexicon::eligible).limit(18).forEach(s -> {
            // Lexical and utterance roles are separate even for one-word utterances.
            var base = NativeDictionary.lookup(s);
            Purpose observedPurpose = !s.contains(" ") ? lexicalPurpose(s)
                    : s.equals(clean) ? purpose
                    : base != null && base.part() == NativeDictionary.Part.PHRASE ? base.purpose() : Purpose.OTHER;
            add(s,observedPurpose,context);
        });
        trimAfterObservation();
    }
    private void trimAfterObservation() {
        int overflow = entries.size() - LIMIT;
        if (overflow <= 0) return;
        // Rank only once, and keep the entries from this utterance together.
        var protectedWords=protectedVocabulary();
        entries.values().stream().filter(e -> lastObserved(e.expression()) != observations)
                .filter(e -> !protectedWords.contains(e.expression()))
                .sorted(Comparator.comparingDouble(this::retention)
                        .thenComparingLong(e -> lastObserved(e.expression()))
                        .thenComparing(Entry::expression))
                .limit(overflow).map(Entry::expression).toList().forEach(this::discard);
    }
    private void add(String word, Purpose purpose, Context context) {
        Entry old = entries.get(word);
        EnumMap<Purpose,Integer> purposes = new EnumMap<>(Purpose.class);
        EnumMap<Context,Integer> contexts = new EnumMap<>(Context.class);
        if (old != null) { purposes.putAll(old.purposes()); contexts.putAll(old.contexts()); }
        purposes.merge(purpose, 1, (a,b) -> Math.min(100000, a+b));
        contexts.merge(context, 1, (a,b) -> Math.min(100000, a+b));
        lastObserved.put(word,observations);
        entries.put(word, new Entry(word, old == null ? 1 : Math.min(100000, old.count()+1),
                Map.copyOf(purposes), Map.copyOf(contexts)));
    }
    int size() { return entries.size(); }
    List<Entry> entries() { return List.copyOf(entries.values()); }
    void restore(Entry entry) {
        if (entries.size() < LIMIT && eligible(entry.expression()) && entry.count() > 0 && entry.count() <= 100000) {
            entries.put(entry.expression(), entry);
            lastObserved.put(entry.expression(),observations);
        }
    }
    void clear() { entries.clear(); meanings.clear(); contextual.clear(); lastObserved.clear(); observations=0; studySequence = promptCursor = 0; }
    SemanticStudy.Hypothesis meaning(String expression) { return meanings.get(expression); }
    void restoreMeaning(String expression, SemanticStudy.Hypothesis value) {
        Entry entry = entries.get(expression);
        if (entry != null && value != null && SemanticStudy.validGloss(value.gloss())
                && value.observations() >= 1 && value.observations() <= entry.count()
                && value.agreements() >= 1 && value.agreements() <= 100
                && value.revisions() >= value.agreements() && value.revisions() <= 100000)
            meanings.put(expression,value);
    }
    private int newEvidence(Entry e) {
        var old=meanings.get(e.expression());
        return old==null ? e.count() : Math.max(0,e.count()-old.observations());
    }
    private boolean dueForReview(Entry e) {
        var old=meanings.get(e.expression());
        // Uncertain meanings receive earlier revision. Stable hypotheses still
        // get reviewed when additional observations accumulate.
        return old!=null && newEvidence(e)>=(old.meaningUsable()?4:2);
    }
    long pendingReviews() { return entries.values().stream().filter(this::dueForReview).count(); }
    private List<String> studyExamples(Entry target) {
        var matching=entries.values().stream().filter(x -> !x.expression().equals(target.expression())
                        && x.expression().contains(" ")
                        && (" "+x.expression()+" ").contains(" "+target.expression()+" "))
                .toList();
        // Use different contexts where possible, and use recent as well as frequent
        // examples. Only existing bounded short text is used.
        var picked=new LinkedHashSet<String>();
        var contexts=Arrays.stream(Context.values())
                .sorted(Comparator.comparingInt(c->target.contexts().getOrDefault(c,0)))
                .toList();
        for(var context:contexts) {
            if(target.contexts().getOrDefault(context,0)==0)continue;
            matching.stream().filter(x->x.contexts().getOrDefault(context,0)>0)
                    .filter(x->!picked.contains(x.expression()))
                    .max(Comparator.<Entry>comparingInt(x->x.contexts().getOrDefault(context,0))
                            .thenComparingLong(x->lastObserved(x.expression()))
                            .thenComparing(Entry::expression))
                    .ifPresent(x->picked.add(x.expression()));
            if(picked.size()>=3)break;
        }
        matching.stream().filter(x->!picked.contains(x.expression()))
                .sorted(Comparator.<Entry>comparingLong(x->lastObserved(x.expression())).reversed()
                        .thenComparing(Comparator.comparingInt(Entry::count).reversed())
                        .thenComparing(Entry::expression))
                .limit(Math.max(0,3-picked.size())).forEach(x->picked.add(x.expression()));
        return List.copyOf(picked);
    }
    Optional<SemanticStudy.Candidate> nextStudy() {
        var candidates = entries.values().stream().filter(e -> e.count() >= 1)
                .filter(e -> NativeDictionary.lookup(e.expression()) == null)
                .filter(e -> !meanings.containsKey(e.expression()) || dueForReview(e)).toList();
        boolean revise = studySequence % 3 == 2;
        boolean preferWord = studySequence % 2 == 1;
        var selected = candidates.stream().sorted(Comparator
                .<Entry>comparingInt(e -> (meanings.containsKey(e.expression()) == revise) ? 0 : 1)
                .thenComparingInt(e -> (!e.expression().contains(" ") == preferWord) ? 0 : 1)
                .thenComparing(Comparator.comparingInt((Entry e) -> Math.min(16,newEvidence(e))).reversed())
                .thenComparing(Comparator.comparingInt((Entry e) -> e.contexts().size()).reversed())
                .thenComparingInt(e -> e.expression().contains(" ") && e.bestPurpose() == Purpose.OTHER ? 1 : 0)
                .thenComparing(Entry::expression))
                .findFirst();
        return selected.map(e -> new SemanticStudy.Candidate(e, meanings.get(e.expression()),studyExamples(e)));
    }
    boolean applyStudy(SemanticStudy.Candidate candidate, SemanticStudy.Answer answer) {
        Entry current = entries.get(candidate.entry().expression());
        if (current == null || current.count() < candidate.entry().count()
                || !Objects.equals(meanings.get(current.expression()),candidate.previous())) return false;
        // Reprocessing the same observations cannot manufacture independent
        // agreement, even if a caller explicitly requests another study.
        if(candidate.previous()!=null && candidate.entry().count()<=candidate.previous().observations()) return false;
        var revised = SemanticStudy.revise(candidate,answer);
        restoreMeaning(current.expression(),revised);
        if (!Objects.equals(meanings.get(current.expression()),revised)) return false;
        studySequence++;
        return true;
    }
    int studied() { return meanings.size(); }
    long establishedMeanings() {
        return meanings.values().stream().filter(SemanticStudy.Hypothesis::meaningUsable).count();
    }
    long establishedPurposes() {
        return meanings.values().stream().filter(SemanticStudy.Hypothesis::usable).count();
    }
    long dictionaryKnown() { return entries.keySet().stream().filter(s -> NativeDictionary.lookup(s) != null).count(); }
    Set<String> familiarWords() { return entries.keySet().stream().filter(s -> !s.contains(" ") && NativeDictionary.lookup(s) != null).collect(java.util.stream.Collectors.toUnmodifiableSet()); }
    Purpose purposeFor(String transcript) {
        String clean = normalize(transcript).replaceAll("[^\\p{L} ]", " ").replaceAll("\\s+", " ").strip();
        var base = NativeDictionary.lookup(clean);
        if (question(transcript,clean)) return Purpose.QUESTION;
        if (base != null && base.part() == NativeDictionary.Part.PHRASE) return base.purpose();
        var m = meanings.get(clean);
        if (m != null && m.usable()) return m.purpose();
        var p = classify(transcript == null ? "" : transcript,clean);
        return p == Purpose.OTHER && base != null && !clean.contains(" ") ? base.purpose() : p;
    }
    private Purpose effectivePurpose(Entry e) {
        var base = NativeDictionary.lookup(e.expression());
        if (base != null && base.part() == NativeDictionary.Part.PHRASE) return base.purpose();
        var m = meanings.get(e.expression());
        return m != null && m.usable() ? m.purpose() : e.bestPurpose();
    }
    private boolean usable(Entry e) {
        var m = meanings.get(e.expression());
        // A disputed model interpretation must not silently override observed uncertainty.
        if (m != null) return m.usable();
        var base = NativeDictionary.lookup(e.expression());
        return e.expression().contains(" ") && e.count() >= 3
                && (base != null && base.part() == NativeDictionary.Part.PHRASE
                && base.purpose() != Purpose.OTHER || e.confidence() >= .65);
    }
    List<String> callingPhrases() {
        return entries.values().stream().filter(this::usable)
                .filter(e -> Set.of(Purpose.CALL,Purpose.INVITE,Purpose.GREETING).contains(effectivePurpose(e)))
                .filter(e -> eligible(e.expression()))
                .sorted(Comparator.comparingInt(Entry::count).reversed().thenComparing(Entry::expression))
                .map(Entry::expression).distinct().toList();
    }
    private boolean dictionaryPromptWord(Entry e) {
        var base = NativeDictionary.lookup(e.expression());
        return e.count() >= 2 && base != null && Set.of(NativeDictionary.Part.NOUN,NativeDictionary.Part.VERB,
                NativeDictionary.Part.ADJECTIVE,NativeDictionary.Part.ADVERB).contains(base.part())
                && base.purpose() != Purpose.OTHER;
    }
    private Purpose promptPurpose(Entry e) {
        var base = NativeDictionary.lookup(e.expression());
        return dictionaryPromptWord(e) ? base.purpose() : effectivePurpose(e);
    }
    String prompt(boolean alone, Context context) {
        // Repeated observations only. Do not include personal identifiers deliberately; lexical filters are imperfect.
        var ranked = entries.values().stream().filter(e -> usable(e) || dictionaryPromptWord(e))
                .filter(e -> !alone || Set.of(Purpose.SURPRISE,Purpose.DISCOVERY,Purpose.DESCRIPTION,
                        Purpose.OBJECT,Purpose.ACTION).contains(promptPurpose(e)))
                .sorted(Comparator.<Entry>comparingDouble(e ->
                        (double)e.contexts().getOrDefault(context,0)/Math.max(1,e.count())
                        + .15*Math.log1p(Math.min(12,e.count()))).reversed()).toList();
        if (ranked.isEmpty()) return "";
        // Rotate a short, contextual vocabulary deck and avoid filling it with one purpose.
        int offset = Math.floorMod(promptCursor++,ranked.size());
        var rotated = new ArrayList<Entry>(ranked.size());
        rotated.addAll(ranked.subList(offset,ranked.size())); rotated.addAll(ranked.subList(0,offset));
        var result = new StringJoiner("; ");
        var included = new HashSet<String>();
        var purposes = EnumSet.noneOf(Purpose.class);
        for (int pass=0;pass<2;pass++) {
            for (var e : rotated) {
                Purpose purpose = promptPurpose(e);
                if (included.contains(e.expression()) || pass==0 && purposes.contains(purpose)) continue;
                // Avoid near-identical phrases crowding out other learned words.
                if (included.stream().anyMatch(x -> (" "+x+" ").contains(" "+e.expression()+" ")
                        || (" "+e.expression()+" ").contains(" "+x+" "))) continue;
                var m = meanings.get(e.expression());
                var base = NativeDictionary.lookup(e.expression());
                String gloss = base != null ? base.meaning() : m != null && m.meaningUsable() ? m.gloss() : "";
                String item = e.expression() + " (" + purpose + (gloss.isEmpty() ? "" : ": " + gloss) + ")";
                if (result.length()+item.length()+2>400) continue;
                result.add(item); included.add(e.expression()); purposes.add(purpose);
                if (included.size()>=8) return result.toString();
            }
        }
        return result.toString();
    }
}
