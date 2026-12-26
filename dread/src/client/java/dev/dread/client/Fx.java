package dev.dread.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import java.util.HashMap;
import java.util.Map;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.renderer.OrderedSubmitNodeCollector;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * What the effects are painted with: pictures of real smoke, fire and rock, instead of plain colours. There are two kinds.
 * {@link #matter} lies in the light of the place it is in and covers what is behind it; {@link #light} only adds to it.
 */
final class Fx {
    /** Pictures of light are on black, because black is nothing. */
    private static final RenderPipeline LIGHT = RenderPipelines.register(RenderPipeline.builder(RenderPipelines.ENTITY_NO_LIGHTMAP_SNIPPET, RenderPipelines.EYES_SNIPPET)
            .withLocation(Identifier.fromNamespaceAndPath("dread", "pipeline/fx_light")).withFragmentShader(Identifier.fromNamespaceAndPath("dread", "core/glow"))
            .withColorTargetState(new ColorTargetState(BlendFunction.ADDITIVE))
            .withDepthStencilState(new DepthStencilState(DepthStencilState.DEFAULT.depthTest(), false)).withCull(false).build());
    private static final RenderPipeline MATTER = RenderPipelines.register(RenderPipeline.builder(RenderPipelines.ENTITY_SNIPPET)
            .withLocation(Identifier.fromNamespaceAndPath("dread", "pipeline/fx_matter")).withShaderDefine("NO_CARDINAL_LIGHTING").withShaderDefine("NO_OVERLAY")
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withDepthStencilState(new DepthStencilState(DepthStencilState.DEFAULT.depthTest(), false)).withCull(false).build());
    private static final Map<String, RenderType> LIGHTS = new HashMap<>(), MATTERS = new HashMap<>();

    static {
        // Tells Iris what these are, so that a shader pack draws them as it draws glowing eyes and ghosts.
        if (FabricLoader.getInstance().isModLoaded("iris")) {
            try {
                Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi"), program = Class.forName("net.irisshaders.iris.api.v0.IrisProgram");
                Object iris = api.getMethod("getInstance").invoke(null);
                var assign = api.getMethod("assignPipeline", RenderPipeline.class, program);
                assign.invoke(iris, LIGHT, program.getField("EMISSIVE_ENTITIES").get(null));
                assign.invoke(iris, MATTER, program.getField("ENTITIES_TRANSLUCENT").get(null));
            } catch (ReflectiveOperationException | RuntimeException e) {
                dev.dread.DreadMod.LOG.warn("Iris doesn't know Dread's effects", e);
            }
        }
    }

    private Fx() {}

    private static Identifier picture(String name) {
        return Identifier.fromNamespaceAndPath("dread", "textures/fx/" + name + ".png");
    }

    static RenderType light(String name) {
        return LIGHTS.computeIfAbsent(name, n -> RenderType.create("dread_fx_light", RenderSetup.builder(LIGHT).setOitPipelines(RenderPipelines.OIT_EYES)
                .withTexture("Sampler0", picture(n)).createRenderSetup()));
    }

    static RenderType matter(String name) {
        return MATTERS.computeIfAbsent(name, n -> RenderType.create("dread_fx_matter", RenderSetup.builder(MATTER).setOitPipelines(RenderPipelines.OIT_ENTITY)
                .withTexture("Sampler0", picture(n)).useLightmap().useOverlay().sortOnUpload().createRenderSetup()));
    }

    /** Rock: covers everything, and lies in the light of its place. */
    static RenderType solid(String name) {
        return RenderTypes.entityCutout(picture(name));
    }

    static void draw(OrderedSubmitNodeCollector to, PoseStack pose, RenderType type, SubmitNodeCollector.CustomGeometryRenderer shape) {
        if (!ShaderPacks.drawingShadows()) to.submitCustomGeometry(pose, type, shape);
    }

    /**
     * Something that burns. A shader pack takes the colour out of what is dim at night, and a fire is never that, so under one
     * it is drawn twice.
     */
    static void fire(OrderedSubmitNodeCollector to, PoseStack pose, String name, SubmitNodeCollector.CustomGeometryRenderer shape) {
        for (int i = ShaderPacks.on() ? 2 : 1; i > 0; i--) draw(to, pose, light(name), shape);
    }

    /** The light of a place where something burns, and how much, from 0 to 1. */
    static int burning(int light, float much) {
        return LightCoordsUtil.withBlock(light, Math.max(LightCoordsUtil.block(light), Math.round(15.0F * Math.clamp(much, 0.0F, 1.0F))));
    }

    /** How much colour makes this much light. A pack reads colours as a screen shows them, the game takes them as they are. */
    static float dim(float light) {
        float l = Math.clamp(light, 0.0F, 1.0F);
        return ShaderPacks.on() ? (float) Math.pow(l, 1.0 / 2.2) : l;
    }

    static void point(VertexConsumer to, double x, double y, double z, float u, float v, float r, float g, float b, float a, int light) {
        to.addVertex((float) x, (float) y, (float) z).setColor(Math.clamp(r, 0.0F, 1.0F), Math.clamp(g, 0.0F, 1.0F), Math.clamp(b, 0.0F, 1.0F), Math.clamp(a, 0.0F, 1.0F))
                .setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(0.0F, 1.0F, 0.0F);
    }

    static void glow(VertexConsumer to, Vec3 at, float u, float v, float r, float g, float b, float much) {
        float k = dim(much);
        point(to, at.x, at.y, at.z, u, v, r * k, g * k, b * k, 1.0F, LightCoordsUtil.FULL_BRIGHT);
    }

    /** A glow lying on the ground. */
    static void flat(VertexConsumer to, Vec3 at, float size, float r, float g, float b, float much) {
        glow(to, at.add(-size, 0, -size), 0, 0, r, g, b, much);
        glow(to, at.add(-size, 0, size), 0, 1, r, g, b, much);
        glow(to, at.add(size, 0, size), 1, 1, r, g, b, much);
        glow(to, at.add(size, 0, -size), 1, 0, r, g, b, much);
    }

    /** A line of light from here to there that always shows you its flat side, given how bright it is at both ends. */
    static void beam(VertexConsumer to, Vec3 a, Vec3 b, float wideA, float wideB, float r, float g, float bl, float muchA, float muchB) {
        Vec3 side = b.subtract(a).cross(a.add(b));
        if (side.lengthSqr() < 1.0E-10) return;
        side = side.normalize();
        glow(to, a.subtract(side.scale(wideA)), 0, 0.5F, r, g, bl, muchA);
        glow(to, a.add(side.scale(wideA)), 1, 0.5F, r, g, bl, muchA);
        glow(to, b.add(side.scale(wideB)), 1, 0.5F, r, g, bl, muchB);
        glow(to, b.subtract(side.scale(wideB)), 0, 0.5F, r, g, bl, muchB);
    }

    /**
     * One picture out of a sheet of six by six, upright or facing you.
     *
     * @param frame which one; between two of them both are drawn, each as much as it is nearer
     * @param top how much of its brightness is left at the upper edge
     */
    static void frame(VertexConsumer to, Vec3 at, Vec3 right, Vec3 up, float frame, boolean mirrored, float r, float g, float b, float a, int light, boolean shines, float top) {
        frame(to, at, right, up, frame, mirrored, r, g, b, a, light, shines, top, 0.0F);
    }

    /** @param fire how much something burning under it lights it, 0 to 1: its lower edge has the colour and the light of that */
    static void frame(VertexConsumer to, Vec3 at, Vec3 right, Vec3 up, float frame, boolean mirrored, float r, float g, float b, float a, int light, boolean shines, float top, float fire) {
        int first = Math.floorMod((int) frame, 36), next = (first + 1) % 36;
        float between = Math.clamp(frame - (int) frame, 0.0F, 1.0F);
        one(to, at, right, up, first, mirrored, r, g, b, a * (1.0F - between), light, shines, top, fire);
        if (between > 0.02F) one(to, at, right, up, next, mirrored, r, g, b, a * between, light, shines, top, fire);
    }

    private static void one(VertexConsumer to, Vec3 at, Vec3 right, Vec3 up, int frame, boolean mirrored, float r, float g, float b, float a, int light, boolean shines, float top, float fire) {
        if (a <= 0.004F) return;
        float u0 = (frame % 6 + 0.01F) / 6.0F, u1 = (frame % 6 + 0.99F) / 6.0F, v0 = (frame / 6 + 0.01F) / 6.0F, v1 = (frame / 6 + 0.99F) / 6.0F;
        if (mirrored) {
            float swap = u0;
            u0 = u1;
            u1 = swap;
        }
        float low = 1.0F, high = top;
        if (shines) {
            low = dim(a);
            high = dim(a * top);
            a = 1.0F;
        }
        float lr = Mth.lerp(fire, r, 1.0F) * low, lg = Mth.lerp(fire, g, 0.50F) * low, lb = Mth.lerp(fire, b, 0.20F) * low;
        int under = fire > 0.0F ? burning(light, fire * 2.0F) : light;
        point(to, at.x - right.x - up.x, at.y - right.y - up.y, at.z - right.z - up.z, u0, v1, lr, lg, lb, a, under);
        point(to, at.x + right.x - up.x, at.y + right.y - up.y, at.z + right.z - up.z, u1, v1, lr, lg, lb, a, under);
        point(to, at.x + right.x + up.x, at.y + right.y + up.y, at.z + right.z + up.z, u1, v0, r * high, g * high, b * high, a, light);
        point(to, at.x - right.x + up.x, at.y - right.y + up.y, at.z - right.z + up.z, u0, v0, r * high, g * high, b * high, a, light);
    }
}
