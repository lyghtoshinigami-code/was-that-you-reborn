package wasthatyou.darkness.events;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static wasthatyou.darkness.events.PursuerVerticalPassage.*;

class PursuerVerticalPassageTest {
    static class Fixture implements Probe {
        Vec3 start=Vec3.ZERO,end;
        boolean light=true,floor=true,clear=true;
        Fixture(Vec3 end){this.end=end;}
        public boolean stand(Vec3 p){return p.equals(start)||floor&&p.equals(end);}
        public boolean free(Vec3 a,Vec3 b){return clear&&b.y<=maxFeetY()&&b.y>=minFeetY();}
        public boolean permitted(Vec3 a,Vec3 b){return light;}
        public double minFeetY(){return -64;}
        public double maxFeetY(){return 315;}
        Plan plan(boolean run){return find(start,end,run,this);}
    }
    @Test void onlyLeapImpactAndExactContact(){
        assertEquals("leap_impact",PursuerAnimationCatalog.name(CLIP));
        assertEquals(61,END);
        for(Vec3 goal:new Vec3[]{new Vec3(2,315,0),new Vec3(120,0,0),new Vec3(-80,40,70),
                new Vec3(0,-64,3),new Vec3(2,2,0),new Vec3(0,80,0),new Vec3(2,0,0)}){
            for(boolean run:new boolean[]{false,true}){
                var p=new Fixture(goal).plan(run);
                assertNotNull(p);
                assertEquals(Vec3.ZERO,p.point(TAKEOFF,1));
                assertEquals(goal,p.point(CONTACT,p.subdivisions()));
                assertEquals(goal,p.point(END,1));
                Vec3 prev=p.entry();
                for(int i=TAKEOFF+1;i<=CONTACT;i++)for(int j=1;j<=p.subdivisions();j++){
                    var next=p.point(i,j);
                    assertTrue(next.distanceTo(prev)<.651);
                    prev=next;
                }
            }
        }
    }
    @Test void rejectsInvalidOrChangedTerrain(){
        var f=new Fixture(new Vec3(9,0,0));var p=f.plan(true);
        assertNotNull(p);
        assertTrue(p.point(25,1).y>1);
        f.clear=false;assertFalse(p.clear(f));assertNull(f.plan(true));f.clear=true;
        f.light=false;assertNull(f.plan(false));f.light=true;
        f.floor=false;assertNull(f.plan(true));
        assertNull(new Fixture(new Vec3(3,316,0)).plan(true));
        assertNull(new Fixture(new Vec3(3,-65,0)).plan(true));
        assertNull(new Fixture(Vec3.ZERO).plan(true));
    }
    @Test void clearsWallAndCliff(){
        var up=new Fixture(new Vec3(3,20,0)){
            public boolean free(Vec3 a,Vec3 b){return b.x<=0||a.y>=20;}
        };
        assertTrue(up.plan(true).steep());
        var down=new Fixture(new Vec3(3,-20,0)){
            public boolean free(Vec3 a,Vec3 b){return b.y>=0||a.x>=3;}
        };
        assertTrue(down.plan(false).steep());
    }
    @Test void avoidsGratuitousShortJumps(){
        var f=new Fixture(new Vec3(2,2,0));var p=f.plan(false);
        assertTrue(prefer(f.start,p,f.end,15,0,true));
        assertFalse(prefer(f.start,p,f.end,3.5,0,true));
        assertTrue(sameVerticalLeg(p,f.start,f.end));
        assertFalse(sameVerticalLeg(p,f.start,new Vec3(1,1,0)));
    }
}
