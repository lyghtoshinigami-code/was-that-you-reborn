package wasthatyou.darkness.events;

import java.util.*;
import wasthatyou.darkness.events.PursuerExplorer.Cell;

/** Historical locomotion evidence. Never authorizes movement without current terrain checks. */
public final class PursuerSpatialMemory {
    public static final int VISIT_LIMIT=4096, EDGE_LIMIT=8192;
    public record Edge(Cell from,Cell to){}
    public record Visit(Cell cell,int count,long last){}
    public record Transition(Edge edge,int successes,int failures,long last,long blockedUntil){}
    private final LinkedHashMap<Cell,Visit> visits=new LinkedHashMap<>();
    private final LinkedHashMap<Edge,Transition> edges=new LinkedHashMap<>();
    public static boolean adjacent(Cell a,Cell b){
        long dy=(long)b.y()-a.y();
        return Math.abs((long)a.x()-b.x())+Math.abs((long)a.z()-b.z())==1
                &&dy<=1&&dy>=-PursuerRoutePolicy.ORDINARY_DROP_BLOCKS;
    }
    public static boolean continuous(double horizontalSquared,double dy){
        return horizontalSquared>=0&&horizontalSquared<=.75*.75&&Math.abs(dy)<=1.05;
    }
    private static int decay(int value,long age,long interval){
        return Math.max(0,value-(int)Math.min(value,Math.max(0,age)/interval));
    }
    public void restore(Visit v){
        visits.remove(v.cell());visits.put(v.cell(),v);
        while(visits.size()>VISIT_LIMIT)visits.remove(visits.keySet().iterator().next());
    }
    public void restore(Transition t){
        if(!adjacent(t.edge().from(),t.edge().to()))return;
        edges.remove(t.edge());edges.put(t.edge(),t);
        while(edges.size()>EDGE_LIMIT)edges.remove(edges.keySet().iterator().next());
    }
    public int visitWeight(Cell c,long now){
        Visit v=visits.get(c);
        return v==null?0:decay(v.count(),now-v.last(),6000);
    }
    public void visit(Cell c,long now){
        restore(new Visit(c,Math.min(12,visitWeight(c,now)+1),now));
    }
    public boolean success(Cell a,Cell b,long now){
        if(!adjacent(a,b))return false;
        Edge edge=new Edge(a,b);Transition old=edges.get(edge);
        restore(new Transition(edge,Math.min(12,(old==null?0:decay(old.successes(),now-old.last(),12000))+1),
                old==null?0:Math.max(0,decay(old.failures(),now-old.last(),1200)-2),now,0));
        return true;
    }
    public boolean failure(Cell a,Cell b,long now){
        if(!adjacent(a,b))return false;
        Edge edge=new Edge(a,b);Transition old=edges.get(edge);
        int failures=Math.min(8,(old==null?0:decay(old.failures(),now-old.last(),1200))+1);
        restore(new Transition(edge,old==null?0:decay(old.successes(),now-old.last(),12000),failures,now,now+Math.min(400,60*failures)));
        return true;
    }
    public boolean blocked(Cell a,Cell b,long now){
        Transition t=edges.get(new Edge(a,b));
        return t!=null&&now>=t.last()&&now<t.blockedUntil()&&now-t.last()<400;
    }
    public boolean canRecheck(Cell a,Cell b,long now){
        Transition t=edges.get(new Edge(a,b));
        return t==null||now-t.last()>=12;
    }
    public double cost(Cell a,Cell b,long now){
        Transition t=edges.get(new Edge(a,b));
        if(t==null)return 1.0;
        int good=decay(t.successes(),now-t.last(),12000),bad=decay(t.failures(),now-t.last(),1200);
        return Math.max(0.7,1.0+0.9*bad-0.05*good);
    }
    public List<Visit> visits(){return List.copyOf(visits.values());}
    public List<Transition> transitions(){return List.copyOf(edges.values());}
    public int visitCount(){return visits.size();}
    public int edgeCount(){return edges.size();}
}
