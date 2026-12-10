package wasthatyou.voice;

import java.util.*;

/** Original, curated PT-BR seed lexicon. Immutable; no inference or I/O per lookup. */
final class NativeDictionary {
    enum Part { NOUN, VERB, ADJECTIVE, ADVERB, PRONOUN, ARTICLE, PREPOSITION, CONJUNCTION, INTERJECTION, PHRASE }
    enum Gender { M, F, NONE }
    record Word(String lemma, Part part, Gender gender, String meaning, LanguageLexicon.Purpose purpose, String firstPerson) {}
    private static final Map<String,Word> WORDS = build();

    static Word lookup(String text) { return WORDS.get(LanguageLexicon.normalize(text)); }
    static int size() { return WORDS.size(); }
    static int lemmas() { return (int) WORDS.values().stream().map(Word::lemma).distinct().count(); }

    private static Map<String,Word> build() {
        var map = new LinkedHashMap<String,Word>();
        // lemma | POS | gender | purpose | original definition | first-person present | recognized forms
        String rows = """
                lugar|NOUN|M|OBJECT|local ou espaço determinado||lugares
                ambiente|NOUN|M|OBJECT|espaço e condições ao redor||ambientes
                região|NOUN|F|OBJECT|parte de um território||regiões
                mundo|NOUN|M|OBJECT|conjunto do espaço vivido||mundos
                espaço|NOUN|M|OBJECT|extensão onde algo pode estar||espaços
                local|NOUN|M|OBJECT|ponto ou área determinada||locais
                caverna|NOUN|F|OBJECT|cavidade natural subterrânea||cavernas
                gruta|NOUN|F|OBJECT|abertura natural em rocha||grutas
                túnel|NOUN|M|OBJECT|passagem subterrânea ou coberta||túneis
                passagem|NOUN|F|OBJECT|trajeto que permite atravessar||passagens
                caminho|NOUN|M|OBJECT|trajeto entre lugares||caminhos
                trilha|NOUN|F|OBJECT|caminho estreito||trilhas
                entrada|NOUN|F|OBJECT|acesso a um local||entradas
                saída|NOUN|F|OBJECT|acesso para deixar um local||saídas
                casa|NOUN|F|OBJECT|local destinado a moradia||casas
                quarto|NOUN|M|OBJECT|cômodo de uma construção||quartos
                sala|NOUN|F|OBJECT|cômodo de uso comum||salas
                porta|NOUN|F|OBJECT|estrutura que abre ou fecha passagem||portas
                janela|NOUN|F|OBJECT|abertura para luz ou visão||janelas
                teto|NOUN|M|OBJECT|parte superior de um espaço||tetos
                chão|NOUN|M|OBJECT|superfície inferior de um espaço||chãos
                parede|NOUN|F|OBJECT|estrutura que delimita um espaço||paredes
                bloco|NOUN|M|OBJECT|unidade sólida do mundo||blocos
                pedra|NOUN|F|OBJECT|material rochoso||pedras
                terra|NOUN|F|OBJECT|solo ou material do terreno||terras
                areia|NOUN|F|OBJECT|material de pequenos grãos||areias
                madeira|NOUN|F|OBJECT|material obtido de árvores||madeiras
                ferro|NOUN|M|OBJECT|mineral ou metal usado em ferramentas||ferros
                ouro|NOUN|M|OBJECT|metal de cor amarela||ouros
                carvão|NOUN|M|OBJECT|material escuro usado como combustível||carvões
                diamante|NOUN|M|OBJECT|mineral cristalino||diamantes
                água|NOUN|F|OBJECT|líquido comum no ambiente||águas
                lava|NOUN|F|OBJECT|material rochoso fundido||lavas
                rio|NOUN|M|OBJECT|curso de água||rios
                lago|NOUN|M|OBJECT|acúmulo de água no terreno||lagos
                árvore|NOUN|F|OBJECT|planta de tronco e copa||árvores
                floresta|NOUN|F|OBJECT|região com muitas árvores||florestas
                folha|NOUN|F|OBJECT|parte geralmente plana de uma planta||folhas
                flor|NOUN|F|OBJECT|estrutura reprodutiva de uma planta||flores
                grama|NOUN|F|OBJECT|vegetação rasteira||gramas
                vila|NOUN|F|OBJECT|pequeno conjunto de moradias||vilas
                celeiro|NOUN|M|OBJECT|construção para guardar produtos rurais||celeiros
                ponte|NOUN|F|OBJECT|estrutura para atravessar um obstáculo||pontes
                montanha|NOUN|F|OBJECT|grande elevação do terreno||montanhas
                vale|NOUN|M|OBJECT|região baixa entre elevações||vales
                ilha|NOUN|F|OBJECT|terra cercada de água||ilhas
                praia|NOUN|F|OBJECT|faixa de terreno junto à água||praias
                baú|NOUN|M|OBJECT|recipiente para guardar objetos||baús
                cama|NOUN|F|OBJECT|móvel usado para descanso||camas
                tocha|NOUN|F|OBJECT|objeto que produz iluminação||tochas
                picareta|NOUN|F|OBJECT|ferramenta para quebrar material duro||picaretas
                pá|NOUN|F|OBJECT|ferramenta para remover material solto||pás
                machado|NOUN|M|OBJECT|ferramenta para cortar madeira||machados
                bancada|NOUN|F|OBJECT|superfície de trabalho||bancadas
                forno|NOUN|M|OBJECT|estrutura usada para aquecer materiais||fornos
                item|NOUN|M|OBJECT|objeto individual de inventário||itens
                inventário|NOUN|M|OBJECT|conjunto de objetos carregados||inventários
                ferramenta|NOUN|F|OBJECT|objeto usado para executar trabalho||ferramentas
                ovelha|NOUN|F|OBJECT|animal que produz lã||ovelhas
                vaca|NOUN|F|OBJECT|animal bovino adulto||vacas
                porco|NOUN|M|OBJECT|animal suíno||porcos
                galinha|NOUN|F|OBJECT|ave doméstica||galinhas
                cavalo|NOUN|M|OBJECT|animal equino||cavalos
                animal|NOUN|M|OBJECT|ser vivo do reino animal||animais
                criatura|NOUN|F|OBJECT|ser vivo ou ficcional||criaturas
                jogador|NOUN|M|OTHER|pessoa que participa do jogo||jogadores
                pessoa|NOUN|F|OTHER|indivíduo humano||pessoas
                amigo|NOUN|M|OTHER|pessoa com vínculo de amizade||amigos
                amiga|NOUN|F|OTHER|pessoa com vínculo de amizade||amigas
                som|NOUN|M|OTHER|vibração que pode ser ouvida||sons
                voz|NOUN|F|OTHER|som produzido para comunicação||vozes
                barulho|NOUN|M|OTHER|som perceptível ou incômodo||barulhos
                silêncio|NOUN|M|OTHER|ausência de som perceptível||silêncios
                luz|NOUN|F|OTHER|iluminação visível||luzes
                sombra|NOUN|F|OTHER|área com menos iluminação||sombras
                noite|NOUN|F|OTHER|período de pouca luz solar||noites
                dia|NOUN|M|OTHER|período diário ou de claridade||dias
                tempo|NOUN|M|OTHER|duração ou condições atmosféricas||tempos
                chuva|NOUN|F|OTHER|queda de gotas de água||chuvas
                neve|NOUN|F|OTHER|precipitação de cristais de gelo||neves
                vento|NOUN|M|OTHER|movimento do ar||ventos
                nome|NOUN|M|OTHER|designação de algo ou alguém||nomes
                palavra|NOUN|F|OTHER|unidade de expressão linguística||palavras
                frase|NOUN|F|OTHER|expressão linguística com sentido||frases
                ideia|NOUN|F|OTHER|representação mental||ideias
                dúvida|NOUN|F|OTHER|falta de certeza||dúvidas
                resposta|NOUN|F|OTHER|reação a uma pergunta||respostas
                pergunta|NOUN|F|OTHER|expressão de uma dúvida||perguntas
                coisa|NOUN|F|OTHER|algo não especificado||coisas
                detalhe|NOUN|M|OTHER|parte pequena de um conjunto||detalhes
                parte|NOUN|F|OTHER|porção de um todo||partes
                começo|NOUN|M|OTHER|ponto inicial||começos
                fim|NOUN|M|OTHER|ponto final||fins
                medo|NOUN|M|OTHER|reação diante de ameaça percebida||medos
                surpresa|NOUN|F|OTHER|reação ao inesperado||surpresas
                curiosidade|NOUN|F|OTHER|interesse em conhecer algo||curiosidades
                vontade|NOUN|F|OTHER|desejo de fazer algo||vontades
                memória|NOUN|F|OTHER|recordação de informação||memórias
                atenção|NOUN|F|OTHER|foco em algo||atenções
                cuidado|NOUN|M|OTHER|atenção para evitar problemas||cuidados
                objetivo|NOUN|M|OTHER|resultado pretendido||objetivos
                motivo|NOUN|M|OTHER|razão de uma ação||motivos
                teclado|NOUN|M|OBJECT|dispositivo com teclas||teclados
                entender|VERB|NONE|ACTION|compreender o sentido|entendo|entende entendi entendeu entendemos entendendo
                compreender|VERB|NONE|ACTION|captar o significado|compreendo|compreende compreendi compreendendo
                conhecer|VERB|NONE|ACTION|adquirir conhecimento de algo|conheço|conhece conheci conhecendo
                observar|VERB|NONE|ACTION|prestar atenção ao que se percebe|observo|observa observei observando
                explorar|VERB|NONE|ACTION|examinar um espaço para conhecer|exploro|explora explorei explorando
                examinar|VERB|NONE|ACTION|analisar com atenção|examino|examina examinei examinando
                aprender|VERB|NONE|ACTION|adquirir conhecimento|aprendo|aprende aprendi aprendendo
                lembrar|VERB|NONE|ACTION|recuperar uma recordação|lembro|lembra lembrei lembrando
                esquecer|VERB|NONE|ACTION|deixar de recordar|esqueço|esquece esqueci esquecendo
                pensar|VERB|NONE|ACTION|formular ideias|penso|pensa pensei pensando
                descobrir|VERB|NONE|ACTION|encontrar informação antes desconhecida|descubro|descobre descobri descobrindo
                encontrar|VERB|NONE|ACTION|localizar algo|encontro|encontra encontrei encontrando
                achar|VERB|NONE|ACTION|encontrar ou ter uma opinião|acho|acha achei achando
                procurar|VERB|NONE|ACTION|tentar localizar|procuro|procura procurei procurando
                olhar|VERB|NONE|ACTION|dirigir a visão|olho|olha olhei olhando
                ver|VERB|NONE|ACTION|perceber pela visão|vejo|vê vi viu vendo
                ouvir|VERB|NONE|ACTION|perceber sons|ouço|ouve ouvi ouvindo
                escutar|VERB|NONE|ACTION|prestar atenção a sons|escuto|escuta escutei escutando
                falar|VERB|NONE|ACTION|produzir uma expressão oral|falo|fala falei falou falando
                dizer|VERB|NONE|ACTION|expressar algo em palavras|digo|diz disse dizendo
                chamar|VERB|NONE|ACTION|solicitar atenção|chamo|chama chamei chamando
                vir|VERB|NONE|ACTION|mover-se em direção ao ponto de referência|venho|vem venha vim veio vindo
                chegar|VERB|NONE|ACTION|atingir um destino|chego|chega cheguei chegando
                ir|VERB|NONE|ACTION|deslocar-se para outro ponto|vou|vai fui foi indo
                voltar|VERB|NONE|ACTION|retornar a um ponto anterior|volto|volta voltei voltando
                entrar|VERB|NONE|ACTION|passar para dentro|entro|entra entrei entrando
                sair|VERB|NONE|ACTION|passar para fora|saio|sai saí saiu saindo
                andar|VERB|NONE|ACTION|deslocar-se a pé|ando|anda andei andando
                correr|VERB|NONE|ACTION|deslocar-se rapidamente|corro|corre corri correndo
                parar|VERB|NONE|ACTION|interromper movimento ou atividade|paro|para parei parando
                esperar|VERB|NONE|ACTION|aguardar|espero|espera esperei esperando
                ficar|VERB|NONE|ACTION|permanecer|fico|fica fiquei ficando
                seguir|VERB|NONE|ACTION|acompanhar ou continuar|sigo|segue segui seguindo
                pegar|VERB|NONE|ACTION|tomar algo|pego|pega peguei pegando
                guardar|VERB|NONE|ACTION|colocar em local de armazenamento|guardo|guarda guardei guardando
                colocar|VERB|NONE|ACTION|pôr algo em determinada posição|coloco|coloca coloquei colocando
                abrir|VERB|NONE|ACTION|tornar acessível|abro|abre abri abrindo
                fechar|VERB|NONE|ACTION|interromper uma abertura|fecho|fecha fechei fechando fechou
                quebrar|VERB|NONE|ACTION|dividir ou danificar um objeto|quebro|quebra quebrei quebrando
                construir|VERB|NONE|ACTION|montar uma estrutura|construo|constrói construí construindo
                minerar|VERB|NONE|ACTION|extrair material do terreno|minero|minera minerei minerando
                cavar|VERB|NONE|ACTION|remover solo ou material|cavo|cava cavei cavando
                dormir|VERB|NONE|ACTION|entrar em repouso de sono|durmo|dorme dormi dormindo
                acordar|VERB|NONE|ACTION|sair do sono|acordo|acorda acordei acordando
                querer|VERB|NONE|ACTION|ter desejo ou intenção|quero|quer queria quis querendo
                precisar|VERB|NONE|ACTION|ter necessidade|preciso|precisa precisei precisando
                tentar|VERB|NONE|ACTION|fazer esforço para realizar algo|tento|tenta tentei tentando
                poder|VERB|NONE|ACTION|ter possibilidade ou capacidade|posso|pode podia pude podendo
                saber|VERB|NONE|ACTION|ter conhecimento|sei|sabe sabia soube sabendo
                ser|VERB|NONE|ACTION|indicar identidade ou característica|sou|é era sendo somos
                estar|VERB|NONE|ACTION|indicar estado ou localização|estou|está tava estava estando
                ter|VERB|NONE|ACTION|possuir ou apresentar algo|tenho|tem tinha tive tendo
                fazer|VERB|NONE|ACTION|realizar uma ação|faço|faz fiz fez fazendo
                mudar|VERB|NONE|ACTION|alterar estado ou posição|mudo|muda mudei mudando
                sentir|VERB|NONE|ACTION|perceber sensação ou emoção|sinto|sente senti sentindo
                gostar|VERB|NONE|ACTION|ter preferência|gosto|gosta gostei gostando
                perceber|VERB|NONE|ACTION|notar algo|percebo|percebe percebi percebendo
                diferente|ADJECTIVE|NONE|DESCRIPTION|que não é igual||diferentes
                estranho|ADJECTIVE|M|DESCRIPTION|que foge do habitual||estranha estranhos estranhas
                escuro|ADJECTIVE|M|DESCRIPTION|com pouca iluminação||escura escuros escuras
                claro|ADJECTIVE|M|DESCRIPTION|com luz ou fácil de entender||clara claros claras
                quieto|ADJECTIVE|M|DESCRIPTION|com pouca atividade ou som||quieta quietos quietas
                silencioso|ADJECTIVE|M|DESCRIPTION|com pouco ruído||silenciosa silenciosos silenciosas
                conhecido|ADJECTIVE|M|DESCRIPTION|já identificado||conhecida conhecidos conhecidas
                desconhecido|ADJECTIVE|M|DESCRIPTION|ainda não identificado||desconhecida desconhecidos desconhecidas
                novo|ADJECTIVE|M|DESCRIPTION|recente ou ainda não utilizado||nova novos novas
                velho|ADJECTIVE|M|DESCRIPTION|antigo ou usado||velha velhos velhas
                grande|ADJECTIVE|NONE|DESCRIPTION|de dimensão elevada||grandes
                pequeno|ADJECTIVE|M|DESCRIPTION|de dimensão reduzida||pequena pequenos pequenas
                fundo|ADJECTIVE|M|DESCRIPTION|distante da superfície||funda fundos fundas
                subterrâneo|ADJECTIVE|M|DESCRIPTION|situado abaixo do solo||subterrânea subterrâneos subterrâneas
                aberto|ADJECTIVE|M|DESCRIPTION|sem fechamento||aberta abertos abertas
                fechado|ADJECTIVE|M|DESCRIPTION|com acesso interrompido||fechada fechados fechadas
                pesado|ADJECTIVE|M|DESCRIPTION|com peso elevado||pesada pesados pesadas
                leve|ADJECTIVE|NONE|DESCRIPTION|com pouco peso||leves
                difícil|ADJECTIVE|NONE|DESCRIPTION|que exige esforço||difíceis
                fácil|ADJECTIVE|NONE|DESCRIPTION|que exige pouco esforço||fáceis
                curioso|ADJECTIVE|M|DESCRIPTION|interessado em descobrir||curiosa curiosos curiosas
                incerto|ADJECTIVE|M|DESCRIPTION|sem certeza||incerta incertos incertas
                necessário|ADJECTIVE|M|DESCRIPTION|que faz falta||necessária necessários necessárias
                importante|ADJECTIVE|NONE|DESCRIPTION|com relevância||importantes
                bom|ADJECTIVE|M|DESCRIPTION|de qualidade favorável||boa bons boas
                ruim|ADJECTIVE|NONE|DESCRIPTION|de qualidade desfavorável||ruins
                aqui|ADVERB|NONE|DESCRIPTION|neste local||
                ali|ADVERB|NONE|DESCRIPTION|naquele local próximo||
                lá|ADVERB|NONE|DESCRIPTION|em outro local||
                cá|ADVERB|NONE|DESCRIPTION|neste local de referência||
                perto|ADVERB|NONE|DESCRIPTION|a pequena distância||
                longe|ADVERB|NONE|DESCRIPTION|a grande distância||
                dentro|ADVERB|NONE|DESCRIPTION|na parte interior||
                fora|ADVERB|NONE|DESCRIPTION|na parte exterior||
                atrás|ADVERB|NONE|DESCRIPTION|na parte posterior||
                adiante|ADVERB|NONE|DESCRIPTION|mais à frente||
                acima|ADVERB|NONE|DESCRIPTION|em posição superior||
                abaixo|ADVERB|NONE|DESCRIPTION|em posição inferior||
                agora|ADVERB|NONE|OTHER|no momento atual||
                antes|ADVERB|NONE|OTHER|em momento anterior||
                depois|ADVERB|NONE|OTHER|em momento posterior||
                ainda|ADVERB|NONE|OTHER|indica continuidade||
                já|ADVERB|NONE|OTHER|indica conclusão ou imediatismo||
                sempre|ADVERB|NONE|OTHER|em todas as ocasiões||
                nunca|ADVERB|NONE|OTHER|em nenhuma ocasião||
                talvez|ADVERB|NONE|OTHER|indica possibilidade incerta||
                muito|ADVERB|NONE|OTHER|indica intensidade elevada||
                pouco|ADVERB|NONE|OTHER|indica intensidade reduzida||
                mais|ADVERB|NONE|OTHER|indica aumento ou acréscimo||
                menos|ADVERB|NONE|OTHER|indica redução||
                melhor|ADVERB|NONE|OTHER|de maneira mais adequada||
                bem|ADVERB|NONE|OTHER|de maneira adequada ou satisfatória||
                devagar|ADVERB|NONE|OTHER|com pouca velocidade||
                rápido|ADVERB|NONE|OTHER|com velocidade elevada||
                não|ADVERB|NONE|OTHER|indica negação||
                sim|ADVERB|NONE|OTHER|indica afirmação||
                também|ADVERB|NONE|OTHER|indica inclusão adicional||
                só|ADVERB|NONE|OTHER|indica exclusividade||
                quase|ADVERB|NONE|OTHER|indica proximidade de um limite||
                eu|PRONOUN|NONE|OTHER|pessoa que fala||
                você|PRONOUN|NONE|OTHER|pessoa a quem se fala||vocês
                ele|PRONOUN|M|OTHER|terceira pessoa masculina||eles
                ela|PRONOUN|F|OTHER|terceira pessoa feminina||elas
                nós|PRONOUN|NONE|OTHER|grupo que inclui quem fala||
                isso|PRONOUN|NONE|OTHER|referência a algo mencionado||
                isto|PRONOUN|NONE|OTHER|referência a algo próximo||
                aquilo|PRONOUN|NONE|OTHER|referência a algo distante||
                este|PRONOUN|M|OTHER|referência masculina próxima||estes
                esta|PRONOUN|F|OTHER|referência feminina próxima||estas
                esse|PRONOUN|M|OTHER|referência masculina contextual||esses
                essa|PRONOUN|F|OTHER|referência feminina contextual||essas
                algum|PRONOUN|M|OTHER|indica elemento não determinado||alguma alguns algumas
                algo|PRONOUN|NONE|OTHER|elemento não especificado||
                nada|PRONOUN|NONE|OTHER|ausência de elemento||
                tudo|PRONOUN|NONE|OTHER|totalidade||
                o|ARTICLE|M|OTHER|determina substantivo masculino||os
                a|ARTICLE|F|OTHER|determina substantivo feminino||as
                um|ARTICLE|M|OTHER|introduz substantivo masculino||uns
                uma|ARTICLE|F|OTHER|introduz substantivo feminino||umas
                de|PREPOSITION|NONE|OTHER|indica origem ou relação||do da dos das
                em|PREPOSITION|NONE|OTHER|indica localização||no na nos nas
                para|PREPOSITION|NONE|OTHER|indica direção ou finalidade||pra pro
                com|PREPOSITION|NONE|OTHER|indica companhia ou meio||
                sem|PREPOSITION|NONE|OTHER|indica ausência||
                por|PREPOSITION|NONE|OTHER|indica causa ou percurso||pelo pela
                sobre|PREPOSITION|NONE|OTHER|indica posição superior ou assunto||
                entre|PREPOSITION|NONE|OTHER|indica posição intermediária||
                até|PREPOSITION|NONE|OTHER|indica limite||
                e|CONJUNCTION|NONE|OTHER|conecta elementos adicionais||
                ou|CONJUNCTION|NONE|OTHER|conecta alternativas||
                mas|CONJUNCTION|NONE|OTHER|indica contraste||
                porque|CONJUNCTION|NONE|OTHER|introduz explicação||
                se|CONJUNCTION|NONE|OTHER|introduz condição||
                que|CONJUNCTION|NONE|OTHER|conecta elementos ou introduz oração||
                nossa|INTERJECTION|NONE|OTHER|interjeição de reação ou espanto||
                caramba|INTERJECTION|NONE|OTHER|interjeição de surpresa||
                ah|INTERJECTION|NONE|OTHER|reação ou reconhecimento||
                oh|INTERJECTION|NONE|OTHER|interjeição de reação||
                opa|INTERJECTION|NONE|OTHER|saudação ou reação informal||
                ei|INTERJECTION|NONE|OTHER|solicitação de atenção||
                oi|INTERJECTION|NONE|OTHER|saudação informal||
                olá|INTERJECTION|NONE|OTHER|saudação||
                tchau|INTERJECTION|NONE|OTHER|despedida||
                obrigado|INTERJECTION|NONE|OTHER|expressão de agradecimento||obrigada
                vem aqui|PHRASE|NONE|CALL|pedir aproximação||
                vem cá|PHRASE|NONE|CALL|pedir aproximação||
                espera aí|PHRASE|NONE|WAIT|pedir um breve intervalo||
                pera aí|PHRASE|NONE|WAIT|pedir um breve intervalo||
                bom dia|PHRASE|NONE|GREETING|saudação durante o dia||
                boa noite|PHRASE|NONE|GREETING|saudação durante a noite||
                até logo|PHRASE|NONE|FAREWELL|despedida temporária||
                faz sentido|PHRASE|NONE|AGREEMENT|reconhecer coerência||
                que estranho|PHRASE|NONE|DESCRIPTION|expressar estranhamento||
                não entendi|PHRASE|NONE|DESCRIPTION|expressar falta de compreensão||
                boa tarde|PHRASE|NONE|GREETING|saudação durante a tarde||
                até mais|PHRASE|NONE|FAREWELL|despedida informal||
                não quero|PHRASE|NONE|REFUSAL|expressar ausência de vontade||
                não obrigado|PHRASE|NONE|REFUSAL|recusar de forma cortês||
                não sei|PHRASE|NONE|DESCRIPTION|expressar falta de conhecimento||
                não tenho certeza|PHRASE|NONE|DESCRIPTION|expressar dúvida||
                não faz sentido|PHRASE|NONE|DESCRIPTION|indicar falta de coerência||
                pode ser|PHRASE|NONE|AGREEMENT|aceitar uma possibilidade||
                deixa pra lá|PHRASE|NONE|REFUSAL|pedir para abandonar o assunto||
                com certeza|PHRASE|NONE|AGREEMENT|expressar convicção||
                é verdade|PHRASE|NONE|AGREEMENT|reconhecer veracidade||
                nem pensar|PHRASE|NONE|REFUSAL|recusar enfaticamente||
                """;
        for (String row : rows.lines().filter(s -> !s.isBlank()).toList()) {
            String[] f = row.strip().split("\\|",-1);
            if (f.length != 7) throw new IllegalStateException("invalid dictionary row");
            var word = new Word(f[0],Part.valueOf(f[1]),Gender.valueOf(f[2]),f[4],
                    LanguageLexicon.Purpose.valueOf(f[3]),f[5]);
            map.putIfAbsent(f[0],word);
            if (!f[5].isBlank()) map.putIfAbsent(f[5],word);
            for (String form : f[6].split(" ")) if (!form.isBlank()) map.putIfAbsent(form,word);
        }
        // Base spelling takes priority over a homographic inflection.
        for (String row : rows.lines().filter(s -> !s.isBlank()).toList()) {
            String[] f = row.strip().split("\\|",-1);
            map.put(f[0],new Word(f[0],Part.valueOf(f[1]),Gender.valueOf(f[2]),f[4],
                    LanguageLexicon.Purpose.valueOf(f[3]),f[5]));
        }
        return Map.copyOf(map);
    }
}
