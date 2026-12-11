package wasthatyou.darkness.client;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import wasthatyou.darkness.events.HearingConsentPayload;

/** Optional activity permission, deliberately independent of THE VOICE. */
final class HearingConsentScreen extends Screen{
    private Boolean allowed;
    HearingConsentScreen(){super(Component.translatable("screen.was-that-you.hearing.title"));}
    void receive(boolean state){allowed=state;rebuildWidgets();}
    private void send(int action){
        if(ClientPlayNetworking.canSend(HearingConsentPayload.Request.TYPE))ClientPlayNetworking.send(new HearingConsentPayload.Request(action));
    }
    @Override protected void init(){
        int w=Math.min(300,width-24),x=(width-w)/2,y=height-76;
        addRenderableWidget(Button.builder(Component.translatable("screen.was-that-you.hearing.allow"),b->send(1)).bounds(x,y,w,20).build()).active=allowed!=null;
        addRenderableWidget(Button.builder(Component.translatable("screen.was-that-you.hearing.deny"),b->send(2)).bounds(x,y+23,w,20).build()).active=allowed!=null;
        addRenderableWidget(Button.builder(Component.translatable("gui.done"),b->onClose()).bounds(x,y+46,w,20).build());
    }
    @Override public void render(GuiGraphics g,int mx,int my,float tick){
        super.render(g,mx,my,tick);
        int w=Math.min(340,width-24),x=(width-w)/2;
        g.drawCenteredString(font,title,width/2,15,0xFFFFFF);
        var lines=font.split(Component.translatable("screen.was-that-you.hearing.description"),w);
        int y=38;
        for(var line:lines){if(y>=height-96)break;g.drawString(font,line,x,y,0xDDDDDD,false);y+=11;}
        String state=allowed==null?"pending":allowed?"enabled":"disabled";
        g.drawCenteredString(font,Component.translatable("screen.was-that-you.hearing."+state),width/2,height-91,0xFFFFFF);
    }
    @Override public boolean isPauseScreen(){return false;}
}
