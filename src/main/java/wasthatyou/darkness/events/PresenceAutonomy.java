package wasthatyou.darkness.events;

import java.util.List;
import static wasthatyou.darkness.events.PresenceKnowledge.*;
import static wasthatyou.darkness.events.PresenceStrategy.Objective;

/** Projects are intentions, not a second movement controller. A project contributes
 * exactly one next executable dependency to the existing cognition/DPS. */
final class PresenceAutonomy {
    enum Project { EQUIPMENT, SHELTER, FARM, DIAMOND, FOOD, SURVEY }
    record View(int age, boolean permitted,boolean safe,boolean hungry,boolean urgent,
        boolean visibleIron,boolean visibleDiamond,boolean home,boolean houseSite,boolean build,
        boolean houseBoards,boolean tree,boolean grass,boolean plot,boolean hoe,int seeds,int wheat,
        int food,int diamond,boolean table,boolean knownTable,boolean furnace,boolean knownFurnace,
        int coal,PresenceStrategy.Stock stock){}
    record Proposal(Project project,PresenceKnowledge step){}
    private int supportAt,diamondAt,foodAt,surveyAt;
    private Project active=Project.EQUIPMENT,offered=Project.EQUIPMENT;
    private PresenceIronPlan.Plan offeredPlan;
    String status(){return active.name()+" proposed="+offered;}
    boolean shelterSurvey(){return active==Project.SHELTER;}
    boolean farmSurvey(){return active==Project.FARM;}
    PresenceIronPlan.Plan baseline(PresenceIronPlan.Plan plan){offered=Project.EQUIPMENT;offeredPlan=plan;return plan;}
    private static PresenceKnowledge table(View v,PresenceKnowledge step){
        if(v.knownTable)return step;
        if(v.table)return SET_TABLE;
        if(v.stock.planks()>=4)return TABLE;
        return v.stock.logs()>0?BOARDS:LOG;
    }
    private static PresenceKnowledge sticks(View v,int n,PresenceKnowledge step){
        if(v.stock.sticks()>=n)return table(v,step);
        if(v.stock.planks()>=2)return STICKS;
        return v.stock.logs()>0?BOARDS:LOG;
    }
    static Proposal decide(View v,boolean support,boolean diamond,boolean food){return decide(v,support,support,diamond,food);}
    static Proposal decide(View v,boolean shelter,boolean farm,boolean diamond,boolean food){
        var stock=v.stock;
        if(!v.permitted||!v.safe||stock.pick()<2)return null;
        if(v.wheat>=3&&v.food<4&&food)return new Proposal(Project.FOOD,table(v,BREAD));
        if(v.urgent||v.visibleIron)return null;
        // Use an actual observed diamond with a usable tool before routine work.
        if(stock.pick()>=3&&v.visibleDiamond&&diamond)return new Proposal(Project.DIAMOND,DIAMOND);
        if(!v.hungry){
            if(shelter&&!v.home){
                if(v.build)return new Proposal(Project.SHELTER,SHELTER);
                if(v.houseBoards&&stock.logs()>=2)return new Proposal(Project.SHELTER,BOARDS);
                if(v.tree&&stock.logs()<8&&stock.planks()<24)return new Proposal(Project.SHELTER,LOG);
                if(!v.houseSite&&stock.logs()>2&&stock.planks()<16)return new Proposal(Project.SHELTER,BOARDS);
                if(!v.houseSite&&stock.logs()+stock.planks()>=16)return new Proposal(Project.SHELTER,SCOUT);
                // Seek supplies rather than silently abandoning an unfinished house.
                if(!v.tree&&stock.logs()<8&&stock.planks()<16)return new Proposal(Project.SHELTER,LOG);
            }
            if(farm&&(v.home||stock.pick()>=3)){
                if(v.wheat>=3&&v.food<8)return new Proposal(Project.FARM,table(v,BREAD));
                if(v.seeds==0&&v.grass&&v.food<8)return new Proposal(Project.FARM,SEEDS);
                if(v.seeds>0&&v.plot&&v.food<8){
                    if(v.hoe)return new Proposal(Project.FARM,SOW);
                    if(stock.stone()>=2)return new Proposal(Project.FARM,sticks(v,2,STONE_HOE));
                    return new Proposal(Project.FARM,STONE);
                }
                if(v.food<4&&(v.seeds==0&&!v.grass||v.seeds>0&&!v.plot))return new Proposal(Project.FARM,SCOUT);
            }
        }
        if(diamond&&stock.pick()>=3&&PresenceStrategy.objective(stock)==Objective.MAINTAIN){
            if(stock.pick()<4&&v.diamond>=3)return new Proposal(Project.DIAMOND,sticks(v,2,DIAMOND_PICK));
            if(stock.pick()>=4&&stock.sword()<4&&v.diamond>=2)return new Proposal(Project.DIAMOND,sticks(v,1,DIAMOND_SWORD));
            if(stock.pick()>=4&&stock.axe()<4&&v.diamond>=3)return new Proposal(Project.DIAMOND,sticks(v,2,DIAMOND_AXE));
            if(stock.pick()<4||stock.sword()<4||stock.axe()<4){
                if(stock.torches()>=8)return new Proposal(Project.DIAMOND,DIAMOND);
                if(v.coal>0){
                    if(stock.sticks()>0)return new Proposal(Project.DIAMOND,TORCH);
                    if(stock.planks()>=2)return new Proposal(Project.DIAMOND,STICKS);
                    return new Proposal(Project.DIAMOND,stock.logs()>0?BOARDS:LOG);
                }
                if(stock.logs()==0||stock.logs()+stock.planks()<2)return new Proposal(Project.DIAMOND,LOG);
                if(v.knownFurnace)return new Proposal(Project.DIAMOND,CHARCOAL);
                if(v.furnace)return new Proposal(Project.DIAMOND,SET_KILN);
                if(stock.stone()<8)return new Proposal(Project.DIAMOND,STONE);
                return new Proposal(Project.DIAMOND,table(v,KILN));
            }
        }
        return null;
    }
    PresenceIronPlan.Plan propose(View v,PresenceIronPlan.Plan baseline){
        var next=decide(v,v.age>=supportAt,v.age>=diamondAt,v.age>=foodAt);
        if(next==null&&v.age>=surveyAt&&v.permitted&&v.safe&&!v.hungry&&!v.visibleIron&&PresenceStrategy.objective(v.stock)==Objective.MAINTAIN&&v.stock.pick()>=4&&v.stock.sword()>=4&&v.stock.axe()>=4)
            next=new Proposal(Project.SURVEY,SCOUT);
        return offer(next,baseline);
    }
    PresenceIronPlan.Plan propose(View v,PresenceIronPlan.Plan baseline,PresenceExperience history,String dimension,long now,boolean equipmentBlocked,boolean farmFull){
        // Complete the critical tool chain before repeatedly switching to side projects.
        // A blocked equipment task may yield to shelter/farm work, but not erase that milestone.
        boolean focus=baseline.next()!=OTHER&&v.stock.pick()<3&&!equipmentBlocked;
        var next=decide(v,!focus&&history.projectReady(dimension,Project.SHELTER,now),!focus&&!farmFull&&history.projectReady(dimension,Project.FARM,now),
            history.projectReady(dimension,Project.DIAMOND,now),history.projectReady(dimension,Project.FOOD,now));
        if(next==null&&history.projectReady(dimension,Project.SURVEY,now)&&v.permitted&&v.safe&&!v.hungry&&!v.visibleIron&&PresenceStrategy.objective(v.stock)==Objective.MAINTAIN&&v.stock.pick()>=4&&v.stock.sword()>=4&&v.stock.axe()>=4)
            next=new Proposal(Project.SURVEY,SCOUT);
        return offer(next,baseline);
    }
    private PresenceIronPlan.Plan offer(Proposal next,PresenceIronPlan.Plan baseline){
        offered=next==null?Project.EQUIPMENT:next.project;
        offeredPlan=next==null?baseline:new PresenceIronPlan.Plan(baseline.objective(),List.of(next.step));
        return offeredPlan;
    }
    void start(PresenceIronPlan.Plan plan,PresenceKnowledge chosen){
        active=plan==offeredPlan&&(plan.next()==chosen||chosen==SCOUT&&plan.next()!=OTHER)?offered:Project.EQUIPMENT;
    }
    void finish(int age,boolean success,PresenceExperience history,String dimension,long now){
        history.projectFinished(dimension,active,now,success);finish(age,success);
    }
    void finish(int age,boolean success){
        switch(active){
            case SHELTER,FARM -> supportAt=age+(success?300:600);
            case DIAMOND -> diamondAt=age+(success?60:400);
            case FOOD -> foodAt=age+(success?60:200);
            case SURVEY -> surveyAt=age+(success?600:400);
            default -> {}
        }
        active=Project.EQUIPMENT;
    }
}
