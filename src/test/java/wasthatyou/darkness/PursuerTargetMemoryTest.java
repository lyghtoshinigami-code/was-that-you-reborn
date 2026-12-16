package wasthatyou.darkness;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import wasthatyou.darkness.events.PursuerTargetMemory;
import wasthatyou.darkness.events.PursuerTargetMemory.Sense;
class PursuerTargetMemoryTest {
    @Test void keepsEvidenceAndRejectsUnrelatedNoise(){
        var m=new PursuerTargetMemory<String>();
        var a=UUID.randomUUID();var b=UUID.randomUUID();
        assertTrue(m.observe(a,"last seen",0,Sense.SIGHT));
        assertFalse(m.observe(b,"other noise",100,Sense.SOUND));
        assertEquals("last seen",m.current(399).position());
        assertFalse(m.active(400));
        assertTrue(m.observe(b,"new sound",400,Sense.SOUND));
    }
    @Test void freshEvidenceRefreshesExpiryWithoutInventingPosition(){
        var m=new PursuerTargetMemory<String>();var a=UUID.randomUUID();
        assertTrue(m.observe(a,"A",0,Sense.SIGHT));
        assertFalse(m.observe(a,"noise",1,Sense.SOUND));
        assertTrue(m.observe(a,"B",300,Sense.SOUND));
        assertEquals("B",m.current(699).position());
        assertNull(m.current(700));
        m.clear();assertFalse(m.active(300));
    }
    @Test void olderVisualEvidenceDoesNotBypassReacquisition(){
        var m=new PursuerTargetMemory<String>();
        var id=UUID.randomUUID();
        m.observe(id,"at door",100,Sense.SIGHT);
        assertTrue(m.tracking(101));
        assertFalse(m.tracking(102));
        assertEquals("at door",m.current(110).position());
        m.observe(id,"in hall",111,Sense.SOUND);
        assertFalse(m.tracking(111));
    }
}
