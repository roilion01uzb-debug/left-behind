package dev.dread.client.api;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.OrderedSubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Draws a model the way a ghost needs it, which the game's own model drawing can't: see-through by degrees, fading to
 * nothing toward the feet, wavering like cloth under water, and coming apart. When he goes, his skin lets go of him
 * piece by piece from the feet up, every piece two pixels wide, and drifts off; when he comes, the pieces find their way
 * back. It is the same model with the same animation, cut up on the way to the screen, so it works with any skin and any
 * shader pack.
 *
 * <p>Call it from a render layer, where the pose stack already stands in the model.
 */
public final class DreadBody {
    /** Colour, 0 to 1, multiplied with the skin. */
    public float red = 1.0F, green = 1.0F, blue = 1.0F, alpha = 1.0F;
    /** Heights above the ground in blocks: fully there at {@code solidAbove}, gone at {@code goneBelow}. Equal for no fade. */
    public float solidAbove, goneBelow;
    /** 0 whole, 1 completely come apart. */
    public float unravel;
    /** How far the lower half drifts from side to side, in blocks. */
    public float waver;
    /** Ticks, for everything that moves by itself. */
    public float time;
    /** Moves the whole figure, in world directions (for an echo of where he was). */
    public Vec3 offset = Vec3.ZERO;
    /** 1, or a little more for a halo of himself. */
    public float grow = 1.0F;
    public int light;
    private int overlay = OverlayTexture.NO_OVERLAY;
    private boolean even;
    private String only = "";

    public DreadBody color(float r, float g, float b, float a) {
        this.red = r;
        this.green = g;
        this.blue = b;
        this.alpha = a;
        return this;
    }

    /** Nothing below the knees, or wherever you say. */
    public DreadBody fade(float solidAbove, float goneBelow) {
        this.solidAbove = solidAbove;
        this.goneBelow = goneBelow;
        return this;
    }

    public DreadBody unravel(float amount) {
        this.unravel = Mth.clamp(amount, 0.0F, 1.0F);
        return this;
    }

    public DreadBody waver(float amount, float time) {
        this.waver = amount;
        this.time = time;
        return this;
    }

    public DreadBody at(Vec3 offset, float grow) {
        this.offset = offset;
        this.grow = grow;
        return this;
    }

    /** The colour gone out of him: 0 as his skin is, 1 white. */
    public DreadBody pale(float amount) {
        this.overlay = OverlayTexture.pack(Mth.clamp(amount, 0.0F, 1.0F), false);
        return this;
    }

    /** Lit the same from every side, as if there were nothing solid for the light to fall on. */
    public DreadBody even() {
        this.even = true;
        return this;
    }

    /** Just this part of the model ("head", with everything on it), and nothing else. */
    public DreadBody only(String part) {
        this.only = part;
        return this;
    }

    public DreadBody light(int light) {
        this.light = light;
        return this;
    }

    public <S> void submit(Model<? super S> model, S state, PoseStack poseStack, OrderedSubmitNodeCollector collector, RenderType type) {
        if (alpha <= 0.01F || unravel >= 1.0F) return;
        collector.submitCustomGeometry(poseStack, type, (pose, buffer) -> {
            // The model is shared by everybody who uses it, so it takes this one's pose now, when it is really drawn.
            model.setupAnim(state);
            Matrix4f world = new Matrix4f().translation((float) offset.x, (float) offset.y, (float) offset.z).mul(pose.pose());
            if (grow != 1.0F) world.translate(0.0F, 0.75F, 0.0F).scale(grow).translate(0.0F, -0.75F, 0.0F);
            Matrix4f back = new Matrix4f(pose.pose()).invert();
            PoseStack stack = new PoseStack();
            stack.last().set(pose);
            model.root().visit(stack, (p, path, index, cube) -> {
                if (path.contains(only)) cube(cube, p, new Matrix4f(back).mul(p.pose()), world, buffer);
            });
        });
    }

    private void cube(ModelPart.Cube cube, PoseStack.Pose part, Matrix4f toModel, Matrix4f world, VertexConsumer buffer) {
        Vector3f normal = new Vector3f();
        for (ModelPart.Polygon side : cube.polygons) {
            ModelPart.Vertex[] v = side.vertices();
            Vector3f[] c = new Vector3f[4];
            for (int i = 0; i < 4; i++) c[i] = toModel.transformPosition(v[i].worldX(), v[i].worldY(), v[i].worldZ(), new Vector3f());
            part.transformNormal(side.normal(), normal);
            float w = c[0].distance(c[1]), h = c[1].distance(c[2]);
            boolean cut = unravel > 0.0F;
            boolean fades = solidAbove != goneBelow || waver != 0.0F;
            int nu = cut ? Math.max(1, Math.round(w * 8.0F)) : 1;
            int nv = cut ? Math.max(1, Math.round(h * 8.0F)) : 1;
            if (fades && !cut) {
                // Enough rows, along whichever way is down, for the fade to bend.
                if (Math.abs(c[1].y - c[0].y) > Math.abs(c[2].y - c[1].y)) nu = Math.max(1, Math.round(w * 5.0F));
                else nv = Math.max(1, Math.round(h * 5.0F));
            }
            Vector3f out = back(side.normal(), toModel);
            for (int a = 0; a < nu; a++) {
                for (int b = 0; b < nv; b++) tile(v, c, a / (float) nu, (a + 1) / (float) nu, b / (float) nv, (b + 1) / (float) nv, out, normal, world, buffer);
            }
        }
    }

    private static Vector3f back(org.joml.Vector3fc normal, Matrix4f toModel) {
        return toModel.transformDirection(normal, new Vector3f()).normalize();
    }

    private void tile(ModelPart.Vertex[] v, Vector3f[] c, float a0, float a1, float b0, float b1, Vector3f out, Vector3f normal, Matrix4f world, VertexConsumer buffer) {
        float loose = 0.0F, dx = 0.0F, dy = 0.0F, dz = 0.0F;
        Vector3f mid = corner(c, (a0 + a1) * 0.5F, (b0 + b1) * 0.5F, new Vector3f());
        if (unravel > 0.0F) {
            // The feet let go first and the head last, every piece a little early or late.
            float hash = hash(mid.x, mid.y, mid.z);
            float turn = 0.62F * Mth.clamp((1.5F - mid.y) / 2.0F, 0.0F, 1.0F) + 0.38F * hash;
            loose = Mth.clamp((unravel * 1.55F - turn) / 0.55F, 0.0F, 1.0F);
            if (loose >= 1.0F) return;
            float far = loose * loose;
            float swirl = hash * 6.283F + loose * 2.4F;
            dx = out.x * 0.22F * loose + Mth.cos(swirl) * 0.3F * far;
            dy = -0.75F * far * (0.5F + hash) + out.y * 0.1F * loose;
            dz = out.z * 0.22F * loose + Mth.sin(swirl) * 0.3F * far;
        }
        float size = 1.0F - 0.75F * loose;
        Vector3f p = new Vector3f();
        for (int i = 0; i < 4; i++) {
            float a = i == 0 || i == 3 ? a0 : a1;
            float b = i < 2 ? b0 : b1;
            corner(c, a, b, p);
            float height = 1.5F - p.y;
            float solid = 1.0F;
            if (solidAbove != goneBelow) {
                solid = Mth.clamp((height - goneBelow) / (solidAbove - goneBelow), 0.0F, 1.0F);
                solid = solid * solid * (3.0F - 2.0F * solid);
            }
            float low = 1.0F - Mth.clamp(height / 1.5F, 0.0F, 1.0F);
            float sway = waver == 0.0F ? 0.0F : waver * low * low;
            p.x = mid.x + (p.x - mid.x) * size + dx + sway * Mth.sin(time * 0.071F + height * 3.1F);
            p.y = mid.y + (p.y - mid.y) * size + dy;
            p.z = mid.z + (p.z - mid.z) * size + dz + sway * Mth.sin(time * 0.053F + height * 2.3F + 1.9F);
            world.transformPosition(p);
            float u = Mth.lerp(b, Mth.lerp(a, v[0].u(), v[1].u()), Mth.lerp(a, v[3].u(), v[2].u()));
            float w = Mth.lerp(b, Mth.lerp(a, v[0].v(), v[1].v()), Mth.lerp(a, v[3].v(), v[2].v()));
            buffer.addVertex(p.x, p.y, p.z).setColor(red, green, blue, alpha * solid * (1.0F - loose * loose)).setUv(u, w)
                    .setOverlay(overlay).setLight(light).setNormal(even ? 0.0F : normal.x, even ? 1.0F : normal.y, even ? 0.0F : normal.z);
        }
    }

    /** The point this far along the side from corner 0 to 1 (a) and from there to 2 (b). */
    private static Vector3f corner(Vector3f[] c, float a, float b, Vector3f out) {
        float x0 = Mth.lerp(a, c[0].x, c[1].x), x1 = Mth.lerp(a, c[3].x, c[2].x);
        float y0 = Mth.lerp(a, c[0].y, c[1].y), y1 = Mth.lerp(a, c[3].y, c[2].y);
        float z0 = Mth.lerp(a, c[0].z, c[1].z), z1 = Mth.lerp(a, c[3].z, c[2].z);
        return out.set(Mth.lerp(b, x0, x1), Mth.lerp(b, y0, y1), Mth.lerp(b, z0, z1));
    }

    private static float hash(float x, float y, float z) {
        int h = Math.round(x * 16.0F) * 73856093 ^ Math.round(y * 16.0F) * 19349663 ^ Math.round(z * 16.0F) * 83492791;
        h = (h ^ (h >>> 13)) * 1274126177;
        return ((h >>> 8) & 0xFFFF) / 65535.0F;
    }
}
