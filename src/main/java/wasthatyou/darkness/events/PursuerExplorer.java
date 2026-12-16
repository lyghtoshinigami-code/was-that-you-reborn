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
        return plan(start,terrain,visits,budget,headingX,headingZ,null);
    }
    public static Plan approach(Cell start,Terrain terrain,Map<Cell,Integer> visits,int budget,Cell target){
        return plan(start,terrain,visits,budget,0,0,target);
    }
    private static Plan plan(Cell start,Terrain terrain,Map<Cell,Integer> visits,int budget,double headingX,double headingZ,Cell target){
        var queue=new ArrayDeque<Cell>(); var parent=new HashMap<Cell,Cell>(); var depth=new HashMap<Cell,Integer>();
        queue.add(start);parent.put(start,start);depth.put(start,0);
        Cell best=start; double bestScore=Double.NEGATIVE_INFINITY;int expanded=0;
        while(!queue.isEmpty()&&expanded<budget){
            Cell node=queue.remove();expanded++;int d=depth.get(node);
            if(d>=2 || target!=null&&d>=1){
                double range=start.distance(node);double forward=((node.x-start.x)*headingX+(node.z-start.z)*headingZ)/Math.max(1,range);
                double score=Math.min(d,12)*0.30+Math.min(range,10)*0.15+0.8*forward-2.8*visits.getOrDefault(node,0)-Math.max(0,d-12)*0.40;
                if(target!=null)score=-node.distance(target)*3-0.12*d-0.45*visits.getOrDefault(node,0);
                if(score>bestScore){bestScore=score;best=node;}
                if(target!=null&&node.equals(target))break;
            }
            if(d>=16)continue;
            for(Cell next:terrain.neighbors(node))if(!parent.containsKey(next)){
                parent.put(next,node);depth.put(next,d+1);queue.add(next);
            }
        }
        if(best.equals(start)&&parent.size()>1)best=parent.keySet().stream().filter(c->!c.equals(start)).min(Comparator.comparingInt(c->visits.getOrDefault(c,0))).orElse(start);
        if(best.equals(start))return new Plan(List.of(),expanded);
        var path=new ArrayList<Cell>();for(Cell c=best;!c.equals(start);c=parent.get(c))path.add(c);
        Collections.reverse(path);return new Plan(List.copyOf(path),expanded);
    }
}
