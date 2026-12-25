package dev.dread.client;

import dev.dread.DreadSounds;
import dev.dread.client.api.DreadAnimations;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * The kill-anger stare, as one timeline over its length (p goes 0 to 1):
 * <ol>
 *   <li>0 to 0.2, the lock: a daunting drone swells, your view is drawn to his face, the world dims and narrows,
 *       and he darkens into his shadow form;</li>
 *   <li>0.2: his screech, and the first strike. Lightning hits around him six times, each strike blinding the whole
 *       screen white except his black, smoking shape and his eyes; between strikes the picture tears and skips;</li>
 *   <li>0.85: everything goes dark except his eyes, which grow as the view closes in;</li>
 *   <li>0.96: a cut to black with a deep thump. The mod attacks when it returns.</li>
 * </ol>
 */
public final class Stare {
    private static final float[] STRIKES = {0.2F, 0.36F, 0.5F, 0.62F, 0.73F, 0.82F};
    private static final RandomSource RANDOM = RandomSource.create();

    private static int entityId = -1;
    private static int length;
    private static int age = -1;
    private static int nextStrike;
    /** Ticks since the last blinding flash (a large number when none). */
    private static int sinceFlash = 999;
    private static int afterTicks;
    private static long lastPullNanos;

    private Stare() {}

    public static void start(int entity, int ticks) {
        Minecraft mc = Minecraft.getInstance();
        entityId = entity;
        length = Math.max(20, ticks);
        age = 0;
        nextStrike = 0;
        sinceFlash = 999;
        afterTicks = 0;
        lastPullNanos = 0;
        DreadSoundPlayer.head(DreadSounds.STARE_DRONE, 1.0F, 1.0F);
        DreadSoundPlayer.head(DreadSounds.HEARTBEAT, 1.0F, 0.8F);
        if (mc.level != null) DreadAnimations.play(entity, "stare", 1.0F);
    }

    public static void stop() {
        if (entityId >= 0) DreadAnimations.release(entityId, "stare");
        entityId = -1;
        age = -1;
        afterTicks = 0;
        sinceFlash = 999;
    }

    public static boolean active() {
        return age >= 0;
    }

    public static int entityId() {
        return entityId;
    }

    /** A blinding flash, from a strike (also usable outside a stare). */
    public static void flash() {
        sinceFlash = 0;
        Frames.kick(6, false);
    }

    public static void tick(Minecraft mc) {
        sinceFlash++;
        if (afterTicks > 0) afterTicks--;
        if (age < 0) return;
        if (mc.level == null || mc.player == null) {
            stop();
            return;
        }
        age++;
        Entity who = mc.level.getEntity(entityId);
        float p = progress(0.0F);
        if (nextStrike == 0 && p >= STRIKES[0]) DreadSoundPlayer.head(DreadSounds.STARE_SCREECH, 1.0F, 1.0F);
        while (nextStrike < STRIKES.length && p >= STRIKES[nextStrike]) {
            Vec3 center = who != null ? who.position() : mc.player.position().add(mc.player.getLookAngle().scale(8));
            double radius = nextStrike >= 4 ? 1.5 + RANDOM.nextDouble() * 1.5 : 3.0 + RANDOM.nextDouble() * 6.0;
            double angle = RANDOM.nextDouble() * Math.PI * 2;
            Vec3 at = center.add(Math.cos(angle) * radius, 0, Math.sin(angle) * radius);
            at = new Vec3(at.x, ground(mc, at), at.z);
            Bolts.strike(at, true);
            if (nextStrike % 2 == 1) DreadSoundPlayer.head(DreadSounds.HEARTBEAT, 1.1F, 0.9F);
            nextStrike++;
        }
        // Between strikes the picture skips now and then.
        if (p > 0.2F && p < 0.85F && RANDOM.nextFloat() < 0.06F) Frames.kick(4 + RANDOM.nextInt(5), true);
        if (age == (int) (length * 0.96F)) {
            DreadSoundPlayer.head(DreadSounds.STARE_CUT, 1.0F, 1.0F);
        }
        if (age >= length) {
            int id = entityId;
            stop();
            afterTicks = 12;
            DreadAnimations.release(id, "stare");
        }
    }

    private static double ground(Minecraft mc, Vec3 at) {
        net.minecraft.core.BlockPos.MutableBlockPos pos = net.minecraft.core.BlockPos.containing(at.x, at.y + 4, at.z).mutable();
        for (int i = 0; i < 12; i++) {
            if (!mc.level.getBlockState(pos.below()).isAir()) return pos.getY();
            pos.move(0, -1, 0);
        }
        return at.y;
    }

    /** 0 to 1 through the stare. */
    public static float progress(float partial) {
        return age < 0 ? 0.0F : Mth.clamp((age + partial) / length, 0.0F, 1.0F);
    }

    private static float smooth(float a, float b, float x) {
        float t = Mth.clamp((x - a) / (b - a), 0.0F, 1.0F);
        return t * t * (3.0F - 2.0F * t);
    }

    /** How white the screen is, 0 to 1. */
    public static float white(float partial) {
        // In the last part only his eyes are left: no more white.
        float fadeOut = age < 0 ? 1.0F : 1.0F - smooth(0.85F, 0.88F, progress(partial));
        return rawWhite(partial) * fadeOut;
    }

    private static float rawWhite(float partial) {
        float t = sinceFlash + partial;
        if (DreadConfig.reduceFlashing) {
            // One slow swell and fade, never a strobe.
            float rise = smooth(0.0F, 5.0F, t);
            float fall = 1.0F - smooth(5.0F, 18.0F, t);
            return 0.45F * rise * fall;
        }
        if (t < 2.0F) return 1.0F;
        if (t < 3.0F) return 0.12F;
        if (t < 5.0F) return 1.0F;
        return (float) Math.exp(-(t - 5.0F) / 3.0F);
    }

    /** How much the world is dimmed toward black (not counting the whiteout). */
    public static float dark(float partial) {
        if (age < 0) return afterTicks > 0 ? afterTicks / 12.0F : 0.0F;
        float p = progress(partial);
        if (p >= 0.96F) return 1.0F;
        return 0.5F * smooth(0.0F, 0.2F, p) + 0.5F * smooth(0.82F, 0.87F, p);
    }

    /** True while only his eyes should show through the dark (the last part, and the strikes' silhouettes). */
    public static boolean silhouette(float partial) {
        if (age < 0) return false;
        float p = progress(partial);
        return (white(partial) > 0.04F || (p >= 0.84F && p < 0.96F));
    }

    /** Field of view multiplier: the view closes in on him. */
    public static float fov(float partial) {
        if (age < 0) return 1.0F;
        float p = progress(partial);
        return 1.0F - 0.2F * smooth(0.0F, 0.84F, p) - 0.45F * smooth(0.84F, 0.96F, p);
    }

    /** How hard the screen trembles, in degrees. */
    public static float tremble(float partial) {
        float strike = sinceFlash < 12 ? (1.0F - sinceFlash / 12.0F) * 1.8F : 0.0F;
        if (age < 0) return strike;
        return strike + 0.25F * progress(partial);
    }

    /** For the screen effect: how washed out and red-shadowed the colours are. */
    public static float grade(float partial) {
        if (age < 0) return afterTicks / 12.0F;
        return smooth(0.0F, 0.25F, progress(partial));
    }

    public static float shadowFor(int id) {
        if (age < 0 || id != entityId) return 0.0F;
        return smooth(0.0F, 0.15F, progress(0.0F));
    }

    public static float corruptionFor(int id) {
        if (age < 0 || id != entityId) return 0.0F;
        return 0.4F + 0.6F * smooth(0.2F, 0.8F, progress(0.0F));
    }

    /**
     * Each frame, before the camera follows the player: turn the player's view toward his eyes, gently at first
     * and firmly by the end. The player can fight it a little.
     */
    public static void pull(LocalPlayer player, float partial) {
        long now = System.nanoTime();
        float dt = lastPullNanos == 0 ? 0.0F : Math.min(0.1F, (now - lastPullNanos) / 1.0E9F);
        lastPullNanos = now;
        if (age < 0 || !DreadConfig.cameraPull || player.level() == null) return;
        Entity who = player.level().getEntity(entityId);
        if (who == null) return;
        Vec3 eye = player.getEyePosition(partial);
        Vec3 target = who.getEyePosition(partial);
        Vec3 d = target.subtract(eye);
        float wantYaw = (float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90.0F;
        float wantPitch = (float) -(Mth.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z)) * Mth.RAD_TO_DEG);
        float strength = smooth(0.0F, 0.25F, progress(partial)) * 5.0F;
        float k = 1.0F - (float) Math.exp(-dt * strength);
        float yaw = player.getYRot() + Mth.wrapDegrees(wantYaw - player.getYRot()) * k;
        float pitch = player.getXRot() + (wantPitch - player.getXRot()) * k;
        player.setYRot(yaw);
        player.setXRot(Mth.clamp(pitch, -90.0F, 90.0F));
        player.yRotO = player.getYRot();
        player.xRotO = player.getXRot();
    }
}
