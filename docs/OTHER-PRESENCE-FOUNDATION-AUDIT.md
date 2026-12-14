# Other Presence — auditoria da fundação
Data: 2026-12-14 | Minecraft 1.21.1 / Fabric | branch other-presence-foundation

## Escopo e estado
Revisão estática dos executores de ações, planejamento, percepção, locomoção, renderer,
recuperação de terreno, inventário, sobrevivência, construção e ciclo da manifestação.
Não é certificação de paridade com Player/ServerPlayer. A entidade ainda é PathfinderMob.
Não acrescentar novas habilidades até passar os critérios abaixo.

## Invariantes
- Um único corpo físico; modo de treinamento independente do espectador.
- Movimento pela física/navegação; sem teleporte para obter recursos.
- Swing vanilla: o relógio do swing avança em aiStep; renderer não altera braços manualmente.
- Mineração usa dureza, velocidade de ferramenta, requisito de coleta e penalidades básicas
  do ambiente. A fórmula não inclui todos os atributos, encantamentos e efeitos de Player.
- Drops físicos; transferência apenas quando há contato, sem atravessar colisões e com espaço.
  Desaparecimento do alvo não é prova de coleta.
- Sem destruir chão sob o próprio corpo, blocos inquebráveis ou residência protegida.
- Um executor prioritário por tick; sobrevivência interrompe recuperação; recuperação não
  deve interromper mineração, alimentação, construção, fundição ou descanso deliberados.
- Rotas inviáveis, objetivos e alvos têm timeout e backoff; não insistir indefinidamente.
- Casa: projeto persistente de abrigo 5x5; materiais reais e reavaliação de alvos inacessíveis.
- Inventário persistente; morte limpa a cópia persistente e solta os slots internos
  quando doMobLoot está ativo. Equipamentos continuam sujeitos às regras nativas do mob.

## Achados tratados nesta revisão
1. Mineração com tempo fixo mínimo ignorava penalidades de ferramenta/ambiente.
2. Progresso de mineração podia sobreviver à perda do alcance ou mudança do bloco.
3. Recuperação de terreno podia interromper tarefas legítimas paradas e perder a rota de saída.
4. Pilar de fuga sem sucesso podia ser repetido indefinidamente.
5. Desaparecimento de drop era contabilizado como coleta bem-sucedida.
6. Construção podia tomar prioridade de fundição e ferramentas necessárias.
7. Construção repetia o mesmo alvo inacessível sem progresso.
8. Inventário interno era apagado na morte sem gerar drops.
9. Alimentação e combate podiam competir com ações físicas; fome agora prefere
   alvos que oferecem alimento quando não há plantação madura acessível.
10. Observação guiada podia usar linha de visão geométrica mesmo sem luz.

## Referências de API
- https://mappings.dev/1.21.1/net/minecraft/world/entity/LivingEntity.html
- https://mappings.dev/1.21.1/net/minecraft/world/entity/ai/navigation/PathNavigation.html
- https://mappings.dev/1.21.1/net/minecraft/world/level/block/state/BlockBehaviour%24BlockStateBase.html
- https://mappings.dev/1.21.1/net/minecraft/world/entity/player/Player.html

## Validação
PresenceActionRulesTest: cinco testes JUnit, 19 verificações; a lógica pura foi
compilada e executada isoladamente com Java 21, 19/19. Não equivale a rodar Gradle
ou executar os testes JUnit integrados. Não foi possível obter dependências Minecraft
no ambiente de auditoria. Assets do Pursuer são uma dependência local conhecida.
Executar no projeto:
```powershell
.\gradlew compileJava
.\gradlew test --tests "*PresenceActionRulesTest"
.\gradlew runClient
```

## Gate antes de expandir habilidades
- [ ] Compilação e testes integrados.
- [ ] Caminhada e corrida medidas e comparadas com player vanilla em chão plano.
- [ ] Swing de mão vazia, picareta e machado visível e sincronizado em dois clientes.
- [ ] Árvore com cipós: quebrar obstrução, colher drops, fabricar ferramentas sem duplicar.
- [ ] Drop no chão, degrau, atrás de bloco, inventário cheio, outro jogador coleta antes.
- [ ] Escuridão: sem aquisição visual de alvos; tocha real e retorno à luz.
- [ ] Iniciar mundo sem itens, obter madeira, bancada, picareta, pedra, minério e fundir.
- [ ] Entrar e sair de spectator; deixar o corpo independente com chunks carregados.
- [ ] Buraco de 2 a 4 blocos: sair sem teleporte; mineração parada não é interpretada como prisão.
- [ ] Construir abrigo inteiro, entrada acessível e materiais contabilizados.
- [ ] Pausar e reiniciar servidor: inventário e projeto restaurados sem duplicação.
- [ ] Morte: slots e drops conferidos; desativar mobGriefing impede alterações.

## Limitações ainda abertas
A calibração de velocidade não foi medida em jogo. Caminhada/corrida, áudio e gestos
precisam de validação visual. A casa usa um projeto básico, não arquitetura livre.
A entidade não é salva como corpo persistente (noSave/shouldBeSaved=false);
recriação após reinício ainda depende do modo de teste, embora dados de casa e itens persistam.
O sistema não simula integralmente fome, saturação, encantamentos, inventário vanilla,
receitas arbitrárias, todos os blocos interativos ou geração de mobs centrada em um jogador.
Não confundir revisão estática com integração comprovada.
