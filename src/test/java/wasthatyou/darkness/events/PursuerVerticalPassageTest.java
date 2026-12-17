package wasthatyou.darkness.events;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static wasthatyou.darkness.events.PursuerVerticalPassage.*;

class PursuerVerticalPassageTest {
    static final Vec3 ENTRY=Vec3.ZERO, WALL=new Vec3(1,0,0);
    static class Fixture implements Probe {
        final Vec3 landing;
        boolean wall=true, clear=true, light=true, floor=true, approach=true, upperSupported=false;
        Fixture(int height){landing=new Vec3(2,height,0);}
        public boolean stand(Vec3 p){return approach&&p.equals(ENTRY)||floor&&p.equals(landing);}
        public boolean flat(Vec3 a,Vec3 b){return approach&&a.equals(ENTRY)&&b.equals(ENTRY);}
        public boolean free(Vec3 a,Vec3 b){return clear;}
        public boolean blocked(Vec3 p){return wall&&p.equals(WALL);}
        public boolean supported(Vec3 p){return upperSupported;}
        public boolean permitted(Vec3 a,Vec3 b){return light;}
    }
    @Test void realRiseSelectsLeapOrClimbAndMatchesAuthoredDurations(){
        for(int h=2;h<=MAX_CLIMB;h++){
            var f=new Fixture(h);var p=find(ENTRY,f.landing,f);
            assertNotNull(p);
            assertEquals(f.landing,p.landing());
            assertEquals(h==2?Kind.LEAP:Kind.CLIMB,p.kind());
            assertEquals(h==2?18:63,p.phases().stream().filter(x->x.clip()>0).mapToInt(Phase::ticks).sum());
            assertEquals(PursuerAnimationCatalog.id("leap_up"),p.phases().get(1).clip());
            if(h>2){
                assertEquals(PursuerAnimationCatalog.id("ledge_grab"),p.phases().get(2).clip());
                assertEquals(PursuerAnimationCatalog.id("pull_up"),p.phases().getLast().clip());
            }
        }
    }
    @Test void descentMatchesDropOrDeliberateDescentAndStopsAtLimit(){
        for(int h=2;h<=MAX_DESCENT;h++){
            var f=new Fixture(-h);var p=find(ENTRY,f.landing,f);
            assertNotNull(p);
            assertEquals(h<=3?Kind.DROP:Kind.DESCENT,p.kind());
            assertEquals(h<=3?43:78,p.phases().stream().filter(x->x.clip()>0).mapToInt(Phase::ticks).sum());
            assertEquals(f.landing,p.phases().getLast().end());
        }
        var tooHigh=new Fixture(MAX_CLIMB+1);
        var tooLow=new Fixture(-MAX_DESCENT-1);
        assertNull(find(ENTRY,tooHigh.landing,tooHigh));
        assertNull(find(ENTRY,tooLow.landing,tooLow));
    }
    @Test void rejectsBlockedCeilingsLightMissingLandingAndFakeLedge(){
        var f=new Fixture(3);
        f.clear=false;assertNull(find(ENTRY,f.landing,f));f.clear=true;
        f.light=false;assertNull(find(ENTRY,f.landing,f));f.light=true;
        f.floor=false;assertNull(find(ENTRY,f.landing,f));f.floor=true;
        f.wall=false;assertNull(find(ENTRY,f.landing,f));f.wall=true;
        f.approach=false;assertNull(find(ENTRY,f.landing,f));
        var d=new Fixture(-5);d.upperSupported=true;assertNull(find(ENTRY,d.landing,d));
        assertNull(find(ENTRY,new Vec3(3,0,0),new Fixture(2)));
    }
}
