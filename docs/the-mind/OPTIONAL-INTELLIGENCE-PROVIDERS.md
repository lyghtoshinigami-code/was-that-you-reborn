# Provedores opcionais e autonomia em Java

**Decisão proposta** — Java 21 e biblioteca padrão bastam para o domínio. Nenhuma classe de provedor é necessária para construir a memória, admitir evidência, formular hipóteses, prever resultados, planejar, comparar experiências ou escolher ações. O mod atual continua tendo as dependências declaradas no [manifesto Fabric](../../src/main/resources/fabric.mod.json). A independência é do núcleo. Não se propõe remover essas dependências.

## Caminho nativo obrigatório

1. Aplicar regras tipadas à visão imutável do conhecimento. Gerar previsões testáveis a partir de episódios independentes.
2. Filtrar intenções por evidência, modo, permissões e registro vivo. Calcular a escolha base antes de qualquer consulta opcional.
3. Usar o histórico de resultados comparáveis para desempatar, conforme o [modelo de conhecimento](KNOWLEDGE-MODEL.md). Se não houver ação legítima, aguardar.
4. Entregar a solicitação ao árbitro e avaliar o terminal observado. A reflexão nativa aceita confirmação, refutação e resultado inconclusivo. Não requer explicação textual.

Sem ASR não há nova transcrição. Sem síntese não há reprodução sintética por esse provedor. Sem modelo não há sugestão dele. Nenhuma ausência produz fala fictícia implícita, evidência negativa ou falha de competência. Funções privadas existentes mantêm suas próprias condições.

## Duas fronteiras de consulta

O domínio define tipos de consulta e resposta cognitivos. Um adaptador opcional implementa a porta fora do domínio. O registro começa vazio. Reconhecimento, síntese e interpretação de material verbal vivem em uma porta privada separada, sem herdar os tipos de entrada do núcleo.

| Porta proposta | Entrada mínima | Saída permitida | Se ausente |
|---|---|---|---|
| LocalLanguageAdvisor, por exemplo Qwen local | IDs de opções já admissíveis e predicados minimizados | Preferência entre IDs recebidos e códigos de justificativa | Ranking Java |
| ReasoningAdvisor | Previsão, premissas admitidas e alternativas limitadas | Indicação de conflito ou teste a reavaliar nativamente | Regras de hipótese e reflexão Java |
| SemanticInterpreter | Símbolos públicos de jogo ou, em instância privada isolada, expressão permitida | Categoria de catálogo fechado ou desconhecido, no mesmo domínio de origem | Tabela nativa quando aplicável, senão desconhecido |
| SpeechRecognizer | Trecho privado autorizado, nunca via porta cognitiva | Transcrição temporária exclusivamente no módulo de voz | Nenhuma transcrição nova |
| SpeechSynthesizer | Expressão autorizada e voz fictícia permitida | Áudio temporário no canal privado | Canal indisponível |

Interpretação pública e privada não compartilham instância, cache ou histórico. Nenhum provedor mantém um plano autônomo, escolhe ferramentas, muda permissões, acessa diretamente o mundo ou grava conhecimento. O fornecedor linguístico local não recebe texto ou áudio privado pela interface geral.

## Protocolo ilustrativo 1.0

Operações conceituais — consultar capacidades e saúde em cache, tentar submeter sem bloquear, recolher resposta e cancelar por ID. Um registro externo à composição do núcleo pode permanecer vazio. O exemplo usa duas alternativas previamente válidas em um teste hipotético.

```json
{
  "schema":"mind.advice.query/1.0","query":"q8","generation":4,
  "context":"ctx-12","revision":18,"kind":"rank_candidates",
  "options":["inspect-2","wait-1"],"basis":["ev-17"],
  "predicates":["sound_at"],"issuedAt":1210,"expiresAt":1220
}
```

```json
{
  "schema":"mind.advice.reply/1.0","query":"q8","generation":4,
  "context":"ctx-12","revision":18,"preference":"inspect-2",
  "reason":"recent_signal","basis":["ev-17"]
}
```

O token de contexto opaco vincula save, sessão, dimensão, episódio e revisão da política no adaptador. O exemplo expira no tick 1220, inclusive para respostas recebidas nesse tick. A consulta é especulativa entre ciclos. Para uso futuro, o adaptador só consultaria opções já calculadas e ainda abertas, por exemplo no tick 1211 para o ciclo 1220, com expiração em 1221. O exemplo de 1210 serve apenas à comparação em sombra. Não interromper ou reemitir uma ação para aproveitar uma resposta. No primeiro ensaio, qualquer sugestão serve apenas para comparação em sombra. Influência futura exigiria autorização separada e ficaria limitada ao desempate entre alternativas equivalentes.

**Rejeitar** versão incompatível, campos extras, texto livre, IDs novos, premissa retirada, mudança de contexto, resposta repetida ou fora de prazo. Confiança declarada pelo serviço não aumenta confiança do conhecimento. Sugestão não é evidência nem autorização. Não encaminhar perguntas a outro serviço automaticamente.

## Isolamento de custo e falha

- Desligado por padrão. Nada de chamada HTTP, processo, biblioteca nativa ou descoberta de serviços ao iniciar o núcleo. O provedor fica fora da thread do servidor. A decisão nativa não espera sequer um tick por ele.
- Para consultas cognitivas, propor uma em curso por save, zero fila de espera, oito alternativas e até 4 KiB por mensagem. Prazo lógico de dez ticks ou 500 ms monotônicos, o primeiro que vencer. São tetos de ensaio. Um serviço lento pode permanecer inteiramente sem influência.
- Se o recurso local estiver ocupado, pular a consulta. Respeitar InferenceBudget onde aplicável, sem reter uma concessão durante espera na thread do jogo. Nunca competir com a captura autorizada por uma vaga adicional. Áudio usa os prazos privados do canal e não o orçamento de mensagens cognitivas.
- Três falhas consecutivas isolam a instância por 1.200 ticks. Após o intervalo, admitir uma única sondagem sem dados privados. Uma nova falha mantém o isolamento. Um worker travado não recebe trabalho adicional, nem cria substitutos ilimitados. Invalidar a geração no desligamento e rejeitar retornos tardios.
- Contar latência, erros por categoria, respostas descartadas e escolhas divergentes, sem payloads. As contagens são operacionais e nunca alteram a personalidade. O tempo de recuperação não desbloqueia competência.

## Critérios para uma fase futura

| Ensaio | Resultado exigido |
|---|---|
| Java puro, registro vazio, rede e processos indisponíveis | Executar cem reproduções do ciclo observar → planejar → avaliar → aprender. Mesmas revisões e decisões para a mesma entrada. |
| Provedor desligado, lento, travado, inválido ou hostil | Nenhum bloqueio do tick, nenhuma chamada extra de ferramenta, nenhuma escrita direta e mesmo resultado nativo no modo sombra. |
| Resposta válida após cancelamento, troca de save ou expiração | Descartar sem reabrir objetivo. |
| ASR ou síntese indisponíveis durante encontro | Encerrar somente a operação dependente. Memória, observações independentes e planejamento continuam. |
| Saída que inventa ferramenta ou inclui dados privados | Rejeitar antes da decisão, contar categoria sem registrar conteúdo. |

A separação é uma proposta de contrato. Nenhuma interface Java, integração de modelo ou dependência foi adicionada.
