package wasthatyou.darkness;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import wasthatyou.darkness.events.PursuerExplorer;
import wasthatyou.darkness.events.PursuerExplorer.Cell;
import wasthatyou.darkness.events.PursuerMotionPolicy;
import wasthatyou.darkness.events.PursuerLightRules;
import wasthatyou.darkness.events.PursuerSpatialMemory;
import static wasthatyou.darkness.events.PursuerMotionPolicy.Driver.*;

class PursuerPassageTest {
    @Test void commandsHaveOneOwnerEvenAcrossOverlappingTransitions(){
        for(int flags=0;flags<32;flags++){
            boolean hold=(flags&1)!=0, fluid=(flags&2)!=0, drop=(flags&4)!=0;
            boolean direct=(flags&8)!=0, path=(flags&16)!=0;
            var d=PursuerMotionPolicy.driver(hold,fluid,drop,direct,path);
            assertEquals(hold||!fluid&&!drop&&!path&&!direct,d==HOLD);
            if(hold)continue;
            if(fluid)assertEquals(VANILLA,d);
            else if(drop)assertEquals(DROP,d);
            else if(path)assertEquals(PATH,d);
            else if(direct)assertEquals(DIRECT,d);
        }
    }

    @Test void onlyPhysicalDirectedStepsCanBeLearned(){
        var m=new PursuerSpatialMemory();
        var a=new Cell(0,3,0);
        var b=new Cell(1,0,0);
        assertTrue(m.success(a,b,1));
        assertFalse(m.success(b,a,2));
        assertFalse(m.success(a,new Cell(1,-1,0),2));
        assertFalse(m.success(a,new Cell(1,3,1),2));
        assertFalse(PursuerSpatialMemory.continuous(1,0));
        assertFalse(PursuerSpatialMemory.continuous(.1,2));
        assertTrue(PursuerSpatialMemory.continuous(.1,-.8));
        assertEquals(1,m.edgeCount());
        assertEquals(1,m.cost(b,a,3));
        assertEquals(.95,m.cost(a,b,3),.001);
    }

    @Test void retryAndDecayDoNotResurrectStaleSuccesses(){
        var m=new PursuerSpatialMemory();
        var a=new Cell(0,0,0);
        var b=new Cell(1,0,0);
        for(int i=0;i<12;i++)m.success(a,b,1);
        m.failure(a,b,200000);
        assertFalse(m.canRecheck(a,b,200001));
        assertTrue(m.canRecheck(a,b,200012));
        assertTrue(m.blocked(a,b,200012));
        assertFalse(m.blocked(a,b,200060));
        assertEquals(1.9,m.cost(a,b,200012),.001);
        m.success(a,b,200013);
        assertEquals(.95,m.cost(a,b,200013),.001);
    }

    @Test void approachCanGoBackwardsAndUseMoreThanSixteenLegs(){
        Cell start=new Cell(0,0,0), end=new Cell(24,0,0);
        var plan=PursuerExplorer.approach(start,c->{
            if(c.equals(start))return List.of(new Cell(-1,0,0));
            if(c.x()==-1&&c.z()==0)return List.of(new Cell(-1,0,1));
            return c.x()<24?List.of(new Cell(c.x()+1,0,1)):List.of(end);
        },Map.of(end,12),40,end);
        assertEquals(end,plan.cells().getLast());
        assertTrue(plan.expanded()<=40);
        assertEquals(28,plan.cells().size());
        assertTrue(PursuerExplorer.approach(start,c->List.of(end),Map.of(),0,end).cells().isEmpty());
        assertTrue(PursuerExplorer.approach(start,c->List.of(end),Map.of(),10,start).cells().isEmpty());
    }

    @Test void footprintSamplesNarrowLightIntervalsBetweenTwoClearEndpoints(){
        double x=11.01888872,z=15.93933589,r=.955;
        double dx=12-x,dz=16-z,t=0;
        boolean sawCorner=false;
        int count=0;
        while(t<1){
            double next=Math.min(PursuerLightRules.nextFootprintChange(x,dx,r,t),
                    PursuerLightRules.nextFootprintChange(z,dz,r,t));
            assertTrue(next>t);
            double mid=(next+t)/2;
            sawCorner|=x+mid*dx+r>=12&&z+mid*dz-r<15;
            assertTrue(++count<10);
            t=next;
        }
        assertTrue(sawCorner);
        assertEquals(.5,PursuerLightRules.nextFace(-1,-2,0),1e-9);
        assertEquals(1,PursuerLightRules.nextFace(0,0,0));
    }
}
