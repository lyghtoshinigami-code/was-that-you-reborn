package wasthatyou.darkness.events;

/** One dispatch per server tick. Only the selected owner may issue physical work. */
final class PresenceControl {
    enum Owner { GUIDED, SURVIVAL, RESPONSE, WATER, TRAVERSAL, ENGINEERING, RECOVERY, LIGHT, DROPS, GESTURE, RETURN, WORK }
    record Inputs(boolean guided, boolean danger, boolean response, boolean crossing, boolean engineering,
                  boolean recovery, boolean dark, boolean drops, boolean gesture, boolean returning) {}
    private Owner owner=Owner.WORK;
    private int last=-1;

    Owner owner() { return owner; }
    static Owner select(Inputs in) {
        if(in.guided) return Owner.GUIDED;
        if(in.danger) return Owner.SURVIVAL;
        if(in.response) return Owner.RESPONSE;
        if(in.crossing) return Owner.TRAVERSAL;
        if(in.engineering) return Owner.ENGINEERING;
        if(in.recovery) return Owner.RECOVERY;
        if(in.dark) return Owner.LIGHT;
        if(in.returning) return Owner.RETURN;
        if(in.drops) return Owner.DROPS;
        if(in.gesture) return Owner.GESTURE;
        return Owner.WORK;
    }
    boolean claim(int age, Owner next) {
        if(age<=last) throw new IllegalStateException("Duplicate presence dispatch");
        last=age;
        boolean changed=owner!=next;
        owner=next;
        return changed;
    }
}
