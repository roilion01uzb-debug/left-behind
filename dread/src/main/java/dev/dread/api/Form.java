package dev.dread.api;

/** What he is right now. A renderer passes it on with {@code DreadLook.form}, and commands and stares depend on it. */
public enum Form {
    /** Only a ghost of himself: see-through, drifting, no steps, no command block. His stare hurts, but can't kill. */
    GHOST,
    /** All of him: solid, unhurried, a command block at his hand. He can do anything, and he writes it down first. */
    REAL,
    /** Brought down to a thing with a body: solid, no command block, no commands. Still faster and cleverer than you. */
    MORTAL;

    public static Form of(int ordinal) {
        Form[] all = values();
        return ordinal < 0 || ordinal >= all.length ? REAL : all[ordinal];
    }
}
