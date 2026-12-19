package wasthatyou.darkness.events;
import org.junit.jupiter.api.Test;
import java.util.EnumSet;
import static org.junit.jupiter.api.Assertions.*;
import static wasthatyou.darkness.events.PresenceHabits.*;

class PresenceHabitsTest {
    @Test void routineIsStableAndGatedByExperience(){
        var seen=EnumSet.noneOf(Habit.class);
        for(long t=0;t<24000;t+=600){
            Habit early=at(t,12,2,true);
            assertNotEquals(Habit.WATCH,early);assertNotEquals(Habit.IMITATE,early);
            Habit later=at(t,12,7,true);
            assertEquals(later,at(t+24000,12,8,true));
            assertNotEquals(Habit.IMITATE,at(t,12,7,false));seen.add(later);
        }
        assertEquals(EnumSet.allOf(Habit.class),seen);
        assertFalse(withinRoutine(8));assertTrue(withinRoutine(30));assertFalse(withinRoutine(60));
    }
}
