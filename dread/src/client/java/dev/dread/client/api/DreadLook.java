package dev.dread.client.api;

import dev.dread.api.Form;
import dev.dread.client.Behind;
import dev.dread.client.Giants;
import dev.dread.client.ShaderPacks;
import dev.dread.client.Stare;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * How an entity should look right now, for its renderer. A renderer that supports Dread says what he is every frame with
 * {@link #form}, reads the rest in extractRenderState and draws accordingly:
 * <ul>
 *   <li>{@link #unravel}: 0 whole, 1 come apart (going, coming, or one of his copies): draw him with {@link DreadBody};</li>
 *   <li>{@link #shadow}: 0 normal, 1 his dark shadow form (body near black, eyes burning, smoke coming off him);</li>
 *   <li>{@link #silhouette}: true while Dread draws him alone over the blinding white: draw the body pure black;</li>
 *   <li>{@link #copying}: true while Dread draws one of his copies: leave out names and words;</li>
 *   <li>{@link #size}: how much bigger than he is he should be drawn;</li>
 *   <li>{@link #behind}: where he was a moment ago, for a ghost's echoes.</li>
 * </ul>
 */
public final class DreadLook {
    private static final Map<Integer, Integer> SHADOW_TICKS = new HashMap<>();
    private static final Map<Integer, Float> SHADOW = new HashMap<>();
    private static final Map<Integer, Form> FORMS = new HashMap<>();
    private static final Map<Integer, Vec3[]> WAS = new HashMap<>();
    private static final Map<Integer, Float> LIFT = new HashMap<>();
    private static boolean silhouettePass;
    private static boolean copyPass;
    private static float copyUnravel;
    private static final RandomSource RANDOM = RandomSource.create();

    private DreadLook() {}

    /** From his renderer, every frame: what he is. {@link Form#REAL} gets a command block. */
    public static void form(int entityId, Form form) {
        FORMS.put(entityId, form);
    }

    /** True while a shader pack is drawing the shadows and not the picture: a ghost should leave itself out. */
    public static boolean shadows() {
        return ShaderPacks.drawingShadows();
    }

    /** True while a shader pack draws the world: its light is not the game's. */
    public static boolean shaderPack() {
        return ShaderPacks.on();
    }

    /** Tell Dread how far above his feet's real place you draw him (a ghost hangs in the air), so his eyes burn where they are. */
    public static void lift(int entityId, float blocks) {
        LIFT.put(entityId, blocks);
    }

    public static float lift(int entityId) {
        return LIFT.getOrDefault(entityId, 0.0F);
    }

    public static Map<Integer, Form> forms() {
        return FORMS;
    }

    /** How far he has come apart, 0 to 1. */
    public static float unravel(int entityId, float ageInTicks) {
        if (copyPass) return copyUnravel;
        if (Behind.hides(entityId)) return 1.0F;
        String shot = DreadAnimations.shot(entityId);
        if (shot == null) return 0.0F;
        float t = DreadAnimations.shotSeconds(entityId, ageInTicks);
        if (shot.equals("vanish")) return Mth.clamp(t / 1.15F, 0.0F, 1.0F);
        // The first moment of it he is still sliding over from where he was: not there yet.
        if (shot.equals("arrive")) return 1.0F - Mth.clamp((t - 0.15F) / 0.7F, 0.0F, 1.0F);
        return 0.0F;
    }

    /** How many times his own size he is right now: 1, or far more. */
    public static float size(int entityId, float partial) {
        return copyPass ? 1.0F : Giants.size(entityId, partial);
    }

    /** Dread's own: the next draws are a copy of him, this far come apart. */
    public static void copyPass(boolean on, float unravel) {
        copyPass = on;
        copyUnravel = unravel;
    }

    public static boolean copying() {
        return copyPass;
    }

    /** Where he was this many ticks ago (up to 12), as an offset from where he is now. */
    public static Vec3 behind(int entityId, Vec3 now, int ticks) {
        Vec3[] was = WAS.get(entityId);
        if (was == null) return Vec3.ZERO;
        Vec3 then = was[Mth.clamp(ticks, 0, was.length - 1)];
        return then == null || then.distanceToSqr(now) > 9.0 ? Vec3.ZERO : then.subtract(now);
    }

    /** From the server: shadow form for this many ticks (0 lets it go). */
    public static void setShadow(int entityId, int ticks) {
        if (ticks <= 0) SHADOW_TICKS.remove(entityId);
        else SHADOW_TICKS.put(entityId, ticks);
    }

    public static float shadow(int entityId) {
        if (silhouettePass) return 1.0F;
        return Math.max(SHADOW.getOrDefault(entityId, 0.0F), Stare.shadowFor(entityId));
    }

    public static boolean silhouette() {
        return silhouettePass;
    }

    /** Only Dread sets this, around the silhouette draw. */
    public static void silhouettePass(boolean on) {
        silhouettePass = on;
    }

    public static void tick(Minecraft mc) {
        if (mc.level == null) {
            SHADOW_TICKS.clear();
            SHADOW.clear();
            FORMS.clear();
            WAS.clear();
            LIFT.clear();
            return;
        }
        FORMS.keySet().removeIf(id -> mc.level.getEntity(id) == null);
        LIFT.keySet().removeIf(id -> !FORMS.containsKey(id));
        WAS.keySet().removeIf(id -> !FORMS.containsKey(id));
        for (Integer id : FORMS.keySet()) {
            Vec3[] was = WAS.computeIfAbsent(id, k -> new Vec3[13]);
            System.arraycopy(was, 0, was, 1, was.length - 1);
            was[0] = mc.level.getEntity(id).position();
        }
        SHADOW_TICKS.replaceAll((id, t) -> t - 1);
        SHADOW_TICKS.values().removeIf(t -> t <= 0);
        for (Integer id : SHADOW_TICKS.keySet()) SHADOW.putIfAbsent(id, 0.0F);
        SHADOW.replaceAll((id, v) -> Mth.clamp(v + (SHADOW_TICKS.containsKey(id) ? 0.08F : -0.05F), 0.0F, 1.0F));
        SHADOW.values().removeIf(v -> v <= 0.0F);
        // The shadow form smokes: dark ash peels off him and drifts up.
        if (mc.isPaused()) return;
        for (Entity e : mc.level.entitiesForRendering()) {
            float s = shadow(e.getId());
            if (s < 0.3F || RANDOM.nextFloat() > s * 0.6F) continue;
            // From the edge of his outline, not in front of it, so the smoke frames him instead of hiding him.
            double angle = RANDOM.nextDouble() * Math.PI * 2;
            double r = e.getBbWidth() * 0.55;
            double x = e.getX() + Math.cos(angle) * r;
            double y = e.getY() + RANDOM.nextDouble() * e.getBbHeight() * 1.05;
            double z = e.getZ() + Math.sin(angle) * r;
            mc.level.addParticle(ParticleTypes.SMOKE, x, y, z, Math.cos(angle) * 0.01, 0.015 + RANDOM.nextDouble() * 0.02, Math.sin(angle) * 0.01);
        }
    }
}
