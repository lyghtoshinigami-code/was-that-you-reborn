package wasthatyou.darkness.events;

import java.util.function.ToDoubleFunction;
import static wasthatyou.darkness.events.PresencePlayerBrain.Goal;
import static wasthatyou.darkness.events.PresenceDynamicPriority.Trigger;
import static wasthatyou.darkness.events.PresenceKnowledge.*;
import static wasthatyou.darkness.events.PresenceStrategy.Objective;

/** The only long-term selector in free solo training. World objects never leave the body. */
final class PresenceCognition {
    record Perception(int tick,String dimension,PresenceStrategy.Stock stock,PresenceIronPlan.Plan plan,
                      boolean permitted,int hunger,boolean hungry,boolean hurt,boolean dark,
                      boolean crop,boolean foodMob,boolean mob,boolean drop,boolean ironDrop,
                      boolean tree,boolean cave,boolean ore,boolean build,boolean project,boolean houseBoards,
                      boolean store,boolean canSmelt,boolean placeFurnace,boolean upgrade,boolean table,
                      boolean knownTable,Goal need,boolean foodPrep,boolean progressing) {}
    record Choice(Goal goal,PresenceKnowledge step,PresenceIronPlan.Task task) {}
    final PresencePlayerBrain brain=new PresencePlayerBrain();
    final PresenceDynamicPriority dps=new PresenceDynamicPriority();
    private int started, before;
    private int lastShelter=-1000;
    private PresenceKnowledge step=OTHER;
    private PresenceIronPlan.Plan plan;
    PresenceKnowledge step(){return step;}
    PresenceIronPlan.Plan plan(){return plan;}
    private boolean available(Goal goal,int tick){return goal==brain.goal()||brain.available(goal,tick);}

    Choice choose(Perception v,PresenceExperience history,ToDoubleFunction<Goal> temperament){
        var s=v.stock;
        var next=v.plan.next();
        int now=v.tick;
        dps.begin(now);
        // Free exploration and curiosity cannot compete with an unfinished dependency.
        dps.offer(Goal.REST,v.hurt?36:4,"bounded_wait");
        if(next==OTHER&&v.mob&&!v.hungry)dps.offer(Goal.OBSERVE_MOB,14,"curiosity");
        if(v.permitted){
            if(v.drop)dps.offer(Goal.COLLECT,v.ironDrop?127:38,v.ironDrop?"iron_drop":"drop");
            if(v.hungry&&v.crop)dps.offer(Goal.FOOD,68+(17-v.hunger)*5,"crop");
            if(v.hungry&&v.hunger<=6&&!v.crop&&!v.foodMob&&!v.foodPrep&&next!=BREAD)
                dps.offer(Goal.EXPLORE,132,"seek_food_before_expedition");
            if(v.foodMob&&!v.foodPrep&&v.hungry)dps.offer(Goal.HUNT,90+(17-v.hunger)*5,"food");
            if(v.store)dps.offer(Goal.STORE,36,"surplus");
            boolean shelterWindow=s.pick()>=2&&!v.ore&&!v.ironDrop&&!v.hurt&&!v.dark&&(!v.hungry||!v.crop&&!v.foodMob&&!v.foodPrep)&&now-lastShelter>=600;
            if(v.build&&(next==SHELTER||next==OTHER&&s.pick()>=3))dps.offer(Goal.BUILD,shelterWindow?113:39,"house");
            if(v.houseBoards&&next==OTHER)dps.offer(Goal.CRAFT,shelterWindow&&s.logs()>=6?92:35,"house_boards");
            if(v.canSmelt&&(next==OTHER||next==REFINE||next==TEND||next==CHARCOAL||v.foodPrep))dps.offer(Goal.SMELT,72,"furnace");
            if(v.placeFurnace&&(next==OTHER||next==SET_KILN||v.foodPrep))dps.offer(Goal.FURNACE,65,"place_furnace");
            if(v.need!=Goal.NONE && (v.foodPrep||next==OTHER)){
                if(v.need==Goal.WOOD&&(!v.tree||!available(Goal.WOOD,now)))
                    dps.offer(Goal.EXPLORE,v.foodPrep?110+(17-v.hunger)*4:64,"seek_fuel_wood");
                else dps.offer(v.need,v.foodPrep?83+(17-v.hunger)*4:64,v.foodPrep?"prepare_food":"maintenance");
            }
            if(next==OTHER){
                if(s.pick()>0 && s.stone()<12)dps.offer(Goal.MINE,42,"stone_reserve");
                else if(s.torches()>=4)dps.offer(Goal.MINE,28,"resources");
                if(v.table&&!v.knownTable)dps.offer(Goal.STATION,36,"table");
                if(v.upgrade&&v.knownTable)dps.offer(Goal.CRAFT,55,"upgrade");
                if(v.tree&&(v.project&&s.logs()<8&&s.planks()<20 || s.logs()<2&&s.planks()<4))
                    dps.offer(Goal.WOOD,v.project?41:28,"finite_reserve");
            }else{
                boolean possible=available(next.goal,now)&&(next!=LOG||v.tree);
                if(possible){
                    dps.offer(next.goal,105,"dependency_"+next);
                    if(next==ORE||next==DIAMOND){
                        if(v.ore)dps.stimulate(Trigger.ORE,Goal.MINE,32,100);
                        if(v.cave)dps.stimulate(Trigger.CAVE,Goal.MINE,14,200);
                    }
                }else {
                    // Keep the missing dependency in the plan while exploring its prerequisite.
                    if(next==SET_KILN||next==SET_TABLE||next==SHELTER)
                        dps.offer(Goal.EXPLORE,94,"find_worksite_"+next);
                    else if(next==LOG||next==ORE||next==COAL||next==DIAMOND||next==SEEDS||next==SOW||next==SCOUT||next==STONE)
                        dps.offer(Goal.EXPLORE,88,"seek_"+next);
                    else {
                        if(s.pick()>0&&s.stone()<8)dps.offer(Goal.MINE,55,"prepare_stone_reserve");
                        if(v.tree&&s.logs()<2&&s.planks()<4)dps.offer(Goal.WOOD,58,"prepare_wood_reserve");
                        if(v.canSmelt&&next.goal!=Goal.SMELT)dps.offer(Goal.SMELT,65,"finish_existing_furnace_job");
                    }
                }
            }
        }
        if(next!=ORE&&next!=DIAMOND||!v.ore)dps.clear(Trigger.ORE);
        if(next!=ORE&&next!=DIAMOND||!v.cave)dps.clear(Trigger.CAVE);
        if(v.hungry && v.hunger<10)
            dps.stimulate(Trigger.SHORTAGE,v.crop?Goal.FOOD:v.foodPrep?v.need:Goal.HUNT,32,80);
        else dps.clear(Trigger.SHORTAGE);
        if(v.hurt)dps.stimulate(Trigger.THREAT,Goal.REST,20,100);
        var pending=history.pending(v.dimension);
        for(var goal:Goal.values()){
            var skill=goal==next.goal?next:ordinary(goal);
            int risk=goal==Goal.MINE||goal==Goal.HUNT?(v.hurt?16:0)+(v.dark?8:0):0;
            boolean continuing=goal==brain.goal() && v.progressing || pending!=null&&pending.goal()==goal
                &&pending.objective()==v.plan.objective()&&pending.step()==skill;
            dps.assess(goal,available(goal,now),skill.ticks,risk,history.feedback(v.dimension,skill),continuing);
        }
        var selected=dps.rank(brain.goal(),temperament);
        if(selected==Goal.NONE)selected=Goal.REST;
        if(v.permitted&&available(next.goal,now)&&PresenceWorksitePolicy.localWorkWins(next.name(),selected.name(),v.hurt,v.hungry))selected=next.goal;
        boolean planned=next!=OTHER&&next.goal==selected&&v.permitted;
        return new Choice(selected,planned?next:ordinary(selected),planned?v.plan.task():PresenceIronPlan.Task.NONE);
    }

    void begin(int tick,String dimension,PresenceIronPlan.Plan planned,Goal goal,
               PresenceKnowledge skill,int stock,PresenceExperience history) {
        started=tick;before=stock;step=skill;plan=planned;
        if(goal==Goal.BUILD)lastShelter=tick;
        brain.start(goal,tick);dps.started(goal,tick);
        history.intend(new PresenceExperience.Intent(dimension,plan.objective(),goal,step));
    }
    void finish(int tick,int stock,boolean ok,String reason,PresenceExperience history) {
        int delta=stock-before;
        var result=ok?PresenceExperience.Result.CONFIRMED:
            delta>0?PresenceExperience.Result.PARTIAL:
            reason.contains("watchdog")||reason.contains("stall")?PresenceExperience.Result.STALLED:
            reason.contains("timeout")?PresenceExperience.Result.EXPIRED:
            reason.contains("unavailable")?PresenceExperience.Result.REJECTED:PresenceExperience.Result.BLOCKED;
        history.finish(result,delta,tick-started);
        dps.finished(brain.goal(),tick,ok);
        // A stall is evidence about the failed task, not permission for aimless wandering.
        if(result==PresenceExperience.Result.STALLED)dps.clear(Trigger.STALL);
        step=OTHER;
    }
}
