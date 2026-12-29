package wasthatyou.voice;

import java.text.Normalizer;
import java.util.*;
import java.util.function.IntUnaryOperator;

/** Pure cadence, consent-independent selection and game-only language policy. */
public final class UnfinishedEchoRules {
    private UnfinishedEchoRules(){}
    public enum Kind { FALSE_VOICE, MEMORY_ECHO, IMPERFECT_MIMICRY, CONTEXTUAL_SPEECH, INTERRUPTED_SPEECH }
    enum Context { CAVE, MINING, NEAR_BED, NIGHT, SURFACE }
    public static final int SECOND=20, MINUTE=1200;
    static final int MEMORY_AGE=5*MINUTE;
    static final int SESSION_LIMIT=20*SECOND;
    public static int initialDelay(IntUnaryOperator rng){return 6*MINUTE+rng.applyAsInt(12*MINUTE+1);}
    public static int afterAttempt(IntUnaryOperator rng){return 35*MINUTE+rng.applyAsInt(85*MINUTE+1);}
    static Kind choose(boolean original,boolean echo,Kind previous,IntUnaryOperator rng){
        var pool=new ArrayList<Kind>();
        if(original){
            add(pool,Kind.FALSE_VOICE,34,previous);
            add(pool,Kind.CONTEXTUAL_SPEECH,24,previous);
            add(pool,Kind.INTERRUPTED_SPEECH,12,previous);
        }
        if(echo){
            add(pool,Kind.MEMORY_ECHO,20,previous);
            add(pool,Kind.IMPERFECT_MIMICRY,10,previous);
            if(!original)add(pool,Kind.INTERRUPTED_SPEECH,8,previous);
        }
        return pool.isEmpty()?null:pool.get(rng.applyAsInt(pool.size()));
    }
    private static void add(List<Kind> pool,Kind kind,int weight,Kind previous){
        if(kind!=previous)for(int i=0;i<weight;i++)pool.add(kind);
    }
    static String normalize(String phrase){
        return Normalizer.normalize(phrase==null?"":phrase,Normalizer.Form.NFC).toLowerCase(Locale.ROOT)
                .replaceAll("[^\\p{L} ]"," ").replaceAll("\\s+"," ").strip();
    }
    // Only complete recognized short gameplay utterances are eligible for automatic self-echo.
    // Never join samples into an unspoken sentence; names/unknown/personal text are rejected.
    private static final Set<String> GAME_ECHO=Set.of(
        "oi","olá","alô","tem alguém aí","cadê você","onde você está","espera","pera aí",
        "achei ferro","achei carvão","achei cobre","achei uma caverna","é uma caverna",
        "vamos minerar","vamos explorar","vou minerar","vou explorar","vou voltar","voltei",
        "aqui tem ferro","aqui tem carvão","aqui tem cobre","olha isso","que estranho",
        "o que foi isso","que barulho foi esse","preciso de uma tocha","uma tocha",
        "uma porta","uma bancada","a fornalha","já é noite","está escuro","tá escuro",
        "bom dia","boa noite","não sei","deixa eu ver","uma casa","minha casa",
        "pedra","madeira","ferro","carvão","cobre","caverna","tocha","porta","bancada","fornalha"
    );
    static boolean allowedRecording(String recognized){
        return recognized!=null&&recognized.length()<=80&&recognized.matches("[\\p{L}\\s,.!?…'\\-]+")&&GAME_ECHO.contains(normalize(recognized));
    }
    static boolean oldEnough(long now,long captured,boolean manual){return captured>=0&&now>=captured&&(manual||now-captured>=MEMORY_AGE);}
    static List<String> candidates(Context context,Kind kind){
        if(kind==Kind.FALSE_VOICE)return List.of("Ainda não sei.","Ah, entendi.","Não era isso.","Que estranho.","Só mais um pouco.","Pera aí.","Não entendo.","Deixa eu ver.");
        return switch(context){
            case CAVE -> List.of("Aqui é diferente.","A pedra parece igual.","Está escuro aqui.","Quero explorar.","Que lugar estranho.","Ainda não entendo.");
            case MINING -> List.of("Uma picareta.","Pedra, ferro, carvão.","Preciso entender a pedra.","Quero aprender a minerar.","É só pedra.","Uma ferramenta.");
            case NEAR_BED -> List.of("Uma cama.","Este lugar é familiar.","Quero entender este lugar.","Parece tranquilo.","Ainda não entendo.","É um lugar diferente.");
            case NIGHT -> List.of("Já é noite.","Está escuro.","Quero ver melhor.","Tudo ficou quieto.","É diferente no escuro.","Ainda não sei.");
            case SURFACE -> List.of("Quero explorar.","Uma árvore.","O lugar parece tranquilo.","Preciso observar.","Quero conhecer este lugar.","Ainda não entendo.");
        };
    }
    static List<String> prefer(List<String> candidates,Set<String> familiar,String recent){
        String history=recent==null?"":recent;
        var remaining=candidates.stream().filter(line->Arrays.stream(history.split("\\|")).noneMatch(old->normalize(old).equals(normalize(line)))).toList();
        if(remaining.isEmpty())return List.of();
        var preferred=remaining.stream().filter(s->Arrays.stream(normalize(s).split(" ")).anyMatch(familiar::contains)).toList();
        return preferred.isEmpty()?remaining:preferred;
    }
    static String validateChoice(String proposed,List<String> choices){
        if(proposed==null)return null;
        for(String c:choices)if(normalize(c).equals(normalize(proposed)))return c;
        return null;
    }
}
