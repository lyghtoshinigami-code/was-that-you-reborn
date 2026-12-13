package wasthatyou.mind.tools;

import java.util.List;
import java.util.Objects;
import java.util.Set;
import wasthatyou.mind.domain.Version;
import wasthatyou.mind.domain.Context.Mode;
import static wasthatyou.mind.tools.Capability.Constraint.*;
import static wasthatyou.mind.tools.Capability.Effect.*;
import static wasthatyou.mind.tools.Capability.Resource.*;

/** Version-one vocabulary from STIMULUS-AND-INTENT. Costs are ceilings, never reservations. */
public final class Capability {
    public static final Capability INVESTIGATE_SAMPLE = new Capability(Tool.PURSUER, "investigate_sample", Arguments.Investigate.class,
        MOTION, ARRIVAL, Set.of(OWNED_BODY, VALID_SOUND, LOADED_TERRAIN, CLEARANCE, LIGHT_RULES, NO_LIVE_TARGET),
        Set.of(Output.ARRIVAL, Output.OBSERVED_OBSTRUCTION));
    public static final Capability OBSERVE_SECTOR = new Capability(Tool.OTHER_PRESENCE, "observe_sector", Arguments.Observe.class,
        BODY, OBSERVATION, Set.of(KNOWN_REGION, CLEARANCE, VISIBLE, FREE_BODY), Set.of(Output.VISIBLE_FEATURE));
    public static final Capability ORBIT = new Capability(Tool.NIGHT_STALKER, "orbit", Arguments.CurrentContext.class,
        BODY, WAYPOINT, Set.of(NIGHT, AMBIENT_ONLY, CLEARANCE, NO_LIVE_TARGET), Set.of());
    public static final Capability REVIEW_TRANSITION = new Capability(Tool.DARKNESS, "review_transition", Arguments.Transition.class,
        READ_ONLY, REVIEWED, Set.of(LOCAL_TRANSITION), Set.of());
    public static final Capability BLACKOUT_WINDOW = new Capability(Tool.BLACKOUT, "request_window", Arguments.CurrentContext.class,
        EVENT, WINDOW_STARTED, Set.of(LOCAL_SCHEDULE, FREE_EVENT), Set.of());
    public static final Capability SILENCE_WINDOW = new Capability(Tool.DEAD_SILENCE, "request_window", Arguments.CurrentContext.class,
        EVENT_WITH_BODY, WINDOW_STARTED, Set.of(LOCAL_SCHEDULE, FREE_EVENT, FREE_BODY, SOUND_ONLY), Set.of());
    public static final Capability REVIEW_REPEL = new Capability(Tool.LIGHT_REPEL, "review", Arguments.Transition.class,
        READ_ONLY, REVIEWED, Set.of(LOCAL_TRANSITION, LIGHT_RULES), Set.of());
    public static final Capability ECHO = new Capability(Tool.VOICE, "echo", Arguments.Communicate.class,
        CHANNEL, PLAYED, Set.of(PRIVATE_AUTHORIZATION, AUTHORIZED_MATERIAL), Set.of());
    public static final Capability COPY = new Capability(Tool.VOICE, "copy", Arguments.Communicate.class,
        CHANNEL, COMPOSED, Set.of(PRIVATE_AUTHORIZATION, AUTHORIZED_MATERIAL, FRAGMENT_CONSENT), Set.of());
    public static final Capability COMPOSE = new Capability(Tool.VOICE, "compose", Arguments.Communicate.class,
        CHANNEL, COMPOSED, Set.of(PRIVATE_AUTHORIZATION, AUTHORIZED_MATERIAL, FRAGMENT_CONSENT), Set.of());
    public static final Capability SPEAK = new Capability(Tool.VOICE, "speak", Arguments.Communicate.class,
        CHANNEL, PLAYED, Set.of(PRIVATE_AUTHORIZATION, FICTIONAL_VOICE), Set.of());
    public static final Capability TURN = new Capability(Tool.DIALOGUE, "turn", Arguments.Turn.class,
        CHANNEL, TURN_EMITTED, Set.of(PRIVATE_AUTHORIZATION, ELIGIBLE_PARTICIPANT, PRIOR_TURN_CLOSED), Set.of());
    public static final Capability INSPECT = new Capability(Tool.RESIDENCE, "inspect", Arguments.Inspect.class,
        NO_GRANT, OBSERVATION, Set.of(KNOWN_REGION, VISIBLE), Set.of(Output.VISIBLE_FEATURE));
    public static final Capability INTERACT = new Capability(Tool.WORLD, "interact", Arguments.Interaction.class,
        NO_GRANT, CHANGE_VERIFIED, Set.of(EXPLICIT_GRANT, VISIBLE), Set.of(Output.OBSERVED_CHANGE));

    /** Built-ins only. Use the session catalog for discovery. */
    public static Capability[] values() {
        return new Capability[] {
            INVESTIGATE_SAMPLE, OBSERVE_SECTOR, ORBIT, REVIEW_TRANSITION,
            BLACKOUT_WINDOW, SILENCE_WINDOW, REVIEW_REPEL, ECHO,
            COPY, COMPOSE, SPEAK, TURN,
            INSPECT, INTERACT
        };
    }

    public enum Constraint {
        OWNED_BODY, VALID_SOUND, LOADED_TERRAIN, CLEARANCE, LIGHT_RULES, NO_LIVE_TARGET,
        KNOWN_REGION, VISIBLE, FREE_BODY, NIGHT, AMBIENT_ONLY, LOCAL_TRANSITION, LOCAL_SCHEDULE,
        FREE_EVENT, SOUND_ONLY, PRIVATE_AUTHORIZATION, AUTHORIZED_MATERIAL, FRAGMENT_CONSENT,
        FICTIONAL_VOICE, ELIGIBLE_PARTICIPANT, PRIOR_TURN_CLOSED, EXPLICIT_GRANT
    }

    public enum Boundary { REQUEST, LOCAL_STAGE, EVENT_WINDOW, TURN, NONE }
    public enum Conflict { HUNT, NIGHT_PATROL, SPECIAL_EVENT, REPEL, SWIPE, MORPH, OTHER_BODY, OTHER_CHANNEL_USER }

    public enum Resource { MOTION, BODY, EVENT, EVENT_WITH_BODY, READ_ONLY, CHANNEL, NO_GRANT }
    public enum Effect { ARRIVAL, OBSERVATION, WAYPOINT, REVIEWED, WINDOW_STARTED, PLAYED,
                         COMPOSED, TURN_EMITTED, CHANGE_VERIFIED }
    public enum Output { ARRIVAL, OBSERVED_OBSTRUCTION, VISIBLE_FEATURE, OBSERVED_CHANGE }
    public enum Stop { DEADLINE, AUTHORITY_REVOKED, DIMENSION_CHANGED, OWNER_LOST, PRIORITY_EXIT,
                       MODE_CHANGED, STALE, SESSION_ENDED }
    public enum Failure { UNREACHABLE, NO_COVERAGE, LOCAL_VETO, UNAVAILABLE }
    public enum Refusal { NOT_INTEGRATED, UNSUPPORTED, INVALID_SCOPE, WRONG_REVISION, STALE,
                          BUSY, CLOSING, DENIED, BUDGET, NO_ROUTE, ADAPTER_FAILURE }

    public final Version version;
    public final Identifier key;
    private final Set<Mode> modes;
    public final Tool tool;
    public final String id;
    public final Class<? extends Arguments> parameters;
    public final Resource resource;
    public final Effect effect;
    public final Set<Constraint> constraints;
    public final Set<Output> evidenceTypes;

    private Capability(Tool tool, String name, Class<? extends Arguments> parameters, Resource resource,
               Effect effect, Set<Constraint> constraints, Set<Output> evidenceTypes) {
        this(Version.V1, tool, name, parameters, resource, effect, constraints, evidenceTypes,
            Set.of(tool == Tool.NIGHT_STALKER ? Mode.NIGHT_PATROL : Mode.ORDINARY));
    }

    /** Extensions supply a parameter record and choose explicit authority and cost profiles. */
    public static Capability define(Version version, Tool tool, String name, Class<? extends Arguments> parameters,
                                    Resource resource, Effect effect, Set<Constraint> constraints,
                                    Set<Output> outputs, Set<Mode> modes) {
        if (tool.key.namespace().equals("wty")) throw new IllegalArgumentException("Reserved namespace");
        boolean privateOperation = parameters == Arguments.Communicate.class || parameters == Arguments.Turn.class
            || effect == PLAYED || effect == COMPOSED || effect == TURN_EMITTED
            || constraints.contains(PRIVATE_AUTHORIZATION) || constraints.contains(AUTHORIZED_MATERIAL)
            || constraints.contains(FRAGMENT_CONSENT);
        if (privateOperation && resource != CHANNEL)
            throw new IllegalArgumentException("Private operation requires the excluded channel");
        if ((parameters == Arguments.Interaction.class || parameters == Arguments.Inspect.class
                || effect == CHANGE_VERIFIED || outputs.contains(Output.OBSERVED_CHANGE)) && resource != NO_GRANT)
            throw new IllegalArgumentException("No delegation for world changes or residence inspection");
        if (modes.contains(Mode.DEAD_SILENCE) && (!constraints.contains(SOUND_ONLY)
                || constraints.contains(VISIBLE) || outputs.contains(Output.VISIBLE_FEATURE)))
            throw new IllegalArgumentException("Incompatible acoustic capability");
        return new Capability(version, tool, name, parameters, resource, effect, constraints, outputs, modes);
    }

    private Capability(Version version, Tool tool, String name, Class<? extends Arguments> parameters,
                       Resource resource, Effect effect, Set<Constraint> constraints,
                       Set<Output> outputs, Set<Mode> modes) {
        this.version = Objects.requireNonNull(version);
        this.tool = tool;
        key = new Identifier(tool.key.namespace(), tool.id + "." + Identifier.segment(name));
        id = key.path();
        if (!parameters.isRecord() || !Arguments.class.isAssignableFrom(parameters)
                || constraints.isEmpty() || modes.isEmpty())
            throw new IllegalArgumentException("Incomplete capability schema");
        this.parameters = parameters;
        this.resource = Objects.requireNonNull(resource);
        this.effect = Objects.requireNonNull(effect);
        this.constraints = Set.copyOf(constraints);
        this.evidenceTypes = Set.copyOf(outputs);
        this.modes = Set.copyOf(modes);
    }

    /** Compatibility for existing built-in diagnostic slots only. */
    public int ordinal() { return List.of(values()).indexOf(this); }

    public Set<Mode> allowedModes() { return modes; }

    public Set<Conflict> conflicts() {
        return switch (resource) {
            case MOTION -> Set.of(Conflict.NIGHT_PATROL, Conflict.SPECIAL_EVENT,
                    Conflict.REPEL, Conflict.SWIPE, Conflict.MORPH);
            case BODY -> Set.of(Conflict.OTHER_BODY, Conflict.HUNT, Conflict.SPECIAL_EVENT);
            case EVENT, EVENT_WITH_BODY -> Set.of(Conflict.SPECIAL_EVENT, Conflict.OTHER_BODY);
            case CHANNEL -> Set.of(Conflict.OTHER_CHANNEL_USER);
            case READ_ONLY, NO_GRANT -> Set.of();
        };
    }

    public Set<Failure> failures() {
        return switch (resource) {
            case MOTION, BODY -> Set.of(Failure.UNREACHABLE, Failure.NO_COVERAGE, Failure.LOCAL_VETO);
            case CHANNEL, NO_GRANT -> Set.of(Failure.UNAVAILABLE, Failure.LOCAL_VETO);
            default -> Set.of(Failure.LOCAL_VETO);
        };
    }

    public Set<Refusal> refusals() { return Set.of(Refusal.values()); }
    public Set<Stop> cancelOn() { return Set.of(Stop.values()); }

    public record Cost(int slots, Boundary boundary, int maxTicks, int maxRouteRequestsPerTick) {
        public Cost {
            Objects.requireNonNull(boundary);
            if (slots < 0 || maxTicks < 0 || maxRouteRequestsPerTick < 0)
                throw new IllegalArgumentException("Negative cost");
        }
    }

    /** Zero ticks denotes a named local boundary, never an unlimited lease. */
    public Cost cost() {
        return switch (resource) {
            case MOTION -> new Cost(1, Boundary.REQUEST, 80, 1);
            case READ_ONLY -> new Cost(0, Boundary.REQUEST, 1, 0);
            case BODY -> new Cost(1, Boundary.LOCAL_STAGE, 0, 0);
            case EVENT, EVENT_WITH_BODY -> new Cost(1, Boundary.EVENT_WINDOW, 0, 0);
            case CHANNEL -> new Cost(1, Boundary.TURN, 0, 0);
            case NO_GRANT -> new Cost(0, Boundary.NONE, 0, 0);
        };
    }
}
