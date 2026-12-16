import java.util.ArrayList;
import java.util.HashSet;
import java.util.Map;
import java.util.Random;
import wasthatyou.darkness.events.PursuerExplorer;
import wasthatyou.darkness.events.PursuerExplorer.Cell;

/** One planning call per seed. No collision, lighting or physical movement in this microbenchmark. */
public class PursuerGraphLab {
    public static void main(String[] args) {
        int reached=0, expanded=0;
        for (int seed=0; seed<100; seed++) {
            var rng=new Random(seed);
            var walls=new HashSet<Cell>();
            for(int x=0;x<25;x++) for(int z=0;z<15;z++)
                if(rng.nextDouble()<.24 && z!=7 && x!=1) walls.add(new Cell(x,0,z));
            Cell start=new Cell(1,0,6+seed%3), target=new Cell(23,0,7);
            var result=PursuerExplorer.approach(start,c->{
                var list=new ArrayList<Cell>();
                for(int[] d:new int[][]{{1,0},{0,1},{-1,0},{0,-1}}){
                    Cell b=new Cell(c.x()+d[0],0,c.z()+d[1]);
                    if(b.x()>=0&&b.z()>=0&&b.x()<25&&b.z()<15&&!walls.contains(b)) list.add(b);
                }
                return list;
            }, Map.of(),192,target);
            if(!result.cells().isEmpty()&&result.cells().getLast().equals(target)) reached++;
            expanded+=result.expanded();
        }
        System.out.println("reached="+reached+"/100, expanded="+expanded);
    }
}
