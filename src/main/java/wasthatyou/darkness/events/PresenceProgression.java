package wasthatyou.darkness.events;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import static wasthatyou.darkness.events.PresenceKnowledge.*;
import static wasthatyou.darkness.events.PresenceIronPlan.Task;
import static wasthatyou.darkness.events.PresenceStrategy.Objective;

/** Resolve one missing dependency at a time. Every success causes a new inventory read. */
final class PresenceProgression {
    record Plan(Objective objective, List<PresenceKnowledge> steps) {
        Plan { steps=List.copyOf(steps); }
        PresenceKnowledge next() { return steps.isEmpty()?OTHER:steps.getFirst(); }
        Task task() {
            return switch(next()) {
                case LOG -> Task.WOOD;
                case STONE -> Task.STONE;
                case ORE -> Task.IRON;
                case SCOUT -> Task.SEARCH;
                case SET_TABLE -> Task.STATION;
                case SET_KILN -> Task.FURNACE;
                case REFINE, TEND, CHARCOAL -> Task.SMELT;
                case OTHER -> Task.NONE;
                default -> Task.CRAFT;
            };
        }
    }

    static Plan resolve(PresenceStrategy.Stock s, PresenceIronPlan.Supply supply) {
        var objective=PresenceStrategy.objective(s);
        if(objective==Objective.MAINTAIN) return new Plan(objective,List.of());
        var goal=s.pick()==0 ? (s.stone()>=3?STONE_PICK:WOOD_PICK) : s.pick()==1?STONE_PICK :
            s.pick()<3?IRON_PICK:s.sword()<3?IRON_SWORD:s.axe()<3?IRON_AXE:ARMOR;
        var chain=new ArrayList<PresenceKnowledge>();
        chain.add(goal);
        if(s.pick()>=2) {
            Task dependency=PresenceIronPlan.choose(supply);
            if(supply.furnaceOutput() || supply.furnaceInput()) {
                chain.add(TEND);
                if(!supply.furnaceOutput()&&!supply.furnaceReady()&&supply.coal()+s.logs()+s.planks()==0)
                    chain.add(LOG);
            } else if(s.iron()<supply.nextCost()) {
                chain.add(REFINE);
                if(s.rawIron()==0) {
                    chain.add(ORE);
                    if(s.torches()<4) chain.add(TORCH);
                    else if(dependency==Task.SEARCH) chain.add(SCOUT);
                }
            }
        }
        // Resolve the blocking input first. Future steps are conditional, never an execution queue.
        while(true) {
            var skill=chain.getLast();
            var missing=requires(skill,s,supply);
            if(missing==null) break;
            if(chain.contains(missing)) throw new IllegalStateException("Cyclic recipe dependency");
            chain.add(missing);
        }
        Collections.reverse(chain);
        return new Plan(objective,chain);
    }
    private static PresenceKnowledge requires(PresenceKnowledge skill, PresenceStrategy.Stock s,
                                              PresenceIronPlan.Supply u) {
        if(skill==STONE_PICK && s.stone()<3) return STONE;
        if(skill==KILN && s.stone()<8) return STONE;
        if(skill==TORCH && u.coal()==0) return CHARCOAL;
        if(skill==CHARCOAL || skill==REFINE) {
            int fuel=u.coal()+s.planks()+s.logs();
            if(skill==CHARCOAL && (s.logs()==0 || !u.furnaceReady()&&fuel<2)) return LOG;
            if(!u.furnaceReady() && fuel==0) return LOG;
            if(!u.furnaceKnown()) return u.furnaceCarried()?SET_KILN:KILN;
        }
        if(skill.bench()&&!u.tableKnown()) return u.tableCarried()?SET_TABLE:TABLE;
        int sticks=switch(skill) {
            case TORCH, IRON_SWORD -> 1;
            case WOOD_PICK, STONE_PICK, IRON_PICK, IRON_AXE -> 2;
            default -> 0;
        };
        if(s.sticks()<sticks) return STICKS;
        int planks=switch(skill) {
            case TABLE -> 4;
            case WOOD_PICK -> 3;
            case STICKS -> 2;
            default -> 0;
        };
        if(s.planks()<planks) return s.logs()>0?BOARDS:LOG;
        return null;
    }
}
