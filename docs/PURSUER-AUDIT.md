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
