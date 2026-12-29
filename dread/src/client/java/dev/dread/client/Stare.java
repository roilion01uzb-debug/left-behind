package dev.dread.client;

import dev.dread.DreadSounds;
import dev.dread.api.Command;
import dev.dread.api.Dread;
import dev.dread.api.Form;
import dev.dread.client.api.DreadAnimations;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * The death stare, as one timeline over its length (p goes 0 to 1):
 * <ol>
 *   <li>0 to 0.2, the lock: cellos swell, the world drains and narrows, and he sinks into his shadow form. Look him in the
 *       face and your eyes are drawn there from then on; don't, and all of it stays at the edge of what you see;</li>
 *   <li>0.2: his screech, and the first strike. Lightning hits around him, each strike blinding the whole screen white
 *       except his black, smoking shape and his eyes; and each one leaves him standing closer. If it is all of him, each strike also leaves one more piece of the
 *       command standing there: /kill, and your name;</li>
 *   <li>0.84: everything goes dark except the words, and his eyes, which grow as the view closes in;</li>
 *   <li>0.95: it runs. The server looks at where you are looking (see Casting): caught, and it cuts to black; turned
 *       away, or something solid between you, and it finds nobody.</li>
 * </ol>
 * Turning away works while it lasts, too: the further you get your eyes off him, the more the world comes back.
 */
public final class Stare {
    private static final float[] STRIKES = {0.2F, 0.34F, 0.46F, 0.57F, 0.67F, 0.8F};
    private static final float[] GHOST_STRIKES = {0.25F, 0.5F, 0.75F};
    /** The strike that writes the last letter: from then on it stands there whole. */
    private static final int WRITTEN_BY = 5;
    private static final RandomSource RANDOM = RandomSource.create();

    private static int entityId = -1;
    private static int length;
    private static int age = -1;
    private static int nextStrike;
    private static Form form = Form.REAL;
    private static String text = "";
    /** Ticks since the last blinding flash (a large number when none). */
    private static int sinceFlash = 999;
    private static int afterTicks;
    /** Where the stare was, in ticks, when the view was last pulled: the pull keeps the stare's own time, however fast frames come. */
    private static float lastPull = -1.0F;
    /** How much he has you: 1 while you look at him, falling as you turn away. */
    private static float held = 1.0F;
    private static float heldO = 1.0F;
    /** You looked him in the face yourself. Before that nothing pulls at your eyes, and it can't catch you. */
    private static boolean met;
    private static int looking;
    /** How much of it you get from the corner of your eye. */
    private static final float ASIDE = 0.45F;
    /** It ran, and this is how: ticks since, and whether you were still looking. */
    private static int sinceEnd = 999;
    private static boolean caught;

    private Stare() {}

    public static void start(int entity, int ticks, Form who, String playerName) {
        Minecraft mc = Minecraft.getInstance();
        entityId = entity;
        length = Math.max(20, ticks);
        form = who;
        text = Command.KILL.text(playerName);
        age = 0;
        nextStrike = 0;
        sinceFlash = 999;
        afterTicks = 0;
        sinceEnd = 999;
        lastPull = -1.0F;
        met = false;
        looking = 0;
        held = ASIDE;
        heldO = ASIDE;
        DreadSoundPlayer.head(DreadSounds.STARE_DRONE, form == Form.GHOST ? 0.92F : 1.0F, form == Form.GHOST ? 0.7F : 1.0F);
        DreadSoundPlayer.head(DreadSounds.HEARTBEAT, 1.0F, 0.8F);
        if (mc.level != null) DreadAnimations.play(entity, "stare", 1.0F);
    }

    /** From the server: it ran. */
    public static void end(boolean gotYou) {
        if (age < 0) return;
        caught = gotYou;
        sinceEnd = 0;
        int id = entityId;
        Minecraft.getInstance().getSoundManager().stop(DreadSounds.STARE_DRONE.location(), null);
        if (gotYou) {
            DreadSoundPlayer.head(DreadSounds.STARE_CUT, 1.0F, form == Form.GHOST ? 0.7F : 1.0F);
            Glass.crack(form == Form.GHOST ? 0.7F : 1.0F);
            if (form != Form.GHOST) Whispers.say("command_9", 1.0F);
            afterTicks = 12;
        } else {
            DreadSoundPlayer.head(DreadSounds.STARE_FAIL, 1.0F, 0.9F);
        }
        age = -1;
        sinceFlash = 999;
        DreadAnimations.release(id, "stare");
        entityId = -1;
    }

    public static void stop() {
        if (entityId >= 0) DreadAnimations.release(entityId, "stare");
        entityId = -1;
        age = -1;
        afterTicks = 0;
        sinceFlash = 999;
        sinceEnd = 999;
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
    }

    public static void tick(Minecraft mc) {
        sinceFlash++;
        if (sinceEnd < 999) sinceEnd++;
        if (afterTicks > 0) afterTicks--;
        if (age < 0) return;
        if (mc.level == null || mc.player == null) {
            stop();
            return;
        }
        age++;
        Entity who = mc.level.getEntity(entityId);
        heldO = held;
        boolean sees = who != null && mc.player.hasLineOfSight(who);
        looking = sees && mc.player.distanceToSqr(who) < Dread.MEETS_WITHIN * Dread.MEETS_WITHIN && angle(mc.player, who, 1.0F) < Dread.MEETS ? looking + 1 : 0;
        if (looking >= Dread.MEETS_FOR) met = true;
        float to = !sees || angle(mc.player, who, 1.0F) >= 40.0F ? 0.15F : met ? 1.0F : ASIDE;
        held = to > held ? Math.min(to, held + 0.12F) : Math.max(to, held - 0.1F);
        float p = progress(0.0F);
        float[] strikes = form == Form.GHOST ? GHOST_STRIKES : STRIKES;
        if (nextStrike == 0 && p >= strikes[0]) DreadSoundPlayer.head(DreadSounds.STARE_SCREECH, form == Form.GHOST ? 0.85F : 1.0F, form == Form.GHOST ? 0.6F : 0.9F);
        while (nextStrike < strikes.length && p >= strikes[nextStrike]) {
            Vec3 center = who != null ? who.position() : mc.player.position().add(mc.player.getLookAngle().scale(8));
            double radius = nextStrike >= 4 ? 1.5 + RANDOM.nextDouble() * 1.5 : 3.0 + RANDOM.nextDouble() * 6.0;
            double angle = RANDOM.nextDouble() * Math.PI * 2;
            Vec3 at = center.add(Math.cos(angle) * radius, 0, Math.sin(angle) * radius);
            at = new Vec3(at.x, ground(mc, at), at.z);
            Bolts.strike(at, true);
            if (nextStrike % 2 == 1) DreadSoundPlayer.head(DreadSounds.HEARTBEAT, 1.1F, 0.9F);
            nextStrike++;
        }
        // Now and then you see him twice.
        if (p > 0.2F && p < 0.84F && RANDOM.nextFloat() < 0.03F) Frames.kick(8 + RANDOM.nextInt(8), true);
        // The server never said how it ended: he is gone.
        if (age >= length + 20) stop();
    }

    private static float angle(LocalPlayer player, Entity who, float partial) {
        Vec3 to = who.getEyePosition(partial).subtract(player.getEyePosition(partial)).normalize();
        return (float) Math.toDegrees(Math.acos(Mth.clamp(player.getViewVector(partial).dot(to), -1.0, 1.0)));
    }

    /** How much he has you, 0.15 to 1. */
    public static float held(float partial) {
        return Mth.lerp(partial, heldO, held);
    }

    /** The words in the white, as far as they are written, or "" (a ghost writes nothing). */
    public static String words() {
        if (form == Form.GHOST) return "";
        if (sinceEnd < 50 && !caught) return text;
        if (age < 0 || nextStrike == 0) return "";
        return text.substring(0, Math.min(text.length(), Mth.ceil(text.length() * nextStrike / (float) WRITTEN_BY)));
    }

    /** Ticks since it found nobody, or -1. */
    public static float missed(float partial) {
        return sinceEnd < 50 && !caught ? sinceEnd + partial : -1.0F;
    }

    /** Ticks since the last strike, for the words it wrote. */
    public static float sinceStrike(float partial) {
        return sinceFlash + partial;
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
        float fadeOut = age < 0 ? 1.0F : 1.0F - smooth(0.84F, 0.87F, progress(partial));
        return rawWhite(partial) * fadeOut * (form == Form.GHOST ? 0.8F : 1.0F) * (0.3F + 0.7F * held(partial));
    }

    /** How much of the storm behind him is lit, 0 to 1. It fades after the white does. */
    public static float storm(float partial) {
        if (age < 0) return 0.0F;
        float t = sinceFlash + partial, fadeOut = 1.0F - smooth(0.84F, 0.87F, progress(partial));
        float lit = DreadConfig.reduceFlashing ? 0.6F * smooth(0.0F, 6.0F, t) * (1.0F - smooth(8.0F, 30.0F, t)) : t < 5.0F ? 1.0F : (float) Math.exp(-(t - 5.0F) / 8.0F) * (0.88F + 0.12F * Mth.sin(t * 2.3F));
        return lit * fadeOut * held(partial);
    }

    /** Which strike this is, from 1. */
    public static int strikes() {
        return nextStrike;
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
        return (0.5F * smooth(0.0F, 0.2F, p) + 0.5F * smooth(0.82F, 0.86F, p)) * (0.35F + 0.65F * held(partial)) * (form == Form.GHOST ? 0.85F : 1.0F);
    }

    /** True while he is drawn alone on top of everything: from the first strike on, for as long as you look. */
    public static boolean silhouette(float partial) {
        return age >= 0 && nextStrike > 0 && held(partial) > 0.5F;
    }

    /** How much nearer than he is he seems to stand, 0 (where he is) to 1 (right in front of you). It only grows with a strike. */
    public static float nearness(float partial) {
        if (age < 0) return 0.0F;
        int all = form == Form.GHOST ? GHOST_STRIKES.length : STRIKES.length;
        float near = 0.8F * (nextStrike - 1) / (all - 1) + 0.2F * smooth(0.84F, 0.95F, progress(partial));
        return Mth.clamp(near, 0.0F, 1.0F) * (form == Form.GHOST ? 0.6F : 1.0F) * held(partial);
    }

    /** Field of view multiplier: the view closes in on him. */
    public static float fov(float partial) {
        if (age < 0) return 1.0F;
        float p = progress(partial);
        return 1.0F - (0.2F * smooth(0.0F, 0.84F, p) + 0.35F * smooth(0.84F, 0.96F, p)) * held(partial);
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
        return smooth(0.0F, 0.25F, progress(partial)) * held(partial);
    }

    public static float shadowFor(int id) {
        if (age < 0 || id != entityId) return 0.0F;
        return smooth(0.0F, 0.15F, progress(0.0F));
    }

    /**
     * Each frame, before the camera follows the player: draw the player's eyes to his. It pulls no faster than a player
     * can turn away, and once you have your back half turned it lets go of you.
     */
    public static void pull(LocalPlayer player, float partial) {
        float now = age + partial;
        float dt = lastPull < 0.0F ? 0.0F : Mth.clamp((now - lastPull) / 20.0F, 0.0F, 0.5F);
        lastPull = now;
        if (age < 0 || !met || !DreadConfig.cameraPull || player.level() == null) return;
        Entity who = player.level().getEntity(entityId);
        if (who == null) return;
        Vec3 eye = player.getEyePosition(partial);
        Vec3 target = who.getEyePosition(partial);
        Vec3 d = target.subtract(eye);
        float wantYaw = (float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90.0F;
        float wantPitch = (float) -(Mth.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z)) * Mth.RAD_TO_DEG);
        float off = angle(player, who, partial);
        float strength = smooth(0.0F, 0.25F, progress(partial)) * (1.0F - smooth(48.0F, 72.0F, off)) * (form == Form.GHOST ? 0.6F : 1.0F);
        // The nearer to his face, the gentler, so it settles instead of snapping; never more than 50 degrees a second.
        float step = Math.min(off * (1.0F - (float) Math.exp(-3.0F * strength * dt)), 50.0F * strength * dt);
        float k = off < 0.01F ? 0.0F : Math.min(1.0F, step / off);
        float yaw = player.getYRot() + Mth.wrapDegrees(wantYaw - player.getYRot()) * k;
        float pitch = player.getXRot() + (wantPitch - player.getXRot()) * k;
        player.setYRot(yaw);
        player.setXRot(Mth.clamp(pitch, -90.0F, 90.0F));
        player.yRotO = player.getYRot();
        player.xRotO = player.getXRot();
    }
}
