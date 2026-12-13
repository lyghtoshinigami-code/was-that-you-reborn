# PRIME e COMMANDMENTS · auditoria de recuperação

**Conclusão para revisão.** Recuperar a separação entre tentativa, efeito e aprendizado. Preservar um único planejador Java, com ferramentas que sabem executar e interromper ações. Não portar o runtime original, os arquivos de memória ou seus modos de inicialização. Toda indicação de integração nesta página é futura. Há **zero capacidades delegadas** ao THE MIND na Fase 0.

## Base e método

Auditoria estática do [Reborn em e469151](https://github.com/lyghtoshinigami-code/was-that-you-reborn/tree/e469151) e do histórico acessível do original. Foram consultados os nomes de arquivos nas referências, árvores, registros de habilidades, seletores, consumidores, documentação de testes e diferenças entre as revisões abaixo. O inventário reproduz identificadores e classificações históricas, sem assumir que cada caminho rodou no Minecraft. Não foram executados o mod original, modelos ou testes de áudio. As branches são linhas de desenvolvimento distintas.

| Recorte original | Evidência e consequência |
|---|---|
| [main · f17618f](https://github.com/lyghtoshinigami-code/was-that-you/tree/f17618f599cf2bb1330ae72d84cd08f16061e313/src/main/java/wasthatyou/brain) | PrimeRuntime seleciona um contexto via PresenceScheduler. PresenceBrain reúne percepção, memória, perfil, desejos, plano e executor. HomeMemory recebe ticks e mineração entra por callback. Acesso administrativo precisa de filtro antes da memória. |
| [COMMANDMENTS · a3e0b84](https://github.com/lyghtoshinigami-code/was-that-you/tree/a3e0b846c0ffcd20aada08baeb1855aad5a2a90b/src/main/java/wasthatyou/brain) | CommandmentsObserver reúne transporte, propostas, estudo linguístico e recuperação. NATIVE usa o planejador local, OBSERVER avalia sem influência, HYBRID permite preferência limitada e AUTONOMOUS admite propostas de etapas sujeitas a validação. Separar consultoria de autoridade. |
| [DREAD · 6f4d529](https://github.com/lyghtoshinigami-code/was-that-you/tree/6f4d5292c9ffa3714139cd9d48f122fd91626e0a/docs) | A experiência natural documenta inicialização autônoma, cenas, visitas, oficina e fala fictícia. A [matriz de cobertura](https://github.com/lyghtoshinigami-code/was-that-you/blob/6f4d5292c9ffa3714139cd9d48f122fd91626e0a/docs/COGNITIVE-COVERAGE-MATRIX.md) distingue caminhos parciais, redundantes, defeituosos e inacessíveis. Um nome de cena não garante efeito distinto. |
| [refoundation · e8cf5d0](https://github.com/lyghtoshinigami-code/was-that-you/tree/e8cf5d048300b5790644565961d8235386ba7f0a/src/main/java/wasthatyou/brain) | PhysicalExistencePolicy mantém IDs para leitura histórica e veta atividade virtual. DomesticDoorAction, DomesticMining e DomesticInventory introduzem operações físicas restritas. O catálogo histórico não substitui as verificações locais. |

## Mapa de recuperação

Cada linha descreve a entrada admitida, a responsabilidade futura e a devolução ao mesmo [modelo de conhecimento](KNOWLEDGE-MODEL.md). Uma política interna não recebe agenda, memória ou autoridade próprias. Um executor devolve recibos e observações ao árbitro. O estado local necessário a uma ação expira no encerramento.

| Capacidade e evidência no original | Situação no Reborn e destino proposto | Prova exigida antes de ativar |
|---|---|---|
| Percepção e seleção de contexto · PerceptionSystem, PresenceScheduler, ObservationBalance, PlayerProfile | Sensores locais → admissão por modalidade → episódios separados. Usar rotação entre contextos elegíveis e manter um único objetivo por recurso. | Trocar um jogador oculto de posição sem alterar a observação não muda a escolha. |
| Memória episódica · EpisodicMemory separa até 512 episódios e 128 operacionais. MemoryStorage serializa estado. | PresenceMemory registra visitas, sem diário causal completo. Incorporar apenas histórico admissível. Experiência liga previsão, tentativa e terminal. | Dois relatos do mesmo efeito geram uma tentativa. Um reinício não repete a ação. |
| Espaço e rotas · WorldKnowledge limita locais a 1.024 e regiões a 256. MemoryRoutes, OutdoorTrail e ExistenceSites tratam percursos. | Regiões observadas e conexões atravessadas alimentam o índice comum. O executor calcula o caminho atual. | Separar dimensões e revalidar a passagem após mudança de terreno. Não carregar chunks para conhecer o destino. |
| Residências · HomeMemory, ResidenceSurvey, ResidenceExploration e DomesticInspection | PresenceMemory já distingue cama, entrada e construção. Uma combinação de sinais vistos em episódios independentes admite hipótese de abrigo. Propriedade continua desconhecida. | Uma cama isolada não identifica casa. Sala oculta continua desconhecida. Uma inspeção incompleta não refuta a hipótese. |
| Hábitos e vida independente · ResidentRoutine, CampRoutine, DomesticHabits, DomesticExperience e DomesticEncounter | Futuras intenções de revisita, continuar, olhar ou pausar usam experiência regional. Estado da rota permanece no corpo. | Registrar chegada ou interrupção real. Ausência de jogador não autoriza obter sua posição. |
| Aprendizado comportamental · LearningSystem, CombatLearning, SceneExperience e BehaviorContinuity | Frequência por contexto, evidência de resposta, recência e resultado informam desempate. Separar efeito mecânico de reação percebida. | Uma retirada observada não prova medo. Contextos contraditórios suspendem a preferência. |
| Personalidade e motivação · Personality, MotivationSystem, IdentityCrisis | Traços pertencem à identidade. Projetar tendência limitada a partir de experiências comparáveis, por exemplo cautela após rota bloqueada. Sem perfis psicológicos de pessoas. | Sem evidência nova, avanço de tempo não aumenta competência. Uma preferência não altera vetos. |
| Autoconhecimento · EventCapabilityCatalog, ManifestationAuthority, ExecutionDiagnostic | O registro vivo expõe capacidades, motivos de indisponibilidade, custos, falhas recentes e resultados verificáveis. Permissão é avaliada por pedido. | Remover adaptador retira a opção no ciclo seguinte. Prioridades antigas nunca concedem acesso. |
| Planejamento · GoalPlanner, ActionExecutor, SkillLibrary, SceneParameters, CommandmentsObserver | O Java seleciona objetivo e próximo passo entre ações cadastradas. Alternativa precisa preservar efeito, premissas, prazo e limpeza. | Com todos os provedores desligados, escolher ou aguardar legitimamente. Um plano inválido não cai em cena genérica. |
| Reflexão e experimento · HypothesisSystem, ReflectionSystem, SceneEvidence e ScenePerformance | Antes do episódio, registrar previsão falseável. Depois, comparar cobertura, resultado e alternativas. Guardar confirmação, refutação ou inconclusivo. | Repetir a mesma amostra não confirma a previsão. Comparar duas opções igualmente autorizadas mudando apenas um fator. |
| Echo e montagem · VoiceEcho, VoicePlayback, GameVoiceWords e VoiceConsent | No Reborn, VoiceCopy.test delega a VoiceEcho.nativeExpression. O nome VoiceCopy designa aqui a fronteira de montagem autorizada. Não presumir motor homônimo no original. | Aceitar apenas material permitido e interromper na revogação. Ver [voz](VOICE-ARCHITECTURE.md). |
| Linguagem · LanguageAcquisition, LanguageLexicon, LanguageMemory, SemanticStudy e FirstWords | Gramática, léxico e composição do Reborn continuam privados. A memória comum aprende apenas de resultados de jogo independentes e admissíveis. | Uma frase reconhecida não estabelece um fato sobre o mundo. Desligar reconhecimento não impede aprendizado por observação. |
| Conversação · BriefConversation, ConversationProtocol, FamiliarCallScene e FreeExpression | Encontro original alterna aproximação, fala, reprodução e escuta. Futuramente o plano comum controla turnos com prazo. Não há conversa delegada no Reborn. | Nenhuma resposta simulada, repetição após timeout ou suposição de compreensão por reprodução. |
| Mimetismo e substituição · MimicSkills, MirrorSkills, FaceYourself, ReplacementSystem, BedSkills | A transformação visual do Reborn é prévia. Cenas históricas permanecem indisponíveis. Aparência não identifica interlocutor nem autoriza material vocal. | Falta de corpo, permissão ou efeito próprio elimina a candidatura. Comparações não ensinam. |
| Interação física · WorldInteraction, TraceBlueprint, ResidenceProject, WorkshopInteraction | Porta observada, oficina autorizada, mineração pontual e estoque exigiriam capacidades separadas. No recorte refoundation o estoque restringe carvão a 64 e vincula coleta ao novo drop. | Não importar concessões, acessar contêineres ou inferir coleta do término de uma animação. Nenhuma escrita proposta na v1. |
| Eventos e atmosfera · PresenceDirector, EventManager, AtmosphericSkills e AnomalyPath | Reborn já possui eventos próprios. Manter cada agenda com seu dono até a transferência formal. Não reproduzir o mesmo estímulo por dois diretores. | Um único emissor e um resultado por reserva. A cena antiga DEAD_SILENCE não é o evento acústico do Reborn. |

## Inventário nominal conferível

A classificação vem da matriz em `6f4d529`. São **209 entradas**, incluindo atributos e desejos. Não representam 209 ferramentas executáveis. A tabela agrupa cada identificador uma única vez dentro da sua categoria, mantendo nomes iguais em categorias distintas.

### Objetivos PRIME e COMMANDMENTS · 37

- **Parcial (32)** — `INVESTIGATE_PLAYER`, `SEARCHING`, `HUNTING`, `CHASING`, `EXPLORE_REGION`, `OBSERVE_ACTIVITY`, `IMITATE_PLAYER`, `PLACE_CAVE_TORCH`, `PLACE_SECOND_BED`, `GUIDE_TO_RESOURCE`, `INVESTIGATE_HOME`, `BUILD_STRUCTURE`, `COMMUNICATE`, `CONDUCT_EXPERIMENT`, `CREATE_DISTRACTION`, `MISLEAD_PLAYER`, `ALTER_ENVIRONMENT`, `FOLLOW_PLAYER`, `SOUND_MINING`, `SOUND_COMBAT`, `SOUND_INTERACTION`, `SOUND_CREATURE`, `LURE_LIGHT`, `HIDDEN_FOOTSTEPS`, `BRIEF_CROSSING`, `ANIMAL_ATTENTION`, `REHEARSE_ROUTINE`, `REMAIN_HIDDEN`, `OBSERVE_SLEEP`, `MIMIC_PLAYER`, `REPLACEMENT_HOME`, `ENACT_SCENE`.
- **Inacessível (3)** — `MINE_RESOURCES`, `OFFER_GIFT`, `ESCAPE`.
- **Defeituoso (2)** — `PROTECT_PLAYER`, `USE_WORKSTATION`.

### Habilidades e registro · 47

- **Parcial (43)** — `FIND_TARGET`, `FIND_CONTACT`, `FIND_HOME_POSITION`, `FIND_LAST_KNOWN_POSITION`, `FIND_HIDDEN_POSITION`, `FIND_RESOURCE`, `FIND_SAFE_POSITION`, `FIND_TORCH_POSITION`, `PLACE_TORCH`, `FIND_BED_POSITION`, `PLACE_BED`, `SELECT_EQUIPMENT`, `MANIFEST`, `MOVE_TO_TARGET`, `OBSERVE`, `OBSERVE_SCENE`, `OBSERVE_PASSIVELY`, `WAIT`, `LOOK_AT_PLAYER`, `SIGNAL_PLAYER`, `EMIT_SOUND`, `IMITATE_MOVEMENT`, `PLACE_BLOCK`, `GUIDE`, `RETREAT`, `SIMULATE_MINING`, `SIMULATE_COMBAT`, `SIMULATE_INTERACTION`, `IMITATE_CREATURE`, `REACTIVE_LIGHT`, `REACTIVE_FOOTSTEPS`, `CROSS_SIGHT`, `ANIMAL_GAZE`, `QUIET_PERIOD`, `REPLAY_ROUTINE`, `DISAPPEAR`, `BED_WATCHING`, `BED_SLEEPING_TOGETHER`, `COPY_APPEARANCE`, `MIMIC_WATCH`, `MIMIC_WITHDRAW`, `REPLACEMENT_HOME`, `ENACT_SCENE`.
- **Inacessível (4)** — `BREAK_BLOCK`, `USE_OBJECT`, `DROP_ITEM`, `DEFEND`.

### Cenas · 77

- **EXISTENCE · Parcial (8)** — `other_life`, `personal_shelter`, `personal_ritual`, `the_unfinished`, `night_wanderer`, `abandoned_home`, `second_home`, `nomad`.
- **UNCANNY · Redundante (2)** — `delayed_mirror`, `still_human`.
- **UNCANNY · Parcial (5)** — `wrong_direction`, `false_sleep`, `empty_hand`, `wrong_posture`, `almost_human`.
- **INTRUSION · Redundante (2)** — `already_inside`, `behind_the_door`.
- **INTRUSION · Parcial (5)** — `night_visitor`, `false_departure`, `window_watch`, `uninvited`, `familiar_corner`.
- **PARANOIA · Parcial (5)** — `third_footstep`, `different_witnesses`, `false_reunion`, `empty_corner`, `someone_behind`.
- **PARANOIA · Redundante (1)** — `dont_blink`.
- **MEMORY · Parcial (7)** — `false_memory`, `forgotten_friend`, `old_identity`, `old_route`, `recollection`, `anniversary`, `conflicting_memory`.
- **MEMORY · Redundante (1)** — `returning_echo`.
- **TRACES · Redundante (2)** — `someone_was_here`, `second_bed`.
- **TRACES · Parcial (5)** — `unknown_camp`, `trail`, `unfinished_structure`, `recreated_room`, `personal_object`.
- **HOSTILITY · Parcial (7)** — `snap`, `territorial`, `silent_hunt`, `false_retreat`, `unresolved_conflict`, `rejection`, `last_warning`.
- **HOSTILITY · Redundante (1)** — `face_yourself`.
- **ANOMALY · Funcional (1)** — `dead_silence`.
- **ANOMALY · Parcial (6)** — `sudden_stillness`, `returning_sound`, `passing_light`, `wrong_atmosphere`, `distant_witness`, `unexplained_presence`.
- **ANOMALY · Redundante (1)** — `false_activity`.
- **OBSESSION · Parcial (4)** — `favorite_player`, `identity_conflict`, `refusal`, `misidentification`.
- **OBSESSION · Redundante (4)** — `perfect_copy`, `denial`, `role_reversal`, `false_ownership`.
- **COMMUNICATION · Parcial (10)** — `silent_signal`, `wrong_response`, `repeated_gesture`, `shared_attention`, `no_response`, `broken_language`, `first_word`, `familiar_phrase`, `familiar_call`, `brief_conversation`.

### Eventos legados catalogados · 17

- **reactive · Redundante (7)** — `reactive.mining`, `reactive.combat`, `reactive.movement`, `reactive.creature`, `reactive.interaction`, `reactive.manifestation`, `reactive.silence`.
- **manifestation · Parcial (10)** — `manifestation.crossing`, `manifestation.seeking_wall`, `manifestation.mining`, `manifestation.calling`, `manifestation.guiding`, `manifestation.observing`, `manifestation.seeking_contact`, `manifestation.wandering`, `manifestation.leaving`, `manifestation.cornered`.

### Personalidade e motivação · 31

- **Trait · Parcial (10)** — `Trait.CURIOSITY`, `Trait.FAMILIARITY`, `Trait.CAUTION`, `Trait.AUTONOMY`, `Trait.CREATIVITY`, `Trait.PATIENCE`, `Trait.CONFIDENCE`, `Trait.FRUSTRATION`, `Trait.IMITATION`, `Trait.BOREDOM`.
- **Trait · Funcional (2)** — `Trait.EMPATHY`, `Trait.MALICE`.
- **Desire · Parcial (16)** — `Desire.HELP`, `Desire.COOPERATE`, `Desire.INVESTIGATE`, `Desire.EXPLORE`, `Desire.EXPERIMENT`, `Desire.IMITATE`, `Desire.COMMUNICATE`, `Desire.UNDERSTAND`, `Desire.CREATE`, `Desire.WORK`, `Desire.FOLLOW`, `Desire.WITHDRAW`, `Desire.REST`, `Desire.DECEIVE`, `Desire.CONFUSE`, `Desire.INTIMIDATE`.
- **Desire · Inacessível (3)** — `Desire.PROTECT`, `Desire.GIVE`, `Desire.SABOTAGE`.

## O que a enumeração não demonstra

- A [política posterior](https://github.com/lyghtoshinigami-code/was-that-you/blob/e8cf5d048300b5790644565961d8235386ba7f0a/src/main/java/wasthatyou/brain/PhysicalExistencePolicy.java) veta oito objetivos de simulação sonora, isca luminosa, passos, distração e ensaio, oito ações associadas e as nove cenas remotas mais FALSE_ACTIVITY e RETURNING_ECHO. Preservar IDs para leitura não os habilita.
- DEFEND e USE_OBJECT não têm registro na matriz analisada. PROTECT_PLAYER e USE_WORKSTATION não podem anunciar sucesso. A oficina restrita posterior não corrige o contrato genérico. Uma saída QuickExit não torna o objetivo ESCAPE selecionável.
- Famílias de cena são descritores de contexto. EXISTENCE e MEMORY dependem de histórico válido. UNCANNY, INTRUSION, PARANOIA e OBSESSION exigiriam validação de corpo e contexto social. TRACES exige autorização de mudança. HOSTILITY continua subordinada ao corpo. ANOMALY depende do evento. COMMUNICATION depende do canal. Sem efeito distinguível ou autorização, a cena fica indisponível.
- Preservar do COMMANDMENTS o controle de idade, alvo, dimensão, justificativa, efeito esperado, condição de continuação, interrupção e limpeza. Substituir o transporte misturado à decisão por [consultas opcionais](OPTIONAL-INTELLIGENCE-PROVIDERS.md). O diagnóstico deve separar seleção, execução, efeito observado e influência posterior.

**Critério de recuperação.** Para cada ID candidato, ligar uma intenção a uma única capacidade, teste positivo, recusa, cancelamento e observação independente do resultado. Uma capacidade sem esse conjunto permanece fora do registro executável. Nenhum estado histórico acima constitui aprovação para portar código.

### Cinco cenas anteriores à matriz

A união dos identificadores nas versões Git acessíveis de GoalPlanner, Scene, Personality e MotivationSystem encontrou 37 objetivos, 47 ações, **82 cenas**, 12 traços e 19 desejos. Foram consultadas 39 versões distintas de GoalPlanner, oito de Scene, três de Personality e uma de MotivationSystem. As cinco diferenças constam no [catálogo 3.6](https://github.com/lyghtoshinigami-code/was-that-you/blob/6f4d5292c9ffa3714139cd9d48f122fd91626e0a/docs/COMMANDMENTS-PHASE-3.6.md) e saíram do enum nas revisões `e8c4d1a` e `f8c6821`.

| ID retirado | Comportamento histórico | Tratamento futuro |
|---|---|---|
| BROKEN_MIRROR | Variante de espelho interrompido | Descritor de imitação, sem executor adicional. |
| OCCUPIED_ROOM | Presença num canto interno lembrado | Exigir região observada e nova validação física. |
| WRONG_EQUIPMENT | Equipamento associado a uma identidade passada | Sem leitura de inventário oculto nem restauração de perfil. |
| IMPOSSIBLE_ENCOUNTER | Aparição semelhante a conhecido | Sem inferir amizade ou autorizar voz por aparência. |
| UNFAMILIAR_LIGHT | Vestígio com tocha | Qualquer alteração exige concessão própria e resultado físico. |

Todos os cinco ficam indisponíveis. Não criar aliases executáveis por migração. A união mede nomes históricos nesses enums, não combina estados de branches incompatíveis.
