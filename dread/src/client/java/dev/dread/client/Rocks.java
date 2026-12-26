package dev.dread.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.OrderedSubmitNodeCollector;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.ARGB;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

/**
 * Broken pieces of the ground. Not small blocks: a block with parts broken off it at random, so no two sides are square, made
 * of what the block is made of. What used to be the surface still looks like the surface, and the breaks look like its inside.
 */
final class Rocks {
    private static final int SHAPES = 14;
    private static final List<Shape> CHUNKS = new ArrayList<>(), SLABS = new ArrayList<>();
    private static final Map<BlockState, Skin> SKINS = new HashMap<>();
    private static Object knownFor;

    /** One flat side of a piece. */
    private record Side(Vector3f[] corners, Vector3f normal, boolean surface) {}

    /** Broken out of a block that is one wide, round its middle. */
    record Shape(List<Side> sides) {}

    /** How the outside and the inside of a block look, and the colour of its outside. */
    record Skin(TextureAtlasSprite surface, TextureAtlasSprite inside, int colour, int insideColour) {}

    private Rocks() {}

    /** @param flat a slab of the crust instead of a lump */
    static Shape shape(RandomSource random, boolean flat) {
        List<Shape> all = flat ? SLABS : CHUNKS;
        if (all.isEmpty()) {
            RandomSource r = RandomSource.create(flat ? 71 : 37);
            for (int i = 0; i < SHAPES; i++) all.add(broken(r, flat));
        }
        return all.get(random.nextInt(all.size()));
    }

    private static Shape broken(RandomSource r, boolean flat) {
        float half = flat ? 0.17F : 0.5F;
        List<Side> sides = new ArrayList<>();
        for (Direction d : Direction.values()) {
            Vector3f n = new Vector3f(d.getStepX(), d.getStepY(), d.getStepZ());
            Vector3f u = Math.abs(n.y) > 0.5F ? new Vector3f(1, 0, 0) : new Vector3f(0, 1, 0), v = new Vector3f(n).cross(u);
            Vector3f[] c = new Vector3f[4];
            for (int i = 0; i < 4; i++) {
                float a = i == 0 || i == 3 ? -0.5F : 0.5F, b = i < 2 ? -0.5F : 0.5F;
                c[i] = new Vector3f(n).mul(0.5F).add(new Vector3f(u).mul(a)).add(new Vector3f(v).mul(b));
                c[i].y *= half * 2;
            }
            sides.add(new Side(c, n, d == Direction.UP));
        }
        // Every break is a plane with everything beyond it gone. A second one close to the first makes a splintered edge.
        int cuts = flat ? 9 : 11;
        for (int i = 0; i < cuts; i++) {
            double a = Math.PI * 2 * (i + r.nextDouble() * 0.9) / (cuts * 0.62), up = flat ? r.nextDouble() * 0.9 - 0.65 : r.nextDouble() * 1.7 - 1.05;
            Vector3f n = new Vector3f((float) (Math.cos(a) * Math.cos(up)), (float) Math.sin(up), (float) (Math.sin(a) * Math.cos(up)));
            sides = cut(sides, n, flat ? 0.27F + r.nextFloat() * 0.17F : 0.24F + r.nextFloat() * 0.19F);
        }
        return new Shape(sides);
    }

    private static List<Side> cut(List<Side> sides, Vector3f n, float at) {
        List<Side> left = new ArrayList<>();
        List<Vector3f> edge = new ArrayList<>();
        for (Side s : sides) {
            List<Vector3f> keep = new ArrayList<>();
            for (int i = 0; i < s.corners.length; i++) {
                Vector3f a = s.corners[i], b = s.corners[(i + 1) % s.corners.length];
                float da = a.dot(n) - at, db = b.dot(n) - at;
                if (da <= 0) keep.add(a);
                if (da < 0 != db < 0 && Math.abs(da - db) > 1.0E-6F) {
                    Vector3f m = new Vector3f(a).lerp(b, da / (da - db));
                    keep.add(m);
                    edge.add(m);
                }
            }
            if (keep.size() >= 3) left.add(new Side(keep.toArray(new Vector3f[0]), s.normal, s.surface));
        }
        if (edge.size() < 3) return left;
        Vector3f middle = new Vector3f();
        for (Vector3f v : edge) middle.add(v);
        middle.div(edge.size());
        Vector3f u = new Vector3f(edge.get(0)).sub(middle).normalize(), v = new Vector3f(n).cross(u);
        edge.sort((a, b) -> Float.compare(turn(a, middle, u, v), turn(b, middle, u, v)));
        List<Vector3f> once = new ArrayList<>();
        for (Vector3f p : edge) if (once.isEmpty() || once.getLast().distanceSquared(p) > 1.0E-6F) once.add(p);
        if (once.size() >= 3) left.add(new Side(once.toArray(new Vector3f[0]), new Vector3f(n), false));
        return left;
    }

    private static float turn(Vector3f p, Vector3f middle, Vector3f u, Vector3f v) {
        Vector3f d = new Vector3f(p).sub(middle);
        return (float) Math.atan2(d.dot(v), d.dot(u));
    }

    /** What pieces of this block look like, or null if it has no sides to break. */
    static @Nullable Skin skin(Minecraft mc, BlockState state, BlockPos pos) {
        Object models = mc.getModelManager().getBlockStateModelSet();
        if (models != knownFor) {
            SKINS.clear();
            knownFor = models;
        }
        if (SKINS.containsKey(state)) return SKINS.get(state);
        List<BlockStateModelPart> parts = new ArrayList<>();
        mc.getModelManager().getBlockStateModelSet().get(state).collectParts(RandomSource.create(1), parts);
        BakedQuad up = side(parts, Direction.UP), down = side(parts, Direction.DOWN);
        if (down == null) down = up == null ? side(parts, null) : up;
        if (up == null) up = down;
        Skin skin = up == null ? null : new Skin(up.materialInfo().sprite(), down.materialInfo().sprite(), colour(mc, state, pos, up), colour(mc, state, pos, down));
        SKINS.put(state, skin);
        return skin;
    }

    private static @Nullable BakedQuad side(List<BlockStateModelPart> parts, @Nullable Direction d) {
        for (BlockStateModelPart p : parts) {
            List<BakedQuad> quads = p.getQuads(d);
            if (!quads.isEmpty()) return quads.getFirst();
        }
        return null;
    }

    private static int colour(Minecraft mc, BlockState state, BlockPos pos, BakedQuad quad) {
        if (!quad.materialInfo().isTinted()) return -1;
        var tint = mc.getBlockColors().getTintSource(state, quad.materialInfo().tintIndex());
        return tint == null ? -1 : ARGB.opaque(tint.colorInWorld(state, mc.level, pos));
    }

    /** Draws it where the pose is. shade: 1 is as bright as the ground, less is deeper in a hole. */
    static void submit(OrderedSubmitNodeCollector to, PoseStack pose, Shape shape, Skin skin, int light, float shade) {
        to.submitCustomGeometry(pose, RenderTypes.entityCutout(skin.surface.atlasLocation()), (p, buffer) -> {
            for (Side s : shape.sides) {
                TextureAtlasSprite look = s.surface ? skin.surface : skin.inside;
                int colour = ARGB.scaleRGB(s.surface ? skin.colour : skin.insideColour, s.surface ? shade : shade * 0.86F);
                // Four corners at a time, all from the first one.
                for (int i = 1; i + 1 < s.corners.length; i += 2) {
                    point(buffer, p, s, s.corners[0], look, colour, light);
                    point(buffer, p, s, s.corners[i], look, colour, light);
                    point(buffer, p, s, s.corners[i + 1], look, colour, light);
                    point(buffer, p, s, s.corners[Math.min(i + 2, s.corners.length - 1)], look, colour, light);
                }
            }
        });
    }

    private static void point(VertexConsumer to, PoseStack.Pose pose, Side s, Vector3f at, TextureAtlasSprite look, int colour, int light) {
        // The picture lies on it straight from the side it faces most, as large as it is on the block.
        float x = Math.abs(s.normal.x), y = Math.abs(s.normal.y), z = Math.abs(s.normal.z);
        float u = y >= x && y >= z ? at.x : x >= z ? at.z : at.x, v = y >= x && y >= z ? at.z : at.y;
        to.addVertex(pose, at.x, at.y, at.z).setColor(colour).setUv(look.getU(Math.clamp(u + 0.5F, 0.0F, 1.0F)), look.getV(Math.clamp(v + 0.5F, 0.0F, 1.0F)))
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, s.normal.x, s.normal.y, s.normal.z);
    }
}
