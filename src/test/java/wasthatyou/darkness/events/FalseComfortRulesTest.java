package wasthatyou.darkness.events;

import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static wasthatyou.darkness.events.FalseComfortRules.*;

class FalseComfortRulesTest {
    @Test void peaceAndUnfulfilledGuaranteeOptionalRecoveryWindow(){
        var random=new Random(900);
        int night=0,day=0;
        for(int i=0;i<10000;i++){
            var peace=quiet(random::nextInt);
            assertTrue(peace.ticks()>=8*MINUTE&&peace.ticks()<=25*MINUTE);
            assertEquals(Phase.PEACE,peace.phase());
            var warning=after(DreadRules.Event.UNFULFILLED,random::nextInt);
            assertTrue(warning.ticks()>=8*MINUTE&&warning.ticks()<=20*MINUTE);
            assertEquals(Phase.PEACE,warning.phase());
            if(skip(true,random::nextInt))night++;
            if(skip(false,random::nextInt))day++;
        }
        assertTrue(night>day&&day>1000&&night<5000);
        assertEquals(Phase.AFTERMATH,phase(Phase.AFTERMATH,100,200,150));
        assertEquals(Phase.WAITING,phase(Phase.AFTERMATH,151,200,150));
        assertEquals(Phase.PEACE,phase(Phase.PEACE,199,200,150));
        assertEquals(Phase.WAITING,phase(Phase.PEACE,200,200,150));
    }
    @Test void familiarSitesRequireTimeAndStayBounded(){
        List<Site> sites=List.of();
        for(int i=0;i<FAMILIAR_SAMPLES-1;i++)sites=observe(sites,0,64,0,(long)i*SAMPLE_TICKS);
        assertFalse(familiar(sites,0,64,0));
        sites=observe(sites,2,64,2,(long)(FAMILIAR_SAMPLES-1)*SAMPLE_TICKS);
        assertTrue(familiar(sites,5,65,5));
        assertFalse(familiar(sites,0,80,0));
        assertFalse(familiar(sites,100,64,0));
        var copy=sites;
        assertEquals(copy,observe(copy,2,64,2,(long)(FAMILIAR_SAMPLES-1)*SAMPLE_TICKS+1));
        for(int i=0;i<1000;i++)sites=observe(sites,100+i*32,64,0,(long)(i+100)*SAMPLE_TICKS);
        assertTrue(sites.size()<=MAX_SITES);
        assertTrue(familiar(sites,0,64,0));
    }
    @Test void selectionKeepsOldEligibilityAndAvoidsRepetition(){
        var random=new Random(353);
        int familiar=0,threat=0,glimpse=0;
        DreadRules.Event last=null,earlier=null;
        for(int i=0;i<50000;i++){
            var event=DreadRules.choose(5,false,false,true,true,true,last,earlier,random::nextInt);
            if(event==DreadRules.Event.FAMILIAR)familiar++;
            if(event==DreadRules.Event.UNFULFILLED)threat++;
            if(event==DreadRules.Event.GLIMPSE)glimpse++;
            assertNotEquals(DreadRules.Event.NIGHT_PATROL,event);
            if(event!=DreadRules.Event.AUDIO)assertNotEquals(last,event);
            earlier=last;last=event;
            var away=DreadRules.choose(5,false,false,true,false,true,null,null,random::nextInt);
            assertNotEquals(DreadRules.Event.FAMILIAR,away);
            var early=DreadRules.choose(1,false,false,true,true,true,null,null,random::nextInt);
            assertEquals(DreadRules.Event.AUDIO,early);
        }
        assertTrue(familiar>500&&threat>500&&glimpse>100);
        for(var a:Anomaly.values()){
            var pool=anomalies(a,random::nextInt);assertFalse(pool.contains(a));assertEquals(3,pool.size());
        }
        assertFalse(visibleRange(64));assertTrue(visibleRange(100));assertFalse(visibleRange(289));
    }
}
