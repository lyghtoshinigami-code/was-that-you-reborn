package wasthatyou.darkness.events;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PresencePlacementOrderTest {
    enum Face { DOWN,UP,NORTH,SOUTH,WEST,EAST }
    @Test void supportFaceFirstAndOtherDirectionsRemainOrdered(){
        Face[] original={Face.DOWN,Face.NORTH,Face.EAST,Face.UP,Face.SOUTH,Face.WEST};
        assertArrayEquals(new Face[]{Face.UP,Face.DOWN,Face.NORTH,Face.EAST,Face.SOUTH,Face.WEST},
            PresencePlacementOrder.prefer(original,Face.UP));
        assertEquals(Face.DOWN,original[0]);
    }
    @Test void firstFaceAndMissingFaceAreSafe(){
        Face[] original={Face.DOWN,Face.UP};
        assertArrayEquals(original,PresencePlacementOrder.prefer(original,Face.DOWN));
        assertArrayEquals(original,PresencePlacementOrder.prefer(original,Face.NORTH));
    }
}
