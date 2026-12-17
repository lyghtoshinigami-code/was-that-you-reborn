package wasthatyou.darkness.events;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static wasthatyou.darkness.events.PursuerVerticalPassage.*;

class PursuerVerticalPassageTest {
    static final Vec3 ENTRY=Vec3.ZERO;
    static class Fixture implements Probe {
        final Vec3 entry,landing;
        boolean wall=true, clear=true, light=true, floor=true, approach=true, upperSupported=false;
        Fixture(int height){this(0,height);}
        Fixture(int y,int height){entry=new Vec3(0,y,0);landing=new Vec3(2,y+height,0);}
        public boolean stand(Vec3 p){return approach&&p.equals(entry)||floor&&p.equals(landing);}
        public boolean flat(Vec3 a,Vec3 b){return approach&&a.equals(entry)&&b.equals(entry);}
        public boolean free(Vec3 a,Vec3 b){return clear;}
        public boolean blocked(Vec3 p){return wall&&p.x==1&&p.z==0&&p.y>=entry.y&&p.y<landing.y;}
        public boolean supported(Vec3 p){return upperSupported;}
        public boolean permitted(Vec3 a,Vec3 b){return light;}
        public double minFeetY(){return -64;}
        public double maxFeetY(){return 315;}
        Plan plan(boolean running){return find(entry,landing,running,this);}
    }
    @Test void riseScalesToWorldHeightAndRetainsGrabAndPullUp(){
        for(int h:new int[]{2,3,4,20,80,250,315}){
            var f=new Fixture(h);var p=f.plan(false);
            assertNotNull(p);
            assertEquals(f.landing,p.landing());
            assertEquals(h==2?Kind.LEAP:Kind.CLIMB,p.kind());
            assertEquals(PursuerAnimationCatalog.id("leap_up"),p.phases().get(1).clip());
            if(h>2){
                assertEquals(PursuerAnimationCatalog.id("ledge_grab"),p.phases().get(2).clip());
                assertEquals(PursuerAnimationCatalog.id("pull_up"),p.phases().getLast().clip());
                assertTrue(p.phases().get(1).ticks()>=Math.ceil((h-1)/.45));
            }
            assertTrue(animationRate(p,1)>0);
        }
        assertNull(new Fixture(316).plan(false));
    }
    @Test void descentSelectsRealGaitNotHeightAndIsBoundedOnlyByWorld(){
        for(int h:new int[]{2,3,10,64,100,230,314}){
            var f=new Fixture(250,-h);
            var walking=f.plan(false);var running=f.plan(true);
            assertNotNull(walking);assertNotNull(running);
            assertEquals(Kind.DESCENT,walking.kind());
            assertEquals(Kind.DROP,running.kind());
            assertEquals(PursuerAnimationCatalog.id("deliberate_descent"),walking.phases().getLast().clip());
            assertEquals(PursuerAnimationCatalog.id("drop_down"),running.phases().getLast().clip());
            assertEquals(f.landing,walking.phases().getLast().end());
            assertEquals(f.landing,running.phases().getLast().end());
            assertTrue(running.phases().getLast().ticks()<walking.phases().getLast().ticks());
            assertEquals(animationRate(running,1),animationRate(running,2));
        }
        assertNull(new Fixture(250,-315).plan(true));
    }
    @Test void rejectsBlockedCeilingsLightMissingLandingAndFakeLedge(){
        var f=new Fixture(80);
        f.clear=false;assertNull(f.plan(false));f.clear=true;
        f.light=false;assertNull(f.plan(false));f.light=true;
        f.floor=false;assertNull(f.plan(false));f.floor=true;
        f.wall=false;assertNull(f.plan(false));f.wall=true;
        f.approach=false;assertNull(f.plan(false));
        var d=new Fixture(250,-100);d.upperSupported=true;assertNull(d.plan(true));
        assertNull(find(ENTRY,new Vec3(3,0,0),true,new Fixture(2)));
    }
    @Test void verticalCandidateCompetesWithOrdinaryDetour(){
        var f=new Fixture(2);var plan=f.plan(false);
        assertNotNull(plan);
        assertTrue(prefer(f.entry,plan,f.landing,15,0,true));
        assertTrue(sameVerticalLeg(plan,f.entry,f.landing));
        assertFalse(sameVerticalLeg(plan,f.entry,new Vec3(1,1,0)));
        assertFalse(sameVerticalLeg(plan,f.entry,new Vec3(100,2,0)));
        assertFalse(prefer(f.entry,plan,f.landing,3.5,0,true));
        assertTrue(prefer(f.entry,plan,f.landing,Double.POSITIVE_INFINITY,0,false));
        var down=new Fixture(250,-8);
        var drop=down.plan(true);var descent=down.plan(false);
        assertNotNull(drop);assertNotNull(descent);
        assertEquals(Kind.DROP,drop.kind());
        assertEquals(Kind.DESCENT,descent.kind());
        assertTrue(prefer(down.entry,drop,down.landing,25,0,true));
    }
    @Test void alternateSupportedAlignmentIsConsidered(){
        Vec3 offCentre=new Vec3(0,0,.65);
        var f=new Fixture(3){
            @Override public boolean flat(Vec3 a,Vec3 b){
                return b.equals(entry)&&(a.equals(entry)||a.equals(offCentre));
            }
        };
        var p=find(offCentre,f.landing,false,f);
        assertNotNull(p);
        assertEquals(f.entry,p.phases().getFirst().end());
        assertEquals(Kind.CLIMB,p.kind());
    }
}
