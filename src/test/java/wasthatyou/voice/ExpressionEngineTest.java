package wasthatyou.voice;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ExpressionEngineTest {
    @Test void acceptsShortFictionalLine() {
        var line = ExpressionEngine.parse("{\"phrase\":\"Ainda não entendi isso.\"}","");
        assertEquals("Ainda não entendi isso.",line.phrase());
        assertEquals(FreeExpression.Intent.MONOLOGUE,line.intent());
    }
    @Test void rejectsRepeatAndUnexpectedFields() {
        assertThrows(IllegalArgumentException.class,()->ExpressionEngine.parse("{\"phrase\":\"Que estranho!\"}","Que estranho."));
        assertThrows(IllegalArgumentException.class,()->ExpressionEngine.parse("{\"phrase\":\"Oi\",\"action\":\"move\"}",""));
        assertThrows(IllegalArgumentException.class,()->ExpressionEngine.parse("{\"phrase\":\"Qual seu telefone?\"}",""));
    }
}
