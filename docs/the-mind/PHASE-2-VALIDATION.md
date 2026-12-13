# Fase 2 · Validação, desempenho e conformidade

Em 13 de dezembro de 2026, a base `db4919a` passou nos 259 testes anteriores antes das alterações. Código e testes finais em `2ef441f`. A documentação posterior descreve a [revisão arquitetural e as interfaces](PHASE-2.md).

## Verificações executadas

| Verificação | Resultado |
|---|---|
| Gradle 9.8.2, `bash gradlew test --rerun-tasks -x processResources --no-configuration-cache` | **280 de 280** em 70 classes. 259 anteriores e 21 novos. Zero erros, falhas ou testes ignorados nos XML. |
| Compilação de 31 fontes com JDK Temurin 25, `--release 21 --limit-modules java.base -Xlint:all -Werror` | Aprovada. `jdeps --print-module-deps` retornou apenas `java.base`. |
| JUnit Console 1.11.4 isolado, JVM 25 e OpenJDK 21 | 42 de 42 testes do THE MIND em cada JVM. |
| Compilação em saída limpa excluindo `ports` e `evolution` | 37 de 37 testes aplicáveis em Java 21. Excluídos os três testes dos contratos ausentes e os dois de arquitetura que verificam o conjunto completo. |
| `bash gradlew build --continue --no-configuration-cache` | **Falhou** em `verifyPursuerAssets` pela ausência dos arquivos V5.1 e em `wtyUpdatePursuerAnimations` pela ausência do modelo base V9.7. Também houve aviso sobre áudio V4 ausente. |

A exclusão de recursos se restringiu à suíte Java. O build completo executou as verificações originais. Nenhum recurso foi substituído. Os resultados de execuções diferentes não são somados. Não houve teste integrado no Minecraft.

Os 21 novos testes estão em [ExtensionTest](../../src/test/java/wasthatyou/mind/ExtensionTest.java) (5), [SharedKnowledgeTest](../../src/test/java/wasthatyou/mind/SharedKnowledgeTest.java) (9), [KnowledgeLimitsTest](../../src/test/java/wasthatyou/mind/KnowledgeLimitsTest.java) (6) e [LongSimulationTest](../../src/test/java/wasthatyou/mind/LongSimulationTest.java) (1). O teste de arquitetura anterior ganhou a lista de dependências do oitavo pacote, mantendo as verificações de ciclos e isolamento.

## Simulação prolongada

Medição em OpenJDK 21, heap configurado entre 64 e 256 MiB. Dois cenários sequenciais de 50.000 ticks cada. Por tick, quatro observações sintéticas com causas distintas e validade de 24 ticks, drenagem, publicação e leitura de uma projeção completa. Diagnósticos ligados. Medição por `System.nanoTime()` no teste, desde a criação das observações até o retorno da leitura. As asserções e a consulta de métricas ficam fora do intervalo. Os percentis incluem o aquecimento.

| Vagas | Relatos admitidos | Fatos aceitos | Recusas por lotação | Pico de vagas | Fatos expirados ao final | Marcadores finais |
|---:|---:|---:|---:|---:|---:|---:|
| 256 | 200.000 | 200.000 | 0 | 96 | 200.000 | 64 |
| 64 | 200.000 | 133.344 | 66.656 | 64 | 133.344 | 32 |

| Vagas | p50 em ms | p95 em ms | p99 em ms | Máximo em ms |
|---:|---:|---:|---:|---:|
| 256 | 0,030025 | 0,049034 | 0,095364 | 17,890912 |
| 64 | 0,018778 | 0,021692 | 0,039409 | 4,021505 |

O primeiro cenário estabilizou em 4 × 24 registros. O segundo limitou a projeção a 64 e recusou novas chaves. Cada tick verificou ocupação, fila vazia, quantidade de chaves causais, limite de marcadores e até duas varreduras das vagas. Após avançar 24 ticks e drenar, os dois cenários tinham zero vagas ocupadas. Só permaneceram marcadores limitados, contadores e a trilha circular de 256 eventos.

Os máximos incluem picos acima de 1 ms. Não houve atribuição da causa nem isolamento do escalonamento da JVM. Os números medem essa carga sintética e a quantidade de registros retidos. Não medem bytes por objeto, todos os padrões de carga ou o custo de servidor.

Para reproduzir, seguir o [procedimento isolado](PHASE-1-VALIDATION.md) com os fontes atuais. Para a medição, usar o executável Java 21 com `-Xms64m -Xmx256m` antes de `-jar`. O teste imprime os tempos em nanossegundos. Para a variante sem provedores, excluir `*/ports/*` e `*/evolution/*` na compilação principal e excluir `ArchitectureTest.java` e `EvolutionContractsTest.java` na de testes.

## Conformidade com as invariantes

| Regras | Evidência e limitação |
|---|---|
| I01 · Identidade | Isolamento de save, token, geração, dimensão e episódio, inclusive após fechamento. Reabertura persistente ainda pendente. |
| I02 · Dependências | Grafo compilado verificado por `jdeps`. Sem ciclos entre tipos de topo, serviços ou dependência do jogo. |
| I03 · Escritor | Publicação única por tick na thread proprietária. Uma visão congelada pode ser lida de outra thread. |
| I04 · Procedência | Vínculo de sensor, modalidade, sequência, janela, finalidade e fonte verificados. Sem leitura administrativa do jogo. |
| I05 · Hipóteses | Uma hipótese não fornece evidência direta nem concede permissão. Comparação de escolhas diante de alvos ocultos depende de planejamento futuro. |
| I06 · Derivações | Verificados ciclos, falta de suporte, teto temporal, rejeição entre dimensões e invalidação transitiva em três níveis. |
| I07–I10 · Emissão, corpo, revalidação e terminal | Registro e verificação prévia cobertos. Nenhum executor real, corpo delegado ou reserva. Reconciliação de terminal pendente. |
| I11 · Privacidade | Chaves fechadas e sentinelas em métricas, restrição de operações privadas e ausência de canais registrados. Nenhuma nova permissão. |
| I12 · Observador | Nenhuma instalação no servidor. Comparação integrada permanece futura. |
| I13 · Limites | Verificações de fila, catálogo, memória saturada, retenção, propostas e duas simulações prolongadas. |
| I14 · Migração | Sem persistência ou migração. |
| I15 · Experiência | Histórico separado. Prévia, hipótese e relato simulado não concedem competência. Aprendizado ainda ausente. |
| I16 · Determinismo | Cem repetições da fundação e cem do novo cenário de conhecimento, com igualdade de entradas publicadas, métricas e diagnósticos. Inverter a chegada de fontes preservou o conteúdo canônico e as métricas. |
| I17 · Retorno | Nenhuma transferência de autoridade. Encerrar a sessão descarta estado interno e invalida portas. |

## Proposta da Fase 3 · Aguardando aprovação

1. Testar a escolha entre aguardar e investigar uma amostra comum, usando somente uma revisão válida e uma ferramenta simulada.
2. Separar decisão, arbitragem e execução simulada. Revalidar evidência, escopo, modo, manifesto, disponibilidade e prazo antes de cada aceite.
3. Delimitar uma reserva por recurso e uma solicitação por ciclo. Deduplicar recibos, reconciliar cancelamento, expiração e retorno tardio sem aplicar o terminal duas vezes.
4. Reproduzir concorrência entre contextos, saturação, retirada de premissa, troca de geração e falha de adaptador. Exigir ausência de chamadas cruzadas e resultados idênticos para entradas equivalentes.
5. Ensaiar o retorno removendo o executor de teste e encerrando a sessão. Manter servidor, voz, persistência e autoridade do jogo fora dessa experiência.

Nenhum desses passos foi implementado nesta entrega.
