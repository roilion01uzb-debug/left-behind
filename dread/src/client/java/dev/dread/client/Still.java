package dev.dread.client;

import dev.dread.DreadSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.TickRateManager;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * Time stands still. The ground is thrown up round you, and all of it stops on its way down: earth, dust, whatever was
 * walking, whatever was falling. The colour goes out of it and there is no sound. You can walk about in it. So can he,
 * but you never see him do it: he is just nearer.
 */
public final class Still {
    private static final RandomSource RANDOM = RandomSource.create();
    /** How long what has been thrown up flies before it stops. */
    private static final int FLIES = 9;
    private static int left, age;
    private static int who = -1;
    private static boolean frozen;
    private static float grey, greyO;

    private Still() {}

    static void begin(int entity, int ticks) {
        Minecraft mc = Minecraft.getInstance();
        if (ticks <= 0) {
            if (left > 0) left = 1;
            return;
        }
        if (mc.level == null || mc.player == null) return;
        who = entity;
        left = ticks;
        age = 0;
        DreadSoundPlayer.head(DreadSounds.SKY_OPEN, 0.7F, 0.9F);
        // Out of the ground on every side, near enough to walk up to.
        double yaw = Math.toRadians(mc.player.getYRot());
        for (int i = 0; i < 11; i++) {
            double a = yaw + (i < 7 ? (i - 3) * 0.33 : 1.3 + (i - 7) * 1.0) + (RANDOM.nextDouble() - 0.5) * 0.2, r = 3.0 + (i * 5 % 7) * 0.95;
            Vec3 at = mc.player.position().add(-Math.sin(a) * r, 0, Math.cos(a) * r);
            double top = Ground.height(mc, at, 4);
            if (Double.isNaN(top)) continue;
            at = new Vec3(at.x, top, at.z);
            Debris.burst(at, 7, 1.15 + RANDOM.nextDouble() * 0.5);
            if (i % 2 == 0) Fumes.burst(at, 0.9F + RANDOM.nextFloat() * 0.4F);
        }
    }

    /** Is everything standing still, or on its way there? */
    public static boolean active() {
        return left > 0;
    }

    /** Has it stopped? */
    public static boolean frozen() {
        return frozen;
    }

    /** Between the last tick and the next one, for everything that would hang in the air. */
    static float partial(Minecraft mc) {
        return frozen ? 1.0F : mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);
    }

    /** How grey the world is, 0 to 1. */
    static float grey(float partial) {
        return Mth.lerp(partial, greyO, grey);
    }

    static void reset() {
        left = 0;
        grey = 0.0F;
        greyO = 0.0F;
        let(Minecraft.getInstance());
    }

    /** It goes on. */
    private static void let(Minecraft mc) {
        if (!frozen) return;
        frozen = false;
        if (mc.level != null) mc.level.tickRateManager().setFrozen(false);
    }

    static void tick(Minecraft mc) {
        greyO = grey;
        grey = Mth.clamp(grey + (left > 0 && age >= FLIES ? 0.25F : -0.12F), 0.0F, 1.0F);
        if (left <= 0) return;
        age++;
        TickRateManager time = mc.level.tickRateManager();
        // If it has been stopped by a command already, it isn't his to start again.
        if (age == FLIES && time.runsNormally()) {
            time.setFrozen(true);
            frozen = true;
            Debris.clear(mc.player.getEyePosition());
            Hush.silence(left);
            DreadSoundPlayer.head(DreadSounds.RIFT_SHUT, 0.6F, 0.8F);
            DreadShake.jolt(0.8F);
        }
        if (age > FLIES && age % 24 == 12) DreadSoundPlayer.head(DreadSounds.HEARTBEAT, 0.82F, 0.75F);
        if (frozen) his(mc);
        if (--left > 0) return;
        let(mc);
        Hush.reset();
        DreadShake.jolt(1.2F);
        DreadSoundPlayer.head(DreadSounds.DEBRIS_THROW, 0.7F, 1.0F);
    }

    /** He is the only one who moves, and he doesn't slide there: he is there. */
    private static void his(Minecraft mc) {
        Entity e = mc.level.getEntity(who);
        if (e == null) return;
        Vec3 was = e.position();
        mc.level.tickNonPassenger(e);
        var to = e.getInterpolation().target();
        if (to != null) {
            e.getInterpolation().cancel();
            e.snapTo(to.position(), to.yRot(), to.xRot());
        }
        e.setOldPosAndRot();
        if (e.position().distanceToSqr(was) < 0.3) return;
        DreadSoundPlayer.at(DreadSounds.PRESENCE_KNOCK, e.position(), 0.9F + RANDOM.nextFloat() * 0.1F, 1.6F);
        DreadShake.jolt(0.5F);
        Frames.kick(5, false);
    }
}
