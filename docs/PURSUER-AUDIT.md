# Pursuer • auditoria de c70fbcb

Não há commit explicitamente marcado V1 entre os encontrados. A primeira ListeningEntity em todas as refs é 896d4aa (BLACKOUT e DEAD SILENCE). Na linhagem desta branch é 84970a7, que incorpora GeckoLib. Uso as duas como referência. A promoção do V9.7 ocorreu em f9b033f, seguida pelo swipe em f54fe23 e pela patrulha noturna em c70fbcb.

| Comportamento de origem | Caminho atual e decisão |
|---|---|
| PathfinderMob sem metas de retaliação, 40 de vida, velocidade 0,26, dano 4 e alcance 16 | ListeningEntity.attributes mantém os três primeiros valores, amplia alcance para 50 e acrescenta resistência e degrau. Manter. |
| Região obrigatória, descartar ao sair, rejeitar som externo | bind, inside e ensureBounds permitem também região local. Em 84970a7 invocação sem região ficava parada. Hoje o ovo participa da IA e comparisonPreview preserva a exibição inerte. |
| Cegueira, ouvir posição fixa por 100 ticks, renovar ao ouvir, sem perseguir coordenada atual invisível | DEAD SILENCE usa 120 ticks, prioridade e acessibilidade. Normal usa visão com linha livre e memória de 400 ticks. A conversão por região não atribui o fluxo acústico ao corpo convertido. A exclusividade normalmente impede a sobreposição. Vincular a audição à criação do corpo do evento. |
| Olhar para o ponto a 20 graus, parar a 0,9 bloco, correr além de 4, multiplicadores 0,82 e 1,25, rota a cada 10 ticks | Normal olha a 25 graus e busca local a 1,1. Mantêm-se busca acústica móvel, rotas parciais, recuperação, passo de 1 bloco e velocidades 2/3,5/8,5. |
| Sem evidência, parar e sair da corrida | A patrulha contínua substitui a espera. A atenção de 100 ticks pode divergir da evidência. Fazer a evidência decidir quando encerrar a busca. |
| Contato durante investigação, caixa +0,22, jogador vivo em sobrevivência ou aventura, dano 4, intervalo 25 | Manter elegibilidade, validação física e luz. V9.7 usa impacto 13/32 e intervalo mínimo 36. No legado acústico beginSwipe não chega a resolveStrike. Recuperar contato validado. |
| GeckoLib em 84970a7, transição 4, andar e correr, investigar parado, escutar 68 de 164 ticks, idle, ataque acionado por contato | V9.7 usa movimento real e swipe autoral. Escuta e investigação caem em IDLE. Recuperar gestos na cabeça sem carregar faixas do esqueleto antigo. |
| Sem transformação, luz adaptativa, patrulha noturna ou observação ereta na origem | Preservar extensões. A transformação legada continua separada da apresentação ereta V9.7. |

Comparação por inspeção do fluxo de servidor e cliente. A presença de métodos não comprova execução no jogo.

## Revisão e validação

- A criação em BlackoutEvents.spawn ativa o modo acústico junto com a introdução. Apenas o corpo do evento recebe acousticNoise e acousticVoice. Removida a conversão por coordenada. O evento normal cria um V9.7, portanto a correção de contato legado é defensiva e não muda a seleção do modelo.
- PursuerAttention.decideNormal conserva a reação visual de cinco ticks, deixa o som completar a reação já iniciada e encerra a investigação quando a evidência expira. A atualização visual repetida no mesmo tick foi eliminada.
- A cabeça do V9.7 usa inclinação procedural durante repouso e investigação. A cadência vem de 84970a7. A curva é nova. Os arquivos originais de animação não estão no checkout.
- NightVisibilityTest ainda esperava 800 ticks. O commit 9798c4c e TRUE-DARKNESS-30S-DREAD-AUDIO.md documentam a mudança para 600. Atualizada apenas a expectativa do teste.

## Verificação pendente no Fabric

1. Em espaço livre e sob teto baixo, observar patrulha, elevação e interrupção por passo. Verificar a escuta parada e a ausência de sobreposição no swipe.
2. Interromper a linha de visão, mudar de direção em silêncio e confirmar busca na última amostra. Após 400 ticks sem evidência, verificar retorno à patrulha.
3. Em DEAD SILENCE, alternar silêncio e emissões de duas fontes. Sair da área do golpe antes do impacto e confirmar ausência de dano. Verificar que a introdução e o fim do evento não deixam outro corpo ativo.
4. Acionar repulsão durante a preparação de ataque e validar cancelamento, dissolução e ausência de dano residual. Repetir em patrulha noturna para confirmar que o comportamento ambiental permanece independente da iluminação.

## Resultado automatizado

Com JDK 25 e alvo Java 21, compileJava passou e `bash gradlew test -x processResources --no-configuration-cache` executou 232 testes em 60 classes, sem falhas ou testes ignorados. A execução padrão parou em verifyPursuerAssets por ausência do pacote V5.1. Também faltam recursos V9.7 e o áudio local. Os testes não cobrem renderização, colisão nem execução no Minecraft.

## Segunda etapa • integração do V9.7

A primeira etapa ficou preservada em `backup/pursuer-ca1b299`. A versão de entrada está em `backup/pursuer-c70fbcb`. Ambos os backups locais têm bundles verificados. A tabela acima cobre o comportamento original da entidade. As seções seguintes descrevem os sistemas posteriores. Não há tag V1 inequívoca. A comparação não comprova equivalência visual entre os esqueletos.

### Decisões de comportamento

| Situação | Resposta implementada | Como verificar |
|---|---|---|
| Patrulha sem indício | Caminhada entre pontos alcançáveis, com postura ereta apenas quando há espaço. Rebaixa se perder chão ou folga. | Testar em túneis, clareira e degraus de um bloco. |
| Som e visão comuns | Som inicia reação de quatro ticks, visão de cinco. A cabeça acompanha a direção limitada a 65°. Ouvir uma identidade não concede rastreamento visual. | Emitir um passo atrás e fora do alcance periférico próximo. Repetir atrás de parede. |
| Perda de visão | Investigar a última amostra por até 400 ticks sem renovação. Ao chegar, explorar ao redor. | Mudar de direção em silêncio atrás de cobertura. |
| Rota travada | Após oito ticks com deslocamento inferior a 0,02 bloco, abandonar a rota. Durante 40 ticks evitar o nó bloqueado no início das alternativas de patrulha. | Obstruir a passagem e deixar uma saída lateral. |
| Combate | Virar até 30° por tick antes do golpe. Validar a caixa mais próxima, distância horizontal de até três blocos, altura e raio livre. No impacto revalidar contato, direção, luz e identidade. | Esquivar ou fechar porta durante o clipe. A luz e o rugido terminal cancelam o golpe pendente. |
| Reação à luz | Uma rota válida libera a busca. Falhas para o mesmo destino têm intervalo de quatro ticks. Saída após o tempo configurado sem evidência ou o dobro com evidência inalcançável. | Com padrão de 400 ticks observar os limites de 20 e 40 segundos de espera e testar remoção da luz. |
| Retirada | Dois fracassos em fugir da luz excessiva ou imersão em lava levam ao rugido e saída. | Confirmar término, partículas e liberação da vaga. Código inativo de apagar tochas removido conforme PURSUER-CORNERED-EXIT.md. |
| NIGHT STALKER | Órbita furtiva independente da luz com observações de 30 a 60 ticks, intervalo de 100 a 180 ticks e distância de 7 a 15 blocos. Sem aquisição de alvo, voz ou combate. | Verificar a noite em áreas claras, casa fechada, mata e amanhecer. |
| OMNIPRESENCE | Mantém contexto abstrato quando não há espaço. Limite de 12 consultas de rota por tentativa de manifestação e seis para escolher pontos de órbita antes da alternativa local. | Bloquear todos os espaços válidos e depois sair para uma área aberta. |
| TRUE DARKNESS | O corpo ambiental não zera a exposição da caverna. A transição para luz funcional de nível 4 ou mais entre 400 e 599 ticks pode disparar LIGHT REPEL. Aos 600 ticks, uma manifestação de caverna válida assume a vaga. | Testar luz colocada, empunhada e largada. A superfície conserva o contador separado e não transforma a patrulha em caçada. |
| DEAD SILENCE | Seleção por prioridade de som e rota, sem bônus por identidade de jogador. Revalidar fontes estacionárias a cada segundo quando há nova emissão. Navegar até a amostra. Consultar o emissor para contato local somente com som recente, sem recarga e a até seis blocos da amostra. | Comparar jogador e mob, inclusive após o emissor sair em silêncio. Verificar posição no impacto e busca sem fonte física. |

A faixa de seis blocos limita a consulta ao emissor. O alcance efetivo do golpe continua menor. A validação no impacto usa a amostra que iniciou o golpe. O modo acústico legado ganhou contato físico direto, mas o evento padrão sempre instancia V9.7. Não há seletor de legado no evento natural.

### Apresentação e ciclo de vida

- O controlador usa os clipes autorais de repouso, caminhada, corrida, furtividade, postura ereta, rugido, repulsão e ataque. A escuta e investigação usam ajustes da cabeça sobre o repouso. Não foram gerados modelos nem clipes substitutos. A transformação V9.7 conserva a passagem da postura ereta para a pele do jogador. A transformação original permanece no modelo legado.
- O importador confere os ossos dos clipes usados mesmo com marcadores já presentes. Walk dura 2,12 s, Run 0,88 s e Attack Swipe 1,6 s. O dano é programado para o tick 13 de 32, seguido de quatro ticks de recuperação após o clipe. O alinhamento visual depende do teste no cliente.
- O rugido inicial usa 75 ticks de introdução. Permanecem a fumaça, a névoa limitada a 11 blocos na intensidade total, o ganho ambiental de 1,55 e o medidor vertical. A voz continua sujeita às permissões existentes. Os diagnósticos não solicitam nem gravam voz.
- A inicialização do controlador precede a carga de entidades. Uma sessão substituída com o mesmo UUID deixa de manter o corpo anterior. O evento encerra ao perder a posse do corpo. Pacotes de término de outro encontro são ignorados. O áudio mantém somente o último UUID de repulsão.
- A forma humanoide pode assumir a vaga de uma ronda após validar sua posição. Comparações inertes continuam separadas. O tamanho de cada modelo é ajustado antes de verificar colisões. As prévias manuais são temporárias.

### Validação automatizada final

JDK 25, alvo Java 21, Fabric Loom 1.19.7. As linhas abaixo substituem o resultado parcial de 232 testes.

| Execução | Resultado |
|---|---|
| `bash gradlew build --continue --no-configuration-cache` | Java compilado. Falharam verifyPursuerAssets e wtyUpdatePursuerAnimations. Não foi produzido um JAR final validado. |
| `bash gradlew test -x processResources --no-configuration-cache` | 238 testes em 61 classes, zero falhas, erros ou ignorados. Inclui os dez testes novos de PursuerTransitionsTest e PursuerOverhaulTest. |
| Importador em projeto temporário com JSON sintético | Importação bem-sucedida. A segunda execução manteve o SHA-256. Ao remover idle, a verificação falhou mesmo com marcadores. |
| `git diff --check` | Sem erros de formatação de espaços. |

Os testes exercitam regras, incluindo todos os pontos da janela de repulsão, limites de altura e direção, instante de impacto, tempo de investigação, observação e retirada. Não simulam o mundo, o traçado de colisão, o renderizador nem um servidor com jogadores. Não houve medição de FPS, TPS ou memória em sessão longa.

### Arquivos necessários para concluir

1. Restaurar o pacote original `REBORN_Pursuer_Transformation_Assets.zip` com os recursos de legado V5.1.
2. Instalar o pacote V9.7 Walk + Attack pelo script `scripts/install-pursuer-v9.ps1`. Fornecer o clipe autoral Run de 0,88 s em `-PwtyPursuerAnimationDir=<pasta>` se a instalação não contiver seu marcador válido.
3. Para validar o áudio, disponibilizar `REBORN_Darkness_Adaptive_Audio_V4.zip` em `-PwtyAudioPack=<arquivo>`. A ausência do áudio gerou aviso separado.
4. Reexecutar o build padrão com recursos e abrir cliente e servidor de teste. Não substituir os arquivos originais por dados de teste.

### Checklist de validação no jogo

Usar operador nível 2 em mundo de teste. Executar em sobrevivência para os testes de alvo. Os comandos recusam ações incompatíveis com o estado, espaço ou visibilidade. Os diagnósticos com efeito alteram a IA real. O golpe pode causar dano.

- [ ] `/wtydark stop` encerra o encontro e pausa as tentativas automáticas de Omnipresence por dez segundos. `/wtydark status` mostra exposição e luz. `/wtydark ai status` mostra modo, evidência e idade, rota, bloqueio e ticks de ataque restantes.
- [ ] `/wtydark spawn`, depois `/wtydark ai patrol` para três segundos de patrulha sem aquisição e `/wtydark ai stand` para postura ereta com espaço. Repetir em desníveis, folhas, portas e corredores estreitos.
- [ ] `/wtydark ai noise` emite uma amostra sintética sem identidade na posição do operador. Usar fora de vista. `/wtydark ai route` consulta a possibilidade de alcançar esse ponto. `/wtydark ai search` usa a última evidência após perder contato.
- [ ] `/wtydark ai sight` com visão livre. Conferir aquisição, corrida, perda e retomada. `/wtydark ai swipe` de frente e em alcance. Repetir com esquiva, barreira, luz e mudança de altura.
- [ ] À noite, `/wtydark ai night` e `/wtydark ai observe` na faixa de órbita com visão livre. Conferir ausência de dano, furtividade, retorno à ronda, transição para caverna e `/wtypresence watcher` em terreno adequado.
- [ ] `/wtydark repel` verifica a apresentação. Separadamente, testar a transição natural com luz antes e depois de 20 s e ao completar 30 s. Observar repulsão comum, escura, compacta, dissolução e áudio único.
- [ ] `/wtydark blackout` e `/wtydark dead_silence` em sessões separadas. Validar introdução, HUD, névoa, término e os sons de jogo com voz desativada. Repetir com consentimento e revogação. Conferir que uma fonte sintética sem corpo não recebe golpe.
- [ ] `/wtydark compare`, `/wtydark spawn_legacy`, `/wtydark transform` e `/wtydark transform_legacy` entre paradas. Conferir escala, olhos, pele, transições, som e recarga de recursos.
- [ ] Com dois clientes, alternar dono, reconectar, trocar dimensão, descarregar chunks, reiniciar o mundo e confirmar uma única identidade ativa, ausência de HUD residual e restauração da iluminação.
