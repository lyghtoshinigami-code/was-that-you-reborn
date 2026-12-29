package wasthatyou.darkness.events;

import java.util.EnumSet;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static wasthatyou.darkness.events.AlmostHumanRules.*;

class AlmostHumanRulesTest {
    @Test void blueprintsAreBoundedAndUnique(){
        assertTrue(valid(shelter()));
        assertEquals(30,shelter().size());
        for(int n=3;n<=5;n++){
            assertTrue(valid(unfinished(n)));assertTrue(valid(pillar(n)));
            assertEquals(n,pillar(n).size());
        }
        for(int n=2;n<=5;n++){
            assertTrue(valid(bridge(n)));assertEquals(n,bridge(n).size());
            if(n<=4){assertTrue(valid(stairs(n)));assertEquals(n,stairs(n).size());}
        }
        assertFalse(valid(List.of(new Cell(1,0,0,Material.WALL),new Cell(1,0,0,Material.ROOF))));
    }
    @Test void shelterHasDoorwayAndInterior(){
        for(int y=0;y<2;y++){
            final int h=y;
            assertTrue(shelter().stream().noneMatch(c->c.x()==1&&c.z()==0&&c.y()==h));
            assertTrue(shelter().stream().noneMatch(c->c.x()==1&&c.z()==1&&c.y()==h));
        }
        assertEquals(12,shelter().stream().filter(c->c.material()==Material.ROOF).count());
    }
    @Test void selectionIsContextualAndDoesNotRepeatLastTrace(){
        Random random=new Random(71);
        var all=EnumSet.noneOf(Kind.class);
        for(boolean cave:new boolean[]{false,true})for(int i=0;i<5000;i++){
            var choices=options(8,cave,Kind.BUILDER.name(),random::nextInt);
            assertTrue(choices.size()<=3);
            assertEquals(choices.size(),choices.stream().distinct().count());
            assertFalse(choices.contains(Kind.BUILDER));
            for(Kind k:choices){
                assertTrue(k.underground==cave||k==Kind.DROPPED_ITEMS||k==Kind.EXPLORER);
                all.add(k);
            }
        }
        all.add(Kind.BUILDER);
        assertEquals(EnumSet.allOf(Kind.class),all);
        assertTrue(options(1,false,"",random::nextInt).isEmpty());
        assertTrue(options(2,true,"",random::nextInt).stream().allMatch(k->k.day<=2));
    }
    @Test void chunkProtectionSupportsNegativeCoordinates(){
        assertEquals(chunkKey(-16,-16),chunkKey(-1,-1));
        assertEquals(chunkKey(0,0),chunkKey(15,15));
        assertNotEquals(chunkKey(-1,0),chunkKey(0,-1));
        assertNotEquals(chunkKey(15,0),chunkKey(16,0));
    }
}
