package dev.leftbehind.client.render.creature;

import java.util.Map;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;

/** A creature shape from a geo file, with its parts by name. Subclasses move them. */
public abstract class CreatureModel extends EntityModel<CreatureRenderState> {
    protected final Map<String, ModelPart> parts;

    protected CreatureModel(ModelPart root, String name) {
        super(root);
        this.parts = Geo.parts(name, root);
    }

    protected ModelPart p(String name) {
        ModelPart part = parts.get(name);
        if (part == null) throw new IllegalArgumentException("no part " + name);
        return part;
    }

    @Override
    public void setupAnim(CreatureRenderState state) {
        super.setupAnim(state);
        animate(state);
    }

    protected abstract void animate(CreatureRenderState s);

    /** The head turns where the creature looks (on top of its resting pose). */
    protected static void look(ModelPart head, CreatureRenderState s, float share) {
        head.yRot += s.yRot * Mth.DEG_TO_RAD * share;
        head.xRot += s.xRot * Mth.DEG_TO_RAD * share;
    }

    /** Four legs stepping, the way vanilla quadrupeds do. */
    protected static void walk(CreatureRenderState s, float rate, float amount, ModelPart rf, ModelPart lf, ModelPart rh, ModelPart lh) {
        float pos = s.walkAnimationPos * rate;
        float speed = Math.min(1.0F, s.walkAnimationSpeed);
        rf.xRot += Mth.cos(pos) * amount * speed;
        lh.xRot += Mth.cos(pos) * amount * speed;
        lf.xRot += Mth.cos(pos + Mth.PI) * amount * speed;
        rh.xRot += Mth.cos(pos + Mth.PI) * amount * speed;
    }

    /** 0 to 1 over the given number of ticks of the current mode. */
    protected static float ease(CreatureRenderState s, float ticks) {
        float k = Mth.clamp(s.modeTime / ticks, 0.0F, 1.0F);
        return k * k * (3.0F - 2.0F * k);
    }
}
