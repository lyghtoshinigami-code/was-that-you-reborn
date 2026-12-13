package wasthatyou.mind.domain;

/** The Java type identifies the schema. Minor revisions may add optional metadata only. */
public record Version(int major, int minor) {
    public static final Version V1 = new Version(1, 0);

    /** Minor additions can only describe optional metadata. */
    public boolean compatibleWith(Version other) {
        return other != null && major == other.major;
    }

    public Version {
        if (major != 1 || minor < 0) throw new IllegalArgumentException("Unsupported contract version");
    }
}
