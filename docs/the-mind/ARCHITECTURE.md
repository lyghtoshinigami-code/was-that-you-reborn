# THE MIND · Fase 0

**Proposta para revisão** · Was That You? Reborn · base [e469151](https://github.com/lyghtoshinigami-code/was-that-you-reborn/tree/e469151b12f31033455e60cb8b68c6fe93e1d4b0) · branch `the-mind-architecture`

Uma identidade por save do servidor lógico, compartilhada entre dimensões e jogadores. O mundo integrado segue o mesmo contrato que um dedicado. O desaparecimento do Pursuer encerra uma oportunidade de agir. A identidade, as experiências admissíveis e os objetivos ainda válidos sobrevivem à troca de corpo. Ao reiniciar, apenas conhecimento durável retorna. Objetivos ativos são reavaliados do zero.

**Decisão solicitada nesta revisão** — aprovar as fronteiras de conhecimento e autoridade, os limites iniciais e o primeiro ensaio sem efeitos. Nesta fase só existem documentos. Todo nome novo, formato ou interface abaixo é uma proposta.

## Mapa de leitura

| Pergunta | Documento |
|---|---|
| Quem decide hoje? O que aprendemos com PRIME e COMMANDMENTS? | [Auditoria](CURRENT-SYSTEMS-AUDIT.md) |
| O que a identidade pode saber e aprender? | [Conhecimento](KNOWLEDGE-MODEL.md) |
| Como solicitar uma ação e receber um resultado? | [Ferramentas](TOOL-CONTRACT.md) |
| Quem pode autorizar, interromper e retomar? | [Autoridade](AUTHORITY-MODEL.md) |
| O que atravessa um reinício? | [Persistência](PERSISTENCE.md) |
| Como explicar e reproduzir uma decisão? | [Diagnósticos](DIAGNOSTICS.md) |
| O que impede regressões? | [Invariantes](ARCHITECTURAL-INVARIANTS.md) |
| Em que ordem avançar ou recuar? | [Roadmap](ROADMAP.md) |

## Ampliação da Fase 0 · legado e integrações

| Pergunta | Documento |
|---|---|
| Quais capacidades do original foram catalogadas, retiradas ou ficaram parciais? | [Auditoria PRIME e COMMANDMENTS](PRIME-LEGACY-AUDIT.md) |
| Como passar de uma percepção a uma ação possível e avaliar o efeito? | [Estímulos e intenções](STIMULUS-AND-INTENT.md) |
| Onde termina a memória compartilhada e começa o processamento privado? | [Arquitetura de voz](VOICE-ARCHITECTURE.md) |
| O que continua disponível sem Qwen, ASR ou síntese? | [Provedores opcionais](OPTIONAL-INTELLIGENCE-PROVIDERS.md) |

A identidade comum é a única autoridade cognitiva proposta. Nenhum adaptador adquire objetivos ou memória cognitiva próprios. O catálogo de legado é histórico. Na Fase 0 não existe executor cadastrado no THE MIND. Os contratos futuros de voz e consultoria permanecem fora do escopo de ativação da versão 1.

## Dependências estáticas propostas

Cada seta significa “importa”. O ponto de composição é o único lugar que conhece todas as implementações. Os adaptadores podem viver junto aos módulos atuais para acessar APIs internas. Nenhuma classe do domínio recebe MinecraftServer, Entity, NBT, GeckoLib ou a API de voz.

```mermaid
flowchart TD
  Boot[Composição Fabric por servidor] --> Loop[Coordenador de ciclo]
  Boot --> Ad[Adaptadores de ferramentas e sensores]
  Boot --> Store[Adaptador SavedData]
  Boot --> Trace[Diagnóstico local]
  Loop --> Gate[Admissão de percepção]
  Loop --> Memory[Memória canônica]
  Loop --> Infer[Raciocínio]
  Loop --> Decide[Seleção de objetivo e ação]
  Loop --> Arb[Arbitragem de solicitações]
  Gate --> C[Contratos e tipos de domínio v1]
  Memory --> C
  Infer --> C
  Decide --> C
  Arb --> C
  Ad --> C
  Store --> C
  Trace --> C
  Ad --> Game[Sistemas atuais]
  Store --> MC[API do servidor]
```

O coordenador ordena chamadas e entrega valores imutáveis. As políticas de confiança, escolha, conflito, serialização e execução ficam em componentes diferentes. O domínio define portas pequenas para ler tempo lógico, receber observações, consultar conhecimento, registrar mudanças, obter disponibilidade, enviar pedidos e emitir diagnósticos. A composição injeta implementações. O adaptador publica numa fila de entrada, sem invocar o planejador. Inverter o fluxo de dados por uma porta não cria dependência de retorno.

## Ciclo de informação

```mermaid
sequenceDiagram
  participant P as Sensor local
  participant G as Admissão
  participant M as Memória
  participant R as Raciocínio
  participant D as Decisão
  participant A as Árbitro
  participant T as Ferramenta
  P->>G: observação com origem e contexto
  G->>M: evidência admitida e deduplicada
  M->>R: visão filtrada na revisão r
  R->>M: derivação com premissas
  M->>D: visão atualizada
  D->>A: pedido com objetivo e validade
  A->>T: somente se houver autoridade e reserva
  T-->>A: aceite ou recusa
  T-->>G: resultado e observações distintas no ciclo seguinte
```

1. No fim do tick do servidor, congelar a entrada por número de sequência. Tratar revogações, invalidações e finais antes das propostas. Eventos gerados durante a execução entram no próximo lote. A ferramenta mantém seus controles imediatos de segurança.
2. Ordenar por tick de captura, origem e sequência. Aplicar as regras de admissão e expiração. Apenas a memória escreve no índice compartilhado. Raciocínio devolve derivações candidatas. Uma passagem por lote impede recursão.
3. A cada 10 ticks, se houver mudança relevante ou prazo vencido, considerar até oito alternativas. Eliminar as sem evidência válida ou capacidade disponível. Entre objetivos já autorizados, preferir continuidade de compromisso válido, evidência direta mais recente e menor custo. Desempatar por ordem estável com rotação entre contextos equivalentes. Sem opção admissível, aguardar.
4. Emitir no máximo uma nova solicitação por ciclo. Revalidar premissas, sessão e versão antes da entrega. Nunca executar uma cadeia de ferramentas no mesmo tick. O resultado terminal fecha a tentativa mesmo sem nova evidência.

**Exemplo.** Other Presence observa uma porta durante uma aparição legítima. A memória admite “porta vista nesta região naquele instante”. Mais tarde o Pursuer pode considerar a região como ponto de ronda. A ferramenta procura terreno válido por conta própria. Uma porta removida só refuta aquela observação como descrição atual se houver nova percepção adequada. Uma falha de caminho não revela a localização do jogador.

## Limites e falhas

Valores iniciais para medição, por save. Entrada comum de 256 itens e até 32 admissões por tick. Limite de oito por origem por passagem, em rodízio. No excesso, agregar duplicatas, depois rejeitar a nova entrada e contar a perda. Nunca renovar conhecimento por descarte. Reservar uma caixa terminal por pedido ativo, até oito, e uma marca de invalidação por sessão. Cancelamento local independe da fila. Nenhuma busca de caminho, acesso a disco, chamada de rede ou inferência dentro do ciclo cognitivo. Medir o custo completo dos adaptadores separadamente.

Se o núcleo falhar, fechar a emissão, invalidar a geração e seguir o [retorno ao legado](AUTHORITY-MODEL.md). Sem alterações de protocolo de cliente, novos serviços, bibliotecas ou modelo de linguagem. O primeiro consumidor pode ser inteiramente determinístico.
