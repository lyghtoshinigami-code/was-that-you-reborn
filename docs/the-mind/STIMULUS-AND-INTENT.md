# Estímulos, intenções e ações

**Proposta para revisão.** Um estímulo pede avaliação. Uma intenção descreve um objetivo verificável. Uma ação é um pedido limitado a um executor. Nenhum desses passos implica o seguinte. O registro executável do THE MIND começa vazio.

```mermaid
flowchart LR
  S[Sensores] --> G[Admissão]
  X[Resultado terminal] --> G
  G --> K[Memória comum]
  K --> R[Regras Java]
  R --> I[Intenções elegíveis]
  C[Catálogo e disponibilidade] --> I
  I --> D[Decisão única]
  D --> A[Árbitro]
  V[Veto e revogação] --> A
  A --> T[Executor local]
  T --> X
  D --> W[Aguardar]
```

O circuito representa fluxo entre ciclos. Não há importação circular nem chamada direta entre executores. Um terminal libera a reserva imediatamente e sua interpretação ocorre no lote seguinte. A fila, o relógio e os limites são os da [arquitetura](ARCHITECTURE.md).

## Entradas e critérios

| Classe | O que pode despertar avaliação | Limite |
|---|---|---|
| Percepção | Som de mundo, visão válida, travessia observada | Só após admissão. Repetição técnica não reforça interesse. |
| Contexto | Mudança de iluminação, abertura ou término de evento | Disponibilidade administrativa restringe opções, sem revelar alvo. |
| Memória | Contradição, evidência vencida, hipótese com oportunidade de teste | Reavaliar objetivo pendente. O tempo não cria competência. |
| Resultado | Conclusão, interrupção ou falha de uma ação própria | Correlacionar uma vez por pedido. Separar execução de efeito. |
| Controle | Parada, perda de posse, dimensão, sessão ou autorização | Invalidação imediata fora da fila comum. Nunca ensinar. |

## Exemplo de ponta a ponta

Exemplo de contrato, sem ferramenta registrada. O estímulo referencia a amostra do [modelo](KNOWLEDGE-MODEL.md). A intenção referencia o pedido do [contrato de ferramenta](TOOL-CONTRACT.md) pelo mesmo objetivo.

```json
{
  "schema":"mind.stimulus/1.0","id":"st-9","kind":"evidence_admitted",
  "world":"w1","session":"s7","generation":4,"dimension":"minecraft:overworld",
  "episode":"ep-3","at":1201,"validUntil":1600,"cause":"ev-17","depth":0
}
```

```json
{
  "schema":"mind.intent/1.0","id":"inspect-2","trigger":"st-9",
  "world":"w1","session":"s7","generation":4,"dimension":"minecraft:overworld",
  "episode":"ep-3","basis":["ev-17"],"knowledgeRevision":18,
  "objective":"inspect_sample","expected":"arrival_at_sample",
  "candidate":"pursuer.investigate_sample","deadline":1290,
  "cancelOn":["stale","mode_changed","owner_lost","authority_revoked"]
}
```

1. Conferir versão, escopo, sequência, causa e prazo. Consolidar gatilhos de mesmo episódio, objetivo e evidência. Uma revisão nova invalida premissas alteradas. Reprocessar uma causa sem informação nova não abre outra tentativa.
2. Consultar catálogo e estado atual antes de pontuar. Sem adaptador registrado, registrar `unavailable` e aguardar, sem fabricar pedido, recibo, sucesso ou experiência negativa. A intenção acima só se torna elegível se a integração tiver sido aprovada.
3. Aplicar a [ordem de autoridade](AUTHORITY-MODEL.md). Entre opções empatadas, aplicar apenas o desempate aprendido permitido pelo modelo de conhecimento, depois a ordem estável. Sem preempção de ações físicas em curso pelo planejador.
4. Emitir, no máximo, um pedido por ciclo. O prazo é o mínimo entre intenção, evidência, reserva e limite do executor. Para o exemplo, o pedido r42 no tick 1210 termina até 1290. Revalidar antes de iniciar e antes de cada efeito.
5. O árbitro acompanha aceite, progresso opcional e terminal. Um recibo de chegada satisfaz o objetivo de deslocamento. Para confirmar presença do emissor é indispensável outra observação. Recusa não entra na taxa de tentativas aceitas.
6. Limitar a dois encadeamentos de resultado por causa raiz. Depois, exigir evidência independente. Repetir rota falha só com mudança material de contexto. O executor pode realizar recuperação local dentro do prazo. Nunca converter indisponibilidade em repetição infinita.

## Catálogo de integração futura

Cada linha especializa o manifesto 1.0, herdando ID de sessão, geração, prazo, custo, cancelamento e erros. Os parâmetros indicados são permitidos, sem argumentos livres. Cada pedido utiliza uma vaga da categoria indicada, sem compra de acesso a outro recurso. **Todas as linhas estão indisponíveis para THE MIND hoje**, mesmo quando o sistema local já funciona.

| ID proposto e parâmetros | Pré-requisito e exclusão | Recurso e limite inicial | Resultado, evidência possível e interrupção |
|---|---|---|---|
| pursuer.investigate_sample(evidenceId, maxTicks) | Corpo comum com amostra vigente. Exclui ronda, evento e golpe. | Movimento, até 80 ticks | Chegada ou rota falha. Evidência de chegada. Cancelar ao perder posse. |
| other_presence.observe_sector(regionId, mode) | Região conhecida e oportunidade física válida. Exclui corpo concorrente. | Corpo, até o prazo local | Observado ou sem cobertura. Só publicar o que foi visto. Parar ao perder visibilidade exigida. |
| night_stalker.orbit(contextId) | Noite e vaga ambiental. Exclui caça. | Corpo, uma etapa de órbita | Ponto alcançado ou bloqueado. Sem alvo cognitivo. Ceder a evento ou amanhecer. |
| darkness.review_transition(transitionId) | Transição já apurada por DarknessRuntime. Sem controle do contador. | Consulta pura, uma leitura | Elegível ou vencida. Sem alteração de luz. Descartar se a revisão mudar. |
| blackout.request_window(contextId) | Agenda e região validadas pelo evento. Exclusivo com DEAD SILENCE. | Evento, uma janela local | Início confirmado, recusa ou fim. Não prova reação do jogador. Encerrar por regra local. |
| dead_silence.request_window(contextId) | Corpo acústico validado pelo evento. Proíbe visão e rastreio vivo. | Evento com corpo subordinado, duração local | Introdução, fim ou falha. Só amostras próprias admissíveis. Cancelar por perda do dono. |
| light_repel.review(transitionId) | Validação local da janela e luz. A apresentação continua automática. | Consulta pura, uma leitura | Transição aceita ou expirada. Sem segundo disparo nem extensão da janela. |
| voice.echo, voice.compose, voice.speak, dialogue.turn | Dependem de revisão posterior e [autorizações privadas](VOICE-ARCHITECTURE.md). | Um turno por canal elegível | Recibo operacional restrito. Revogação cancela imediatamente. Sem evidência vocal na v1. |
| residence.inspect(regionId), world.interact(grantId) | Não existem adaptadores aprovados. Exigir percepção legítima, e concessão específica para escrita. | Nenhuma reserva na v1 | Indisponível. Não sintetizar mapa, bloco ou sucesso. |

Fragile Light, inventários, HUD, processamento de voz, persistência, arbitragem e diagnósticos não são botões de ação do planejador. Conhecimento espacial, reflexão, personalidade e autoconhecimento são operações internas sobre a mesma revisão. As 82 cenas históricas não geram 82 executores.

**Estados de descoberta** — ausente ou versão incompatível resulta em `unavailable`. Capacidade cadastrada com veto resulta em `denied`. Reserva ocupada resulta em `busy`. Apenas `ready` admite validação final. Retirar o adaptador em curso invalida a geração, impede reenvio e preserva a obrigação local de limpeza.

**Aceite futuro** — reproduzir o mesmo estímulo com catálogo vazio, capacidade ocupada, modo proibido, prazo vencido e cenário elegível. Apenas o último pode emitir pedido. Duplicar o terminal não deve gerar nova experiência. Alterar o alvo silencioso fora de vista não deve influenciar a escolha.
