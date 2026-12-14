package wasthatyou.darkness.events;

import java.util.ArrayList;
import java.util.List;
import static wasthatyou.darkness.events.PresenceAdvisor.Route;
import static wasthatyou.darkness.events.PresenceAdvisor.Route.*;
import static wasthatyou.darkness.events.PresencePlayerBrain.Goal;

/** Return while the trail and a last light are still usable. */
final class PresenceExpedition {
    static String stop(int acquired,int target,boolean hasTrail,boolean iron,int torches,int hunger,float health) {
        if(acquired>=target)return "mine_resource_target_met";
        if(!hasTrail)return null;
        if(iron&&torches<2)return "reserve_exit_light";
        if(health<.45f||hunger<=6)return "unsafe_expedition";
        return null;
    }

    static List<Route> entrances(boolean cave,boolean trail,boolean productive,boolean stair) {
        var routes=new ArrayList<Route>();
        if(trail&&productive)routes.add(TRAIL);
        if(cave)routes.add(CAVE);
        if(trail&&!productive)routes.add(TRAIL);
        if(stair)routes.add(STAIR);
        return List.copyOf(routes);
    }

    // A survey can be abandoned after three distinct legs without yield. A partial load
    // also allows an earlier voluntary return. Safety and full-load returns are mandatory.
    static boolean reviewFrontier(int legs,boolean partial,int torches,int trailSize){
        return (partial||legs>=3)&&legs<16&&torches>=2&&trailSize>0&&trailSize<42;
    }

    private final PresenceAdvisor advisor=new PresenceAdvisor();
    private int passes,nextPass;
    boolean surveyDue(int tick){return tick>=nextPass;}
    boolean surveyed(int tick){
        nextPass=tick+5;
        return ++passes>=6;
    }
    void reset(){passes=nextPass=0;advisor.invalidate();}
    void changedOptions(){advisor.invalidate();}
    void refused(Route route){advisor.refused(route);}
    String status(){return advisor.status();}

    List<Route> consider(String dimension,long anchor,PresenceCognition cognition,PresenceStrategy.Stock stock,
                         int coal,int health,int hunger,boolean sky,boolean dark,int sites,int productive,
                         String mood,PresenceExperience memory,List<Route> routes,int age){
        var plan=cognition.plan();
        if(plan==null||plan.next()!=PresenceKnowledge.ORE||routes.size()<2)return routes;
        var recent=memory.recent(dimension,4).stream()
            .map(e->new PresenceAdvisor.Outcome(e.plan().step(),e.result(),e.delta())).toList();
        var view=new PresenceAdvisor.Context(plan,stock,coal,health,hunger,
            (int)cognition.dps.score(Goal.MINE),(int)cognition.dps.score(Goal.EXPLORE),sky,dark,sites,productive,
            mood,recent,routes);
        return advisor.order(new PresenceAdvisor.Key(dimension,anchor,view),age);
    }
}
