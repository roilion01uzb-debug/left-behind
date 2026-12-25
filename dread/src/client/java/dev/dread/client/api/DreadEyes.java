package dev.dread.client.api;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.OrderedSubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * The light his eyes leave. A faint glow sits around each of them, and when he turns his head or moves, they draw two
 * thin lines through the dark that take half a second to go out.
 */
public final class DreadEyes {
    private static final float SECONDS = 0.55F;
    private static final Map<Integer, Track> TRACKS = new HashMap<>();

    private record Point(double time, Vec3 at) {}

    private static final class Track {
        @SuppressWarnings("unchecked")
        final Deque<Point>[] eyes = new Deque[] {new ArrayDeque<>(), new ArrayDeque<>()};
    }

    private DreadEyes() {}

    /**
     * Call it from a render layer, where the pose stack stands in the model.
     *
     * @param entityId whose eyes they are, or -1 for only the glow
     * @param x        how far each eye is from the middle of the face, in pixels
     * @param y        how far up the face (from the neck), in pixels
     * @param strength 0 to 1
     */
    public static <S> void submit(Model<? super S> model, S state, PoseStack poseStack, OrderedSubmitNodeCollector collector, int entityId, float x, float y, float strength) {
        if (strength <= 0.01F) return;
        collector.submitCustomGeometry(poseStack, RenderTypes.lightning(), (pose, buffer) -> {
            model.setupAnim(state);
            PoseStack stack = new PoseStack();
            stack.last().set(pose);
            ModelPart root = model.root();
            root.translateAndRotate(stack);
            if (root.hasChild("head")) root.getChild("head").translateAndRotate(stack);
            Matrix4f head = stack.last().pose();
            Vec3 cam = Minecraft.getInstance().gameRenderer.mainCamera().position();
            double now = System.nanoTime() / 1.0E9;
            Vector3f right = head.transformDirection(new Vector3f(1, 0, 0)).normalize();
            Vector3f up = head.transformDirection(new Vector3f(0, -1, 0)).normalize();
            for (int i = 0; i < 2; i++) {
                Vector3f at = head.transformPosition(new Vector3f((i == 0 ? -x : x) / 16.0F, -y / 16.0F, -4.35F / 16.0F));
                glow(buffer, at, right, up, 0.21F, 0.125F, 0.17F * strength);
                if (entityId < 0) continue;
                Deque<Point> line = TRACKS.computeIfAbsent(entityId, e -> new Track()).eyes[i];
                Vec3 world = cam.add(at.x, at.y, at.z);
                // Somewhere else all at once: he didn't move there, so there is no line.
                if (!line.isEmpty() && line.peekFirst().at.distanceToSqr(world) > 4.0) line.clear();
                if (line.isEmpty() || line.peekFirst().at.distanceToSqr(world) > 2.0E-5) line.addFirst(new Point(now, world));
            }
        });
    }

    /** A soft oval of light, brightest in the middle and nothing at its edge. */
    private static void glow(VertexConsumer b, Vector3f c, Vector3f right, Vector3f up, float w, float h, float a) {
        int around = 16;
        for (int i = 0; i < around; i++) {
            float a0 = Mth.TWO_PI * i / around, a1 = Mth.TWO_PI * (i + 1) / around;
            for (int face = 0; face < 2; face++) {
                float from = face == 0 ? a0 : a1, to = face == 0 ? a1 : a0;
                point(b, c, right, up, 0, 0, a);
                point(b, c, right, up, 0, 0, a);
                point(b, c, right, up, Mth.cos(from) * w * 0.45F, Mth.sin(from) * h * 0.45F, a * 0.42F);
                point(b, c, right, up, Mth.cos(to) * w * 0.45F, Mth.sin(to) * h * 0.45F, a * 0.42F);
                point(b, c, right, up, Mth.cos(to) * w * 0.45F, Mth.sin(to) * h * 0.45F, a * 0.42F);
                point(b, c, right, up, Mth.cos(from) * w * 0.45F, Mth.sin(from) * h * 0.45F, a * 0.42F);
                point(b, c, right, up, Mth.cos(from) * w, Mth.sin(from) * h, 0.0F);
                point(b, c, right, up, Mth.cos(to) * w, Mth.sin(to) * h, 0.0F);
            }
        }
    }

    private static void point(VertexConsumer b, Vector3f c, Vector3f right, Vector3f up, float x, float y, float a) {
        b.addVertex(c.x + right.x * x + up.x * y, c.y + right.y * x + up.y * y, c.z + right.z * x + up.z * y).setColor(0.9F, 0.94F, 1.0F, a);
    }

    /** Dread's own: draws the lines, once a frame. */
    public static void trails(LevelRenderContext context) {
        if (TRACKS.isEmpty()) return;
        double now = System.nanoTime() / 1.0E9;
        Vec3 cam = Minecraft.getInstance().gameRenderer.mainCamera().position();
        for (Iterator<Track> it = TRACKS.values().iterator(); it.hasNext(); ) {
            Track t = it.next();
            boolean any = false;
            for (Deque<Point> line : t.eyes) {
                while (!line.isEmpty() && now - line.peekLast().time > SECONDS) line.pollLast();
                any |= !line.isEmpty();
            }
            if (!any) {
                it.remove();
                continue;
            }
            for (Deque<Point> line : t.eyes) {
                if (line.size() < 2) continue;
                Point[] p = line.toArray(new Point[0]);
                context.submitNodeCollector().submitCustomGeometry(context.poseStack(), RenderTypes.lightning(), (pose, buffer) -> {
                    for (int i = 0; i + 1 < p.length; i++) {
                        float a0 = 1.0F - (float) ((now - p[i].time) / SECONDS), a1 = 1.0F - (float) ((now - p[i + 1].time) / SECONDS);
                        a0 = Mth.clamp(a0, 0.0F, 1.0F);
                        a1 = Mth.clamp(a1, 0.0F, 1.0F);
                        ribbon(buffer, p[i].at.subtract(cam), p[i + 1].at.subtract(cam), 0.034F * a0, 0.034F * a1, 0.55F * a0 * a0, 0.55F * a1 * a1);
                        ribbon(buffer, p[i].at.subtract(cam), p[i + 1].at.subtract(cam), 0.1F * a0, 0.1F * a1, 0.08F * a0, 0.08F * a1);
                    }
                });
            }
        }
    }

    /** A strip of light between two points (seen from the camera at 0), wide side towards you. */
    public static void ribbon(VertexConsumer b, Vec3 p, Vec3 q, float w0, float w1, float a0, float a1) {
        Vec3 side = q.subtract(p).cross(p.add(q));
        double len = side.length();
        if (len < 1.0E-7) return;
        side = side.scale(1.0 / len);
        Vec3 s0 = side.scale(w0), s1 = side.scale(w1);
        for (int face = 0; face < 2; face++) {
            for (int i = 0; i < 4; i++) {
                int k = face == 0 ? i : 3 - i;
                Vec3 v = switch (k) {
                    case 0 -> p.subtract(s0);
                    case 1 -> p.add(s0);
                    case 2 -> q.add(s1);
                    default -> q.subtract(s1);
                };
                b.addVertex((float) v.x, (float) v.y, (float) v.z).setColor(0.92F, 0.95F, 1.0F, k < 2 ? a0 : a1);
            }
        }
    }

    public static void reset() {
        TRACKS.clear();
    }
}
