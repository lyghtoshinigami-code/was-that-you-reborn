package wasthatyou.voice;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static wasthatyou.voice.RecognitionMetrics.Outcome.*;

class RefinementDiagnosticsTest {
    @Test void latencyWindowExcludesRejectedResultsAndEvictsOldOnes() {
        var m=new RecognitionMetrics();
        m.record(ACCEPTED,100);
        m.record(ACCEPTED,200);
        m.record(EMPTY,3000);
        m.record(FAILED,45000);
        var s=m.snapshot();
        assertEquals(4,s.total()); assertEquals(2,s.accepted());
        assertEquals(1,s.empty()); assertEquals(1,s.failed());
        assertEquals(100,s.p50()); assertEquals(200,s.p95());
        for(int i=0;i<128;i++)m.record(FILTERED,1000);
        s=m.snapshot();
        assertEquals(128,s.filtered());assertEquals(0,s.accepted());assertEquals(-1,s.p95());
        m.clear();assertEquals(0,m.snapshot().total());
    }
    @Test void onlyValidTextAdvancesObservationClock() {
        var lex=new LanguageLexicon();
        for(String invalid : new String[]{"...", "senha", "palavra".repeat(4),
                "palavra ".repeat(21)}) {
            assertFalse(LanguageLexicon.validObservation(invalid));
            lex.observe(invalid,LanguageLexicon.Context.IDLE);
        }
        assertEquals(0,lex.observationClock());
        lex.observe("Achei uma caverna",LanguageLexicon.Context.IDLE);
        assertEquals(1,lex.observationClock());
        assertTrue(lex.entries().stream().anyMatch(e->e.expression().equals("caverna")));
    }
    @Test void batchAdmissionKeepsCurrentObservationAtCapacity() {
        var lex=new LanguageLexicon();
        for(int i=0;i<LanguageLexicon.LIMIT;i++) {
            String key="palavra"+(char)('a'+i/676)+(char)('a'+i/26%26)+(char)('a'+i%26);
            lex.restore(new LanguageLexicon.Entry(key,1,java.util.Map.of(),java.util.Map.of()));
        }
        assertEquals(LanguageLexicon.LIMIT,lex.size());
        lex.observe("achei madeira perto da vila",LanguageLexicon.Context.IDLE);
        assertEquals(LanguageLexicon.LIMIT,lex.size());
        for(String w:new String[]{"achei","madeira","perto","vila"})
            assertTrue(lex.entries().stream().anyMatch(e->e.expression().equals(w)),w);
    }
}
