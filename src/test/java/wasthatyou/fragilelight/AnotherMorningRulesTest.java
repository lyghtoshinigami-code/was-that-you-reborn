package wasthatyou.fragilelight;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static wasthatyou.fragilelight.AnotherMorningRules.*;

class AnotherMorningRulesTest {
    @Test void ordinaryNightDoesNotQualify(){
        assertFalse(survived(sample(null,22999,false,false,false),23000));
    }
    @Test void directAttackOrGrabQualifiesAtDawn(){
        var hit=attacked(null,22990);
        assertFalse(survived(hit,22999));
        assertTrue(survived(sample(hit,22999,false,false,false),23000));
        assertTrue(survived(sample(null,22999,false,true,false),23000));
    }
    @Test void patrolRequiresTwoSecondsNearby(){
        Attempt a=null;
        for(int i=0;i<PATROL_TICKS-1;i++)a=sample(a,22960+i,true,false,false);
        assertFalse(a.threatened());
        a=sample(a,22999,true,false,false);
        assertTrue(survived(a,23000));
    }
    @Test void sleepsOnlyCountAfterEncounterAndTimeSkipsDont(){
        var hit=attacked(null,14000);
        assertFalse(survived(hit,24000));
        assertTrue(survived(sample(hit,14001,false,false,true),24000));
        assertFalse(survived(sample(null,14001,false,false,true),24000));
        assertFalse(survived(sample(hit,14001,false,false,true),48000));
        assertFalse(survived(sample(hit,22999,false,false,false),23000));
    }
}
