package dev.dread.client.api;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.client.animation.AnimationChannel;
import net.minecraft.client.animation.AnimationDefinition;
import net.minecraft.client.animation.KeyframeAnimation;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import org.jspecify.annotations.Nullable;

/**
 * Plays Dread's keyframe clips on a model. A renderer calls {@link #apply} at the end of its model's setupAnim:
 *
 * <pre>
 *   super.setupAnim(state);
 *   DreadAnimations.apply(this, state.entityId, state.ageInTicks, moving ? "stalk" : "stare");
 * </pre>
 *
 * The base clip is the model's own choice, frame by frame, and changes blend over a third of a second. A clip the
 * server asks for ({@code Dread.animate}) wins: a one-shot plays once and blends back; a looping clip stays until
 * the server sends "auto" or another clip.
 */
public final class DreadAnimations {
    private static final float BLEND_SECONDS = 0.3F;
    private static final Map<Model<?>, Map<String, KeyframeAnimation>> BAKED = new WeakHashMap<>();
    private static final Map<Integer, Track> TRACKS = new HashMap<>();

    private DreadAnimations() {}

    /** What one entity is playing. */
    private static final class Track {
        String base = "";
        String prevBase = "";
        float baseSince = -1000.0F;
        float prevBaseStart;
        float baseStart;
        @Nullable String forcedLoop;
        float forcedSince;
        @Nullable String shot;
        float shotStart;
        float shotSpeed = 1.0F;
        float lastSeen;
    }

    /** From the server: play a clip on an entity. "auto" hands it back to the renderer. */
    public static void play(int entityId, String name, float speed) {
        Track t = TRACKS.computeIfAbsent(entityId, k -> new Track());
        float now = ageOf(entityId);
        if ("auto".equals(name)) {
            t.forcedLoop = null;
            return;
        }
        if (DreadClips.get(name) == null) return;
        if (DreadClips.loops(name)) {
            t.forcedLoop = name;
            t.forcedSince = now;
        } else {
            t.shot = name;
            t.shotStart = now;
            t.shotSpeed = speed <= 0 ? 1.0F : speed;
        }
    }

    /** Stops a looping clip the server forced, if it is this one. */
    public static void release(int entityId, String name) {
        Track t = TRACKS.get(entityId);
        if (t != null && name.equals(t.forcedLoop)) t.forcedLoop = null;
    }

    /** The one-shot clip playing on this entity and how far into it (seconds), for effects that follow it. */
    public static @Nullable String shot(int entityId) {
        Track t = TRACKS.get(entityId);
        return t == null ? null : t.shot;
    }

    public static float shotSeconds(int entityId, float ageInTicks) {
        Track t = TRACKS.get(entityId);
        return t == null || t.shot == null ? 0.0F : (ageInTicks - t.shotStart) / 20.0F * t.shotSpeed;
    }

    /**
     * Adds the clips to the model's pose. Call after the model's own setupAnim.
     *
     * @param base the loop to play when the server hasn't asked for one ("idle", "stalk", "stare", "walk", "peek"), or null
     */
    public static void apply(Model<?> model, int entityId, float ageInTicks, @Nullable String base) {
        Track t = TRACKS.computeIfAbsent(entityId, k -> new Track());
        t.lastSeen = ageInTicks;
        String wanted = t.forcedLoop != null ? t.forcedLoop : base == null ? "" : base;
        if (!wanted.equals(t.base)) {
            t.prevBase = t.base;
            t.prevBaseStart = t.baseStart;
            t.base = wanted;
            t.baseStart = ageInTicks;
            t.baseSince = ageInTicks;
        }
        float blend = Mth.clamp((ageInTicks - t.baseSince) / 20.0F / BLEND_SECONDS, 0.0F, 1.0F);
        blend = blend * blend * (3.0F - 2.0F * blend);
        float shotWeight = 0.0F;
        KeyframeAnimation shotClip = null;
        float shotSeconds = 0.0F;
        if (t.shot != null) {
            AnimationDefinition def = DreadClips.get(t.shot);
            shotSeconds = (ageInTicks - t.shotStart) / 20.0F * t.shotSpeed;
            if (def == null || shotSeconds >= def.lengthInSeconds() || shotSeconds < 0) {
                t.shot = null;
            } else {
                shotClip = baked(model, t.shot);
                float in = Mth.clamp(shotSeconds / 0.08F, 0.0F, 1.0F);
                float out = Mth.clamp((def.lengthInSeconds() - shotSeconds) / 0.15F, 0.0F, 1.0F);
                shotWeight = Math.min(in, out);
            }
        }
        float baseWeight = 1.0F - shotWeight * 0.85F;
        if (blend < 1.0F && !t.prevBase.isEmpty()) {
            KeyframeAnimation prev = baked(model, t.prevBase);
            if (prev != null) prev.apply(millis(ageInTicks - t.prevBaseStart), (1.0F - blend) * baseWeight);
        }
        if (!t.base.isEmpty()) {
            KeyframeAnimation now = baked(model, t.base);
            if (now != null) now.apply(millis(ageInTicks - t.baseStart), blend * baseWeight);
        }
        if (shotClip != null) shotClip.apply((long) (shotSeconds * 1000.0F), shotWeight);
    }

    private static long millis(float ticks) {
        return (long) (Math.max(0.0F, ticks) * 50.0F);
    }

    private static @Nullable KeyframeAnimation baked(Model<?> model, String name) {
        Map<String, KeyframeAnimation> byName = BAKED.computeIfAbsent(model, m -> new HashMap<>());
        if (byName.containsKey(name)) return byName.get(name);
        AnimationDefinition def = DreadClips.get(name);
        KeyframeAnimation baked = null;
        if (def != null) {
            // Leave out bones this model doesn't have (an eyes-only model has no arms), instead of failing.
            ModelPart root = model.root();
            Function<String, ModelPart> lookup = root.createPartLookup();
            Map<String, List<AnimationChannel>> bones = new HashMap<>();
            def.boneAnimations().forEach((bone, channels) -> {
                if (lookup.apply(bone) != null) bones.put(bone, channels);
            });
            baked = new AnimationDefinition(def.lengthInSeconds(), def.looping(), bones).bake(root);
        }
        byName.put(name, baked);
        return baked;
    }

    private static float ageOf(int entityId) {
        Minecraft mc = Minecraft.getInstance();
        Entity e = mc.level == null ? null : mc.level.getEntity(entityId);
        return e == null ? 0.0F : e.tickCount;
    }

    /** Forgets entities that haven't been drawn for a while. */
    public static void cleanup() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            TRACKS.clear();
            return;
        }
        TRACKS.keySet().removeIf(id -> mc.level.getEntity(id) == null);
    }
}
