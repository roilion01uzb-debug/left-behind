package dev.dread.api;

/**
 * What he can write in the air. Each one is a real command, written out letter by letter where you can read it, and it
 * runs a moment after the last letter. That moment is yours: every one of them has an answer.
 */
public enum Command {
    /** Lightning, three times, each where you were standing a moment before. The ground glows first: keep moving. */
    STRIKE("/summon lightning_bolt", "whisper.command_3", true),
    /** He is behind you. Not on top of you: far enough to turn and run. */
    BEHIND("/tp @s behind %s", "whisper.command_10", false),
    /** You are in front of him. Get something solid between you and him before it runs. */
    COME("/tp %s @s", "whisper.command_4", true),
    /** You leave the ground for a few seconds. */
    LIFT("/effect give %s levitation", "whisper.command_5", true),
    /** You can't see for a few seconds. */
    DARK("/effect give %s blindness", "whisper.command_2", true),
    /** There are four of him. Only one has the command block. */
    COPIES("/summon herobrine ~ ~ ~", "whisper.command_6", false),
    /** Every sound in the world stops, except his. */
    SILENCE("/stopsound @a", "whisper.command_7", false),
    /** The torches around you go out for a while. */
    LIGHTS("/fill ~ ~ ~ air replace torch", "whisper.command_8", false),
    /** It is midnight, for you, for a while. */
    NIGHT("/time set midnight", "whisper.command_1", false),
    /** Only the death stare runs this one, but he likes to start writing it. */
    KILL("/kill %s", "whisper.command_9", true),
    /** Not his: somebody else writes this one, about him. It has to stay last, he never picks it himself. */
    DEOP("/deop Herobrine", "", false);

    private final String text;
    /** What he whispers as it runs (a sound name in assets/dread/sounds.json). */
    public final String whisper;
    /** It is aimed at you, so it needs him to see you when it runs. Hide, and it finds nobody. */
    public final boolean aimed;

    Command(String text, String whisper, boolean aimed) {
        this.text = text;
        this.whisper = whisper;
        this.aimed = aimed;
    }

    /** What stands in the air, for this player. */
    public String text(String playerName) {
        return text.formatted(playerName);
    }

    /** One of his own, for when he writes something else first. */
    public static Command his(int n) {
        return values()[Math.floorMod(n, values().length - 1)];
    }

    public static Command of(int ordinal) {
        Command[] all = values();
        return all[Math.floorMod(ordinal, all.length)];
    }
}
