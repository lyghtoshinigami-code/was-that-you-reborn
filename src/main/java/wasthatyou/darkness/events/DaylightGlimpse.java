package wasthatyou.darkness.events;

/** One short-lived observation window per player. All times are server ticks. */
final class DaylightGlimpse {
    static boolean daytime(long time) {
        return Math.floorMod(time, 24000L) < 12000;
    }

    private long first = -1, due = -1, cooldown;
    private int attempts;

    void logBroken(long now, int roll, int delay) {
        if (now < cooldown || due >= 0) return;
        if (first < 0 || now - first > 200) {
            first = now;
            return;
        }
        first = -1;
        cooldown = now + 1200;
        if (roll < 35) {
            due = now + delay;
            attempts = 0;
        }
    }

    boolean pending() { return due >= 0; }

    boolean tryNow(long now) {
        if (!pending() || now < due) return false;
        due = ++attempts >= 3 ? -1 : now + 10;
        return true;
    }

    void seen(long now) {
        cancel();
        cooldown = now + 24000;
    }

    void cancel() { first = due = -1; }

    boolean expired(long now) {
        return !pending() && now >= cooldown && (first < 0 || now - first > 200);
    }
}
