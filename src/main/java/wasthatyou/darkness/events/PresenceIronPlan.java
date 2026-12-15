package wasthatyou.darkness.events;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import static wasthatyou.darkness.events.PresenceKnowledge.*;
import static wasthatyou.darkness.events.PresenceStrategy.Objective;

/** Resolve one missing dependency at a time. Every success causes a new inventory read. */
final class PresenceIronPlan {
    enum Task { NONE, WOOD, CRAFT, STATION, FURNACE, SMELT, STONE, IRON, SEARCH }
    record Supply(int logs,int planks,int sticks,int stone,int torches,int coal,
                  int rawIron,int iron,int nextCost,boolean toolCraft,
                  boolean tableKnown,boolean tableCarried,boolean furnaceKnown,
                  boolean furnaceCarried,boolean furnaceOutput,boolean furnaceInput,
                  boolean furnaceReady,boolean search) {}

    record Plan(Objective objective, List<PresenceKnowledge> steps) {
        Plan { steps=List.copyOf(steps); }
        PresenceKnowledge next() { return steps.isEmpty()?OTHER:steps.getFirst(); }
        Task task() {
            return switch(next()) {
                case LOG -> Task.WOOD;
                case STONE -> Task.STONE;
                case ORE -> Task.IRON;
                case DIAMOND, COAL, SEEDS, SOW, SHELTER, HARVEST -> Task.NONE;
                case SCOUT -> Task.SEARCH;
                case SET_TABLE -> Task.STATION;
                case SET_KILN -> Task.FURNACE;
                case REFINE, TEND, CHARCOAL -> Task.SMELT;
                case OTHER -> Task.NONE;
                default -> Task.CRAFT;
            };
        }
    }

    static Plan resolve(PresenceStrategy.Stock s, Supply supply) {return resolve(s,supply,false);}
    // Nearby exposed ore can be harvested without preparing a dark expedition.
    static Plan resolve(PresenceStrategy.Stock s, Supply supply,boolean exposedOre) {
        return resolve(s,supply,exposedOre,false);
    }
    static Plan resolve(PresenceStrategy.Stock s, Supply supply,boolean exposedOre,boolean visibleCoal) {
        var objective=PresenceStrategy.objective(s);
        if(objective==Objective.MAINTAIN)return new Plan(objective,List.of());
        var goal=s.pick()==0?(s.stone()>=3?STONE_PICK:WOOD_PICK):s.pick()==1?STONE_PICK:
            s.pick()<3?IRON_PICK:s.sword()<3?IRON_SWORD:s.axe()<3?IRON_AXE:ARMOR;
        return resolve(objective,goal,supply,exposedOre,visibleCoal);
    }

    // Compatibility view for callers that only know the next iron purchase.
    static Task choose(Supply supply){
        var goal=!supply.toolCraft()?ARMOR:supply.nextCost()==2?IRON_SWORD:IRON_PICK;
        return resolve(supply.toolCraft()?Objective.IRON_TOOLS:Objective.IRON_ARMOR,goal,supply,false,false).task();
    }

    private static Plan resolve(Objective objective,PresenceKnowledge goal,Supply supply,boolean exposedOre,boolean visibleCoal) {
        var chain=new ArrayList<PresenceKnowledge>();
        chain.add(goal);
        if(objective==Objective.IRON_TOOLS||objective==Objective.IRON_ARMOR) {
            if(supply.furnaceOutput() || supply.furnaceInput()) {
                chain.add(TEND);
                if(!supply.furnaceOutput()&&!supply.furnaceReady()&&supply.coal()+supply.logs()+supply.planks()==0)
                    chain.add(LOG);
            } else if(supply.iron()<supply.nextCost()) {
                chain.add(REFINE);
                if(supply.rawIron()==0) {
                    chain.add(ORE);
                    if(supply.torches()<8&&!exposedOre) chain.add(TORCH);
                    else if(supply.search()) chain.add(SCOUT);
                }
            }
        }
        // Resolve the blocking input first. Future steps are conditional, never an execution queue.
        while(true) {
            var skill=chain.getLast();
            var missing=requires(skill,supply,visibleCoal);
            if(missing==null) break;
            if(chain.contains(missing)) throw new IllegalStateException("Cyclic recipe dependency");
            chain.add(missing);
        }
        Collections.reverse(chain);
        return new Plan(objective,chain);
    }
    private static PresenceKnowledge requires(PresenceKnowledge skill, Supply supply,boolean visibleCoal) {
        if(skill==STONE_PICK && supply.stone()<3) return STONE;
        if(skill==KILN && supply.stone()<8) return STONE;
        if(skill==TORCH && supply.coal()==0) return visibleCoal?COAL:CHARCOAL;
        if(skill==CHARCOAL || skill==REFINE) {
            int fuel=supply.coal()+supply.planks()+supply.logs();
            if(skill==CHARCOAL && (supply.logs()==0 || !supply.furnaceReady()&&fuel<2)) return LOG;
            if(!supply.furnaceReady() && fuel==0) return visibleCoal?COAL:LOG;
            if(!supply.furnaceKnown()) return supply.furnaceCarried()?SET_KILN:KILN;
        }
        // Prepare recipe ingredients before erecting the station.
        int sticks=switch(skill) {
            case TORCH, IRON_SWORD -> 1;
            case WOOD_PICK, STONE_PICK, IRON_PICK, IRON_AXE -> 2;
            default -> 0;
        };
        if(supply.sticks()<sticks) return STICKS;
        int planks=switch(skill) {
            case TABLE -> 4;
            case WOOD_PICK -> 3;
            case STICKS -> 2;
            default -> 0;
        };
        if(supply.planks()<planks) return supply.logs()>0?BOARDS:LOG;
        if(skill.bench()&&!supply.tableKnown()){
            if(supply.tableCarried())return SET_TABLE;
            if(supply.planks()<4+planks)return supply.logs()>0?BOARDS:LOG;
            return TABLE;
        }
        return null;
    }
}
