package wasthatyou.darkness.events;

import java.util.LinkedHashMap;

/** Timing and progress policy for Minecraft entity navigation, independent of world access. */
public final class PursuerRoutePolicy {
    public static final int STALL_TICKS=30, REPLAN_TICKS=15, RETRY_TICKS=16,
            ROAM_RETRY_TICKS=12, RECOVERY_TICKS=40, FAILED_NODE_TICKS=600;
    public static final int V10_ROAM_RETRY_TICKS=4,V10_HUNT_RETRY_TICKS=6;
    public static final double COMMITTED_ROUTE_SHIFT_SQUARED=16;
    /** A valid committed route owns movement until meaningful target displacement or a stall. */
    public static boolean keepCommittedRoute(boolean active,boolean valid,int stalled,double targetShiftSquared){
        return active&&valid&&stalled<STALL_TICKS&&targetShiftSquared<=COMMITTED_ROUTE_SHIFT_SQUARED;
    }
    public enum RouteFault { NONE, TERRAIN, CONSTRAINT }
    /** Light, unloaded terrain and intentional interruptions are not evidence of a physical obstacle. */
    public static boolean learnObstacle(RouteFault fault,boolean ordinaryMotion){
        return ordinaryMotion&&fault==RouteFault.TERRAIN;
    }
    public static final int CAVE_FLOOR_BELOW=8,CAVE_FLOOR_ABOVE=6,CAVE_PATH_PROBES=6;
    /** Search the nearest floor first, not exclusively the current horizontal plane. */
    public static int[] floorOffsets(int below,int above){
        int[] values=new int[1+below+above];int at=1;
        for(int d=1;d<=Math.max(below,above);d++){
            if(d<=below)values[at++]=-d;
            if(d<=above)values[at++]=d;
        }
        return values;
    }
    public static double caveGoalScore(double distance,double vertical,double heading,double revisit){
        return Math.min(distance,12)*0.22+heading*2.0-Math.abs(vertical)*0.18-revisit;
    }
    public static final int LOCAL_RECOVERY_RETRY=20,LOCAL_RECOVERY_TICKS=80;
    public static double localRecoveryScore(double progress,double forward,double radius){
        return progress*2+forward-radius*0.08;
    }
    public static int sensoryStandStageTicks(int stage,boolean newClue){
        return stage==1?31:stage==2?(newClue?4:24):25;
    }
    public static final int SEARCH_LISTEN_TICKS=4, SEARCH_MAX_POINTS=6, SEARCH_LIMIT_TICKS=100;
    public static final int EDGE_RETRY_TICKS=30, EDGE_ESCAPE_TICKS=120, MAX_DESCENT_PROBE=10;
    public static final int ORDINARY_DROP_BLOCKS=3, ORDINARY_DROP_TIMEOUT=100;
    public static boolean ordinaryDrop(double height){return height>0&&height<=ORDINARY_DROP_BLOCKS;}
    private PursuerRoutePolicy(){}
    /** Prefer solid destinations away from an unsupported edge, with short paths as tie breaker. */
    public static double edgeEscapeScore(double awayAlignment,double distance){return 4*awayAlignment-0.15*distance;}
    /** Distinct acoustic discovery, not a time/distance-of-patrol gate. */
    public static boolean newStandSound(boolean previous,boolean sameSource,double originShiftSquared){
        return !previous||!sameSource||originShiftSquared>9;
    }
    /** Small updates refresh evidence without restarting an established sweep. */
    public static boolean newSearchOrigin(double shiftSquared){return shiftSquared>9;}
    /** Adjacent search points, not opposite sides of the sound on successive legs. */
    public static double sweepAngle(double heading,int index){return heading+(index+1)*Math.PI/3;}

    public static boolean keepRoute(int remaining,double destinationShiftSquared){
        return remaining>0||destinationShiftSquared<=2.25;
    }

    /** Reuse a safe, slightly stale route while a replacement is unavailable. */
    public static boolean keepAfterFailedReplan(double destinationShiftSquared){return destinationShiftSquared<=16;}

    /** Approach a nearby visible target at a walk; hysteresis avoids gait oscillation. */
    public static boolean pursuitRun(boolean alreadyRunning,double distance){
        return distance>=(alreadyRunning?4.0:5.5);
    }

    /** Measure meaningful progress toward a path node, not tiny per-tick movements. */
    public static final class Progress {
        private int lastTick=-1,lastProgress;
        private long node;
        private double best;
        public void reset(){lastTick=-1;}
        public int sample(int tick,long nodeKey,double distance,boolean advanced){
            if(lastTick<0||tick-lastTick>2||tick<=lastTick){
                lastProgress=tick;node=nodeKey;best=distance;
            }else if(advanced){
                lastProgress=tick;node=nodeKey;best=distance;
            }else if(node!=nodeKey){
                // Replacing a route alone does not count as physical progress.
                node=nodeKey;best=distance;
            }else if(distance<=best-0.15){
                best=distance;lastProgress=tick;
            }
            lastTick=tick;
            return tick-lastProgress;
        }
    }

    /** Bounded, expiring cache; no persistent blacklisting of the Minecraft world. */
    public static final class FailedNodes {
        private final LinkedHashMap<Long,Integer> nodes=new LinkedHashMap<>();
        private void prune(int tick){nodes.entrySet().removeIf(e->e.getValue()<=tick);}
        public void record(long key,int tick){
            prune(tick);nodes.remove(key);nodes.put(key,tick+FAILED_NODE_TICKS);
            if(nodes.size()>16)nodes.remove(nodes.keySet().iterator().next());
        }
        public boolean contains(long key,int tick){prune(tick);return nodes.containsKey(key);}
        public int size(int tick){prune(tick);return nodes.size();}
    }
}
