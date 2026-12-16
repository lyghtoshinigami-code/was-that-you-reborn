# Como reproduzir o laboratório do Pursuer

Use um checkout de desenvolvimento com o histórico da branch `pursuer-definitive-overhaul`. Foram usados Linux, JDK 25, alvo Java 21, Gradle Wrapper, Loom 1.19.7, Minecraft 1.21.1, Fabric Loader 0.20.1, GeckoLib 4.9.2, Simple Voice Chat 2.6.20 e Python 3. A primeira resolução requer acesso aos repositórios configurados no projeto. Depois de preencher o cache, pode-se acrescentar `--offline` aos comandos de Gradle e ao script das arenas. Execute um servidor por vez.

## Referência com o mesmo instrumento

O commit `19bd5aa` contém as arenas iniciais com altura corrigida. Sua árvore de produção é idêntica à de `3cf7b94`. O patch isolado de `4675e96` acrescenta a contagem de consultas do Minecraft e o campo no CSV. Use um diretório vizinho novo. Os comandos preservam o checkout em uso.

```bash
git worktree add --detach ../wty-before 19bd5aa
git show 4675e96 -- src/gametest scripts/pursuer-metrics.py | git -C ../wty-before apply
git -C ../wty-before diff --exit-code 3cf7b94 -- src/main
(cd ../wty-before && scripts/pursuer-lab.sh -PlabSeeds=17,83) > antes.log 2>&1
```

Na referência, a tarefa retorna falha ao final das rotas incompletas. Confira se as 20 linhas existem e examine a causa da falha no log. O servidor continua medindo depois da primeira rota perdida.

```bash
grep -c '^WTY_LAB,' antes.log
scripts/pursuer-lab.sh -PlabRoutesOnly -PlabSeeds=17,83 > depois.log 2>&1
python3 scripts/pursuer-metrics.py antes.log depois.log > comparacao.csv
scripts/pursuer-lab.sh -PlabRoutesOnly -PlabSeeds=3,5,11,27,49,101,302,507 > extra.log 2>&1
python3 scripts/pursuer-metrics.py extra.log > extra.csv
```

O comparador rejeita pares diferentes e linhas duplicadas. Em `comparacao.csv`, a execução 1 é a referência e a 2 é a nova implementação. Em `extra.csv` há uma única execução da nova implementação. As seeds controlam a montagem do cenário, a posição lateral inicial e o RNG da entidade. O mundo plano de GameTest usa a seed de mundo do servidor de testes. Algumas arenas são fixas e variam apenas a posição inicial ou o RNG. A primeira posição tem z relativo 12 e a segunda 12,45. O desvio em U inicia em x 11 e as demais em x 4.

## Comportamento, colisão e perfil

```bash
scripts/pursuer-lab.sh -PlabProfile -PlabSoak=36000 \
  -PlabScenes=LIGHT,MAZE,JUNGLE,PLATFORM -PlabSeeds=17,83 > perfil.log 2>&1
grep -E 'WTY_SOAK|WTY_FAILURE|All .* tests passed' perfil.log
java scripts/PursuerProfile.java build/pursuer-lab.jfr
```

Sem `-PlabRoutesOnly`, as provas de ciclo de vida rodam em lotes separados, pois o controlador permite uma única manifestação física por servidor. A patrulha aceita de 400 a 39.000 ticks e usa 2.400 por padrão. O script limita o processo de jogo a 2 GiB de heap. O perfil é opcional. O resumo usa amostras de execução cuja pilha contém `ListeningEntity.tick` e atribui a amostra ao primeiro método do mod no topo dessa pilha. O peso amostrado de alocações estima o volume acumulado de objetos criados. A linha de GC cobre a JVM inteira, incluindo inicialização. Guarde a gravação antes da próxima execução com perfil.

Os resultados de GameTest ficam em `build/pursuer-lab.xml` e o mundo descartável em `build/pursuer-lab`. Cada rodada pode substituir o XML anterior. Se o processo abortar, confira o horário do arquivo. O laboratório reinicializa a memória espacial no mundo de prova. Use somente o servidor descartável do script. Para detalhar uma falha, execute por exemplo

```bash
WTY_PURSUER_TRACE=1 scripts/pursuer-lab.sh -PlabRoutesOnly \
  -PlabScenes=MAZE,LIGHT -PlabSeeds=17 > rastreio.log 2>&1
```

As linhas `TRACE`, `LOCAL` e `ROUTE` incluem posição, destino, movimento, rejeição e progresso. Desative o rastreio antes de comparar custos.

## Compilação e outras provas

```bash
./gradlew test --no-configuration-cache -PwtyAtmosphereMods=false \
  -x verifyPursuerAssets -x verifyPursuerV9Assets \
  -x wtyUpdatePursuerAnimations -x prepareWtyDarknessAudio
python3 -m unittest discover -s voice-engine -p 'test_*.py'
(cd ../wty-before && java -cp build/classes/java/main scripts/PursuerGraphLab.java)
java -cp build/classes/java/main scripts/PursuerGraphLab.java
git diff --exit-code 3cf7b94 -- src/main/resources/assets
scripts/pursuer-audio-test.sh
```

O último comando inicializa o carregador Fabric em modo cliente sem lançar a janela ou o dispositivo de áudio. Ele compara o PCM das oito amostras com um controle de outro namespace, confirma reutilização e limpa o cache. Para conferir o empacotamento técnico sem recursos externos, substitua a tarefa `test` por `build` e mantenha as mesmas exclusões. O JAR assim gerado é incompleto e não deve ser distribuído.

A simulação de grafo usa as classes compiladas pelos passos anteriores. Cada chamada tem orçamento de 192 expansões e um objetivo a pelo menos 22 células. A profundidade antiga de 16 impede chegar em uma chamada. O resultado serve para medir o horizonte do planejador.

O script de servidor e o comando de testes acima excluem a importação e verificação dos pacotes externos e os mods opcionais de atmosfera. O marcador em `src/gametest/resources` ativa o código V10 apenas no laboratório. Os mixins de medição também pertencem a esse conjunto de fontes. O laboratório não instala recursos no jogo do usuário.

Para validar a distribuição, prepare uma cópia com os pacotes originais V5.1, V9.7 e V10 e o pacote de áudio V4 conforme a documentação do projeto. Execute a compilação normal sem exclusões e o cliente de desenvolvimento nesse checkout. Os instaladores e as tarefas de atualização do projeto podem importar arquivos locais. Não os execute sobre arte em edição sem preservar os originais.

```bash
./gradlew build --no-configuration-cache
./gradlew runClient --no-configuration-cache
```

No cliente, confira o contato de cada pé em caminhada, corrida, perseguição noturna e mudança de superfície. Confira a mandíbula no início e no fim dos ciclos e a retomada depois de sair da câmera. Em multiplayer, teste voz desativada, grupo privado, autorização de volume e revogação. Compare floresta e caverna geradas naturalmente com a mesma seed, local e equipamento nos dois commits.
