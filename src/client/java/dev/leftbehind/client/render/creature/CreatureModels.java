package dev.leftbehind.client.render.creature;

import dev.leftbehind.entity.dream.Amberwing;
import dev.leftbehind.entity.dream.Bramblefox;
import dev.leftbehind.entity.dream.Burrower;
import dev.leftbehind.entity.dream.Cairn;
import dev.leftbehind.entity.dream.HollowOwl;
import dev.leftbehind.entity.dream.Mossback;
import dev.leftbehind.entity.dream.Stoneback;
import dev.leftbehind.entity.dream.Thornboar;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;

/** How each of the eight creatures moves. */
public final class CreatureModels {
    private CreatureModels() {}

    /** Long neck, slow steps, grazes with its head right down. Goes still and tall when it hears something. */
    public static class MossbackModel extends CreatureModel {
        public MossbackModel(ModelPart root) {
            super(root, "mossback");
        }

        @Override
        protected void animate(CreatureRenderState s) {
            float t = s.ageInTicks;
            walk(s, 0.6662F, 1.1F, p("right_front_leg"), p("left_front_leg"), p("right_hind_leg"), p("left_hind_leg"));
            p("tail").yRot += Mth.sin(t * 0.09F) * 0.25F;
            ModelPart neck = p("neck"), head = p("head");
            switch (s.mode) {
                case Mossback.GRAZE -> {
                    float k = ease(s, 12);
                    neck.xRot += 1.45F * k;
                    head.xRot += 0.35F * k + Mth.sin(t * 0.55F) * 0.08F * k;
                    p("right_ear").zRot += Mth.sin(t * 0.21F) * 0.15F;
                    p("left_ear").zRot -= Mth.sin(t * 0.17F + 1) * 0.15F;
                }
                case Mossback.ALERT -> {
                    float k = ease(s, 6);
                    neck.xRot -= 0.3F * k;
                    look(neck, s, 0.6F);
                    look(head, s, 0.4F);
                    p("right_ear").zRot -= 0.45F * k;
                    p("left_ear").zRot += 0.45F * k;
                    p("tail").yRot = 0;
                }
                default -> {
                    look(neck, s, 0.5F);
                    look(head, s, 0.5F);
                    if ((int) (t / 50) % 3 == 0) p("right_ear").zRot -= Mth.abs(Mth.sin(t * 0.8F)) * 0.3F;
                }
            }
        }
    }

    /** A turtle with a garden on its back. Pulls everything in to hide; scrapes the ground when it digs. */
    public static class StonebackModel extends CreatureModel {
        public StonebackModel(ModelPart root) {
            super(root, "stoneback");
        }

        @Override
        protected void animate(CreatureRenderState s) {
            float t = s.ageInTicks;
            ModelPart shell = p("shell"), head = p("head"), tail = p("tail");
            ModelPart[] legs = {p("right_front_leg"), p("left_front_leg"), p("right_hind_leg"), p("left_hind_leg")};
            p("plant").yRot += Mth.sin(t * 0.05F) * 0.08F;
            p("flower").zRot += Mth.sin(t * 0.07F) * 0.1F;
            if (s.mode == Stoneback.HIDING) {
                float k = ease(s, 8);
                shell.y += 3.0F * k;
                head.y += 3.0F * k;
                head.z += 4.5F * k;
                tail.y += 3.0F * k;
                tail.z -= 2.5F * k;
                for (ModelPart leg : legs) {
                    leg.y += 3.0F * k;
                    leg.yScale = 1.0F - 0.85F * k;
                }
                return;
            }
            walk(s, 0.5F, 0.6F, legs[0], legs[1], legs[2], legs[3]);
            look(head, s, 1.0F);
            tail.yRot += Mth.sin(t * 0.12F) * 0.2F;
            if (s.mode == Stoneback.DIGGING) {
                legs[0].xRot += Mth.sin(t * 0.9F) * 0.9F - 0.4F;
                legs[1].xRot += Mth.sin(t * 0.9F + Mth.PI) * 0.9F - 0.4F;
                shell.xRot += 0.12F;
                head.xRot += 0.5F;
                head.y += 1.0F;
            }
        }
    }

    /** Four thin wings that flap fast in the air and fold upright when it lands. */
    public static class AmberwingModel extends CreatureModel {
        public AmberwingModel(ModelPart root) {
            super(root, "amberwing");
        }

        @Override
        protected void animate(CreatureRenderState s) {
            float t = s.ageInTicks;
            ModelPart rw = p("right_wing"), lw = p("left_wing"), rh = p("right_hind_wing"), lh = p("left_hind_wing");
            p("right_antenna").xRot += Mth.sin(t * 0.3F) * 0.12F;
            p("left_antenna").xRot += Mth.sin(t * 0.3F + 0.7F) * 0.12F;
            if (s.mode == Amberwing.LANDED) {
                float fold = 1.48F;
                rw.zRot = fold;
                lw.zRot = -fold;
                rh.zRot = fold - 0.1F;
                lh.zRot = -fold + 0.1F;
                return;
            }
            float flap = 0.25F + Mth.sin(t * 1.9F) * 0.85F;
            float lag = 0.25F + Mth.sin(t * 1.9F - 0.6F) * 0.7F;
            rw.zRot = flap;
            lw.zRot = -flap;
            rh.zRot = lag;
            lh.zRot = -lag;
            p("body").y += Mth.sin(t * 0.25F) * 0.6F;
            p("body").xRot += Mth.clamp(-s.climb * 3.0F, -0.4F, 0.4F);
        }
    }

    /** A small fox with a big tail. Hides flat with its ears down and its tail around itself. */
    public static class BramblefoxModel extends CreatureModel {
        public BramblefoxModel(ModelPart root) {
            super(root, "bramblefox");
        }

        @Override
        protected void animate(CreatureRenderState s) {
            float t = s.ageInTicks;
            ModelPart body = p("body"), head = p("head"), tail = p("tail");
            ModelPart rf = p("right_front_leg"), lf = p("left_front_leg"), rh = p("right_hind_leg"), lh = p("left_hind_leg");
            if (s.mode == Bramblefox.HIDING) {
                float k = ease(s, 6);
                body.y += 2.5F * k;
                head.y += 3.0F * k;
                head.xRot += 0.25F * k;
                p("right_ear").xRot -= 0.9F * k;
                p("left_ear").xRot -= 0.9F * k;
                tail.yRot += 1.1F * k;
                tail.xRot -= 0.3F * k;
                for (ModelPart leg : new ModelPart[]{rf, lf, rh, lh}) {
                    leg.y += 2.5F * k;
                    leg.yScale = 1.0F - 0.5F * k;
                }
                head.yRot += Mth.sin(t * 0.13F) * 0.2F;
                return;
            }
            walk(s, 0.8F, 1.2F, rf, lf, rh, lh);
            look(head, s, 1.0F);
            tail.yRot += Mth.sin(t * 0.15F + s.walkAnimationPos * 0.4F) * 0.25F;
            if (!s.heldItem.isEmpty()) head.xRot -= 0.1F;
            if ((int) (t / 40) % 4 == 1) p("left_ear").zRot += Mth.abs(Mth.sin(t * 0.9F)) * 0.35F;
        }
    }

    /** A pile of stones that stands up. Dormant it is just the pile; it raises both fists and brings them down. */
    public static class CairnModel extends CreatureModel {
        public CairnModel(ModelPart root) {
            super(root, "cairn");
        }

        private void dormant(float k) {
            ModelPart body = p("body"), ra = p("right_arm"), la = p("left_arm");
            body.y += 9.0F * k;
            body.xRot += 0.18F * k;
            p("head").y += 4.0F * k;
            p("head").xRot += 0.4F * k;
            ra.zRot += 0.35F * k;
            la.zRot -= 0.35F * k;
            ra.xRot -= 0.3F * k;
            la.xRot -= 0.3F * k;
            ModelPart rl = p("right_leg"), ll = p("left_leg");
            rl.y += 6.0F * k;
            ll.y += 6.0F * k;
            rl.yScale = 1.0F - 0.6F * k;
            ll.yScale = 1.0F - 0.6F * k;
            rl.xRot -= 0.9F * k;
            ll.xRot -= 0.9F * k;
        }

        @Override
        protected void animate(CreatureRenderState s) {
            float t = s.ageInTicks;
            ModelPart body = p("body"), ra = p("right_arm"), la = p("left_arm"), rl = p("right_leg"), ll = p("left_leg");
            switch (s.mode) {
                case Cairn.DORMANT -> {
                    // Going back down takes a while; after that it is only stones.
                    dormant(s.lastMode == -1 ? 1.0F : ease(s, 30));
                    return;
                }
                case Cairn.WINDUP -> {
                    float k = ease(s, 14);
                    ra.xRot -= 2.9F * k;
                    la.xRot -= 2.9F * k;
                    ra.zRot -= 0.15F * k;
                    la.zRot += 0.15F * k;
                    body.xRot -= 0.22F * k;
                    float shake = Mth.sin(t * 2.6F) * 0.03F * k;
                    body.zRot += shake;
                    p("head").xRot -= 0.2F * k;
                    return;
                }
                case Cairn.SLAM -> {
                    float k = ease(s, 3);
                    ra.xRot -= 2.9F * (1 - k) + 0.9F * k;
                    la.xRot -= 2.9F * (1 - k) + 0.9F * k;
                    body.xRot += 0.45F * k;
                    p("head").xRot += 0.2F * k;
                    return;
                }
                default -> {
                    if (s.lastMode == Cairn.DORMANT || s.lastMode == -1 && s.modeTime < 30) {
                        float k = ease(s, 26);
                        if (k < 1.0F) {
                            dormant(1.0F - k);
                            body.zRot += Mth.sin(t * 1.7F) * 0.04F * (1 - k);
                            return;
                        }
                    }
                    float pos = s.walkAnimationPos * 0.45F, speed = Math.min(1.0F, s.walkAnimationSpeed);
                    rl.xRot += Mth.cos(pos) * 0.9F * speed;
                    ll.xRot += Mth.cos(pos + Mth.PI) * 0.9F * speed;
                    ra.xRot += Mth.cos(pos + Mth.PI) * 0.6F * speed;
                    la.xRot += Mth.cos(pos) * 0.6F * speed;
                    body.zRot += Mth.cos(pos) * 0.06F * speed;
                    body.y += Mth.abs(Mth.cos(pos)) * 0.8F * speed;
                    look(p("head"), s, 1.0F);
                }
            }
        }
    }

    /** Pale and many-legged, with two digging claws. Only seen when it comes up. */
    public static class BurrowerModel extends CreatureModel {
        private static final String[] LEGS = {"right_leg_0", "left_leg_0", "right_leg_1", "left_leg_1", "right_leg_2", "left_leg_2"};

        public BurrowerModel(ModelPart root) {
            super(root, "burrower");
        }

        @Override
        protected void animate(CreatureRenderState s) {
            float t = s.ageInTicks;
            ModelPart thorax = p("thorax"), rc = p("right_claw"), lc = p("left_claw");
            float pos = s.walkAnimationPos * 1.3F, speed = Math.min(1.0F, s.walkAnimationSpeed);
            float rise = 0.0F;
            float scuttle = speed;
            if (s.mode == Burrower.EMERGING) {
                float k = ease(s, 15);
                rise = 7.0F * (1 - k);
                scuttle = 1.0F;
                pos = t * 1.2F;
                rc.xRot -= 0.9F * (1 - k);
                lc.xRot -= 0.9F * (1 - k);
            }
            if (s.mode == Burrower.DIGGING) {
                thorax.xRot += 0.35F;
                rc.xRot += Mth.sin(t * 1.2F) * 0.7F;
                lc.xRot += Mth.sin(t * 1.2F + Mth.PI) * 0.7F;
                rise = 1.5F;
            } else {
                rc.yRot -= Mth.abs(Mth.sin(t * 0.25F)) * 0.15F;
                lc.yRot += Mth.abs(Mth.sin(t * 0.25F)) * 0.15F;
            }
            thorax.y += rise;
            p("abdomen").xRot += Mth.sin(t * 0.1F) * 0.04F;
            for (int i = 0; i < LEGS.length; i++) {
                ModelPart leg = p(LEGS[i]);
                leg.y += rise;
                float phase = (i / 2) * 2.1F + (i % 2 == 0 ? 0 : Mth.PI);
                float side = i % 2 == 0 ? 1 : -1;
                leg.yRot += Mth.sin(pos + phase) * 0.4F * scuttle;
                leg.zRot += side * Mth.abs(Mth.cos(pos + phase)) * 0.3F * scuttle;
            }
            p("head").yRot += s.yRot * Mth.DEG_TO_RAD * 0.5F;
        }
    }

    /** Low head, a bristling back. Paws the ground to warn you, then comes at you head down. */
    public static class ThornboarModel extends CreatureModel {
        public ThornboarModel(ModelPart root) {
            super(root, "thornboar");
        }

        @Override
        protected void animate(CreatureRenderState s) {
            float t = s.ageInTicks;
            ModelPart head = p("head"), body = p("body"), tail = p("tail");
            ModelPart rf = p("right_front_leg"), lf = p("left_front_leg"), rh = p("right_hind_leg"), lh = p("left_hind_leg");
            switch (s.mode) {
                case Thornboar.WARN -> {
                    head.xRot += 0.35F;
                    head.yRot += Mth.sin(t * 0.6F) * 0.25F;
                    rf.xRot += Mth.sin(t * 0.5F) * 0.6F - 0.2F;
                    p("right_ear").zRot += 0.45F;
                    p("left_ear").zRot -= 0.45F;
                    tail.xRot -= 0.5F;
                }
                case Thornboar.CHARGE -> {
                    float pos = s.walkAnimationPos * 0.9F;
                    rf.xRot += Mth.cos(pos) * 1.2F;
                    lf.xRot += Mth.cos(pos) * 1.2F;
                    rh.xRot += Mth.cos(pos + Mth.PI) * 1.2F;
                    lh.xRot += Mth.cos(pos + Mth.PI) * 1.2F;
                    head.xRot += 0.55F;
                    body.xRot += 0.08F;
                    p("right_ear").zRot += 0.7F;
                    p("left_ear").zRot -= 0.7F;
                }
                case Thornboar.HUDDLE -> {
                    body.y += 2.0F;
                    head.y += 2.5F;
                    head.xRot += 0.6F;
                    p("right_ear").zRot += 0.8F;
                    p("left_ear").zRot -= 0.8F;
                    tail.xRot += 0.4F;
                    for (ModelPart leg : new ModelPart[]{rf, lf, rh, lh}) {
                        leg.y += 2.0F;
                        leg.yScale = 0.6F;
                    }
                    body.zRot += Mth.sin(t * 2.2F) * 0.02F;
                }
                default -> {
                    walk(s, 0.6662F, 1.2F, rf, lf, rh, lh);
                    look(head, s, 1.0F);
                    tail.zRot += Mth.sin(t * 0.3F) * 0.3F;
                }
            }
        }
    }

    /** Glides with its wings wide, head always on you. Folds them back to dive. */
    public static class HollowOwlModel extends CreatureModel {
        public HollowOwlModel(ModelPart root) {
            super(root, "hollow_owl");
        }

        @Override
        protected void animate(CreatureRenderState s) {
            float t = s.ageInTicks;
            ModelPart body = p("body"), head = p("head"), rw = p("right_wing"), lw = p("left_wing");
            ModelPart rl = p("right_leg"), ll = p("left_leg"), tail = p("tail");
            // Owls turn their whole head; the body leans into the flight and the head stays level.
            head.yRot += s.yRot * Mth.DEG_TO_RAD;
            if (s.onGround && s.mode == HollowOwl.CIRCLE) {
                rw.zRot += 0.05F;
                lw.zRot -= 0.05F;
                head.xRot += s.xRot * Mth.DEG_TO_RAD;
                return;
            }
            float lean, spread, flap, legs;
            switch (s.mode) {
                case HollowOwl.SWOOP -> {
                    lean = 1.25F;
                    spread = 0.55F;
                    flap = 0.0F;
                    legs = -0.9F;
                    rw.xRot += 0.6F;
                    lw.xRot += 0.6F;
                }
                case HollowOwl.CLIMB -> {
                    lean = 0.45F;
                    spread = 1.0F;
                    flap = Mth.sin(t * 1.1F) * 0.65F;
                    legs = 0.7F;
                }
                case HollowOwl.STALK -> {
                    lean = 0.95F;
                    spread = 1.45F;
                    flap = Mth.sin(t * 0.35F) * 0.2F;
                    legs = 0.9F;
                    head.xRot += Mth.clamp(s.xRot * Mth.DEG_TO_RAD, -0.4F, 1.2F);
                }
                default -> {
                    lean = 0.9F;
                    spread = 1.45F;
                    flap = (int) (t / 60) % 2 == 0 ? Mth.sin(t * 0.6F) * 0.35F : Mth.sin(t * 0.2F) * 0.08F;
                    legs = 0.9F;
                }
            }
            body.xRot += lean;
            head.xRot -= lean;
            rw.zRot += spread + flap;
            lw.zRot -= spread + flap;
            rl.xRot += legs;
            ll.xRot += legs;
            tail.xRot -= 0.5F;
        }
    }
}
