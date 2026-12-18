package wasthatyou.darkness.events;

import java.util.*;

/** Bounded, level, posture-aware navigation for the game's two-block grid. */
final class PursuerLowRoute {
    private PursuerLowRoute(){}
    record Cell(int x,int z){}
    record Seed(Cell cell,double cost){}
    record Step(Cell cell,boolean low){}
    record Result(List<Step> steps,double cost,double remaining,boolean complete){}
    interface Terrain {
        boolean standing(Cell at);
        boolean leg(Cell from,Cell to,boolean low);
    }
    private record State(Cell cell,boolean low,boolean usedLow){}
    private record Visit(State state,double cost,double priority){}
    private static final int[][] DIR={{1,0},{-1,0},{0,1},{0,-1}};
    static final double ENTER_COST=1.5,EXIT_COST=.8,LOW_STEP_COST=1.18;
    static final int BUDGET=520,RADIUS=26;
    private static double remaining(Cell p,double x,double z){return Math.hypot(p.x-x,p.z-z);}
    private static boolean complete(Cell p,double x,double z){return remaining(p,x,z)<=.85;}
    static Result find(List<Seed> seeds,double goalX,double goalZ,boolean alreadyLow,Terrain terrain){
        if(seeds.isEmpty())return null;
        var queue=new PriorityQueue<Visit>(Comparator.comparingDouble(Visit::priority).thenComparingDouble(Visit::cost));
        var costs=new HashMap<State,Double>();
        var prev=new HashMap<State,State>();
        Cell centre=seeds.getFirst().cell;
        for(Seed seed:seeds){
            State state=new State(seed.cell,alreadyLow,alreadyLow);
            offer(state,seed.cost,null,goalX,goalZ,costs,prev,queue);
        }
        State best=null;double bestRemaining=Double.POSITIVE_INFINITY;
        int expanded=0;
        while(!queue.isEmpty()&&expanded<BUDGET){
            Visit v=queue.remove();State s=v.state;
            if(v.cost>costs.getOrDefault(s,Double.POSITIVE_INFINITY)+1e-8)continue;
            expanded++;
            double left=remaining(s.cell,goalX,goalZ);
            // If there is room to restore the standing stance at the goal, use it.
            // A real low goal is equally valid: remain crouched instead of rejecting it.
            if(!alreadyLow&&!s.usedLow&&complete(s.cell,goalX,goalZ))return null;
            if(s.usedLow&&(!s.low||!terrain.standing(s.cell))){
                if(complete(s.cell,goalX,goalZ))return build(s,costs,prev,left,true);
                if(left<bestRemaining-1e-6||(Math.abs(left-bestRemaining)<1e-6&&best!=null&&v.cost<costs.get(best))){
                    best=s;bestRemaining=left;
                }
            }
            if(s.low&&terrain.standing(s.cell)){
                offer(new State(s.cell,false,true),v.cost+EXIT_COST,s,goalX,goalZ,costs,prev,queue);
            }
            for(int[] dir:DIR){
                Cell n=new Cell(s.cell.x+dir[0],s.cell.z+dir[1]);
                if(Math.abs(n.x-centre.x)>RADIUS||Math.abs(n.z-centre.z)>RADIUS)continue;
                if(!s.low&&terrain.leg(s.cell,n,false)){
                    offer(new State(n,false,s.usedLow),v.cost+1,s,goalX,goalZ,costs,prev,queue);
                }else if(terrain.leg(s.cell,n,true)){
                    offer(new State(n,true,true),v.cost+LOW_STEP_COST+(s.low?0:ENTER_COST),s,goalX,goalZ,costs,prev,queue);
                }
            }
        }
        double initial=seeds.stream().mapToDouble(seed->remaining(seed.cell,goalX,goalZ)+seed.cost).min().orElse(Double.POSITIVE_INFINITY);
        return best!=null&&bestRemaining+1.5<initial?build(best,costs,prev,bestRemaining,false):null;
    }
    private static void offer(State n,double cost,State from,double gx,double gz,Map<State,Double> costs,
            Map<State,State> prev,PriorityQueue<Visit> queue){
        if(cost>=costs.getOrDefault(n,Double.POSITIVE_INFINITY)-1e-8)return;
        costs.put(n,cost);if(from!=null)prev.put(n,from);else prev.remove(n);
        // Euclidean remaining distance is a lower bound on traversed cells.
        queue.add(new Visit(n,cost,cost+Math.max(0,remaining(n.cell,gx,gz)-.85)));
    }
    private static Result build(State s,Map<State,Double> costs,Map<State,State> prev,double left,boolean complete){
        var steps=new ArrayList<Step>();
        for(State at=s;at!=null;at=prev.get(at))steps.add(new Step(at.cell,at.low));
        Collections.reverse(steps);
        return new Result(List.copyOf(steps),costs.get(s),left,complete);
    }
    /** Compare the complete alternatives by cost; partial routes cannot beat a complete route. */
    static boolean prefer(boolean lowComplete,double lowCost,double lowRemaining,
                          boolean normalComplete,double normalCost,double normalRemaining){
        if(!Double.isFinite(lowCost))return false;
        if(!Double.isFinite(normalCost))return true;
        if(lowComplete!=normalComplete)return lowComplete;
        if(!lowComplete&&Math.abs(lowRemaining-normalRemaining)>1.25)return lowRemaining<normalRemaining;
        return lowCost+lowRemaining+0.15<normalCost+normalRemaining;
    }
}
