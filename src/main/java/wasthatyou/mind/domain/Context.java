package wasthatyou.mind.domain;

import java.util.Objects;
import java.util.UUID;

/** Save identity is stable across openings. Session tokens must be fresh on every opening. */
public record Context(Session session, String dimension, long episode, Mode mode) {
    public record Identity(UUID save) {
        public Identity {
            Objects.requireNonNull(save);
        }
    }

    public record Session(Identity identity, UUID token, long generation, Environment environment) {
        public Session {
            Objects.requireNonNull(identity);
            Objects.requireNonNull(token);
            Objects.requireNonNull(environment);
            if (generation < 0) throw new IllegalArgumentException("Negative generation");
        }
    }

    public enum Environment { GAME, SIMULATION, OBSERVER }
    public enum Mode { ORDINARY, NIGHT_PATROL, DEAD_SILENCE, BLACKOUT }

    public Context {
        Objects.requireNonNull(session);
        Objects.requireNonNull(mode);
        if (episode <= 0) throw new IllegalArgumentException("Invalid episode");
        if (dimension.length() > 128 || !dimension.matches("[a-z0-9_.-]+:[a-z0-9_./-]+"))
            throw new IllegalArgumentException("Invalid dimension key");
    }
}
