package wasthatyou.darkness.events;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PresenceTravelRhythmTest {
    @Test void safeTravelIsBoundedAndGradual(){
        var r=new PresenceTravelRhythm();float previous=r.sample(true,true,0,5);
        for(int i=1;i<300;i++){
            float next=r.sample(true,true,i,5);
            assertTrue(next>=.90f&&next<=1f);
            assertTrue(Math.abs(next-previous)<=.0181f);
            previous=next;
        }
    }
    @Test void precisionRestoresOriginalInputImmediately(){
        var r=new PresenceTravelRhythm();r.sample(true,true,0,5);
        assertEquals(1f,r.sample(false,true,1,5));
        assertEquals(1f,r.sample(true,false,2,5));
    }
    @Test void successfulLegsTurnLessThanFailedLegs(){
        for(int i=0;i<40;i++){
            assertTrue(Math.abs(PresenceTravelRhythm.nextHeading(0,i,false,9))<=26);
            assertTrue(Math.abs(PresenceTravelRhythm.nextHeading(0,i,true,9))>=75);
        }
    }
}
