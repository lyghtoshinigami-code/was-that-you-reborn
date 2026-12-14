package wasthatyou.darkness.events;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static wasthatyou.darkness.events.PresenceAdvisor.Route.TRAIL;
import static wasthatyou.darkness.events.PresenceAdvisor.Route.CAVE;
import static wasthatyou.darkness.events.PresenceEngineering.Cost;
import static wasthatyou.darkness.events.PresenceEngineering.Kind.*;

class PresenceExpeditionTest {
    @Test void preferConfirmedYieldButAvoidBlindDigging(){
        assertEquals(List.of(TRAIL,CAVE,PresenceAdvisor.Route.STAIR),PresenceExpedition.entrances(true,true,true,true));
        assertEquals(List.of(CAVE,TRAIL),PresenceExpedition.entrances(true,true,false,false));
        assertTrue(PresenceExpedition.entrances(false,false,false,false).isEmpty());
    }
    @Test void offlineSurveyHasFixedBudgetAndRestartsAfterInterruption(){
        var trip=new PresenceExpedition();
        for(int age=0;age<=25;age++){
            assertEquals(age%5==0,trip.surveyDue(age));
            if(age%5==0)assertEquals(age==25,trip.surveyed(age));
        }
        trip.reset();assertTrue(trip.surveyDue(26));assertFalse(trip.surveyed(26));
    }
    @Test void exitWithLastLightOrSafetyRiskOrEnoughMaterial(){
        assertNull(PresenceExpedition.stop(1,3,true,true,2,12,1));
        assertEquals("reserve_exit_light",PresenceExpedition.stop(1,3,true,true,1,12,1));
        assertEquals("unsafe_expedition",PresenceExpedition.stop(1,3,true,true,8,5,1));
        assertEquals("unsafe_expedition",PresenceExpedition.stop(1,3,true,true,8,12,.3f));
        assertEquals("mine_resource_target_met",PresenceExpedition.stop(3,3,true,true,2,12,1));
        assertNull(PresenceExpedition.stop(0,3,false,false,0,12,1));
    }
    @Test void noEarlyAbandonmentBeforeEvidenceAndNoVetoOfMandatoryReturn(){
        assertFalse(PresenceExpedition.reviewFrontier(2,false,8,6));
        assertTrue(PresenceExpedition.reviewFrontier(3,false,8,6));
        assertTrue(PresenceExpedition.reviewFrontier(1,true,8,6));
        assertFalse(PresenceExpedition.reviewFrontier(4,true,1,6));
        assertFalse(PresenceExpedition.reviewFrontier(4,true,8,42));
        assertFalse(PresenceExpedition.reviewFrontier(16,true,8,39));
    }
    @Test void routeNeedsMaterialsPermissionAndProgress(){
        var bridge=new Cost(BRIDGE,3,66,3,3);
        var choices=List.of(bridge,new Cost(TUNNEL,0,1,5,2),new Cost(PILLAR,2,20,1,0));
        assertNull(PresenceEngineering.best(choices,2,true,0));
        assertNull(PresenceEngineering.best(choices,3,false,0));
        assertEquals(bridge,PresenceEngineering.best(choices,3,true,0));
    }
    @Test void aShortDetourPreservesResourcesAndLearningCanChangeRoute(){
        var fill=new Cost(FILL,1,18,1,1);var path=new Cost(DETOUR,0,86,0,1);
        var options=List.of(fill,path,new Cost(STAIR,0,120,2,2),new Cost(CLEAR,0,180,1,1));
        assertEquals(fill,PresenceEngineering.best(options,1,true,0));
        assertEquals(path,PresenceEngineering.best(options,1,false,0));
        assertEquals(path,PresenceEngineering.best(options,1,true,4));
    }
    @Test void chooseWalkOverExpensiveConstruction(){
        var path=new Cost(DETOUR,0,20,0,1);
        var options=List.of(new Cost(BRIDGE,3,66,3,3),new Cost(PILLAR,4,72,2,4),path);
        assertEquals(path,PresenceEngineering.best(options,99,true,0));
        assertEquals(path,PresenceEngineering.best(options.reversed(),99,true,0));
    }
}
