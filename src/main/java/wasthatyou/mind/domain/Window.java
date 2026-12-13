package wasthatyou.mind.domain;

/** Half-open logical time interval. Expiry is measured from capture, not admission. */
public record Window(long start, long end) {
    public Window {
        if (start < 0 || end <= start) throw new IllegalArgumentException("Invalid tick window");
    }

    public boolean contains(long tick) {
        return start <= tick && tick < end;
    }

    public long duration() {
        return end - start;
    }
}
