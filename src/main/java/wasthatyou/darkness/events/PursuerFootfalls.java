package wasthatyou.darkness.events;

import java.util.List;

/** One client-tick cursor per moving, grounded entity. The authored gait
 * clock already includes GeckoLib playback speed. Never apply it twice. */
public final class PursuerFootfalls {
    private String clip;
    private double tick;
    private int sinceStep, unchanged;

    public boolean sample(String name,double current,double length,List<Double> markers,int fallbackInterval){
        sinceStep++;
        boolean active=name!=null&&Double.isFinite(current)&&Double.isFinite(length)
                &&length>0&&current>=0&&current<=length;
        if(!active){
            clip=null;
            return fallback(fallbackInterval);
        }
        boolean same=name.equals(clip);
        double prior=tick;
        clip=name;tick=current;
        if(!same){unchanged=0;return false;}
        // Outside the camera the render clock may stop. Physical movement
        // remains audible, without replaying skipped contacts on re-entry.
        if(current==prior)return ++unchanged>3&&fallback(fallbackInterval);
        int gap=unchanged;
        unchanged=0;
        boolean wrap=current<prior;
        double advance=wrap?length-prior+current:current-prior;
        if(gap>3||advance>8||sinceStep<3)return false;
        // Unmarked biped clips have two alternating contacts per cycle.
        boolean contact=markers.isEmpty()?wrap||prior<length*.5&&current>=length*.5:
                PursuerJawContacts.crossed(markers,prior,current,length,wrap)>0;
        if(contact)sinceStep=0;
        return contact;
    }
    private boolean fallback(int interval){
        if(sinceStep<interval)return false;
        sinceStep=0;return true;
    }
}
