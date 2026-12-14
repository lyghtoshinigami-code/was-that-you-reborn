# Fase 6 · Auditoria, medições e limites

Execução de 14 de dezembro de 2026 na branch `the-mind-autonomy`. Base `cdd2fd8` de `the-mind-persistence`. Código e testes em `b3ccdc7`. [Funcionamento e comandos](PHASE-6.md) · [Auditoria anterior](PHASE-5-VALIDATION.md) · [Invariantes](ARCHITECTURAL-INVARIANTS.md)

**Resultado da suíte Java** — 378 testes passaram em 85 classes, sem falhas, erros ou testes ignorados. A comparação dos pares classe e nome nos XML confirmou todos os 354 casos da base e 24 adições. O build distribuível e o teste dentro do Minecraft continuam bloqueados por recursos externos.

## Auditoria anterior à autonomia

| Revisão da Fase 5 | Verificação e consequência |
|---|---|
| `7ef4edf` | A consolidação exige um par canônico, independente e fora da rajada. Uma recorrência no ensaio pode não formar esse par se um som intermediário reiniciar o intervalo. O planejador distingue retorno observado de corroboração regional. |
| `282f9a2` | Arquivo NBT limitado, validação de revisão, gravação assíncrona e backup rotativo. O formato 1.0 não tinha episódios. O leitor 1.1 aceita a imagem anterior e recusa versões futuras. |
| `ad1164a` | Identidade por save, token por abertura e ativação por geração. A referência mutável usada para capturar a próxima imagem podia avançar durante um tick fracassado. |
| `c25081d` | Retirada ligada às testemunhas vivas, validação de contagens e proteção do encerramento. A memória episódica também limita as correções à geração e às testemunhas exatas. |
| `cdd2fd8` | Conferidos o relatório de integridade, a proposta de projeção do Other Presence, os picos e o bloqueio de assets. O ensaio de projeção fica restrito aos testes. |

A base passou nos 354 testes antes das mudanças. Em `be40c23`, o adaptador passou a marcar como concluído apenas o tick bem-sucedido, conferir o relógio ao capturar e abandonar a revisão em caso de falha do núcleo ou do armazenamento. O teste provoca uma falha após avanço do relógio, com a imagem anterior ainda marcada para gravar. O primário permanece íntegro e a reativação fica bloqueada nessa abertura. A suíte passou com 355 casos antes da implementação da autonomia.

### Continuidade e privacidade

- [WorldStoreTest](../../src/test/java/wasthatyou/persistence/WorldStoreTest.java) contém bytes produzidos pelo codec compilado em `cdd2fd8`, com identidade sintética e um registro. A leitura preservou os bytes. A primeira gravação 1.1 conservou a identidade, o registro e o arquivo 1.0 exato em `.bak`. Casos negativos incluem versão futura, contagem excessiva com SHA recalculado, sobreposição, prazos impossíveis, corrupção e interrupções de gravação.
- [PersistenceLifecycleTest](../../src/test/java/wasthatyou/persistence/PersistenceLifecycleTest.java) abriu A, gravou uma refutação e encerrou com outro teste em curso. Na reabertura, 50 ticks silenciosos produziram zero avaliações e zero fatos operacionais. O mesmo som novo motivou testar uma alternativa em A e explorar em B. A previsão pendente e os identificadores de diagnóstico não voltaram. A suíte inclui o caminho de salvamento de `DimensionDataStorage` em diretório temporário.
- [PresenceProjectionTest](../../src/test/java/wasthatyou/persistence/PresenceProjectionTest.java) ensaiou a proposta da Fase 5 sobre uma cópia de NBT **sintético**. Cinco entradas produziram uma região, uma duplicata e três rejeições por tipo, dimensão e estrutura temporal. Duas leituras conservaram uma revisão lógica identificada pelo SHA-256 das regiões ordenadas e da versão do conversor. O ensaio descartou integralmente a projeção. O original e a cópia mantiveram `ddebfeaf649c73ee843ae359a5f6fa5cb4d5da855b4808ed1705056b7977609a`. Não existe importador no mod.
- Permaneceram idênticos os hashes antes e depois dos quatro arquivos sintéticos de presença, adaptação, escuridão e consentimento em `WorldStoreTest`. Os testes inspecionam também o primário e o backup em busca de sentinelas privadas. Isso não certifica dados reais de jogadores.

## Cobertura e reprodução

| Ensaio | Resultado |
|---|---|
| Gradle com Loom 1.19.7 e JDK 25.0.5.1 | 378/378. Compilação do código principal e dos testes, incluindo a ponte Fabric. |
| Domínio isolado, compilação `--release 21 --limit-modules java.base -Xlint:all -Werror` | 93/93 tanto na JVM do JDK 25 quanto em OpenJDK 21.0.13. `jdeps --print-module-deps` retornou somente `java.base`. |
| Domínio sem os pacotes `ports` e `evolution` | 88/88 casos compatíveis com essa compilação, sem provedor externo. |
| Observador isolado e regras legadas selecionadas, Java 21 | 16/16. Inclui comparação ligada e desligada, pressão, ciclo de vida e orçamento. |
| [AutonomyTest](../../src/test/java/wasthatyou/mind/AutonomyTest.java) | 100 reproduções equivalentes com restauração, mesma escolha e mesmo veredito. Há casos de conflito motivacional, retirada causal, expiração, ambiguidade, fila parcial, outra dimensão, mudança de claridade e perda de cobertura. |

As execuções isoladas repetem subconjuntos da suíte. Não se somam ao total. O teste de arquitetura inspeciona o grafo compilado. A fronteira Fabric também passa por inspeção de chamadas e o registro Brigadier passa por testes dos 17 literais, permissão, privacidade, leitura idempotente e ativação opcional na abertura.

```bash
bash gradlew test --rerun-tasks -x processResources --no-configuration-cache
bash gradlew build --continue --no-configuration-cache
```

O primeiro comando roda a suíte de código, isolando o processamento de recursos. O segundo executa o build completo com as verificações normais. Ambos foram executados separadamente. Para reproduzir a medição isolada em JVMs novas, usar a [receita da Fase 5](PHASE-5-VALIDATION.md#reprodução-do-ensaio-isolado) nesta branch. Os testes de disco registram linhas `autonomy`, `disk` e `presence fixture` no XML de `build/test-results/test`.

## Desempenho em simulação

### Três aberturas do mesmo save descartável

O teste processou **72.000 ticks**, em três aberturas de 24.000. Injetou um par de sons nos ticks 1 e 41 de cada grupo de 50. A segunda amostra mudou de região em um terço dos pares. Houve 2.880 avaliações, 1.440 episódios encerrados, pico de 16 vagas operacionais, zero descartes e zero saturação. Em cada reabertura a imagem lida coincidiu com a última imagem confirmada. Cada fechamento reteve os 256 episódios mais recentes, duas regiões e 32.674 bytes. O teste verifica os instantes da primeira e da última premissa ou conclusão, além da quantidade.

A tabela mostra os maiores percentis de cada conjunto de 20 janelas de 1.200 ticks. O pico é o máximo individual da abertura. Valores em **nanossegundos**. O adaptador de teste inclui captura e contabilização Java. Não inclui acesso real ao céu do Minecraft. O tempo de CPU envolve o tick e cobre um intervalo ligeiramente maior que a medição do núcleo.

| Abertura | p95 núcleo | p99 núcleo | Pico núcleo | CPU no tick do pico | p95 adaptador | p99 adaptador | Pico adaptador | Máximo para capturar e enfileirar a imagem |
|---|---:|---:|---:|---:|---:|---:|---:|---:|
| 1 | 691 | 47.071 | 818.074 | 800.974 | 80 | 160 | 59.069 | 32.449 |
| 2 | 561 | 65.128 | 3.018.895 | 125.678 | 80 | 190 | 26.049 | 55.033 |
| 3 | 881 | 60.130 | 2.727.675 | 32.509 | 80 | 200 | 19.620 | 27.261 |

Nenhuma das 60 janelas ultrapassou o orçamento. A segunda abertura teve pico no tick 1.941 com avaliação. Na terceira foi no tick 10.429 sem avaliação. Em ambas, a CPU da thread explica apenas uma parte do tempo decorrido. Em uma execução anterior sem a sonda de CPU, o pico individual chegou a **27,884770 ms** e o maior p99 a 0,090016 ms. A diferença entre execuções impede atribuir uma causa única ao pico. O orçamento de percentis não garante um máximo absoluto.

A captura ocorreu a cada 1.200 ticks. O trabalhador combinou imagens pendentes, com 12, 14 e 12 gravações confirmadas. A simulação corre sem intervalo de 50 ms entre ticks. Em outro ensaio de disco com 512 fatos regionais e nenhum episódio, 100 gravações com backup e releitura de 25.239 bytes apresentaram p50/p95/p99 de 2,001029 / 2,478549 / 2,893135 ms. As leituras tiveram 0,111499 / 0,163056 / 0,205530 ms. A E/S permanece fora do tick.

### Carga contínua e picos a frio

[ObserverCompatibilityTest](../../src/test/java/wasthatyou/awakening/ObserverCompatibilityTest.java) usou uma ou quatro fontes sintéticas a cada dez ticks durante três janelas de 1.200 ticks por carga. A tabela mostra os valores do núcleo em nanossegundos. A memória estabilizou em 40 e 160 registros. As filas atingiram respectivamente uma e quatro entradas, sem saturação ou descarte.

| Fontes | Janela | p50 | p95 | p99 | Pico | p99 adaptador |
|---:|---:|---:|---:|---:|---:|---:|
| 1 | 1 | 340 | 26.460 | 41.803 | 268.205 | 201 |
| 1 | 2 | 311 | 34.172 | 50.035 | 118.428 | 181 |
| 1 | 3 | 311 | 34.492 | 50.797 | 218.430 | 151 |
| 4 | 1 | 1.082 | 66.831 | 81.283 | 217.618 | 342 |
| 4 | 2 | 1.152 | 69.154 | 91.207 | 5.210.743 | 361 |
| 4 | 3 | 1.172 | 70.296 | 87.231 | 132.249 | 301 |

[ObserverPeakTest](../../src/test/java/wasthatyou/awakening/ObserverPeakTest.java) repetiu 4.800 ticks três vezes por JVM, reproduzindo os totais históricos de 32 entradas, 25 fatos, sete duplicatas e 14 avaliações. Tempos em milissegundos.

| Processo | Pico da 1ª execução | CPU no tick correspondente | Pico da 2ª | Pico da 3ª |
|---|---:|---:|---:|---:|
| Padrão A | 8,741781 | 8,625105 | 7,202909 | 0,220022 |
| Padrão B | 9,563791 | 9,482663 | 6,374549 | 0,266552 |
| Interpretador `-Xint` | 18,397331 | 18,413775 | 0,717613 | 5,823478 |
| Epsilon sem coleta | 8,154184 | 8,005120 | 0,285090 | 0,232801 |

As quatro primeiras execuções tiveram pico na primeira avaliação, com três entradas e fila final vazia. O custo aparece inclusive sem JIT ou sem coleta em controles separados. Nas segundas execuções padrão, os picos ocorreram sem sinais ou avaliação e consumiram 0,028072 e 0,032118 ms de CPU da thread. Pausas G1 de 7,071 e 6,204 ms são compatíveis em duração. Atribuição exata exigiria correlação temporal. Não há evidência suficiente para explicar o pico singleplayer de 42,3711 ms relatado na Fase 4.

O observador limita avaliações por admissão e por intervalo, mantém um só teste e evita reconstruir estatísticas globais a cada tick. Três janelas consecutivas acima do p95 de 0,5 ms ou p99 de 1 ms em qualquer componente suspendem a coleta. A primeira avaliação continua sujeita a custo de inicialização. Em jogo, correlacionar o tick de pico de `/wtymind performance` com uma gravação local de CPU, carregamento de classes, compilação, pausas e escalonamento.

## Conformidade e bloqueios

- **I01–I06** têm cobertura de identidade, dependências, escritor, cobertura sensorial, conflitos e invalidação. O arquivo histórico não emite fatos atuais. A retirada retroativa depende dos vínculos ainda vivos na geração.
- **I07–I10 e I17** conservam o controlador legado. A ponte não registra executores nem emite pedidos. A simulação de arbitragem continua isolada. Nenhuma transferência física ocorreu.
- **I11 e I13–I16** têm cobertura de privacidade, limites, migração, atribuição e repetição. Prever a região do próximo som permite avaliar uma hipótese observacional. Não mede sucesso de manifestação nem eficácia de intervenção.
- **I12 permanece pendente em jogo.** A comparação automatizada cobre regras selecionadas, efeitos simulados e a fronteira compilada, sem alterar arquivos de eventos, voz, modelos, iluminação ou animações. O build completo da base e o da branch falharam em `verifyPursuerAssets` e `wtyUpdatePursuerAnimations`. Faltam os recursos originais de transformação V5.1 e o modelo base V9.7. O Gradle também avisou da ausência de `REBORN_Darkness_Adaptive_Audio_V4.zip`. Não houve substituição dos recursos. Não há JAR validado nem ensaio com clientes ou servidor de jogo.
- Para concluir a matriz de jogo, instalar os pacotes originais `REBORN_Pursuer_Transformation_Assets.zip` e `Pursuer_V9.7_Walk_Attack.zip`, restaurar o pacote original de áudio, repetir o build e a [matriz da Fase 4](PHASE-4-VALIDATION.md) em cópias descartáveis. Comparar desligado e ligado em servidor dedicado e integrado, incluindo transições do céu, troca de dimensão, reinício, hashes do legado, RNG e emissões de mundo.

## Proposta da Fase 7 para revisão

Priorizar a qualidade das evidências antes de avaliar delegação. A ponte atual perde a classe do acontecimento e não distingue uma mudança de iluminação local de uma variação do céu. A próxima revisão pode selecionar um único contexto presenciado, como mudança de bloco audível, com prova de origem local, recusa por falta de cobertura e comparação em sombra. Exigir a matriz de jogo com recursos originais, 100 reproduções por cenário, comparação com um preditor de recorrência constante, contagem de resultados inconclusivos, reversão por retirada e ausência de efeitos. Verificar os custos a frio e a quente antes de ampliar a percepção.

Manter a leitura de visitas como experimento descartável até revisão de legitimidade e privacidade. Qualquer importação, alteração de autoridade ou nova fonte de voz exige avaliação própria. A Fase 7 não foi iniciada.
