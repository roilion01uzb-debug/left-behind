package dev.dread.client;

import dev.dread.DreadSounds;
import dev.dread.api.Form;
import dev.dread.client.api.DreadLook;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Something unseen is near. The edges darken toward where it is, and from there comes what an empty house sounds like
 * when it isn't: wind finding its way in, and at long, uneven intervals a door, a chair, a string, one step right behind
 * you, one low note somebody is holding a long way off, a knock from under the ground, and then something said. Mostly it is quiet. The picture
 * slips now and then. Strong enough, in a dark place, the darkness looks back: two eyes open where it
 * stands, and close the moment you look straight at them.
 */
public final class Presence {
    private static final RandomSource RANDOM = RandomSource.create();
    private static float target;
    private static float level;
    private static @Nullable Vec3 from;
    private static int sinceHeard = 999;
    /** Until the next small thing happens, and until the next thing is said. */
    private static int soundIn = 160;
    private static int whisperIn = 500;
    private static DreadSoundPlayer.@Nullable Loop hum;

    /** The eyes in the dark. */
    private static @Nullable Vec3 eyes;
    private static int eyesAge;
    private static int lookedAt;
    private static int eyesCooldown;
    private static float eyesOpen;

    private Presence() {}

    public static void receive(float l, @Nullable Vec3 at) {
        target = l;
        if (at != null) from = at;
        else if (l <= 0) from = null;
        sinceHeard = 0;
    }

    public static void reset() {
        target = 0.0F;
        level = 0.0F;
        from = null;
        eyes = null;
        eyesOpen = 0.0F;
        if (hum != null) hum.end();
        hum = null;
    }

    public static float level() {
        return level;
    }

    public static @Nullable Vec3 from() {
        return from;
    }

    public static @Nullable Vec3 eyes() {
        return eyes;
    }

    public static float eyesOpen() {
        return eyesOpen;
    }

    public static int eyesAge() {
        return eyesAge;
    }

    public static void tick(Minecraft mc) {
        if (mc.level == null || mc.player == null) {
            reset();
            return;
        }
        if (++sinceHeard > 40) target = 0.0F;
        level += (target - level) * 0.04F;
        if (level < 0.004F && target == 0.0F) level = 0.0F;
        Vec3 src = from != null ? from : mc.player.getEyePosition().add(mc.player.getLookAngle().scale(-6));

        // The bed: starts when it's near, follows where it is, fades out when it's gone.
        if (level > 0.05F) {
            if (hum == null || hum.isStopped()) {
                hum = new DreadSoundPlayer.Loop(DreadSounds.PRESENCE_BED, src);
                DreadSoundPlayer.play(hum);
            }
            hum.set(level * 0.9F, src);
        } else if (hum != null) {
            hum.end();
            hum = null;
        }
        if (level > 0.2F && !Stare.active() && --soundIn <= 0) {
            float r = RANDOM.nextFloat();
            Vec3 me = mc.player.getEyePosition();
            if (r < 0.5F) DreadSoundPlayer.at(DreadSounds.PRESENCE_FAR, away(me, src, 9 + RANDOM.nextInt(6)), 0.9F + RANDOM.nextFloat() * 0.15F, 0.9F + level);
            else if (r < 0.72F) DreadSoundPlayer.at(DreadSounds.PRESENCE_NEAR, behind(mc, 1.6), 0.92F + RANDOM.nextFloat() * 0.12F, 0.5F + level * 0.4F);
            else if (r < 0.86F) DreadSoundPlayer.at(DreadSounds.PRESENCE_CHANT, away(me, src, 10), 0.94F + RANDOM.nextFloat() * 0.08F, 0.8F + level * 0.7F);
            // From under your feet: whatever he is locked in, he is knocking on it.
            else DreadSoundPlayer.at(DreadSounds.PRESENCE_KNOCK, mc.player.position().add((RANDOM.nextDouble() - 0.5) * 6, -5, (RANDOM.nextDouble() - 0.5) * 6), 0.92F + RANDOM.nextFloat() * 0.12F, 1.1F + level * 0.6F);
            // The nearer it is, the sooner; but never like a clock.
            soundIn = Math.round((170 + RANDOM.nextInt(420)) * (1.35F - level * 0.75F));
        }
        if (level > 0.3F && !Stare.active() && --whisperIn <= 0) {
            boolean ghost = !DreadLook.forms().containsValue(Form.REAL);
            if (ghost && RANDOM.nextFloat() < 0.3F) Whispers.any("ghost", Whispers.GHOST, 0.55F + level * 0.35F);
            else Whispers.any("presence", Whispers.PRESENCE, 0.55F + level * 0.35F);
            whisperIn = Math.round((620 + RANDOM.nextInt(1000)) * (1.3F - level * 0.6F));
        }
        if (level > 0.25F && RANDOM.nextFloat() < level * 0.0022F) Frames.kick(8 + RANDOM.nextInt(8), true);

        tickEyes(mc);
    }

    /** Toward where it is, but no further than you can hear. */
    private static Vec3 away(Vec3 me, Vec3 src, double far) {
        Vec3 d = src.subtract(me);
        double len = d.length();
        return len <= far ? src : me.add(d.scale(far / len));
    }

    private static Vec3 behind(Minecraft mc, double far) {
        double yaw = Math.toRadians(mc.player.getYRot() + (RANDOM.nextFloat() - 0.5F) * 90.0F);
        return mc.player.getEyePosition().add(Math.sin(yaw) * far, -0.4, -Math.cos(yaw) * far);
    }

    private static void tickEyes(Minecraft mc) {
        if (eyesCooldown > 0) eyesCooldown--;
        if (eyes == null) {
            eyesOpen = Math.max(0.0F, eyesOpen - 0.2F);
            if (level > 0.6F && from != null && eyesCooldown == 0 && RANDOM.nextFloat() < 0.02F) {
                double dist = from.distanceTo(mc.player.getEyePosition());
                BlockPos at = BlockPos.containing(from);
                int light = mc.level.getBrightness(LightLayer.BLOCK, at);
                int sky = mc.level.getBrightness(LightLayer.SKY, at) - mc.level.getSkyDarken();
                if (dist > 6 && dist < 40 && light <= 4 && sky <= 4) {
                    eyes = from;
                    eyesAge = 0;
                    lookedAt = 0;
                }
            }
            return;
        }
        eyesAge++;
        eyesOpen = Math.min(1.0F, eyesOpen + 0.1F);
        Vec3 look = mc.player.getLookAngle();
        Vec3 to = eyes.subtract(mc.player.getEyePosition()).normalize();
        boolean looking = look.dot(to) > Math.cos(Math.toRadians(7));
        lookedAt = looking ? lookedAt + 1 : Math.max(0, lookedAt - 1);
        // Hold their gaze for a second and a half, or let a minute pass, and they close.
        if (lookedAt > 30 || eyesAge > 1200 || level < 0.4F) {
            if (lookedAt > 30) {
                DreadSoundPlayer.at(DreadSounds.VANISH, eyes, 1.0F, 0.4F);
                Frames.kick(8, false);
            }
            eyes = null;
            eyesCooldown = 600;
        }
    }

    /** For tests and scripted scenes: open the eyes at a place now. */
    public static void forceEyes(Vec3 at) {
        eyes = at;
        eyesAge = 0;
        lookedAt = 0;
    }

    /** The side of the screen it is on, -1 (left) to 1 (right), and how far behind you (0 ahead, 1 behind). */
    public static float[] direction(Minecraft mc) {
        if (from == null || mc.player == null) return new float[] {0.0F, 0.0F};
        Vec3 to = from.subtract(mc.player.getEyePosition());
        double yaw = Math.toRadians(mc.player.getYRot());
        double fx = -Math.sin(yaw), fz = Math.cos(yaw);
        double rx = -fz, rz = fx;
        double len = Math.sqrt(to.x * to.x + to.z * to.z);
        if (len < 1.0E-3) return new float[] {0.0F, 0.0F};
        float side = (float) ((to.x * rx + to.z * rz) / len);
        float ahead = (float) ((to.x * fx + to.z * fz) / len);
        return new float[] {Mth.clamp(side, -1.0F, 1.0F), Mth.clamp((1.0F - ahead) * 0.5F, 0.0F, 1.0F)};
    }
}
