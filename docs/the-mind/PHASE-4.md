# Fase 4 · Awakening

O servidor passa a ter um observador opcional de som comum. Ele começa **desligado em cada abertura**, opera somente em RAM e nunca emite ações. O Reborn conserva a autoridade sobre o jogo. O [relatório de testes, compatibilidade e desempenho](PHASE-4-VALIDATION.md) distingue a validação Java da validação pendente no Minecraft.

## Auditoria da Fase 3

Referência `the-mind-reasoning` em `74eed9f`. A revisão antecedeu a integração com Fabric.

| Componente | Constatação e decisão |
|---|---|
| Raciocínio | [Reasoner](../../src/main/java/wasthatyou/mind/reasoning/Reasoner.java) exige evidência direta, válida, da origem e finalidade certas. Continua ordenando por captura e número local. Preservamos o limite de sete intenções e a alternativa de aguardar. |
| Seleção | [DecisionEngine](../../src/main/java/wasthatyou/mind/reasoning/DecisionEngine.java) consulta a disponibilidade após filtrar a janela. A integração usa o catálogo real sem vínculos de execução. Um veto fecha a alternativa. Nenhuma disponibilidade fictícia é injetada para obter planos. |
| Planejamento | O construtor público de plano admitia janelas incoerentes com a captura e com o limite da investigação. [Planner](../../src/main/java/wasthatyou/mind/reasoning/Planner.java) agora valida início, duração mínima de dois ticks, duração máxima e capacidade. Cada etapa expõe seus recursos. O piloto da simulação continua restrito a uma única etapa de movimento. |
| Arbitragem | [ActionArbiter](../../src/main/java/wasthatyou/mind/foundation/ActionArbiter.java) continuava consultando o adaptador ocioso depois do término. A recusa encerra a consulta. Após um terminal há uma última leitura para duplicatas. Enquanto houver reserva incerta, o árbitro segue conciliando respostas. |
| Cancelamento e recuperação | O cancelamento é emitido uma vez. Falha ou ausência de confirmação por 20 ticks isola a reserva. Só um terminal correspondente ou o fechamento da simulação libera a vaga. Um sucesso tardio após cancelamento não cumpre o objetivo. As regressões cobrem perda de recibo, veto, troca de dimensão, reentrada e recuperação. |
| Isolamento | Um executor Java arbitrário poderia bloquear na própria chamada. O ambiente `OBSERVER` impede criar `Simulation` e registrar executores, inclusive os de teste. O servidor não recebe portas de ferramentas, fornecedores de inferência nem trabalhos assíncronos para aguardar. |

Uma extensão futura poderá declarar outros recursos por etapa. Antes de habilitá-la será preciso definir aquisição atômica, ordem determinística, liberação por confirmação e revalidação entre etapas. Nenhum desses comportamentos foi ativado.

## Do save à revisão

1. O [manifesto](../../src/main/resources/fabric.mod.json) registra [MindInitializer](../../src/main/java/wasthatyou/awakening/fabric/MindInitializer.java) e o [mixin de armazenamento](../../src/main/java/wasthatyou/awakening/mixin/MindServerMixin.java). O mixin acrescenta um campo por instância de servidor e seus acessores. O ciclo é conduzido pelos eventos do Fabric.
2. Em `SERVER_STARTED`, a abertura do save recebe um [ObserverRuntime](../../src/main/java/wasthatyou/awakening/ObserverRuntime.java). A identidade volátil deriva do caminho lexical normalizado do save, sem abrir arquivos. O caminho é descartado. Um contador do inicializador fornece o token da abertura, sem usar RNG do jogo. O nome da pasta não aparece nos diagnósticos. Renomear a pasta pode mudar essa identidade. Não há histórico entre processos.
3. As chaves de dimensão são delimitadas no início. Há no máximo 64 origens. Uma lista inválida ou excessiva suspende a ativação. Uma dimensão acrescentada dinamicamente depois da abertura tem amostras descartadas e contadas até a próxima abertura. Não há varredura de jogadores, entidades ou chunks.
4. `on` abre uma geração limpa dentro da sessão do save. Todas as manifestações e dimensões compartilham um [SoundObserver](../../src/main/java/wasthatyou/mind/foundation/SoundObserver.java), uma fila, uma revisão canônica e um relógio. A consulta permanece restrita à dimensão, episódio ordinário e finalidade. Trocar a dimensão de um jogador não transporta fatos. O observador não acompanha jogadores.
5. Somente a thread proprietária pode alterar a geração. Em `END_SERVER_TICK`, a sessão avança uma vez, inclusive no silêncio, publica a revisão e expira registros. Não há chamadas a disco, serviços, modelos, navegação, filas bloqueantes ou espera por resultados no ciclo. O adaptador é síncrono e limitado. Uma futura integração bloqueante exigirá outro desenho antes de ser admitida.
6. `off` apaga a memória, filas, decisões e medições da geração. `SERVER_STOPPING` e `SERVER_STOPPED` desanexam e fecham a sessão de forma idempotente. Substituição de sessão fecha a anterior. Reabrir o save começa em `OFF`.

## Origem e privacidade

Os dois caminhos permitidos são os eventos físicos já filtrados por [EncounterSoundEventMixin](../../src/main/java/wasthatyou/darkness/mixin/EncounterSoundEventMixin.java) e [BlackoutEvents](../../src/main/java/wasthatyou/darkness/events/BlackoutEvents.java), e a amostra de passos de `PursuerSensors.walkingSound`. Ambos entram em `hearWorldSound`. [ListeningEntity](../../src/main/java/wasthatyou/darkness/events/ListeningEntity.java) aplica as mesmas regras locais de elegibilidade, região, prioridade visual e memória. A cópia acontece **depois** do sucesso de `PursuerTargetMemory.observe(..., SOUND)` e requer fonte física com jogador elegível.

A entrada anterior `hear` continua atendendo voz e sonda administrativa com publicação desabilitada. Ronda noturna, demonstração comparativa, modo acústico especial e rejeições locais não produzem amostras. O observador não escuta diretamente o barramento geral de eventos.

O adaptador converte o ponto em célula de 8 × 4 × 8 blocos, com piso matemático inclusive em coordenadas negativas. O núcleo recebe apenas chave de dimensão e célula. A evidência registra uma ocorrência regional passada. Ela não autoriza consultar a localização atual. A validade de 400 ticks conta desde a captura, inclusive durante espera na fila. Ocorrências na mesma região, dimensão e tick podem ser consolidadas pela memória. Nenhum identificador do emissor é necessário.

## Limites e decisão em sombra

| Recurso | Política por save ativo |
|---|---|
| Entrada | Até 32 capturas por tick. Fila compartilhada de 256. Até oito admissões por fonte por tick entre todas as dimensões. Excedentes contabilizados. |
| Conhecimento | Limites operacionais da [Fase 2](PHASE-2.md) de 256 vagas e 64 marcadores. Não são gravados fatos, sons ou marcadores em disco. |
| Avaliação | Uma dimensão com admissões novas a cada dez ticks, em rodízio por ordem de entrada. No máximo uma pendência por dimensão. Reavaliar a revisão atual no atendimento. Silêncio sem pendências não cria tentativas. |
| Resultado | Até sete intenções de investigar, mais a opção de aguardar. A ferramenta de investigação está indisponível no servidor. `WAIT` com `UNAVAILABLE / NOT_INTEGRATED` é o resultado esperado quando há evidência elegível. Janela curta ou evidência insuficiente têm motivos próprios. Um plano executável inesperado suspende a geração. |
| Diagnóstico | 256 eventos internos de admissão e descoberta, 64 avaliações resumidas e dois anéis de 1.200 durações. Histórico público limitado às oito avaliações mais recentes. Sem células, tokens, caminhos, UUIDs ou texto de exceções. |

## Operação administrativa

O [dispatcher](../../src/main/java/wasthatyou/awakening/fabric/MindCommands.java) exige nível de permissão 2 na raiz. Só aceita literais. A resposta usa o canal administrativo do solicitante com difusão desativada. Os [relatórios](../../src/main/java/wasthatyou/awakening/AdminView.java) não aceitam filtros por jogador.

| Comando | Resposta ou efeito |
|---|---|
| `/wtymind on` | Ativa uma geração. Repetir enquanto ativa preserva seu estado. Após suspensão, inicia outra geração sem herdar evidências. |
| `/wtymind off` | Interrompe a coleta e descarta os dados. Pode ser repetido. |
| `/wtymind status` | Estado, geração, causa de suspensão, ticks, revisão, número de avaliações e intenções. Ações enviadas permanecem em zero por construção. |
| `/wtymind knowledge` | Evidências admitidas e rejeitadas, fatos adquiridos e ativos, expiração, duplicatas, disputas, invalidações e derivações. |
| `/wtymind tools` | Percepção, memória e raciocínio implementados. Uma investigação disponível apenas em simulação e 13 contratos planejados. Nenhum executor no jogo. A geração ativa verifica o catálogo na abertura. |
| `/wtymind reasoning` | Última avaliação com número local da evidência principal, tick de captura, validade, revisão, candidatas, adiamentos, decisão e motivo. |
| `/wtymind history` | Até oito avaliações, total retido e número de sobrescritas. |
| `/wtymind performance` | Último custo, p50, p95, p99 e picos em nanossegundos por componente, ocupação, descartes, saturação, crescimento e sequência de violações. |

[TickBudget](../../src/main/java/wasthatyou/awakening/TickBudget.java) calcula os percentis pelo posto superior dos últimos 1.200 ticks disponíveis, ordenando uma cópia apenas na consulta. A proteção avalia janelas completas sem sobreposição. Para cada componente, mais de 60 ticks acima de 500 µs ou mais de 12 acima de 1.000 µs violam o orçamento. Uma janela saudável zera a sequência. Três janelas consecutivas em violação suspendem o observador. Aplicamos também ao adaptador os limites definidos para o núcleo.

Falhas de configuração, adaptador ou núcleo suspendem imediatamente a observação. O estado `SUSPENDED` conserva apenas medições, totais e avaliações sem dados pessoais. A ocupação exibida corresponde ao último retrato antes da limpeza. O jogo segue sob a autoridade do Reborn. A retomada é manual. Desligar descarta também esse retrato.

## Extensões reservadas

O [catálogo](../../src/main/java/wasthatyou/mind/tools/Capability.java) preserva investigação do Pursuer, observação por Other Presence, ronda do Night Stalker, transição de Darkness, janelas de BLACKOUT e Dead Silence, reação à luz, residência e interação. Cada futuro sensor precisará de origem, modo, finalidade, prazo e validação local próprios. Nenhuma dessas extensões ganhou um sensor provisório.

Echo, Copy, composição, expressão vocal e conversação conservam os contratos de [voz](VOICE-ARCHITECTURE.md). Consentimento individual, finalidade e revogação continuam com os sistemas especializados. Áudio, material autorizado, transcrição, reconhecimento e síntese ficam fora do observador. Qwen, Ollama e outros [provedores opcionais](OPTIONAL-INTELLIGENCE-PROVIDERS.md) não participam do ciclo.
