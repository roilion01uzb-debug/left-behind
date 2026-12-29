package dev.dread.client.api;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.dread.client.GhostEyes;
import dev.dread.client.Light;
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
import net.minecraft.client.renderer.SubmitNodeCollector;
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
        float strong = 1.0F;
    }

    private DreadEyes() {}

    /**
     * The eyes of all of him: draw them yourself, white, and this puts the light round them and the lines they leave. Call it
     * from a render layer, where the pose stack stands in the model.
     *
     * @param entityId whose eyes they are, or -1 for only the glow
     * @param x        how far each eye is from the middle of the face, in pixels
     * @param y        how far up the face (from the neck), in pixels
     * @param strength 0 to 1
     */
    public static <S> void submit(Model<? super S> model, S state, PoseStack poseStack, OrderedSubmitNodeCollector collector, int entityId, float x, float y, float strength) {
        if (strength <= 0.01F) return;
        GhostEyes.halo(collector, poseStack, pose -> remember(find(model, state, pose, x, y, 4.35F), entityId, 1.0F), strength);
    }

    /**
     * The eyes of a ghost, all of them: two hollows with cold light smouldering in them, as see-through as he is.
     *
     * @param ticks the age of whoever it is, for everything that moves by itself
     */
    public static <S> void ghost(Model<? super S> model, S state, PoseStack poseStack, SubmitNodeCollector collector, int entityId, float x, float y, float ticks, float strength) {
        if (strength <= 0.01F) return;
        GhostEyes.hollows(collector.order(4), poseStack, pose -> find(model, state, pose, x, y, 4.05F), strength);
        GhostEyes.light(collector.order(5), poseStack, pose -> remember(find(model, state, pose, x, y, 4.05F), entityId, 0.3F), ticks, strength);
    }

    /** Where they are at this moment, from the camera. */
    private static <S> GhostEyes.Eye[] find(Model<? super S> model, S state, PoseStack.Pose pose, float x, float y, float z) {
        model.setupAnim(state);
        PoseStack stack = new PoseStack();
        stack.last().set(pose);
        ModelPart root = model.root();
        root.translateAndRotate(stack);
        if (root.hasChild("head")) root.getChild("head").translateAndRotate(stack);
        Matrix4f head = stack.last().pose();
        Vector3f right = head.transformDirection(new Vector3f(1, 0, 0));
        float size = right.length();
        right.normalize();
        Vector3f up = head.transformDirection(new Vector3f(0, -1, 0)).normalize();
        Vector3f out = head.transformDirection(new Vector3f(0, 0, -1)).normalize();
        GhostEyes.Eye[] eyes = new GhostEyes.Eye[2];
        for (int i = 0; i < 2; i++) eyes[i] = new GhostEyes.Eye(head.transformPosition(new Vector3f((i == 0 ? -x : x) / 16.0F, -y / 16.0F, -z / 16.0F)), right, up, out, size, 1.0F);
        return eyes;
    }

    /** The line it draws goes through here. */
    private static GhostEyes.Eye[] remember(GhostEyes.Eye[] eyes, int entityId, float strong) {
        if (entityId < 0) return eyes;
        Vec3 cam = Minecraft.getInstance().gameRenderer.mainCamera().position();
        double now = System.nanoTime() / 1.0E9;
        Track track = TRACKS.computeIfAbsent(entityId, e -> new Track());
        track.strong = strong;
        for (int i = 0; i < 2; i++) {
            Deque<Point> line = track.eyes[i];
            Vec3 world = cam.add(eyes[i].at().x, eyes[i].at().y, eyes[i].at().z);
            // Somewhere else all at once: he didn't move there, so there is no line.
            if (!line.isEmpty() && line.peekFirst().at.distanceToSqr(world) > 4.0) line.clear();
            if (line.isEmpty() || line.peekFirst().at.distanceToSqr(world) > 2.0E-5) line.addFirst(new Point(now, world));
        }
        return eyes;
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
                Light.draw(context.submitNodeCollector(), context.poseStack(), (pose, buffer) -> {
                    for (int i = 0; i + 1 < p.length; i++) {
                        float a0 = 1.0F - (float) ((now - p[i].time) / SECONDS), a1 = 1.0F - (float) ((now - p[i + 1].time) / SECONDS);
                        a0 = Mth.clamp(a0, 0.0F, 1.0F);
                        a1 = Mth.clamp(a1, 0.0F, 1.0F);
                        ribbon(buffer, p[i].at.subtract(cam), p[i + 1].at.subtract(cam), 0.034F * a0, 0.034F * a1, 0.55F * a0 * a0 * t.strong, 0.55F * a1 * a1 * t.strong);
                        ribbon(buffer, p[i].at.subtract(cam), p[i + 1].at.subtract(cam), 0.1F * a0, 0.1F * a1, 0.08F * a0 * t.strong, 0.08F * a1 * t.strong);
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
