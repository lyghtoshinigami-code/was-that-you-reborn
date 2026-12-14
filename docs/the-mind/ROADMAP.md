# Roadmap de revisão e implantação

A [Fase 6](PHASE-6.md) reúne o ensaio de projeção isolado em testes e a autonomia cognitiva em sombra solicitada na revisão. Consulte a [validação e a proposta da Fase 7](PHASE-6-VALIDATION.md). O roteiro abaixo registra o plano original da Fase 0.

**Estado na elaboração do roteiro** — Fase 0, documentação para revisão. Nenhuma implementação está autorizada por este roteiro. A aprovação do desenho precede o primeiro experimento. Cada fase futura exige evidência de aceite, teste de retorno e manutenção das invariantes anteriores.

| Fase | Entrega mínima | Critério objetivo de saída | Retorno |
|---|---|---|---|
| 0 · Desenho | Treze documentos, incluindo os quatro adendos sobre legado e integrações. | Diff da Fase 0 restrito à documentação em `docs/the-mind`, links e JSON válidos, grafo proposto sem ciclo e revisão humana das decisões abaixo. | Arquivar a branch sem incorporá-la. |
| 1 · Contratos puros | Envelope, relógio falso, manifesto e coletor limitado. Sem Fabric. | Validar exemplos, recusar versões incompatíveis e campos ilegais. Cem reproduções iguais. Buffer se mantém em 256 itens. I02, I11, I13, I16. | Retirar o módulo isolado. |
| 2 · Memória volátil | Uma origem sintética de som e consulta por episódio. | Duplicatas não aumentam suporte. Expiração exata, isolamento de dimensões, conflito e invalidação transitiva passam. I03–I06. | Descartar estado em RAM. |
| 3 · Planejamento simulado | Uma escolha entre investigar amostra e aguardar, com executor falso. | Testar aceite, recusa, cancelamento, prazo, concorrência e retorno tardio. Zero efeitos repetidos e zero chamadas cruzadas. I07–I10. | Remover executor falso. |
| 4 · Observador no servidor | Um adaptador somente de leitura para som comum do mundo. Núcleo desligado por padrão. | Comparar legado e observador em três janelas de 1.200 ticks por cenário, com um e quatro jogadores. Zero diferenças de efeitos. Cumprir orçamentos e validar troca de sessão. I01, I12, I13. | Desligar coleta, invalidar sessão e soltar filas. |
| 5 · Persistência isolada | Gravar registros sintéticos em cópia descartável de mundo. Sem importar o legado. | Round-trip, dois saves, versões incompatíveis, corrupção e recuperação passam. Arquivos legados idênticos antes e depois. I01, I14. | Desabilitar adaptador e restaurar cópia. |
| 6 · Projeção de história | Ensaio de leitura de visitas minimizadas de PresenceMemory, sem gravar no original. | Duas importações dão a mesma revisão lógica. Zero chaves compostas, UUIDs ou posições exatas no destino. Cada linha aceita ou rejeitada tem motivo. I03–I06, I11. | Descartar projeção e manter escritor anterior. |
| 7 · Experiência em sombra | Uma hipótese de passagem e um desempate reproduzível. | Cobertura integral, incompleta, refutação e conflito têm resultados distintos. Tempo sozinho ou ensaio repetido não concede ganho. I15, I16. | Desligar desempate e reconstruir agregados. |
| 8 · Delegação piloto | Apenas investigar uma amostra comum com corpo já autorizado, em mundo de teste. | Passar matriz abaixo e retorno em três pontos da ação. Nenhum dano adicional, corpo duplicado ou aquisição além dos sensores locais. I07–I12, I17. | Revogar geração, confirmar saída e reativar emissor legado. |
| 9 · Revisão de expansão | Decidir separadamente sobre escrita canônica e cada próxima capacidade. | Apresentar medições, contrato, prova de compatibilidade de leitura e retorno ensaiado para cada transferência. Sem aprovação, manter piloto desligado. | Conservar a versão anterior, sem dupla escrita. |

## Matriz mínima antes de delegar

| Cenário | Observação exigida |
|---|---|
| Som atrás de parede e emissor que sai em silêncio | Só o ponto legítimo pode ser investigado. Alterar a posição oculta sem emitir outro som não muda a escolha. |
| Ronda, escuridão e luz nos ticks 399, 400, 599 e 600 | O resultado coincide com o legado em todos os limites. Sem segunda identidade. |
| DEAD SILENCE, mob audível e jogador silencioso | Nenhum alvo visual nem preferência pela identidade do jogador. |
| Golpe em curso e entrada em repulsão | Nenhum efeito de impacto após cancelamento. |
| Desconexão, troca de dimensão, descarga de chunk e reinício | Vaga reconciliada, sem resposta obsoleta ou repetição de ações. |
| Consentimento ausente ou revogado | Mesmas permissões e efeitos de voz do legado. Nenhuma coleta cognitiva privada. |
| Sobrecarga, perda de recibo e falha de disco | Suspensão segura, liberação confirmada e histórico anterior legível. |

## Riscos e decisões para revisão

1. **Escopo de identidade.** Confirmar uma identidade por save, com memória histórica regional sem identificação individual persistente. A limitação reduz personalização e evita vínculos indevidos entre sessões.
2. **Fonte histórica.** Aprovar apenas visitas minimizadas em ensaio. Registros legados insuficientemente atribuíveis ficam de fora. Não há migração destrutiva.
3. **Autoridade.** Aprovar o som comum como primeiro caso de leitura. Combate, voz, agenda de eventos, criação de corpo e alterações no mundo continuam locais.
4. **Desempenho.** Confirmar se os tetos da [arquitetura](ARCHITECTURE.md) e de [diagnóstico](DIAGNOSTICS.md) são apropriados após medição. Custos do pathfinding e da luz dinâmica precisam de perfil próprio.
5. **Validação real.** A indisponibilidade dos pacotes locais V5.1, V9.7 e áudio no ambiente da auditoria anterior impede assumir equivalência visual ou sonora. Exigir o build com recursos e execução integrada antes de aprovar a delegação.

A revisão termina com uma decisão explícita sobre a Fase 1. Não há dependência de serviço externo, modelo de linguagem, mudança nas permissões de voz ou substituição do sistema atual.
