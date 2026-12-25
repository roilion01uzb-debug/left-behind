package dev.leftbehind.client.render;

import dev.dread.api.Form;
import java.util.List;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * What the renderer knows about Steve, Herobrine or one of the removed ones for one frame.
 * Deliberately not the game's own player render state: the game hands anything that uses that one
 * to the real player renderer, which draws it with the default skin and ignores everything here.
 */
public class PersonRenderState extends HumanoidRenderState {
    /** Steve only: one of the OriginalSteve.STATE_ values. */
    public int pose;
    /** Herobrine only: wearing Steve's face, so no white eyes. */
    public boolean masked;
    /** Ghosts only: which of the removed ones this is. */
    public int variant;
    /** Ghosts only: 0 while present, rising to 1 as it fades out. */
    public float fade;
    /** Witnesses only: one of the Witness states, what they are doing, and how much he shows in their eyes (0 to 1). */
    public int witnessState;
    public int action;
    public float actionAge;
    public float eyes;
    /** Witnesses only: a hallucination, seen by one player. */
    public boolean phantom;
    /** What they are saying right now, one row per line, or null. */
    public @Nullable List<Component> speech;
    public @Nullable Vec3 speechAttachment;
    /** Dread (Herobrine only so far): the entity id and the loop his body plays, or null for no Dread animation. */
    public int dreadId = -1;
    public @Nullable String dreadBase;
    /** Dread: 0 normal, 1 his corrupted dark shadow form. */
    public float dreadShadow;
    /** Dread: drawn alone over the blinding white, so the body is pure black and only the eyes show. */
    public boolean dreadSilhouette;
    /** Dread: 0 whole, rising to 1 as he comes apart (going, coming, or one of his copies). */
    public float dreadUnravel;
    /** Herobrine: a ghost of himself, or all of him. */
    public Form dreadForm = Form.REAL;
    /** Herobrine: one of the copies he puts around you, not him. */
    public boolean dreadCopy;
    /** Herobrine: how much of the normal arm swing is left (he walks with his arms almost still). */
    public float dreadArms = 1.0F;
    /** Herobrine as a ghost: how high he hangs above the ground, and where he was a moment ago (for his echoes). */
    public float dreadLift;
    /** The sky light a ghost is seen by, even where there is none. */
    public int dreadMoon;
    public Vec3 dreadBehind = Vec3.ZERO;
    public Vec3 dreadFurtherBehind = Vec3.ZERO;
    /** Herobrine only: beaten, and on his knees. */
    public boolean kneeling;
}
