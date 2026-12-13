package wasthatyou.darkness;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import wasthatyou.darkness.events.PursuerAttention;
import wasthatyou.darkness.events.PursuerPresentation;
import wasthatyou.darkness.events.PursuerTargetMemory;
import static wasthatyou.darkness.events.PursuerAttention.Phase.*;

class PursuerTransitionsTest {
    @Test void sightThenSearchUntilEvidenceExpires(){
        var attention=new PursuerAttention();
        var memory=new PursuerTargetMemory<String>();
        memory.observe(null,"door",0,PursuerTargetMemory.Sense.SIGHT);
        for(int tick=0;tick<=400;tick++){
            var phase=attention.decideNormal(memory.active(tick),tick==0,true);
            assertEquals(tick<5?TARGET:tick<400?PURSUE:PATROL,phase,"tick "+tick);
        }
    }
    @Test void soundThenSightDoesNotRestartObservation(){
        var attention=new PursuerAttention();
        attention.hearNormal();
        for(int tick=1;tick<=4;tick++){
            assertEquals(tick<4?TARGET:PURSUE,attention.decideNormal(true,true,true));
        }
        assertEquals(PATROL,attention.decideNormal(false,false,false));
        assertEquals(PURSUE,attention.decideNormal(true,true,false));
    }
    @Test void interruptedObservationCannotOutliveEvidence(){
        var attention=new PursuerAttention();
        assertEquals(TARGET,attention.decideNormal(true,true,true));
        assertEquals(PATROL,attention.decideNormal(false,false,true));
        assertEquals(-1,attention.targetAge());
        assertEquals(PURSUE,attention.decideNormal(true,false,true));
    }
    @Test void listeningAndInvestigationHaveDistinctRestingMotion(){
        assertEquals(0.16f,PursuerPresentation.restingTilt(34,0,false),0.001f);
        for(int tick=68;tick<164;tick++)assertEquals(0f,PursuerPresentation.restingTilt(tick,0.5f,false));
        assertEquals(0.16f,PursuerPresentation.restingTilt(198,0,false),0.001f);
        assertNotEquals(0f,PursuerPresentation.restingTilt(90,0,true));
    }
}
