# Fase 3 · Validação, desempenho e proposta da Fase 4

Execução de 13 de dezembro de 2026. Referência `537d93e`, código e testes em `c723a7e`. A mudança posterior é documental. [Arquitetura e auditoria da Fase 3](PHASE-3.md) · [Invariantes](ARCHITECTURAL-INVARIANTS.md)

## Resultados verificados

| Ensaio | Resultado |
|---|---|
| Base anterior à implementação | 280 testes aprovados. |
| Gradle, `bash gradlew test --rerun-tasks -x processResources --no-configuration-cache` | **301 de 301** em 73 classes, zero falhas, erros ou exclusões. A comparação de classe e nome nos XML identificou os 280 testes anteriores e 21 novos. |
| Compilação isolada no JDK 25, `--release 21 --limit-modules java.base -Xlint:all -Werror` | Aprovada. `jdeps --print-module-deps` retornou apenas `java.base`. Teste do grafo de classes aprovado, incluindo o pacote de raciocínio. |
| JUnit Console Standalone 1.11.4 isolado | 63 de 63 testes do THE MIND tanto em Java 21 como em Java 25. |
| Saída limpa sem os pacotes de produção `ports` e `evolution` | 58 de 58 testes aplicáveis no Java 21. Os três testes dos contratos de evolução e os dois de arquitetura do conjunto completo ficaram fora deste recorte. |
| `bash gradlew build --continue --no-configuration-cache` | **Falhou** em `verifyPursuerAssets` por ausência dos arquivos V5.1 e em `wtyUpdatePursuerAnimations` por ausência do modelo base V9.7. Também houve aviso de áudio V4 ausente. |

A exclusão de recursos se aplica somente à suíte Java. As verificações do build completo foram executadas sem alterações. Não houve inicialização de Minecraft, confirmação visual, medição no servidor ou geração de um pacote validado. Os conjuntos de testes acima se sobrepõem.

### Cobertura dos 21 casos novos

- [ExtensionTest](../../src/test/java/wasthatyou/mind/ExtensionTest.java) e [SharedKnowledgeTest](../../src/test/java/wasthatyou/mind/SharedKnowledgeTest.java) acrescentam dois casos. Um módulo com 128 operações preserva as métricas individuais. Duas causas não nulas para a mesma ocorrência permanecem correlacionadas, mesmo com a memória cheia. O teste anterior de saturação continua com o limite explícito de 63.
- [ReasoningTest](../../src/test/java/wasthatyou/mind/ReasoningTest.java) acrescenta oito casos. Cobre falta de suporte, indisponibilidade, refutação, contradição, janela insuficiente, alternativas, continuidade, veto, recusa, sessão estrangeira e bloqueio de ambiente de jogo. Cem repetições com o mesmo relógio e as mesmas entradas produziram quadros e trilhas iguais. Desligar a trilha preservou os quadros.
- [ArbitrationTest](../../src/test/java/wasthatyou/mind/ArbitrationTest.java) acrescenta dez casos. Inclui retirada simultânea à chegada, cancelamento repetido, reserva divergente, isolamento após 20 ticks, sucesso atrasado, duplicação, troca de dimensão, aceite perdido, falha de limpeza, lote de resultados excessivo, reentrada, veto em curso e encerramento da sessão.
- [PlanningSimulationTest](../../src/test/java/wasthatyou/mind/PlanningSimulationTest.java) acrescenta o ensaio prolongado. Verifica os limites da memória e da trilha, a saída de recibos antigos do cache e a contagem exata de conclusões.

## Desempenho medido em simulação

OpenJDK 21.0.13, heap entre 64 e 256 MiB. Dois cenários consecutivos de 50.000 ticks, evidências com prazo de 50 ticks e diagnósticos ligados. O [executor de teste](../../src/test/java/wasthatyou/mind/MotionFixture.java) devolve uma chegada programada no tick seguinte a cada aceite. A carga normal envia um sinal a cada dez ticks. A saturada envia oito por tick, veta uma proposta a cada 40 ticks e duplica cada resultado. O teste de memória herdado executa separadamente outros 100.000 ticks, excluídos das tabelas.

| Carga | Sinais | Fatos aceitos | Recusas por lotação | Pico de vagas | Decisões | Vetos | Conclusões únicas |
|---|---:|---:|---:|---:|---:|---:|---:|
| Normal | 5.000 | 5.000 | 0 | 5 de 256 | 5.000 | 0 | 5.000 |
| Saturada | 400.000 | 64.000 | 336.000 | 64 de 64 | 5.000 | 1.250 | 3.750 |

| Carga | p50 por tick em ms | p95 em ms | p99 em ms | Máximo em ms | p95 dos ticks com decisão em ms | p99 dos ticks com decisão em ms |
|---|---:|---:|---:|---:|---:|---:|
| Normal | 0,000711 | 0,037096 | 0,070266 | 17,543103 | 0,144378 | 0,169846 |
| Saturada | 0,005498 | 0,049294 | 0,060070 | 5,513794 | 0,071608 | 0,111619 |

O cronômetro cobre a criação e a publicação dos sinais, a drenagem, a memória, a reconciliação e a decisão quando devida. A programação do resultado futuro e as asserções ficam fora do intervalo. As amostras incluem aquecimento da JVM. Os picos ultrapassaram 1 ms. Esta execução não isolou pausas de coleta, compilação ou escalonamento. A execução saturada ocorreu depois da normal e descartou entradas por lotação. Os números não estabelecem vantagem de desempenho sob saturação.

As 3.750 duplicatas foram reconhecidas sem nova conclusão. Os dois cenários terminaram com a reserva livre e sem fila pendente. O ensaio mede registros retidos e tempo de execução, sem estimar inteligência ou aprendizagem.

### Reprodução isolada

Executar em Bash na raiz do repositório com JDK, `jdeps`, Java 21 e a variável `JUNIT` apontando para o JAR Console Standalone 1.11.4. A suíte Gradle exige as ferramentas de build já usadas pelo projeto.

```bash
set -eu
out=$(mktemp -d)
mkdir -p "$out/empty"
main=src/main/java/wasthatyou/mind
tests=src/test/java/wasthatyou/mind
javac --release 21 --limit-modules java.base -Xlint:all -Werror \
  -classpath "$out/empty" -sourcepath "$out/empty" -d "$out/main" \
  $(find "$main" -name '*.java' | sort)
jdeps --print-module-deps "$out/main"
javac --release 21 -Xlint:all -Werror -cp "$out/main:$JUNIT" \
  -d "$out/test" $(find "$tests" -name '*.java' | sort)
java -Xms64m -Xmx256m -jar "$JUNIT" execute --class-path "$out/main:$out/test" \
  --scan-class-path --fail-if-no-tests --details summary
```

Para repetir a variante mínima, usar outra saída, excluir `*/ports/*` e `*/evolution/*` na seleção de fontes principais e excluir `ArchitectureTest.java` e `EvolutionContractsTest.java` nos testes. Os tempos impressos estão em nanossegundos.

## Conformidade e limites

| Regras | Evidência e pendências |
|---|---|
| I01–I06 | Sessão, revisão, proveniência e invalidação verificadas nos contratos sintéticos. Nenhuma identidade de jogador ou percepção administrativa foi adicionada. A memória consolidada continua apenas como contrato de leitura. |
| I07–I10 | Exclusividade, revalidação, veto, identidade do recibo e aplicação única testados em simulação. Não há teste de posse física, concorrência real de entidades ou autorização de efeitos no jogo. |
| I11–I14 | Trilhas limitadas, sem texto de adaptador nem dados de voz. Contenção de filas e memória testada. Sem observador, armazenamento ou migração. |
| I15–I17 | Determinismo e correlação entre pedido e resultado testados. Não houve aprendizado ou transferência de autoridade. O encerramento descarta o estado local. |

O piloto aceita um foco por tick, uma etapa e uma classe de recurso. Não há rotação automática entre episódios, disputa entre múltiplos tipos de recursos, transferência de posse nem decisão estratégica. Um adaptador Java que bloqueie indefinidamente ainda pode bloquear a thread da simulação. As proteções tratam exceções, reentrada, respostas excessivas e atrasos lógicos. A confirmação de limpeza depende de um terminal correlacionado. Sem ele a vaga permanece isolada.

## Proposta da Fase 4 · Aguardando revisão

1. Após aprovação, criar um observador de som comum, somente de leitura e desligado por padrão. Usar a modalidade já validada localmente, sem consultar posição viva ou identificar o emissor.
2. Separar o observador da composição de simulação. Nenhum envio, reserva, chamada de execução, aprendizagem ou gravação de voz. Encerrar a sessão e descartar filas ao desligar.
3. Preparar uma linha de base com os recursos originais instalados e build completo validado. Comparar três janelas consecutivas de 1.200 ticks por cenário, com um e quatro jogadores, alternando observador ligado e desligado.
4. Exigir zero diferenças em RNG, eventos, efeitos, chamadas de mundo, dano, pacotes e gravações. Medir percentis do núcleo e do adaptador separadamente. Verificar troca de mundo, dimensão, encerramento e retorno ao legado.
5. Suspender coleta em caso de divergência ou violação de orçamento. Manter persistência e delegação para revisões posteriores.

Nenhuma integração da Fase 4 foi iniciada.
