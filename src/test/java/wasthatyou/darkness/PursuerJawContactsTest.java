package wasthatyou.darkness;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import wasthatyou.darkness.events.PursuerJawContacts;
import wasthatyou.darkness.events.PursuerJawContacts.Key;
class PursuerJawContactsTest {
    @Test void oneImpactPerClosureNotPerFrame(){
        var contacts=PursuerJawContacts.contacts(List.of(new Key(0,0),new Key(1,5),new Key(2,0),new Key(3,0),new Key(4,0),new Key(5,4),new Key(6,0)));
        assertEquals(2,contacts.size());
        assertEquals(1,PursuerJawContacts.crossed(contacts,1,2,6,false));
        assertEquals(0,PursuerJawContacts.crossed(contacts,2,4,6,false));
        assertEquals(1,PursuerJawContacts.crossed(contacts,4,6,6,false));
    }
    @Test void skippedRenderFramesRetainEachClosure(){
        var contacts=List.of(1.0,2.0,3.0);
        assertEquals(3,PursuerJawContacts.crossed(contacts,0,4,8,false));
        assertEquals(0,PursuerJawContacts.crossed(contacts,4,4,8,false));
        assertEquals(1,PursuerJawContacts.crossed(contacts,7,1.5,8,true));
    }
    @Test void loopEndingOpenMayCloseAtZeroExactlyOnce(){
        var track=List.of(new Key(0,0),new Key(2,0),new Key(5,4),new Key(8,3));
        assertTrue(PursuerJawContacts.contacts(track).isEmpty());
        var hits=PursuerJawContacts.contacts(track,true);
        assertEquals(List.of(0.0),hits);
        assertEquals(1,PursuerJawContacts.crossed(hits,7.9,0,8,true));
        assertEquals(0,PursuerJawContacts.crossed(hits,0,1,8,false));
    }
    @Test void smallBreathingDoesNotClatter(){
        assertTrue(PursuerJawContacts.contacts(List.of(new Key(0,0),new Key(1,1.4),new Key(2,0))).isEmpty());
    }
}
