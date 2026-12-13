# THE MIND · Fase 3 · Raciocínio e planejamento em simulação

Base `the-mind-shared-knowledge` em `537d93e`. Entrega `the-mind-reasoning`. [Resultados e proposta da Fase 4](PHASE-3-VALIDATION.md) · [Memória da Fase 2](PHASE-2.md) · [Contrato de ferramentas](TOOL-CONTRACT.md)

O experimento responde a uma pergunta limitada. Dado o que a identidade sabe neste episódio, há uma amostra legítima que vale investigar agora? O resultado esperado é chegar à amostra. Chegar não confirma a presença de um emissor. A única autorização possível é uma reserva simulada de movimento. Nenhum executor concreto de produção foi incluído.

## Revisão anterior à implementação

| Tema auditado | Resultado e decisão |
|---|---|
| Deduplicação causal | A Fase 2 esquecia uma segunda causa não nula quando uma chave já tinha correlação. Um relato posterior podia reaparecer como novo fato. A memória associa até oito identificadores por vaga, sem renovar o prazo. Excesso é contabilizado em saturação. O histórico continua limitado à vida das vagas e marcadores. |
| Contradição e retirada | Uma causa conhecida poderia desviar a verificação de uma contradição no endereço comunicado. Agora o endereço exato também é conferido. A disputa retira a elegibilidade dos descendentes na mesma publicação, inclusive com a memória cheia. |
| Revisão obsoleta | Conservado o controle otimista da escrita. A abertura requer a revisão canônica atual e a amostra exata. Para continuar uma ação já aceita, uma revisão posterior precisa preservar o suporte efetivo. Uma alteração sem relação com a amostra não a cancela. |
| Capacidade da memória | As entradas, inspeções, vagas e marcadores conservam os limites da Fase 2. Os dois ensaios de saturação verificam a recusa de novas chaves sem expulsão de fatos válidos. |
| Catálogo | O antigo teto de 63 vinha do índice reservado para diagnósticos. O sentinela de consulta desconhecida agora é independente. O orçamento padrão é de 256 capacidades por sessão. O último argumento do construtor de `MindSession` permite configurá-lo entre o número de capacidades originais e 4.096, limite defensivo de descritores. O teste de 63 vagas agora configura esse valor explicitamente. Outro teste vincula e consulta 128 capacidades de um único módulo. |
| Adaptadores | As proteções de thread, ambiente e reentrada cobrem validação, envio, cancelamento e cópia da resposta. Exceções não fornecem evidência ou texto à trilha. O sistema distingue uma recusa conhecida de um envio cujo aceite se perdeu. |
| Retenção | [ConsolidatedKnowledge](../../src/main/java/wasthatyou/mind/knowledge/ConsolidatedKnowledge.java) reserva uma consulta histórica regional por save, sem token da sessão, amostra ativa ou concessão. Não existe implementação, promoção automática ou leitura de disco. Só a memória operacional pode fornecer a premissa atual. |

## Uso e responsabilidades

O proprietário abre uma `MindSession` de ambiente `SIMULATION`, declara origens sintéticas e, se necessário, vincula um simulador com `tools().registerSimulation(...)`. A porta `simulation()` recusa sessões `GAME`. O chamador fornece o foco do episódio, sem fornecer alvo ou posição ao planejador. A [implementação de teste](../../src/test/java/wasthatyou/mind/MotionFixture.java) só responde com os valores explicitamente programados em cada ensaio.

1. Publicar relatos por `publisher(origin)`. Para retiradas ou propostas explícitas, chamar `drain(changes)` antes do passo.
2. Chamar `simulation().step(context)` na thread proprietária. O passo publica o lote pendente, verifica a ação ativa e recolhe resultados antes de considerar outra solicitação. Repetir o mesmo foco no mesmo tick retorna o quadro já produzido. Outro foco no mesmo tick é recusado.
3. Ler `Frame`. A decisão, o recibo e o terminal são valores distintos e opcionais. Um quadro sem decisão pode estar executando uma ação anterior. `state()` informa a situação atual da reserva. O quadro já entregue permanece histórico.
4. Quando necessário, chamar `cancel(reason)` e continuar os passos até a confirmação. O prazo é imposto pelo relógio. `replay(request)` consulta um recibo anterior sem chamar o executor. Encerrar a sessão cancela o trabalho local restante e descarta o estado.

| Componente | Responsabilidade e limite |
|---|---|
| [Reasoner](../../src/main/java/wasthatyou/mind/reasoning/Reasoner.java) | Examina a projeção de investigação do episódio. Exige ocorrência direta positiva, fonte sonora comum autorizada, finalidade e validade. Hipóteses, refutações e fatos conflitantes não concedem uma tentativa. Mantém até sete sinais recentes, reservando espaço para aguardar e, se aplicável, continuar. |
| [Planner](../../src/main/java/wasthatyou/mind/reasoning/Planner.java) | Vincula a intenção e sua premissa a uma lista ordenada de etapas. A versão atual exige exatamente uma etapa. Ela especifica capacidade, revisão de manifesto, parâmetros, efeito verificável, condições de continuidade e motivos de cancelamento. O limite é o menor entre 80 ticks e a validade restante. |
| [DecisionEngine](../../src/main/java/wasthatyou/mind/reasoning/DecisionEngine.java) | Exclui recursos ocupados, ferramentas indisponíveis e janelas sem tick posterior para reconciliação. Preserva compromisso válido. Entre sinais admissíveis, prefere captura recente, menor custo em vagas e ID estável. Qualidade e pertinência são condições de elegibilidade. O único perfil atual custa uma vaga, portanto o desempate por custo ainda não diferencia ferramentas. |
| [Simulation](../../src/main/java/wasthatyou/mind/foundation/Simulation.java) | Um foco por sessão e por tick. A primeira avaliação ocorre no primeiro passo. As seguintes respeitam um intervalo mínimo de dez ticks. Um terminal impede novo envio naquele passo. Cada solicitação, inclusive uma recusada, consome a amostra até seu vencimento. A descoberta sem vínculo permite reconsiderar a amostra sem criar recibo. |
| [ActionArbiter](../../src/main/java/wasthatyou/mind/foundation/ActionArbiter.java) | Valida a revisão, o suporte, o manifesto, o modo e o veto final. Reserva movimento antes de cruzar a fronteira do executor. Apenas o registro possui o vínculo. Não há encadeamento entre ferramentas. |

## Exclusividade, cancelamento e recuperação

A reserva pertence à sessão inteira, inclusive durante mudanças de dimensão. Um compromisso em andamento não cede a outro sinal mais recente. Perda da premissa, troca de episódio, dimensão ou modo, indisponibilidade do executor, revogação e prazo vencido retiram a autorização. O executor deve informar disponibilidade do compromisso corrente durante a revalidação. Um veto ou estado ocupado nesse ponto é conservadoramente tratado como perda de disponibilidade.

| Estado | Comportamento |
|---|---|
| `FREE` | Um pedido elegível pode ocupar a vaga. Uma recusa explícita não deixa reserva. |
| `RUNNING` | Aceite com escopo, pedido, instante e reserva correlacionados. Sucesso requer efeito declarado e terminal válido. |
| `CANCELLING` | Cancelamento enviado uma vez. O recurso permanece indisponível até a confirmação. |
| `ISOLATED` | Aceite incerto, falha de cancelamento ou 20 ticks sem liberação confirmada. O recurso continua bloqueado. Um terminal correspondente pode confirmar a limpeza. Sem confirmação, só o encerramento da simulação descarta a reserva. |

O árbitro conserva 64 recibos recentes e a maior sequência processada para a única ferramenta autorizada. Uma colisão de conteúdo ou um pedido antigo fora do cache é recusado. A leitura do executor admite até oito resultados por passo. Respostas de outra sessão, reserva divergente e datas futuras não encerram o pedido. A primeira conclusão válida fecha a reserva uma vez. Um sucesso entregue depois do cancelamento pode confirmar limpeza, mas `objectiveMet()` permanece falso. O árbitro não fabrica um sucesso, uma falha física ou uma experiência quando o executor deixa de responder.

## Reconstrução e evolução futura

`simulation().diagnostics()` fornece uma cópia imutável da [trilha](../../src/main/java/wasthatyou/mind/foundation/DecisionTrace.java) com até 256 eventos, contadores por etapa e sobrescritas. Relacionar revisão, tick, evidência local, instante de captura, pedido, prazo, opção, justificativa, efeito esperado, veto, cancelamento e desfecho observado. A quantidade de sinais insuficientes, tentados ou adiados explica exclusões antes da lista de candidatos. A trilha permite reconstruir o recorte recente. Não armazena o mundo, argumentos, UUIDs, células, voz ou mensagens de exceção.

[DecisionInfluence](../../src/main/java/wasthatyou/mind/evolution/DecisionInfluence.java) reserva uma consulta sobre alternativas elegíveis equivalentes, com disposições, motivações, histórico e reflexão. O contrato de revisão correlaciona a decisão inicial e o resultado pelo pedido completo. Nenhum modelo, política de aprendizado, mudança de personalidade ou ganho de competência é acionado. A decisão não depende de provedores externos.
