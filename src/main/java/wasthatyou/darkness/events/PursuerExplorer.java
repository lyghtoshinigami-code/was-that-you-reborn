package wasthatyou.darkness.events;
import java.util.*;
/** Reachability-first navigation: graph supplied by full-body terrain checks. */
public final class PursuerExplorer {
    private PursuerExplorer(){}
    public record Cell(int x,int y,int z){
        public double distance(Cell b){return Math.sqrt((double)(x-b.x)*(x-b.x)+(double)(y-b.y)*(y-b.y)+(double)(z-b.z)*(z-b.z));}
    }
    public interface Terrain { List<Cell> neighbors(Cell from); }
    public record Plan(List<Cell> cells,int expanded){}
    public static Plan explore(Cell start,Terrain terrain,Map<Cell,Integer> visits,int budget,double headingX,double headingZ){
        return explore(start,terrain,c->visits.getOrDefault(c,0),(a,b)->1.0,budget,headingX,headingZ);
    }
    public static Plan approach(Cell start,Terrain terrain,Map<Cell,Integer> visits,int budget,Cell target){
        return approach(start,terrain,c->visits.getOrDefault(c,0),(a,b)->1.0,budget,target);
    }
    public static Plan explore(Cell start,Terrain terrain,java.util.function.ToIntFunction<Cell> visits,
            java.util.function.ToDoubleBiFunction<Cell,Cell> cost,int budget,double headingX,double headingZ){
        return plan(start,terrain,visits,cost,budget,headingX,headingZ,null);
    }
    public static Plan approach(Cell start,Terrain terrain,java.util.function.ToIntFunction<Cell> visits,
            java.util.function.ToDoubleBiFunction<Cell,Cell> cost,int budget,Cell target){
        return plan(start,terrain,visits,cost,budget,0,0,target);
    }
    private record Entry(Cell cell,double cost,double priority,int depth,long order){}

    // Targeted searches use weighted A* on cardinal cells. This is a bounded
    // steering search, not a claim of optimality on learned or asymmetric edges.
    private static double priority(Cell a, Cell goal, double cost){
        if(goal==null)return cost;
        int horizontal=Math.abs(a.x-goal.x)+Math.abs(a.z-goal.z);
        int vertical=goal.y>=a.y?goal.y-a.y:(a.y-goal.y+2)/3;
        return cost+1.1*Math.max(horizontal,vertical);
    }
    private static Plan plan(Cell start,Terrain terrain,java.util.function.ToIntFunction<Cell> visits,
            java.util.function.ToDoubleBiFunction<Cell,Cell> edgeCost,int budget,double headingX,double headingZ,Cell target){
        if(budget<=0||start.equals(target))return new Plan(List.of(),0);
        var queue=new PriorityQueue<Entry>(Comparator.comparingDouble(Entry::priority).thenComparingLong(Entry::order));
        var parent=new HashMap<Cell,Cell>();var costs=new HashMap<Cell,Double>();
        long order=0;queue.add(new Entry(start,0,0,0,order++));parent.put(start,start);costs.put(start,0.0);
        Cell best=start;double bestScore=Double.NEGATIVE_INFINITY;int expanded=0;
        while(!queue.isEmpty()&&expanded<budget){
            Entry entry=queue.remove();Cell node=entry.cell();
            if(entry.cost()>costs.get(node)+1e-9)continue;
            expanded++;int d=entry.depth();
            if(d>=2||target!=null&&d>=1){
                double range=start.distance(node);
                double forward=((node.x-start.x)*headingX+(node.z-start.z)*headingZ)/Math.max(1,range);
                double score=Math.min(d,12)*0.30+Math.min(range,10)*0.15+0.8*forward
                        -2.8*visits.applyAsInt(node)-Math.max(0,d-12)*0.40-0.4*(entry.cost()-d);
                if(target!=null)score=-node.distance(target)*3-0.12*entry.cost()-0.45*visits.applyAsInt(node);
                if(score>bestScore){bestScore=score;best=node;}
                if(node.equals(target)){best=node;break;}
            }
            if(d>=(target==null?16:64))continue;
            for(Cell next:terrain.neighbors(node)){
                double step=edgeCost.applyAsDouble(node,next);
                if(!Double.isFinite(step)||step<=0)continue;
                double total=entry.cost()+step;
                if(total>=costs.getOrDefault(next,Double.POSITIVE_INFINITY)-1e-9)continue;
                costs.put(next,total);parent.put(next,node);queue.add(new Entry(next,total,priority(next,target,total),d+1,order++));
            }
        }
        if(best.equals(start)&&parent.size()>1)best=parent.keySet().stream().filter(c->!c.equals(start))
                .min(Comparator.comparingInt(visits)).orElse(start);
        if(best.equals(start))return new Plan(List.of(),expanded);
        var path=new ArrayList<Cell>();for(Cell c=best;!c.equals(start);c=parent.get(c))path.add(c);
        Collections.reverse(path);return new Plan(List.copyOf(path),expanded);
    }
}
