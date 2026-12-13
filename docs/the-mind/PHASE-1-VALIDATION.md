# Fase 1 · Relatório de validação e conformidade

**Resultado para revisão em 13 de dezembro de 2026** · [Interfaces](PHASE-1.md) · [Invariantes de referência](ARCHITECTURAL-INVARIANTS.md) · [Roadmap](ROADMAP.md)

Base aprovada `4d8e99e`. Código e testes verificados em `10a4a20`. A alteração subsequente é documental. Os treze documentos aprovados foram preservados. As adições de produção se restringem a `src/main/java/wasthatyou/mind`. A branch não altera inicialização do mod, recursos, configuração de build, IA, eventos, iluminação, modelos, animações, voz ou permissões.

## Resultados observados

Ambiente Linux Debian 13, Gradle 9.8.2, Fabric Loom 1.19.7, Temurin 25.0.5.1 com destino Java 21, JUnit Jupiter 5.11.4 e Console Standalone 1.11.4. A segunda execução isolada usou OpenJDK 21.0.13.

| Ensaio executado | Resultado |
|---|---|
| Compilação isolada dos 23 arquivos de produção com `--release 21 --limit-modules java.base -Xlint:all -Werror` | Aprovada. `jdeps --print-module-deps` retornou apenas `java.base`. |
| JUnit isolado, uma vez em cada JVM | 21 de 21 em Java 25 e 21 de 21 em Java 21. Nenhuma falha, interrupção ou exclusão. |
| Compilação em diretório novo sem `ports` e sem `evolution`, com caminho de fontes vazio | 16 de 16 em Java 21. Executados admissão, contratos e reprodução. A verificação do grafo completo e os testes dos contratos omitidos ficaram fora deste recorte. |
| Exemplo de [abertura de sessão](PHASE-1.md), compilado e executado com `java.base` | Entrada enfileirada, estímulo válido de 1201 até antes de 1600, ferramenta indisponível. As 14 capacidades descritas conferem com o código. |
| `bash gradlew test --rerun-tasks -x processResources --no-configuration-cache` | **259 de 259** em 66 classes de teste, incluindo 238 testes anteriores e 21 novos. Zero falhas, erros ou testes ignorados nos XML de `build/test-results/test`. |
| `bash gradlew build --continue --no-configuration-cache` | **Bloqueado**. `verifyPursuerAssets` exige os recursos V5.1 ausentes. `wtyUpdatePursuerAnimations` exige o modelo base V9.7 ausente. O preparo do áudio também avisou sobre a falta do pacote V4. |

A exclusão de `processResources` valeu apenas para a execução dos testes Java. O build completo manteve as duas verificações de recursos. Não houve substituição de arquivos, inicialização de cliente ou servidor, teste visual, medição em ticks reais nem validação de áudio. Os totais de diferentes execuções se sobrepõem.

## Evidências dos testes

| Classe | Casos | Verificação |
|---|---:|---|
| [AdmissionTest](../../src/test/java/wasthatyou/mind/AdmissionTest.java) | 8 | Origens, modalidade acústica, escopo, ciclo de vida, thread proprietária, tempo, repetição, sobrecarga, rodízio e células negativas. |
| [ContractsTest](../../src/test/java/wasthatyou/mind/ContractsTest.java) | 7 | Versões, manifesto imutável, duplicação, indisponibilidade, veto, retrato divergente, argumentos, orçamento, aceite e terminal. |
| [EvolutionContractsTest](../../src/test/java/wasthatyou/mind/EvolutionContractsTest.java) | 3 | Rejeição de confirmação sem nova evidência, região divergente, cobertura insuficiente, contagens impossíveis e sugestões fora do escopo. |
| [ArchitectureTest](../../src/test/java/wasthatyou/mind/ArchitectureTest.java) | 2 | Grafo compilado de dependências, módulos externos, tipos de diagnóstico, sentinelas e limite de representação. |
| [ReplayTest](../../src/test/java/wasthatyou/mind/ReplayTest.java) | 1 | Uma referência, 100 reproduções equivalentes e uma execução adicional sem diagnóstico. |

**Reprodução.** Cada passagem cria uma sessão independente com relógio, sensores e ferramenta de [teste](../../src/test/java/wasthatyou/mind/Fixtures.java). O som de sequência 31 captado no tick 1200 entra no tick 1201 depois de uma observação visual. A duplicata é recusada. O lote ordenado contém duas evidências. A entrada de verificação é o pedido 42, revisão 18 e janela de 1210 até antes de 1290. O teste compara toda a estrutura de valores, incluindo pedido, intenção, objetivo, estímulo, evidências, ordem, recusas e retrato de diagnóstico.

As 100 repetições coincidiram com a referência. A sequência foi indisponível, ocupado, verificação aceita, revisão de conhecimento obsoleta e prazo vencido. Houve uma consulta a `validate` do simulador e zero chamadas a `submit` por passagem. Sem trilha, os valores funcionais também coincidiram. Nenhuma fonte aleatória participa do cenário. O número de revisão é fornecido pelo teste. Planejamento, publicação de revisões e aprendizado ainda não existem.

**Saturação.** O teste enfileirou 256 relatos, enviou uma duplicata e tentou outras 20 inserções. O pico ficou em 256, o buffer manteve 256 eventos e registrou 21 sobrescritas. No vencimento, oito inspeções de uma fonte deixaram 248 pendentes. Em outro cenário, sete fontes com 12 relatos cada produziram lotes de 32 e 32, restando 20. Duas dimensões do mesmo tipo compartilharam oito vagas por tick.

## Como repetir

Para a suíte do repositório, usar o comando Gradle da tabela. Para testar apenas a fundação, executar em Bash na raiz com um JDK com `jdeps` e `JUNIT` apontando para o JAR Console Standalone 1.11.4. Nenhum arquivo do jogo é necessário neste recorte.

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
java -jar "$JUNIT" execute --class-path "$out/main:$out/test" \
  --scan-class-path --fail-if-no-tests --details summary
```

Para repetir o isolamento adicional, usar outra pasta de saída e substituir a seleção de fontes principais por `find "$main" -name '*.java' ! -path '*/ports/*' ! -path '*/evolution/*'`. Compilar apenas `Fixtures`, `AdmissionTest`, `ContractsTest` e `ReplayTest` em testes.

## Matriz de conformidade

“Verificada” cobre o recorte executável desta fase. “Parcial” distingue verificações de contrato de um ensaio futuro em operação. “Pendente” indica que o componente ainda não existe.

| Regra | Estado | Evidência e limite |
|---|---|---|
| I01 · Identidade | Parcial | Trocas de save, token, geração, episódio e dimensão recusadas. Encerramento invalida entradas. Geração de tokens, reabertura real e histórico dependem de integração. |
| I02 · Dependências | Verificada | `jdeps` inspeciona referências de classes, agrupa tipos aninhados pelo tipo externo e verifica os sete pacotes. A lista de importações permitidas e a busca em profundidade rejeitam ciclos entre tipos de topo. |
| I03 · Escritor único | Parcial | Uma thread por sessão e lotes imutáveis. Publicação de revisões canônicas pendente. |
| I04 · Procedência | Verificada | Admissão por origem vinculada, contexto, tempo e finalidade. Recusas administrativas não geram evidência. Autenticidade física de sensores futuros ainda dependerá do adaptador. |
| I05 · Limites de inferência | Parcial | Hipótese não é entrada de sensor e não há posição viva de jogador. Teste de escolha perante alvo oculto depende de planejador. |
| I06 · Derivações | Pendente | Não há grafo de premissas ou revogação transitiva. |
| I07 · Emissor único | Parcial | Registro duplicado rejeitado e nenhuma chamada de envio. Roteamento de efeitos ainda não existe. |
| I08 · Corpo e modo | Parcial | Modos de origem e descoberta restritos. Controlador, eventos e posse do corpo intactos. |
| I09 · Revalidação física | Pendente | O registro oferece verificação prévia. Não há efeito ou executor ligado. |
| I10 · Terminais | Parcial | Aceite, prazo, custo, desfecho e referências validados. Reconciliação e aplicação única por reserva dependem do árbitro. |
| I11 · Privacidade | Verificada | Voz e diálogo sem registro, portas privadas isoladas, eventos fechados e sentinelas ausentes da trilha. Revogação durante reprodução real permanece com o sistema de origem. |
| I12 · Observação inerte | Parcial | Nenhum ponto de entrada do jogo usa este módulo. Comparação integrada de RNG, mundo e pacotes pertence à Fase 4. |
| I13 · Limites | Verificada | Filas, cotas, contadores, retenção e sobrescrita testados. A representação textual UTF-8 de cada combinação de modo, etapa e motivo fica em até 512 bytes com campos numéricos máximos. Não se mediu o tamanho de objetos na JVM. |
| I14 · Migração | Pendente | Nenhuma leitura ou escrita persistente. |
| I15 · Experiência | Parcial | Um resultado de chegada isolado não confirma a hipótese. Atribuição causal e ganho real de competência ainda não são calculados. |
| I16 · Determinismo | Verificada | 100 reproduções equivalentes da fundação e comparação adicional sem trilha. |
| I17 · Retorno | Pendente | Permanecem os emissores atuais. Nenhuma transferência a reverter. |

## Proposta da Fase 2 · Aguardando revisão

1. Manter a composição de simulação e aceitar apenas som comum sintético no primeiro índice em RAM. Usar um único escritor e publicar uma visão imutável por lote, com consultas por contexto, episódio, predicado, célula, finalidade e tick.
2. Separar identidade técnica do relato e suporte independente. Repetir o mesmo evento por dois caminhos não aumenta a confiança. Na ausência de correlação segura, agrupar coincidências da mesma modalidade, célula, episódio e tick.
3. Responder desconhecido diante de conflito no mesmo período. Limitar derivações à profundidade quatro, rejeitar ciclos e herdar o menor prazo, a confiança mais baixa e a interseção das finalidades. Invalidar descendentes na mesma revisão em que uma premissa for revogada.
4. Definir e testar limites de registros, índices e trabalho de invalidação antes de aceitar a fase. Cobrir vencimento exato, saturação, ordem equivalente, dimensões, troca de sessão, perda de suporte e leitores antigos. Repetir os testes da Fase 1.
5. Ensaiar o retorno descartando o estado volátil e invalidando os vínculos. Nenhuma persistência, integração de servidor, decisão, experiência aprendida ou ação pertence a esse ensaio.

A proposta depende de revisão explícita. A entrega termina na Fase 1.
