package dev.dread;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;

/** Dread's sounds. The files are made by dread/tools/make_sounds.py (synthesised, no samples). */
public final class DreadSounds {
    /** A daunting low swell that builds under the stare. */
    public static final SoundEvent STARE_DRONE = register("stare.drone");
    /** His screech: a torn, metallic shriek that bends down in pitch. */
    public static final SoundEvent STARE_SCREECH = register("stare.screech");
    /** The cut to black at the end of the stare: a deep thump and a ringing in the ears. */
    public static final SoundEvent STARE_CUT = register("stare.cut");
    /** A heartbeat in your own head, two beats. */
    public static final SoundEvent HEARTBEAT = register("heartbeat");
    /** A lightning strike right beside you: the crack, then the rolling boom. */
    public static final SoundEvent BOLT_CRACK = register("bolt.crack");
    /** Something breathing in the dark, slow. */
    public static final SoundEvent PRESENCE_BREATH = register("presence.breath");
    /** A held low hum from somewhere ahead (loops). */
    public static final SoundEvent PRESENCE_HUM = register("presence.hum");
    /** The picture skips: a short digital stutter. */
    public static final SoundEvent FRAMES_GLITCH = register("frames.glitch");
    /** Gone: air pulled backwards into nothing. */
    public static final SoundEvent VANISH = register("vanish");

    private DreadSounds() {}

    private static SoundEvent register(String name) {
        Identifier id = Identifier.fromNamespaceAndPath(DreadMod.MOD_ID, name);
        return Registry.register(BuiltInRegistries.SOUND_EVENT, id, SoundEvent.createVariableRangeEvent(id));
    }

    public static void init() {}
}
