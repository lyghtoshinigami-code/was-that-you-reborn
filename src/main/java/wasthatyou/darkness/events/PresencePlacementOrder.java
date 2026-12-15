package wasthatyou.darkness.events;

/** Stable prioritization of one existing placement direction; no new candidates. */
public final class PresencePlacementOrder {
    private PresencePlacementOrder(){}
    public static <T> T[] prefer(T[] original,T preferred){
        T[] result=original.clone();
        for(int i=0;i<result.length;i++){
            if(result[i]!=preferred)continue;
            System.arraycopy(result,0,result,1,i);
            result[0]=preferred;
            break;
        }
        return result;
    }
}
