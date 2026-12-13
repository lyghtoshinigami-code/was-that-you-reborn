# THE MIND · Fase 1 · Fundação cognitiva

**Em revisão** · Base aprovada `the-mind-architecture` em `4d8e99e` · Entrega em `the-mind-foundation`

O núcleo admite relatos sintéticos, emite evidências diretas, descreve ferramentas e verifica pedidos fornecidos pelo chamador. Em ambiente de jogo, o registro de executores e a lista de sensores ficam vazios. Nenhum inicializador chama o núcleo. O estado é local a uma abertura de save e desaparece ao encerrar a sessão.

[Implementação Java](../../src/main/java/wasthatyou/mind) · [Testes](../../src/test/java/wasthatyou/mind) · [Validação, invariantes e proposta da Fase 2](PHASE-1-VALIDATION.md) · [Arquitetura aprovada](ARCHITECTURE.md)

## Abrir uma sessão e conferir uma amostra

O exemplo usa os tipos de `wasthatyou.mind.domain`, `perception`, `tools` e `foundation`. O chamador fornece a identidade estável do save e um token novo a cada abertura. Os UUIDs abaixo são constantes exclusivas de reprodução. Eles representam o save e a sessão. A API de observação não possui um campo de identidade de jogador.

```java
var save = new Context.Identity(new UUID(0, 1));
var session = new Context.Session(save, new UUID(0, 7), 4, Context.Environment.SIMULATION);
var context = new Context(session, "minecraft:overworld", 3, Context.Mode.ORDINARY);
var origin = new Observation.Origin(context, Observation.Source.PURSUER_SOUND);
try (var mind = new MindSession(session, () -> 1201L, Set.of(origin), true)) {
    var input = mind.input(origin);
    var code = input.apply(new Observation(Version.V1, origin, 31,
        new Window(1200, 1600), new Cell(4, 16, -2)));
    var evidence = mind.drain().getFirst();
    var stimulus = Stimulus.admitted(evidence);
    var state = mind.tools().inspect(context, Capability.INVESTIGATE_SAMPLE);
    // code = QUEUED, stimulus.validity() = [1201, 1600)
    // state.ready() = false, state.refusal() = Optional[NOT_INTEGRATED]
}
```

O [cenário executável](../../src/test/java/wasthatyou/mind/ReplayTest.java) inclui uma segunda origem, uma repetição técnica e consultas a um executor de teste. Os pedidos são dados de entrada do teste. A sessão não os cria automaticamente.

## Fronteiras do módulo

| Pacote | Contratos e responsabilidades | Estado mutável de execução |
|---|---|---|
| [domain](../../src/main/java/wasthatyou/mind/domain) | `Context.Identity`, `Session`, `Context`, `Cell`, `Window`, `LogicalClock`, `Version` | Nenhum. O relógio é injetado. |
| [perception](../../src/main/java/wasthatyou/mind/perception) | `Observation`, `Origin`, `Source`, `Evidence`, `Stimulus` e admissão por `ObservationInbox` | Fila, cursores de rodízio, sequências e contador local de evidências. |
| [tools](../../src/main/java/wasthatyou/mind/tools) | Vocabulário, parâmetros fechados, `Intent.Goal`, `Intent`, `ActionRequest`, `Execution` e porta `ToolPort` | Nenhum executor. |
| [diagnostics](../../src/main/java/wasthatyou/mind/diagnostics) | Eventos e contagens por fase, origem ou capacidade e motivo | Buffer limitado e contadores locais. |
| [foundation](../../src/main/java/wasthatyou/mind/foundation) | `MindSession` compõe as instâncias. `ToolRegistry` separa descrição, descoberta e validação. | Ciclo de vida, último tick e vínculos simulados. |
| [evolution](../../src/main/java/wasthatyou/mind/evolution) | `Experience` descreve hipóteses, episódios e avaliações. `KnowledgeViews` define consultas futuras. | Sem base de conhecimento, pontuação ou aprendizado. |
| [ports](../../src/main/java/wasthatyou/mind/ports) | `Advisor` e `PrivateSpeech` definem os dois limites de integração opcional. | Sem descoberta, instância, fila, conexão ou tarefa. |

A composição e a infraestrutura em memória dependem dos contratos. Nenhum adaptador Fabric, de cliente, de rede, de voz ou de armazenamento foi instalado. Os [sistemas atuais](CURRENT-SYSTEMS-AUDIT.md) preservam a [autoridade](AUTHORITY-MODEL.md) e os formatos de [persistência](PERSISTENCE.md).

### Escopo, tempo e versões

- A igualdade de contexto inclui save, token da abertura, geração, ambiente, chave de dimensão, episódio e modo. Um ID local só tem significado no respectivo escopo. O chamador é responsável por abrir uma sessão por save e fornecer tokens frescos. Não existe diretório estático de sessões.
- A thread que cria `MindSession` é a única que pode publicar, drenar, registrar, consultar estado vivo ou fechar. `close()` descarta as filas, vínculos e diagnósticos. Entradas capturadas e consultas ao registro antigo passam a falhar. Cópias imutáveis já entregues ao chamador continuam sendo valores históricos.
- `LogicalClock.tick()` devolve ticks processados e admite leituras repetidas. Recuo ou valor negativo invalida a operação. A janela é semiaberta. O prazo conta desde a captura. Um atraso consome parte da validade original.
- O tipo Java identifica o esquema do envelope, e `Version` identifica sua revisão semântica. A versão inicial é 1.0. Somente a principal 1 e versões menores não negativas são aceitas. Tipos aninhados seguem o envelope. A revisão positiva do manifesto e a revisão não negativa de conhecimento são verificadas separadamente.
- Os exemplos JSON da Fase 0 orientam os valores Java. Não existe desserializador ou mapa de parâmetros livres. Um argumento de esquema errado é rejeitado. Campos extras não podem ser passados a um construtor tipado. Um futuro adaptador de formato terá de fazer a mesma verificação antes de construir o valor.
- Dados estruturalmente ilegais falham na construção. Uma violação do ciclo de vida produz `IllegalStateException`. Um relato estruturalmente válido mas inadmissível recebe `Diagnostics.Code`. A indisponibilidade de uma ferramenta produz `Capability.Refusal`.

### Entrada e evidências

O chamador declara até 64 origens do mesmo escopo na abertura da simulação e entrega a cada sensor apenas a função retornada por `input(origin)`. `GAME` rejeita qualquer origem. A origem fixa contexto, modalidade, predicado e finalidade. O modelo segue as restrições do [contrato de conhecimento](KNOWLEDGE-MODEL.md).

| Fonte | Predicado e uso | Restrição |
|---|---|---|
| `PURSUER_SOUND` | Som em uma célula, para investigar | Modo comum, até 400 ticks. |
| `SILENCE_SOUND` | Som em uma célula, para investigar | DEAD SILENCE, até 120 ticks. Visão excluída. |
| `PURSUER_SIGHT`, `OTHER_SIGHT`, `OTHER_PASSAGE` | Visão ou passagem observada, para observar | Modo comum, janela explícita. |
| `PURSUER_OBSTRUCTION`, `OTHER_OBSTRUCTION` | Obstrução observada, para rever a rota | Modo comum. Uma falha de rota isolada não produz um relato. |

1. O sensor envia a versão, origem, sequência positiva, janela de captura e célula regional. `Cell.fromBlock` aplica divisão para baixo em 8 × 4 × 8 blocos por região.
2. O vínculo deve coincidir com a origem. A sequência precisa crescer dentro desse vínculo. Futuros, vencidos e duplicados são recusados antes de consumir uma vaga. Uma recusa por lotação não avança a sequência e não prorroga o prazo.
3. Há 256 vagas compartilhadas por sessão. `drain()` congela um lote por tick e inspeciona até 32 entradas, oito por tipo de fonte entre todas as dimensões. O cursor gira entre fontes. Vencimentos também consomem o orçamento. O restante aguarda.
4. O lote é ordenado por captura, fonte, sequência, dimensão e episódio. Cada relato ainda válido recebe um ID e instante de aquisição locais. Só a admissão emite `Evidence`. A confiança emitida é `DIRECT`. `INDIRECT` e `CORROBORATED` ficam reservadas. `permits` compara contexto, finalidade, aquisição e validade.
5. `Stimulus.admitted` cria um motivo de reavaliação vinculado à evidência. Há tipos para mudança de contexto, invalidação e resultado, com profundidade máxima dois. O núcleo não encadeia decisões.

### Autoconhecimento e ferramentas

`catalog()` devolve 14 descrições imutáveis de 11 ferramentas. `Tool` identifica a responsabilidade. `Capability` expõe ID, parâmetros aceitos, recurso, custo, modos, restrições, conflitos, recusas, falhas, cancelamentos, efeito esperado e tipos de observação permitidos. **Todas as linhas abaixo estão indisponíveis no jogo.**

| ID | Contrato futuro e limite local |
|---|---|
| `pursuer.investigate_sample` | Investigar a amostra sonora comum com corpo autorizado. Até 80 ticks e um pedido de rota por tick. Chegada não identifica o emissor. |
| `other_presence.observe_sector` | Observar região conhecida com modo visual explícito durante uma etapa local. |
| `night_stalker.orbit` | Uma etapa de ronda ambiental noturna, sem adquirir alvo. |
| `darkness.review_transition`, `light_repel.review` | Consultar uma transição já avaliada pelo respectivo sistema local. |
| `blackout.request_window`, `dead_silence.request_window` | Solicitar uma janela à agenda local. DEAD SILENCE mantém corpo subordinado e modalidade acústica. |
| `voice.echo`, `voice.copy`, `voice.compose`, `voice.speak` | Um ato por turno. Autorização, material, composição e reprodução permanecem privados. |
| `dialogue.turn` | Um turno com participante elegível, autorização e turno anterior encerrado. |
| `residence.inspect`, `world.interact` | Descrições sem concessão. Inspeção exige percepção legítima. Interação dependeria de autorização própria. |

O registro inicia vazio. Só `registerSimulation` pode associar uma implementação explícita de teste por ferramenta, em `SIMULATION`. Vínculos de voz, diálogo e capacidades sem concessão são rejeitados também em simulação. Um manifesto divergente ou duplicado falha antes de substituir o vínculo anterior.

`inspect` confere sessão, manifesto, modo e o retrato daquele tick. A revisão zero indica ausência de manifesto utilizável. `NOT_INTEGRATED`, `UNSUPPORTED`, `INVALID_SCOPE`, `WRONG_REVISION`, `STALE`, `BUSY`, `CLOSING`, `DENIED`, `BUDGET` e `NO_ROUTE` distinguem os motivos de recusa. O retrato só está pronto se não houver recusa.

`Intent` vincula o objetivo verificável, estímulo, opção, revisão de conhecimento e prazo. `ActionRequest` restringe o esquema de `Arguments`, revisão de manifesto e janela. Investigar exige a evidência direta correspondente à causa, válida para a finalidade até o fim do pedido. `validate` reconsulta disponibilidade, revisão e prazo e pode consultar o veto do simulador. `Optional.empty()` significa que essa verificação passou. Não há concessão, reserva ou envio.

O [contrato de execução](TOOL-CONTRACT.md) inclui recibos de aceite e recusa, cancelamento e resultado terminal com custo. O resultado requer um aceite, efeito ou falha declarados, tempo coerente e até oito referências de observação sem sequência conflitante. As referências ainda precisariam passar pela admissão. O registro não expõe `submit`, `cancel` ou `drain` de executores. Acompanhamento de reservas, reconciliação, idempotência e verificação física continuam pendentes.

### Evolução, legado e fronteiras privadas

A [auditoria PRIME e COMMANDMENTS](PRIME-LEGACY-AUDIT.md) continua sendo o inventário nominal. Os 37 objetivos, 47 ações, 82 cenas históricas, 17 eventos, 12 traços e 19 desejos têm destinos distintos.

- Planejamento, cenas, hábitos, experimentos e motivações poderão consumir a mesma revisão de `KnowledgeViews`. `lastObservation` exige suporte regional. `episode`, `hypothesis` e `reflection` distinguem previsão, tentativa e avaliação. `competence`, `lastChange`, `personality` e `motivations` descrevem consultas de evolução. Ausência de suporte significa desconhecido.
- `Experience.Hypothesis` exige premissas válidas, região, previsão, janela e cobertura mínima. `Episode` vincula alternativas e resultado. `Reflection` exige nova observação compatível para confirmar e cobertura integral ao fim da janela para refutar. A cobertura é uma declaração do futuro observador. Estes construtores verificam coerência e não medem o mundo.
- As ações físicas, os eventos e as manifestações dependem de capacidades com contrato próprio. Cenas de mimetismo, substituição, oficina, estoque e demais ações históricas sem contrato aprovado ficam fora do registro. Nenhuma cena adquire autoridade por herança.
- `Advisor` admite consultas sobre alternativas opacas, conflitos ou símbolos públicos. `Reply.matches` compara consulta, geração, token, revisão, prazo, opção e premissas. O envelope comporta até oito opções, oito premissas e dez ticks. O ciclo não consulta provedores. Cancelamento efetivo, controle de resposta única e limites de transporte ficam com um futuro adaptador conforme [provedores opcionais](OPTIONAL-INTELLIGENCE-PROVIDERS.md).
- `PrivateSpeech` separa reconhecimento, síntese e interpretação privada. `revoke` é uma obrigação da futura integração. A sessão não recebe áudio, texto, léxico, identificadores de clipes ou permissões. O processamento linguístico existente e o consentimento seguem a [arquitetura de voz](VOICE-ARCHITECTURE.md). Aprendizado linguístico privado não concede informação sobre o mundo.

### Diagnósticos e decisões específicas desta fase

A [trilha](DIAGNOSTICS.md) guarda no máximo 256 eventos em RAM. Cada evento contém versão, tick, modo, métrica enumerada, correlação local e fila pendente. O campo `slot` usa o índice de `Source` na entrada e admissão ou de `Capability` na descoberta e validação. Só é interpretável na mesma versão carregada. Os contadores saturam e registram pico e sobrescritas. Não são gravados em disco.

Três escolhas refinam o desenho aprovado. A origem autorizada é limitada a 64 vínculos, o teto de oito inspeções por fonte é compartilhado entre dimensões e a sequência de cada vínculo precisa ser crescente. Essa última escolha descarta entregas fora de ordem mesmo quando inéditas. Adaptadores futuros deverão ordenar antes de publicar. O ID descritivo `voice.copy` explicita a montagem autorizada pedida na revisão da Fase 1, em complemento ao [catálogo da Fase 0](STIMULUS-AND-INTENT.md). Não existe clonagem ou processamento de voz no núcleo.

Para retirar esta fase basta retirar os dois pacotes raiz de produção e de testes em `wasthatyou/mind`. Nenhum dado ou migração precisa ser revertido.
