package wasthatyou.darkness;
import org.junit.jupiter.api.Test;
import wasthatyou.darkness.events.ManifestationTimeline;
import static org.junit.jupiter.api.Assertions.*;
class ManifestationTimelineTest {
    @Test void timelineBoundaries(){
        int[] boundaries={0,24,56,84,110,130};
        for(int i=0;i<boundaries.length;i++)assertEquals(i,ManifestationTimeline.phase(boundaries[i]));
        assertEquals(0,ManifestationTimeline.age(150));assertEquals(150,ManifestationTimeline.age(0));
        assertEquals(0f,ManifestationTimeline.eyes(110));assertEquals(0.5f,ManifestationTimeline.eyes(120));assertEquals(1f,ManifestationTimeline.eyes(130));
        assertEquals(0,ManifestationTimeline.density(100));
        assertEquals(0,ManifestationTimeline.allowance(180,7));assertEquals(2,ManifestationTimeline.allowance(178,7));
        int cues=0;for(int i=0;i<150;i++)if(ManifestationTimeline.cue(i)>=0)cues++;assertEquals(5,cues);
    }
}
