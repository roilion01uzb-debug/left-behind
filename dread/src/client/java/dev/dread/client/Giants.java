package dev.dread.client;

import dev.dread.DreadSounds;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** Who is far bigger than he should be at the moment. He is only drawn that big: whoever draws him asks {@link dev.dread.client.api.DreadLook#size}. */
public final class Giants {
    private static final int GROWS = 34, SHRINKS = 14;
    private static final RandomSource RANDOM = RandomSource.create();
    private static final Map<Integer, Giant> GIANTS = new HashMap<>();

    private static final class Giant {
        final float size;
        int left;
        float grown, grownO;

        Giant(float size, int left) {
            this.size = size;
            this.left = left;
        }

        float at(float partial) {
            float k = Mth.lerp(partial, grownO, grown);
            return 1.0F + (size - 1.0F) * k * k * (3.0F - 2.0F * k);
        }
    }

    private Giants() {}

    static void begin(int who, int ticks, float size) {
        Minecraft mc = Minecraft.getInstance();
        Entity e = mc.level == null ? null : mc.level.getEntity(who);
        if (ticks <= 0) {
            Giant g = GIANTS.get(who);
            if (g != null) g.left = 0;
            return;
        }
        GIANTS.put(who, new Giant(size, ticks - SHRINKS));
        if (e == null) return;
        // What he stands on isn't made for this.
        DreadSoundPlayer.at(DreadSounds.CRACK_RUN, e.position(), 0.55F, 6.0F);
        DreadSoundPlayer.at(DreadSounds.DEBRIS_RISE, e.position(), 0.6F, 5.0F);
        Debris.raise(e, 26);
        Cracks.star(e.position(), 4.5F);
    }

    public static float size(int who, float partial) {
        Giant g = GIANTS.get(who);
        return g == null ? 1.0F : g.at(partial);
    }

    static void reset() {
        GIANTS.clear();
    }

    static void tick(Minecraft mc) {
        for (Iterator<Map.Entry<Integer, Giant>> it = GIANTS.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<Integer, Giant> entry = it.next();
            Giant g = entry.getValue();
            Entity e = mc.level.getEntity(entry.getKey());
            g.grownO = g.grown;
            g.grown = Mth.clamp(g.grown + (g.left-- > 0 ? 1.0F / GROWS : -1.0F / SHRINKS), 0.0F, 1.0F);
            if (e == null || g.left < 0 && g.grown <= 0.0F && g.grownO <= 0.0F) {
                it.remove();
                continue;
            }
            boolean changes = g.grown != g.grownO;
            if (!changes || mc.player == null) continue;
            float near = Mth.clamp(1.4F - e.distanceTo(mc.player) / 40.0F, 0.0F, 1.0F);
            DreadShake.jolt(0.55F * near);
            // Earth runs off him and out from under him.
            for (int i = 0; i < 2; i++) {
                double a = RANDOM.nextDouble() * Math.PI * 2, r = (0.5 + 0.5 * RANDOM.nextDouble()) * 0.45 * g.at(1.0F);
                Fumes.puff(e.position().add(Math.cos(a) * r, 0.1, Math.sin(a) * r), 0.5F + 0.16F * g.at(1.0F));
            }
        }
    }
}
