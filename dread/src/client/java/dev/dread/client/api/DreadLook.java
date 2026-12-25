package dev.dread.client.api;

import dev.dread.client.Stare;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;

/**
 * How an entity should look right now, for its renderer. A renderer that supports Dread reads these in
 * extractRenderState and draws accordingly:
 * <ul>
 *   <li>{@link #shadow}: 0 normal, 1 his corrupted dark shadow form (body near black, eyes burning, edges smoking);</li>
 *   <li>{@link #silhouette}: true while Dread draws him alone over the blinding white: draw the body pure black;</li>
 *   <li>{@link #corruption}: how much the outline should jitter and smear, 0 to 1.</li>
 * </ul>
 */
public final class DreadLook {
    private static final Map<Integer, Integer> SHADOW_TICKS = new HashMap<>();
    private static final Map<Integer, Float> SHADOW = new HashMap<>();
    private static boolean silhouettePass;
    private static final RandomSource RANDOM = RandomSource.create();

    private DreadLook() {}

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

    public static float corruption(int entityId) {
        return Math.max(shadow(entityId) * 0.6F, Stare.corruptionFor(entityId));
    }

    /** Only Dread sets this, around the silhouette draw. */
    public static void silhouettePass(boolean on) {
        silhouettePass = on;
    }

    public static void tick(Minecraft mc) {
        if (mc.level == null) {
            SHADOW_TICKS.clear();
            SHADOW.clear();
            return;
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
            if (s < 0.3F) continue;
            int count = RANDOM.nextFloat() < s ? 2 : 1;
            for (int i = 0; i < count; i++) {
                double x = e.getX() + (RANDOM.nextDouble() - 0.5) * e.getBbWidth() * 1.4;
                double y = e.getY() + RANDOM.nextDouble() * e.getBbHeight();
                double z = e.getZ() + (RANDOM.nextDouble() - 0.5) * e.getBbWidth() * 1.4;
                mc.level.addParticle(RANDOM.nextInt(3) == 0 ? ParticleTypes.LARGE_SMOKE : ParticleTypes.SQUID_INK, x, y, z,
                        0.0, 0.02 + RANDOM.nextDouble() * 0.03, 0.0);
            }
        }
    }
}
