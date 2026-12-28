package dev.crumble.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.crumble.Config;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.ARGB;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

/** Pieces of broken blocks: they fly, hit things, tumble, come to rest on one of their sides and are gone after a while. */
public final class Pieces {
    private static final int MOST = 2200;
    private static final Identifier SHARD = Identifier.fromNamespaceAndPath("crumble", "textures/fx/shard.png");
    private static final List<Piece> ALL = new ArrayList<>();
    static final RandomSource RANDOM = RandomSource.create();
    private static int sounds;

    private static final class Piece {
        /** Where its corners are round its middle, four to a side: x y z u v, and then the normal and colour of the side. */
        float[] points;
        float[] normals, areas;
        int[] colours;
        boolean glass, flake;
        Material of;
        @Nullable SoundType sound;
        double x, y, z, xo, yo, zo;
        float vx, vy, vz;
        final Quaternionf turn = new Quaternionf(), turnO = new Quaternionf();
        final Vector3f axis = new Vector3f();
        float spin, size, wide;
        /** They part from each other by getting a little smaller than the holes they came out of. */
        float s = 1.0F, end = 1.0F;
        /** The light of the place it came from, as long as that is where it is. */
        int bright;
        int age, life, light = -1, still;
        boolean rests, hit;
        BlockPos from = BlockPos.ZERO;
    }

    private Pieces() {}

    public static int count() {
        return ALL.size();
    }

    static void clear() {
        ALL.clear();
    }

    private static void add(Piece p) {
        if (ALL.size() >= MOST) ALL.subList(0, 40).clear();                                              // the oldest go first
        p.xo = p.x;
        p.yo = p.y;
        p.zo = p.z;
        p.turnO.set(p.turn);
        ALL.add(p);
    }

    static float much() {
        return Config.amount == 0 ? 0.55F : Config.amount == 2 ? 1.7F : 1.0F;
    }

    /** A block is gone: here is what is left of it. hit: which side it was struck on, or null. */
    static void shatter(Minecraft mc, BlockPos pos, BlockState state, @Nullable Direction hit, float part) {
        shatter(mc, pos, state, hit, part, null, null);
    }

    /** @param turned how the block is turned, and @param middle where it is, if not as it stands in the world */
    static void shatter(Minecraft mc, BlockPos pos, BlockState state, @Nullable Direction hit, float part, @Nullable Quaternionf turned, @Nullable Vec3 middle) {
        Material m = Material.of(mc.level, pos, state);
        Skin skin = Skin.of(state);
        VoxelShape shape = state.getShape(mc.level, pos);
        if (shape.isEmpty()) return;
        double away = mc.gameRenderer.mainCamera().position().distanceTo(Vec3.atCenterOf(pos));
        if (away > 64) return;
        float much = much() * part * (away > 28 ? 0.5F : 1.0F);
        if (m.flakes() || !skin.solid() && m != Material.GLASS) {
            flakes(pos, state, skin, m, shape.bounds(), Math.round((m == Material.LEAVES ? 30 : 13) * much), 1.0F);
            return;
        }
        int bright = bright(mc, pos);
        List<AABB> boxes = shape.toAabbs();
        double volume = 0;
        for (AABB b : boxes) volume += b.getXsize() * b.getYsize() * b.getZsize();
        int done = 0;
        for (AABB b : boxes) {
            if (++done > 8) break;
            double v = b.getXsize() * b.getYsize() * b.getZsize();
            Vector3f at = hit == null ? null : new Vector3f((float) (b.minX + b.maxX) / 2, (float) (b.minY + b.maxY) / 2, (float) (b.minZ + b.maxZ) / 2)
                    .add((float) (hit.getStepX() * b.getXsize() * 0.45), (float) (hit.getStepY() * b.getYsize() * 0.45), (float) (hit.getStepZ() * b.getZsize() * 0.45));
            if (m == Material.GLASS) {
                glass(pos, state, b, much, at);
                continue;
            }
            int n = Math.max(3, Math.round(m.pieces * much * (float) Math.sqrt(v / volume) * (float) Math.max(0.45, Math.cbrt(Math.min(1, v)))));
            for (List<Fracture.Side> sides : Fracture.shatter(b, n, m.grain, axis(state), at, RANDOM)) {
                Piece p = piece(pos, sides, skin, m);
                if (p == null) continue;
                p.sound = state.getSoundType();
                Vector3f out = new Vector3f((float) (p.x - pos.getX() - 0.5), (float) (p.y - pos.getY() - 0.5), (float) (p.z - pos.getZ() - 0.5));
                if (turned != null && middle != null) {
                    turned.transform(out);
                    p.turn.set(turned);
                    p.x = middle.x + out.x;
                    p.y = middle.y + out.y;
                    p.z = middle.z + out.z;
                }
                p.bright = bright;
                p.end = m == Material.GRAINS ? 0.22F + RANDOM.nextFloat() * 0.26F : m == Material.EARTH ? 0.5F + RANDOM.nextFloat() * 0.22F : 0.62F + RANDOM.nextFloat() * 0.2F;
                if (m == Material.GRAINS) p.life = p.life * 2 / 3;
                launch(p, out, hit, m.thrown);
                add(p);
            }
        }
    }

    private static Direction.Axis axis(BlockState s) {
        return s.hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.AXIS) ? s.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.AXIS) : Direction.Axis.Y;
    }

    private static void launch(Piece p, Vector3f out, @Nullable Direction hit, float power) {
        if (out.lengthSquared() < 1.0E-4F) out.set(0, 0.1F, 0);
        // Small pieces fly further.
        float k = power * (0.55F + RANDOM.nextFloat() * 0.8F) * Math.clamp(1.35F - p.size * 1.6F, 0.6F, 1.35F);
        out.normalize().mul(k);
        p.vx = out.x + gauss(0.014F);
        p.vy = out.y * 0.8F + 0.05F + RANDOM.nextFloat() * 0.09F;
        p.vz = out.z + gauss(0.014F);
        if (hit != null) {
            p.vx += hit.getStepX() * power * (0.4F + RANDOM.nextFloat() * 0.7F);
            p.vy += Math.min(0, hit.getStepY()) * power * 0.3F;
            p.vz += hit.getStepZ() * power * (0.4F + RANDOM.nextFloat() * 0.7F);
        }
        spin(p, 0.10F + RANDOM.nextFloat() * 0.32F);
    }

    private static float gauss(float k) {
        return (float) RANDOM.nextGaussian() * k;
    }

    private static void spin(Piece p, float speed) {
        p.axis.set(gauss(1), gauss(1), gauss(1));
        if (p.axis.lengthSquared() < 0.01F) p.axis.set(0, 1, 0);
        p.axis.normalize();
        p.spin = speed;
    }

    /** Makes a piece out of its sides, which are where they were in the block. */
    private static @Nullable Piece piece(BlockPos pos, List<Fracture.Side> sides, Skin skin, Material m) {
        Vector3f mid = new Vector3f();
        int corners = 0, quads = 0;
        for (Fracture.Side s : sides) {
            for (Vector3f c : s.corners()) mid.add(c);
            corners += s.corners().length;
            quads += (s.corners().length - 1) / 2;
        }
        if (corners == 0) return null;
        mid.div(corners);
        Piece p = new Piece();
        p.points = new float[quads * 20];
        p.normals = new float[quads * 3];
        p.colours = new int[quads];
        p.areas = new float[quads];
        int q = 0;
        float far = 0;
        int inside = ARGB.scaleRGB(skin.colour(skin.insideTint, pos, true), 0.88F);
        for (Fracture.Side s : sides) {
            Skin.Face face = s.outside() == null ? null : skin.faces[s.outside().ordinal()];
            float area = 0;
            for (int i = 1; i + 1 < s.corners().length; i++) area += new Vector3f(s.corners()[i]).sub(s.corners()[0]).cross(new Vector3f(s.corners()[i + 1]).sub(s.corners()[0])).length();
            int colour = face == null ? inside : skin.colour(face.tint(), pos, false);
            for (int i = 1; i + 1 < s.corners().length; i += 2, q++) {
                p.normals[q * 3] = s.normal().x;
                p.normals[q * 3 + 1] = s.normal().y;
                p.normals[q * 3 + 2] = s.normal().z;
                p.colours[q] = colour;
                p.areas[q] = area;
                for (int k = 0; k < 4; k++) {
                    Vector3f c = s.corners()[k == 0 ? 0 : Math.min(i + k - 1, s.corners().length - 1)];
                    int o = q * 20 + k * 5;
                    p.points[o] = c.x - mid.x;
                    p.points[o + 1] = c.y - mid.y;
                    p.points[o + 2] = c.z - mid.z;
                    far = Math.max(far, c.distance(mid));
                    if (face != null) {
                        p.points[o + 3] = face.u(c);
                        p.points[o + 4] = face.v(c);
                    } else {
                        // The picture lies on a break straight from the side it faces most.
                        float x = Math.abs(s.normal().x), y = Math.abs(s.normal().y), z = Math.abs(s.normal().z);
                        float u = y >= x && y >= z ? c.x : x >= z ? c.z : c.x, v = y >= x && y >= z ? c.z : 1 - c.y;
                        p.points[o + 3] = skin.inside.getU(Math.clamp(u, 0.001F, 0.999F));
                        p.points[o + 4] = skin.inside.getV(Math.clamp(v, 0.001F, 0.999F));
                    }
                }
            }
        }
        if (far < 0.012F) return null;
        float widest = 1.0E-6F;
        for (float a : p.areas) widest = Math.max(widest, a);
        for (int i = 0; i < quads; i++) p.areas[i] /= widest;
        p.of = m;
        p.size = far;
        p.wide = far * 0.55F;
        p.x = pos.getX() + mid.x;
        p.y = pos.getY() + mid.y;
        p.z = pos.getZ() + mid.z;
        p.from = pos;
        p.life = 60 + RANDOM.nextInt(50) + (int) (far * 90);
        return p;
    }

    /** Panes break into flat shards. A block of glass is hollow: only its six sides break. */
    private static void glass(BlockPos pos, BlockState state, AABB b, float much, @Nullable Vector3f hit) {
        List<AABB> plates = new ArrayList<>();
        double thin = 0.035;
        if (Math.min(b.getXsize(), Math.min(b.getYsize(), b.getZsize())) < 0.3) plates.add(b);
        else {
            plates.add(new AABB(b.minX, b.minY, b.minZ, b.maxX, b.minY + thin, b.maxZ));
            plates.add(new AABB(b.minX, b.maxY - thin, b.minZ, b.maxX, b.maxY, b.maxZ));
            plates.add(new AABB(b.minX, b.minY, b.minZ, b.minX + thin, b.maxY, b.maxZ));
            plates.add(new AABB(b.maxX - thin, b.minY, b.minZ, b.maxX, b.maxY, b.maxZ));
            plates.add(new AABB(b.minX, b.minY, b.minZ, b.maxX, b.maxY, b.minZ + thin));
            plates.add(new AABB(b.minX, b.minY, b.maxZ - thin, b.maxX, b.maxY, b.maxZ));
        }
        Minecraft mc = Minecraft.getInstance();
        boolean stained = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath().contains("stained") || !state.is(net.minecraft.tags.BlockTags.IMPERMEABLE);
        int colour = stained && state.getMapColor(mc.level, pos).col != 0 ? ARGB.opaque(ARGB.srgbLerp(0.25F, state.getMapColor(mc.level, pos).col, 0xFFFFFF)) : 0xFFE4F1F4;
        Skin skin = Skin.of(state);
        for (AABB plate : plates) {
            int n = Math.max(3, Math.round((plates.size() == 1 ? 13 : 7) * much * (float) Math.sqrt(Math.max(plate.getXsize(), plate.getZsize()) * plate.getYsize() + 0.1)));
            for (List<Fracture.Side> sides : Fracture.shatter(plate, n, 1.0F, Direction.Axis.Y, hit, RANDOM)) {
                Piece p = piece(pos, sides, skin, Material.GLASS);
                if (p == null) continue;
                p.glass = true;
                for (int q = 0; q < p.colours.length; q++) {
                    p.colours[q] = colour;
                    float du = RANDOM.nextFloat() * 0.5F, dv = RANDOM.nextFloat() * 0.5F;
                    for (int k = 0; k < 4; k++) {
                        int o = q * 20 + k * 5;
                        p.points[o + 3] = du + 0.25F + p.points[o] * 0.5F;
                        p.points[o + 4] = dv + 0.25F + (p.points[o + 1] + p.points[o + 2]) * 0.35F;
                    }
                }
                p.sound = state.getSoundType();
                p.bright = bright(mc, pos);
                launch(p, new Vector3f((float) (p.x - pos.getX() - 0.5), (float) (p.y - pos.getY() - 0.5), (float) (p.z - pos.getZ() - 0.5)), null, Material.GLASS.thrown * 0.7F);
                add(p);
            }
        }
    }

    /** Leaves, petals and stalks: flat bits that sail down. */
    static void flakes(BlockPos pos, BlockState state, Skin skin, Material m, AABB b, int count, float power) {
        int colour = skin.bitsColour(pos);
        for (int i = 0; i < count; i++) {
            Vec3 at = new Vec3(pos.getX() + b.minX + RANDOM.nextDouble() * b.getXsize(), pos.getY() + b.minY + RANDOM.nextDouble() * b.getYsize(), pos.getZ() + b.minZ + RANDOM.nextDouble() * b.getZsize());
            Vector3f out = new Vector3f((float) (at.x - pos.getX() - 0.5), (float) (at.y - pos.getY() - 0.4), (float) (at.z - pos.getZ() - 0.5));
            flake(at, out.mul(0.17F * power), pos, skin.bits, colour, m);
        }
    }

    static void flake(Vec3 at, Vector3f speed, BlockPos from, TextureAtlasSprite sprite, int colour, Material m) {
        Piece p = new Piece();
        float w = (m == Material.LEAVES ? 0.105F : 0.08F) * (0.7F + RANDOM.nextFloat() * 0.7F);
        float u = RANDOM.nextInt(4) / 4.0F, v = RANDOM.nextInt(4) / 4.0F;
        // Bent along the middle, so that it is never only a line.
        float bend = w * 0.35F;
        p.points = new float[40];
        p.normals = new float[] {-0.3F, 0.95F, 0, 0.3F, 0.95F, 0};
        p.colours = new int[] {ARGB.scaleRGB(colour, 0.92F), colour};
        for (int half = 0; half < 2; half++) {
            float x0 = half == 0 ? -w : 0, x1 = half == 0 ? 0 : w, y0 = half == 0 ? 0 : bend, y1 = half == 0 ? bend : 0, u0 = half == 0 ? 0 : 0.5F, u1 = u0 + 0.5F;
            float[][] c = {{x0, y0, -w, u0, 0}, {x0, y0, w, u0, 1}, {x1, y1, w, u1, 1}, {x1, y1, -w, u1, 0}};
            for (int k = 0; k < 4; k++) {
                int o = half * 20 + k * 5;
                p.points[o] = c[k][0];
                p.points[o + 1] = c[k][1];
                p.points[o + 2] = c[k][2];
                p.points[o + 3] = sprite.getU(u + Math.clamp(c[k][3], 0.01F, 0.99F) / 4.0F);
                p.points[o + 4] = sprite.getV(v + Math.clamp(c[k][4], 0.01F, 0.99F) / 4.0F);
            }
        }
        p.of = m;
        p.flake = true;
        p.size = w;
        p.wide = 0.02F;
        p.x = at.x;
        p.y = at.y;
        p.z = at.z;
        p.vx = speed.x + gauss(0.02F);
        p.vy = speed.y + 0.02F + gauss(0.02F);
        p.vz = speed.z + gauss(0.02F);
        p.from = from;
        p.life = 70 + RANDOM.nextInt(70);
        p.turn.rotationXYZ(RANDOM.nextFloat() * 6.28F, RANDOM.nextFloat() * 6.28F, RANDOM.nextFloat() * 6.28F);
        spin(p, 0.1F + RANDOM.nextFloat() * 0.2F);
        add(p);
    }

    /** Something hits the block and small bits of it fly at whoever does it. */
    static void chip(BlockPos pos, BlockState state, Direction side, Vec3 at, int count) {
        Minecraft mc = Minecraft.getInstance();
        Material m = Material.of(mc.level, pos, state);
        Skin skin = Skin.of(state);
        Vector3f out = new Vector3f(side.getStepX(), side.getStepY(), side.getStepZ());
        for (int i = 0; i < count; i++) {
            Vector3f q = new Vector3f((float) (at.x - pos.getX()), (float) (at.y - pos.getY()), (float) (at.z - pos.getZ()));
            q.add(out.x == 0 ? gauss(0.09F) : 0, out.y == 0 ? gauss(0.09F) : 0, out.z == 0 ? gauss(0.09F) : 0);
            Vector3f speed = new Vector3f(out).mul(0.045F + RANDOM.nextFloat() * 0.07F).add(gauss(0.035F), 0.03F + RANDOM.nextFloat() * 0.05F, gauss(0.035F));
            if (m.flakes() || !skin.solid() && m != Material.GLASS) {
                flake(new Vec3(pos.getX() + q.x, pos.getY() + q.y, pos.getZ() + q.z).add(out.x * 0.05, out.y * 0.05, out.z * 0.05), speed, pos, skin.bits, skin.bitsColour(pos), m);
                continue;
            }
            Piece p = piece(pos, Fracture.chip(q, 0.035F + RANDOM.nextFloat() * RANDOM.nextFloat() * 0.085F, m.grain, axis(state), RANDOM), skin, m);
            if (p == null) continue;
            if (m == Material.GLASS) {
                p.glass = true;
                java.util.Arrays.fill(p.colours, 0xFFE4F1F4);
                for (int k = 0; k < p.points.length; k += 5) {
                    p.points[k + 3] = 0.5F + p.points[k];
                    p.points[k + 4] = 0.5F + p.points[k + 1];
                }
            }
            p.x += out.x * 0.05;
            p.y += out.y * 0.05;
            p.z += out.z * 0.05;
            p.vx = speed.x;
            p.vy = speed.y;
            p.vz = speed.z;
            p.life = 26 + RANDOM.nextInt(30);
            p.bright = LightCoordsUtil.getLightCoords(mc.level, pos.relative(side));
            spin(p, 0.3F + RANDOM.nextFloat() * 0.5F);
            add(p);
        }
    }

    static void tick(Minecraft mc) {
        sounds = 0;
        ALL.removeIf(p -> {
            p.xo = p.x;
            p.yo = p.y;
            p.zo = p.z;
            p.turnO.set(p.turn);
            if (++p.age > p.life) return true;
            if (p.age < 10 || (p.age + p.life) % 8 == 0) {
                p.light = LightCoordsUtil.getLightCoords(mc.level, BlockPos.containing(p.x, p.y + 0.12, p.z));
                if (p.age < 10 || p.light == 0) p.light = brighter(p.light, p.bright);
            }
            if (p.s > p.end) p.s = Math.max(p.end, p.s - (p.of == Material.GRAINS ? 0.14F : 0.05F));
            move(mc, p);
            return p.y < mc.level.getMinY() - 16;
        });
    }

    static int brighter(int a, int b) {
        return LightCoordsUtil.pack(Math.max(LightCoordsUtil.block(a), LightCoordsUtil.block(b)), Math.max(LightCoordsUtil.sky(a), LightCoordsUtil.sky(b)));
    }

    /** The light round a block. In a solid one there is none. */
    private static int bright(Minecraft mc, BlockPos pos) {
        int light = LightCoordsUtil.getLightCoords(mc.level, pos);
        for (Direction d : Direction.values()) light = brighter(light, LightCoordsUtil.getLightCoords(mc.level, pos.relative(d)));
        return light;
    }

    private static void move(Minecraft mc, Piece p) {
        BlockPos in = BlockPos.containing(p.x, p.y, p.z);
        if (p.rests) {
            if ((p.age + p.life) % 5 == 0 && top(mc, p, p.x, p.y - low(p) - 0.06, p.z) == Double.NEGATIVE_INFINITY) p.rests = false;
            else if (p.still > 0) {
                p.still--;
                settle(p);
            }
            if (p.rests) return;
        }
        var fluid = mc.level.getFluidState(in);
        boolean wet = !fluid.isEmpty() && p.y < in.getY() + fluid.getHeight(mc.level, in);
        if (wet) {
            if (fluid.is(FluidTags.LAVA)) p.age = Math.max(p.age, p.life - 8);
            p.vy += p.of.floats() ? 0.018F : -0.010F;
            p.vx *= 0.86F;
            p.vy *= 0.82F;
            p.vz *= 0.86F;
            p.spin *= 0.9F;
        } else if (p.flake) {
            // It falls as a leaf does: never fast, and from side to side.
            p.vy -= 0.012F;
            float sway = 0.0035F * (float) Math.sin(p.age * 0.32F + p.life);
            p.vx = p.vx * 0.90F + sway;
            p.vz = p.vz * 0.90F + 0.0035F * (float) Math.cos(p.age * 0.27F + p.life * 2);
            p.vy *= 0.88F;
        } else {
            p.vy -= 0.046F;
            p.vx *= 0.985F;
            p.vy *= 0.985F;
            p.vz *= 0.985F;
        }
        double floor = 0;
        boolean landed = false;
        // First sideways, then up and down.
        double nx = p.x + p.vx, nz = p.z + p.vz;
        if (blocked(mc, p, nx + Math.signum(p.vx) * p.wide, p.y, p.z)) {
            p.vx *= -0.4F;
            nx = p.x;
        }
        if (blocked(mc, p, nx, p.y, nz + Math.signum(p.vz) * p.wide)) {
            p.vz *= -0.4F;
            nz = p.z;
        }
        double ny = p.y + p.vy, low = low(p);
        if (p.vy <= 0) {
            floor = top(mc, p, nx, ny - low, nz);
            if (floor != Double.NEGATIVE_INFINITY && floor <= p.y - low + 0.35) {
                landed = true;
                ny = floor + low;
            }
        } else if (blocked(mc, p, nx, ny + p.wide, nz)) {
            p.vy = 0;
            ny = p.y;
        }
        p.x = nx;
        p.y = ny;
        p.z = nz;
        if (p.spin != 0) p.turn.premul(new Quaternionf().rotationAxis(p.spin, p.axis)).normalize();
        if (!landed) return;
        float fell = -p.vy;
        if (!p.hit && fell > 0.12F) sound(mc, p, fell);
        p.hit = true;
        p.vy = fell > 0.09F ? fell * p.of.bounce * (0.7F + RANDOM.nextFloat() * 0.6F) : 0;
        float grip = p.of == Material.GRAINS || p.of == Material.EARTH ? 0.45F : 0.68F;
        p.vx *= grip;
        p.vz *= grip;
        float flat = (float) Math.sqrt(p.vx * p.vx + p.vz * p.vz);
        if (p.vy > 0.03F || flat > 0.022F) {
            // It rolls the way it goes.
            if (flat > 0.01F) p.axis.set(p.vz / flat, 0, -p.vx / flat);
            p.spin = Math.min(0.7F, flat / Math.max(0.05F, p.size) * 0.8F + p.vy);
        } else {
            p.vx = p.vy = p.vz = 0;
            p.spin = 0;
            p.rests = true;
            p.still = 14;
            settle(p);
        }
        // Its lowest corner is another one now.
        p.y = floor + low(p);
    }

    /** Tips over onto the side it is nearest to lying on. */
    private static void settle(Piece p) {
        double floor = p.y - low(p);
        Vector3f best = new Vector3f(), n = new Vector3f();
        float most = -2;
        for (int i = 0; i < p.normals.length; i += 3) {
            p.turn.transform(n.set(p.normals[i], p.normals[i + 1], p.normals[i + 2]));
            if (p.flake && n.y > 0) n.negate();
            float good = -n.y * 0.55F + (p.flake ? 0 : p.areas[i / 3]);
            if (good > most) {
                most = good;
                best.set(n);
            }
        }
        if (best.y < -0.9995F) {
            p.still = 0;
            return;
        }
        Quaternionf to = new Quaternionf().rotationTo(best, new Vector3f(0, -1, 0));
        p.turn.premul(new Quaternionf().slerp(to, p.still <= 1 ? 1.0F : 0.12F + 0.03F * (14 - p.still))).normalize();
        p.y = floor + low(p);
    }

    /** How far its lowest corner is under its middle. */
    private static double low(Piece p) {
        // The second row of the rotation is all that says how high something is.
        Quaternionf q = p.turn;
        float a = 2 * (q.x * q.y + q.w * q.z), b = 1 - 2 * (q.x * q.x + q.z * q.z), c = 2 * (q.y * q.z - q.w * q.x);
        float low = 0;
        for (int i = 0; i < p.points.length; i += 5) low = Math.min(low, a * p.points[i] + b * p.points[i + 1] + c * p.points[i + 2]);
        return -low * p.s + (p.flake ? 0.008 : 0.002);
    }

    private static boolean blocked(Minecraft mc, Piece p, double x, double y, double z) {
        return top(mc, p, x, y, z) != Double.NEGATIVE_INFINITY;
    }

    /** The upper side of what is at this point, or minus infinity if there is nothing. */
    private static double top(Minecraft mc, Piece p, double x, double y, double z) {
        BlockPos pos = BlockPos.containing(x, y, z);
        if (p.age < 4 && pos.equals(p.from)) return Double.NEGATIVE_INFINITY;                              // it came out of there
        BlockState s = mc.level.getBlockState(pos);
        if (s.isAir()) return Double.NEGATIVE_INFINITY;
        VoxelShape shape = s.getCollisionShape(mc.level, pos);
        if (shape.isEmpty()) return Double.NEGATIVE_INFINITY;
        if (s.isCollisionShapeFullBlock(mc.level, pos)) return pos.getY() + 1.0;
        double fx = x - pos.getX(), fy = y - pos.getY(), fz = z - pos.getZ(), top = Double.NEGATIVE_INFINITY;
        for (AABB b : shape.toAabbs()) if (b.contains(fx, fy, fz)) top = Math.max(top, pos.getY() + b.maxY);
        return top;
    }

    private static void sound(Minecraft mc, Piece p, float fell) {
        if (!Config.landingSounds || p.flake || p.sound == null || p.size < 0.11F || sounds >= 2 || RANDOM.nextInt(3) != 0) return;
        if (mc.gameRenderer.mainCamera().position().distanceToSqr(p.x, p.y, p.z) > 14 * 14) return;
        sounds++;
        float volume = Math.min(0.34F, 0.10F + fell * 0.35F + p.size * 0.25F);
        mc.getSoundManager().play(new SimpleSoundInstance(p.sound.getHitSound(), SoundSource.BLOCKS, volume, Math.clamp(1.55F - p.size * 1.9F, 0.75F, 1.6F) * (0.92F + RANDOM.nextFloat() * 0.16F), RANDOM, p.x, p.y, p.z));
    }

    static void submit(LevelRenderContext context) {
        if (ALL.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        float partial = mc.isPaused() ? 1.0F : mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);
        Vec3 cam = mc.gameRenderer.mainCamera().position();
        boolean glass = false, other = false;
        for (Piece p : ALL) if (p.glass) glass = true; else other = true;
        List<Piece> now = List.copyOf(ALL);
        if (other) context.submitNodeCollector().submitCustomGeometry(context.poseStack(), RenderTypes.entityCutout(TextureAtlas.LOCATION_BLOCKS), (pose, to) -> {
            for (Piece p : now) if (!p.glass) draw(p, to, cam, partial);
        });
        if (glass && !ShaderPacks.drawingShadows()) context.submitNodeCollector().submitCustomGeometry(context.poseStack(), RenderTypes.entityTranslucent(SHARD), (pose, to) -> {
            for (Piece p : now) if (p.glass) draw(p, to, cam, partial);
        });
    }

    private static void draw(Piece p, VertexConsumer to, Vec3 cam, float partial) {
        float x = (float) (p.xo + (p.x - p.xo) * partial - cam.x), y = (float) (p.yo + (p.y - p.yo) * partial - cam.y), z = (float) (p.zo + (p.z - p.zo) * partial - cam.z);
        // They get smaller at the end instead of vanishing.
        float size = Math.clamp((p.life - p.age - partial + 1) / 9.0F, 0.0F, 1.0F);
        if (size <= 0.01F) return;
        if (size < 1 && p.rests) y -= (float) low(p) * (1 - size);
        Quaternionf q = new Quaternionf(p.turnO).nlerp(p.turn, partial);
        Vector3f v = new Vector3f(), n = new Vector3f();
        int light = p.light < 0 ? brighter(LightCoordsUtil.getLightCoords(Minecraft.getInstance().level, BlockPos.containing(p.x, p.y + 0.12, p.z)), p.bright) : p.light;
        for (int i = 0; i < p.colours.length; i++) {
            q.transform(n.set(p.normals[i * 3], p.normals[i * 3 + 1], p.normals[i * 3 + 2]));
            if (p.flake && n.y < 0) n.negate();
            for (int k = 0; k < 4; k++) {
                int o = i * 20 + k * 5;
                q.transform(v.set(p.points[o], p.points[o + 1], p.points[o + 2])).mul(size * p.s);
                to.addVertex(x + v.x, y + v.y, z + v.z, p.colours[i], p.points[o + 3], p.points[o + 4], OverlayTexture.NO_OVERLAY, light, n.x, n.y, n.z);
            }
        }
    }
}
