package wasthatyou.darkness;

/** Pure deterministic rules, shared by server and client. No Minecraft state. */
public final class DarknessRules {
    public static final int FATAL_TICKS = 40 * 20;
    public static final int REPEL_START_TICKS = FATAL_TICKS - 10 * 20;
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

    // Use actual emitted block light and the mod's effective natural light.
    // The visual cave lift is deliberately not counted as light.
    public static int effectiveLight(int blockLight,int skyLight,long dayTime) {
        int block=Math.max(0,Math.min(15,blockLight));
        int sky=Math.max(0,Math.min(15,skyLight));
        return Math.max(block,(int)Math.round(sky*daylight(dayTime)));
    }
    public static boolean isDark(int blockLight, int skyLight, long dayTime) {
        return effectiveLight(blockLight,skyLight,dayTime)==0;
    }

    public static int nextExposure(int previous, boolean eligible, boolean dark) {
        if (!eligible || !dark) return 0;
        return Math.min(FATAL_TICKS, Math.max(0, previous) + 1);
    }

    /** Only a real emitted light source may trigger the late repulsion cue. */
    public static boolean lightRepelled(int previous, boolean eligible, int blockLight) {
        return eligible && blockLight > 0 && previous >= REPEL_START_TICKS
                && previous < FATAL_TICKS;
    }

    public static int stage(int ticks) {
        return Math.min(6, Math.min(FATAL_TICKS,Math.max(0,ticks)) * 6 / FATAL_TICKS);
    }

    // Cap the genuine terrain lightmap, not the final screen. Sky and block
    // sources stay independent; a nearby torch restores visible surfaces.
    public static double lightCap(int block, int sky, long dayTime) {
        double blockLevel = Math.max(0, Math.min(15, block)) / 15.0;
        double skyLevel = Math.max(0, Math.min(15, sky));
        // Surfaces with little or no skylight receive a modest visual lift.
        // This is purely a render cap, not a light source or survival exemption.
        double sheltered = 1.0 - smooth(skyLevel / 4.0);
        double b = Math.pow(blockLevel, 0.85 - 0.13 * sheltered);
        double s = Math.pow(skyLevel / 15.0, 1.35) * daylight(dayTime);
        double floor = 0.065 * sheltered;
        return Math.min(1.0, floor + (1.0 - floor) * b + s);
    }

    public static double warning(int ticks) {
        return smooth(Math.max(0, Math.min(FATAL_TICKS, ticks)) / (double)FATAL_TICKS);
    }
}
