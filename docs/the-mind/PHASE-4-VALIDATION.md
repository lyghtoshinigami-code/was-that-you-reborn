# Fase 4 · Testes, desempenho e compatibilidade

Execução de 13 de dezembro de 2026. Base `74eed9f` em `the-mind-reasoning`. Código testado até `dd8d758` em `the-mind-awakening`. [Implementação e comandos](PHASE-4.md) · [Critérios de saída](ROADMAP.md) · [Invariantes](ARCHITECTURAL-INVARIANTS.md)

**Build completo bloqueado pelos assets originais.** A integração compilou e os testes Java passaram. A inicialização real do Fabric, a transformação dos mixins e a comparação em jogo continuam sem verificação. O critério de saída da Fase 4 exige esses ensaios.

## Resultado reproduzido

| Escopo | Resultado |
|---|---|
| Base da Fase 3 antes das mudanças | 301 testes passaram. |
| Suíte Java Gradle com compilação de todos os fontes | **328 de 328**, 79 classes, zero falhas, erros ou testes ignorados. Comparação de classe e nome nos XML JUnit confirmou os 301 anteriores e 27 novos. |
| Núcleo isolado | 69 de 69 em Java 21 e 25. Compilação com JDK 25, `--release 21 --limit-modules java.base -Xlint:all -Werror`. `jdeps --print-module-deps` retornou apenas `java.base`. Grafo de dependências aprovado. |
| Núcleo sem os pacotes opcionais `ports` e `evolution` | 64 de 64 testes aplicáveis em Java 21, excluídos os testes do grafo completo e dos contratos de evolução. |
| Observador sem Minecraft, Fabric, provedores ou módulos de evolução | 15 de 15 em Java 21. Inclui os ensaios de custo e compatibilidade sintética abaixo. |
| Build completo com verificações de recursos | Falhou em `verifyPursuerAssets` e `wtyUpdatePursuerAnimations`. Nenhum pacote executável validado. |

Os recortes se sobrepõem. Comandos utilizados na raiz do projeto, com Gradle 9.8.2 e Fabric Loom 1.19.7. A primeira linha testa Java sem processar recursos. A segunda executa o build completo com as verificações originais.

```bash
bash gradlew test --rerun-tasks -x processResources --no-configuration-cache
bash gradlew build --continue --no-configuration-cache
```

Faltam a geometria, animações, texturas e pistas da transformação V5.1 de `REBORN_Pursuer_Transformation_Assets.zip` e o modelo base V9.7 do [pacote de caminhada e ataque](../PURSUER-V9-WALK-ATTACK.md), `Pursuer_V9.7_Walk_Attack.zip`. A tarefa de áudio avisou que `REBORN_Darkness_Adaptive_Audio_V4.zip` também está ausente. Esse aviso é separado das duas falhas. Os scripts e critérios de assets permanecem intactos.

## Cobertura adicionada

| Testes novos | Evidência |
|---|---|
| 1 em [ArbitrationTest](../../src/test/java/wasthatyou/mind/ArbitrationTest.java) | O simulador reconcilia o terminal, reconhece a duplicata e para de consultar a ferramenta ociosa. |
| 5 em [SoundObserverTest](../../src/test/java/wasthatyou/mind/SoundObserverTest.java) | Origem única, rejeição de refutação e executor, dimensões na mesma revisão, validade, silêncio, limites e 100 reproduções iguais, incluindo decisões e totais. |
| 11 em [ObserverRuntimeTest](../../src/test/java/wasthatyou/awakening/ObserverRuntimeTest.java) | Desligamento inicial, reativação limpa, A/B/A, célula negativa, thread externa, falhas, privacidade, pressão e suspensão. |
| 2 em [TickBudgetTest](../../src/test/java/wasthatyou/awakening/TickBudgetTest.java) | Percentis exatos, limites inclusivos, substituição de janela, picos e recuperação da sequência de violações. |
| 4 em [MindCommandsTest](../../src/test/java/wasthatyou/awakening/fabric/MindCommandsTest.java) | Dispatcher Brigadier real com fonte e hospedeiro de teste, comandos, permissões, consulta imutável, troca e encerramento repetido. |
| 2 em [ObserverBoundaryTest](../../src/test/java/wasthatyou/awakening/fabric/ObserverBoundaryTest.java) | Inspeção por `javap` dos pontos de chamada compilados, separação da voz e lista admissível de métodos do Minecraft. |
| 2 em [ObserverCompatibilityTest](../../src/test/java/wasthatyou/awakening/ObserverCompatibilityTest.java) | Comparação determinística de regras legadas com observação desligada e ligada e seis janelas de custo. |

## Desempenho em Java isolado

OpenJDK 21.0.13, heap de 64 a 256 MiB, JUnit Console Standalone 1.11.4. Três janelas consecutivas de 1.200 ticks por carga. Cada fonte sintética gera um sinal em célula distinta a cada dez ticks. Uma fonte primeiro e quatro depois, incluindo o aquecimento da JVM. Os tempos são reais desta execução com `System.nanoTime()` e entradas sintéticas.

O intervalo do núcleo cobre publicação, admissão, memória, expiração e decisão quando devida. O do adaptador soma conversão, entrada do tick, limpeza do lote e coleta de ocupação na fronteira da janela. No servidor, os pontos de medição incluem a busca da sessão e a extração da dimensão. O ensaio isolado começa em valores Java e não mede a ponte Fabric. A gravação do próprio cronômetro, consultas administrativas e impressão dos resultados ficam fora dos intervalos.

**Núcleo em nanossegundos por tick**

| Fontes | Janela | p50 | p95 | p99 | Pico |
|---:|---:|---:|---:|---:|---:|
| 1 | 1 | 300 | 18.649 | 31.297 | 79.791 |
| 1 | 2 | 311 | 25.799 | 34.983 | 111.939 |
| 1 | 3 | 310 | 25.448 | 26.380 | 48.002 |
| 4 | 1 | 1.032 | 57.577 | 59.870 | 97.317 |
| 4 | 2 | 931 | 57.657 | 69.114 | 136.005 |
| 4 | 3 | 891 | 56.896 | 62.314 | 7.985.788 |

**Adaptador Java em nanossegundos por tick**

| Fontes | Janela | p50 | p95 | p99 | Pico |
|---:|---:|---:|---:|---:|---:|
| 1 | 1 | 70 | 131 | 321 | 33.491 |
| 1 | 2 | 70 | 130 | 171 | 15.803 |
| 1 | 3 | 70 | 130 | 150 | 12.369 |
| 4 | 1 | 70 | 280 | 321 | 27.622 |
| 4 | 2 | 70 | 271 | 311 | 19.469 |
| 4 | 3 | 70 | 280 | 321 | 21.532 |

O maior p95 do núcleo foi 0,057657 ms e o maior p99 foi 0,069114 ms. As seis janelas ficaram dentro das metas de 0,5 ms e 1 ms. Houve **pico isolado de 7,985788 ms**. O teste não separou as possíveis contribuições de coleta, compilação e escalonamento. Cada janela inclui ticks sem entrada. Esses percentis não representam o custo exclusivo dos ticks com decisão.

| Fontes | Evidências admitidas | Avaliações | Pico de fila | Vagas ocupadas ao fim de cada janela | Marcadores finais | Descartes e saturação |
|---:|---:|---:|---:|---|---:|---:|
| 1 | 360 | 360 | 1 | 40, 40, 40 | 64 | 0 |
| 4 | 1.440 | 360 | 4 | 160, 160, 160 | 64 | 0 |

A ocupação mede registros lógicos. O crescimento líquido foi zero na segunda e terceira janelas das duas cargas. O histórico mantém no máximo 64 avaliações. Os resultados não estimam bytes totais da JVM.

### Sobrecarga e falha

Em outro ensaio, com relógio controlado, 40 amostras por tick por 1.200 ticks produziram 48.000 entradas. Destas, 9.600 excederam a captura, 28.552 foram rejeitadas pela fila, 9.600 foram admitidas e 248 ficaram pendentes. A soma fecha as 48.000 entradas. A fila atingiu 256. A memória chegou a 256 vagas e registrou 8.576 recusas de inserção **entre as evidências já admitidas**. A contagem de saturação não deve ser somada de novo ao total de entradas.

O relógio injetado também forçou três janelas consecutivas acima do orçamento. A observação suspendeu no tick 3.600 e só recomeçou em uma geração limpa mediante ativação explícita. Uma janela adequada entre violações zerou a sequência no teste de orçamento. Coordenadas inválidas e falha de cronômetro interromperam a coleta sem propagar mensagens internas para o administrador.

### Reprodução da medição isolada

Na raiz, usar Bash, `javac` do JDK 25, `java` do Java 21 e `JUNIT` apontando para o JAR Console Standalone 1.11.4.

```bash
set -eu
out=$(mktemp -d)
mkdir -p "$out/empty"
src=src/main/java/wasthatyou
test=src/test/java/wasthatyou
javac --release 21 --limit-modules java.base -Xlint:all -Werror \
  -classpath "$out/empty" -sourcepath "$out/empty" -d "$out/main" \
  $(find "$src/mind" -name '*.java' ! -path '*/ports/*' ! -path '*/evolution/*' | sort) \
  "$src"/awakening/*.java \
  "$src"/darkness/events/{PursuerTargetMemory,PursuerPerception,PursuerHuntRules,EncounterRules,PursuerLightRules}.java
javac --release 21 -Xlint:all -Werror -classpath "$out/main:$JUNIT" \
  -sourcepath "$out/empty" -d "$out/test" "$test"/awakening/*.java
java -Xms64m -Xmx256m -jar "$JUNIT" execute --class-path "$out/main:$out/test" \
  --scan-class-path --fail-if-no-tests --details summary
```

## Compatibilidade com o Reborn

**Resultados verificados fora do jogo**

- A comparação automatizada dos arquivos com `74eed9f` reproduziu integralmente `ListeningEntity` e `BlackoutEvents` ao retirar somente o encaminhamento físico, a chamada posterior ao aceite e os comentários correspondentes. O manifesto anterior foi reproduzido ao remover as duas referências novas. Nenhuma regra de IA, configuração de voz, classe de evento adicional ou recurso visual foi alterado.
- O ensaio diferencial executou 3.600 ticks por modo com as mesmas entradas e semente. A elegibilidade auditiva, a memória de alvo com prioridade visual e os valores seguintes do gerador do **ensaio** coincidiram em todos os quadros. Foram usados `PursuerPerception`, `PursuerHuntRules` e `PursuerTargetMemory` do projeto. O gerador do Minecraft e o corpo da entidade não participaram do ensaio.
- A inspeção do bytecode limita as chamadas diretas da integração a metadados da sessão, identificação da dimensão, verificação da thread e respostas administrativas. Os comandos utilizam a árvore real de literais. A verificação não aplica o mixin nem instancia um servidor.
- I01, I02, I03, I04, I11, I13 e I16 têm cobertura Java de sessão, isolamento, grafo, procedência, privacidade, limites e determinismo. I07–I10 seguem cobertas em simulação. A prova final de I12 e a parte de I01 relativa ao ciclo real do servidor permanecem pendentes. Nenhuma delegação, aprendizagem ou persistência foi introduzida.

**Validação em jogo pendente**

1. Instalar os pacotes originais e aprovar o build completo. Abrir servidor dedicado e mundo integrado. Confirmar aplicação do mixin, estado inicial desligado, permissão 2 e ausência de difusão das consultas.
2. Repetir em cópias equivalentes da mesma base, hardware, semente e sequência de entradas. Usar um e quatro jogadores, três janelas consecutivas de 1.200 ticks por cenário, com legado, observador desligado e observador ligado. Separar os comandos de controle das janelas de medição.
3. Comparar por tick spawn, proprietário, IA, progressão, eventos, iluminação, combate, dano, animações, sons, RNG, pacotes de jogo, gravações e permissões de voz. Exigir zero diferenças de efeitos. Verificar passos válidos, sons recusados, sonda administrativa, comparação, voz, DEAD SILENCE e ronda noturna.
4. Repetir troca de dimensão, parada, A/B/A e reinício após suspensão. Conferir descarte de fila, ausência de histórias cruzadas, tempos do adaptador Fabric e do núcleo, crescimento e picos. Qualquer divergência exige desligar a coleta e revisar a causa antes do aceite.

## Proposta da Fase 5 · Aguardando revisão

Após fechar as pendências de validação e obter aprovação, ensaiar a [persistência isolada](PERSISTENCE.md) com registros sintéticos em cópias descartáveis de dois mundos. Definir identidade local persistente e formato versionado. Testar ida e volta, interrupção, corrupção, versão futura, recuperação e restauração da cópia. Verificar hashes dos arquivos legados antes e depois. Manter amostras transitórias, áudio e identificadores pessoais fora do formato. Não importar dados do Reborn nem habilitar executores nesse ensaio.

A Fase 5 não foi iniciada.
