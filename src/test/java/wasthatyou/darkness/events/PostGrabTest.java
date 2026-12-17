package wasthatyou.darkness.events;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static wasthatyou.darkness.events.PostGrab.*;
class PostGrabTest {
    @Test void timeline(){
        int[] durations={62,44,65,55};
        for(int i=FACE;i<=RELEASE;i++){
            int n=durations[i-FACE];
            for(int tick=0;tick<n;tick++)assertEquals(i,next(i,tick));
            assertEquals(i==RELEASE?0:RELEASE,next(i,n));
        }
        assertEquals(32,OPEN);assertEquals(15,PEAK);
    }
    @Test void selection(){
        for(int last=FACE;last<=RELEASE;last++)for(int roll=0;roll<12;roll++)
            for(int mask=0;mask<4;mask++){
                int choice=pick(last,(mask&1)!=0,(mask&2)!=0,roll);
                assertTrue(isScene(choice));assertFalse(choice==last);
            }
        assertEquals(ROAR,pick(0,true,false,0));
        assertEquals(BLACKOUT,pick(0,false,true,0));
        assertEquals(RELEASE,pick(0,false,false,7));
    }
}
