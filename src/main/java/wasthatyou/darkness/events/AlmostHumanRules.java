package wasthatyou.darkness.events;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.function.IntUnaryOperator;

/** Pure, bounded geometry and selection for low-tech human evidence. */
final class AlmostHumanRules {
    private AlmostHumanRules(){}
    enum Kind {
        LOGGER(2,false), REPLANTED_TREE(2,false), FRESH_STUMP(3,false), ORE_WORK(3,true),
        CROPS(3,false), BUILDER(2,false), BRIDGE(3,false), STAIRS(3,true),
        SHELTER(3,false), TUNNEL(4,true), PILLAR(2,false), WARM_FURNACE(3,false),
        DROPPED_ITEMS(2,false), UNFINISHED(3,false), EXPLORER(2,true);
        final int day; final boolean underground;
        Kind(int day,boolean underground){this.day=day;this.underground=underground;}
    }
    enum Material { WALL, ROOF, FLOOR, STAIRS }
    record Cell(int x,int y,int z,Material material){}
    static final int MAX_EDITS=48, MAX_RECENT_SITES=24, MAX_TOUCHED_CHUNKS=65536;
    static final int SITE_SPACING=24;
    static List<Kind> options(long day,boolean underground,String last,IntUnaryOperator rng){
        return options(day,underground,last,k->1,rng);
    }
    static List<Kind> options(long day,boolean underground,String last,java.util.function.ToIntFunction<Kind> weight,IntUnaryOperator rng){
        var pool=new ArrayList<Kind>();
        for(Kind k:Kind.values())if(day>=k.day&&k.underground==underground&&!k.name().equals(last))pool.add(k);
        // A dropped item, abandoned workbench and isolated torch are ordinary in either context.
        for(Kind k:List.of(Kind.DROPPED_ITEMS,Kind.BUILDER,Kind.EXPLORER))
            if(day>=k.day&&!k.name().equals(last)&&!pool.contains(k))pool.add(k);
        var result=new ArrayList<Kind>();
        while(!pool.isEmpty()&&result.size()<3)result.add(pool.remove(DreadRefinementRules.weightedIndex(pool,weight,rng)));
        return List.copyOf(result);
    }
    /** A cheap 4x3 enclosure with an honest doorway, roof supported by walls. */
    static List<Cell> shelter(){
        var result=new ArrayList<Cell>();
        for(int y=0;y<2;y++)for(int x=0;x<4;x++)for(int z=0;z<3;z++){
            if(x==0||x==3||z==0||z==2){
                if(z==0&&x==1)continue;
                result.add(new Cell(x,y,z,Material.WALL));
            }
        }
        for(int x=0;x<4;x++)for(int z=0;z<3;z++)result.add(new Cell(x,2,z,Material.ROOF));
        return List.copyOf(result);
    }
    /** Irregular, unmistakably unfinished foundation: neither symbol nor finished structure. */
    static List<Cell> unfinished(int length){
        if(length<3||length>5)throw new IllegalArgumentException("length");
        var result=new ArrayList<Cell>();
        for(int i=0;i<length;i++)result.add(new Cell(i,0,0,Material.WALL));
        for(int i=1;i<3;i++)result.add(new Cell(0,0,i,Material.WALL));
        result.add(new Cell(0,1,0,Material.WALL));result.add(new Cell(1,1,0,Material.WALL));
        return List.copyOf(result);
    }
    static List<Cell> pillar(int height){
        if(height<3||height>5)throw new IllegalArgumentException("height");
        var result=new ArrayList<Cell>();
        for(int y=0;y<height;y++)result.add(new Cell(0,y,0,Material.WALL));
        return List.copyOf(result);
    }
    static List<Cell> bridge(int gap){
        if(gap<2||gap>5)throw new IllegalArgumentException("gap");
        var result=new ArrayList<Cell>();
        for(int i=1;i<=gap;i++)result.add(new Cell(i,0,0,Material.FLOOR));
        return List.copyOf(result);
    }
    static List<Cell> stairs(int rise){
        if(rise<2||rise>4)throw new IllegalArgumentException("rise");
        var result=new ArrayList<Cell>();
        for(int i=0;i<rise;i++)result.add(new Cell(i,i,0,Material.STAIRS));
        return List.copyOf(result);
    }
    static boolean valid(List<Cell> cells){
        if(cells.isEmpty()||cells.size()>MAX_EDITS)return false;
        var unique=new HashSet<String>();
        for(Cell c:cells)if(!unique.add(c.x()+":"+c.y()+":"+c.z()))return false;
        return true;
    }
    static long chunkKey(int blockX,int blockZ){
        return (blockX>>4)&0xffffffffL | ((long)(blockZ>>4)<<32);
    }
}
