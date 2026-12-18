package wasthatyou.darkness.events;

/**
 * What the Other is allowed to know. It learns from a player's action only when it could
 * have seen or heard it: distance, line of sight or a sound that carries that far.
 * Pure arithmetic; the caller supplies the raycast result.
 */
final class OtherSenses {
    private OtherSenses() {}

    enum Action {
        /** Walking, sneaking. Quiet. */
        MOVE(0, 5),
        /** Swapping hand items, torch placement, crouching: visible only, silent. */
        HAND_ITEM(0, 0),
        /** Mining or chopping: loud. */
        BREAK_BLOCK(0, 20),
        PLACE_BLOCK(0, 12),
        DOOR(0, 10),
        CRAFT_OR_FURNACE(0, 6);

        final double visualDetailRange;
        final double hearingRange;
        Action(double visualDetailRange, double hearingRange) {
            this.visualDetailRange = visualDetailRange;
            this.hearingRange = hearingRange;
        }
    }

    /** Farthest the Other can make out what the player holds or does by sight. */
    static final double SIGHT_RANGE = 48;
    /** Beyond this it sees that someone is there, but not what they hold. */
    static final double DETAIL_RANGE = 20;

    /** Can the Other tell what the player is holding/doing? Sight needs line of sight. */
    static boolean seesDetail(double distance, boolean lineOfSight, boolean lowLight) {
        double range = lowLight ? DETAIL_RANGE * 0.6 : DETAIL_RANGE;
        return lineOfSight && distance <= range;
    }

    static boolean seesPresence(double distance, boolean lineOfSight) {
        return lineOfSight && distance <= SIGHT_RANGE;
    }

    static boolean hears(Action action, double distance, double wallOcclusion) {
        // wallOcclusion 0..1: fraction of the range lost to walls between the two.
        double range = action.hearingRange * (1.0 - Math.max(0, Math.min(0.9, wallOcclusion)));
        return range > 0 && distance <= range;
    }

    /**
     * May this action become a witnessed habit? Detail actions need sight; loud ones can be
     * heard, but a sound alone gives "the player is chopping", never "with which item".
     */
    static Evidence witness(Action action, double distance, boolean lineOfSight, boolean lowLight, double wallOcclusion) {
        if (seesDetail(distance, lineOfSight, lowLight)) return Evidence.SIGHT;
        if (hears(action, distance, wallOcclusion)) return Evidence.SOUND;
        return Evidence.NONE;
    }

    enum Evidence { NONE, SOUND, SIGHT;
        boolean knowsItem() { return this == SIGHT; }
        boolean any() { return this != NONE; }
    }
}
