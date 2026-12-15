package wasthatyou.darkness.events;

/** Bounded backoff; a recoverable task failure must never discard the engine. */
final class PresenceRuntimeRetry {
    private int failures,retryAt;
    private boolean pending;
    void reset(){failures=retryAt=0;pending=false;}
    void failed(int age){
        failures=Math.min(30,failures+1);
        int delay=switch(failures){case 1->40;case 2->100;case 3->300;default->600;};
        retryAt=age+delay;pending=true;
    }
    boolean ready(int age){return !pending||age>=retryAt;}
    boolean pending(){return pending;}
    void consumeRetry(){pending=false;}
    int failures(){return failures;}
    int retryAt(){return retryAt;}
}
