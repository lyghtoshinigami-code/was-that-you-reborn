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
        assertTrue(PursuerHuntRules.swipe(4,2,3.8,1));
        assertFalse(PursuerHuntRules.swipe(4,2.001,3.801,1));
        for(double h:new double[]{0,1,2,6})assertEquals(-1,contact(h,1.8));
        assertEquals("standing_high_grab",PursuerAnimationCatalog.name(HIGH));
        assertFalse(withinClaw(2,1,1.8));assertFalse(withinClaw(1,3,1.8));
        assertTrue(GrabAnchors.ready());
        double peak=0;
        for(int t=0;t<=PursuerAnimationCatalog.ticks(HIGH);t++)
            peak=Math.max(peak,GrabAnchors.at(HIGH,t,0).y);
        assertEquals(-1,contact(Math.nextUp(peak),1.8));
        assertFalse(withinClaw(1,-.001,1.8));
        for(double height:new double[]{1.5,1.8}){
            for(int i=201;i<=600;i++){
                double feet=i/100.0;
                int tick=contact(feet,height);
                assertEquals(feet<=peak,tick>=0);
                if(tick>=0)assertTrue(withinClaw(1,GrabAnchors.at(HIGH,tick,0).y-feet,height));
            }
        }
        for(double h:new double[]{2.001,2.5,3,3.5,4,4.5,5,5.5,peak}){
            int tick=contact(h,1.8);
            assertTrue(tick>0);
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
