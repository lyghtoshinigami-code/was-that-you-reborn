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
    @Test void occlusionAndNewSoundPreserveCommittedGaitButNotVisualLock(){
        var m=new PursuerTargetMemory<String>();var id=UUID.randomUUID();
        m.observe(id,"visible position",0,Sense.SIGHT);
        assertFalse(m.continuingPursuit(0));
        m.commitVisualPursuit(0);
        assertTrue(m.continuingPursuit(2));
        assertFalse(m.tracking(2));
        assertTrue(m.observe(id,"new heard position",10,Sense.SOUND));
        assertTrue(m.continuingPursuit(10));
        assertFalse(m.tracking(10));
        assertEquals("new heard position",m.current(10).position());
        m.endPursuit();
        assertFalse(m.continuingPursuit(10));
        assertNotNull(m.current(10));
        m.observe(id,"visible again",11,Sense.SIGHT);
        m.commitVisualPursuit(11);
        assertTrue(m.continuingPursuit(11));
    }
    @Test void soundAloneCannotStartCommittedPursuit(){
        var m=new PursuerTargetMemory<String>();var id=UUID.randomUUID();
        m.observe(id,"noise",0,Sense.SOUND);
        m.commitVisualPursuit(0);
        assertFalse(m.continuingPursuit(0));
    }
    @Test void expiryOrClearEndsCommitmentEvenWhenSameSourceReturns(){
        var m=new PursuerTargetMemory<String>();var id=UUID.randomUUID();
        m.observe(id,"seen",0,Sense.SIGHT);m.commitVisualPursuit(0);
        assertTrue(m.continuingPursuit(399));
        assertFalse(m.continuingPursuit(400));
        m.observe(id,"sound after expiry",400,Sense.SOUND);
        assertFalse(m.continuingPursuit(400));
        m.observe(id,"seen again",401,Sense.SIGHT);m.commitVisualPursuit(401);
        m.clear();
        m.observe(id,"sound after clear",402,Sense.SOUND);
        assertFalse(m.continuingPursuit(402));
    }
    @Test void unrelatedSoundCannotInheritOrAlterTheCommittedPursuit(){
        var m=new PursuerTargetMemory<String>();var a=UUID.randomUUID();var b=UUID.randomUUID();
        m.observe(a,"seen",0,Sense.SIGHT);m.commitVisualPursuit(0);
        assertFalse(m.observe(b,"unrelated",10,Sense.SOUND));
        assertEquals("seen",m.current(10).position());
        assertTrue(m.continuingPursuit(10));
        m.clear();
        m.observe(b,"new source",11,Sense.SOUND);
        assertFalse(m.continuingPursuit(11));
    }
}
