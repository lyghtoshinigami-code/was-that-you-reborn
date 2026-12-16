package wasthatyou.darkness.events;

import java.util.ArrayList;
import java.util.List;

/** Extract acoustic contacts from authored jaw rotations, not idle timers. */
public final class PursuerJawContacts {
    private PursuerJawContacts(){}
    public record Key(double tick,double openingDegrees){}
    public static List<Double> contacts(List<Key> keys){
        return contacts(keys,false);
    }
    public static List<Double> contacts(List<Key> keys,boolean loop){
        var result=new ArrayList<Double>();
        boolean armed=false;
        // A loop may end open and close at its first key. Carry only the
        // hysteresis state across the seam, never a previous render event.
        if(loop)for(Key key:keys){
            if(!Double.isFinite(key.tick())||!Double.isFinite(key.openingDegrees()))continue;
            if(key.openingDegrees()>=2.0)armed=true;
            if(key.openingDegrees()<=.5)armed=false;
        }
        Key prior=null;
        for(Key key:keys){
            if(!Double.isFinite(key.tick())||!Double.isFinite(key.openingDegrees()))continue;
            if(key.openingDegrees()>=2.0)armed=true;
            if(armed&&key.openingDegrees()<=0.5){
                double when=key.tick();
                if(prior!=null&&prior.openingDegrees()>0.5&&key.openingDegrees()<prior.openingDegrees()){
                    // Interpolate the tooth-contact threshold between authored samples.
                    when=prior.tick()+(key.tick()-prior.tick())*
                        (prior.openingDegrees()-0.5)/(prior.openingDegrees()-key.openingDegrees());
                }
                result.add(when);
                armed=false;
            }
            prior=key;
        }
        return List.copyOf(result);
    }
    /** Half-open intervals prevent duplicate sounds on repeated render passes. */
    public static int crossed(List<Double> contacts,double before,double after,double duration,boolean looped){
        int count=0;
        for(double contact:contacts){
            if(looped?(contact>before&&contact<=duration||contact>=0&&contact<=after)
                    :contact>before&&contact<=after)count++;
        }
        return count;
    }
}
