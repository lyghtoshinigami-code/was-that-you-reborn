# Diagnóstico desde o primeiro ensaio

A operação atual está em [Fase 6](PHASE-6.md). A proposta abaixo registra o desenho original da Fase 0.

Hoje existem `/wtydark status`, `/wtydark ai status` e `/wtypresence memory`. São referências operacionais do legado. Nenhum comando THE MIND é criado nesta fase. O primeiro ensaio usa um coletor em memória e testes puros. Uma futura leitura administrativa local deve exigir o mesmo nível 2 dos diagnósticos existentes.

## Pergunta central

Para cada decisão, identificar o que foi percebido, o que foi excluído, qual regra produziu a hipótese, por que uma opção venceu, quem autorizou, o que ocorreu e o que mudou. Usar IDs opacos locais do ciclo, evidência, pedido e reserva. Registrar tick, versão, modo, orçamento e motivo enumerado, inclusive quando nada for feito.

```json
[
  {"tick":1201,"stage":"admission","id":"ev-17","reason":"valid_world_sound"},
  {"tick":1210,"stage":"decision","goal":"inspect-2","basis":["ev-17"],"revision":18,"request":"r42"},
  {"tick":1210,"stage":"authority","request":"r42","generation":4,"lease":"m8","reason":"accepted"},
  {"tick":1241,"stage":"terminal","request":"r42","reason":"reached_sample"},
  {"tick":1242,"stage":"learning","request":"r42","reason":"insufficient_coverage"}
]
```

Exemplo simulado em modo delegado. Em observador, a trilha termina em `would_request` e nunca contém aceite real. Resultados reais do legado têm origem separada. A opção rejeitada pode registrar `missing_evidence`, `wrong_mode`, `stale`, `busy`, `budget` ou `unsupported`. Nenhum motivo administrativo volta como evidência.

## Operação e métricas

- Buffer circular de 256 eventos por servidor, até 512 bytes por evento. Descartar o mais antigo e contar sobrescritas. Apenas RAM, limpo na parada. Diagnósticos desligados não afetam decisões.
- Não registrar voz, texto de jogador, nomes, UUID real, tokens de permissão, coordenadas absolutas, caminhos de arquivo ou parâmetros livres. Testar redação com valores sentinela. Nenhum envio externo.
- Contar por versão e capacidade entradas recebidas, admitidas, rejeitadas por motivo, duplicatas, expirações, fila máxima, descartes e terminais. Conferir que aceites = terminais únicos + pedidos ativos. Recusas ficam fora dessa equação.
- Medir por tick duração do núcleo e adaptadores, p50, p95, p99, pico, profundidade de fila e número de candidatos. Janela de 1.200 ticks. Comparar com execução legada no mesmo cenário, hardware e semente. Meta inicial do núcleo p95 até 0,5 ms e p99 até 1 ms. Não são medições atuais.
- Em três janelas consecutivas acima do orçamento, suspender propostas e sinalizar retorno seguro. Uma única violação de posse, privacidade ou efeito duplicado bloqueia imediatamente a capacidade. Contadores saturam sem criar chaves por jogador.
- Para reprodução, usar relógio injetado, ordenação estável, versões fixas, gerador isolado e eventos sintéticos. Comparar decisões e revisões sem timestamps de desempenho. Nunca reconstruir uma fala ou trajetória privada para reproduzir um erro.

## Roteiro de investigação

| Sintoma | Verificação | Conduta |
|---|---|---|
| Duas manifestações | Comparar geração, vaga e confirmações por tick. | Bloquear novas concessões, reconciliar com o controlador. |
| Rastreio indevido | Conferir origem, propósito, idade e dimensão de cada premissa. | Invalidar a cadeia e substituir a entrada por desconhecido. |
| Ausência de decisão | Separar espera válida de orçamento, falta de evidência e recurso ocupado. | Nenhum pedido forçado. Reproduzir o lote mínimo. |
| Cancelamento pendente | Conferir prazo, invalidação e recibo de limpeza. | Isolar o recurso se não houver confirmação em 20 ticks. |
| Aprendizado sem experiência | Comparar IDs causais, terminais e denominadores. | Recalcular a projeção e excluir episódios administrativos. |

**Aceite** — um teste reconstrói a causa de cada escolha e recusa de um cenário, outro demonstra equivalência com o coletor desligado. Sob sobrecarga, o buffer e as filas permanecem limitados e nenhum terminal é perdido.
