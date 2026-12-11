package wasthatyou.darkness;

import java.util.Random;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class DarknessDomainTest {
    private final DarknessDomain.Balance b=DarknessDomain.DEFAULT;
    private final Random random=new Random(17);
    private DarknessDomain.Transition step(DarknessDomain.State s,int light,int solar){
        return DarknessDomain.step(s,true,light,solar,0,b,random,false);
    }
    private DarknessDomain.Transition placed(DarknessDomain.State s,int light){
        return DarknessDomain.step(s,true,light,0,0,b,random,true);
    }
    private DarknessDomain.State dark(int ticks){
        var s=DarknessDomain.State.initial(b);
        for(int i=0;i<ticks;i++)s=step(s,0,0).state();
        return s;
    }
    @Test void bandsAndRecovery(){
        for(int l=0;l<=15;l++){
            int band=b.band(l);
            int expected=l==0?701:l<=3?700:l<=7?699:l<=11?696:660;
            assertEquals(expected,DarknessDomain.recover(700,true,band,0,b));
        }
        assertEquals(0,DarknessDomain.recover(799,true,DarknessDomain.SAFE,12,b));
        assertEquals(0,DarknessDomain.recover(799,false,DarknessDomain.DARK,0,b));
    }
    @Test void fatalOnlyAtZeroAndResidualPersists(){
        var s=dark(799);
        for(int i=0;i<200;i++){
            var t=step(s,1,0);s=t.state();
            assertEquals(799,s.exposure());assertFalse(t.fatal());
        }
        assertTrue(step(s,0,0).fatal());
        assertEquals(0,dark(0).exposure());
        assertEquals(799,dark(799).exposure());
        assertTrue(step(dark(799),0,0).fatal());
    }
    @Test void distinguishEscapeFromSelfPlacedRepulsion(){
        var s=dark(750);
        var weak=step(s,3,0);
        assertFalse(weak.repel());
        var escape=step(weak.state(),14,0);
        assertTrue(escape.escape());assertFalse(escape.repel());
        assertEquals(710,escape.state().exposure());
        var repel=placed(s,14);
        assertTrue(repel.repel());assertFalse(repel.escape());
        assertFalse(placed(dark(699),14).repel());
        assertTrue(placed(dark(700),14).repel());
        assertFalse(placed(dark(750),3).repel());
        var back=step(repel.state(),0,0);
        assertFalse(placed(back.state(),14).repel());
        assertFalse(step(dark(750),0,15).repel());
        assertTrue(step(dark(750),0,15).escape());
        assertEquals(0,step(dark(750),0,15).state().exposure());
    }
    @Test void partialEncountersNeverAccumulateAndHaveCooldown(){
        var s=DarknessDomain.State.initial(b);
        int starts=0,lastStart=-10000;boolean previous=false;
        for(int i=0;i<6000;i++){
            var t=step(s,6,0);s=t.state();
            assertEquals(0,s.exposure());assertFalse(t.fatal());
            if(s.partialPresence()&&!previous){
                assertTrue(i-lastStart>=b.cooldownMin());
                lastStart=i;starts++;
            }
            previous=s.partialPresence();
        }
        assertTrue(starts>0);
        for(int i=0;i<100;i++){s=step(s,15,0).state();assertFalse(s.partialPresence());}
    }
    @Test void toleranceFollowsElapsedWorldDays(){
        assertEquals(7,b.tolerance(0));
        assertEquals(8,b.tolerance(24000L));
        assertEquals(9,b.tolerance(3*24000L));
        assertEquals(10,b.tolerance(4*24000L));
    }
    @Test void invalidConfigIsRejected(){
        assertThrows(IllegalArgumentException.class,()->new DarknessDomain.Balance(7,3,11,1,4,40,12,3,7,300,600));
    }
}
