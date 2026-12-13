# Invariantes arquiteturais · versão 1

Cada linha é uma condição de bloqueio para a fase que introduzir o componente. O teste associado é uma obrigação futura. A Fase 0 revisa a especificação. IDs persistem entre revisões e não são reciclados.

| ID | Regra | Prova de regressão exigida |
|---|---|---|
| I01 | Existe uma identidade por save e uma sessão por abertura. | Abrir A, B e A novamente. A preserva sua história sem dados de B ou tarefas antigas. |
| I02 | O grafo de imports novos é acíclico. O domínio conhece somente tipos próprios e biblioteca padrão. | Inspecionar dependências em CI. Um import de Fabric, Minecraft, voz, cliente ou adaptador no domínio reprova. |
| I03 | Só um escritor publica cada revisão canônica. | Dois relatos simultâneos resultam em uma revisão consistente. Leitores não mutam a visão publicada. |
| I04 | Toda afirmação tem origem, escopo e validade. Recusa administrativa não produz fato. | Remover origem, trocar dimensão, vencer o prazo e fornecer um UUID administrativo. Nenhuma opção ganha elegibilidade. |
| I05 | Hipóteses não concedem sentidos, identidade ou permissões. | Alterar a posição oculta de um jogador silencioso mantendo o mesmo histórico observável. A decisão permanece idêntica. |
| I06 | Derivações não ampliam os direitos dos pais. | Revogar uma premissa e consultar descendentes na mesma revisão publicada. Todos os dependentes ficam indisponíveis. |
| I07 | Ferramentas novas não comandam outras ferramentas. Cada efeito tem único emissor. | Adaptadores falsos registram chamadas. Nenhuma invocação cruzada ou duplicada é aceita. |
| I08 | Apenas o controlador confirma um corpo ativo e o evento governa o modo. | Duas dimensões, duas solicitações e um BLACKOUT. Nenhum corpo extra. Comparações inertes não podem agir nem ensinar. |
| I09 | O executor valida novamente antes do efeito e pode cancelar. | Fechar uma porta, trocar o dono ou iniciar repulsão entre aceite e impacto. Zero dano indevido. |
| I10 | Pedido aceito tem no máximo um terminal aplicado. Nenhum pedido vencido recupera autoridade. | Reordenar, repetir e atrasar mensagens, cancelar e reiniciar. Exatamente um fechamento por aceite reconciliado. |
| I11 | Privacidade e consentimento pertencem aos sistemas de origem. | Revogar durante uma tarefa. Interromper uso local conforme o legado. Zero dados privados no núcleo, disco cognitivo e trilhas. |
| I12 | Observação paralela não muda o jogo. | Comparar RNG, chamadas de mundo, danos, pacotes, gravações e sequência de eventos com observador ligado e desligado. Diferença zero. |
| I13 | Custo e armazenamento são limitados. | Saturar entradas e histórico. Tetos respeitados, descartes contados, saídas obrigatórias e cancelamentos preservados. |
| I14 | Falha de migração não destrói a origem. | Injetar corrupção, versão futura e interrupção. Confirmar cópia legível e ausência de sobrescrita. |
| I15 | Evolução exige resultados atribuíveis e independentes. | Avançar o relógio, repetir a mesma emissão e rodar prévias. Nenhum ganho de competência. |
| I16 | O domínio é determinístico para entradas equivalentes. | Repetir cem vezes com a mesma sequência, relógio, versões e semente. Decisões e revisões iguais. |
| I17 | A transferência de autoridade é reversível por capacidade. | Desligar antes do aceite, em curso e após o efeito. Retomar sem dupla execução ou perda de posse. |

## Limites que não estão em negociação nesta revisão

- NIGHT STALKER permanece ambiental. A ronda não toma o relógio de exposição e não injeta um alvo em DEAD SILENCE.
- A janela atual de LIGHT REPEL e a validação física de dano continuam locais. Nenhum aprendizado pode suspendê-las.
- Dados do operador, da câmera, do áudio privado ou do sistema de carregamento não formam um canal alternativo de percepção.
- Habilitar uma capacidade não habilita outras. Um contrato desconhecido fica indisponível até revisão.
- Um desvio em produção desativa a capacidade que o causou. Incidente de integridade compartilhada suspende o núcleo inteiro seguindo o [procedimento de retorno](AUTHORITY-MODEL.md).
