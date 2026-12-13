# Fase 5 · Persistent Existence

O histórico do THE MIND passa a acompanhar o save. O observador continua desligado a cada abertura. Um fato histórico só responde se houve recorrência regional corroborada. Ele não fornece posição atual, identifica um jogador ou autoriza uma ação.

[Validação, integridade e desempenho](PHASE-5-VALIDATION.md) · [Contrato de persistência](PERSISTENCE.md) · [Operação da Fase 4](PHASE-4.md)

## Identidade e ciclo de vida

| Conceito | Duração e origem |
|---|---|
| Identidade cognitiva | Um UUID aleatório criado fora da thread do servidor na primeira ativação explícita sem arquivo anterior. A gravação e a releitura precisam ser confirmadas antes da primeira observação. O identificador acompanha o arquivo mesmo que a pasta mude de nome. |
| Sessão | Um token aleatório por abertura do servidor. Uma sessão reúne todas as dimensões, também após reiniciar o observador. O token nunca vai para o disco. |
| Geração | Incremento local a cada ativação efetiva. A memória de trabalho, as candidatas, as avaliações e o orçamento começam limpos. Repetir `on` durante a mesma ativação é idempotente. |
| Manifestação | O corpo permanece sob controle do Reborn. Sua criação, transformação ou substituição não redefine a identidade. O arquivo não contém referência ao corpo ou ao seu proprietário. |

O caminho serve apenas para localizar o diretório de dados. Clonar um save completo clona a história e a identidade até aquele ponto. As cópias têm sessões, filas e arquivos independentes. Não existe um índice global de mundos. A geração dos identificadores usa o Java no trabalhador de armazenamento, fora do RNG do jogo.

[MindInitializer](../../src/main/java/wasthatyou/awakening/fabric/MindInitializer.java) instala um [MindSavedData](../../src/main/java/wasthatyou/persistence/MindSavedData.java) com chave `wty_mind` no armazenamento do Overworld. O [ObserverRuntime](../../src/main/java/wasthatyou/awakening/ObserverRuntime.java) mantém a projeção histórica do save separada da geração de observação. Abrir um mundo sem arquivo e consultar diagnósticos não cria dados. O estado `STARTING` aguarda a abertura ou criação sem aceitar sons. `off` limpa a geração e solicita um salvamento do histórico pendente. Fechar o mundo também solicita a gravação e encerra o trabalhador.

## Quatro responsabilidades de memória

| Categoria | Contrato e política |
|---|---|
| Operacional | [SharedKnowledge](../../src/main/java/wasthatyou/mind/knowledge/SharedKnowledge.java) publica uma revisão por tick. Evidência direta de som ordinário vale 400 ticks desde a captura. Limites de 256 vagas, 64 marcadores e 128 candidatas temporárias de consolidação por geração. |
| Consolidada | [RegionalMemory](../../src/main/java/wasthatyou/mind/knowledge/RegionalMemory.java) implementa [ConsolidatedKnowledge](../../src/main/java/wasthatyou/mind/knowledge/ConsolidatedKnowledge.java). A consulta exige identidade, dimensão, região e tipo de afirmação. O resultado histórico contém o suporte do par mais recente. Não implementa uma entrada de sensor, um estímulo ou uma premissa executável. |
| Episódica | [Experience.Episode](../../src/main/java/wasthatyou/mind/evolution/Experience.java) e [ExperienceHistory](../../src/main/java/wasthatyou/mind/evolution/ExperienceHistory.java) reservam acontecimentos com resultado verificável. A Fase 5 não grava experiências nem infere sucesso. |
| Semântica | [Memory.Semantic](../../src/main/java/wasthatyou/mind/knowledge/Memory.java), regras e hipóteses permanecem como contratos de consulta e representação. Não há generalização semântica persistida. |

A restauração constrói somente o histórico. O [SoundObserver](../../src/main/java/wasthatyou/mind/foundation/SoundObserver.java) continua raciocinando sobre a revisão operacional corrente. Nem o restaurador nem o histórico podem enfileirar observações ou registrar ferramentas. A fase preserva o isolamento de voz, consentimento e revogação. Os dados de PresenceMemory, adaptação, eventos, manifestações, fala e permissões continuam sob seus próprios sistemas.

## Política 1 de consolidação

A única afirmação durável é que **ocorreram dois sinais físicos distintos na mesma região**. Não há atribuição de residência, hábito, emissor ou ocupação atual.

1. [Consolidation](../../src/main/java/wasthatyou/mind/knowledge/Consolidation.java) considera a evidência que efetivamente criou um fato canônico visível após a resolução do lote. Exige `PURSUER_SOUND`, modo ordinário, confiança direta, finalidade original admissível e validade. Uma proposta, hipótese, duplicata ou admissão que perdeu a disputa por uma vaga não basta.
2. A chave temporária exige mesmo save, geração, dimensão, episódio e célula regional de 8 × 4 × 8 blocos. Um relato isolado fica só em RAM. A entrada mais antiga cede espaço ao atingir 128 candidatas.
3. São necessárias duas capturas válidas separadas por pelo menos 40 ticks, com a primeira ainda válida quando a segunda é admitida. Dentro de uma sequência rápida, cada captura elegível substitui a candidata anterior. O intervalo mínimo de dois segundos nominais a 20 TPS reduz a contagem repetida de passos. A janela máxima é exclusiva em 400 ticks. Identificadores causais disponíveis passam pela deduplicação da memória e o mesmo identificador conhecido não vale duas vezes.
4. A independência é operacional. O adaptador atual não identifica emissores nem fornece um ID causal físico. A separação temporal entre fatos admitidos não prova a existência de duas pessoas, silêncio do mundo ou causas físicas distintas em situações de perda de dados. A conclusão fica restrita à recorrência regional. O limiar é uma decisão de engenharia sujeita à revisão.
5. Uma promoção consome o par. Uma nova confirmação requer outro par posterior. Uma retirada ou contradição referente a uma premissa exata ainda rastreável muda o estado para `WITHDRAWN` ou `DISPUTED`. O registro deixa de responder à consulta, inclusive após recarga. Um novo par íntegro pode restabelecer o suporte. O observador do jogo continua recebendo apenas detecções positivas. Refutações e retiradas foram exercitadas em simulação.
6. A expiração operacional solta as referências ao par sem apagar a conclusão histórica. O histórico expira após 168.000 ticks processados desde a última confirmação, equivalentes a sete dias lógicos. O relógio não avança com tempo offline, observação desligada ou comandos de horário. Ao atingir 512 registros, remover primeiro os vencidos e depois o de confirmação mais antiga, com desempate estável por dimensão e célula. Invalidação, expiração e pressão de capacidade têm contadores separados.

## Armazenamento e integridade

O [formato 1.0](../../src/main/java/wasthatyou/persistence/ArchiveCodec.java) usa NBT sem compressão em `data/wty_mind.dat`. A raiz contém `data.snapshot`, um vetor de bytes com esquema fechado. Essa representação especializada mantém a estrutura lógica da proposta de persistência para os campos utilizados. O tick lógico também identifica a revisão durável. A chave de região substitui IDs de registros sequenciais. A versão 1 não aceita referências entre registros, ciclos, experiências, importações nem cadeias de texto livre.

- O conteúdo inclui versão principal e secundária, política, identidade da criatura, tick, seis contadores, quantidade e lista ordenada de registros. Cada registro contém dimensão, célula, dois instantes lógicos e estado de suporte. O tipo de origem e a finalidade histórica são fixos pela política. A dimensão admite até 128 bytes ASCII válidos. Um registro usa no máximo 158 bytes. O teto de leitura e gravação é 1 MiB por arquivo.
- O leitor valida tamanho antes da alocação, estrutura do envelope, comprimento, SHA-256, versões e política exatas, identidade, contagens, chaves únicas, ordem, coordenadas, prazos e suporte. Bytes extras, truncamento e tipos desconhecidos bloqueiam a abertura. O resumo verifica danos acidentais. Quem pode alterar o arquivo também pode recalcular o resumo.
- Não se gravam UUIDs de jogador, posições de bloco, amostras brutas, trajetórias, texto, áudio, transcrições, material vocal, perfis, alvos, sessão, geração, filas, permissões, reservas ou planos. O sistema não lê o histórico legado.

### Escrita e falhas

O adaptador registra o objeto diretamente no armazenamento do Overworld. A leitura própria distingue ausência de falha de leitura, que o fluxo padrão de criação do Minecraft pode tratar da mesma forma. A thread do servidor marca `setDirty()` e captura uma revisão imutável no salvamento normal, ao desligar ou na parada. A sobrecarga de `SavedData.save(File, ...)` evita a escrita direta do método padrão, que limpa a marca de alteração mesmo após uma exceção de E/S. A confirmação visível é a última revisão relida e validada.

[ArchiveWorker](../../src/main/java/wasthatyou/persistence/ArchiveWorker.java) tem um trabalhador por abertura. Uma imagem em curso e uma pendente são suficientes. Se houver vários pedidos durante a gravação, vence a imagem pendente mais recente. Toda E/S de arquivo e o cálculo do resumo acontecem nesse trabalhador. O ciclo normal não aguarda o disco. Somente na parada o encerramento aguarda até dois segundos e solicita interrupção em caso de atraso. Uma operação de sistema não interrompível pode sobreviver a esse prazo. Gravações sem confirmação permanecem incertas.

[WorldStore](../../src/main/java/wasthatyou/persistence/WorldStore.java) verifica a identidade e a revisão anterior sob trava local. Grava `.next`, força os bytes no canal e valida a releitura. Se houver um primário válido, grava e verifica `.bak.next`, publica `.bak` e o verifica. Por fim confirma que o primário não foi alterado, substitui por movimento atômico e relê o resultado. O backup contém a revisão anterior. A primeira criação ainda não tem backup. A ausência de suporte a movimento atômico bloqueia a escrita. A garantia se limita à revisão confirmada e ao comportamento do sistema de arquivos. Não há transação com os demais arquivos do mundo nem garantia contra perda total de energia ou alterações externas concorrentes.

| Estado | Interpretação |
|---|---|
| `LOADING`, `ABSENT`, `CREATING` | Leitura pendente, ausência limpa ou criação explicitamente solicitada. |
| `READY`, `SAVING` | Há uma revisão confirmada. Durante a escrita os diagnósticos continuam mostrando a última confirmação. |
| `UNREADABLE`, `INCOMPATIBLE` | Dados ausentes com fragmentos, corrupção, erro de leitura, formato ou política desconhecida. Preservar o original. |
| `WRITE_FAILED` | Falha de escrita ou confirmação. A próxima verificação suspende a coleta. Reativar não permite sobrescrever o arquivo. |

### Recuperação conservadora

1. Parar o servidor e fazer uma cópia integral verificável do save, incluindo os arquivos `wty_mind.dat*`. Preservar o original para análise.
2. Se o primário íntegro existe, a próxima abertura o utiliza. Uma imagem temporária nunca vence um primário validado. Uma versão futura requer um leitor compatível. Não efetuar downgrade.
3. Se o primário falhou, testar a última cópia conhecida em um clone descartável, mantendo o arquivo danificado separado. A cópia anterior deve ocupar o nome `data/wty_mind.dat` no clone. Confirmar abertura, identidade, revisão, contagens e hashes dos dados legados antes de qualquer restauração. A recuperação pode perder revisões posteriores ao backup.
4. Se não houver cópia íntegra, preservar os arquivos e manter o observador desligado. A Fase 5 não inicia migrações ou reparos automáticos.

## Diagnósticos administrativos

Os oito comandos anteriores continuam sob permissão 2. O [painel administrativo](../../src/main/java/wasthatyou/awakening/AdminView.java) acrescenta três leituras disponíveis inclusive com a coleta desligada.

| Comando | Como interpretar |
|---|---|
| `/wtymind memory` | Fatos operacionais desta geração, registros restaurados na abertura, promoções novas, regiões com suporte, ocupação e relógio. Registros restaurados podem incluir disputas. Mostra também as categorias reservadas. |
| `/wtymind persistence` | Estado, versão, política, bytes confirmados, revisão verificada, gravações e custo da E/S em nanossegundos. Uma imagem pendente ainda não conta como gravada. |
| `/wtymind evolution` | Promoções, reconfirmações, invalidações por motivo e perdas por validade ou capacidade. Os totais acumulados incluem a parte restaurada e as alterações em RAM ainda não confirmadas. |
| `/wtymind performance` | Além dos percentis, passa a mostrar o tick do maior custo do núcleo na geração, entradas, fila restante e presença de avaliação. |

A evolução exibida é a do acervo verificável. Nenhuma métrica concede competência, personalidade, autoridade ou aprendizado autônomo.
