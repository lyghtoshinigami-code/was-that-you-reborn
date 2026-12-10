package wasthatyou.voice;

import com.google.gson.JsonElement;
import java.util.*;
import java.util.regex.Pattern;

/** Short fictional NPC phrases, including everyday Portuguese, with bounded vocabulary. */
final class GameVoiceWords {
    private static final Set<String> GAME = Set.of(
            "celeiro","celeiros","ovelha","ovelhas","galinha","galinhas","vaca","vacas","porco","porcos",
            "cavalo","cavalos","lobo","lobos","aldeão","aldeões","vila","vilas","casa","casas","quarto","quartos",
            "baú","baús","cama","camas","porta","portas","fornalha","fornalhas","tocha","tochas","madeira","pedra","pedras",
            "carvão","ferro","ouro","diamante","diamantes","minério","minérios","caverna","cavernas","mina","minas",
            "árvore","árvores","floresta","campo","montanha","rio","água","lava","terra","areia","bloco","blocos",
            "ponte","plantação","trigo","cerca","cercas","zumbi","zumbis","esqueleto","esqueletos","aranha","aranhas",
            "creeper","creepers","enderman","picareta","machado","espada","ferramenta","ferramentas","inventário","minecraft");
    private static final Set<String> CONNECT = Set.of(
            "a","o","as","os","um","uma","uns","umas","de","da","do","das","dos","no","na","nos","nas",
            "em","ao","aos","e","é","tem","têm","há","está","tá","estão","tão","fica","ficam","aqui","ali","lá","perto","longe",
            "dentro","fora","atrás","frente","lado","outro","outra","outros","outras","vem","venha","olha","olhe","veja","bora",
            "achei","encontrei","vi","vamos","vou","vai","foi","ir","pode","posso","onde","cadê","como","por","que","qual",
            "quantas","quantos","muitas","muitos","poucas","poucos","mais","menos","não","sim","só","se","para","pra","com",
            "esse","essa","este","esta","isso","aquilo","meu","minha","seu","sua","eu","você","vc","nós","aí",
            "temos","precisa","preciso","fazer","guardar","buscar","pegar","colocar","construir","minerar","plantar","voltar","entrar",
            "sair","aberta","aberto","fechada","fechado","vazia","vazio","cheia","cheio","nova","novo","velha","velho","grande","pequena","pequeno",
            "ver","dormir","andar","seguir","espera","esperar","pergunta","quer","quero","queria","porquê","porque","ser","era","muito");
    private static final Set<String> EVERYDAY = Set.of(
            "ah","éh","ô","opa","oi","olá","nossa","caramba","ué","uai","ixi","eita","poxa","vixe",
            "ei","alô","atenção","aguarda","aguarde","entra","sai","anda","mano","rapaz",
            "bom","boa","bem","beleza","legal","bacana","massa","top","daora","maneiro","tranquilo","suave",
            "certo","certeza","errado","verdade","mentira","estranho","estranha","esquisito","esquisita","engraçado","engraçada",
            "interessante","curioso","curiosa","confuso","confusa","diferente","igual","normal","difícil","fácil",
            "chato","chata","cansado","cansada","quieto","quieta","barulho","silêncio","calma","calmo",
            "agora","antes","depois","cedo","tarde","noite","dia","amanhã","ontem","sempre","nunca","ainda",
            "talvez","realmente","mesmo","mesma","também","então","assim","logo","quase","apenas","demais","muita","muito","tudo","nada","algo",
            "ninguém","alguém","cada","vez","vezes","primeira","primeiro","último","última","próxima","próximo",
            "disso","disto","daquilo","nisso","nisto","alguma","algum","algumas","alguns","nenhum","nenhuma","coisa","coisas","jeito","modo","forma","tipo",
            "sentido","ideia","dúvida","resposta","palavra","palavras","frase","frases","som","voz","música","músicas","disco","discos",
            "gosto","gostei","gostava","gostar","prefiro","preferir","escolher","escolhi","escolha","favorito","favorita",
            "sei","entendo","sabe","sabia","saber","entendi","entende","entender","compreendi","compreender","aprendi","aprender","aprendo",
            "pensei","penso","pensar","acho","achava","achar","lembro","lembrar","esqueci","esquecer","percebi","perceber",
            "conheço","conhecer","reconheço","reconhecer","descobri","descobrir","imagino","imaginar","parece","parecia","parecer",
            "tentei","tentar","tentando","consigo","conseguir","consegui","funciona","funcionou","funcionar","deu","dar",
            "deixa","deixe","deixar","chega","chegar","acabou","acabar","começar","começou","continuar","continua",
            "pera","pronto","pronta","valeu","obrigado","obrigada","desculpa","desculpe","falou","tchau","adeus",
            "até","belo","bonito","bonita","melhor","pior","cuidado","rápido","devagar","sério","séria","é","faz","feito",
            "acontece","aconteceu","acontecer","mudou","mudar","mudança","volta","voltou","passou","passar","fica","ficou",
            "apareceu","aparecer","sumiu","sumir","sozinho","sozinha","juntos","junto","junta","olhando","ouvindo","ouvi",
            "ouvir","escutar","escutei","falar","falo","falando","disse","dizer","responder","perguntar","perguntei",
            "sentir","sinto","senti","agradável","desagradável","suficiente","bastante","pouco","menos",
            "diferença","motivo","razão","problema","resultado","começo","fim","parte","ponto","tempo","lugar",
            "estou","tiver","tinha","teve","tenho","tendo","ter","sou","somos","são","fosse","seria","estava","estive",
            "dá","dava","vai","vão","fui","fossem","poderia","podia","quis","querendo","precisava","precisar",
            "cá","bora","né","num","pra","tô","tava","tamos","cê","entendeu","tranquila","fechou","ligado","ligada",
            "tanto","fazendo","manda","mandar","meio","inteiro","inteira","novo","nova","velho","velha","seguinte");
    // Exactly the finite vocabulary shared with the private Parakeet montage diagnostic.
    private static final Set<String> NATIVE_TEST = Set.of("quero","preciso","tento","entender","compreender","conhecer","explorar","examinar","observar","ver","olhar","saber","pensar","ainda","não","entendo","compreendo","conheço","sei","entendi","agora","bem","melhor","este","esta","lugar","ambiente","região","espaço","subterrâneo","subterrânea");
    // Words needed only by the VoiceCopy confrontation lines. Fragment path only.
    private static final Set<String> CONFRONTATION = Set.of("real","voltei","devia","estar","fiz");
    static boolean nativeTestWord(String word) { return NATIVE_TEST.contains(word); }
    private static final Pattern SINGLE = Pattern.compile("\\p{L}{1,24}");
    record Span(String word,int start,int end) {}
    static String word(String raw) {
        String token = LanguageLexicon.normalize(raw).replaceAll("^[^\\p{L}]+|[^\\p{L}]+$","");
        return SINGLE.matcher(token).matches() && (GAME.contains(token) || CONNECT.contains(token) || EVERYDAY.contains(token) || NATIVE_TEST.contains(token)) ? token : "";
    }
    /** Open vocabulary for fragments only; word() stays restricted for every other system. */
    static String fragmentWord(String raw) {
        String token = LanguageLexicon.normalize(raw).replaceAll("^[^\\p{L}]+|[^\\p{L}]+$","");
        return SINGLE.matcher(token).matches() ? token : "";
    }
    /** Any sentence of single words, for the explicit free-sentence command. */
    static List<String> freeWords(String text) {
        if (!LanguageLexicon.safeInput(text) || !text.matches("[\\p{L} ,.!?]+")) return List.of();
        var tokens = Arrays.stream(LanguageLexicon.normalize(text).split("[ ,.!?]+"))
                .filter(t -> !t.isEmpty()).toList();
        return tokens.size()<2 || tokens.size()>12 || tokens.stream().anyMatch(t -> fragmentWord(t).isEmpty())
                ? List.of() : tokens;
    }
    static List<String> phrase(String text) {
        if (!LanguageLexicon.safeInput(text) || !text.matches("[\\p{L} ,.!?]+")) return List.of();
        String clean = LanguageLexicon.normalize(text).replaceAll("[,.!?]"," ").replaceAll("\\s+"," ").strip();
        if (clean.isEmpty()) return List.of();
        var tokens = Arrays.asList(clean.split(" "));
        if (tokens.size()<2 || tokens.size()>10 || tokens.stream().anyMatch(t -> fragmentWord(t).isEmpty())
                || tokens.stream().noneMatch(t -> GAME.contains(t) || EVERYDAY.contains(t) || NATIVE_TEST.contains(t) || CONFRONTATION.contains(t))) return List.of();
        return List.copyOf(tokens);
    }
    static List<Span> spans(JsonElement value,String transcript,int length) {
        if (!LanguageLexicon.safeInput(transcript) || value == null || !value.isJsonArray()
                || value.getAsJsonArray().size()>20 || length<3200 || length>96000) return List.of();
        var transcriptWords = List.of(LanguageLexicon.normalize(transcript)
                .replaceAll("[^\\p{L} ]", " ").strip().split("\\s+"));
        var result = new ArrayList<Span>();
        int lastEnd = 0;
        int nextToken = 0;
        for (var v : value.getAsJsonArray()) {
            try {
                var obj = v.getAsJsonObject();
                if (!obj.keySet().equals(Set.of("word", "start", "end"))) continue;
                if (!obj.get("start").getAsJsonPrimitive().isNumber() || !obj.get("end").getAsJsonPrimitive().isNumber()) continue;
                String token = fragmentWord(obj.get("word").getAsString());
                int start = obj.get("start").getAsBigDecimal().intValueExact();
                int end = obj.get("end").getAsBigDecimal().intValueExact();
                if (token.isEmpty() || start < lastEnd || start < 0 || end > length
                        || end - start < 1280 || end - start > 24000) continue;
                int offset = transcriptWords.subList(nextToken, transcriptWords.size()).indexOf(token);
                if (offset < 0) continue;
                result.add(new Span(token, start, end));
                nextToken += offset + 1;
                lastEnd = end;
            } catch (RuntimeException ignored) {}
        }
        return List.copyOf(result);
    }

    /** References only existing repertoire PCM, with bounded alternatives; no independent recordings. */
    static final class Index {
        private record Ref(short[] clip,Span span) {}
        private final Map<String,Deque<Ref>> words = new HashMap<>();
        // Session-only diagnostic history. Only successfully started tests enter this set.
        private final Set<String> playedTestLines = new HashSet<>();
        private final Set<String> playedNativeLines = new HashSet<>();
        private final IdentityHashMap<short[],Set<String>> sources = new IdentityHashMap<>();
        int add(short[] clip,List<Span> spans) {
            if (clip == null || spans == null || spans.size()>20) return 0;
            int added = 0;
            for (var span : spans) {
                String key = fragmentWord(span.word());
                if (key.isEmpty() || span.start()<0 || span.end()>clip.length
                        || span.end()-span.start()<1280 || span.end()-span.start()>24000) continue;
                var refs = words.computeIfAbsent(key,k -> new ArrayDeque<>());
                if(refs.stream().anyMatch(ref -> ref.clip()==clip && ref.span().equals(span))) continue;
                refs.addLast(new Ref(clip,span));
                sources.computeIfAbsent(clip,k -> new HashSet<>()).add(key);
                while (refs.size()>6) {
                    var old=refs.removeFirst();
                    if(refs.stream().noneMatch(ref->ref.clip()==old.clip())) {
                        var keys=sources.get(old.clip());
                        if(keys!=null) {
                            keys.remove(key);
                            if(keys.isEmpty())sources.remove(old.clip());
                        }
                    }
                }
                added++;
            }
            return added;
        }
        void remove(short[] clip) {
            var keys = sources.remove(clip);
            if (keys == null) return;
            for (String key : keys) {
                var refs = words.get(key);
                if (refs == null) continue;
                refs.removeIf(ref -> ref.clip()==clip);
                if (refs.isEmpty()) words.remove(key);
            }
        }
        void clear() { words.clear(); sources.clear(); playedTestLines.clear(); playedNativeLines.clear(); }
        int wordCount() { return words.size(); }
        boolean has(String word) { return words.containsKey(word); }
        List<String> missingWords(String line) {
            return phrase(line).stream().distinct().filter(w -> !words.containsKey(w)).toList();
        }

        // Fixed, harmless NPC test lines. No operator-supplied text or model inference.
        private static final List<String> TEST_LINES = List.of(
                "vem no celeiro de ovelhas", "olha a casa", "aqui tem ovelhas",
                "a casa está aqui", "olha o celeiro", "aqui tem galinhas",
                "aqui tem madeira", "aqui tem pedra", "aqui tem água",
                "olha a caverna", "tem ferro aqui", "tem carvão aqui",
                "o baú está aqui", "a porta está aberta", "a cama está aqui",
                "olha a vila", "aqui tem vacas", "aqui tem porcos",
                "que estranho", "não entendi", "sei lá", "tanto faz", "faz sentido",
                "agora faz sentido", "não gostei disso", "pera aí", "tá ligado",
                "que legal", "acho que sim", "acho que não", "agora entendi", "boa noite", "até mais",
                "não acho", "acho não", "não acho não", "não sei", "eu não sei", "sei não",
                "eu acho que sim", "eu acho que não", "não tenho certeza", "talvez sim", "talvez não",
                "não entendo", "não sei disso", "eu entendi", "entendi agora", "não faz sentido",
                "não gostei", "eu gostei", "gostei disso", "gosto disso", "isso é estranho", "isso é legal",
                "que coisa estranha", "que coisa", "ah entendi", "ah tá", "tá bom", "tá certo",
                "tudo bem", "tudo certo", "tudo igual", "é verdade", "é estranho", "é diferente",
                "deixa pra lá", "deixa isso", "espera aí", "vem aqui", "vem cá", "volta aqui",
                "olha isso", "olha aqui", "que foi", "como assim", "e agora", "e aí",
                "bom dia", "boa tarde", "até logo", "pode ser", "pode ir", "não quero",
                "só um pouco", "mais uma vez", "outra vez", "de novo", "agora não",
                "não agora", "agora sim", "tá tranquilo", "tá tudo bem", "tá diferente",
                "vai dar certo", "deu certo", "não deu certo", "não funciona", "funcionou agora",
                "tô aqui", "estou aqui", "fica aqui", "tá aqui", "tô ouvindo", "eu ouvi",
                "que barulho", "ouvi isso", "ouvi um som", "não ouvi", "muito estranho",
                "parece estranho", "parece certo", "parece que sim", "parece que não");
        // Additional fixed grammar for ordinary game objects only. The operator cannot
        // submit arbitrary text; these are short, labeled diagnostic lines.
        private static final List<String> TEST_OBJECTS = List.of("casa","celeiro","ovelhas","galinhas","madeira",
                "pedra","água","ferro","carvão","baú","porta","cama","vila","vacas","porcos","tocha",
                "diamante","trigo","areia","terra","caverna","árvore","rio","ponte");
        // Fixed neutral PT-BR samples for the labeled, owner-only montage diagnostic.
        private static final List<String> EXTENDED_TEST_LINES = List.of(
                "ah tá certo", "ah tá bom", "agora tá certo", "agora tá bom",
                "agora tudo faz sentido", "isso faz sentido", "isso não faz sentido", "isso parece estranho",
                "isso parece diferente", "isso parece normal", "isso parece interessante", "isso parece legal",
                "isso parece certo", "isso parece errado", "isso é bem estranho", "isso é muito estranho",
                "isso é bem diferente", "isso é bem legal", "isso é bem normal", "isso é interessante",
                "isso é engraçado", "isso é esquisito", "isso é muito diferente", "isso é muito legal",
                "isso é muito fácil", "isso é muito difícil", "isso é fácil", "isso é difícil",
                "tá bem estranho", "tá muito estranho", "tá bem diferente", "tá muito diferente",
                "tá bem legal", "tá bem tranquilo", "tá tudo certo", "tá tudo igual",
                "tudo parece normal", "tudo parece diferente", "tudo parece estranho", "parece muito estranho",
                "parece bem diferente", "parece bem normal", "parece muito fácil", "parece muito difícil",
                "que coisa diferente", "que coisa engraçada", "que coisa interessante", "que coisa esquisita",
                "que coisa legal", "que coisa normal", "que ideia interessante", "que ideia legal",
                "que som estranho", "que som diferente", "que som legal", "que barulho estranho",
                "que barulho diferente", "um som estranho", "um som diferente", "um som normal",
                "um som agradável", "um som desagradável", "um barulho estranho", "um barulho diferente",
                "um barulho normal", "uma coisa diferente", "uma coisa estranha", "uma coisa normal",
                "uma coisa legal", "uma coisa interessante", "uma ideia diferente", "uma ideia interessante",
                "uma ideia legal", "um lugar diferente", "um lugar tranquilo", "um lugar estranho",
                "um lugar normal", "um lugar legal", "um lugar bonito", "um lugar grande",
                "um lugar pequeno", "uma palavra estranha", "uma palavra diferente", "uma frase diferente",
                "uma frase estranha", "uma frase normal", "uma frase legal", "uma frase interessante",
                "boa ideia", "bom começo", "boa escolha", "boa resposta",
                "uma boa ideia", "uma boa escolha", "um bom começo", "um bom resultado",
                "um pouco estranho", "um pouco diferente", "um pouco difícil", "um pouco mais",
                "um pouco menos", "bem diferente", "bem estranho", "bem interessante",
                "bem legal", "bem tranquilo", "bem normal", "muito diferente",
                "muito interessante", "muito legal", "muito tranquilo", "muito fácil",
                "muito difícil", "mais uma coisa", "mais uma palavra", "mais uma frase",
                "mais um som", "mais um barulho", "uma coisa de cada vez", "mais uma vez agora",
                "outra coisa", "outro lugar", "outra palavra", "outra frase",
                "outro som", "outra ideia", "outro modo", "outro jeito",
                "de outro jeito", "de outra forma", "de outro modo", "mais uma ideia",
                "uma palavra de cada vez", "uma frase de cada vez", "começo de novo", "depois de um tempo",
                "agora de novo", "agora parece diferente", "agora parece normal", "agora parece certo",
                "agora parece estranho", "agora tudo parece normal", "agora tudo parece diferente", "tudo parece bem",
                "tudo parece certo", "tudo parece igual", "o som é estranho", "o som é diferente",
                "o som parece diferente", "o barulho é estranho", "o barulho é diferente", "o lugar é estranho",
                "o lugar é diferente", "o lugar é bonito", "a ideia é interessante", "a ideia é diferente",
                "a ideia é legal", "a palavra é diferente", "a frase é diferente", "a frase é estranha",
                "um celeiro grande", "o celeiro é grande", "um celeiro pequeno", "o celeiro é pequeno",
                "um celeiro novo", "o celeiro é novo", "um celeiro velho", "o celeiro é velho",
                "um celeiro bonito", "o celeiro é bonito", "um celeiro diferente", "o celeiro é diferente",
                "um baú grande", "o baú é grande", "um baú pequeno", "o baú é pequeno",
                "um baú novo", "o baú é novo", "um baú velho", "o baú é velho",
                "um baú bonito", "o baú é bonito", "um baú diferente", "o baú é diferente",
                "um quarto grande", "o quarto é grande", "um quarto pequeno", "o quarto é pequeno",
                "um quarto novo", "o quarto é novo", "um quarto velho", "o quarto é velho",
                "um quarto bonito", "o quarto é bonito", "um quarto diferente", "o quarto é diferente",
                "um bloco grande", "o bloco é grande", "um bloco pequeno", "o bloco é pequeno",
                "um bloco de terra", "um bloco de areia", "um bloco de pedra", "um bloco de madeira",
                "um bloco bonito", "o bloco é bonito", "um bloco diferente", "o bloco é diferente",
                "um campo grande", "o campo é grande", "um campo pequeno", "o campo é pequeno",
                "o campo fica perto", "o campo fica longe", "um campo tranquilo", "o campo é tranquilo",
                "um campo bonito", "o campo é bonito", "um campo diferente", "o campo é diferente",
                "um rio grande", "o rio é grande", "um rio pequeno", "o rio é pequeno",
                "o rio fica perto", "o rio fica longe", "a água está aqui", "a água está ali",
                "um rio bonito", "o rio é bonito", "um rio diferente", "o rio é diferente",
                "uma casa grande", "a casa é grande", "uma casa pequena", "a casa é pequena",
                "uma casa nova", "a casa é nova", "uma casa velha", "a casa é velha",
                "uma casa bonita", "a casa é bonita", "uma casa diferente", "a casa é diferente",
                "uma cama grande", "a cama é grande", "uma cama pequena", "a cama é pequena",
                "uma cama nova", "a cama é nova", "uma cama velha", "a cama é velha",
                "uma cama bonita", "a cama é bonita", "uma cama diferente", "a cama é diferente",
                "uma porta grande", "a porta é grande", "uma porta pequena", "a porta é pequena",
                "uma porta nova", "a porta é nova", "uma porta velha", "a porta é velha",
                "uma porta bonita", "a porta é bonita", "uma porta diferente", "a porta é diferente",
                "uma fornalha grande", "a fornalha é grande", "uma fornalha pequena", "a fornalha é pequena",
                "uma fornalha nova", "a fornalha é nova", "uma fornalha velha", "a fornalha é velha",
                "a fornalha está aqui", "a fornalha está ali", "uma fornalha diferente", "a fornalha é diferente",
                "uma tocha aqui", "a tocha está aqui", "uma tocha ali", "a tocha está ali",
                "uma tocha nova", "a tocha é nova", "mais uma tocha", "aqui tem uma tocha",
                "uma tocha de cada lado", "a tocha fica dentro", "uma tocha diferente", "a tocha é diferente",
                "uma vila grande", "a vila é grande", "uma vila pequena", "a vila é pequena",
                "uma vila nova", "a vila é nova", "uma vila velha", "a vila é velha",
                "uma vila bonita", "a vila é bonita", "uma vila diferente", "a vila é diferente",
                "uma caverna grande", "a caverna é grande", "uma caverna pequena", "a caverna é pequena",
                "uma caverna lá", "a caverna fica longe", "uma caverna ali", "a caverna fica perto",
                "uma caverna bonita", "a caverna é bonita", "uma caverna diferente", "a caverna é diferente",
                "uma mina grande", "a mina é grande", "uma mina pequena", "a mina é pequena",
                "uma mina nova", "a mina é nova", "uma mina velha", "a mina é velha",
                "uma mina bonita", "a mina é bonita", "uma mina diferente", "a mina é diferente",
                "uma árvore grande", "a árvore é grande", "uma árvore pequena", "a árvore é pequena",
                "uma árvore nova", "a árvore é nova", "uma árvore velha", "a árvore é velha",
                "uma árvore bonita", "a árvore é bonita", "uma árvore diferente", "a árvore é diferente",
                "uma floresta grande", "a floresta é grande", "uma floresta pequena", "a floresta é pequena",
                "uma floresta tranquila", "a floresta parece tranquila", "uma floresta ali", "a floresta fica longe",
                "uma floresta bonita", "a floresta é bonita", "uma floresta diferente", "a floresta é diferente",
                "uma montanha grande", "a montanha é grande", "uma montanha pequena", "a montanha é pequena",
                "uma montanha ali", "a montanha fica perto", "uma montanha aqui perto", "a montanha fica longe",
                "uma montanha bonita", "a montanha é bonita", "uma montanha diferente", "a montanha é diferente",
                "uma ponte grande", "a ponte é grande", "uma ponte pequena", "a ponte é pequena",
                "uma ponte nova", "a ponte é nova", "uma ponte velha", "a ponte é velha",
                "uma ponte bonita", "a ponte é bonita", "uma ponte diferente", "a ponte é diferente",
                "uma cerca grande", "a cerca é grande", "uma cerca pequena", "a cerca é pequena",
                "uma cerca nova", "a cerca é nova", "uma cerca velha", "a cerca é velha",
                "uma cerca bonita", "a cerca é bonita", "uma cerca diferente", "a cerca é diferente",
                "uma plantação grande", "a plantação é grande", "uma plantação pequena", "a plantação é pequena",
                "uma plantação nova", "a plantação é nova", "uma plantação de trigo", "a plantação fica perto",
                "uma plantação bonita", "a plantação é bonita", "uma plantação diferente", "a plantação é diferente",
                "uma ferramenta grande", "a ferramenta é grande", "uma ferramenta pequena", "a ferramenta é pequena",
                "uma ferramenta nova", "a ferramenta é nova", "uma ferramenta velha", "a ferramenta é velha",
                "uma ferramenta de ferro", "uma ferramenta de pedra", "uma ferramenta diferente", "a ferramenta é diferente",
                "uma picareta grande", "a picareta é grande", "uma picareta pequena", "a picareta é pequena",
                "uma picareta nova", "a picareta é nova", "uma picareta velha", "a picareta é velha",
                "uma picareta de ferro", "uma picareta de pedra", "uma picareta diferente", "a picareta é diferente",
                "mais ferro", "menos ferro", "um pouco de ferro", "muito ferro",
                "pouco ferro", "mais carvão", "menos carvão", "um pouco de carvão",
                "muito carvão", "pouco carvão", "mais ouro", "menos ouro",
                "um pouco de ouro", "muito ouro", "pouco ouro", "mais trigo",
                "menos trigo", "um pouco de trigo", "muito trigo", "pouco trigo",
                "mais madeira", "menos madeira", "um pouco de madeira", "muita madeira",
                "mais pedra", "menos pedra", "um pouco de pedra", "muita pedra",
                "mais água", "menos água", "um pouco de água", "muita água",
                "mais areia", "menos areia", "um pouco de areia", "muita areia",
                "mais terra", "menos terra", "um pouco de terra", "muita terra",
                "mais lava", "menos lava", "um pouco de lava", "muita lava"
        );
        private static final List<String> TEST_CANDIDATES = testLines();
        static List<String> diagnosticCatalog() { return TEST_CANDIDATES; }
        private static List<String> testLines() {
            var lines = new LinkedHashSet<>(TEST_LINES);
            for (String object : TEST_OBJECTS) {
                lines.add("aqui tem "+object);
                lines.add("tem "+object+" aqui");
                lines.add("olha "+object+" aqui");
            }
            lines.addAll(EXTENDED_TEST_LINES);
            return lines.stream().filter(s -> !GameVoiceWords.phrase(s).isEmpty()).toList();
        }
        // Only native, finite, benign monologue frames. No arbitrary text, LLM output,
        // external voice, or multiplayer delivery enters this diagnostic path.
        private static List<String> nativeLines(NativeGrammar.Intent intent, boolean underground) {
            return NativeGrammar.candidates(intent,underground).stream()
                    .map(s -> LanguageLexicon.normalize(s).replace(".",""))
                    .filter(s -> !GameVoiceWords.phrase(s).isEmpty()).distinct().toList();
        }
        TestLine nativeLine(NativeGrammar.Intent intent, boolean underground,
                            int variation, Set<String> previouslyRecorded) {
            return nativeLine(intent,underground,variation,previouslyRecorded,true);
        }
        private TestLine nativeLine(NativeGrammar.Intent intent, boolean underground,
                            int variation, Set<String> previouslyRecorded,boolean freshOnly) {
            var candidates = nativeLines(intent,underground);
            for (int i=0; i<candidates.size(); i++) {
                String line = candidates.get(Math.floorMod(variation+i,candidates.size()));
                if ((freshOnly && playedNativeLines.contains(line)) || previouslyRecorded.contains(line)) continue;
                if (!GameVoiceWords.phrase(line).stream().allMatch(words::containsKey)) continue;
                var composed = composeDiagnostic(line,variation+i);
                if (composed != null) return new TestLine(line,composed.pcm(),composed.sources());
            }
            return null;
        }
        void markNativePlayed(TestLine line) { playedNativeLines.add(line.phrase()); }
        int nativeCoverage(NativeGrammar.Intent intent, boolean underground) {
            return (int)nativeLines(intent,underground).stream()
                    .filter(s -> GameVoiceWords.phrase(s).stream().allMatch(words::containsKey)).count();
        }
        List<String> missingForNative(NativeGrammar.Intent intent, boolean underground) {
            return nativeLines(intent,underground).stream()
                    .filter(s -> !playedNativeLines.contains(s))
                    .map(GameVoiceWords::phrase)
                    .map(tokens -> tokens.stream().distinct().filter(w -> !words.containsKey(w)).toList())
                    .filter(missing -> !missing.isEmpty())
                    .min(Comparator.comparingInt(List::size)).orElse(List.of());
        }

        record Composition(short[] pcm,List<short[]> sources) {}
        record TestLine(String phrase,short[] pcm,List<short[]> sources) {}
        // Reuse a subset of existing labeled diagnostic lines, without expanding
        // the capture vocabulary or enabling arbitrary phrases.
        private static final List<String> ATTENTION_TEST = List.of(
                "vem aqui","vem cá","pera aí","espera aí","olha aqui","olha isso");
        private static final List<String> EVERYDAY_TEST = List.of(
                "e aí","bom dia","boa tarde","boa noite","tudo bem","tá bom",
                "tá certo","ah entendi","não entendi","sei lá","que estranho",
                "faz sentido","tanto faz","agora entendi","não sei","talvez sim",
                "talvez não","que legal","até mais","deixa pra lá");
        TestLine everydayLine(int variation,Set<String> previouslyRecorded) {
            // Calls get first chance; fall back to ordinary reactions/greetings.
            return everydayLine(variation,previouslyRecorded,true);
        }
        private TestLine everydayLine(int variation,Set<String> previouslyRecorded,boolean freshOnly) {
            var call=findTestLine(ATTENTION_TEST,variation,previouslyRecorded,freshOnly);
            return call!=null ? call : findTestLine(EVERYDAY_TEST,variation,previouslyRecorded,freshOnly);
        }

        record AvailableLine(TestLine line,boolean nativeGrammar,boolean reused) {}
        AvailableLine availableDiagnostic(NativeGrammar.Intent intent,boolean underground,
                                          int variation,Set<String> previouslyRecorded) {
            // Prefer new complete fixed diagnostics, then allow repetition rather
            // than demanding that the owner supply specific missing words.
            for(boolean fresh : new boolean[]{true,false}) {
                var ordinary=everydayLine(variation,previouslyRecorded,fresh);
                if(ordinary!=null) return new AvailableLine(ordinary,false,!fresh);
                var nativeLine=nativeLine(intent,underground,variation,previouslyRecorded,fresh);
                if(nativeLine!=null) return new AvailableLine(nativeLine,true,!fresh);
                var other=findTestLine(variation,previouslyRecorded,fresh);
                if(other!=null) return new AvailableLine(other,false,!fresh);
            }
            return null;
        }
        TestLine testLine(int variation,Set<String> previouslyRecorded) {
            return findTestLine(variation,previouslyRecorded,true);
        }
        void markTestPlayed(String line) {
            if (TEST_CANDIDATES.contains(line)) playedTestLines.add(line);
        }
        boolean testExhausted(int variation,Set<String> previouslyRecorded) {
            return !playedTestLines.isEmpty() && findTestLine(variation,previouslyRecorded,false)!=null;
        }
        private TestLine findTestLine(int variation,Set<String> previouslyRecorded,boolean freshOnly) {
            return findTestLine(TEST_CANDIDATES,variation,previouslyRecorded,freshOnly);
        }
        private TestLine findTestLine(List<String> candidates,int variation,Set<String> previouslyRecorded,boolean freshOnly) {
            for (int i=0;i<candidates.size();i++) {
                String line=candidates.get(Math.floorMod(variation+i,candidates.size()));
                if (previouslyRecorded.contains(line) || freshOnly && playedTestLines.contains(line)) continue;
                var result=composeDiagnostic(line,variation+i);
                if (result!=null) return new TestLine(line,result.pcm(),result.sources());
            }
            return null;
        }

        /** Report only fixed diagnostic words needed by the nearest supported test. */
        List<String> missingForTest() {
            return TEST_CANDIDATES.stream()
                    .map(GameVoiceWords::phrase).filter(tokens -> !tokens.isEmpty())
                    .map(tokens -> tokens.stream().distinct().filter(w -> !words.containsKey(w)).toList())
                    .filter(missing -> !missing.isEmpty())
                    .min(Comparator.comparingInt(List::size)).orElse(List.of());
        }
        boolean hasCompleteTestVocabulary() {
            return TEST_CANDIDATES.stream().map(GameVoiceWords::phrase).filter(tokens -> !tokens.isEmpty())
                    .anyMatch(tokens -> tokens.stream().allMatch(words::containsKey));
        }

        private static final int MAX_COMPOSITION_SAMPLES = 96000;
        private static final int GAP_SAMPLES = 640;

        // This is a short, audibly artificial in-game effect. All words must be present,
        // and at least two independently accepted source clips must contribute.
        short[] compose(String line,int variation) {
            var result=composeDetailed(line,variation);
            return result==null?null:result.pcm();
        }
        Composition composeDetailed(String line,int variation) {
            return composeDetailed(line,variation,false);
        }
        private Composition composeDiagnostic(String line,int variation) {
            return composeDetailed(line,variation,true);
        }
        private Composition composeDetailed(String line,int variation,boolean diagnostic) {
            return composeTokens(phrase(line),variation,diagnostic);
        }
        Composition composeFree(String line,int variation) {
            return composeTokens(freeWords(line),variation,true);
        }
        private Composition composeTokens(List<String> tokens,int variation,boolean diagnostic) {
            if (tokens.isEmpty()) return null;
            var options = new ArrayList<List<Ref>>();
            List<Ref> selection = new ArrayList<>();
            Set<short[]> used = Collections.newSetFromMap(new IdentityHashMap<>());
            for (String word : tokens) {
                var refs = words.get(word);
                if (refs == null || refs.isEmpty()) return null;
                options.add(List.copyOf(refs));
                var distinct = refs.stream().filter(ref -> !used.contains(ref.clip())).toList();
                var candidates = distinct.isEmpty() ? options.getLast() : distinct;
                var selected = candidates.get(Math.floorMod(variation++, candidates.size()));
                selection.add(selected);
                used.add(selected.clip());
            }
            int total = compositionLength(selection);
            if (total > MAX_COMPOSITION_SAMPLES || used.size() < 2) {
                selection = shortestValidSelection(options);
                if (selection.isEmpty()) return null;
                total = compositionLength(selection);
            }
            short[] result=new short[total];
            int offset=0;
            for (var ref:selection) {
                int length=ref.span().end()-ref.span().start();
                // Audible discontinuities and fading make this a creature effect, not a clean voice impersonation.
                int fade=Math.min(160,length/2);
                for (int i=0;i<length;i++) {
                    double edge=Math.min(1.0,Math.min(i,length-1-i)/(double)fade);
                    // Explicit private diagnostics use a fixed gain, not the
                    // continuous tremolo. Audible identification is added by
                    // CompositionEffect; existing gaps and source bounds remain.
                    double gain=diagnostic ? .62 : .62+.16*Math.sin(i*2*Math.PI*32/16000.0);
                    result[offset+i]=(short)(ref.clip()[ref.span().start()+i]*edge*gain);
                }
                offset += length + GAP_SAMPLES;
            }
            var sources=selection.stream().map(Ref::clip).distinct().toList();
            return new Composition(result,sources);
        }

        private static int duration(Ref ref) { return ref.span().end() - ref.span().start(); }

        private static int compositionLength(List<Ref> selection) {
            int length=0;
            for(var ref:selection)length+=duration(ref)+GAP_SAMPLES;
            return length;
        }

        private static List<Ref> shortestValidSelection(List<List<Ref>> options) {
            var selection = new ArrayList<Ref>();
            for (var refs : options) {
                selection.add(refs.stream().min(Comparator.comparingInt(Index::duration)).orElseThrow());
            }
            int total = compositionLength(selection);
            if (total > MAX_COMPOSITION_SAMPLES) return List.of();
            short[] singleSource = selection.getFirst().clip();
            if (selection.stream().anyMatch(ref -> ref.clip() != singleSource)) return selection;
            for (int i = 0; i < selection.size(); i++) {
                var original = selection.get(i);
                for (var alternate : options.get(i)) {
                    if (alternate.clip() != singleSource
                            && total - duration(original) + duration(alternate) <= MAX_COMPOSITION_SAMPLES) {
                        selection.set(i, alternate);
                        return selection;
                    }
                }
            }
            return List.of();
        }
    }
}
