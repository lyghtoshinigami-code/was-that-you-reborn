package wasthatyou.darkness.events;

/** The package's authored clips. IDs 1-9 preserve the traversal debug protocol. */
public final class PursuerAnimationCatalog {
    private PursuerAnimationCatalog(){}
    private static final String[] NAMES={"crawl_enter","crawl_loop","crawl_fast","crawl_exit","leap_up","ledge_grab","pull_up","drop_down","deliberate_descent","idle","walk","run","idle_restless","idle_teeth_chatter","idle_broken_neck","idle_feral_rest","idle_unnatural_stillness","idle_body_adjustment","idle_curiosity","idle_uneasy","idle_stand_tall","light_repel","roar","manifestation","attack_standing","sprint_start","sudden_stop","predatory_turn","stumble","wall_peek","window_peek","low_window_peek","upside_down_peek","peek_withdrawal","shadow_vanish","testing_light","leap_impact","air_grab","standing_high_grab","grab_shockwave","shadow_discharge","grab_toss","darkness_burst","face_to_face","grab_roar","blackout_stare","silent_release"};
    private static final int[] TICKS={24,25,16,24,18,14,31,43,78,240,43,15,192,156,216,256,240,208,212,204,248,65,96,150,37,21,28,20,28,136,144,116,150,48,64,168,61,21,26,31,43,27,44,62,44,65,55};
    public static final int COUNT=NAMES.length;
    public static int id(String name){
        for(int i=0;i<NAMES.length;i++)if(NAMES[i].equals(name))return i+1;
        return 0;
    }
    public static String name(int id){return id>0&&id<=COUNT?NAMES[id-1]:null;}
    public static int ticks(int id){return id>0&&id<=COUNT?TICKS[id-1]:0;}
    public static boolean loops(int id){return id==2||id==3||id==10||id==11||id==12||id==13||id==14||id==15||id==16||id==17||id==18||id==19||id==20||id==21;}
    public static int physicalClip(boolean shortDrop,double dropHeight,boolean grounded,double verticalMotion,boolean wasLeaping){
        if(grounded)return 0;
        // Native short-drop steering uses the walking gait; only an actual running vertical action owns Drop Down.
        if(shortDrop&&verticalMotion<0)return id("deliberate_descent");
        if(!grounded&&(verticalMotion>.06||wasLeaping))return id("leap_up");
        return 0;
    }
}
