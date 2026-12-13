package wasthatyou.mind.tools;

/** Design identifiers. Membership is never permission to execute. */
public final class Tool {
    public static final Tool PURSUER = new Tool("pursuer", "Investigate a sample with an already authorized body");
    public static final Tool OTHER_PRESENCE = new Tool("other_presence", "Observe a previously known sector");
    public static final Tool DARKNESS = new Tool("darkness", "Review a locally evaluated exposure transition");
    public static final Tool NIGHT_STALKER = new Tool("night_stalker", "Request an ambient orbit without acquiring a target");
    public static final Tool BLACKOUT = new Tool("blackout", "Request an eligible event window");
    public static final Tool DEAD_SILENCE = new Tool("dead_silence", "Request an acoustic encounter under local event rules");
    public static final Tool LIGHT_REPEL = new Tool("light_repel", "Review an existing local recoil transition");
    public static final Tool VOICE = new Tool("voice", "Request one authorized private communication operation");
    public static final Tool DIALOGUE = new Tool("dialogue", "Request one bounded turn");
    public static final Tool RESIDENCE = new Tool("residence", "Inspect an observed sector without presuming ownership");
    public static final Tool WORLD = new Tool("world", "Identify a future interaction requiring its own grant");

    /** Built-ins only. Use the session catalog for discovery. */
    public static Tool[] values() {
        return new Tool[] {
            PURSUER, OTHER_PRESENCE, DARKNESS, NIGHT_STALKER,
            BLACKOUT, DEAD_SILENCE, LIGHT_REPEL, VOICE,
            DIALOGUE, RESIDENCE, WORLD
        };
    }

    public final Identifier key;
    public final String id;
    public final String responsibility;

    private Tool(String id, String responsibility) {
        this("wty", id, responsibility);
    }

    public static Tool named(String namespace, String name, String responsibility) {
        if ("wty".equals(namespace)) throw new IllegalArgumentException("Reserved namespace");
        return new Tool(namespace, name, responsibility);
    }

    private Tool(String namespace, String name, String responsibility) {
        key = new Identifier(namespace, Identifier.segment(name));
        id = key.path();
        if (responsibility.isBlank() || responsibility.length() > 256)
            throw new IllegalArgumentException("Missing or oversized responsibility");
        this.responsibility = responsibility;
    }
}
