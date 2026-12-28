package dev.crumble.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Dust in the colour of what broke. Every puff is a short film of real smoke behaviour (made for Dread), six by six pictures. */
final class Dust {
    private static final int MOST = 160;
    private static final List<Puff> ALL = new ArrayList<>();
    private static final Identifier PICTURE = Identifier.fromNamespaceAndPath("crumble", "textures/fx/puff.png");
    private static final RenderPipeline PIPELINE = RenderPipelines.register(RenderPipeline.builder(RenderPipelines.ENTITY_SNIPPET)
            .withLocation(Identifier.fromNamespaceAndPath("crumble", "pipeline/dust")).withShaderDefine("NO_CARDINAL_LIGHTING").withShaderDefine("NO_OVERLAY")
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withDepthStencilState(new DepthStencilState(DepthStencilState.DEFAULT.depthTest(), false)).withCull(false).build());
    private static final RenderType TYPE = RenderType.create("crumble_dust", RenderSetup.builder(PIPELINE).setOitPipelines(RenderPipelines.OIT_ENTITY)
            .withTexture("Sampler0", PICTURE).useLightmap().useOverlay().sortOnUpload().createRenderSetup());

    static {
        ShaderPacks.translucent(PIPELINE);
    }

    private static final class Puff {
        Vec3 pos, posO, speed;
        float size, grow, r, g, b, a, turn;
        boolean mirrored;
        int life, age;
    }

    private Dust() {}

    static void clear() {
        ALL.clear();
    }

    static int count() {
        return ALL.size();
    }

    static void puff(Vec3 at, Vec3 speed, float size, int life, float alpha, int colour) {
        if (ALL.size() >= MOST) ALL.removeFirst();
        Puff p = new Puff();
        p.pos = p.posO = at;
        p.speed = speed;
        p.size = size;
        p.grow = size * 0.028F;
        p.life = life;
        p.a = alpha;
        // Dust is paler than what it was.
        float shade = 0.90F + Pieces.RANDOM.nextFloat() * 0.2F;
        p.r = Math.min(1, (0.16F + 0.84F * ARGB.red(colour) / 255.0F) * shade);
        p.g = Math.min(1, (0.15F + 0.84F * ARGB.green(colour) / 255.0F) * shade);
        p.b = Math.min(1, (0.13F + 0.84F * ARGB.blue(colour) / 255.0F) * shade);
        p.turn = Pieces.RANDOM.nextFloat() * 6.2832F;
        p.mirrored = Pieces.RANDOM.nextBoolean();
        ALL.add(p);
    }

    /** The dust of a whole block, or of a part of it. */
    static void cloud(Minecraft mc, BlockPos pos, BlockState state, float power) {
        Material m = Material.of(mc.level, pos, state);
        if (m.dust * power <= 0.02F) return;
        Skin skin = Skin.of(state);
        int colour = ARGB.multiply(skin.dust, skin.colour(skin.insideTint, pos, true));
        Vec3 mid = Vec3.atLowerCornerOf(pos).add(state.getShape(mc.level, pos).bounds().getCenter());
        var r = Pieces.RANDOM;
        int n = Math.max(1, Math.round((2 + 4 * m.dust) * Math.min(1.3F, power) * (Config() ? 1 : 0.6F)));
        for (int i = 0; i < n; i++) {
            Vec3 out = new Vec3(r.nextGaussian(), r.nextGaussian() * 0.6, r.nextGaussian()).scale(0.17);
            puff(mid.add(out), out.scale(0.10).add(0, 0.006, 0), (0.42F + r.nextFloat() * 0.34F) * (0.7F + 0.3F * power), 17 + r.nextInt(16), 0.30F + 0.36F * m.dust, colour);
        }
    }

    private static boolean Config() {
        return dev.crumble.Config.amount > 0;
    }

    static void tick() {
        ALL.removeIf(p -> {
            p.posO = p.pos;
            p.pos = p.pos.add(p.speed);
            p.speed = p.speed.multiply(0.91, 0.95, 0.91);
            return ++p.age > p.life;
        });
    }

    static void submit(LevelRenderContext context) {
        if (ALL.isEmpty() || ShaderPacks.drawingShadows()) return;
        Minecraft mc = Minecraft.getInstance();
        float partial = mc.isPaused() ? 1.0F : mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);
        var camera = mc.gameRenderer.mainCamera();
        Vec3 cam = camera.position(), left = new Vec3(camera.leftVector()), up = new Vec3(camera.upVector());
        List<Puff> now = new ArrayList<>(ALL);
        now.sort(Comparator.comparingDouble(p -> -p.pos.distanceToSqr(cam)));
        context.submitNodeCollector().order(3).submitCustomGeometry(context.poseStack(), TYPE, (pose, to) -> {
            for (Puff p : now) draw(mc, to, p, partial, cam, left, up);
        });
    }

    private static void draw(Minecraft mc, VertexConsumer to, Puff p, float partial, Vec3 cam, Vec3 left, Vec3 up) {
        Vec3 at = p.posO.lerp(p.pos, partial).subtract(cam);
        float age = p.age + partial, size = p.size + p.grow * age;
        double c = Math.cos(p.turn) * size, s = Math.sin(p.turn) * size;
        Vec3 right = left.scale(-c).add(up.scale(s)), top = left.scale(s).add(up.scale(c));
        // As it comes close it thins out, before you see that it is a picture.
        float near = Math.clamp(((float) at.length() - 0.55F - size * 0.3F) / (0.7F + size * 0.5F), 0.0F, 1.0F);
        float t = Math.clamp(age / p.life, 0.0F, 1.0F), a = p.a * near * Math.min(1.0F, age / 1.5F) * Math.min(1.0F, (1 - t) * 3.0F);
        if (a <= 0.004F) return;
        int light = LightCoordsUtil.getLightCoords(mc.level, BlockPos.containing(p.pos.x, p.pos.y + 0.3, p.pos.z));
        float frame = 35.0F * (float) Math.pow(t, 0.72);
        int first = (int) frame;
        float between = frame - first;
        one(to, at, right, top, first, p, a * (1 - between), light);
        if (between > 0.02F && first < 35) one(to, at, right, top, first + 1, p, a * between, light);
    }

    private static void one(VertexConsumer to, Vec3 at, Vec3 right, Vec3 up, int frame, Puff p, float a, int light) {
        float u0 = (frame % 6 + 0.01F) / 6.0F, u1 = (frame % 6 + 0.99F) / 6.0F, v0 = (frame / 6 + 0.01F) / 6.0F, v1 = (frame / 6 + 0.99F) / 6.0F;
        if (p.mirrored) {
            float swap = u0;
            u0 = u1;
            u1 = swap;
        }
        int colour = ARGB.colorFromFloat(a, p.r, p.g, p.b);
        point(to, at.subtract(right).subtract(up), u0, v1, colour, light);
        point(to, at.add(right).subtract(up), u1, v1, colour, light);
        point(to, at.add(right).add(up), u1, v0, colour, light);
        point(to, at.subtract(right).add(up), u0, v0, colour, light);
    }

    private static void point(VertexConsumer to, Vec3 at, float u, float v, int colour, int light) {
        to.addVertex((float) at.x, (float) at.y, (float) at.z, colour, u, v, OverlayTexture.NO_OVERLAY, light, 0, 1, 0);
    }
}
