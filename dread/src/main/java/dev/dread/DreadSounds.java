package dev.dread;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;

/**
 * Dread's sounds. All of them are recordings of real things (who recorded what: dread/CREDITS.md), cut and layered by
 * dread/tools/make_sounds.py. What he whispers is in sounds.json too, under "whisper.", one event for each phrase.
 */
public final class DreadSounds {
    /** The stare: a gong backwards, then two cellos holding notes that don't belong together. */
    public static final SoundEvent STARE_DRONE = register("stare.drone");
    /** His voice when he has no words: frozen piano strings, and a scream slowed down until it isn't a person's. */
    public static final SoundEvent STARE_SCREECH = register("stare.screech");
    /** He got you: a cell door. */
    public static final SoundEvent STARE_CUT = register("stare.cut");
    /** You looked away: the strings let go. */
    public static final SoundEvent STARE_FAIL = register("stare.fail");
    /** A heart (the warden's). */
    public static final SoundEvent HEARTBEAT = register("heartbeat");
    /** Lightning, recorded far too close. */
    public static final SoundEvent BOLT_CRACK = register("bolt.crack");
    /** An empty house, with wind finding its way in (loops). */
    public static final SoundEvent PRESENCE_BED = register("presence.bed");
    /** A door, a chair, a string, somewhere further in. */
    public static final SoundEvent PRESENCE_FAR = register("presence.far");
    /** Cloth, one step, a hand along the wall, right behind you. */
    public static final SoundEvent PRESENCE_NEAR = register("presence.near");
    /** Something knocks, from inside something thick. */
    public static final SoundEvent PRESENCE_KNOCK = register("presence.knock");
    /** One held note, so low and so far off that it could be the wind. It is somebody. */
    public static final SoundEvent PRESENCE_CHANT = register("presence.chant");
    /** Him: three slow notes under a bell, whenever he lets himself be seen. */
    public static final SoundEvent SIGN = register("sign");
    /** The picture slips. */
    public static final SoundEvent FRAMES = register("frames");
    /** He goes, or comes. */
    public static final SoundEvent VANISH = register("vanish");
    /** One letter, chalk on slate. */
    public static final SoundEvent COMMAND_WRITE = register("command.write");
    /** Wiped away with a palm. */
    public static final SoundEvent COMMAND_WIPE = register("command.wipe");
    /** It happens. */
    public static final SoundEvent COMMAND_RUN = register("command.run");
    /** The command block opens: stone turning. */
    public static final SoundEvent COMMAND_OPEN = register("command.open");
    /** The command block, waiting (loops). */
    public static final SoundEvent COMMAND_HUM = register("command.hum");
    /** The command block breaks. */
    public static final SoundEvent COMMAND_SHATTER = register("command.shatter");
    /** The ground comes loose round his feet. */
    public static final SoundEvent DEBRIS_RISE = register("debris.rise");
    /** And is thrown. */
    public static final SoundEvent DEBRIS_THROW = register("debris.throw");
    /** The ground splits, and the split comes toward you. */
    public static final SoundEvent CRACK_RUN = register("crack.run");
    /** And opens. */
    public static final SoundEvent CRACK_OPEN = register("crack.open");
    /** The air is torn. */
    public static final SoundEvent RIFT_OPEN = register("rift.open");
    /** And shuts. */
    public static final SoundEvent RIFT_SHUT = register("rift.shut");
    /** Something very large opens its eyes. */
    public static final SoundEvent SKY_OPEN = register("sky.open");
    /** Frost, growing. */
    public static final SoundEvent FROST = register("frost");
    /** What you see breaks. */
    public static final SoundEvent GLASS = register("glass");
    /** Your neck, turned for you. */
    public static final SoundEvent TURN = register("turn");

    private DreadSounds() {}

    private static SoundEvent register(String name) {
        Identifier id = Identifier.fromNamespaceAndPath(DreadMod.MOD_ID, name);
        return Registry.register(BuiltInRegistries.SOUND_EVENT, id, SoundEvent.createVariableRangeEvent(id));
    }

    public static void init() {}
}
