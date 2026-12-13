# Voz, linguagem e conversação

**Fronteira da versão 1.** O processamento acústico e os depósitos linguísticos continuam privados. A identidade compartilhada é a única responsável por escolher objetivos e avaliar experiências de jogo. O módulo vocal verifica permissões, transforma material, reproduz e limpa recursos. Não ganha objetivos próprios. Não há integração vocal cognitiva ativa nem ampliação de permissão nesta fase.

## Situação verificada no Reborn

Referências no [pacote de voz](../../src/main/java/wasthatyou/voice) e em [EncounterVoiceActivity](../../src/main/java/wasthatyou/darkness/events/EncounterVoiceActivity.java).

| Caminho | Comportamento e fronteira |
|---|---|
| WTYVoicePlugin, VoiceEcho e VoicePlayback | Captura e reprodução possuem ciclo e autorização próprios. VoiceEcho limita uma captura a 300 pacotes, até duas pendências pela constante MAX_PENDING e define teto de amostras armazenadas equivalente a 20 minutos a 16 kHz. Esses limites não são um orçamento cognitivo. |
| VoiceCopy.test → VoiceEcho.nativeExpression | Montagem por fragmentos. Verifica autorização do proprietário, mundo privado, habilitação linguística, permissão de fragmentos, disponibilidade, distância e chunk de origem. Não é autorização geral para gerar qualquer fala. |
| VoiceConsent e VoiceConsentUi | Echo, linguagem, fala, montagem, arquivos e audição do Pursuer têm controles distintos. Uma preferência salva não substitui elegibilidade atual de sessão e mundo. |
| LanguageMemory, LanguageAcquisition, VoiceMind, SemanticStudy, NativeGrammar | Léxico e interpretação permanecem no domínio privado. As políticas nativas de linguagem podem realizar uma intenção autorizada, sem tomar decisão global. |
| WholeSpeechArchive, RamSpeechArchive, CoopVoice e WordBank | Arquivos de frases, RAM e cooperação são contextos diferentes. WholeSpeechArchive tem seis slots. WordBank limita a 5.000 palavras e três amostras por palavra. Não combinar repositórios. |
| EncounterVoiceActivity, DeadSilenceNoise e BlackoutEvents | Atividade e volume autorizados servem à audição local e ao medidor. Não equivalem a consentimento para gravação, transcrição, composição ou aprendizado persistente. |

## Separação de dados

```mermaid
flowchart LR
  U[Permissão local por finalidade] --> V[Validador privado]
  M[Microfone autorizado] --> V
  V --> P[Processamento privado]
  P --> B[Acervo privado limitado]
  B --> E[Executor vocal]
  V --> E
  P --> H[Audição local permitida]
  I[Intenção comum futura] --> A[Árbitro]
  A --> E
  E --> R[Recibo operacional mínimo]
  R --> A
  S[Sensor independente de jogo] --> G[Admissão comum]
  G --> K[Memória cognitiva]
  K --> I
```

O diagrama descreve fronteiras futuras. O fluxo de audição local usa apenas o dado autorizado para aquele caminho. Sem passagem de áudio pelo núcleo. O árbitro pode encerrar uma execução sem publicar experiência. A memória canônica nunca consulta um arquivo vocal para completar um predicado.

**Proibido no núcleo, trilhas, prompts gerais e save cognitivo** — PCM, Opus, espectros, vetores de voz, bandas, texto transcrito, léxico pessoal, fragmentos, chaves de recuperação, nomes de arquivos, UUID real, identidade de locutor e motivos privados de recusa. A ferramenta reporta indisponibilidade genérica. Não ensinar a identidade a deduzir quem negou consentimento.

## Contratos futuros sujeitos a revisão específica

| Pedido | Parâmetros mínimos | Condição adicional | Resultado permitido |
|---|---|---|---|
| voice.echo | Função acústica e contexto de execução efêmero | Eco autorizado para origem, sessão e público elegíveis. Material selecionado localmente. | Iniciado, finalizado, interrompido ou indisponível. |
| voice.compose | Intenção de fala de catálogo fechado e contexto | Linguagem e montagem autorizadas, material com cadeia de autorização íntegra para todas as fontes. | Composição viável ou indisponível. Não devolver texto nem áudio. |
| voice.speak | Ato comunicativo e canal fictício | Canal explicitamente autorizado, voz fictícia permitida, recurso livre. | Reprodução concluída ou falha. Não provar audição. |
| dialogue.turn | Episódio, número de turno, ato permitido e prazo | Interlocutor ainda elegível e turno anterior encerrado. | Emitido, sem resposta observável, cancelado ou indisponível. |

O árbitro escolhe uma capacidade de cada vez. O executor não encadeia pedidos. Um plano não escolhe gravações, pessoas ou frases arbitrárias. Se uma fonte de uma composição perder permissão, descartar toda a composição. Sem substituição silenciosa entre material privado, cooperativo e sintético.

### Como aprender sem um segundo cérebro

A memória comum fornece propósito e fatos públicos de jogo já admitidos, por exemplo uma entrada vista recentemente. O realizador privado consulta a gramática e o material autorizados somente para aquele turno. O estado linguístico especializado é um recurso de execução e não pode criar fatos de mundo. Uma resposta verbal nunca prova propriedade de uma casa. Se uma passagem for atravessada posteriormente diante de um sensor legítimo, admitir a travessia com sua própria origem. Não atribuir causalidade à fala.

A versão 1 exclui retorno semântico de voz. Admitir futuramente uma categoria verbal exigiria revisão explícita do modelo de conhecimento, consentimento específico, expiração e invalidação transitiva. Sem essa revisão, o caso retorna desconhecido. Em conversa, cada turno depende de um novo pedido. Sem evidência válida, encerrar sem inventar resposta, intenção ou emoção.

### Revogação e retenção

1. Validar finalidade, mundo, sessão, fonte e público antes de captar, processar, armazenar, montar e tocar. A geração privada de autorização nunca sai do adaptador. Ausência de decisão significa indisponibilidade.
2. Na revogação, invalidar a geração antes de cancelar tarefas e canais. Impedir novos frames e descartar resultados atrasados. Limpar buffers e derivados dependentes conforme o escopo revogado. Preservar dados independentes e aplicar as rotinas de exclusão existentes do proprietário. Não prometer desfazer áudio já ouvido.
3. Troca de dimensão, saída, fim de sessão ou perda do serviço encerram o uso corrente. Reconexão exige nova validação do consentimento aplicável. Revogar montagem não autoriza limpar outro acervo por associação.
4. Proposta para a ponte privada futura — uma execução por canal e no máximo uma pendência por sessão, sem fila de áudio cognitiva. Recusar excesso. Material temporário expira ao final do trabalho ou prazo, o que ocorrer primeiro. Prevalece sempre a regra local mais restritiva. Nenhum novo arquivo ou alteração retroativa de retenção.

**Provas de aceite** — testar recusa inicial, autorização parcial, duas fontes com uma revogada, revogação entre montagem e playback, desconexão durante áudio, reconexão, ausência de sintetizador, canal ocupado e retirada do reconhecimento. Usar material sintético de teste. Procurar sentinelas em filas, saves e logs cognitivos. Exigir zero vazamentos, zero novos frames após invalidação no executor e nenhum reinício automático da fala.
