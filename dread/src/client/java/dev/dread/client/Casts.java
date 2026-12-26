package dev.dread.client;

import dev.dread.Casting;
import dev.dread.DreadSounds;
import dev.dread.Script;
import dev.dread.api.Command;
import dev.dread.api.Dread;
import dev.dread.api.Form;
import dev.dread.client.api.DreadAnimations;
import dev.dread.client.api.DreadLook;
import dev.dread.net.DreadPayload;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** The commands being written right now, by anybody near enough to see. The server decides how they end; this shows it. */
public final class Casts {
    private static final Map<Integer, Cast> CASTS = new HashMap<>();
    private static final RandomSource RANDOM = RandomSource.create();
    /** How long the letters take to go after it has run, missed or been dropped. */
    static final int AFTER = 44;

    static final class Cast {
        final int who;
        final int target;
        final Script script;
        int age;
        Casting.@Nullable End end;
        int endAge = -1;
        int lettersHeard;

        Cast(int who, int target, Script script) {
            this.who = who;
            this.target = target;
            this.script = script;
        }

        /** Ticks since it ended, or -1. */
        float since(float partial) {
            return endAge < 0 ? -1.0F : age - endAge + partial;
        }
    }

    private Casts() {}

    static @Nullable Cast of(int entityId) {
        return CASTS.get(entityId);
    }

    /** How long this one has been writing, in ticks, or -1 if they aren't. */
    public static int age(int entityId) {
        Cast c = CASTS.get(entityId);
        return c == null ? -1 : c.age;
    }

    static Iterable<Cast> all() {
        return CASTS.values();
    }

    /** The one that is aimed at this player, if any. */
    static @Nullable Cast against(int playerId) {
        for (Cast c : CASTS.values()) if (c.target == playerId) return c;
        return null;
    }

    static void begin(DreadPayload p) {
        Script script = new Script(Command.of((int) p.y()), p.name(), (long) p.x(), p.a(), p.b());
        CASTS.put(p.entity(), new Cast(p.entity(), (int) p.z(), script));
        DreadAnimations.play(p.entity(), Dread.CAST, 1.0F);
        Minecraft mc = Minecraft.getInstance();
        Entity e = mc.level == null ? null : mc.level.getEntity(p.entity());
        if (e != null && DreadLook.forms().get(p.entity()) == Form.REAL) Debris.raise(e, 18);
        DreadSoundPlayer.at(DreadSounds.COMMAND_OPEN, place(p.entity()), 0.95F + RANDOM.nextFloat() * 0.1F, 1.6F);
    }

    static void finish(int who, Casting.End end) {
        Cast c = CASTS.get(who);
        if (c == null || c.endAge >= 0) return;
        c.end = end;
        c.endAge = c.age;
        Minecraft mc = Minecraft.getInstance();
        boolean me = mc.player != null && mc.player.getId() == c.target;
        Vec3 at = place(who);
        DreadAnimations.release(who, Dread.CAST);
        Entity target = mc.level == null ? null : mc.level.getEntity(c.target);
        if (end == Casting.End.RAN && target != null) Debris.hurl(who, target.getEyePosition());
        else Debris.drop(who);
        switch (end) {
            case RAN -> {
                DreadAnimations.play(who, Dread.RUN_COMMAND, 1.0F);
                DreadSoundPlayer.at(DreadSounds.COMMAND_RUN, at, 0.95F + RANDOM.nextFloat() * 0.1F, 3.0F);
                CommandBlocks.ran(who);
                Entity e = mc.level == null ? null : mc.level.getEntity(who);
                if (e != null) Cracks.star(e.position(), 2.4F);
                if (me || mc.player != null && mc.player.position().distanceToSqr(at) < 20 * 20) {
                    Frames.impact(2);
                    DreadShake.jolt(1.0F);
                }
                if (me) {
                    if (!c.script.command.whisper.isEmpty()) Whispers.say(c.script.command.whisper.substring("whisper.".length()), 1.0F);
                    switch (c.script.command) {
                        case COPIES -> Copies.begin(who, 180);
                        case SILENCE -> Hush.silence(150);
                        case NIGHT -> Midnight.begin(20 * 45);
                        case COME, TURN -> {
                            Frames.kick(12, false);
                            Glass.crack(0.35F);
                        }
                        case BEHIND -> Frames.kick(12, false);
                        default -> { }
                    }
                }
            }
            case MISSED -> {
                DreadAnimations.play(who, Dread.WIPE, 1.0F);
                DreadSoundPlayer.at(DreadSounds.STARE_FAIL, at, 1.1F, 1.2F);
            }
            default -> { }
        }
    }

    static void tick(Minecraft mc) {
        for (Iterator<Cast> it = CASTS.values().iterator(); it.hasNext(); ) {
            Cast c = it.next();
            c.age++;
            if (c.endAge >= 0) {
                if (c.age - c.endAge > AFTER) it.remove();
                continue;
            }
            Script.Line line = c.script.line(c.age);
            if (line != null) {
                int letters = line.letters(c.age);
                if (letters < c.lettersHeard) c.lettersHeard = 0;
                if (letters > c.lettersHeard && c.age <= line.typed()) {
                    // Not every letter is heard: chalk doesn't click like a keyboard.
                    if (line.text().charAt(letters - 1) != ' ' && RANDOM.nextFloat() < 0.7F) {
                        DreadSoundPlayer.at(DreadSounds.COMMAND_WRITE, place(c.who), 0.85F + RANDOM.nextFloat() * 0.3F, 1.3F + RANDOM.nextFloat() * 0.5F);
                    }
                    c.lettersHeard = letters;
                }
                if (c.age == line.wiped()) {
                    c.lettersHeard = 0;
                    DreadAnimations.play(c.who, Dread.WIPE, 1.0F);
                    DreadSoundPlayer.at(DreadSounds.COMMAND_WIPE, place(c.who), 0.9F + RANDOM.nextFloat() * 0.2F, 1.8F);
                    if (mc.player != null && mc.player.getId() == c.target && RANDOM.nextFloat() < 0.55F) Whispers.any("mind", Whispers.MIND, 0.9F);
                }
            }
            if (c.script.runs < 0 && c.age >= c.script.length) {
                Debris.drop(c.who);
                DreadAnimations.release(c.who, Dread.CAST);
                it.remove();
            } else if (c.age > c.script.length + 60) {
                // The server never said how it ended (he is gone, or too far away).
                DreadAnimations.release(c.who, Dread.CAST);
                it.remove();
            }
        }
    }

    static void reset() {
        CASTS.clear();
    }

    private static Vec3 place(int who) {
        Vec3 block = CommandBlocks.where(who);
        if (block != null) return block;
        Minecraft mc = Minecraft.getInstance();
        Entity e = mc.level == null ? null : mc.level.getEntity(who);
        return e != null ? e.getEyePosition() : mc.player != null ? mc.player.getEyePosition() : Vec3.ZERO;
    }
}
