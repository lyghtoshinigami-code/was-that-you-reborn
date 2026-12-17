package wasthatyou.darkness.events;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static wasthatyou.darkness.events.PostGrab.*;
class PostGrabTest {
    @Test void timeline(){
        int[] durations={62,44,65,55};
        for(int i=FACE;i<=RELEASE;i++){
            int n=durations[i-FACE];
            for(int tick=0;tick<n;tick++)assertEquals(i,next(i,tick));
            assertEquals(i==RELEASE?0:RELEASE,next(i,n));
        }
        assertEquals(32,OPEN);assertEquals(15,PEAK);
    }
    @Test void selection(){
        for(int last=FACE;last<=RELEASE;last++)for(int roll=0;roll<12;roll++)
            for(int mask=0;mask<4;mask++){
                int choice=pick(last,(mask&1)!=0,(mask&2)!=0,roll);
                assertTrue(isScene(choice));assertFalse(choice==last);
            }
        assertEquals(ROAR,pick(0,true,false,0));
        assertEquals(BLACKOUT,pick(0,false,true,0));
        assertEquals(RELEASE,pick(0,false,false,7));
    }
    @Test void towerOnly(){
        assertFalse(towerHeight(0));assertFalse(towerHeight(1));assertFalse(towerHeight(6));
        assertEquals("standing_high_grab",PursuerAnimationCatalog.name(HIGH));
        assertFalse(withinClaw(2,1,1.8));assertFalse(withinClaw(1,3,1.8));
        assertTrue(GrabAnchors.ready());
        for(int h=2;h<=5;h++){
            assertTrue(towerHeight(h));
            int tick=contact(h);
            var hand=GrabAnchors.at(HIGH,tick,0);
            double radius=Math.hypot(hand.x,hand.z);
            for(int i=15;i<=29;i++){
                double d=i/10.0;
                double angle=Math.toRadians(sideAngle(d,radius));
                double gap=Math.hypot(radius*Math.sin(angle),radius*Math.cos(angle)-d);
                assertTrue(withinClaw(gap,hand.y-h,1.8));
                double yaw=angle-Math.atan2(-hand.x,-hand.z);
                for(int clip:new int[]{HIGH,FACE,ROAR,BLACKOUT,RELEASE}){
                    int last=clip==RELEASE?OPEN:PursuerAnimationCatalog.ticks(clip);
                    for(int age=clip==HIGH?tick+3:0;age<=last;age++){
                        var v=GrabAnchors.at(clip,age,0);
                        if(v.y-1.026>=h)continue;
                        double x=-v.x*Math.cos(yaw)-v.z*Math.sin(yaw);
                        double z=-v.z*Math.cos(yaw)+v.x*Math.sin(yaw);
                        assertTrue(Math.hypot(x,z-d)>1.13);
                    }
                }
            }
        }
    }
}
