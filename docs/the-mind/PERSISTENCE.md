# Persistência e migração

A [Fase 5](PHASE-5.md) documenta o formato físico 1.0 e a recuperação. A [Fase 6](PHASE-6.md) acrescenta os episódios ao formato 1.1 e mantém a leitura de 1.0. O esquema ilustrativo abaixo pertence à proposta inicial.

**Proposta 1.0** — um SavedData chamado `wty_mind` no armazenamento do Overworld de cada save. Dimensões são escopos de registros. O adaptador Fabric cria um contexto por instância do servidor, encerra filas na parada e solta as referências. O domínio recebe valores imutáveis. Sem singleton compartilhado entre servidores, banco adicional ou gravações por jogador fora do save.

## Formato lógico ilustrativo

```json
{
  "format": {"major":1,"minor":0},
  "world":"w1",
  "revision":18,
  "logicalTick":1201,
  "nextRecord":42,
  "policyRevision":1,
  "records":[],
  "experiences":[],
  "aggregates":[],
  "imports":[]
}
```

A representação física seria NBT. Os registros seguem o [modelo de conhecimento](KNOWLEDGE-MODEL.md). O identificador local do save nasce uma vez. Clonar um save clona sua história, sem ligação entre as instâncias. A sessão recebe token novo a cada abertura. O contador lógico avança com ticks processados, nunca pela hora do dia, comando de tempo ou relógio externo. Tempo offline não aumenta competência.

| Classe | Limite inicial | Retenção e descarte |
|---|---|---|
| Observação bruta, posição precisa, som, indício ativo | Fila comum 256, até 128 indícios ativos | RAM. Vencer pelo menor prazo do sensor e episódio. Descartar na troca de contexto. |
| Evidência histórica minimizada e fatos | 512 registros somados | Até sete dias de ticks processados desde a última confirmação independente. Expiração antes de descarte por antiguidade. |
| Hipóteses e derivações | 128 registros somados | Até um dia de ticks e nunca além dos pais. Reavaliar na leitura. |
| Experiências concluídas | 256 | Até sete dias de ticks. Guardar referências locais e resultado categórico sem dados de voz. |
| Agregados | 128 chaves de ferramenta, versão, contexto e resultado | Recalcular das experiências retidas. Remover chaves sem suporte. |
| Importações e tamanho total | 16 lotes e 1 MiB de NBT não comprimido | Limitar também cada registro a 2 KiB, oito premissas e strings a 128 bytes. Rejeitar excesso antes de alocar coleções. |

Um dia lógico equivale a 24.000 ticks. Esses tetos são hipóteses de engenharia a medir. Remover primeiro entradas vencidas, depois as menos recentes, com ID estável como desempate. Invalidar descendentes e agregados antes de disponibilizar uma nova revisão. Se ainda faltar espaço, recusar a gravação candidata e sinalizar pressão. Nunca truncar um registro para fazê-lo caber.

**Não persistir** jogadores ou entidades Java, UUIDs reais de jogadores, sessões ativas, reservas, caminhos, comandos, voz, texto livre, alvos vivos, filas ou propostas pendentes. Registros duráveis usam região, contexto e identificação local de episódio sem chave reversível para uma pessoa. Não deduzir continuidade individual entre sessões. A identidade persistente é a da criatura.

## Carga, falha e recuperação

1. Distinguir ausência legítima de erro de leitura. Criar arquivo apenas em save novo ou ativação explícita sem arquivo prévio. Diante de falha ambígua, bloquear escrita e manter o legado.
2. Conferir versão, limites, tipos, IDs, sequência, dimensão, referências, ciclos e prazos. Uma versão futura sem leitor compatível fica preservada e sem gravação. Nunca efetuar downgrade implícito.
3. Para migrar, criar backup verificado do save em ponto consistente, registrar versão e resumo de integridade. Aplicar transformações puras adjacentes em cópia, revalidar e testar releitura. Uma migração repetida sobre o destino deve ser uma operação neutra.
4. Publicar somente uma revisão validada. Marcar alterações duráveis com setDirty no servidor. Usar o salvamento normal do mundo. Não assumir atomicidade entre arquivos nem prometer recuperação de ticks ainda não salvos. Falha de escrita suspende novas mutações cognitivas.
5. Se a abertura seguinte falhar, manter o original intacto, isolar o novo repositório e restaurar a cópia verificada com servidor parado. Conferir integridade e contagens antes de reativar. Reentrada nunca repete uma ação.

## Convivência com PresenceMemory

No observador, consumir apenas projeções minimizadas em RAM. Inicialmente PresenceMemory continua sendo a referência histórica legada. Nenhuma importação automática. Uma futura importação exige ensaio em cópia, filtro por origem e lista positiva, por exemplo visitas históricas de região com dimensão válida. Não importar chaves compostas, itens, identidades, amostras acústicas ou registros sem origem suficiente. Agregados legados não contam como episódios independentes.

Deduplicar por impressão do lote minimizado, versão do conversor e ID local determinístico. Em uma troca de proprietário, congelar o gravador antigo, reconciliar a revisão, ativar o escritor único e servir consultas compatíveis por projeção. Até existir retorno testado, não transferir escrita. Na reversão, restaurar o legado preservado e isolar revisões novas. Declarar explicitamente a eventual perda das experiências posteriores ao ponto de restauração. VoiceConsent, arquivos de fala, marcos e adaptação permanecem intocados.

**Aceite** — round-trip sem mudança semântica, migração repetível, teste de arquivo truncado, referência circular, versão futura, limite excedido, falha antes e depois da gravação, alternância de dois saves e restauração de backup sem reexecução.
