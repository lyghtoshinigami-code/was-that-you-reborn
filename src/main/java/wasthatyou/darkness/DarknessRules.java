package wasthatyou.darkness;

/** Pure deterministic rules, shared by server and client. No Minecraft state. */
public final class DarknessRules {
    public static final int FATAL_TICKS = 60 * 20;
    private DarknessRules() {}

    public static double daylight(long dayTime) {
        long time = Math.floorMod(dayTime, 24000L);
        if (time <= 11000) return 1.0;
        if (time < 14000) return 1.0 - smooth((time - 11000) / 3000.0);
        if (time <= 22000) return 0.0;
        return smooth((time - 22000) / 2000.0);
    }

    private static double smooth(double x) {
        x = Math.max(0.0, Math.min(1.0, x));
        return x*x*(3.0-2.0*x);
    }

    // Any real emitted light interrupts absolute darkness.
    // Natural skylight becomes effective again as dawn approaches.
    public static boolean isDark(int blockLight, int skyLight, long dayTime) {
        return blockLight <= 0 && skyLight * daylight(dayTime) < 0.5;
    }

    public static int nextExposure(int previous, boolean eligible, boolean dark) {
        if (!eligible || !dark) return 0;
        return Math.min(FATAL_TICKS, Math.max(0, previous) + 1);
    }

    public static int stage(int ticks) {
        return Math.min(6, Math.max(0, ticks) / 200);
    }

    // Cap the genuine terrain lightmap, not the final screen. Sky and block
    // sources stay independent; a nearby torch restores visible surfaces.
    public static double lightCap(int block, int sky, long dayTime) {
        double b = Math.pow(Math.max(0, Math.min(15, block)) / 15.0, 0.85);
        double s = Math.pow(Math.max(0, Math.min(15, sky)) / 15.0, 1.35) * daylight(dayTime);
        return Math.min(1.0, b + s);
    }

    public static double warning(int ticks) {
        return smooth(Math.max(0, Math.min(FATAL_TICKS, ticks)) / (double)FATAL_TICKS);
    }
}
