package wasthatyou.darkness;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import wasthatyou.darkness.events.PursuerExplorer;
import wasthatyou.darkness.events.PursuerExplorer.Cell;
import wasthatyou.darkness.events.PursuerSpatialMemory;
class PursuerSpatialMemoryTest {
    @Test void successLowersCostAndFailureExpires(){
        var m=new PursuerSpatialMemory();Cell a=new Cell(0,0,0),b=new Cell(1,0,0);
        for(int i=0;i<8;i++)m.success(a,b,100);
        assertTrue(m.cost(a,b,100)<1);
        m.failure(a,b,101);
        assertTrue(m.blocked(a,b,102));assertFalse(m.blocked(a,b,501));
        assertTrue(m.cost(a,b,102)>1);
        m.success(a,b,502);assertFalse(m.blocked(a,b,502));
        assertTrue(m.cost(a,b,502)<1);
    }
    @Test void prefersReliableRouteAndStillRechecksTerrain(){
        Cell a=new Cell(0,0,0),b=new Cell(1,0,0),c=new Cell(0,0,1),d=new Cell(1,0,1);
        var m=new PursuerSpatialMemory();
        for(int i=0;i<4;i++)m.failure(a,b,0);
        m.success(a,c,0);m.success(c,d,0);
        Map<Cell,List<Cell>> graph=Map.of(a,List.of(b,c),b,List.of(d),c,List.of(d));
        var plan=PursuerExplorer.approach(a,p->graph.getOrDefault(p,List.of()),p->0,(x,y)->m.cost(x,y,1000),192,d);
        assertEquals(List.of(c,d),plan.cells());
        var changed=PursuerExplorer.approach(a,p->p.equals(a)?List.of(b):p.equals(b)?List.of(d):List.of(),p->0,(x,y)->m.cost(x,y,1000),192,d);
        assertEquals(List.of(b,d),changed.cells());
    }
    @Test void persistenceSnapshotAndBounds(){
        var m=new PursuerSpatialMemory();Cell a=new Cell(0,0,0),b=new Cell(1,0,0);
        m.visit(a,30);m.success(a,b,30);
        var copy=new PursuerSpatialMemory();m.visits().forEach(copy::restore);m.transitions().forEach(copy::restore);
        assertEquals(m.visitWeight(a,30),copy.visitWeight(a,30));
        assertEquals(m.cost(a,b,30),copy.cost(a,b,30));
        for(int i=0;i<5000;i++)m.visit(new Cell(i,0,0),31);
        assertEquals(PursuerSpatialMemory.VISIT_LIMIT,m.visitCount());
    }
}
