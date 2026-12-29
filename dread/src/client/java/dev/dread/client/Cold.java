package dev.dread.client;

import dev.dread.DreadSounds;
import dev.dread.api.Form;
import dev.dread.client.api.DreadLook;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * What he does to the air. Where the ghost of him goes it is cold: a mist lies round his feet and trails after him, and as
 * he comes close, frost grows in from the edges of what you see. Where all of him is, it isn't cold; the ash of
 * something burnt hangs in the air and falls upward.
 */
public final class Cold {
    private static final RandomSource RANDOM = RandomSource.create();
    private static float frost, frostO;
    private static int crackleIn;

    private Cold() {}

    /** How far the frost has come in, 0 to 1. */
    public static float frost(float partial) {
        return Mth.lerp(partial, frostO, frost);
    }

    /** All at once, this far in. */
    static void breath(float much) {
        frost = Math.max(frost, much);
    }

    public static void reset() {
        frost = 0.0F;
        frostO = 0.0F;
    }

    static void tick(Minecraft mc) {
        frostO = frost;
        float want = 0.0F;
        boolean out = false;
        if (mc.player != null) {
            for (var entry : DreadLook.forms().entrySet()) {
                Entity e = mc.level.getEntity(entry.getKey());
                if (e == null) continue;
                double far = e.distanceTo(mc.player);
                if (entry.getValue() == Form.GHOST) {
                    want = Math.max(want, Mth.clamp((float) (15.0 - far) / 11.0F, 0.0F, 1.0F));
                    if (far < 64 && e.tickCount % 3 == 0) breathe(e);
                } else if (entry.getValue() == Form.REAL && far < 34) {
                    out = true;
                }
            }
        }
        // Behind you he leaves you enough to see his shadow by.
        if (Behind.there()) want = Math.min(want, 0.45F);
        // It comes slowly, and it goes more slowly.
        frost += Mth.clamp(want - frost, -0.008F, 0.022F);
        if (frost > 0.12F && want >= frost - 0.02F && --crackleIn <= 0) {
            DreadSoundPlayer.head(DreadSounds.FROST, 0.9F + RANDOM.nextFloat() * 0.2F, 0.25F + 0.45F * frost);
            crackleIn = 34 + RANDOM.nextInt(50);
        }
        if (out) ash(mc);
    }

    private static void breathe(Entity e) {
        double a = RANDOM.nextDouble() * Math.PI * 2, r = RANDOM.nextDouble() * 1.3;
        Vec3 at = e.position().add(Math.cos(a) * r, 0.05 + RANDOM.nextDouble() * 0.22, Math.sin(a) * r);
        Fumes.mist(at, new Vec3(Math.cos(a) * 0.03, 0, Math.sin(a) * 0.03), 0.9F + RANDOM.nextFloat() * 0.9F, 60 + RANDOM.nextInt(50));
    }

    private static void ash(Minecraft mc) {
        for (int i = 0; i < 3; i++) {
            Vec3 at = mc.player.position().add((RANDOM.nextDouble() - 0.5) * 22, RANDOM.nextDouble() * 5 - 0.5, (RANDOM.nextDouble() - 0.5) * 22);
            if (at.distanceToSqr(mc.player.getEyePosition()) > 9.0 && mc.level.getBlockState(net.minecraft.core.BlockPos.containing(at)).isAir()) {
                Ash.add(at, new Vec3((RANDOM.nextDouble() - 0.5) * 0.02, 0.008 + RANDOM.nextDouble() * 0.02, (RANDOM.nextDouble() - 0.5) * 0.02), 50 + RANDOM.nextInt(50));
            }
        }
    }
}
