package wasthatyou.mind.tools;

/** Design identifiers. Membership is never permission to execute. */
public enum Tool {
    PURSUER("pursuer", "Investigate a sample with an already authorized body"),
    OTHER_PRESENCE("other_presence", "Observe a previously known sector"),
    DARKNESS("darkness", "Review a locally evaluated exposure transition"),
    NIGHT_STALKER("night_stalker", "Request an ambient orbit without acquiring a target"),
    BLACKOUT("blackout", "Request an eligible event window"),
    DEAD_SILENCE("dead_silence", "Request an acoustic encounter under local event rules"),
    LIGHT_REPEL("light_repel", "Review an existing local recoil transition"),
    VOICE("voice", "Request one authorized private communication operation"),
    DIALOGUE("dialogue", "Request one bounded turn"),
    RESIDENCE("residence", "Inspect an observed sector without presuming ownership"),
    WORLD("world", "Identify a future interaction requiring its own grant");

    public final String id;
    public final String responsibility;

    Tool(String id, String responsibility) {
        this.id = id;
        this.responsibility = responsibility;
    }
}
