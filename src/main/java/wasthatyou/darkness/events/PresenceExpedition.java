package wasthatyou.darkness.events;

/** Return while the trail and a last light are still usable. */
final class PresenceExpedition {
    static String stop(int acquired,int target,boolean hasTrail,boolean iron,int torches,int hunger,float health) {
        if(acquired>=target)return "mine_resource_target_met";
        if(!hasTrail)return null;
        if(iron&&torches<2)return "reserve_exit_light";
        if(health<.45f||hunger<=6)return "unsafe_expedition";
        return null;
    }
}
