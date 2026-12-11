package wasthatyou.darkness.events;

/** Immutable region shared between server and render threads; never changes saved blocks. */
public record BlackoutRegion(int x,int y,int z,int radius,int halfHeight) {
    public boolean contains(int px,int py,int pz){
        return Math.abs((long)px-x)<=radius&&Math.abs((long)py-y)<=halfHeight&&Math.abs((long)pz-z)<=radius;
    }
}
