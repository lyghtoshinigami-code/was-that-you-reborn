package wasthatyou.darkness.events;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static wasthatyou.darkness.events.PursuerLowRoute.*;

class PursuerLowRouteTest {
    private static Cell c(int x,int z){return new Cell(x,z);}
    private static final List<Seed> START=List.of(new Seed(c(0,0),0));
    private static class Grid implements Terrain {
        final Set<Cell> standing=new HashSet<>(),low=new HashSet<>();
        void tall(int x,int z){standing.add(c(x,z));low.add(c(x,z));}
        void tunnel(int x,int z){low.add(c(x,z));}
        public boolean standing(Cell at){return standing.contains(at);}
        public boolean leg(Cell a,Cell b,boolean crouch){
            return Math.abs(a.x()-b.x())+Math.abs(a.z()-b.z())==1
                    &&(crouch?low:standing).contains(a)&&(crouch?low:standing).contains(b);
        }
    }
    private Grid straight(){
        Grid g=new Grid();
        for(int x=0;x<=10;x++){if(x>=3&&x<=7)g.tunnel(x,0);else g.tall(x,0);}
        return g;
    }
    @Test void shortTunnelBeatsLongStandingDetour(){
        Grid g=straight();
        for(int z=1;z<=4;z++){g.tall(0,z);g.tall(10,z);}
        for(int x=1;x<10;x++)g.tall(x,4);
        var p=find(START,10,0,false,g);
        assertNotNull(p);assertTrue(p.complete());
        assertTrue(p.steps().stream().anyMatch(Step::low));
        assertTrue(prefer(p.complete(),p.cost(),p.remaining(),true,18,0));
        assertFalse(prefer(p.complete(),p.cost(),p.remaining(),true,5,0));
    }
    @Test void goalInsideLowTunnelIsValid(){
        var p=find(START,5,0,false,straight());
        assertNotNull(p);assertTrue(p.complete());assertTrue(p.steps().getLast().low());
        assertEquals(c(5,0),p.steps().getLast().cell());
    }
    @Test void bentLowCorridorRetainsTurnsAndExit(){
        Grid g=new Grid();g.tall(0,0);g.tall(1,0);
        g.tunnel(2,0);g.tunnel(2,1);g.tunnel(2,2);g.tunnel(3,2);g.tall(4,2);g.tall(5,2);
        var p=find(START,5,2,false,g);
        assertNotNull(p);assertTrue(p.complete());
        assertTrue(p.steps().contains(new Step(c(2,1),true)));
        assertFalse(p.steps().getLast().low());
    }
    @Test void ordinaryDirectRouteNeverForcesCrawl(){
        Grid g=new Grid();for(int x=0;x<=10;x++)g.tall(x,0);
        assertNull(find(START,10,0,false,g));
    }
    @Test void canPlanFromInsideWithoutStandingUp(){
        var p=find(List.of(new Seed(c(5,0),0)),9,0,true,straight());
        assertNotNull(p);assertTrue(p.complete());assertTrue(p.steps().getFirst().low());assertFalse(p.steps().getLast().low());
    }
    @Test void oneBlockOrSealedCellIsNotAValidEdge(){
        Grid g=straight();g.low.remove(c(4,0));g.standing.remove(c(4,0));
        var p=find(START,9,0,false,g);
        assertTrue(p==null||!p.complete());
    }
}
