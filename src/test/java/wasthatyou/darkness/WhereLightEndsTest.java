package wasthatyou.darkness;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class WhereLightEndsTest{
    @Test void surfaceNeverFallsBackToFatal(){
        assertEquals(WhereLightEnds.Limit.WAIT_FOR_BODY,WhereLightEnds.atLimit(true,false));
        assertEquals(WhereLightEnds.Limit.PHYSICAL,WhereLightEnds.atLimit(true,true));
    }
    @Test void caveWaitsForValidBody(){
        assertEquals(WhereLightEnds.Limit.WAIT_FOR_BODY,WhereLightEnds.atLimit(false,false));
        assertEquals(WhereLightEnds.Limit.PHYSICAL,WhereLightEnds.atLimit(false,true));
    }
    @Test void terrainIncludesForestCanopyAndExcludesDeepCave(){
        assertTrue(WhereLightEnds.surface(70,70,0));
        assertTrue(WhereLightEnds.surface(65,70,10));
        assertFalse(WhereLightEnds.surface(20,70,0));
        assertEquals(600,DarknessRules.FATAL_TICKS);
    }
}
