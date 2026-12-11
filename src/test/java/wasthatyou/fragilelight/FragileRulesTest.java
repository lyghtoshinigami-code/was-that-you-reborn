package wasthatyou.fragilelight;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class FragileRulesTest {
    @Test void torchExtinguishesAt25Seconds(){
        int p=0;
        for(int i=0;i<24;i++)p=FragileRules.moistureProgress(p,true,false);
        assertEquals(2,FragileRules.moistureStage(p));
        p=FragileRules.moistureProgress(p,true,false);
        assertEquals(3,FragileRules.moistureStage(p));
        assertEquals(0,FragileRules.light(3));
        assertEquals(10,FragileRules.light(0));
    }
    @Test void exactDryingTimes(){
        for(boolean heat:new boolean[]{false,true}){
            int seconds=heat?40:300,p=600,coal=0;
            for(int i=0;i<seconds-1;i++){
                p=FragileRules.moistureProgress(p,false,heat);
                coal=FragileRules.dryProgress(coal,false,heat);
                assertEquals(3,FragileRules.torchStage(3,p));
                assertTrue(coal<600);
            }
            assertEquals(0,FragileRules.moistureProgress(p,false,heat));
            assertEquals(0,FragileRules.torchStage(3,0));
            assertEquals(600,FragileRules.dryProgress(coal,false,heat));
        }
        assertEquals(0,FragileRules.dryProgress(599,true,true));
    }
}
