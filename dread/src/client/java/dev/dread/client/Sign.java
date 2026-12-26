package dev.dread.client;

import dev.dread.DreadSounds;
import dev.dread.client.api.DreadLook;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** The sound that is his: when you see him, for the first time in a while, you hear it. After a few days you will know it before you find him. */
final class Sign {
    private static int quiet;

    private Sign() {}

    static void tick(Minecraft mc) {
        if (quiet > 0) quiet--;
        if (mc.player == null || quiet > 0 || Stare.active()) return;
        for (int id : DreadLook.forms().keySet()) {
            Entity e = mc.level.getEntity(id);
            if (e == null || e.distanceToSqr(mc.player) > 70 * 70) continue;
            Vec3 to = e.getEyePosition().subtract(mc.player.getEyePosition()).normalize();
            if (mc.player.getViewVector(1.0F).dot(to) < Math.cos(Math.toRadians(14)) || !mc.player.hasLineOfSight(e)) continue;
            DreadSoundPlayer.head(DreadSounds.SIGN, 1.0F, 0.75F);
            quiet = 20 * 75;
            return;
        }
    }
}
