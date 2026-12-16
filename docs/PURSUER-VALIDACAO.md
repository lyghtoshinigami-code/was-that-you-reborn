# Pursuer V10 — auditoria e validação física

Na bateria comparável, **8 de 20 rotas** chegaram ao destino na revisão original e **20 de 20** chegaram depois das alterações. A versão revisada também completou as 80 provas de variação. As provas usaram o servidor Minecraft 1.21.1 com Fabric GameTest, um corpo real por vez, terreno montado e uma pista sonora por percurso. O cliente gráfico e a distribuição completa ainda dependem dos pacotes externos.

[Como executar o laboratório](pursuer-lab/README.md) · [Comparação por rota](pursuer-lab/comparacao.csv) · [Outras oito seeds](pursuer-lab/extra.csv)

## Escopo e proteção do projeto

A base é `pursuer-predatory-intelligence` em `3cf7b94c515133a1ecb932f00954128d08a83f6b`. A revisão está em `pursuer-definitive-overhaul`. O checkout começou limpo. Foi criado e verificado um bundle Git completo dos refs disponíveis antes das alterações. A tag remota `backup/pursuer-3cf7b94` aponta para o estado original. A branch de backup anterior permanece em `41d54fc`. O histórico relevante inclui os contatos da mandíbula em `559db5c`, o volume de navegação em `c11ea26`, as cavernas em `d053ffd`, a exploração em `0fcb032`, a persistência em `41d54fc` e a [primeira revisão](PURSUER-DEFINITIVE-OVERHAUL.md) em `3cf7b94`.

O diff de `src/main/resources/assets` está vazio. O único recurso de produção alterado é a lista de mixins do cliente, que registra o ajuste de reprodução de som. O conjunto de testes tem um marcador próprio para selecionar a lógica V10 sem tocar nos arquivos de produção. Foram preservados o corpo de **1,99 × 4,99 blocos**, o degrau de um bloco do modelo e os limites de caminhada, corrida e espreita de 3,5, 6,8 e 2 blocos/s. São tetos de deslocamento. A velocidade efetiva também depende de atrito, aceleração, curvas e contato com o solo. A planície levou em média 216 ticks nas duas versões.

## Diagnóstico e mudanças

### Quem move o corpo

Antes, calcular um caminho podia reutilizar uma patrulha ativa ou alterar o destino que o mecanismo nativo tentaria recalcular. O avanço por proximidade podia pular a entrada de um corredor ou a aterrissagem. Um temporizador paralelo podia cancelar a rota enquanto o observador de progresso ainda a avaliava.

- `ListeningEntity` continua decidindo a intenção. `PursuerMotionPolicy.driver` escolhe um único controle por tick. Poses bloqueantes têm prioridade. Em seguida vêm fluidos com controle nativo, descida já iniciada, caminho ativo, aproximação direta e espera. A submissão de caminhos ocorre em `followRoute`.
- `PursuerGroundNavigation` executa tanto o plano nativo quanto o local. Uma sondagem não toma posse do caminho ativo. O executor mantém o nó de aterrissagem durante a queda. Só encurta uma curva plana depois de conferir a varredura, o suporte, as entidades sólidas e a luz. Os nós retos restantes permitem reavaliar o trecho depois da esquina.
- `PursuerRoutePolicy.Progress` acompanha avanço físico. Uma troca de caminho por si só não reinicia o prazo de progresso. A revalidação examina os dois trechos seguintes. Uma tentativa de atualizar um alvo pouco deslocado pode falhar sem destruir um caminho útil.
- A aproximação direta exige visão atual, piso contínuo, altura compatível e faixa livre. A orientação usa a menor diferença angular. O movimento de um caminho segue a direção do próximo nó, limitado pela magnitude do deslocamento horizontal já produzido e pelo teto da marcha. O deslocamento final passa pela resolução normal de colisões do Minecraft.

### Volume, terreno e rotas

Amostras isoladas de um ponto e coordenadas inteiras confundiam lajes, quinas e apoios parciais. Uma caixa retangular envolvendo uma diagonal inteira também pode incluir um tronco que o corpo não toca. `PursuerTerrain` usa a caixa efetiva deslocada até a postura de teste, a superfície sob a largura do corpo e as formas de colisão dos blocos. Em diagonal, testa a linha dos pés contra os componentes da forma expandidos pelo tamanho da criatura. Uma subida exige espaço sobre a saída. Uma descida exige espaço na coluna de pouso. O limite de descida ordinária continua em três blocos. A vegetação é avaliada pela colisão que oferece.

O planejamento local antes examinava pouca profundidade para alcançar um desvio longo. `PursuerExplorer` agora usa A* ponderado para um objetivo conhecido, com limite de 192 expansões e profundidade 64. A exploração livre continua com profundidade 16. A heurística serve à escolha de uma rota útil sob orçamento e pode produzir trajetos subótimos. `PursuerLocalNavigator` reutiliza apoios válidos dentro de uma busca, admite que o primeiro passo se afaste do objetivo e tenta o plano local antes de multiplicar sondagens alternativas. O planejamento só inspeciona blocos carregados.

Um barco pode obstruir o trajeto, enquanto vacas continuam sujeitas ao empurrão normal do jogo. A forma de colisão de uma entidade é uma restrição transitória. Ela pode invalidar a rota, sem aumentar a penalidade de terreno gravada no mundo.

### Aprendizado e evidência

`PursuerSpatialMemory` e `PursuerSpatialStore` guardam visitas e transições por dimensão. O registro exige contato real perto do centro, continuidade e posições compatíveis. A amostragem liga a saída ao pouso confirmado e evita inventar uma subida inversa de três blocos. Deslocamentos descontínuos, fluidos e poses especiais suspendem a observação. Uma obstrução física próxima pode custar mais na próxima busca. Luz, limites territoriais, chunks indisponíveis e entidades móveis não viram paredes persistentes.

Após 12 ticks uma aresta penalizada pode ser inspecionada outra vez. O custo continua penalizado até haver travessia ou decaimento. O conhecimento é limitado a 4.096 visitas e 8.192 transições. O esquema NBT existente continua válido. Não há coordenadas de jogadores nesse armazenamento. Os dados de curto prazo da perseguição pertencem a `PursuerTargetMemory`. A prova de persistência grava o mundo e reabre os dados com outra instância de `DimensionDataStorage`, comparando visitas e transições.

### Estados, percepção e apresentação

| Interação | Regra aplicada ou preservada |
| --- | --- |
| Patrulha, observação e recuperação | A ausência de pista devolve a iniciativa à patrulha. A aproximação de uma pista usa sua posição registrada. A recuperação preserva o objetivo quando há rota útil. |
| DARKNESS e visão | `PursuerSensors` e `PursuerPerception` usam 25 blocos, elegibilidade, direção de aquisição e linha de visão. A continuidade visual exige amostra visual recente. Ao perder a visão, a última posição sustenta a investigação. A reaquisição volta a exigir o teste de aquisição. |
| Investigação e Stand Up | `PursuerAttention` conserva a reação inicial. Amostras próximas renovam a evidência sem reiniciar a busca. A audição ordinária alcança 50 blocos e o estágio de escuta dobra o alcance até 100. Uma amostra distante aceita pode recentralizar o território comum de 64 blocos. O evento acústico mantém seus limites. A visão pode interromper a escuta. |
| NIGHT STALKER | A encenação noturna usa o dono como referência de órbita, sem adquirir alvo de combate. O amanhecer encerra a presença. |
| DEAD SILENCE | Só pistas acústicas elegíveis entram na seleção por intensidade, distância e alcançabilidade. O próprio Pursuer e a introdução não alimentam a fila. A evidência expira, e um golpe acústico depende de amostra recente e de contato válido. |
| BLACKOUT, luz e retirada | A máscara do evento, a fonte carregada ou largada e a luz propagada são avaliadas no servidor. A validação particiona o trecho ao cruzar faces de voxels, inclusive nos cantos. Exposição, retirada, rugido e repulsão conservam prioridade sobre a perseguição. |
| Combate | O contato é reavaliado no instante do impacto da animação. A prova em Survival desloca o jogador para fora de alcance durante o golpe e confere a vida. |
| Simple Voice Chat | O evento normal consulta a manifestação ativa. As faixas de voz continuam em 10, 20, 35 e 50 blocos antes do multiplicador de escuta. Os testes dos callbacks usam PCM sintético e verificam consentimento explícito, exclusão de grupos, revogação, desconexão e limpeza. Nenhuma nova permissão foi introduzida. |
| Passos, pose e mandíbula | O cliente usa deslocamento, contato com o solo e relógio do clipe GeckoLib. Marcadores de passo têm preferência. Sem marcadores, a cadência estima dois contatos por ciclo. Com o relógio parado fora de câmera, usa o intervalo físico. Retomar a marcha cancela a parada brusca. A extração da mandíbula considera o fechamento na passagem entre ciclos e limita os cursores a 32. |

## Provas físicas antes e depois

Para cada tentativa, o laboratório reconstrói a arena e limpa a memória do cenário anterior. Uma única chamada de audição fornece a posição. A chegada exige apoio no solo, distância horizontal de até 2,8 blocos, diferença vertical de até 1,6 e raio livre até a pista. O limite é de 380 ticks. A duração das tentativas incompletas inclui os ticks até esse limite. As seeds comparadas foram 17 e 83.

| Arena | Chegadas antes | Chegadas depois | Ticks médios antes | Ticks médios depois |
| --- | ---: | ---: | ---: | ---: |
| Planície | 2/2 | 2/2 | 216 | 216 |
| Jungle densa com troncos, copa, vinhas e samambaias | 1/2 | 2/2 | 372 | 283,5 |
| Floresta irregular com lajes e terra | 0/2 | 2/2 | 380 | 224 |
| Caverna vertical com escada | 2/2 | 2/2 | 281 | 236 |
| Caverna sinuosa com teto justo | 0/2 | 2/2 | 380 | 316,5 |
| Plataforma com descida de três blocos | 0/2 | 2/2 | 380 | 226 |
| Labirinto com aberturas enganosas | 0/2 | 2/2 | 380 | 349 |
| Desvio saindo de um U | 0/2 | 2/2 | 380 | 331,5 |
| Luz parcial de lanternas do mar | 1/2 | 2/2 | 318,5 | 271 |
| Animais em movimento | 2/2 | 2/2 | 216 | 216 |

| Medida nas 20 tentativas | Base | Revisão |
| --- | ---: | ---: |
| Chegadas | 8/20 (40%) | 20/20 (100%) |
| Ticks da entidade | 6.607 | 5.339 |
| Distância acumulada em blocos | 353,68 | 491,98 |
| Ticks quase imóveis por tentativa | 130,35 | 1,90 |
| Maior pausa em ticks | 323 | 6 |
| Episódios de travamento | 23 | 0 |
| Episódios com movimento retomado | 17, em 587 ticks somados | Não houve episódio |
| Retornos a células já ocupadas | 28 | 0 |
| Chamadas de criação de rota nativa | 1.771 | 22 |
| Pedidos ao planejador local | 113 | 6 |
| Iteradores de colisão de blocos | 393.999 | 90.058 |
| Iteradores por tick | 59,63 | 16,87 |
| Amostras de luz calculadas | 174.940 | 159.484 |
| Amostras por tick | 26,48 | 29,87 |
| Tempo médio ponderado por tick | 798,7 µs | 603,2 µs |
| Mediana dos p95 individuais das rotas | 883,4 µs | 912,1 µs |

A pausa é uma aproximação de inatividade. Conta deslocamento inferior a 0,01 bloco por tick fora de reação inicial, Stand Up, golpe, rugido e repulsão. Pode incluir a orientação inicial de uma curva. Uma sequência de 30 ticks conta um travamento. Na base, os 17 episódios seguidos de deslocamento duraram em média 34,5 ticks. Os outros seis não tiveram retomada medida. Um retorno exige sair e voltar ao mesmo bloco 3D. Um retorno pode ser necessário em outra topologia.

O custo cobre o tempo de parede de todo o tick da entidade, incluindo física nativa, instrumentação, aquecimento da JVM e eventuais pausas do sistema. A mediana dos p95 por tentativa não representa o p95 global. A checagem mais fina das quinas elevou as amostras de luz por tick. O número total caiu porque as rotas terminaram antes. A coluna `block_queries` conta iteradores `BlockCollisions` abertos durante o tick, enquanto `clear_calls` conta chamadas de um auxiliar específico. Nenhuma dessas medidas conta cada interseção individual.

A bateria adicional usou 3, 5, 11, 27, 49, 101, 302 e 507. Houve **80/80 chegadas**, 21.393 ticks de entidade, 1.973,20 blocos acumulados, 2,10 ticks quase imóveis por tentativa, pausa máxima de seis ticks e zero travamentos ou retornos. O tempo médio foi de 230,7 µs por tick nesse processo mais longo. Essas 80 provas só foram rodadas na versão revisada.

## Falhas encontradas durante o desenvolvimento

1. A montagem inicial da caverna alta deixava menos espaço que a própria criatura. A altura foi corrigida antes da coleta da referência. O laboratório aborta a prova se a entidade nascer com dimensões diferentes ou em colisão.
2. A primeira revisão física alcançou 16/20. O rastreio mostrou um canto entrando em luz proibida entre duas amostras admissíveis. A divisão nas fronteiras dos voxels levou a 18/20.
3. O atalho ao longo dos trechos retos tirava oportunidades de alinhar o corpo depois da parede. Preservar os nós retos e validar os atalhos nas curvas levou a 20/20. A bateria foi repetida depois das mudanças em entidades e iluminação.
4. O jogador simulado padrão da versão 1.21.1 se identifica como criativo. A prova de visão passou a usar um `ServerPlayer` em Survival com canal local. Uma primeira montagem da prova do barco também modificava a fila de ações enquanto o GameTest a iterava. A programação foi transferida para um único observador de ticks.
5. A medição com Flight Recorder identificou alocações repetidas de referências de método, vetores, arrays e posições na consulta de luz. O cache passou a usar a coordenada compactada, com até 4.096 blocos por tick. A listagem de itens emissores é compartilhada por seção durante o tick, com limite de 64 seções. As verificações de máscara, distância e oclusão permanecem por ponto.

## Patrulha prolongada e perfil

O servidor de testes executou duas patrulhas de 36.000 ticks em terreno com troncos. Isso equivale a 30 minutos de jogo a 20 TPS. O GameTest roda acelerado. O tempo real da prova foi menor. Em ambas, a criatura percorreu 3.177,55 blocos, a maior pausa foi de cinco ticks e a memória terminou com 320 células e 434 transições. Uma rodada anterior de 24.000 ticks percorreu 2.128,93 blocos com a mesma pausa máxima.

| Medida da patrulha de 36.000 ticks | Antes de otimizar o cache | Depois |
| --- | ---: | ---: |
| Tempo médio por tick da entidade | 253,3 µs | 220,4 µs |
| p95 | 580,3 µs | 472,2 µs |
| p99 | 3.298,5 µs | 2.713,8 µs |
| Ticks da entidade acima de 50 ms | 2 | 3 |
| Tempo médio de servidor informado ao fim da prova | 0,37 ms | 0,77 ms |
| Heap ocupado no instante da leitura | 247 MiB | 420 MiB |

Os [resumos do Flight Recorder](pursuer-lab/perfis.txt) abrangem as execuções de integração completas, com uma prova adicional de folga na segunda. O peso estimado das alocações associadas à pilha de `ListeningEntity.tick` caiu de 1,88 para 1,38 GB. Esse volume é cumulativo. A ocupação do heap é uma leitura pontual de toda a JVM, sujeita ao ciclo de coleta. A maior pausa de GC da JVM passou de 76,2 para 85,8 ms. Não foi isolada a causa de cada pico. A queda na média não garante 20 TPS estáveis em Survival, especialmente com muitos jogadores, chunks sendo gerados ou outros mods. As verificações de volume e o movimento nativo ainda aparecem entre os custos mais frequentes.

## Sincronização de áudio

O início audível das quatro variantes de mandíbula ficava de 88,3 a 143,0 ms depois do disparo. Nas quatro variantes de passo em pedra, de 37,3 a 43,0 ms. Os números usam o primeiro ponto do PCM de 16 bits com magnitude a partir de 328, aproximadamente −40 dBFS.

O cliente ajusta a posição inicial do buffer na primeira decodificação de cada uma dessas oito variantes. A leitura mantém 4 ms antes da primeira amostra com magnitude de pelo menos 32 e conserva o restante dos bytes. Só atua em PCM mono de 48 kHz, 16 bits, com início silencioso entre 20 e 160 ms e duração restante suficiente. Os OGG, o sorteio da variante, a origem espacial e o instante de disparo do evento foram preservados. A análise com o decodificador JOrbis do Minecraft mediu **5,3 a 6,8 ms** até o limiar na mandíbula e **5,9 a 10,3 ms** nos passos. Esses valores medem o conteúdo do buffer. A latência do dispositivo e o alinhamento visual com os clipes reais ainda exigem validação no cliente gráfico.

## Verificações e limitações

| Verificação | Resultado |
| --- | --- |
| Compilação Java e JUnit | 298 aprovados, nenhuma falha, um pulado entre 299. `PursuerContactAssetsTest.installedV10` exige o pacote V10. Na base foram 282 aprovados e um pulado. |
| GameTest Fabric | 8/8 na rodada com perfil e 8/8 na rodada final, que repetiu as 20 rotas após a integração de áudio. Navegação, visão e contato, audição, mudança de terreno, folga, barco, iluminação e patrulha persistente. |
| Limites físicos | O corredor 2 × 5 foi aceito. Uma célula de largura, um canto com quatro de altura, queda de quatro e queda de três com teto sobre o pouso foram rejeitados. |
| Sensores no servidor | A visão aceitou 25 e rejeitou 25,01 blocos. A audição aceitou 50 e rejeitou 50,01. Stand Up aceitou 100 e rejeitou 100,01. Um passo agachado não iniciou uma investigação. |
| Cliente Fabric sem janela | 8/8 buffers no carregador do cliente, com controle pelo mesmo arquivo em outro namespace. Os bytes restantes, a reutilização e a invalidação do cache passaram. |
| Voz | 37 testes Python aprovados. Os testes Java exercitaram os callbacks da API 2.6.0 com sinais sintéticos. O plugin do Simple Voice Chat foi registrado no servidor de testes. |
| Simulação de grafo | 0/100 e 16.265 expansões antes, 100/100 e 2.367 expansões depois. Os alvos estão além da profundidade antiga por construção. A prova física é a tabela de arenas. |
| Empacotamento isolado | `build` com exclusões passou. Os JARs foram inspecionados e não incluem classes do laboratório nem seu marcador V10. Esses artefatos não são distribuíveis. |
| Compilação integral | Falhou antes e depois em `verifyPursuerAssets`. Estão ausentes geometria, animação, textura, textura emissiva e `transformation_cues.json` do pacote V5.1. A verificação obrigatória permanece ativa. |

Também faltam no checkout os pacotes externos V9.7 e V10 completos e o pacote de atmosfera de áudio V4. Os oito OGG de contato citados estão no repositório. Não foi iniciado um cliente gráfico com a arte final, nem uma sessão multiplayer com microfone. A consulta externa de chave pública Yggdrasil falhou no servidor de teste. O jogador Survival de prova usa um canal local, sem autenticação remota. As arenas têm terreno controlado. Não houve exploração comparativa de biomas gerados naturalmente nem prova de estabilidade em servidor público. O teste de persistência reabre o armazenamento em disco no mesmo processo. Uma reinicialização completa de servidor com jogadores conectados continua pendente.
