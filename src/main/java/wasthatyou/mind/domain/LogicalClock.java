package wasthatyou.mind.domain;

/** A read-only view of processed ticks. No wall time, day time or automatic advancement. */
@FunctionalInterface
public interface LogicalClock {
    long tick();
}
