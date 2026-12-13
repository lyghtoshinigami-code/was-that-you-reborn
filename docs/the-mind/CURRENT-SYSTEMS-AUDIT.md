# Auditoria dos sistemas atuais

**Escopo** · inspeção estática da árvore Reborn em `e469151`, dos pontos de entrada, registros, mixins, gravações, chamadas entre módulos e testes existentes. Os nomes Java abaixo são relativos a [wasthatyou](../../src/main/java/wasthatyou). O [manifesto](../../src/main/resources/fabric.mod.json) declara Minecraft 1.21.1, Java 21, Fabric, Simple Voice Chat e GeckoLib. Os testes anteriores do Pursuer e suas limitações estão na [auditoria específica](../PURSUER-AUDIT.md). Não houve execução no jogo nesta fase.

## Caminhos de execução existentes

```mermaid
flowchart LR
  F[Fabric] --> W[WasThatYou]
  W --> V[VoiceRuntime e VoiceConsentUi]
  S[Simple Voice Chat] --> VP[WTYVoicePlugin]
  S --> EV[EncounterVoiceActivity]
  V --> EV
  VP --> VC[VoiceEcho e CoopVoice]
  F --> I[DarknessInitializer]
  I --> FL[FragileLight]
  I --> D[DarknessRuntime]
  D --> O[Omnipresence]
  O --> PM[PursuerManifestations]
  D --> B[BlackoutEvents]
  D --> H[OtherPresenceEvents]
  D --> L[PursuerRepulsion]
  B --> EV
  B --> PM
  H --> PM
  L --> PM
  PM --> M[ManifestationController]
  M --> B
  PM --> E[ListeningEntity]
  E --> B
  E --> K[PresenceMemory]
  H --> K
```

As setas indicam chamadas ou inicialização atuais. Por exemplo, o controlador consulta o estado do evento na carga, enquanto o evento consulta a disponibilidade do controlador. A separação futura não exige desfazer esse ciclo na Fase 0.

| Sistema | Responsabilidade e autoridade atuais | Integração permitida e risco |
|---|---|---|
| DarknessRuntime, DarknessDomain, DarknessRules, WhereLightEnds | Tick por jogador, exposição, recuperação, janela 400–599, limite 600 e transição de superfície de 200 ticks. | Publicar uma transição validada. O contador é operacional. Um segundo relógio provocaria dupla manifestação. |
| FragileLight, CoalMoisture, TorchWeather, TorchMoisture, FragileBlocks, FunctionalDynamicLight, LightPlacement | Estado de carvão e tochas, clima, emissão, luz na mão e no chão, obstrução e colocação. BlackoutLighting mascara consultas. | Manter simulação e inventário locais. Brilho visual do cliente não determina proteção. |
| Omnipresence, NocturnalPresenceRules, PursuerManifestations, PursuerRepulsion | Âncora e tentativas por jogador, validação de terreno, vínculo ao dono, ronda sem caça e recuo frontal. | Uma âncora calculada a partir do jogador não é percepção. Vaga ambiental pode ceder a um encontro. |
| ManifestationController | Registro global do corpo, exclusão na carga e liberação na descarga. Dupla de comparação inerte separada. | Único ponto de confirmação de posse. Checar disponibilidade antes de criar não garante aquisição. |
| ListeningEntity e PursuerSensors | Mescla ordem de estados, postura, busca, trajetória, luz, impacto, sincronização e saída. PursuerAttention e PursuerTargetMemory têm relógios próprios. | Capturar a amostra confirmada. Não exportar referências de entidades. Nunca substituir o teste de contato do tick 13. |
| OtherPresenceEvents, OtherPresenceEntity, PresenceRules | Agenda e valida modos periférico, observador e passagem. Consulta familiaridade, registra observações e disputa o mesmo corpo. | Entregar resultados após o encontro. Evitar que o agendador e o planejador escolham simultaneamente. |
| BlackoutEvents, EncounterRules, BlackoutRegion | Escolha, dono, região, duração e encerramento de BLACKOUT e DEAD SILENCE. Comandos e gatilhos naturais convergem no evento. | Uma reserva de evento cobre o corpo subordinado. A ausência de corpo no BLACKOUT não libera uma segunda manifestação. |
| EncounterSoundEventMixin, DeadSilenceEntitySoundMixin, DeadSilenceHearing, DeadSilenceNoise | Eventos e sons emitidos chegam por caminhos diferentes. Prioridade acústica, candidatos, busca e medidor são locais. | Deduplicar a mesma emissão. O HUD não prova que o som chegou ao corpo. Proibir visão em DEAD SILENCE. |
| WasThatYou, VoiceRuntime, AmbientExpression, WTYVoicePlugin | Comandos, expressão ambiente configurável, registro de áudio, reprodução e cooperação. VoiceConsentUi também configura audição do Pursuer. | Há duas entradas de voz com autorizações específicas. Não inferir consentimento de uma pela outra. |
| VoiceMind, LanguageAcquisition, LanguageLexicon, ContextualKnowledge, SemanticNetwork, NativeGrammar, compositores e arquivos de fala | Conhecimento linguístico, composição e retenção com escopos próprios. VoiceTranscription, LocalLanguageModel e processos locais em [voice-engine](../../voice-engine) têm custo e latência próprios. InferenceBudget coordena recursos. | Manter privados, sem conectar inferência à nova arquitetura. Nome de classe ou presença de worker não demonstra execução em todo modo. |
| DarknessClient, EncounterClient, renderizadores, áudio, HUD, mixins de luz, FragileLightClient e VoiceConsentClient | Apresentação, limites visuais, névoa, animação, sons, consentimento e pacotes. | Exibir resultados autorizados. Nunca escrever fatos a partir de render, volume de saída ou câmera. |
| DarknessMilestones, AdvancementIcons, RebornAdvancements, comandos, scripts e Gradle | Progresso, recursos, instalação e operação. | Administração e testes ficam fora do aprendizado. A existência de uma conquista não prova um fato percebido. |

## Inventário de estado

| Proprietário e escopo | Conteúdo atual | Destino |
|---|---|---|
| PresenceMemory, SavedData do Overworld, `wty_shared_presence_memory` | Até 512 entradas com jogador, dimensão, posição, contagem e primeiro/último instante. Registra visita, atividade, companhia, cama, entrada e construção. ListeningEntity e OtherPresenceEntity escrevem. OtherPresenceEvents lê familiaridade. | Candidato à projeção histórica. A chave pode embutir detalhes de item ou terceiro e nunca deve ser copiada inteira. |
| PursuerAdaptation, `wty_pursuer_adaptation` e DarknessMilestones, `wty_darkness_history_<uuid>` | Maior dia por save e marcos por jogador. | Continuam autoridades das regras existentes. Tempo e conquistas não medem competência cognitiva. |
| DarknessRuntime, LightPlacement, Omnipresence e PursuerManifestations | Mapas de sessão, referências ao jogador, luz, tempos de nova tentativa, âncoras e corpo. | Descartar com sessão. Respawn pode trocar a instância mantendo o UUID. |
| ListeningEntity e sensores | Memória normal de 400 ticks, atenção de 100, amostra acústica de 120, impacto com som de até 50, caminhos, passos e cache de luz. | Finalidade e validade distintas. No modo normal a evidência controla o fim da busca. Nenhum caminho vira mapa compartilhado. |
| BlackoutEvents, EncounterVoiceActivity e DeadSilenceNoise | Encontro ativo, elegibilidade, decodificadores, bandas e picos por jogador. | Efêmeros, sujeitos à revogação. Separar sessão de áudio e identidade de mundo. |
| VoiceConsent, LanguageMemory, WholeSpeechArchive | SavedData por jogador com prefixos `wty_voice_consent_`, `wty_language_`, `wty_whole_archive_`. | Nenhuma migração cognitiva. |
| CoopVoice, WordBank, RamSpeechArchive, reprodução e clientes | Arquivos em `wty-voices/<uuid>`, fragmentos PCM, marcadores, buffers, tarefas, caches de som e textura. | Fora do índice compartilhado, inclusive referências recuperáveis e transcrições. |

## Lições do original

- **PRIME**, [PrimeRuntime em f17618f](https://github.com/lyghtoshinigami-code/was-that-you/blob/f17618f599cf2bb1330ae72d84cd08f16061e313/src/main/java/wasthatyou/brain/PrimeRuntime.java) e [PresenceBrain](https://github.com/lyghtoshinigami-code/was-that-you/blob/f17618f599cf2bb1330ae72d84cd08f16061e313/src/main/java/wasthatyou/brain/PresenceBrain.java). O runtime mantém cérebro e escalonador estáticos, observa mineração via callback, atualiza HomeMemory e seleciona jogador. PresenceBrain reúne percepção, memória, reflexão, habilidades, armazenamento e alvo corrente. O encerramento explícito é útil. Riscos a evitar são aceitar callback global como percepção, misturar contexto de jogadores e acoplar persistência ao ciclo de decisão.
- **COMMANDMENTS**, revisão histórica [8fa071d](https://github.com/lyghtoshinigami-code/was-that-you/blob/8fa071d2394c75703120f9d0bd6a19f457f91d33/src/main/java/wasthatyou/brain/CommandmentsObserver.java), separada da main acima. O [desenho original](https://github.com/lyghtoshinigami-code/was-that-you/blob/8fa071d2394c75703120f9d0bd6a19f457f91d33/docs/COMMANDMENTS-ARCHITECTURE.md) distingue nativo, observador e híbrido. O observador também trata HTTP, esquemas, prazos, recuperação, contexto e linguagem. Os commits `7e44405` e `920658a` registram correções de esquema e transporte. Reter validação de contexto e observação sem efeitos. Evitar reunir transporte, política e execução, ou permitir que uma resposta antiga sobreviva à troca de alvo. Nenhum código, serviço ou modelo foi importado.
