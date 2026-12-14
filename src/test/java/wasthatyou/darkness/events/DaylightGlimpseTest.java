package wasthatyou.darkness.events;

public final class DaylightGlimpseTest {
    @org.junit.jupiter.api.Test
    void checksDayWindowDelayRetriesAndCooldown() {
        org.junit.jupiter.api.Assertions.assertTrue(DaylightGlimpse.daytime(24000));
        org.junit.jupiter.api.Assertions.assertTrue(DaylightGlimpse.daytime(11999));
        org.junit.jupiter.api.Assertions.assertTrue(!DaylightGlimpse.daytime(12000));
        org.junit.jupiter.api.Assertions.assertTrue(!DaylightGlimpse.daytime(23999));
        var g = new DaylightGlimpse();
        g.logBroken(1, 0, 40);
        g.logBroken(202, 0, 40);
        org.junit.jupiter.api.Assertions.assertTrue(!g.pending());
        g.logBroken(203, 35, 40);
        org.junit.jupiter.api.Assertions.assertTrue(!g.pending());
        g.logBroken(301, 0, 40);
        g.logBroken(302, 0, 40);
        org.junit.jupiter.api.Assertions.assertTrue(!g.pending());
        g.logBroken(1403, 0, 40);
        g.logBroken(1410, 34, 40);
        org.junit.jupiter.api.Assertions.assertTrue(g.pending() && !g.tryNow(1449));
        org.junit.jupiter.api.Assertions.assertTrue(g.tryNow(1450) && !g.tryNow(1451));
        org.junit.jupiter.api.Assertions.assertTrue(g.tryNow(1460) && g.tryNow(1470) && !g.pending());
        g.seen(1470);
        org.junit.jupiter.api.Assertions.assertTrue(!g.expired(25469) && g.expired(25470));
        g.logBroken(25470, 0, 40);
        g.logBroken(25471, 0, 40);
        org.junit.jupiter.api.Assertions.assertTrue(g.pending());
        g.cancel();
        org.junit.jupiter.api.Assertions.assertTrue(!g.tryNow(25511));
    }
}
