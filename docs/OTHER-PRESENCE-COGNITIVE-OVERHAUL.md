# The Other Presence — revisão cognitiva do treinamento solo

**Resultado verificado.** O código Java compila e 437 testes passaram, incluindo os 406 da base. O cliente Java obteve e validou uma proposta do Qwen local. O build completo continua bloqueado pelos recursos originais do Pursuer. Ainda falta validar a entidade em um mundo Minecraft.

| Referência | Versão |
|---|---|
| Base preservada | [other-presence-foundation em 229129f](https://github.com/lyghtoshinigami-code/was-that-you-reborn/tree/229129f027c64552b98dceacc94c7ff3dfd7f2fd) |
| Branch de trabalho | `other-presence-cognitive-overhaul` |
| Código medido | `3a6e23d6420ca8f6af89d82bc8b15caa1fdaa6b6` |
| Destino | Minecraft 1.21.1, Fabric, Java 21 |

Antes da edição, foi criado um backup local do histórico completo em Git bundle com a referência `backup/other-presence-foundation-229129f`. A verificação com `git bundle verify` passou. O commit da base também permanece acessível no GitHub. Para abrir a versão anterior em outra pasta, use `git worktree add --detach ../presence-base 229129f027c64552b98dceacc94c7ff3dfd7f2fd`.

## Auditoria e decisões

A revisão da base acompanhou o caminho de cada decisão até o executor. Os problemas abaixo foram identificados por inspeção. A seção de testes delimita as confirmações experimentais.

| Componente auditado | Problema ou risco identificado | Tratamento |
|---|---|---|
| DPS | A escolha especial de mineração podia ignorar o intervalo de nova tentativa. Oportunidades voltavam a ser calculadas antes da execução. | A viabilidade elimina candidatos antes da classificação. O corpo usa a mesma escolha que avaliou. |
| PresencePlayerBrain | Havia uma seleção aleatória antiga e prazos que continuavam correndo durante interrupções. | Retirada da seleção sem uso. Suspensão idempotente e extensão dos prazos pelo tempo efetivamente suspenso. |
| PresenceStrategy | Uma segunda sequência de tarefas podia divergir da estratégia de longo prazo. | Mantém a classificação do equipamento, a necessidade de ferro e a preferência de altitude. |
| PresenceIronPlan | Uma instrução genérica de fabricação não identificava o item que bloqueava o progresso. | Uma única resolução de dependências cobre a primeira ferramenta, luz, estação, fundição e fabricação de equipamento de ferro. |
| PresenceSurvival | Outras receitas podiam consumir os insumos do plano. Lotes grandes podiam ficar sem combustível. | Receita e produto específicos, lote conservador com combustível curto e retomada do trabalho em fornalha própria. |
| PresenceCombatPlanner e PresenceCombatTactics | O fim de uma resposta de sobrevivência podia liberar trabalho comum no mesmo tick. | Mantidas as táticas. O controlador de sobrevivência conserva o tick inteiro e libera o corpo para uma nova arbitragem. |
| PresenceTraversal | Varredura de muitas alturas e colocação de pilares sem o mesmo contrato das demais obras. | Até 96 amostras de travessia por varredura local, com rotação de alturas. Colocação física comum. |
| PresenceTerrainRecovery | A fuga podia abandonar a intenção original e reutilizar progresso de quebra após mudança de bloco. | Suspensão, validação do estado do bloco, do apoio e da ferramenta. |
| PresenceSpatialMemory | A atualização geométrica de um local podia apagar o histórico de falhas. O teste de piso percorria todas as trilhas. | Preserva as falhas ao atualizar a geometria e invalida o índice de pisos por dimensão. |
| PresenceProgressWatch | Alternar entre alvos renovava o prazo de aproximação indefinidamente. | Trocar de alvo atualiza a referência de distância, sem conceder progresso. |
| PresenceTemperament | Um gesto podia concorrer com trabalho físico ou uma expedição. | O estado emocional modula a prioridade. Gestos passam pela arbitragem de atividades livres. |
| PresenceMemory | Faltava relacionar uma intenção ao resultado observável entre sessões. | NBT versionado para intenção e episódios. Os dados anteriores de inventário, habilidades e locais continuam disponíveis. |
| OtherPresenceEntity | Vários caminhos podiam emitir movimento. Quebrar um tronco bastava para contabilizar coleta. | Um despacho de treinamento por tick, retomada por revalidação e conferência de itens adquiridos depois da tentativa de coleta. |

## Fluxo e autoridade

1. O corpo reúne estoque, equipamento utilizável, fome, vida, luz, oportunidades percebidas, permissões e memória do mundo. A altitude sugere áreas de busca. O minério precisa ser percebido e alcançado.
2. `PresenceStrategy` escolhe o objetivo duradouro. `PresenceIronPlan` explica a dependência que o bloqueia. A cadeia representa etapas condicionais. A cada resultado o corpo lê novamente o inventário e as estações.
3. `PresenceCognition` reúne as necessidades. `PresenceDynamicPriority` classifica as opções possíveis por urgência, tempo, risco, experiência, temperamento e continuidade. Só a opção vencedora compromete o executor.
4. `PresenceControl` despacha um controlador por tick. Uma instrução guiada é explícita. No modo livre, sobrevivência e reação podem suspender a tarefa. Travessia, engenharia, recuperação, luz, retorno, coleta, gestos e trabalho têm turnos exclusivos. Caminhos antigos e progresso de quebra precisam ser revalidados.
5. O executor confirma o resultado. `PresenceExperience` associa objetivo, etapa, dimensão, resultado, variação do recurso medido e duração. O corpo consulta esse histórico em decisões posteriores.

Os gatilhos de minério, caverna, escassez, ameaça e travamento têm uma entrada por tipo. Uma observação renovada substitui a anterior. A intensidade decai linearmente, limitada a 40 por sinal e 45 no agregado, com duração máxima de 600 ticks. O DPS preserva a revisão a cada 40 ticks, compromisso mínimo de 50, diferença de 25 pontos e intervalo de 80 entre trocas voluntárias. Esses valores são parâmetros de política sujeitos a calibração em jogo.

### Memória e conhecimento do jogo

| Categoria | Fonte e uso |
|---|---|
| Episódica | Últimos 48 resultados no save, consultas por dimensão. Até quatro experiências da mesma etapa influenciam a escolha entre −12 e +6. |
| Espacial | Até 64 locais com 48 marcos cada e 96 regiões visitadas. Uma rota lembrada pode estar bloqueada. O corpo confere cada trecho. |
| Semântica | Catálogo nativo, receitas do servidor, tags, ferramentas, regras de iluminação, alimentos, maturidade e replantio de culturas, equipamentos e percepção de mobs. |
| Procedural | Habilidades e táticas existentes, tentativas, recuos e resultados de engenharia. Repetidas falhas podem tornar um desvio preferível. |
| Estratégica | Necessidade de equipamento e intenção pendente. Ao reabrir o save, a intenção favorece a continuidade somente se ainda coincidir com o objetivo e a etapa admissível. |

Uma hipótese sobre uma caverna não garante recursos. O corpo pode procurar madeira quando ainda desconhece uma árvore utilizável, explorar outra região após falha, voltar a um local produtivo ou avaliar uma descida. O conhecimento persistido não restaura uma execução física em andamento. A memória episódica também não contém texto do modelo.

### Execução e terreno

- A fabricação usa `RecipeManager`, confere o produto e testa espaço e sobras antes de alterar o inventário. O planejamento usa o custo da próxima peça. A entidade pode recolher ferro parcial, refinar, equipar e reconsiderar o que resta.
- Em cavernas, seis setores distribuem a inspeção de entrada. A exploração marca o retorno e limita a extensão da trilha. Com uma última tocha, pouca vida ou fome crítica, a volta tem precedência sobre sugestões. Tochas de chão e parede exigem a face correta e consomem uma unidade após a colocação.
- O custo local de engenharia considera tempo estimado, material, risco, avanço e tentativas anteriores. O corpo compara desvios, desobstrução, túnel por coluna, degrau, preenchimento, ponte de até três blocos com apoio, pilar e travessia. A execução verifica alcance, orientação, espaço, estado do bloco, fluidos, estabilidade, borda, proteção das trilhas e `mobGriefing` conforme a operação.
- Projetos de casa, estações e madeira de origem conhecida conservam proteção. Não há garantia de reconhecer construções antigas sem procedência ou permissões específicas de outros mods. A engenharia é local e pode esgotar as alternativas.

## Qwen local

`PresenceAdvisor` aceita uma proposta hierárquica de expedição. O modelo pode reordenar as alternativas oferecidas pelo Java e deve preservar a ordem das dependências. Pode sugerir continuar a inspeção ou retornar com carga parcial ou após três trechos sem rendimento. O Java mantém a autoridade para vetar, descartar uma proposta antiga e registrar o motivo para a consulta seguinte.

Exemplo de formato permitido para uma situação que ofereça essas duas opções

```json
{"routes":["TRAIL","CAVE"],"steps":["ORE","REFINE","IRON_PICK"]}
```

Cada habilidade enviada declara finalidade, parâmetros, requisitos, limite, custo estimado em ticks, sucesso e falha. A lista de parâmetros externos é vazia. Coordenadas, quantidades, nomes de itens arbitrários e comandos não são aceitos. O contexto inclui estratégia, prioridades, condições físicas, estoque, equipamento, ambiente, contagens espaciais, temperamento e até quatro resultados recentes. A chave de dimensão e posição fica no Java. O classificador de instruções manuais continua separado e recebe o texto curto que o operador lhe dirige.

- Transporte restrito a `127.0.0.1:11434/api/generate`, sem proxy e sem redirecionamento. O padrão é `qwen3.5:2b`. Use `-Dwty.qwen.planning=false` na JVM do jogo para desativar o planejamento opcional. O mod não instala modelos, não inicia o Ollama e não exige rede externa.
- O cliente monta, envia e interpreta fora do tick. Há um pedido pendente por corpo, intervalo mínimo de 800 ticks, cache de uma situação por 400 ticks e descarte após 600 ticks ou mudança de contexto. O timeout de planejamento é de 30 s. A requisição admite até 12 mil caracteres, a resposta HTTP até 64 KiB e a proposta até 768 caracteres. A janela do modelo é de 2.048 tokens com até 96 na saída.
- Uma consulta lenta pode perder a decisão de entrada. A primeira inspeção leva 25 ticks entre a primeira e a sexta leitura. O Java segue o plano próprio enquanto a resposta não chega. Uma expedição mais longa pode reavaliar uma próxima bifurcação durante o percurso. Uma resposta nunca muda o movimento em curso.
- O escopo é a escolha entre planos nativos de expedição. Não há geração livre de receitas, rotas ou habilidades pelo modelo. A eficácia comparativa das propostas ainda precisa de observação em mundos reais.

## Evidência reproduzível

O Gradle rodou com Temurin 25, com `release 21` e bytecode 65. A suíte também foi executada com o processo de testes explicitamente no OpenJDK 21.0.13. A comparação dos XML por classe e nome preservou todos os casos da base.

| Conjunto | Resultado |
|---|---|
| Base antes das mudanças | 406 testes em 97 classes |
| PresenceProgressionTest | 4 novos testes, incluindo simulação de inventário com débitos lidos dos JSON originais do Minecraft 1.21.1 |
| PresenceCognitionTest | 10 novos testes, incluindo 1.024 combinações de controle, interrupção, replanejamento, efeitos do histórico e 100 mil episódios com leitura e gravação em NBT |
| PresenceExpeditionTest | 7 novos testes de entrada, limites da inspeção, retorno, custos, permissão e materiais |
| PresenceAdvisorTest | 10 novos testes de contrato, bloqueios, indisponibilidade, cache, atraso, cancelamento e limite de resposta |
| Total final | **437 em 101 classes**, zero falhas, erros ou testes ignorados |

A simulação de estoque chegou às três ferramentas e às quatro peças de armadura de ferro. Debitava insumos segundo receitas vanilla, incluindo 32 unidades de ferro. Simulou disponibilidade de troncos, pedra, minério e consumo de luz. Ela não exercita a física, o tempo real da fornalha, as interações com blocos ou a geração de terreno.

### Ensaio com e sem provedor

`PresenceLiveProbe` é um programa manual em `src/test`. O teste usa o cliente de produção com contexto sintético constante e amostragem a cada 50 ms. Foi executado no Java 21 com Ollama 0.40.22 em CPU, limite de dois núcleos e 8 GiB de RAM. O modelo `qwen3.5:2b` tinha digest `0689d44085e06d165161a8a9a1731344278cfb5aade63a3c3dbdb48ab54b130a`. O processo temporário do Ollama foi encerrado depois do ensaio.

| Estado | Primeira devolução ao chamador | Resultado observado |
|---|---:|---|
| Modelo local disponível | 19,748 ms | Proposta aceita após 299 consultas de estado e 15,279 s |
| Serviço parado | 19,433 ms | Caminho nativo imediato e falha da conexão detectada em 274 ms |
| Planejamento desativado | 0,003 ms | Caminho nativo sem pedido HTTP |

São amostras únicas em processos novos, incluindo a inicialização de classes. Não são tempos por tick de um servidor. O modelo manteve a ordem nativa `STAIR, TRAIL`. A mudança de ordem foi exercitada por propostas controladas nos testes. Um ensaio inicial com JSON livre produziu campos inesperados, motivando o esquema fechado e a segunda validação no Java.

### Reprodução e bloqueios

```bash
bash gradlew test --rerun-tasks -x processResources --no-configuration-cache
bash gradlew build --continue --no-configuration-cache
```

O primeiro comando isola compilação e testes Java. O segundo executa o build integral. Na base e na branch nova, o build falhou em `verifyPursuerAssets`, por ausência dos recursos V5.1 de `REBORN_Pursuer_Transformation_Assets.zip`, e em `wtyUpdatePursuerAnimations`, por ausência do [modelo base V9.7](PURSUER-V9-WALK-ATTACK.md). Houve ainda um aviso separado sobre `REBORN_Darkness_Adaptive_Audio_V4.zip`. Nenhuma verificação foi alterada. Não há JAR completo validado.

Para repetir o ensaio opcional, execute a classe `wasthatyou.darkness.events.PresenceLiveProbe` com o classpath de execução de testes. Sem argumentos ela espera uma proposta aceita. Com o Ollama parado, passe `offline`. Para testar a opção desativada, passe `disabled` e a propriedade de JVM indicada acima.

## Validação ainda necessária em jogo

Em cópias descartáveis do mesmo save, após restaurar os recursos e concluir o build, compare a base e a branch em treinamento solo. Registre inventário, posição inicial, sequência de objetivos e dados de `/wtypresence status`.

1. Começar sem itens perto de árvores e pedra. Verificar a coleta efetiva, bancada, picaretas, fornalha, carvão e tochas. Bloquear um drop e conferir a ausência de crédito falso.
2. Entrar em uma caverna, consumir luz, bloquear um marco de saída e reapresentar um trecho já explorado. Verificar a volta com o estoque real, sem atravessar paredes.
3. Repetir com desníveis, teto baixo, material insuficiente, blocos instáveis e `mobGriefing` desativado. Conferir colisões, mira, desgaste e consumo de material.
4. Interromper por fome e ameaça, remover a ferramenta durante a pausa, reabrir o save e trocar de dimensão. Conferir retomada, recusa e isolamento das trilhas.
5. Comparar Ollama ativo, indisponível e desativado. Medir picos de tick, tempo de conclusão, replanejamentos, mortes e expedições úteis em várias sementes.
6. Conferir o treinamento guiado e as manifestações de terror. A alteração está concentrada no treinamento e em utilitários do Other Presence. Não houve edição de arquivos do Pursuer, recursos visuais, animações, voz ou do THE MIND. A equivalência em jogo ainda não foi aferida.
