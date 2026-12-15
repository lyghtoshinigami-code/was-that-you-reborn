package wasthatyou.darkness.events;
import org.junit.jupiter.api.Test;
import net.minecraft.world.item.Items;
import static org.junit.jupiter.api.Assertions.*;

class PresenceHybridRequestTest {
    @Test void nativeNonResourceGoalsRemainNative(){
        for(var step:new PresenceKnowledge[]{PresenceKnowledge.SCOUT,PresenceKnowledge.WATCH,PresenceKnowledge.SHELTER,PresenceKnowledge.SOW,PresenceKnowledge.STORE,PresenceKnowledge.TEND})
            assertNull(PresenceHybridRequest.forStep(step,5,10));
    }
    @Test void miningDelegatesAfterNativeFailure(){
        assertNull(PresenceHybridRequest.forStep(PresenceKnowledge.ORE,0,3));
        assertEquals(3,PresenceHybridRequest.forStep(PresenceKnowledge.ORE,1,3).additional());
        assertEquals(8,PresenceHybridRequest.forStep(PresenceKnowledge.DIAMOND,3,20).additional());
    }
    @Test void nativeToolSelectionIsRespected(){
        var r=PresenceHybridRequest.forStep(PresenceKnowledge.IRON_SWORD,0,0);
        assertSame(Items.IRON_SWORD,r.item());assertEquals(1,r.additional());
    }
}
