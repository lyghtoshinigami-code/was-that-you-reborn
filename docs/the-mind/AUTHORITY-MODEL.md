# Autoridade e transferência de controle

A Fase 0 preserva todos os responsáveis atuais. A futura transferência é por capacidade e save. Uma solicitação só é válida quando há autorização de objetivo, posse operacional e validação local simultâneas.

| Domínio | Autoridade atual | Alcance futuro máximo do núcleo | Veto e execução |
|---|---|---|---|
| Manifestação física | ManifestationController confirma a vaga. PursuerManifestations, OtherPresenceEvents e eventos tentam ocupá-la. | Propor a finalidade de uma manifestação. | Controlador e adaptador validam exclusividade, terreno, dimensão e ciclo de vida. |
| Eventos | BlackoutEvents, DarknessRuntime e seus gatilhos | Sugerir oportunidade elegível. | Dono do evento mantém duração, participantes, luz e encerramento. |
| Movimentação | ListeningEntity, OtherPresenceEntity e navegação do jogo | Solicitar visita a amostra ou região autorizada. | Corpo escolhe rota, postura e velocidade. Colisão e luz têm precedência. |
| Combate | ListeningEntity | Sugerir objetivo de perseguição quando permitido. | Corpo decide início, alcance, direção, obstrução, impacto e cancelamento. Efeitos aplicados não se repetem. |
| Comunicação | VoiceRuntime, VoiceConsent, CoopVoice, VoicePlayback e integrações locais | Nenhuma delegação na versão 1. | Cada permissão continua com seu proprietário. Revogação é imediata. |
| Memória | PresenceMemory e depósitos privados especializados | Único escritor do conhecimento compartilhado após migração aprovada. | Cada sensor pode negar emissão. Dados privados e estado operacional nunca mudam de dono. |
| Planejamento | Políticas locais e agendadores independentes | Selecionar uma intenção por capacidade delegada. | Árbitro valida geração, recursos e conflitos. |
| Execução | Ferramenta concreta | Acompanhar resultado. | Só o executor altera o mundo. |
| Cancelamento | Operador, encerramento, evento, controlador e corpo | Retirar apenas pedidos próprios. | Executor pode interromper unilateralmente. O núcleo não desfaz veto. |

## Ordem de decisão por recurso

1. Perda de permissão, sessão, dimensão, corpo ou comando de parada invalida o pedido antes de qualquer efeito adicional.
2. Restrições físicas e saídas obrigatórias prevalecem. Uma repulsão pode cancelar um golpe. Não cancelar a própria limpeza da repulsão para atender outro objetivo.
3. Respeitar o evento exclusivo e o modo ativo. A cegueira de DEAD SILENCE e a ausência de caça na ronda são restrições duras. BLACKOUT ocupa a janela de evento mesmo sem corpo.
4. Continuar um compromisso válido. Uma ronda ambiental pode ceder a uma transição autorizada. Uma sugestão de menor prioridade nunca expulsa o dono.
5. Entre pedidos elegíveis sem dono, aplicar a ordem determinística da [arquitetura](ARCHITECTURE.md). O jogador mais próximo não ganha prioridade acústica automática.

A reserva é indivisível e feita na thread do servidor. Um evento pode possuir a vaga e conceder movimento a seu próprio corpo. Um pedido de movimento apenas toma emprestado esse recurso enquanto o corpo continuar autorizado. Não reservar parcialmente nem aguardar outra ferramenta segurando uma vaga. Duas dimensões compartilham a mesma identidade e a exclusividade física atual.

## Modos futuros por capacidade

| Modo | Quem escolhe | Quem envia pedido efetivo |
|---|---|---|
| Legado | Política existente | Caminho existente |
| Observador | Ambos calculam em separado | Somente legado. Observador não reserva, não consome RNG do jogo e não grava no save. |
| Delegado | Núcleo dentro do escopo habilitado | Adaptador único no lugar do disparador legado daquela ação. Restante segue local. |

**Troca** — aguardar ponto seguro, fechar entrada antiga, incrementar geração, invalidar pendências, aguardar comprovação de liberação, então habilitar um emissor. Se a capacidade não puder ser isolada, mantê-la no legado. Pedidos com revisão antiga revalidam as premissas relevantes antes da ação. Um plano não sobrevive ao reset.

**Retorno** — em falha de schema, orçamento repetidamente excedido, ordem de efeitos divergente ou comando administrativo, suspender novas propostas. Invalidar geração, cancelar, reconciliar reservas e restaurar o emissor anterior no próximo ponto seguro. Se o executor continuar ocupado, deixar a limpeza local terminar. Não repetir dano, som, conquistas ou gravações já efetuadas. Uma recusa normal encerra aquela tentativa sem tentar o legado em paralelo.

**Casos de prova** — duas solicitações simultâneas obtêm no máximo uma vaga. Revogação entre aceite e impacto impede o efeito pendente. Um final atrasado da sessão anterior não encerra a nova ação. A perda de ligação de um jogador não remove a memória válida de outro. Nenhuma ferramenta recebe uma referência para chamar outra pela nova interface.
