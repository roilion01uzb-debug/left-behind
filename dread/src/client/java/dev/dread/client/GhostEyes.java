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

    /** Where one of them is and how it is turned, from the camera; how big it is, and how far open (0 shut, 1). */
    public record Eye(Vector3f at, Vector3f right, Vector3f up, Vector3f out, float size, float open) {
        public Eye(Vector3f at, Vector3f right, Vector3f up, Vector3f out) {
            this(at, right, up, out, 1.0F, 1.0F);
        }

        /** Two of them hanging in the air, looking at you. @param tilt the head they would be in, to one side, in radians */
        public static Eye[] pair(Vec3 at, Vec3 cam, float size, float open, float tilt) {
            Vec3 to = cam.subtract(at);
            Vec3 flat = to.multiply(1, 0.6, 1).normalize();
            Vec3 side = new Vec3(flat.z, 0, -flat.x).normalize(), top = flat.cross(side);
            Vec3 right = side.scale(Math.cos(tilt)).add(top.scale(Math.sin(tilt))), up = top.scale(Math.cos(tilt)).subtract(side.scale(Math.sin(tilt)));
            Eye[] eyes = new Eye[2];
            for (int i = 0; i < 2; i++) eyes[i] = new Eye(at.subtract(cam).add(right.scale((i == 0 ? -0.125 : 0.125) * size)).toVector3f(), right.toVector3f(), up.toVector3f(), flat.toVector3f(), size, open);
            return eyes;
        }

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
            for (Eye eye : place.find(p)) flat(buffer, eye, 0.004F, 0.17F, 0.0F, 0.0F, 1.0F, 1.0F, 0.0F, 0.0F, 0.0F, 0.93F * strength * Math.min(1.0F, eye.open * 2.0F) * eye.seen(), LightCoordsUtil.pack(0, 15));
        });
    }

    public static void light(OrderedSubmitNodeCollector to, PoseStack pose, Place place, float ticks, float strength) {
        // A shader pack makes light brighter than it is, and then it is a lamp again.
        float calm = ShaderPacks.on() ? 0.6F : 1.0F;
        Fx.draw(to, pose, Fx.light("ghost_eye"), (p, buffer) -> {
            Eye[] eyes = place.find(p);
            for (int i = 0; i < eyes.length; i++) {
                float t = ticks + i * 53.0F;
                // It sinks and comes back, slowly, and never both alike.
                float burns = 0.78F + 0.16F * Mth.sin(t * 0.052F) + 0.06F * Mth.sin(t * 0.37F + 1.0F);
                float much = calm * strength * burns * Math.min(1.0F, eyes[i].open * 3.0F) * eyes[i].seen();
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
                Vec3 at = new Vec3(eye.at.x + eye.out.x * 0.02F, eye.at.y + 0.13F * eye.size + eye.out.y * 0.02F, eye.at.z + eye.out.z * 0.02F);
                float k = nearer(eye);
                at = at.scale(k);
                Vec3 right = new Vec3(-at.z, 0.0, at.x).normalize().scale(0.15 * eye.size * k), up = new Vec3(0.0, 0.17 * eye.size * k, 0.0);
                Fx.frame(buffer, at, right, up, t % 36.0F, i == 1, 0.55F, 0.78F, 1.0F, 0.20F * strength * eye.open * eye.seen(), LightCoordsUtil.FULL_BRIGHT, true, 0.25F);
            }
        });
    }

    private static void film(VertexConsumer to, Eye eye, int frame, float much, boolean mirrored) {
        if (much <= 0.004F) return;
        int f = Math.floorMod(frame, 36);
        float u0 = (f % 6 + 0.01F) / 6.0F, u1 = (f % 6 + 0.99F) / 6.0F, v0 = (f / 6 + 0.01F) / 6.0F, v1 = (f / 6 + 0.99F) / 6.0F;
        float k = Fx.dim(much);
        flat(to, eye, 0.012F, 0.15F, mirrored ? u1 : u0, v0, mirrored ? u0 : u1, v1, k, k, k, 1.0F, LightCoordsUtil.FULL_BRIGHT);
    }

    /** Everything is drawn a little nearer than it is and that much smaller: it looks the same, and his own echoes don't cut through it. */
    private static float nearer(Eye eye) {
        float len = eye.at.length();
        return 1.0F - Math.min(0.22F * eye.size, len * 0.3F) / Math.max(0.01F, len);
    }

    /** A picture lying on his face over the eye. */
    private static void flat(VertexConsumer to, Eye eye, float before, float size, float u0, float v0, float u1, float v1, float r, float g, float b, float a, int light) {
        if (a <= 0.004F) return;
        float k = nearer(eye);
        for (int i = 0; i < 4; i++) {
            float x = (i == 0 || i == 3 ? -size : size) * eye.size, y = (i < 2 ? -size : size) * eye.size * eye.open;
            Fx.point(to, k * (eye.at.x + eye.right.x * x + eye.up.x * y + eye.out.x * before), k * (eye.at.y + eye.right.y * x + eye.up.y * y + eye.out.y * before),
                    k * (eye.at.z + eye.right.z * x + eye.up.z * y + eye.out.z * before), x < 0 ? u0 : u1, y < 0 ? v1 : v0, r, g, b, a, light);
        }
    }

    /** The breath of light round an eye that is really there. A shader pack gives it its own, and this one would only end in a ring there. */
    public static void halo(OrderedSubmitNodeCollector to, PoseStack pose, Place place, float strength) {
        Fx.draw(to, pose, Fx.light("halo"), (p, buffer) -> {
            for (Eye eye : place.find(p)) {
                float k = ShaderPacks.on() ? 0.0F : 0.05F * strength * eye.seen();
                if (k <= 0.002F) continue;
                for (int i = 0; i < 4; i++) {
                    float x = i == 0 || i == 3 ? -1.0F : 1.0F, y = i < 2 ? -1.0F : 1.0F, w = 0.22F * eye.size * x, h = 0.15F * eye.size * y;
                    Fx.point(buffer, eye.at.x + eye.right.x * w + eye.up.x * h, eye.at.y + eye.right.y * w + eye.up.y * h, eye.at.z + eye.right.z * w + eye.up.z * h,
                            x * 0.5F + 0.5F, 0.5F - y * 0.5F, 0.68F * k, 0.84F * k, k, 1.0F, LightCoordsUtil.FULL_BRIGHT);
                }
            }
        });
    }
}
