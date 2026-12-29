package dev.dread.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.OrderedSubmitNodeCollector;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * The eyes of a ghost. Nothing in him is solid enough to hold a lamp, so there are two hollows in his face with cold light
 * smouldering in them: smoke moves through it, it is never even and never quite still, and a little of it seeps out and
 * rises. It is as see-through as he is, and from behind there is nothing.
 */
public final class GhostEyes {
    private GhostEyes() {}

    /** Where one of them is and how it is turned, from the camera. */
    public record Eye(Vector3f at, Vector3f right, Vector3f up, Vector3f out) {
        /** How much of it can be seen from here: nothing from behind. */
        float seen() {
            float f = -out.dot(at) / Math.max(1.0E-4F, at.length());
            float t = Mth.clamp((f + 0.02F) / 0.4F, 0.0F, 1.0F);
            return t * t * (3.0F - 2.0F * t);
        }
    }

    @FunctionalInterface
    public interface Place {
        /** Called when it is really drawn: the two eyes as the model stands then. */
        Eye[] find(PoseStack.Pose pose);
    }

    /** @param ticks for everything that moves by itself; everybody's a little different */
    public static void hollows(OrderedSubmitNodeCollector to, PoseStack pose, Place place, float strength) {
        Fx.draw(to, pose, Fx.matter("ghost_hollow"), (p, buffer) -> {
            for (Eye eye : place.find(p)) flat(buffer, eye, 0.004F, 0.17F, 0.0F, 0.0F, 1.0F, 1.0F, 0.0F, 0.0F, 0.0F, 0.86F * strength * eye.seen());
        });
    }

    public static void light(OrderedSubmitNodeCollector to, PoseStack pose, Place place, float ticks, float strength) {
        Fx.draw(to, pose, Fx.light("ghost_eye"), (p, buffer) -> {
            Eye[] eyes = place.find(p);
            for (int i = 0; i < eyes.length; i++) {
                float t = ticks + i * 53.0F;
                // It sinks and comes back, slowly, and never both alike.
                float burns = 0.78F + 0.16F * Mth.sin(t * 0.052F) + 0.06F * Mth.sin(t * 0.37F + 1.0F);
                float much = strength * burns * eyes[i].seen();
                float frame = t * 0.32F;
                int k = Mth.floor(frame);
                float f = frame - k;
                film(buffer, eyes[i], k, much * (1.0F - f), i == 1);
                film(buffer, eyes[i], k + 1, much * f, i == 1);
            }
        });
        // What seeps out rises like smoke, and leans the way the ghost is not going.
        Fx.draw(to, pose, Fx.light("wisp_light"), (p, buffer) -> {
            Eye[] eyes = place.find(p);
            for (int i = 0; i < eyes.length; i++) {
                Eye eye = eyes[i];
                float t = ticks * 0.42F + i * 17.0F;
                Vec3 at = new Vec3(eye.at.x + eye.out.x * 0.02F, eye.at.y + 0.13F + eye.out.y * 0.02F, eye.at.z + eye.out.z * 0.02F);
                Vec3 right = new Vec3(-at.z, 0.0, at.x).normalize().scale(0.15), up = new Vec3(0.0, 0.17, 0.0);
                Fx.frame(buffer, at, right, up, t % 36.0F, i == 1, 0.55F, 0.78F, 1.0F, 0.20F * strength * eye.seen(), LightCoordsUtil.FULL_BRIGHT, true, 0.25F);
            }
        });
    }

    private static void film(VertexConsumer to, Eye eye, int frame, float much, boolean mirrored) {
        if (much <= 0.004F) return;
        int f = Math.floorMod(frame, 36);
        float u0 = (f % 6 + 0.01F) / 6.0F, u1 = (f % 6 + 0.99F) / 6.0F, v0 = (f / 6 + 0.01F) / 6.0F, v1 = (f / 6 + 0.99F) / 6.0F;
        float k = Fx.dim(much);
        flat(to, eye, 0.012F, 0.15F, mirrored ? u1 : u0, v0, mirrored ? u0 : u1, v1, k, k, k, 1.0F);
    }

    /** A picture lying on his face over the eye. */
    private static void flat(VertexConsumer to, Eye eye, float before, float size, float u0, float v0, float u1, float v1, float r, float g, float b, float a) {
        if (a <= 0.004F) return;
        // Drawn a little nearer than it is and that much smaller: it looks the same, and his own echoes don't cut through it.
        float len = eye.at.length(), k = 1.0F - Math.min(0.2F, len * 0.3F) / Math.max(0.01F, len);
        for (int i = 0; i < 4; i++) {
            float x = i == 0 || i == 3 ? -size : size, y = i < 2 ? -size : size;
            Fx.point(to, k * (eye.at.x + eye.right.x * x + eye.up.x * y + eye.out.x * before), k * (eye.at.y + eye.right.y * x + eye.up.y * y + eye.out.y * before),
                    k * (eye.at.z + eye.right.z * x + eye.up.z * y + eye.out.z * before), x < 0 ? u0 : u1, y < 0 ? v1 : v0, r, g, b, a, LightCoordsUtil.FULL_BRIGHT);
        }
    }

    /** The breath of light round an eye that is really there. */
    public static void halo(OrderedSubmitNodeCollector to, PoseStack pose, Place place, float strength) {
        Fx.draw(to, pose, Fx.light("halo"), (p, buffer) -> {
            for (Eye eye : place.find(p)) {
                float k = Fx.dim(0.10F * strength * eye.seen());
                for (int i = 0; i < 4; i++) {
                    float x = i == 0 || i == 3 ? -1.0F : 1.0F, y = i < 2 ? -1.0F : 1.0F, w = 0.24F * x, h = 0.17F * y;
                    Fx.point(buffer, eye.at.x + eye.right.x * w + eye.up.x * h, eye.at.y + eye.right.y * w + eye.up.y * h, eye.at.z + eye.right.z * w + eye.up.z * h,
                            x * 0.5F + 0.5F, 0.5F - y * 0.5F, 0.86F * k, 0.93F * k, k, 1.0F, LightCoordsUtil.FULL_BRIGHT);
                }
            }
        });
    }
}
