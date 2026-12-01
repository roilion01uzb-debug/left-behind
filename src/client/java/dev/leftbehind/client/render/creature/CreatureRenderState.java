package dev.leftbehind.client.render.creature;

import net.minecraft.client.renderer.entity.state.HoldingEntityRenderState;

/** What a dream creature is doing, for its model. */
public class CreatureRenderState extends HoldingEntityRenderState {
    /** The creature's own mode (each creature numbers them differently). */
    public int mode;
    public int lastMode = -1;
    /** Ticks since the mode changed, with the partial tick. */
    public float modeTime;
    public boolean onGround = true;
    /** Vertical speed, for flyers. */
    public float climb;
}
