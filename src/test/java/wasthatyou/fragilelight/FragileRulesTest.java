package wasthatyou.fragilelight;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class FragileRulesTest {
    @Test void lightDecreasesOnlyWithRain(){
        assertEquals(0,FragileRules.nextStage(0,false));
        assertEquals(1,FragileRules.nextStage(0,true));
        assertEquals(2,FragileRules.nextStage(1,true));
        assertEquals(3,FragileRules.nextStage(2,true));
        assertEquals(2,FragileRules.nextStage(3,false));
        assertEquals(0,FragileRules.nextStage(1,false));
        assertEquals(1,FragileRules.nextStage(2,false));
        assertEquals(10,FragileRules.light(0));
        assertEquals(7,FragileRules.light(1));
        assertEquals(4,FragileRules.light(2));
        assertEquals(1,FragileRules.light(3));
    }
    @Test void portableMoisture(){
        int p=0;
        for(int i=0;i<45;i++)p=FragileRules.moistureProgress(p,true,false);
        assertEquals(3,FragileRules.moistureStage(p));
        assertEquals(1,FragileRules.light(FragileRules.moistureStage(p)));
        for(int i=0;i<8;i++)p=FragileRules.moistureProgress(p,false,true);
        assertEquals(0,p);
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
