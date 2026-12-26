package dev.dread.client;

import dev.dread.DreadSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** Somebody turns your head for you. It takes half a second, it isn't gentle, and then it is yours again. */
public final class Turn {
    private static final int LENGTH = 9;
    private static int who = -1;
    private static int age;
    private static float last;

    private Turn() {}

    static void to(int entity) {
        who = entity;
        age = 0;
        last = 0.0F;
        DreadSoundPlayer.head(DreadSounds.TURN, 1.0F, 0.9F);
        DreadShake.jolt(1.4F);
    }

    static void stop() {
        who = -1;
    }

    static void tick(Minecraft mc) {
        if (who < 0) return;
        if (++age > LENGTH) stop();
    }

    /** Each frame, before the camera follows the player. */
    public static void pull(LocalPlayer player, float partial) {
        if (who < 0 || !DreadConfig.cameraPull) return;
        Entity e = player.level().getEntity(who);
        if (e == null) return;
        float now = Mth.clamp((age + partial) / LENGTH, 0.0F, 1.0F);
        float before = last, eased = now * now * (3.0F - 2.0F * now);
        last = eased;
        if (eased <= before || before >= 1.0F) return;
        // The part of what is left that belongs to this frame, so it ends exactly on him.
        float k = (eased - before) / (1.0F - before);
        Vec3 d = e.getEyePosition(partial).subtract(player.getEyePosition(partial));
        float yaw = (float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90.0F;
        float pitch = (float) -(Mth.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z)) * Mth.RAD_TO_DEG);
        player.setYRot(player.getYRot() + Mth.wrapDegrees(yaw - player.getYRot()) * k);
        player.setXRot(Mth.clamp(player.getXRot() + (pitch - player.getXRot()) * k, -90.0F, 90.0F));
        player.yRotO = player.getYRot();
        player.xRotO = player.getXRot();
    }
}
