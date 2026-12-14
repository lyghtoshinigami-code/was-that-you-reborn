package wasthatyou.darkness.events;

/** Local embodied decision state; durable learning lives in shared PresenceMemory. */
final class PresenceCuriosity {
    enum Action { WATCH, EXPLORE, IMITATE, REST, RETREAT }
    double curiosity=.65,caution=.75,boredom=.15,confidence=.2,persistence=.5;
    Action action=Action.WATCH;
    int nextDecision;
    void tick(boolean seen,double distance,int knowledge,int age){
        caution=clamp(caution+(seen?(distance<8?.012:.004):-.002));
        curiosity=clamp(curiosity+(action==Action.WATCH?-.001:.0008));
        boredom=clamp(boredom+(action==Action.REST||action==Action.WATCH?.002:-.003));
        confidence=clamp(.2+Math.log1p(knowledge)*.16);
    }
    Action decide(double noise,boolean wood,int knowledge,boolean seen){
        double[] score={curiosity*.8+caution*.15,curiosity*.6+boredom*.6,
            wood&&knowledge>0?curiosity*.55+confidence*.6+persistence*.35:-10,
            boredom*.48+(1-curiosity)*.65,seen?caution*.95:-1};
        int best=0;double max=-100;
        for(int i=0;i<score.length;i++){
            double value=score[i]+Math.sin(noise+i*2.399)*.045+(action.ordinal()==i?.20:0);
            if(value>max){max=value;best=i;}
        }
        return action=Action.values()[best];
    }
    void result(boolean success){persistence=clamp(persistence+(success?.12:-.10));curiosity=clamp(curiosity+(success?-.12:.04));}
    private static double clamp(double x){return Math.max(0,Math.min(1,x));}
}
