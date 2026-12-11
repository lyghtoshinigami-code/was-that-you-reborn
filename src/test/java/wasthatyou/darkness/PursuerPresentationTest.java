package wasthatyou.darkness;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import wasthatyou.darkness.events.PursuerPresentation;
class PursuerPresentationTest {
    @Test void fullAnimationAndDissolution(){
        assertEquals(48,PursuerPresentation.RECOIL_TICKS);
        assertEquals(73,PursuerPresentation.END_TICK);
        float previous=1.0f;
        int smoke=0;
        for(int i=0;i<=73;i++){
            float value=PursuerPresentation.visibleScale(i);
            assertTrue(value>=0&&value<=previous);
            if(i<=48)assertEquals(1.0f,value);
            previous=value;
            smoke+=PursuerPresentation.smokeCount(i);
        }
        assertEquals(0.0f,previous);
        assertTrue(smoke>0&&smoke<=220);
        assertTrue(PursuerPresentation.stepInterval(true)<PursuerPresentation.stepInterval(false));
    }
}
