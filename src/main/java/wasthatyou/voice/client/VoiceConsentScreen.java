package wasthatyou.voice.client;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import wasthatyou.voice.ConsentPackets;

/** One card: a short summary, one button to accept everything, details only for who wants them. */
final class VoiceConsentScreen extends Screen {
    private record Option(int feature,int flag,String name,String help) {}
    private static final Option[] OPTIONS={
        new Option(ConsentPackets.BASE,ConsentPackets.ECHO,"Ouvir minha voz",
            "Escuta, aprendizado e conversa. Somente sua voz pelo Simple Voice Chat, processada neste computador. Desligar desativa as outras opções."),
        new Option(ConsentPackets.FRAGMENTS,ConsentPackets.FRAGMENTS_ON,"Montar frases novas",
            "Junta trechos de gravações diferentes da sua voz em frases que você não disse."),
        new Option(ConsentPackets.WORDS,ConsentPackets.WORDS_ON,"Lembrar minhas palavras",
            "Salva suas palavras na pasta do mundo para as próximas sessões. Desligar apaga."),
        new Option(ConsentPackets.IMPORTANT,ConsentPackets.IMPORTANT_ON,"Falas importantes",
            "Até 2 minutos extras de falas úteis na memória, descartados ao sair."),
        new Option(ConsentPackets.LOCAL,ConsentPackets.LOCAL_ON,"Arquivo de falas",
            "Até seis falas inteiras salvas manualmente no mundo. Não compartilhe o mundo se quiser mantê-las privadas."),
        new Option(ConsentPackets.RAM,ConsentPackets.RAM_ON,"Cache de falas na RAM",
            "Falas inteiras de categorias fixas. O processo local pode continuar depois de fechar o jogo.")
    };
    private static final int BACK=0xC0050508, PANEL=0xF2131218, EDGE=0xFF3A2A2E, ACCENT=0xFFB3363B,
            TEXT=0xFFF2ECE4, MUTED=0xFFA9A2AA, ON=0xFF8FCB9B;

    private ConsentPackets.State state;
    private boolean details, waiting;
    private int ticksWaiting, left, top, panelWidth, panelHeight;

    VoiceConsentScreen(ConsentPackets.State state){
        super(Component.literal("THE VOICE"));
        this.state=state;
    }
    void receive(ConsentPackets.State next){ state=next; waiting=false; rebuildWidgets(); }
    private boolean flag(int mask){ return (state.flags()&mask)!=0; }
    private boolean multiplayer(){ return flag(ConsentPackets.MULTIPLAYER); }

    private void send(int feature,boolean allow){
        if(waiting||!ClientPlayNetworking.canSend(ConsentPackets.Request.TYPE))return;
        waiting=true; ticksWaiting=0;
        ClientPlayNetworking.send(new ConsentPackets.Request(feature,allow));
        rebuildWidgets();
    }
    private Button button(String label,int x,int y,int w,Runnable action){
        Button b=Button.builder(Component.literal(label),widget->action.run()).bounds(x,y,w,20).build();
        b.active=!waiting;
        return addRenderableWidget(b);
    }

    @Override protected void init(){
        panelWidth=Math.min(300,width-16);
        panelHeight=Math.min(details?214:222,height-8);
        left=(width-panelWidth)/2; top=(height-panelHeight)/2;
        int x=left+12, w=panelWidth-24, bottom=top+panelHeight-28;
        if(details){
            int y=top+30;
            for(var option:OPTIONS){
                boolean on=flag(option.flag());
                Button b=button(option.name()+": "+(on?"SIM":"NÃO"),x,y,w,()->send(option.feature(),!on));
                b.setTooltip(Tooltip.create(Component.literal(option.help())));
                // Everything depends on voice; saved words also depend on building sentences.
                if(option.feature()!=ConsentPackets.BASE&&!on&&!flag(ConsentPackets.LANGUAGE)
                        ||option.feature()==ConsentPackets.WORDS&&!on&&!flag(ConsentPackets.FRAGMENTS_ON))b.active=false;
                y+=22;
            }
            int half=(w-6)/2;
            button("Voltar",x,bottom,half,()->{details=false;rebuildWidgets();});
            button("Recusar THE VOICE",x+half+6,bottom,half,()->send(ConsentPackets.ALL,false));
            return;
        }
        boolean hearing=flag(ConsentPackets.PURSUER_HEARING_ON);
        Button hearingButton=button("Audição do Pursuer: "+(hearing?"SIM":"NÃO"),x,bottom-70,w,
                ()->send(ConsentPackets.PURSUER_HEARING,!hearing));
        hearingButton.setTooltip(Tooltip.create(Component.literal("Mede o volume do seu Voice Chat em tempo real (10 a 50 blocos), sem guardar áudio, transcrever ou reproduzir. Grupos privados excluídos. Autorização independente, até sair do mundo.")));
        Button accept=button(multiplayer()?"Aceitar e participar":"Aceitar THE VOICE",x,bottom-46,w,()->{
            if(!ClientPlayNetworking.canSend(ConsentPackets.Request.TYPE))return;
            ClientPlayNetworking.send(new ConsentPackets.Request(ConsentPackets.ALL,true));
            onClose();
        });
        accept.active=!waiting&&flag(ConsentPackets.AVAILABLE);
        int half=(w-6)/2;
        if(multiplayer()){
            button(flag(ConsentPackets.COOP_ON)?"Sair e apagar":"Não participar",x,bottom-22,w,
                    ()->send(ConsentPackets.COOP,false));
        }else{
            button("Ver detalhes / escolher",x,bottom-22,w,()->{details=true;rebuildWidgets();})
                    .active=!waiting&&flag(ConsentPackets.AVAILABLE);
        }
        button("Agora não",x+(w-half)/2,bottom+2,half,this::onClose);
    }

    @Override public void tick(){
        if(waiting&&++ticksWaiting>=100){ waiting=false; rebuildWidgets(); }
    }

    @Override public void renderBackground(GuiGraphics g,int mouseX,int mouseY,float delta){
        g.fill(0,0,width,height,BACK);
        g.fill(left-1,top-1,left+panelWidth+1,top+panelHeight+1,EDGE);
        g.fill(left,top,left+panelWidth,top+panelHeight,PANEL);
        g.fill(left,top,left+panelWidth,top+2,ACCENT);
    }

    @Override public void render(GuiGraphics g,int mouseX,int mouseY,float delta){
        super.render(g,mouseX,mouseY,delta);
        g.drawCenteredString(font,title,width/2,top+10,TEXT);
        if(details){
            g.drawCenteredString(font,"Passe o mouse para saber o que cada uma faz",width/2,top+20,MUTED);
        }else{
            g.drawCenteredString(font,multiplayer()?"A entidade pode usar a sua voz":"A criatura pode usar a sua voz",
                    width/2,top+24,ACCENT);
            String summary=multiplayer()
                    ? "Suas palavras ditas no Voice Chat ficam salvas no computador do servidor. Quando você sair, os outros participantes podem ouvir a entidade falando com a sua voz. Dá para sair e apagar quando quiser."
                    : "THE VOICE permite escuta, montagem de frases e salvamento de palavras e falas. Audição do Pursuer é separada. Altere as permissões pela tecla O.";
            int y=top+40;
            for(var line:font.split(Component.literal(summary),panelWidth-28)){
                if(y+9>top+panelHeight-100)break;
                g.drawString(font,line,left+14,y,TEXT,false); y+=10;
            }
        }
        String message=waiting?"Salvando…":state.message();
        if(!message.isBlank()){
            var lines=font.split(Component.literal(message),panelWidth-28);
            if(!lines.isEmpty())g.drawCenteredString(font,lines.getFirst(),width/2,top+panelHeight-37,ON);
        }
    }
    @Override public boolean isPauseScreen(){ return false; }
}
