package wasthatyou.darkness.events;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PursuerFeralAnimationStateTest {
    private static int step(PursuerFeralAnimationState s,int tick,int gait,boolean priority){
        return s.update(tick,gait,true,0,gait==2?6.8f:gait==1?3.5f:0,0,priority,true,false,false,true,0);
    }
    @Test void transitionsUseServerClock(){
        var s=new PursuerFeralAnimationState();
        assertEquals(0,step(s,1,1,false));
        int start=PursuerAnimationCatalog.id("sprint_start");
        assertEquals(start,step(s,2,2,false));
        for(int t=3;t<23;t++)assertEquals(start,step(s,t,2,false));
        assertEquals(0,step(s,23,2,false));
        assertEquals(PursuerAnimationCatalog.id("sudden_stop"),step(s,24,0,false));
        assertEquals(0,step(s,25,0,true));
    }
    @Test void idleSelectionDoesNotRequireRenderFrames(){
        var s=new PursuerFeralAnimationState();
        for(int t=1;t<=24;t++)assertEquals(0,step(s,t,0,false));
        int idle=PursuerAnimationCatalog.id("idle_restless");
        assertEquals(idle,step(s,25,0,false));
        assertEquals(idle,step(s,26,0,false));
        assertEquals(0,step(s,27,1,false));
    }
    @Test void investigationAndLanding(){
        var s=new PursuerFeralAnimationState();
        assertEquals(PursuerAnimationCatalog.id("idle_curiosity"),s.update(1,0,true,3,0,0,false,true,false,true,true,0));
        s.update(2,0,false,3,0,0,false,true,false,false,true,0);
        s.update(3,0,false,2,0,0,false,true,false,false,true,0);
        assertEquals(PursuerAnimationCatalog.id("stumble"),s.update(4,0,true,0,0,0,false,true,false,false,true,0));
    }
    @Test void noTallIdleUnderLowCeiling(){
        var s=new PursuerFeralAnimationState();
        for(int t=1;t<=25;t++){
            int clip=s.update(t,0,true,0,0,0,false,true,true,false,false,8);
            if(t==25)assertEquals(PursuerAnimationCatalog.id("idle_restless"),clip);
        }
    }
}
