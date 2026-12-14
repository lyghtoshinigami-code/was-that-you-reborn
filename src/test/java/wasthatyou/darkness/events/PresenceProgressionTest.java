package wasthatyou.darkness.events;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static wasthatyou.darkness.events.PresenceKnowledge.*;
import static wasthatyou.darkness.events.PresenceStrategy.Objective;

/**
 * Inventory-only simulation. Debit the ingredients in the shipped Minecraft data,
 * not copies of the planner's costs. Does not claim to run navigation or a world.
 */
class PresenceProgressionTest {
    private final Map<String,Integer> counts=new HashMap<>();
    private boolean table,kiln;
    private int n(String id){return counts.getOrDefault(id,0);}
    private void add(String id,int amount){
        assertTrue(counts.merge(id,amount,Integer::sum)>=0,()->"Missing "+id+" in "+counts);
    }
    private void consume(JsonElement ingredient){
        if(ingredient.isJsonArray()){
            for(var option:ingredient.getAsJsonArray()){
                var id=option.getAsJsonObject().get("item").getAsString().substring(10);
                if(n(id)>0){add(id,-1);return;}
            }
            fail("Missing alternatives "+ingredient);
        }
        var key=ingredient.getAsJsonObject();
        String id=key.has("item")?key.get("item").getAsString().substring(10):
            switch(key.get("tag").getAsString()){
                case "minecraft:planks" -> "oak_planks";
                case "minecraft:logs_that_burn","minecraft:oak_logs" -> "oak_log";
                case "minecraft:stone_tool_materials","minecraft:stone_crafting_materials" -> "cobblestone";
                default -> throw new AssertionError(key);
            };
        add(id,-1);
    }
    private void apply(String id) throws IOException {
        try(var stream=getClass().getResourceAsStream("/data/minecraft/recipe/"+id+".json")){
            assertNotNull(stream,id);
            var json=JsonParser.parseReader(new InputStreamReader(stream,StandardCharsets.UTF_8)).getAsJsonObject();
            switch(json.get("type").getAsString()){
                case "minecraft:crafting_shaped" -> {
                    var rows=json.getAsJsonArray("pattern");
                    var keys=json.getAsJsonObject("key");
                    assertTrue(rows.size()<3||table);
                    for(var row:rows){
                        assertTrue(row.getAsString().length()<3||table);
                        for(char ch:row.getAsString().toCharArray())if(ch!=' ')consume(keys.get(String.valueOf(ch)));
                    }
                }
                case "minecraft:crafting_shapeless" -> json.getAsJsonArray("ingredients").forEach(this::consume);
                case "minecraft:smelting" -> {
                    assertTrue(kiln);assertEquals(200,json.get("cookingtime").getAsInt());
                    consume(json.get("ingredient"));
                    add(n("oak_planks")>0?"oak_planks":"oak_log",-1);
                }
                default -> fail("Unsupported "+id);
            }
            var result=json.getAsJsonObject("result");
            add(result.get("id").getAsString().substring(10),result.has("count")?result.get("count").getAsInt():1);
        }
    }
    private static final List<String> ARMOR_IDS=List.of("iron_boots","iron_helmet","iron_leggings","iron_chestplate");
    private static final List<Integer> COST=List.of(4,5,7,8);
    private PresenceIronPlan.Plan plan(boolean search,boolean in,boolean out){
        int pick=n("iron_pickaxe")>0?3:n("stone_pickaxe")>0?2:n("wooden_pickaxe");
        int remaining=0,next=0;
        for(int i=3;i>=0;i--)if(n(ARMOR_IDS.get(i))==0){remaining+=COST.get(i);next=COST.get(i);}
        var stock=new PresenceStrategy.Stock(pick,n("iron_sword")*3,n("iron_axe")*3,remaining,
            n("iron_ingot"),n("raw_iron"),n("cobblestone"),n("oak_log"),n("oak_planks"),n("stick"),n("torch"));
        return PresenceIronPlan.resolve(stock,new PresenceIronPlan.Supply(stock.logs(),stock.planks(),stock.sticks(),
            stock.stone(),stock.torches(),n("charcoal"),stock.rawIron(),stock.iron(),nextIronCost(stock,next),
            PresenceStrategy.objective(stock)==Objective.IRON_TOOLS,table,n("crafting_table")>0,kiln,
            n("furnace")>0,out,in,in,search));
    }
    @Test void fromEmptyHandsToFullIronWithVanillaRecipeDebits() throws IOException{
        var trace=new ArrayList<PresenceKnowledge>();
        for(int i=0;i<300;i++){
            var plan=plan(false,false,false);
            if(plan.objective()==Objective.MAINTAIN)break;
            assertEquals(plan.steps().size(),plan.steps().stream().distinct().count());
            var next=plan.next();trace.add(next);
            switch(next){
                case LOG -> add("oak_log",1);
                case BOARDS -> apply("oak_planks");
                case STICKS -> apply("stick");
                case TABLE -> apply("crafting_table");
                case SET_TABLE -> {add("crafting_table",-1);table=true;}
                case WOOD_PICK -> apply("wooden_pickaxe");
                case STONE -> {assertTrue(n("wooden_pickaxe")+n("stone_pickaxe")>0);add("cobblestone",1);}
                case STONE_PICK -> apply("stone_pickaxe");
                case KILN -> apply("furnace");
                case SET_KILN -> {add("furnace",-1);kiln=true;}
                case CHARCOAL -> apply("charcoal");
                case TORCH -> {int old=n("torch");apply("torch");assertEquals(old+4,n("torch"));}
                case ORE -> {
                    assertTrue(n("stone_pickaxe")>0&&n("torch")>=4);
                    add("torch",-1);add("raw_iron",1);
                }
                case REFINE -> apply("iron_ingot_from_smelting_raw_iron");
                case IRON_PICK -> apply("iron_pickaxe");
                case IRON_SWORD -> apply("iron_sword");
                case IRON_AXE -> apply("iron_axe");
                case ARMOR -> apply(ARMOR_IDS.stream().filter(id->n(id)==0).findFirst().orElseThrow());
                default -> fail("Unexpected step "+next);
            }
        }
        assertEquals(Objective.MAINTAIN,plan(false,false,false).objective(),trace::toString);
        assertEquals(32,trace.stream().filter(step->step==ORE).count());
        assertEquals(4,trace.stream().filter(step->step==ARMOR).count());
        assertTrue(trace.indexOf(STONE_PICK)<trace.indexOf(ORE));
        assertEquals(1,n("iron_pickaxe"));assertEquals(0,n("iron_ingot"));assertEquals(0,n("oak_log"));
    }
    @Test void fuelAndStationMustBeRealBeforeCharcoal(){
        add("stone_pickaxe",1);add("oak_log",1);add("furnace",1);
        assertEquals(LOG,plan(false,false,false).next());
        add("oak_planks",1);assertEquals(SET_KILN,plan(false,false,false).next());
        kiln=true;assertEquals(CHARCOAL,plan(false,false,false).next());
        assertEquals(TEND,plan(false,true,false).next());
        assertEquals(TEND,plan(false,false,true).next());
    }
    @Test void prioritiesStopSeekingOreOnceItCanBeRefined(){
        add("stone_pickaxe",1);add("torch",4);add("oak_log",2);kiln=true;
        assertEquals(List.of(SCOUT,ORE,REFINE,IRON_PICK),plan(true,false,false).steps());
        assertEquals(ORE,plan(false,false,false).next());
        add("raw_iron",1);assertEquals(REFINE,plan(true,false,false).next());
    }
    @Test void brokenPickUsesStoneOnHandAndSingleStickSufficesForSword(){
        add("cobblestone",3);add("stick",2);table=true;
        assertEquals(STONE_PICK,plan(false,false,false).next());
        add("iron_pickaxe",1);add("iron_ingot",2);add("stick",-1);
        assertEquals(IRON_SWORD,plan(false,false,false).next());
    }
}
