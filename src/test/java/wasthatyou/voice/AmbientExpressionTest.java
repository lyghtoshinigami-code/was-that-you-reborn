package wasthatyou.voice;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AmbientExpressionTest {
    @Test void policyCanStaySilentAndRespondToEnvironment() {
        assertNull(AmbientExpression.choose(false,false,0));
        assertEquals(NativeGrammar.Intent.EXPLORE,AmbientExpression.choose(true,true,1));
        assertEquals(NativeGrammar.Intent.REFLECT,AmbientExpression.choose(false,false,2));
    }
}
