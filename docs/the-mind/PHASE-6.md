# Fase 6 · Autonomia cognitiva

[Validação e integridade](PHASE-6-VALIDATION.md) · [Persistência anterior](PHASE-5.md) · [Invariantes](ARCHITECTURAL-INVARIANTS.md)

O THE MIND pode escolher uma pergunta, prever o que o próximo sinal admissível indicará e confrontar essa previsão com a observação. A pergunta inicial é se o próximo som comparável ocorrerá na mesma região. O único resultado físico permitido ao observador continua sendo aguardar. O Reborn mantém cada corpo, evento e efeito.

## Como operar

O observador começa desligado. Um operador pode usar `/wtymind on` ou ativar a observação na abertura pela opção da JVM `-Dwty.mind.shadow=true`. Essa opção se aplica a **cada save aberto pelo processo**. O adaptador a lê uma vez na abertura. `/wtymind off` e suspensão prevalecem até nova ativação ou abertura. Sem arquivo anterior, a primeira ativação solicita criação e confirmação da identidade em disco. Enquanto aguarda, o sistema permanece em `STARTING`.

Os acontecimentos aceitos alimentam o ciclo sem comandos adicionais. Um save silencioso pode nunca produzir um episódio. Carregar uma experiência também não inicia um plano. A desativação descarta o ensaio em curso, os identificadores locais e a fila. As experiências encerradas seguem o ciclo normal de salvamento.

### Diagnósticos

O mesmo registro Brigadier exige nível 2 e não aceita argumentos de texto. Permanecem `on`, `off`, `status`, `knowledge`, `tools`, `reasoning`, `history`, `performance`, `memory`, `persistence` e `evolution`. Os contadores de intenções anteriores continuam medindo candidatos operacionais considerados pelo raciocínio da Fase 3.

| Consulta | Como interpretar |
|---|---|
| `/wtymind motivations` | Motivações ativadas na última avaliação, prioridade, motivos e fontes ainda indisponíveis. |
| `/wtymind intentions` | Hipóteses de atividade e opções passivas, confiança na premissa, evidência local, prazo e requisitos. |
| `/wtymind planning` | Preferência, descartes, previsão nova e eventual teste ainda em curso. Mostra forma considerada, requisitos, veto à execução e ausência de telemetria do legado. |
| `/wtymind episodes` | Ocupação, teste pendente e até seis encerramentos recentes no relógio do save. |
| `/wtymind learning` | Previsões confirmadas, refutadas e inconclusivas por estratégia retida. O recorte regional usado na última escolha aparece separado do total. |
| `/wtymind reflection` | Última escolha e último episódio encerrado. Na mesma geração também associa o motivo e as opções descartadas na abertura do ensaio. |

Os identificadores de evidência e prazos das intenções valem na geração atual. As consultas não exibem dimensão, célula, identidade do save, token de sessão, nomes ou material de voz. Nenhum comando inventa resultados de ações do controlador. A ausência de ordens do observador permite que o legado continue operando normalmente.

## Fluxo e limites

1. [MindInitializer](../../src/main/java/wasthatyou/awakening/fabric/MindInitializer.java) recebe somente o som de jogo já aceito na modalidade ordinária. Anota o ciclo e o escurecimento global do céu quando a dimensão tem céu e horário variável. A primeira metade dos 24.000 ticks representa `DAY`, a segunda `NIGHT`. Um valor de escurecimento inferior a 4 representa `BRIGHT`. São categorias da dimensão, sem inferência sobre a iluminação de uma caverna.
2. [SoundObserver](../../src/main/java/wasthatyou/mind/foundation/SoundObserver.java) mantém o limite de 32 capturas por tick, fila de 256 e oito admissões por fonte por tick. [SharedKnowledge](../../src/main/java/wasthatyou/mind/knowledge/SharedKnowledge.java) continua o único escritor. Duplicatas e resultados retirados durante a revisão não entram como testemunhos novos. Anotações de céu incompatíveis para a mesma ocorrência geram conflito.
3. O raciocínio operacional seleciona até sete candidatas diretas por recência e identificador. O observador revisa no máximo uma dimensão a cada dez ticks, em rotação, quando há admissões pendentes. O motor de decisão precisa retornar `WAIT` sem plano de execução. Qualquer desvio interrompe o observador.
4. [NaturalContext](../../src/main/java/wasthatyou/mind/reasoning/NaturalContext.java) compara a primeira candidata com as demais, com o fato histórico regional e com os episódios retidos da mesma dimensão e região. Uma comparação de céu usa o testemunho anterior mais próximo da mesma região. Uma mudança em relação ao último episódio conhecido também pode motivar investigação.
5. [ShadowPlanner](../../src/main/java/wasthatyou/mind/reasoning/ShadowPlanner.java) formula até oito intenções para a mesma premissa e registra o destino de cada alternativa. [EpisodicMemory](../../src/main/java/wasthatyou/mind/knowledge/EpisodicMemory.java) admite no máximo um teste por save. A comparação usa as revisões que já chegariam ao observador. O núcleo não pede novos sensores.
6. [Reflection](../../src/main/java/wasthatyou/mind/reasoning/Reflection.java) calcula a interpretação de cada resultado e as estatísticas a partir dos episódios restantes. O último plano encerrado é separado da decisão mais recente, que frequentemente já é aguardar. Só a consulta administrativa agrega todas as estratégias. A avaliação examina no máximo 256 episódios e o tick silencioso não refaz a escolha.

### Escolha de estratégia

| Motivação | Estratégia | Condição relevante |
|---|---|---|
| Curiosidade | `EXPLORE` | Uma região sem confirmação regional nem episódio anterior merece uma primeira comparação. |
| Compreensão | `EXPLAIN_CHANGE` | A condição do céu mudou. Avaliar recorrência sob a nova condição. |
| Familiaridade | `WATCH_FAMILIAR` | Há suporte regional ou uma recorrência já observada em experiência comparável. |
| Preservação | `HOLD_BACK`, `REMAIN_IDLE` | Sem cobertura, fundamento, prazo útil ou testemunho novo, ou com outro teste aberto, evitar nova tentativa. |
| Adaptação | `TEST_ALTERNATIVE` | Uma ocorrência em outra região permite testar explicitamente a previsão concorrente. |
| Presença | `REVISIT` | Há retorno a uma região registrada, ainda sem duas recorrências comparáveis. O retorno é uma comparação cognitiva. |
| Investigação | `TEST_RECURRENCE` | Comparar a recorrência diante de variação regional, resultados mistos ou falta de corroboração. |

A prioridade segue proteção, resolução, investigação, observação e reserva. Entre opções da mesma prioridade, vence a previsão com mais observações correspondentes sob a mesma condição. Empate exato usa o nome estável da estratégia e fica marcado como `STABLE_TIE`. Cada opção inclui confiança, premissa, motivo, prazo, forma considerada e condições de conclusão e abandono. O suporte `CORROBORATED` exige o par da política regional da Fase 5. A confiança descreve a base, sem atribuir certeza à previsão.

Por exemplo, após uma previsão de recorrência refutada por uma ocorrência em outra região, um sinal novo na região inicial permite preferir a previsão de mudança. Se duas recorrências comparáveis e uma mudança permanecerem no histórico, a hipótese de recorrência ganha do teste alternativo por suporte. Esses resultados não concedem competência física.

### Contexto e formas de existência

O contrato [Manifestation](../../src/main/java/wasthatyou/mind/tools/Manifestation.java) consulta o catálogo da sessão. Pursuer considera investigação de amostra, Other Presence considera observação de setor e ambiente considera transição, apagão e silêncio. A forma abstrata ainda não tem contrato executável. Ausência representa atividade interna sem corpo. Cada capacidade conserva suas restrições e sua disponibilidade real, com zero executores de jogo registrados neste observador. As formas compartilham identidade e memória.

A camada de contexto registra atividade, novidade para o observador, variação regional, ciclo e claridade do céu. Um som aceito não revela qual jogador explorou, construiu ou progrediu. O contrato `Facet` separa as provas futuras de travessia presenciada, alteração de bloco presenciada, comparação local de luz, marco público de progressão e resultado do controlador. Essas fontes continuam indisponíveis. O caminho de som validado entrega posição e dimensão, sem a classe da ação. O adaptador não examina avanços privados, inventários, blocos, proprietários ou entidades para completar lacunas. Não há inferência sobre autoria, residência ou eficácia de fontes de luz.

## Experiência, reversão e persistência

[Episode](../../src/main/java/wasthatyou/mind/knowledge/Episode.java) representa um ensaio de previsão. O contrato anterior `Experience.Episode` exige um resultado de execução. Permanece reservado a execuções verificáveis. A política desta fase fixa a origem em `PURSUER_SOUND` ordinário e o uso em comparação histórica para investigação. Uma previsão jamais entra como fato operacional.

- O escritor exige a instância canônica e ainda visível da evidência, confiança coerente e previsão compatível com a estratégia. O prazo é o menor entre abertura mais 200 ticks e captura mais 400. A janela de seguimento começa 40 ticks após a abertura e exclui o prazo final.
- A unidade é a célula de 8 × 4 × 8 blocos. O próximo lote comparável da mesma dimensão confirma ou refuta apenas a previsão de região igual ou diferente. A interpretação permanece uma possibilidade. A região de destino de um deslocamento não é gravada.
- Lote misto, mudança de contexto, perda de cobertura, invalidação e vencimento são inconclusivos. Silêncio não é evidência negativa. Fila atrasada, saturação, conflito ou descarte impedem reutilizar o lote parcial como início posterior. Outra dimensão não serve de confirmação.
- A correção de uma premissa ativa encerra o teste. A correção de um dos testemunhos canônicos ainda rastreáveis invalida o episódio correspondente. Os vínculos de correção acompanham as vagas operacionais e terminam com a geração. Expiração de uma vaga por si só não refuta o passado.
- A aprendizagem é recalculada por dimensão, célula, ciclo e claridade, com máximo de 256 episódios encerrados e retenção de 168.000 ticks processados. A remoção mais antiga, invalidação ou expiração elimina a contribuição sem atualizar pesos ocultos. O arquivo regional mantém suas 512 vagas. A geração não restaura fila, vínculos, avaliação local ou previsão pendente.

[ArchiveCodec](../../src/main/java/wasthatyou/persistence/ArchiveCodec.java) lê 1.0 e 1.1, escreve 1.1 e mantém a política regional 1. O novo sufixo anterior ao SHA-256 contém a contagem e os episódios ordenados com dimensão, célula, instantes de captura, abertura e fechamento, ciclo, céu, estratégia, previsão, observação e confiança. A crença e o veredito são derivados. Nomes de enumeração fazem parte do formato. Sobreposição, prazos impossíveis, categorias desconhecidas e excesso de registros são rejeitados.

A abertura de um arquivo 1.0 por si só não o reescreve. A próxima revisão salva usa 1.1. O primeiro backup nessa troca preserva o 1.0, mas o backup gira a cada gravação. **Antes de testar, preservar uma cópia completa do save fora da pasta ativa.** A versão anterior não lê 1.1. Para voltar, parar o servidor e validar uma cópia anterior conforme a [recuperação da Fase 5](PHASE-5.md). O encerramento por falha durante a mutação não entrega uma revisão parcial ao escritor. Pode haver perda de dados posteriores à última gravação íntegra.
