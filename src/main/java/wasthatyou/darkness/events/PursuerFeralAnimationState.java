package wasthatyou.darkness.events;

/** Server-clock animation decisions. A render-frame interruption cannot eat a transition. */
final class PursuerFeralAnimationState {
    private static final int START=PursuerAnimationCatalog.id("sprint_start"), STOP=PursuerAnimationCatalog.id("sudden_stop"),
        TURN=PursuerAnimationCatalog.id("predatory_turn"), STUMBLE=PursuerAnimationCatalog.id("stumble"),
        CURIOSITY=PursuerAnimationCatalog.id("idle_curiosity"), TALL=PursuerAnimationCatalog.id("idle_stand_tall");
    private static final String[] IDLES={"idle_restless","idle_teeth_chatter","idle_broken_neck","idle_feral_rest",
        "idle_unnatural_stillness","idle_body_adjustment","idle_curiosity","idle_uneasy","idle_stand_tall"};
    private int lastTick=-1000,lastGait,lastFast=-1000,active,until,idleClip,idleUntil,idleIndex,stoppedSince=-1;
    private float fastYaw;
    private boolean lastGround;
    private double peak;
    private void clearIdle(){idleClip=0;idleUntil=0;stoppedSince=-1;}
    private void start(int clip,int now){active=clip;until=now+PursuerAnimationCatalog.ticks(clip);}
    int update(int now,int gait,boolean ground,double y,float speed,float yaw,boolean priority,
               boolean transitions,boolean stalking,boolean investigating,boolean headroom,int seed){
        if(now-lastTick>2||now<lastTick){
            lastGait=gait;lastGround=ground;peak=y;lastFast=-1000;active=0;clearIdle();
        }
        if(priority){
            active=0;clearIdle();lastFast=-1000;lastGround=ground;lastGait=gait;peak=y;lastTick=now;return 0;
        }
        if(ground&&speed>=PursuerMotionPolicy.TURN_ENTRY_SPEED){lastFast=now;fastYaw=yaw;}
        if(!transitions||!ground||now>=until||active==START&&gait!=2
                ||active==STOP&&gait>0||active==TURN&&speed>PursuerMotionPolicy.TURN_PLANT_SPEED
                ||active!=START&&gait==2)active=0;
        if(transitions&&ground&&!stalking&&active==0){
            if(gait==2&&lastGait!=2)start(START,now);
            else if(gait<2&&!lastGround&&peak-y>=1.25)start(STUMBLE,now);
            else if(lastGait==2&&gait==0)start(STOP,now);
            else if(gait<2&&PursuerMotionPolicy.predatoryTurn(speed,now-lastFast,yaw-fastYaw)){
                start(TURN,now);lastFast=-1000;
            }
        }
        lastTick=now;lastGait=gait;lastGround=ground;
        peak=ground?y:Math.max(peak,y);
        if(active!=0){clearIdle();return active;}
        if(gait!=0||!ground){clearIdle();return 0;}
        if(investigating){clearIdle();return CURIOSITY;}
        if(stoppedSince<0)stoppedSince=now;
        if(now-stoppedSince<24)return 0;
        if(idleClip==0||now>=idleUntil||idleClip==TALL&&!headroom){
            int n=Math.floorMod(seed+idleIndex++,IDLES.length);
            idleClip=PursuerAnimationCatalog.id(IDLES[n]);
            if(idleClip==TALL&&!headroom)idleClip=PursuerAnimationCatalog.id("idle_restless");
            idleUntil=now+PursuerAnimationCatalog.ticks(idleClip);
        }
        return idleClip;
    }
}
