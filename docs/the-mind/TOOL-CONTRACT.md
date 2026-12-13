# Contrato de ferramentas · versão 1.0

Especificação de dados para revisão. Um manifesto estável descreve a capacidade. Um retrato efêmero informa disponibilidade naquele tick. O árbitro conhece o contrato. Só o adaptador conhece a entidade concreta. Cada capacidade tem um único executor registrado por versão principal. Recusar registro duplicado.

## Exemplo de manifesto e estado

```json
{
  "schema": "mind.tool/1.0",
  "id": "pursuer",
  "revision": 1,
  "responsibility": "Executar ações físicas do corpo já autorizado",
  "capabilities": [{
    "id": "investigate_sample",
    "parameters": {"evidenceId": "required:EvidenceId", "maxTicks": "integer:1..80"},
    "requires": ["owned_body", "ordinary_mode", "valid_world_sound"],
    "limits": ["loaded_terrain", "body_clearance", "light_rules", "no_live_target"],
    "exclusive": ["body.motion"],
    "incompatible": ["night_patrol", "dead_silence", "repel", "swipe", "morph"],
    "cost": {"motionSlots": 1, "maxTicks": 80, "maxRouteRequestsPerTick": 1},
    "results": ["reached_sample", "unreachable", "expired", "interrupted"],
    "evidenceTypes": ["arrival", "observed_obstruction"],
    "failures": ["busy", "stale", "invalid_scope", "no_route", "budget", "unsupported"],
    "cancelOn": ["owner_lost", "dimension_changed", "priority_exit", "deadline", "authority_revoked"]
  }]
}
```

```json
{"schema":"mind.state/1.0","tool":"pursuer","revision":1,"session":"s7","generation":4,"at":1209,"state":"ready","mode":"ordinary","available":["investigate_sample"],"busy":[]}
```

O limite de rota conta pedidos de alto nível do adaptador. A busca interna continua limitada pelas regras do executor. O pedido referencia um indício já conhecido pelo sensor local. Se o vínculo com a amostra exata tiver expirado, recusar. Sem posição fornecida pelo planejador, busca de UUID ou teleporte.

## Pedido, aceite e conclusão

```json
{
  "schema":"mind.request/1.0",
  "world":"w1","session":"s7","generation":4,"dimension":"minecraft:overworld",
  "episode":"ep-3","goal":"inspect-2","request":"r42",
  "tool":"pursuer","revision":1,"capability":"investigate_sample",
  "issuedAt":1210,"deadline":1290,"knowledgeRevision":18,
  "parameters":{"evidenceId":"ev-17","maxTicks":80}
}
```

```json
{"schema":"mind.receipt/1.0","session":"s7","generation":4,"request":"r42","status":"accepted","at":1210,"lease":"m8"}
```

```json
{"schema":"mind.result/1.0","session":"s7","generation":4,"request":"r42","lease":"m8","at":1241,"status":"succeeded","reason":"reached_sample","cost":{"ticks":31,"routeRequests":3},"observations":["obs-91"]}
```

Chegar não prova que o emissor está lá. A observação passa pelo mesmo filtro de qualquer outro sensor. Falha de rota sem obstáculo visto não autoriza publicar uma parede. Uma nova escolha depende do próximo ciclo.

| Operação proposta | Semântica |
|---|---|
| describe e snapshot | Leitura sem efeito. Estado entre indisponível, pronto, ocupado ou encerrando. Retrato vencido exige atualização. |
| validate | Validar tipos, limites, contexto, versão, orçamento, modo, autorização e premissas. Sem reserva ou leitura privilegiada para o planejador. |
| submit | Na thread do servidor, validar novamente, reservar e aceitar ou recusar com motivo. Um pedido recusado não produz ação. |
| cancel | Recebe sessão, geração, request, lease e motivo. Repetir é seguro. Impede novos efeitos e deixa a ferramenta finalizar a limpeza. |
| drain | Devolver recibos, finais e observações identificadas sem callback entre ferramentas. |

```mermaid
stateDiagram-v2
  [*] --> Proposto
  Proposto --> Recusado
  Proposto --> Aceito
  Aceito --> EmCurso
  Aceito --> Cancelando
  EmCurso --> Cancelando
  EmCurso --> Sucesso
  EmCurso --> Falha
  Cancelando --> Cancelado
  Cancelando --> Expirado
```

**Idempotência.** Usar sessão, geração e contador monotônico por ferramenta. Uma repetição idêntica recebe o recibo conhecido. Mesmo ID com conteúdo diferente é conflito. Conservar máximo de 64 recibos recentes por ferramenta e a maior sequência aceita na sessão. Pedido antigo fora do cache é rejeitado, nunca reexecutado. Fechar uma vez por reserva. Após prazo, invalidar a permissão imediatamente, solicitar limpeza e bloquear transferência do recurso até confirmação de liberação. Após 20 ticks sem confirmação, isolar a capacidade e alertar. Timeout não concede posse a outro corpo.

**Compatibilidade.** Versão principal desconhecida, campo obrigatório ausente, comando desconhecido ou argumento adicional fora do esquema geram recusa sem efeitos. Versão menor pode acrescentar metadados opcionais ignoráveis. Mudança de autoridade, custo obrigatório ou significado exige versão principal nova. Revisão do manifesto divergente requer nova consulta e novo pedido. Não traduzir silenciosamente entre versões.

**Extensão mínima.** Other Presence poderia oferecer observação de setor. Darkness expõe transições já validadas. DEAD SILENCE e NIGHT STALKER são modos com restrições próprias, sem segundo executor do mesmo corpo. The Voice permanece sem capacidade cognitiva registrada. Para integrar outra ferramenta, exigir manifesto, testes de recusa, duplicação, perda de posse, cancelamento, conclusão e isolamento em modo observador.
