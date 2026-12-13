# Fase 5 · Validação, auditoria de integridade e proposta da Fase 6

Execução de 13 de dezembro de 2026. Base `1555614` em `the-mind-awakening`. Código testado em `c25081d` na branch `the-mind-persistence`. [Operação e desenho](PHASE-5.md) · [Invariantes](ARCHITECTURAL-INVARIANTS.md) · [Roteiro](ROADMAP.md)

## Evidência de jogo da Fase 4

O desenvolvedor informou uma execução singleplayer com percepção, memória, raciocínio e encerramento funcionando. Foram 32 evidências admitidas, 25 fatos adquiridos, 7 duplicatas, 14 avaliações, zero rejeições na primeira consulta, zero saturação e quatro janelas completas.

| Componente | p95 informado em ms | p99 informado em ms | Pico total informado em ms |
|---|---:|---:|---:|
| Núcleo | 0,027 | 0,0534 | 42,3711 |
| Adaptador | 0,0097 | 0,0108 | Sem medição informada |

Esses dados foram fornecidos pelo desenvolvedor para a Fase 4. Permanecem pendentes em jogo o multiplayer, a troca de dimensão, a reativação e a equivalência completa com o legado. O ensaio local da Fase 5 não iniciou o Minecraft.

## Resultados locais

| Verificação | Resultado |
|---|---|
| Base antes das modificações | 328 testes aprovados. |
| Suíte Gradle Java | **354 de 354**, 83 classes, zero falhas, erros ou exclusões. Comparação por classe e nome nos XML JUnit confirmou a presença de todos os 328 anteriores e de 26 novos. O teste da árvore de comandos manteve a cobertura anterior e passou a conferir nominalmente os 11 literais. |
| Núcleo isolado | 77 de 77 em Java 21 e 25. Compilação com JDK 25, `--release 21 --limit-modules java.base -Xlint:all -Werror`. `jdeps --print-module-deps` indicou apenas `java.base`. Testes de dependências e de ciclos aprovados. |
| Núcleo sem `ports` e `evolution` | 72 de 72 testes aplicáveis em Java 21. Os testes dos contratos de evolução e do grafo integral ficam fora desse recorte. |
| Observador Java isolado | 16 de 16 em Java 21, sem servidor ou provedores externos. |
| Build completo | **Bloqueado** em `verifyPursuerAssets` por ausência dos assets V5.1 e em `wtyUpdatePursuerAnimations` pelo modelo base V9.7 ausente. Aviso separado de áudio V4 ausente. |

As suítes se sobrepõem. Executou-se `bash gradlew test --rerun-tasks -x processResources --no-configuration-cache` para testar o Java. O build completo foi executado com `bash gradlew build --continue --no-configuration-cache`, mantendo todas as verificações. Não foi produzido um pacote de jogo validado.

### Ordem de validação e cobertura

- Antes de conectar o histórico ao observador, foram aprovados os seis primeiros testes de consolidação, totalizando 75 testes do núcleo. A primeira validação de arquivo acrescentou dez casos e chegou a 344 testes Java antes da integração ao servidor.
- Os oito casos finais de [ConsolidationTest](../../src/test/java/wasthatyou/mind/ConsolidationTest.java) cobrem duplicatas causais, rajadas, perda de validade, retenção, refutação, retirada, escritores, saturação, episódios distintos e crescimento. O ensaio de duração processou 4.000 capturas sintéticas em 2.000 regiões. Ao final havia 512 regiões com suporte e 1.488 remoções por capacidade. A chamada de relatório mediu cerca de 29,8 ms no conjunto, com relógio lógico avançando em passos de 40 ticks.
- [WorldStoreTest](../../src/test/java/wasthatyou/persistence/WorldStoreTest.java) usa diretórios temporários, operações reais de disco e o leitor NBT do Minecraft. Verifica renomeação, reabertura, isolamento, danos, versões, limites, interrupção, cópia de segurança, privacidade e desempenho.
- Os seis testes de [PersistenceLifecycleTest](../../src/test/java/wasthatyou/persistence/PersistenceLifecycleTest.java) exercitam o trabalhador, o adaptador e a chamada de salvamento real de `DimensionDataStorage` em diretório descartável. A instância de teste não possui servidor, gerador de mundo ou jogadores. Após a renomeação, a identidade foi preservada e o token da sessão mudou. Uma região restaurada e 100 ticks sem novas entradas produziram zero fatos operacionais, intenções e avaliações.
- [MindCommandsTest](../../src/test/java/wasthatyou/awakening/fabric/MindCommandsTest.java) acrescenta diagnóstico e controle de acesso. [ObserverPeakTest](../../src/test/java/wasthatyou/awakening/ObserverPeakTest.java) acrescenta o ensaio de pico. Nenhuma alteração em eventos, manifestações, voz, assets ou scripts Gradle aparece no diff contra a base.

## Auditoria de integridade

Foram criados quatro arquivos legados **sintéticos** em um diretório de mundo descartável, com sentinelas de dados privados. Calculou-se SHA-256 antes de duas gravações e depois da reabertura. Os quatro pares de hashes foram iguais. O teste também procurou as sentinelas no primário e no backup. Nenhuma estava presente. O teste não acessou dados pessoais nem saves do usuário.

| Arquivo sintético | SHA-256 antes e depois |
|---|---|
| `wty_shared_presence_memory.dat` | `4600f5a2a979f8a77ba8aa3f4a91dc21e18c6159c229132190ddb14fff377020` |
| `wty_pursuer_adaptation.dat` | `d251510459efe435c296a9f8d5400a30ecf51b5c5cd84599cc05d5cff9fa77f9` |
| `wty_darkness_history_synthetic.dat` | `e8079067c80c07acf154e062f23a0f4326f7edef8ffebea79da21789144186e6` |
| `voice-consent.dat` | `f4ffa62cb43a880fb15b8921f89528488e983fda0433c13a98b7dfd012f85f84` |

| Falha injetada | Resultado observado |
|---|---|
| Interrupção após preparar o candidato ou após confirmar o backup | Revisão anterior íntegra na reabertura. Uma gravação seguinte foi possível. |
| Interrupção após a troca atômica | Nova revisão íntegra na reabertura. |
| Primeira gravação interrompida sem primário | Restos reconhecidos como estado ambíguo. Criação automática bloqueada. |
| Primário com um byte alterado | Leitura e escrita recusadas. Hashes do primário e backup preservados. A revisão anterior foi lida do backup em outro diretório. |
| Truncamento em cada posição, comprimento excedido, dados extras, formato maior ou menor desconhecido, política desconhecida e contagem excessiva | Rejeição. Os testes de versão e contagem utilizam resumo recalculado para isolar a validação estrutural. |
| Escritor obsoleto, identidade diferente, chave repetida ou prazos incoerentes | Candidato recusado. |
| Trabalhador retido artificialmente durante uma gravação | A thread proprietária processou mais 200 ticks com 200 pedidos de salvamento. Houve duas gravações efetivas, com a revisão final 301 verificada. |
| Erro de escrita com geração ativa | Suspensão, reativação recusada e última revisão confirmada preservada. |

Esses testes exercitam exceções controladas durante a gravação. Queda de energia, remoção física da unidade, falhas do sistema de arquivos remoto e troca externa concorrente de arquivos não foram reproduzidas.

## Custo do armazenamento

Cem gravações sucessivas de 512 registros, cada uma seguida por abertura e comparação semântica. O primário mediu **25.235 bytes**. A escrita inclui verificação da base, preparo, sincronização do arquivo, leitura de controle, backup da revisão anterior, troca atômica e releitura final. Tempos do armazenamento local, em milissegundos, separados do custo do tick.

| Operação | p50 | p95 | p99 | Máximo |
|---|---:|---:|---:|---:|
| Gravação com backup | 2,097785 | 4,181028 | 7,400346 | 12,881345 |
| Abertura e validação | 0,127603 | 0,324560 | 0,395747 | 0,401976 |

A gravação e a abertura rodam no trabalhador. O custo da cópia imutável no ponto de salvamento do servidor precisa ser medido no jogo. Os números de disco dependem do host e do cache local.

## Custo por tick em simulação

O [ensaio de compatibilidade](../../src/test/java/wasthatyou/awakening/ObserverCompatibilityTest.java) executou três janelas de 1.200 ticks por carga. Uma e quatro fontes sintéticas enviaram uma amostra a cada dez ticks em células separadas. O adaptador Java estava em memória. O teste não inclui ponte Fabric, salvamento em disco ou jogadores reais. Tempos em nanossegundos.

| Fontes | Janela | p50 núcleo | p95 | p99 | Pico | p50 adaptador | p95 | p99 | Pico |
|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| 1 | 1 | 621 | 22.194 | 32.039 | 86.931 | 60 | 120 | 160 | 16.144 |
| 1 | 2 | 651 | 31.568 | 46.140 | 142.505 | 60 | 121 | 180 | 16.074 |
| 1 | 3 | 641 | 31.517 | 36.776 | 13.501.019 | 60 | 120 | 170 | 20.561 |
| 4 | 1 | 1.803 | 73.531 | 91.328 | 184.869 | 60 | 260 | 331 | 23.886 |
| 4 | 2 | 1.723 | 74.152 | 89.845 | 178.279 | 60 | 270 | 330 | 22.964 |
| 4 | 3 | 1.702 | 74.692 | 98.568 | 2.753.712 | 60 | 250 | 292 | 26.049 |

O p95 máximo foi de 0,074692 ms e o p99 máximo de 0,098568 ms no núcleo. Nenhuma janela cruzou os limites de 0,5 e 1 ms. Houve um pico de 13,501019 ms. A memória operacional estabilizou em 40 e 160 registros respectivamente, sem descarte ou saturação nessas cargas.

## Investigação do pico de 42,3711 ms

O total informado pelo desenvolvedor não identifica o tick, os sinais simultâneos ou a atividade da JVM naquele instante. A Fase 5 acrescenta a `/wtymind performance` o tick do pico do núcleo, a quantidade de amostras, a fila remanescente e a ocorrência de avaliação.

O ensaio isolado reproduziu **os totais** informados com uma distribuição construída para teste. Foram 14 grupos a cada 340 ticks, dois sinais nos 11 primeiros grupos, um nos demais e uma duplicata nos sete primeiros. Cada execução percorreu 4.800 ticks. Cada JVM executou três vezes. Medimos tempo decorrido do núcleo e tempo de CPU da thread no intervalo envolvente do tick. Os intervalos são ligeiramente diferentes.

| JVM nova | Maior custo do núcleo na primeira execução, ms | CPU no tick correspondente, ms | Pico na segunda execução, ms | Pico na terceira execução, ms |
|---|---:|---:|---:|---:|
| Padrão A | 9,446476 | 8,046131 | 7,275982 | 0,179470 |
| Padrão B | 9,310189 | 9,220553 | 7,245416 | 0,345431 |
| Interpretada, `-Xint` | 17,947315 | 17,964244 | 0,765064 | 4,169738 |
| Epsilon, sem coleta | 10,548207 | 10,434312 | 0,380664 | 0,306192 |

Em todas as JVMs o primeiro pico coincidiu com a primeira avaliação, três entradas e fila final vazia. Custos de inicialização tardia de classes, lambdas, estruturas e da primeira consulta merecem instrumentação. O efeito ocorreu também nos dois controles separados, sem JIT e sem coleta de lixo.

Nas segundas execuções padrão houve picos no tick 4.613 sem entradas nem avaliação. O tempo de CPU foi de 0,038959 e 0,043624 ms. Os logs G1 registraram pausas de 7,110 e 7,094 ms nessas JVMs. A duração torna pausas da JVM uma hipótese plausível para esses ensaios. Sem correlação temporal exata, também permanecem possíveis preempção e contenção do host. Nenhum desses resultados estabelece a causa do pico singleplayer original. A E/S de persistência da Fase 5 sequer existia na Fase 4.

Para investigar uma recorrência no jogo, correlacionar tick e janela com uma gravação local JFR de CPU, carregamento de classes, compilação, alocações, pausas, contenção e escalonamento. Separar primeira percepção, regime aquecido, rajadas, expirações e salvamento. Inspecionar os dados localmente sem copiar comandos, identificadores ou voz para os diagnósticos cognitivos.

### Reprodução do ensaio isolado

Executar em Bash com `javac` do JDK 25, Java 21.0.13 e `JUNIT` apontando para JUnit Console Standalone 1.11.4. O teste de disco e o teste com `DimensionDataStorage` pertencem à suíte Gradle.

```bash
set -eu
out=$(mktemp -d)
mkdir -p "$out/empty"
src=src/main/java/wasthatyou
test=src/test/java/wasthatyou
javac --release 21 --limit-modules java.base -Xlint:all -Werror \
  -classpath "$out/empty" -sourcepath "$out/empty" -d "$out/main" \
  $(find "$src/mind" -name '*.java' ! -path '*/ports/*' ! -path '*/evolution/*' | sort) \
  "$src"/awakening/*.java "$src"/persistence/MemoryStorage.java \
  "$src"/darkness/events/{PursuerTargetMemory,PursuerPerception,PursuerHuntRules,EncounterRules,PursuerLightRules}.java
javac --release 21 -Xlint:all -Werror -classpath "$out/main:$JUNIT" \
  -sourcepath "$out/empty" -d "$out/test" "$test"/awakening/*.java
suite=(-jar "$JUNIT" execute --class-path "$out/main:$out/test" --fail-if-no-tests --details summary)
java -Xms64m -Xmx256m "${suite[@]}" --scan-class-path
probe=(--select-class wasthatyou.awakening.ObserverPeakTest)
java -Xms64m -Xmx256m -Xlog:gc "${suite[@]}" "${probe[@]}"
java -Xms64m -Xmx256m -Xlog:gc "${suite[@]}" "${probe[@]}"
java -Xint -Xms64m -Xmx256m -Xlog:gc "${suite[@]}" "${probe[@]}"
java -Xms128m -Xmx128m -XX:+UnlockExperimentalVMOptions -XX:+UseEpsilonGC "${suite[@]}" "${probe[@]}"
```

## Limitações e revisão

- I01, I03–I06, I11, I13 e I14 têm cobertura de contratos, retenção, integridade, recuperação e isolamento em testes. I02 continua verificada no domínio. I07–I10 e I17 não receberam nova autoridade. O histórico não alimenta competência, planejamento ou execução. I15 e I16 continuam sujeitos aos testes anteriores.
- I12 requer comparação em jogo. Repetir a matriz de [validação anterior](PHASE-4-VALIDATION.md) com os pacotes originais e cópias dos mundos. Verificar também salvamento normal, parada, reinício, renomeação, suspensão, restauração de backup e custos reais de captura da revisão. Testar servidor dedicado e integrado.
- Não houve migração, leitura de PresenceMemory, teste de conversores entre versões ou recuperação automática de versões posteriores. O formato atual recusa versões desconhecidas. O relógio contabiliza ciclos processados. Dados posteriores ao último salvamento confirmado podem ser perdidos.

## Proposta da Fase 6 · Aguardando revisão

Após revisão, ensaiar uma projeção de leitura das visitas históricas admissíveis do Other Presence em uma cópia descartável. Validar origem e dimensão, reduzir à região e descartar chaves compostas, posições exatas, UUIDs, nomes e texto. Identificar cada lote por resumo do material minimizado e versão do conversor. Duas leituras devem produzir a mesma revisão lógica, sem duplicar suporte. Contabilizar rejeições por motivo, comparar hashes e testar a remoção integral da projeção sem alterar o escritor legado. Manter a separação entre histórico e percepção e exigir nova revisão antes de qualquer importação ou delegação.

A Fase 6 não foi iniciada.
