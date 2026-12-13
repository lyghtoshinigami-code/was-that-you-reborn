package wasthatyou.darkness;

import java.util.Random;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import wasthatyou.darkness.events.*;

class PursuerOverhaulTest {
    @Test void ambientPatrolLeavesCaveClockRunning(){
        assertFalse(WhereLightEnds.takesExposure(true,true,false));
        assertFalse(WhereLightEnds.takesExposure(false,false,false));
        assertTrue(WhereLightEnds.takesExposure(true,false,false));
        assertTrue(WhereLightEnds.takesExposure(true,true,true));
        var balance=DarknessDomain.DEFAULT;
        var state=DarknessDomain.State.initial(balance);
        var random=new Random(42);
        for(int tick=0;tick<=600;tick++){
            assertEquals(tick,state.exposure());
            var rescue=DarknessDomain.step(state,true,4,0,0,balance,random,true);
            assertEquals(tick>=400&&tick<600,rescue.repel(),"tick "+tick);
            assertFalse(DarknessDomain.step(state,true,4,0,0,balance,random,false).repel());
            var next=DarknessDomain.step(state,true,0,0,0,balance,random,true);
            assertEquals(tick>=599,next.fatal());
            state=next.state();
        }
    }
    @Test void observationRequiresSpaceSightAndCooldown(){
        assertTrue(NocturnalPresenceRules.canObserve(10,true,0));
        assertFalse(NocturnalPresenceRules.canObserve(10,false,0));
        assertFalse(NocturnalPresenceRules.canObserve(10,true,1));
        assertFalse(NocturnalPresenceRules.canObserve(5,true,0));
        assertFalse(NocturnalPresenceRules.canObserve(16,true,0));
    }
    @Test void singleImpactAtThirteenAndNoneAfterEarlyCancellation(){
        int hits=0;
        for(int elapsed=1;elapsed<=32;elapsed++){
            boolean hit=PursuerHuntRules.impact(32-elapsed);
            assertEquals(elapsed==13,hit);
            if(hit)hits++;
        }
        assertEquals(1,hits);
        assertFalse(PursuerHuntRules.impact(0));
    }
    @Test void movingAwayOrBehindInvalidatesTheSwipe(){
        assertTrue(PursuerHuntRules.swipe(9,0,1.8,1));
        assertFalse(PursuerHuntRules.swipe(9.01,0,1.8,1));
        assertFalse(PursuerHuntRules.swipe(2,0,1.8,-1));
        assertFalse(PursuerHuntRules.swipe(2,2.1,4,1));
        assertFalse(PursuerHuntRules.swipe(2,-3,-0.36,1));
        assertFalse(PursuerHuntRules.swipe(Double.NaN,0,1.8,1));
    }
    @Test void staleAndDistantSoundsDoNotResolveLiveEntities(){
        assertTrue(DeadSilenceHearing.checkContact(50,0,36));
        assertFalse(DeadSilenceHearing.checkContact(51,0,1));
        assertFalse(DeadSilenceHearing.checkContact(2,1,1));
        assertFalse(DeadSilenceHearing.checkContact(1,0,36.01));
        assertFalse(DeadSilenceHearing.checkContact(-1,0,0));
    }
    @Test void unreachableLightBoundaryHasAFiniteWait(){
        assertFalse(PursuerLightRules.shouldDepart(399,400,false));
        assertTrue(PursuerLightRules.shouldDepart(400,400,false));
        assertFalse(PursuerLightRules.shouldDepart(400,400,true));
        assertTrue(PursuerLightRules.shouldDepart(800,400,true));
    }
}
