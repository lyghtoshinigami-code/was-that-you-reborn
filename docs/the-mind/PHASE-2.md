# THE MIND · Fase 2 · Conhecimento compartilhado

Base `the-mind-foundation` em `db4919a`. Entrega `the-mind-shared-knowledge`. Este documento atualiza os contratos da [Fase 1](PHASE-1.md) e registra as decisões para revisão. O [relatório de validação](PHASE-2-VALIDATION.md) contém a simulação, as invariantes e a proposta da próxima fase.

A única instância de [MindSession](../../src/main/java/wasthatyou/mind/foundation/MindSession.java) criada pelo proprietário da abertura compõe a identidade, a fila, o registro e o repositório em RAM. A aplicação continua responsável por escolher o save e emitir um token novo a cada abertura. Não há instalação no servidor, persistência, planejamento, aprendizado, captura de voz ou execução de ações.

## Revisão crítica da fundação

| Constatação em `db4919a` | Correção ou limite preservado |
|---|---|
| Ferramentas e capacidades estavam em enums. Adicionar uma operação alterava tipos centrais e a posição do enum servia como identificador de diagnóstico. | Descritores imutáveis com chaves próprias, catálogo por sessão, declaração modular e índice local separado. As 14 descrições originais retêm seus custos, parâmetros, restrições, modos e resultados. |
| O registro não diferenciava formalmente a declaração de uma extensão do vínculo com seu executor. | `declare` valida o conjunto antes de adicioná-lo. `registerSimulation` exige descritores canônicos, mesma revisão de manifesto e ambiente de simulação. |
| Uma exceção, retorno nulo ou chamada recursiva de um adaptador podia interromper a consulta ou fechar a sessão. | Falha de descrição impede o vínculo. Falha de consulta ou veto retorna `ADAPTER_FAILURE` sem texto privado. O relógio da sessão recusa reentrada durante o callback. O simulador ainda precisa ser cooperativo e não bloqueante. |
| A revisão de conhecimento era informada pelo teste. | `MindSession.validate` confere a revisão publicada e revalida a amostra da investigação, seu escopo e prazo na memória. A verificação isolada de `ToolRegistry` continua disponível para contratos. Nenhuma delas envia o pedido. |
| A fila reconhecia sequências repetidas de uma origem. Dois sensores ainda podiam apresentar o mesmo sinal. | A admissão técnica mantém a marca crescente por vínculo. O repositório combina a causa identificada ou a coincidência de contexto, modalidade, célula e captura. Um segundo relato pode completar a correlação sem prolongar a validade. |
| Um relato com prazo longo poderia reter uma vaga indefinidamente. | O horizonte configurável conta desde a captura. A saturação recusa novas chaves, preserva as vigentes e permite registrar contradição de uma chave ocupada. |
| O tempo podia ser consultado separadamente na admissão e na publicação. | `takeBatch()` entrega tick e evidências do mesmo lote. Um lote por tick e uma thread escritora. A entrega repetida com alterações ou revisão obsoleta falha. |
| Havia um contrato amplo de consultas futuras e nenhum leitor operacional. | Leitores por episódio e finalidade, projeções imutáveis e histórico de experiências separado. Nenhum módulo de memória depende de executores ou provedores. |

O isolamento por save, abertura, geração, ambiente, dimensão, episódio e modo permanece obrigatório. O encerramento limpa referências internas e invalida as portas capturadas. Uma cópia imutável entregue antes do encerramento permanece histórica. O proprietário deve descartá-la quando não precisar mais dela.

## Registro extensível

[ToolRegistry](../../src/main/java/wasthatyou/mind/foundation/ToolRegistry.java) separa descoberta e vínculos. [ExtensionTest](../../src/test/java/wasthatyou/mind/ExtensionTest.java) demonstra a adição de `test:weather.check` com um record de parâmetros próprio.

1. Criar `Tool.named(namespace, name, responsibility)`. O namespace `wty` fica reservado para as ferramentas originais. A chave estável tem a forma `namespace:ferramenta.operação`. Os campos antigos `id` e os métodos `values()` preservam o vocabulário inicial. Descoberta dinâmica usa `catalog()` e `find(Identifier)`.
2. Declarar a capacidade com `Capability.define`, versão, um record que implementa `Arguments`, recurso, efeito, restrições, saídas e modos. Os perfis de autoridade são explícitos. Uma nova ferramenta que use esses perfis não altera coordenador, memória ou planejador. Efeitos com autoridade inédita exigem revisão do contrato.
3. Entregar um `ToolPort.Manifest` a `declare`. A identificação de ferramenta deve apontar para o mesmo descritor e a mesma revisão. Conflitos de nome, duplicatas e módulos parciais inválidos são recusados antes da alteração. O limite é de 63 capacidades por sessão, incluindo as 14 iniciais. O índice 63 dos diagnósticos fica reservado a buscas desconhecidas.
4. Consultar `ToolKnowledge.inspect`. Sem vínculo, a operação conhecida retorna `NOT_INTEGRATED`. O registro real continua vazio. Apenas simulações explícitas podem vincular uma porta de teste. O retrato deve coincidir com tick, revisão, escopo e capacidade. A principal 1 aceita extensões menores de metadados. Versões principais desconhecidas falham na construção.

A troca de enum por descritor exige recompilar consumidores externos que dependam de enum, `switch` ou `EnumMap`. Nenhum consumidor do jogo foi alterado.

## Publicação e consulta

O proprietário entrega a cada participante somente as portas necessárias de [Memory](../../src/main/java/wasthatyou/mind/knowledge/Memory.java). O fluxo executável está em [SharedKnowledgeTest](../../src/test/java/wasthatyou/mind/SharedKnowledgeTest.java).

| Porta | Uso |
|---|---|
| `mind.publisher(origin)` | Publica uma observação pela origem vinculada. Não recebe fatos prontos, alterações de confiança ou dados administrativos. |
| `mind.drain(changes)` | A thread proprietária admite evidências e publica uma revisão após expiração, deduplicação, tratamento de conflitos, retiradas e derivação. A retirada prevalece inclusive no mesmo lote. |
| `mind.reader(context, purpose).snapshot()` | Leitura operacional consistente na revisão e no tick indicados. A projeção exclui outros escopos e finalidades. O tempo pode tornar um registro inelegível antes da próxima drenagem. |
| `Memory.Episodic`, `Spatial`, `Semantic` | A revisão expõe episódio, consulta por célula e consulta por afirmação. As coleções entregues são imutáveis. |
| `ExperienceHistory` | Interface reservada a episódios e reflexões atribuíveis. Não há escrita de experiências com dados de simulação. |
| `ToolKnowledge` | Consulta do catálogo e da disponibilidade. Um resultado administrativo não se torna evidência. |

A lista devolvida pela drenagem contém as evidências admitidas pela fila. A consulta canônica pode conter menos fatos por duplicação, conflito ou falta de espaço. O endereço inclui contexto completo, predicado, célula, instante observado e regra. Cada entrada conserva versão, fontes, aquisição, validade exclusiva, confiança, finalidade e evidência direta ou premissas.

### Veracidade e limites de inferência

- Uma ocorrência direta exige evidência admitida. `REFUTED` representa uma contraobservação explícita. Silêncio ou falta de cobertura não a geram. Uma refutação não autoriza investigação.
- Relatos incompatíveis da mesma ocorrência ficam retidos e ocultos. A resposta é `UNKNOWN`. A expiração de apenas um dos lados não promove o outro. Um evento independente posterior é consultado pelo seu próprio instante. Esta fase não arbitra automaticamente uma disputa histórica.
- A [inferência](../../src/main/java/wasthatyou/mind/knowledge/Inference.java) aceita propostas tipadas. Um sinal regional exige ocorrência positiva. Repetição exige dois sinais da mesma modalidade e célula em instantes distintos. Recorrência possível permanece hipótese. Nenhuma proposta pode escrever uma ocorrência ou extrair um fato de uma hipótese.
- As premissas precisam coincidir em contexto, modalidade, região e finalidade. Vale o menor vencimento e a confiança indireta. A profundidade permitida é de até quatro. As regras atuais usam até três níveis. Ciclos e saídas ambíguas rejeitam o lote de propostas. Os pais precedem os filhos na ordem interna, permitindo invalidar a cadeia inteira em uma passagem.
- `STALE` sinaliza uma ocorrência vencida ainda representada por marcador. Sem suporte acessível, o resultado é `UNKNOWN`. O leitor deve distinguir o tipo de uma entrada conhecida, pois uma previsão conhecida continua sendo uma hipótese.

### Limites e privacidade

`Knowledge.Limits(slots, staleMarkers, retentionTicks)` usa por padrão 256 vagas, 64 marcadores e horizonte de 400 ticks. Os intervalos aceitos são 1–1.024, 0–256 e 1–1.200. O padrão acompanha a fila e o prazo do som comum. DEAD SILENCE conserva o teto de 120 ticks. O menor prazo prevalece. O lote inspeciona até 32 relatos, oito por fonte compartilhados entre dimensões, e permite até 32 retiradas e oito propostas de até duas premissas.

Retiradas reservam a vaga até o vencimento para impedir reativação imediata. Marcadores antigos saem por ordem de expiração processada. O histórico causal é limitado às vagas e aos marcadores retidos. Após descarte, não existe garantia de deduplicação histórica ilimitada. Não há promoção para memória consolidada nem gravação em disco.

`mind.knowledgeMetrics()` separa admissão e rejeição de evidências, aquisição por fonte, duplicatas, contradições, expiração, invalidação, derivações, propostas recusadas, saturação, revisão, ocupação, inspeções e pico. Os contadores não carregam conteúdo de jogo, coordenadas, UUIDs, material de voz ou mensagens de exceção.

Echo, Copy, composição, expressão e conversa permanecem descritos e indisponíveis. Futuramente um adaptador poderia ler uma projeção permitida e devolver recibos operacionais pelo contrato de execução. Consentimento por pessoa e finalidade, revogação, áudio, transcrição e material autorizado ficam exclusivamente na [fronteira privada](VOICE-ARCHITECTURE.md). Nenhum recibo vocal produz conhecimento do mundo nesta fase.
