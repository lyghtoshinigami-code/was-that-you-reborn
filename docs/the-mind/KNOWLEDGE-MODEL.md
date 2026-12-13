# Conhecimento e evolução · contrato 1.0

O repositório cognitivo é a única fonte consultável pelo planejamento compartilhado. Sensores continuam donos da detecção e cada ferramenta conserva o estado necessário à execução. Ter acesso a um objeto do servidor não concede permissão para publicar seus campos.

## Tipos e validade

| Tipo | Critério de entrada | Exemplo e uso permitido |
|---|---|---|
| Observação | Relato bruto de sensor registrado, antes da validação. | Um pulso ocorreu. Só a admissão pode ler. |
| Evidência | Origem, modalidade, escopo, tempo e legitimidade verificados. | Som em uma célula no tick 1200. Investigar a amostra enquanto válida. |
| Fato conhecido | Afirmação estrita sustentada por evidência direta adequada ao predicado. | “Houve um som ali” não identifica quem o emitiu. |
| Hipótese | Explicação acompanhada de previsão e condição de refutação. | “Esta passagem volta a ser usada”. Pode motivar observação. |
| Experiência | Vínculo entre objetivo, alternativas, tentativa, resultado terminal e contexto. | Uma visita foi concluída, porém sem visão suficiente. Não prova ausência. |
| Conhecimento derivado | Regra versionada aplicada a premissas rastreáveis. | Duas visitas independentes tornam uma área candidata a nova observação. |
| Desatualizado | Prazo expirado, premissa revogada ou contexto incompatível. | Uma passagem vista ontem só sustenta história, nunca navegabilidade presente. |
| Desconhecido | Consulta sem suporte admissível, inclusive conflito não resolvido. | Ausência de som não equivale a sala vazia. |

Os dois últimos são estados de consulta. Uma observação rejeitada nunca vira memória negativa. O registro histórico “foi visto” pode continuar verdadeiro depois de expirar a estimativa “está aqui”.

## Registro admitido

Exemplo fictício. Cada ID é local ao save. A sessão impede reutilizar sinais após reconexão. As posições compartilhadas são regiões de 8 × 4 × 8 blocos, arredondadas para baixo também em coordenadas negativas. Precisão adicional permanece no executor.

```json
{
  "schema": "mind.evidence/1.0",
  "id": "ev-17",
  "world": "w1",
  "session": "s7",
  "dimension": "minecraft:overworld",
  "episode": "ep-3",
  "source": {"tool": "pursuer", "sensor": "world_sound", "sequence": 31},
  "mode": "ordinary",
  "observedAt": 1200,
  "acquiredAt": 1201,
  "validUntil": 1600,
  "claim": {"predicate": "sound_at", "cell": [4, 16, -2], "subject": null},
  "confidence": "direct",
  "scope": "episode",
  "purposes": ["investigate"],
  "parents": []
}
```

O envelope comum exige versão, ID, origem, mundo, dimensão, episódio, tempos, escopo, usos e referências. Toda derivação registra também a regra e sua versão. Confiança pode ser inaplicável para contagens ou resultado mecânico, com motivo explícito. O prazo é exclusivo e parte da captura. Uma amostra atrasada não ganha tempo. O exemplo usa a retenção normal de 400 ticks. Em DEAD SILENCE o limite local é 120 e a janela de contato de até 50 continua separada. O núcleo não prolonga nenhum dos dois.

## Fronteira administrativa

| Informação disponível | Tratamento |
|---|---|
| Lista de conectados, UUID real, posição viva, inventário oculto, cama de respawn, chunks descarregados, semente, clima global, relógio e permissões | A infraestrutura pode vetar ou agendar. Nenhuma dessas leituras vira fato sobre um alvo. Identificadores de sessão opacos ficam no adaptador. |
| Linha de visão efetiva, bloco diretamente visível, sinal audível alcançável | Admitir somente o que a modalidade suporta. Em DEAD SILENCE excluir visão inclusive de outros corpos e memórias destinadas à visão. |
| Âncora de Omnipresence, rota de spawn, posição do dono da ronda, medidor de ruído e colisão no impacto | Dados instrumentais locais. Uma colisão pode confirmar resultado, nunca alimentar rastreamento contínuo. |
| Chat de voz, bandas de volume, transcrição, nomes, gravações, léxico e permissões | Fora do fluxo cognitivo na versão 1. Um resultado que não possa ser separado de dados privados fica excluído. |
| Comando de operador, comparação, prévia, simulação | Marcar episódio de teste e excluir de memória durável e métricas de aprendizado. |

A admissão exige lista positiva de campos por origem. Duplicata técnica usa mundo, sessão, origem e sequência. Eventos captados por dois hooks com o mesmo identificador causal contam uma vez. Sem correlação segura, relatos coincidentes no mesmo episódio, modalidade, célula e tick formam um único suporte para aprendizagem. Nunca somar confiança por repetição do mesmo sensor.

**Revisão.** Confiança ordinal usa indício indireto, observação direta e corroboração independente. Uma inferência nunca excede o suporte mais fraco. Usos permitidos são a interseção dos usos dos pais. Validade termina no primeiro vencimento. Proibir ciclos e profundidade superior a quatro. Invalidar descendentes ao retirar suporte. Se afirmações incompatíveis cobrem o mesmo período, conservar ambas e responder desconhecido até uma verificação independente. Uma observação posterior em outro período pode indicar mudança. A identidade não recupera posições atuais pela junção de registros antigos.

## Evolução verificável

Antes da tentativa, registrar previsão, janela, condição observável, cobertura mínima e resultado esperado. Exemplo de teste de hipótese sobre uma passagem — após visitas em dois episódios distintos, prever uso durante a próxima observação contínua de 60 ticks com a passagem visível. Travessia confirma a previsão daquele episódio. Cobertura integral sem travessia refuta aquela previsão. Perda de visão torna o ensaio inconclusivo. Um único ensaio não transforma hábito em certeza. O relógio encerra janelas, nunca concede habilidade.

| Indicador | Cálculo por contexto, ferramenta e versão |
|---|---|
| Conhecimento adquirido | Contar predicados distintos promovidos pela primeira vez na janela, separando revogações e expirações. |
| Hipóteses | Contar previsões confirmadas, refutadas e inconclusivas por episódio independente. Mostrar o denominador observável. |
| Experiência | Uma tentativa aceita, um terminal. Separar sucesso do executor, objetivo atingido, falha, cancelamento e resultado desconhecido. |
| Competência | Exibir pares de contagens de objetivos atingidos e tentativas avaliáveis, mais custo acumulado por êxito. Sem amostras, retornar desconhecido. |
| Mudança comportamental | Reproduzir o mesmo cenário e semente com e sem a experiência. Registrar escolha anterior, nova escolha, causa e diferença de custo. |
| Resultado da decisão | Comparar previsão registrada antes da ação com evidência posterior independente. Não atribuir causalidade ao simples término. |

Na primeira política de aprendizado, apenas desempatar opções igualmente autorizadas com resultados comparáveis. Preferir uma que atingiu o objetivo em episódio independente quando a outra falhou sob as mesmas condições, sem contradição posterior. Em empate ou amostras conflitantes, conservar o desempate base. Nenhuma experiência amplia permissões, sentidos, velocidade ou alcance. A adaptação por dia existente segue independente.
