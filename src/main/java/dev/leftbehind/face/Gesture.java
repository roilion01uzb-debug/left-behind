package dev.leftbehind.face;

/** Things Steve does with his body instead of, or as well as, saying something. Each plays once, over a second or two. */
public enum Gesture {
    WAVE(40),
    NOD(18),
    /** Two small nods: "yeah, yeah". */
    NOD_TWICE(26),
    SHAKE_HEAD(24),
    SHRUG(30),
    /** Points ahead of him, where his head is turned. */
    POINT(36),
    /** Waves you over: "come on". */
    BECKON(40),
    LAUGH(44),
    /** One quiet breath of a laugh. */
    CHUCKLE(22),
    FACEPALM(50),
    /** Hand to chin, head on one side. */
    THINK(70),
    /** Rubs the back of his head. Embarrassed, or doesn't know. */
    SCRATCH_HEAD(46),
    /** Arms crossed for a while. Not having it. */
    CROSS_ARMS(90),
    /** Hands on hips. */
    HANDS_ON_HIPS(70),
    /** Both arms up. */
    CHEER(36),
    /** Jumps back a little, arms up in front. */
    FLINCH(14),
    /** Shoulders rise and fall. */
    SIGH(34),
    /** Looks down at what's in his hand, turns it. */
    LOOK_AT_HAND(50),
    /** Leans in to look at something you are holding. */
    LEAN_IN(40),
    /** Crouches twice, the way players say hello. */
    CROUCH_BACK(24),
    /** Two small claps. */
    CLAP(28),
    /** Stretches, arms up and back. */
    STRETCH(56),
    /** Looks back over his shoulder. */
    GLANCE_BACK(40),
    /** A small step back with the hands up, palms out: "whoa, not me". */
    HANDS_UP(34);

    /** How long it plays, in ticks. */
    public final int ticks;

    Gesture(int ticks) {
        this.ticks = ticks;
    }

    private static final Gesture[] VALUES = values();

    public static Gesture byId(int id) {
        return id < 0 || id >= VALUES.length ? null : VALUES[id];
    }

    public static Gesture byName(String name) {
        for (Gesture g : VALUES) {
            if (g.name().equalsIgnoreCase(name.replace(' ', '_').replace('-', '_'))) return g;
        }
        return null;
    }
}
