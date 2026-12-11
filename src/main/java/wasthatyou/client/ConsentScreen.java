package wasthatyou.client;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Checkbox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import wasthatyou.voice.ConsentNet;
import java.util.ArrayList;
import java.util.List;

/** All voice permissions in one place. Nothing is saved unless the player presses Salvar. */
final class ConsentScreen extends Screen {
    private record Option(int flag,String label,String help) {}
    private static final List<Option> SOLO=List.of(
            new Option(ConsentNet.VOICE,"Ouvir e repetir minha voz","Necessário para todas as outras opções."),
            new Option(ConsentNet.FRAGMENTS,"Montar frases novas com minhas palavras","Junta pequenos trechos de gravações diferentes."),
            new Option(ConsentNet.WORDS,"Salvar minhas palavras entre sessões","Fica na pasta do mundo. Desmarcar apaga."),
            new Option(ConsentNet.IMPORTANT,"Guardar falas úteis","Até 2 minutos a mais, só na memória."),
            new Option(ConsentNet.LOCAL,"Arquivo local de falas inteiras","Até seis falas salvas manualmente no mundo."),
            new Option(ConsentNet.RAM,"Cache de falas inteiras na RAM","O processo local continua depois de fechar o jogo."));
    private static final List<Option> MULTI=List.of(
            new Option(ConsentNet.COOP,"Participar da imitação de voz","Desmarcar apaga todas as suas palavras salvas."));

    private final boolean multiplayer;
    private int flags;
    private final List<Checkbox> boxes=new ArrayList<>();

    ConsentScreen(ConsentNet.Open open) {
        super(Component.literal("Was That You? — Permissões de voz"));
        multiplayer=open.multiplayer();
        flags=open.flags();
    }
    private List<Option> options() { return multiplayer ? MULTI : SOLO; }
    private int top() { return Math.max(8,height/2-110); }

    @Override protected void init() {
        boxes.clear();
        int x=width/2-130, y=top()+48;
        for (var option : options()) {
            var box=Checkbox.builder(Component.literal(option.label()),font).pos(x,y)
                    .selected((flags&option.flag())!=0)
                    .onValueChange((widget,checked) -> flags=checked ? flags|option.flag() : flags&~option.flag())
                    .tooltip(Tooltip.create(Component.literal(option.help()))).build();
            boxes.add(addRenderableWidget(box));
            y+=22;
        }
        y+=10;
        addRenderableWidget(Button.builder(Component.literal("Marcar tudo"),b -> {
            for (var option : options()) flags|=option.flag();
            rebuildWidgets();
        }).bounds(width/2-154,y,100,20).build());
        addRenderableWidget(Button.builder(Component.literal("Salvar"),b -> {
            ClientPlayNetworking.send(new ConsentNet.Choice(multiplayer,flags));
            onClose();
        }).bounds(width/2-50,y,100,20).build());
        addRenderableWidget(Button.builder(Component.literal("Agora não"),b -> onClose())
                .bounds(width/2+54,y,100,20).build());
    }

    @Override public void render(GuiGraphics graphics,int mouseX,int mouseY,float delta) {
        super.render(graphics,mouseX,mouseY,delta);
        graphics.drawCenteredString(font,title,width/2,top(),0xFFFFFF);
        graphics.drawCenteredString(font,multiplayer
                ? "Suas palavras ficam no computador do servidor."
                : "Somente você ouve. O processamento é local.",width/2,top()+16,0xAAAAAA);
        graphics.drawCenteredString(font,multiplayer
                ? "Quando você sair, a entidade pode usar sua voz para os outros."
                : "Passe o mouse em cada opção para saber mais.",width/2,top()+28,0xAAAAAA);
    }
    @Override public boolean isPauseScreen() { return false; }
}
