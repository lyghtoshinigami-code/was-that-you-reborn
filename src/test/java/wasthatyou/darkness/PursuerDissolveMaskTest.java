package wasthatyou.darkness;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import wasthatyou.darkness.events.PursuerDissolveMask;
import wasthatyou.darkness.events.PursuerPresentation;
class PursuerDissolveMaskTest {
 @Test void entireRecoilIsIntact(){
    for(int age=0;age<=PursuerPresentation.RECOIL_TICKS;age++)assertEquals(0,PursuerDissolveMask.stage(age));
    assertEquals(PursuerDissolveMask.STAGES,PursuerDissolveMask.stage(PursuerPresentation.END_TICK));
 }
 @Test void stableErosion(){
    int previous=4096;
    for(int stage=0;stage<=PursuerDissolveMask.STAGES;stage++){
        int remaining=0;
        for(int y=0;y<64;y++)for(int x=0;x<64;x++){
            boolean visible=PursuerDissolveMask.remains(x,y,stage);
            if(visible){remaining++;if(stage>0)assertTrue(PursuerDissolveMask.remains(x,y,stage-1));}
        }
        assertTrue(remaining<=previous);previous=remaining;
    }
    assertEquals(0,previous);
 }
}
