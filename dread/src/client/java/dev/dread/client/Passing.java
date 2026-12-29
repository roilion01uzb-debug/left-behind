package dev.dread.client;

import dev.dread.DreadSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/** The ghost goes through you. For a moment what he is made of is all round you, and it takes the warmth and the light with it. */
final class Passing {
    private static final RandomSource RANDOM = RandomSource.create();
    private static float dark, darkO;
    private static int since = -1;

    private Passing() {}

    static void begin(Vec3 way) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        since = 0;
        dark = 1.0F;
        darkO = 0.6F;
        Cold.breath(0.95F);
        Frames.kick(34, false);
        DreadShake.jolt(1.6F);
        DreadSoundPlayer.head(DreadSounds.VANISH, 0.75F, 1.0F);
        DreadSoundPlayer.head(DreadSounds.FROST, 0.8F, 1.0F);
        DreadSoundPlayer.head(DreadSounds.HEARTBEAT, 0.9F, 1.0F);
        // It goes past your face, the way he is going.
        Vec3 eye = mc.player.getEyePosition(), side = new Vec3(-way.z, 0, way.x).normalize();
        for (int i = 0; i < 26; i++) {
            double a = RANDOM.nextDouble() * Math.PI * 2, r = 0.55 + RANDOM.nextDouble() * 1.0;
            Vec3 at = eye.add(way.scale(-1.2 - RANDOM.nextDouble() * 2.2)).add(side.scale(Math.cos(a) * r)).add(0, Math.sin(a) * r * 0.8 - 0.25, 0);
            Fumes.soul(at, way.scale(0.34 + RANDOM.nextDouble() * 0.3), 0.35F + RANDOM.nextFloat() * 0.55F, 16 + RANDOM.nextInt(26));
        }
    }

    /** How little you see, 0 to 1. */
    static float dark(float partial) {
        return Mth.lerp(partial, darkO, dark);
    }

    static void reset() {
        since = -1;
        dark = 0.0F;
        darkO = 0.0F;
    }

    static void tick() {
        darkO = dark;
        if (since < 0) return;
        since++;
        dark = since < 5 ? 1.0F : dark * 0.9F;
        if (since == 26 || since == 50) DreadSoundPlayer.head(DreadSounds.HEARTBEAT, 0.8F, 0.8F);
        if (since == 34) Whispers.say("ghost_11", 0.95F);
        if (dark < 0.01F && since > 50) reset();
    }
}
