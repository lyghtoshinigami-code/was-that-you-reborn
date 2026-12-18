# Pursuer V10 • contato das mãos

## Integração

A base `pursuer-predatory-intelligence` usa o marcador `pursuer/v10_animation.marker` e os caminhos `pursuer_v9.geo.json` e `pursuer_v9.animation.json` para a biblioteca mesclada pelo importador. O slot separado do V10 4.5H pertence a outra branch.

O controlador `presence` original não selecionava os três clipes de contato. O controlador estendido conserva o relógio ajustado do GeckoLib e a prioridade das poses existentes. Os seguintes gatilhos visuais são valores iniciais para revisão em jogo.

| Clipe | Gatilho |
|---|---|
| Stumble | Aterrissagem após queda de pelo menos 1,25 bloco |
| Predatory Turn | Mudança de orientação corporal de pelo menos 65° em até 5 ticks |
| Sudden Stop | Passagem direta de corrida para repouso |

Uma corrida ou marcha de perseguição furtiva tem prioridade. O IK só atua durante a reprodução dos três clipes acima. Os arquivos de animação, a navegação, o combate e as dimensões físicas permanecem inalterados.

Na primeira raiz desenhada, o GeckoLib 4.9.2 já avaliou os clipes e o ajuste de cabeça de `PursuerModel`. O renderer remove a transformação da câmera, preserva a escala e a orientação corporal e acrescenta a posição interpolada da entidade em precisão dupla. As correções são aplicadas na pilha de matrizes em torno de cada pivô, inclusive na passagem dos olhos. Os bones compartilhados ficam intactos.

Cada braço usa o mínimo de altura da palma calculado pelos keyframes de toda a cadeia, com amostras intermediárias a cada meio tick. A janela inclui a região baixa contígua ao mínimo, um tick de antecipação e reserva dois ticks finais para soltar. A direção da palma é inferida dos nós dos dedos e da pose mais baixa. Se faltarem articulações do braço, geometria da palma ou uma janela mensurável, o braço mantém a pose original. Trilhas dinâmicas de Molang e escala não uniforme na cadeia também desativam a correção.

A sondagem usa a face superior dos colisores e ignora fluidos. O ponto e a orientação de apoio ficam fixos no mundo. A correção é rejeitada quando exige esticar os segmentos, inverter o cotovelo ou ultrapassar limites articulares. Caixas conservadoras por cubo podem cancelar um apoio perto de uma quina. O cache de terreno dura no máximo um tick e o cálculo é desativado além de 32 blocos.

## Verificação

Com JDK 25 para o Loom e destino Java 21, execute `./gradlew test -x processResources` (ou `bash gradlew test -x processResources` se necessário). Os testes usam colisores do Minecraft, uma cadeia sintética de bones, keyframes carregados pelo GeckoLib e verificações de alcance, orientação, ancoragem e liberação. `PursuerContactAssetsTest.installedV10` só roda quando o marcador do pacote externo existe. Ele imprime as janelas em ticks para cada mão e exige ao menos uma janela por clipe.

Para o teste visual, instale os pacotes base exigidos pelo projeto e a geometria compatível com o V10. Importe os clipes com `./gradlew wtyUpdatePursuerAnimations -PwtyPursuerV10Animation=<arquivo>`. Execute `./gradlew build` e `./gradlew runClient`.

1. Em um mundo de teste com permissões de operador, use `/wtydark compare` e pressione **F8**. O modelo V10 da direita alterna Stumble, Predatory Turn e Sudden Stop. Desativar F8 devolve a comparação ao repouso.
2. Confira a legenda de cada mão, o tick atual e o intervalo. Ciano indica o pulso original, amarelo a superfície, verde a âncora, azul o alcance máximo e rosa a direção do cotovelo.
3. Varie o terreno sob uma mão de cada vez, mantendo o corpo parado. Use pedra, laje inferior, os dois degraus de uma escada, uma borda e um vão profundo. Observe se a mão oposta mantém o apoio. Retire o bloco durante PLANTED e confira RELEASING e o retorno à pose original.
4. Use `/wtydark stop` para encerrar. Observe uma entidade em movimento, em especial o giro do tronco, os dedos perto de quinas e a retomada do Feral Sprint. O marcador verde deve permanecer imóvel enquanto o estado for PLANTED.

A validação sintética não comprova o aspecto visual do modelo instalado. Confira em jogo a orientação das palmas, os limites dos dedos, a escala e os gatilhos antes de aprovar a versão.
