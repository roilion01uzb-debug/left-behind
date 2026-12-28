package dev.crumble.client;

import com.mojang.blaze3d.platform.NativeImage;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.AtlasIds;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.ARGB;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;

/** What a block looks like outside and inside, taken from its own model, so that it fits every resource pack. */
final class Skin {
    private static final Map<BlockState, Skin> KNOWN = new HashMap<>();
    private static Object knownFor;

    /** One side of the block: where on the atlas each point of it is. */
    record Face(TextureAtlasSprite sprite, Vector3f from, Vector3f alongA, Vector3f alongB, float u, float v, float ua, float va, float ub, float vb, int tint) {
        float u(Vector3f p) {
            return Math.clamp(u + ua * a(p) + ub * b(p), sprite.getU0() + 1.0E-5F, sprite.getU1() - 1.0E-5F);
        }

        float v(Vector3f p) {
            return Math.clamp(v + va * a(p) + vb * b(p), sprite.getV0() + 1.0E-5F, sprite.getV1() - 1.0E-5F);
        }

        private float a(Vector3f p) {
            return Math.clamp((p.x - from.x) * alongA.x + (p.y - from.y) * alongA.y + (p.z - from.z) * alongA.z, 0.0F, 1.0F);
        }

        private float b(Vector3f p) {
            return Math.clamp((p.x - from.x) * alongB.x + (p.y - from.y) * alongB.y + (p.z - from.z) * alongB.z, 0.0F, 1.0F);
        }
    }

    final Face[] faces = new Face[6];
    final TextureAtlasSprite inside, bits;
    final int insideTint;
    private final float bitsShade;
    /** The colour of its dust, without the tint. */
    final int dust;
    /** Colours that depend on the place are asked for again every time; this says which. */
    private final BlockState state, insideState;

    private Skin(Minecraft mc, BlockState state) {
        this.state = state;
        List<BlockStateModelPart> parts = parts(mc, state);
        for (Direction d : Direction.values()) faces[d.ordinal()] = face(quad(parts, d));
        TextureAtlasSprite bits = mc.getModelManager().getBlockStateModelSet().getParticleMaterial(state).sprite();
        boolean painted = false;
        for (Face f : faces) painted |= f != null && f.sprite == bits;
        // A pack can have a sheet of whole leaves for us (four by four). If not, the game's own bits: those that are painted only
        // for that are too bright, because the game darkens them.
        TextureAtlasSprite whole = mc.getAtlasManager().getAtlasOrThrow(AtlasIds.BLOCKS).getSprite(BuiltInRegistries.BLOCK.getKey(state.getBlock()).withPrefix("block/flakes/"));
        boolean sheet = !whole.contents().name().equals(MissingTextureAtlasSprite.getLocation());
        this.bits = sheet ? whole : bits;
        this.bitsShade = sheet || painted || !bits.contents().name().getPath().contains("chips") ? 0.95F : 0.62F;
        // Wood is paler inside, under the grass is earth.
        BlockState in = state;
        Identifier id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        if (state.is(BlockTags.LOGS) && !id.getPath().startsWith("stripped_")) {
            Block bare = BuiltInRegistries.BLOCK.getOptional(id.withPrefix("stripped_")).orElse(state.getBlock());
            in = bare.defaultBlockState();
        } else if (state.is(BlockTags.GRASS_BLOCKS)) {
            in = Blocks.DIRT.defaultBlockState();
        }
        this.insideState = in;
        BakedQuad q = null;
        List<BlockStateModelPart> inner = in == state ? parts : parts(mc, in);
        for (Direction d : in == state ? new Direction[] {Direction.DOWN, Direction.NORTH, Direction.EAST, Direction.UP} : new Direction[] {Direction.NORTH, Direction.DOWN}) if (q == null) q = quad(inner, d);
        if (q == null) q = quad(inner, null);
        this.inside = q == null ? bits : q.materialInfo().sprite();
        this.insideTint = q == null || !q.materialInfo().isTinted() ? -1 : q.materialInfo().tintIndex();
        this.dust = mean(mc, inside);
    }

    private static List<BlockStateModelPart> parts(Minecraft mc, BlockState state) {
        List<BlockStateModelPart> parts = new ArrayList<>();
        mc.getModelManager().getBlockStateModelSet().get(state).collectParts(RandomSource.create(1), parts);
        return parts;
    }

    static Skin of(BlockState state) {
        Minecraft mc = Minecraft.getInstance();
        Object models = mc.getModelManager().getBlockStateModelSet();
        if (models != knownFor) {
            KNOWN.clear();
            knownFor = models;
        }
        return KNOWN.computeIfAbsent(state, s -> new Skin(mc, s));
    }

    boolean solid() {
        for (Face f : faces) if (f != null) return true;
        return inside != bits;
    }

    private static @Nullable BakedQuad quad(List<BlockStateModelPart> parts, @Nullable Direction d) {
        for (BlockStateModelPart p : parts) {
            BakedQuad best = null;
            float most = 0.0F;
            for (BakedQuad q : p.getQuads(d)) {
                float size = new Vector3f(q.position(1)).sub(q.position(0)).length() * new Vector3f(q.position(3)).sub(q.position(0)).length();
                if (size > most + 0.01F) {
                    best = q;
                    most = size;
                }
            }
            if (best == null && d != null) for (BakedQuad q : p.getQuads(null)) {
                if (q.direction() != d) continue;
                float size = new Vector3f(q.position(1)).sub(q.position(0)).length() * new Vector3f(q.position(3)).sub(q.position(0)).length();
                if (size > most + 0.01F) {
                    best = q;
                    most = size;
                }
            }
            if (best != null) return best;
        }
        return null;
    }

    private static @Nullable Face face(@Nullable BakedQuad q) {
        if (q == null) return null;
        Vector3fc p = q.position(0);
        Vector3f a = new Vector3f(q.position(1)).sub(p), b = new Vector3f(q.position(3)).sub(p);
        if (a.lengthSquared() < 1.0E-6F || b.lengthSquared() < 1.0E-6F) return null;
        a.div(a.lengthSquared());
        b.div(b.lengthSquared());
        float u = UVPair.unpackU(q.packedUV(0)), v = UVPair.unpackV(q.packedUV(0));
        return new Face(q.materialInfo().sprite(), new Vector3f(p), a, b, u, v, UVPair.unpackU(q.packedUV(1)) - u, UVPair.unpackV(q.packedUV(1)) - v,
                UVPair.unpackU(q.packedUV(3)) - u, UVPair.unpackV(q.packedUV(3)) - v, q.materialInfo().isTinted() ? q.materialInfo().tintIndex() : -1);
    }

    int colour(int tint, BlockPos pos, boolean inner) {
        if (tint < 0) return -1;
        Minecraft mc = Minecraft.getInstance();
        BlockState s = inner ? insideState : state;
        var source = mc.getBlockColors().getTintSource(s, tint);
        return source == null || mc.level == null ? -1 : ARGB.opaque(source.colorInWorld(s, mc.level, pos));
    }

    int bitsColour(BlockPos pos) {
        Minecraft mc = Minecraft.getInstance();
        var source = mc.getBlockColors().getTintSource(state, 0);
        return ARGB.scaleRGB(source == null || mc.level == null ? -1 : ARGB.opaque(source.colorAsTerrainParticle(state, mc.level, pos)), bitsShade);
    }

    /** The mean colour of a picture. */
    private static int mean(Minecraft mc, TextureAtlasSprite sprite) {
        Identifier file = sprite.contents().name().withPath(p -> "textures/" + p + ".png");
        try (InputStream in = mc.getResourceManager().open(file); NativeImage image = NativeImage.read(in)) {
            double r = 0, g = 0, b = 0, n = 0;
            int step = Math.max(1, image.getWidth() / 32);
            for (int x = 0; x < image.getWidth(); x += step) for (int y = 0; y < Math.min(image.getHeight(), image.getWidth()); y += step) {
                int c = image.getPixel(x, y);
                double a = ARGB.alpha(c) / 255.0;
                r += ARGB.red(c) * a;
                g += ARGB.green(c) * a;
                b += ARGB.blue(c) * a;
                n += a;
            }
            return n < 1 ? 0xFF8C8680 : ARGB.color(255, (int) (r / n), (int) (g / n), (int) (b / n));
        } catch (java.io.IOException | RuntimeException e) {
            return 0xFF8C8680;
        }
    }
}
