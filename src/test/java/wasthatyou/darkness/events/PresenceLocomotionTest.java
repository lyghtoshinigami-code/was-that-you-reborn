package wasthatyou.darkness.events;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class PresenceLocomotionTest {
    @Test void normalPlayersOftenSprintButWalkAtWork(){
        assertEquals(PresenceLocomotion.Gait.RUN,PresenceLocomotion.player(true,false,false,false,true,true,false,false));
        assertEquals(PresenceLocomotion.Gait.RUN,PresenceLocomotion.player(true,false,false,false,true,false,true,false));
        assertEquals(PresenceLocomotion.Gait.WALK,PresenceLocomotion.player(true,false,false,false,true,false,false,false));
        assertEquals(PresenceLocomotion.Gait.WALK,PresenceLocomotion.player(true,true,true,false,true,true,true,false));
        assertEquals(PresenceLocomotion.Gait.CROUCH,PresenceLocomotion.player(true,true,false,true,true,true,true,false));
        assertEquals(PresenceLocomotion.Gait.IDLE,PresenceLocomotion.player(false,true,false,false,true,true,true,false));
    }
    @Test void sprintUsesSameBaseAttributeAsWalking(){
        assertEquals(.10,PresenceLocomotion.playerBaseSpeed(PresenceLocomotion.Gait.WALK),.000001);
        assertEquals(.10,PresenceLocomotion.playerBaseSpeed(PresenceLocomotion.Gait.RUN),.000001);
        assertEquals(.03,PresenceLocomotion.playerBaseSpeed(PresenceLocomotion.Gait.CROUCH),.000001);
    }
}
