package wasthatyou.fragilelight;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class FragileRulesTest {
    @Test void lightDecreasesOnlyWithRain(){
        assertEquals(0,FragileRules.nextStage(0,false));
        assertEquals(1,FragileRules.nextStage(0,true));
        assertEquals(2,FragileRules.nextStage(1,true));
        assertEquals(3,FragileRules.nextStage(2,true));
        assertEquals(3,FragileRules.nextStage(3,false));
        assertEquals(0,FragileRules.nextStage(1,false));
        assertEquals(1,FragileRules.nextStage(2,false));
        assertEquals(14,FragileRules.light(0));
        assertEquals(9,FragileRules.light(1));
        assertEquals(4,FragileRules.light(2));
        assertEquals(0,FragileRules.light(3));
    }
    @Test void dryingRequiresShelterAndHeatAccelerates(){
        int normal=0,heated=0;
        for(int i=0;i<10;i++){
            normal=FragileRules.dryProgress(normal,false,false);
            heated=FragileRules.dryProgress(heated,false,true);
        }
        assertEquals(10,normal);assertEquals(60,heated);
        assertEquals(0,FragileRules.dryProgress(59,true,true));
        assertEquals(60,FragileRules.dryProgress(59,false,true));
    }
}
