package wasthatyou.darkness;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import wasthatyou.darkness.events.PursuerExplorer;
import wasthatyou.darkness.events.PursuerExplorer.Cell;
class PursuerExplorerTest {
    @Test void choosesReachableCellsAndCanRetreatFromDeadEnd(){
        Cell a=new Cell(0,0,0),b=new Cell(1,0,0),c=new Cell(1,0,1),d=new Cell(0,0,1);
        Map<Cell,List<Cell>> graph=Map.of(a,List.of(b),b,List.of(a,c),c,List.of(b,d),d,List.of(c));
        var route=PursuerExplorer.explore(a,p->graph.getOrDefault(p,List.of()),Map.of(),192,1,0);
        assertFalse(route.cells().isEmpty());
        Cell previous=a;
        for(Cell next:route.cells()){assertTrue(graph.get(previous).contains(next));previous=next;}
        assertEquals(d,PursuerExplorer.approach(a,p->graph.getOrDefault(p,List.of()),Map.of(),192,d).cells().getLast());
    }
    @Test void memoryFavorsUnvisitedBranch(){
        Cell a=new Cell(0,0,0),b=new Cell(1,0,0),c=new Cell(2,0,0),d=new Cell(-1,0,0),f=new Cell(-2,0,0);
        Map<Cell,List<Cell>> graph=Map.of(a,List.of(b,d),b,List.of(c),d,List.of(f));
        assertEquals(f,PursuerExplorer.explore(a,p->graph.getOrDefault(p,List.of()),Map.of(c,10),192,1,0).cells().getLast());
    }
}
