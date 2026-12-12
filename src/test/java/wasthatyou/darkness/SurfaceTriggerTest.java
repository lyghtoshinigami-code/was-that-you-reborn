package wasthatyou.darkness;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class SurfaceTriggerTest {
 @Test void continuousTenSeconds(){
  int ticks=0;
  for(int i=0;i<199;i++)ticks=WhereLightEnds.surfaceExposure(ticks,0,false);
  assertEquals(199,ticks);
  assertEquals(200,WhereLightEnds.surfaceExposure(ticks,0,false));
  assertEquals(0,WhereLightEnds.surfaceExposure(ticks,1,false));
  assertEquals(0,WhereLightEnds.surfaceExposure(ticks,0,true));
 }
}
