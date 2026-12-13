package wasthatyou.mind.tools;

import java.util.Objects;

/** Stable external identity. A capability's path is tool.operation. */
public record Identifier(String namespace, String path) {
    public Identifier {
        segment(namespace);
        Objects.requireNonNull(path);
        if (path.length() > 97 || !path.matches("[a-z][a-z0-9_-]{0,47}(\\.[a-z][a-z0-9_-]{0,47})?"))
            throw new IllegalArgumentException("Invalid identifier path");
    }

    static String segment(String value) {
        if (value.length() > 48 || !value.matches("[a-z][a-z0-9_-]*"))
            throw new IllegalArgumentException("Invalid identifier segment");
        return value;
    }

    @Override public String toString() { return namespace + ":" + path; }
}
