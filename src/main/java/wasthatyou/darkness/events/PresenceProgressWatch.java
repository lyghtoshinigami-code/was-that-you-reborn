package wasthatyou.darkness.events;

/** Independent progress monitor. Reissuing a path is not evidence of progress. */
final class PresenceProgressWatch {
    private String intent="",target="";
    private int lastProgress,lastApproach,highWork,repairs;
    private double bestDistance,x,y,z;
    void reset(){intent="";target="";}
    int repairs(){return repairs;}
    boolean stalled(int tick,String action,String destination,double px,double py,double pz,double remaining,int work,int limit,boolean waiting){
        if(waiting||action.isEmpty()){reset();return false;}
        if(!action.equals(intent)){
            intent=action;target=destination;lastProgress=lastApproach=tick;
            x=px;y=py;z=pz;bestDistance=remaining;highWork=work;return false;
        }
        if((px-x)*(px-x)+(py-y)*(py-y)+(pz-z)*(pz-z)>=.36){x=px;y=py;z=pz;lastProgress=tick;}
        if(!target.equals(destination)){target=destination;bestDistance=remaining;lastApproach=tick;highWork=0;}
        if(work>highWork){highWork=work;lastProgress=lastApproach=tick;}
        if(remaining+.5<bestDistance){bestDistance=remaining;lastApproach=tick;}
        if(tick-lastProgress>=limit||Double.isFinite(remaining)&&tick-lastApproach>=Math.max(240,limit)){
            repairs++;reset();return true;
        }
        return false;
    }
}
