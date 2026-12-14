package wasthatyou.darkness.events;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class PresenceMovementInputTest {
    @Test void cardinalAndDiagonalInputs(){
        assertEquals("W",PresenceMovementInput.keys(PresenceMovementInput.project(0,1,0)));
        assertEquals("S",PresenceMovementInput.keys(PresenceMovementInput.project(0,-1,0)));
        assertEquals("A",PresenceMovementInput.keys(PresenceMovementInput.project(1,0,0)));
        assertEquals("D",PresenceMovementInput.keys(PresenceMovementInput.project(-1,0,0)));
        assertEquals("WA",PresenceMovementInput.keys(PresenceMovementInput.project(1,1,0)));
        assertEquals("WD",PresenceMovementInput.keys(PresenceMovementInput.project(-1,1,0)));
        assertEquals("W",PresenceMovementInput.keys(PresenceMovementInput.project(-1,0,90)));
        assertEquals("",PresenceMovementInput.keys(PresenceMovementInput.project(0,0,180)));
    }
    @Test void diagonalIsNormalized(){
        var a=PresenceMovementInput.project(1,1,0);
        assertEquals(1,a.strafe()*a.strafe()+a.forward()*a.forward(),.00001);
    }
}
