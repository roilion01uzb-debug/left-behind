package dev.crumble.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.QuadInstance;
import dev.crumble.Config;
import dev.crumble.FellPayload;
import dev.crumble.Topple;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.ARGB;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** A cut tree going over in one piece, with all its leaves, until it hits something. */
public final class FallingTrees {
    private static final List<Tree> ALL = new ArrayList<>();

    private record Part(BlockPos pos, BlockState state, List<BakedQuad> quads, int[] tints, int[] light, int gone) {}

    private static final class Tree {
        final Topple how;
        final float[] curve;
        final List<Part> parts = new ArrayList<>(), leaves = new ArrayList<>();
        int age;

        Tree(Topple how) {
            this.how = how;
            this.curve = how.curve();
        }

        Quaternionf turn(float angle) {
            return new Quaternionf().rotationAxis(angle, (float) how.dir().z, 0, (float) -how.dir().x);
        }

        float angle(float t) {
            if (t >= curve.length - 1) return curve[curve.length - 1];
            int i = Math.max(0, (int) t);
            return curve[i] + (curve[i + 1] - curve[i]) * Math.max(0, t - i);
        }
    }

    private FallingTrees() {}

    public static int count() {
        return ALL.size();
    }

    static void clear() {
        ALL.clear();
    }

    static void start(FellPayload seen) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Tree tree = new Tree(seen.how());
        Map<BlockPos, BlockState> all = new HashMap<>();
        for (int i = 0; i < seen.places().length; i++) all.put(seen.places()[i], Block.stateById(seen.states()[i]));
        all.forEach((pos, state) -> {
            boolean leaf = state.getBlock() instanceof LeavesBlock;
            List<BlockStateModelPart> model = new ArrayList<>();
            mc.getModelManager().getBlockStateModelSet().get(state).collectParts(RandomSource.create(state.getSeed(pos)), model);
            List<BakedQuad> quads = new ArrayList<>();
            for (BlockStateModelPart part : model) {
                for (Direction d : Direction.values()) {
                    // What another block of the tree covers can't be seen.
                    BlockState next = all.get(pos.relative(d));
                    if (next != null && (leaf || !(next.getBlock() instanceof LeavesBlock))) continue;
                    quads.addAll(part.getQuads(d));
                }
                quads.addAll(part.getQuads(null));
            }
            int[] tints = new int[quads.size()];
            for (int i = 0; i < tints.length; i++) {
                var info = quads.get(i).materialInfo();
                var source = info.isTinted() ? mc.getBlockColors().getTintSource(state, info.tintIndex()) : null;
                tints[i] = source == null ? -1 : ARGB.opaque(source.colorInWorld(state, mc.level, pos));
            }
            Part part = new Part(pos, state, quads, tints, new int[] {LightCoordsUtil.FULL_SKY}, leaf ? 1 + Pieces.RANDOM.nextInt(15) : 3 + Pieces.RANDOM.nextInt(9));
            tree.parts.add(part);
            if (leaf) tree.leaves.add(part);
        });
        light(mc, tree);
        ALL.add(tree);
        sound("tree_creak", seen.how().foot(), 1.0F, Math.clamp(1.2F - seen.how().length() * 0.022F, 0.75F, 1.15F));
    }

    static void sound(String name, Vec3 at, float volume, float pitch) {
        Minecraft.getInstance().getSoundManager().play(new SimpleSoundInstance(SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath("crumble", name)), SoundSource.BLOCKS,
                volume * 2, pitch * (0.95F + Pieces.RANDOM.nextFloat() * 0.1F), Pieces.RANDOM, at.x, at.y, at.z));
    }

    private static void light(Minecraft mc, Tree t) {
        float a = t.angle(t.age);
        for (Part p : t.parts) {
            // Some of it lies in the ground, where there is no light.
            BlockPos at = BlockPos.containing(t.how.at(Vec3.atCenterOf(p.pos), a));
            p.light[0] = Pieces.brighter(LightCoordsUtil.getLightCoords(mc.level, at), LightCoordsUtil.getLightCoords(mc.level, at.above(2)));
        }
    }

    static void tick(Minecraft mc) {
        var r = Pieces.RANDOM;
        for (Iterator<Tree> it = ALL.iterator(); it.hasNext(); ) {
            Tree t = it.next();
            t.age++;
            if (t.age % 3 == 0) light(mc, t);
            float angle = t.angle(t.age), speed = angle - t.angle(t.age - 1);
            if (t.age < t.curve.length - 1) {
                // It loses leaves on the way.
                if (Config.chips && !t.leaves.isEmpty()) for (int i = (int) (speed * 60 + r.nextFloat()); i > 0; i--) {
                    Part p = t.leaves.get(r.nextInt(t.leaves.size()));
                    Skin skin = Skin.of(p.state);
                    Pieces.flake(t.how.at(Vec3.atCenterOf(p.pos), angle), new Vector3f((float) t.how.dir().x * speed * 2, 0.02F, (float) t.how.dir().z * speed * 2), p.pos, skin.bits, skin.bitsColour(p.pos), Material.LEAVES);
                }
                continue;
            }
            // It lies there and comes apart, piece by piece.
            int after = t.age - (t.curve.length - 1);
            if (after == 0) land(mc, t);
            apart(mc, t, after);
            if (t.parts.isEmpty()) it.remove();
        }
    }

    private static void land(Minecraft mc, Tree t) {
        int logs = t.parts.size() - t.leaves.size();
        Vec3 middle = t.how.at(t.how.foot().add(0, t.how.gap() + t.how.length() * 0.6, 0), t.how.end());
        sound("tree_land", middle, 1.0F, Math.clamp(1.25F - logs * 0.012F, 0.75F, 1.2F));
        if (!Config.dust) return;
        var r = Pieces.RANDOM;
        Vec3 dir = t.how.dir();
        for (int i = Math.min(16, 5 + logs); i > 0; i--) {
            Vec3 at = t.how.at(t.how.foot().add(0, t.how.gap() + t.how.length() * (0.25 + 0.75 * r.nextDouble()), 0), t.how.end());
            BlockPos under = BlockPos.containing(at.add(0, 0.2, 0)).mutable();
            for (int k = 0; k < 3 && mc.level.getBlockState(under).getCollisionShape(mc.level, under).isEmpty(); k++) under = under.below();
            BlockState ground = mc.level.getBlockState(under);
            if (ground.getCollisionShape(mc.level, under).isEmpty()) continue;
            Skin skin = Skin.of(ground);
            double side = (r.nextBoolean() ? 1 : -1) * (0.02 + r.nextDouble() * 0.05);
            Dust.puff(new Vec3(at.x, under.getY() + 1.25, at.z).add(-dir.z * side * 8, 0, dir.x * side * 8), new Vec3(-dir.z * side, 0.010, dir.x * side), 0.7F + r.nextFloat() * 0.5F, 26 + r.nextInt(18), 0.42F,
                    ARGB.multiply(skin.dust, skin.colour(skin.insideTint, under, true)));
        }
    }

    private static void apart(Minecraft mc, Tree t, int after) {
        var r = Pieces.RANDOM;
        float end = t.how.end();
        Vec3 dir = t.how.dir();
        int logs = t.parts.size() - t.leaves.size();
        float perLeaf = Math.min(9.0F, 800.0F / Math.max(1, t.leaves.size())) * Pieces.much(), perLog = Math.min(1.0F, 16.0F / Math.max(1, logs));
        Quaternionf turned = t.turn(end);
        t.parts.removeIf(p -> {
            if (p.gone > after) return false;
            if (!Config.pieces) return true;
            Vec3 at = t.how.at(Vec3.atCenterOf(p.pos), end);
            BlockPos now = BlockPos.containing(at);
            if (p.state.getBlock() instanceof LeavesBlock) {
                Skin skin = Skin.of(p.state);
                int colour = skin.bitsColour(p.pos);
                for (int i = (int) (perLeaf + r.nextFloat()); i > 0; i--) Pieces.flake(at.add(r.nextDouble() - 0.5, r.nextDouble() - 0.5, r.nextDouble() - 0.5),
                        new Vector3f((float) (dir.x * 0.05 + r.nextGaussian() * 0.05), 0.03F + r.nextFloat() * 0.09F, (float) (dir.z * 0.05 + r.nextGaussian() * 0.05)), now, skin.bits, colour, Material.LEAVES);
            } else {
                Pieces.shatter(mc, now, p.state, null, 0.25F + 0.35F * perLog, turned, at);
            }
            return true;
        });
    }

    static void submit(LevelRenderContext context) {
        if (ALL.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        float partial = mc.isPaused() ? 1.0F : mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);
        Vec3 cam = mc.gameRenderer.mainCamera().position();
        PoseStack pose = context.poseStack();
        for (Tree t : ALL) {
            Vec3 foot = t.how.foot();
            pose.pushPose();
            float age = t.age - 1 + partial, after = age - (t.curve.length - 1);
            pose.translate(foot.x - cam.x, foot.y + t.how.above(Math.max(0, age)) - cam.y, foot.z - cam.z);
            pose.rotate(t.turn(t.angle(Math.max(0, age))));
            List<Part> now = List.copyOf(t.parts);
            context.submitNodeCollector().submitCustomGeometry(pose, RenderTypes.entityCutout(TextureAtlas.LOCATION_BLOCKS), (at, to) -> {
                PoseStack each = new PoseStack();
                QuadInstance q = new QuadInstance();
                for (Part p : now) {
                    each.pushPose();
                    each.last().set(at);
                    each.translate(p.pos.getX() - foot.x, p.pos.getY() - foot.y - t.how.gap(), p.pos.getZ() - foot.z);
                    // A bush of leaves doesn't vanish, it gets thinner.
                    float size = p.state.getBlock() instanceof LeavesBlock ? Math.clamp((p.gone - after) / 6.0F, 0.0F, 1.0F) : 1.0F;
                    if (size < 1.0F) {
                        each.translate(0.5F, 0.5F, 0.5F);
                        each.scale(size, size, size);
                        each.translate(-0.5F, -0.5F, -0.5F);
                    }
                    for (int i = 0; i < 4; i++) q.setLightCoords(i, p.light[0]);
                    for (int i = 0; i < p.quads.size(); i++) {
                        for (int k = 0; k < 4; k++) q.setColor(k, p.tints[i]);
                        to.putBakedQuad(each.last(), p.quads.get(i), q);
                    }
                    each.popPose();
                }
            });
            pose.popPose();
        }
    }
}
