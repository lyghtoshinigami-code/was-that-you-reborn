package wasthatyou.voice.client;

import java.util.List;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import wasthatyou.voice.ConsentPackets;

final class VoiceConsentScreen extends Screen {
    private static final String[] NAMES={
        "Escuta, aprendizado e conversa","Montagem de frases","Falas importantes",
        "Arquivo local","Cache RAM de falas"
    };
    private static final String[] DESCRIPTIONS={
        "Somente sua voz pelo Simple Voice Chat, no mundo solo privado. Processamento local. Trechos temporários em RAM (até 20 min); palavras e expressões curtas podem ser salvas neste mundo. Revogar para a escuta e desativa as opções dependentes. Para apagar o vocabulário salvo, use /wty memory forget.",
        "Permite montar frases de português cotidiano com trechos autorizados da sua própria voz, somente para você, com efeito perceptível de criatura. Trechos em RAM, não exportados. Opção independente.",
        "Repertório extra de falas úteis, até 2 minutos em RAM, descartado por desuso ou ao sair. Revogar limpa esse repertório.",
        "Até seis falas integrais salvas manualmente no mundo, apenas para reprodução identificada. Não são usadas na montagem. Revogar desativa e solicita exclusão ao salvar. Não compartilhe o mundo se quiser manter sua voz privada.",
        "Cache opcional de falas integrais de categorias fixas, reprodução identificada. O processo local pode continuar após fechar o Minecraft. Revogar solicita limpeza; se não confirmada, encerre o processo auxiliar."
    };
    private static final int[] FLAGS={ConsentPackets.ECHO,ConsentPackets.FRAGMENTS_ON,
        ConsentPackets.IMPORTANT_ON,ConsentPackets.LOCAL_ON,ConsentPackets.RAM_ON};
    private ConsentPackets.State state;
    private int selected=-1;
    private boolean waiting;
    private int ticksWaiting;
    private int left,panelWidth;
    VoiceConsentScreen(ConsentPackets.State state){
        super(Component.literal("THE VOICE — Permissões"));
        this.state=state;
    }
    void receive(ConsentPackets.State next){
        state=next;waiting=false;ticksWaiting=0;
        rebuildWidgets();
    }
    private boolean flag(int mask){return (state.flags()&mask)!=0;}
    private boolean available(){return flag(ConsentPackets.AVAILABLE);}
    private boolean enabled(int i){
        if(i==0)return flag(ConsentPackets.ECHO)&&flag(ConsentPackets.LANGUAGE)&&flag(ConsentPackets.TALK);
        return flag(FLAGS[i]);
    }
    private String status(int i){
        if(i==0&&flag(ConsentPackets.ECHO)&&!enabled(0))return "Parcial";
        if(i==0&&!flag(ConsentPackets.DECIDED))return "Pendente";
        if(i==1&&!flag(ConsentPackets.FRAGMENTS_DECIDED))return "Pendente";
        if(i==2&&!flag(ConsentPackets.IMPORTANT_DECIDED))return "Pendente";
        return enabled(i)?"Autorizado":"Desativado";
    }
    private void choose(boolean allow){
        if(waiting||selected<0||!available())return;
        if(allow&&selected>0&&!flag(ConsentPackets.LANGUAGE))return;
        if(!ClientPlayNetworking.canSend(ConsentPackets.Request.TYPE))return;
        waiting=true;ticksWaiting=0;
        ClientPlayNetworking.send(new ConsentPackets.Request(selected+1,allow));
        rebuildWidgets();
    }
    @Override protected void init(){
        panelWidth=Math.min(410,width-24);left=(width-panelWidth)/2;
        if(selected<0){
            int rowY=height/2-60;
            for(int i=0;i<NAMES.length;i++){
                final int option=i;
                addRenderableWidget(Button.builder(Component.literal(NAMES[i]+" — "+status(i)),b->{
                    selected=option;rebuildWidgets();
                }).bounds(left+6,rowY+i*23,panelWidth-12,20).build());
            }
            addRenderableWidget(Button.builder(Component.literal("Fechar"),b->onClose())
                .bounds(left+6,height-28,panelWidth-12,20).build());
        }else{
            int half=(panelWidth-18)/2;
            Button allow=Button.builder(Component.literal("Autorizar"),b->choose(true))
                .bounds(left+6,height-53,half,20).build();
            allow.active=!waiting&&available()&&(selected==0||flag(ConsentPackets.LANGUAGE));
            addRenderableWidget(allow);
            Button deny=Button.builder(Component.literal("Recusar / revogar"),b->choose(false))
                .bounds(left+12+half,height-53,half,20).build();
            deny.active=!waiting&&available();
            addRenderableWidget(deny);
            addRenderableWidget(Button.builder(Component.literal("Voltar"),b->{selected=-1;rebuildWidgets();})
                .bounds(left+6,height-28,panelWidth-12,20).build()).active=!waiting;
        }
    }
    @Override public void tick(){
        if(waiting&&++ticksWaiting>=100){
            waiting=false;
            state=new ConsentPackets.State(state.flags(),false,"Sem resposta do servidor. Reabra a tela para confirmar o estado.");
            rebuildWidgets();
        }
    }
    @Override public void render(GuiGraphics g,int mouseX,int mouseY,float delta){
        g.fill(0,0,width,height,0xD8101115);
        g.fill(left,8,left+panelWidth,height-5,0xF022252B);
        g.fill(left,8,left+panelWidth,10,0xFFB79B68);
        g.drawCenteredString(font,title,width/2,17,0xFFF0E8DA);
        if(selected<0){
            g.drawCenteredString(font,"Suas escolhas, neste mundo",width/2,32,0xFFB8C0CA);
            if(!available())g.drawCenteredString(font,"Permissões indisponíveis neste mundo",width/2,44,0xFFE5B2A1);
        }else{
            g.drawCenteredString(font,NAMES[selected],width/2,35,0xFFF0E8DA);
            g.drawCenteredString(font,status(selected),width/2,48,enabled(selected)?0xFFA5D6A7:0xFFB8C0CA);
            int y=63;
            for(FormattedCharSequence line:font.split(Component.literal(DESCRIPTIONS[selected]),panelWidth-16)){
                if(y>=height-77)break;
                g.drawString(font,line,left+8,y,0xFFE0E2E5,false);y+=10;
            }
            String msg=waiting?"Salvando preferência…":state.message();
            if(!msg.isBlank()){
                List<FormattedCharSequence> lines=font.split(Component.literal(msg),panelWidth-16);
                int limit=Math.min(lines.size(),Math.max(0,(height-59-y)/10));
                for(int i=0;i<limit;i++){g.drawString(font,lines.get(i),left+8,y,0xFFE0C08C,false);y+=10;}
            }
        }
        super.render(g,mouseX,mouseY,delta);
    }
    @Override public boolean isPauseScreen(){return false;}
}
