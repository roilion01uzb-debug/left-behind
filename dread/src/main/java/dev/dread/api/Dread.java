package dev.dread.api;

import dev.dread.net.DreadPayload;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * What a mod calls, on the server, to scare someone. Every call is safe to make for a player whose game
 * doesn't have Dread: it simply does nothing for them (check {@link #hasClient} to fall back to your own effects).
 */
public final class Dread {
    /** How long the stare lasts when you don't say: 5 seconds. */
    public static final int STARE_TICKS = 100;
    /** The shortest and longest stare that still plays every beat. */
    public static final int STARE_MIN = 60;
    public static final int STARE_MAX = 400;

    /** Animation names every Dread model knows. */
    public static final String IDLE = "idle";
    public static final String WALK = "walk";
    public static final String STALK = "stalk";
    public static final String STARE = "stare";
    public static final String LUNGE = "lunge";
    public static final String VANISH = "vanish";
    public static final String TWITCH = "twitch";
    public static final String PEEK = "peek";
    public static final String REACH = "reach";
    public static final String HEAD_SNAP = "head_snap";
    public static final String RECEDE = "recede";

    private Dread() {}

    /** True when this player's game has Dread, so the effects will show. */
    public static boolean hasClient(ServerPlayer player) {
        return ServerPlayNetworking.canSend(player, DreadPayload.TYPE);
    }

    /**
     * Something unseen is near this player. Send it about once a second while it lasts; it fades by itself
     * about two seconds after you stop. The edges darken toward {@code from}, a drone and breathing come from
     * there, and the picture stutters now and then; above 0.6 the darkness at the end of a tunnel looks back.
     *
     * @param level 0 (nothing) to 1 (right behind you)
     * @param from  where it is, or null if it is everywhere
     */
    public static void presence(ServerPlayer player, float level, @Nullable Vec3 from) {
        float l = Math.max(0.0F, Math.min(1.0F, level));
        send(player, new DreadPayload(DreadPayload.PRESENCE, -1, l, 0.0F,
                from == null ? Double.NaN : from.x, from == null ? Double.NaN : from.y, from == null ? Double.NaN : from.z, ""));
    }

    /**
     * The kill-anger stare. A daunting drone swells and his screech cuts in; the player's view is pulled to him and
     * the world narrows; lightning strikes around him, and each strike blinds everything white except his dark,
     * corrupted shape and his eyes; it ends on a cut to black. Attack when it returns.
     *
     * @param who   who stares (his model takes the shadow form and the stare animation for everyone watching)
     * @param ticks how long, or 0 for {@link #STARE_TICKS}; kept between {@link #STARE_MIN} and {@link #STARE_MAX}
     * @return the real length in ticks
     */
    public static int stare(ServerPlayer player, Entity who, int ticks) {
        int length = ticks <= 0 ? STARE_TICKS : Math.max(STARE_MIN, Math.min(STARE_MAX, ticks));
        send(player, DreadPayload.of(DreadPayload.STARE, who.getId(), length));
        animate(who, STARE);
        return length;
    }

    /** Stops every effect on this player at once (the stare, presence, frames). */
    public static void stop(ServerPlayer player) {
        send(player, DreadPayload.of(DreadPayload.STOP, -1, 0.0F));
    }

    /**
     * Plays a named animation on an entity, for everyone who can see it. Looping clips (idle, walk, stalk, stare,
     * peek) keep going until another one starts; the rest play once and return to what the model was doing.
     */
    public static void animate(Entity entity, String name) {
        animate(entity, name, 1.0F);
    }

    public static void animate(Entity entity, String name, float speed) {
        if (!(entity.level() instanceof ServerLevel)) return;
        DreadPayload payload = new DreadPayload(DreadPayload.ANIMATE, entity.getId(), speed, 0.0F, Double.NaN, Double.NaN, Double.NaN, name);
        for (ServerPlayer p : PlayerLookup.tracking(entity)) send(p, payload);
        if (entity instanceof ServerPlayer self) send(self, payload);
    }

    /** The entity takes its dark shadow form for this many ticks, for everyone who can see it (0 ends it). */
    public static void shadow(Entity entity, int ticks) {
        if (!(entity.level() instanceof ServerLevel)) return;
        DreadPayload payload = DreadPayload.of(DreadPayload.SHADOW, entity.getId(), ticks);
        for (ServerPlayer p : PlayerLookup.tracking(entity)) send(p, payload);
    }

    /** A lightning bolt only this player sees and hears, at a place. Nothing burns. */
    public static void bolt(ServerPlayer player, Vec3 at, boolean blinding) {
        send(player, new DreadPayload(DreadPayload.BOLT, -1, blinding ? 1.0F : 0.0F, 0.0F, at.x, at.y, at.z, ""));
    }

    /** The picture stutters, tears and drops frames for a moment, as if the world skipped. */
    public static void frames(ServerPlayer player, int ticks) {
        send(player, DreadPayload.of(DreadPayload.FRAMES, -1, ticks));
    }

    /** How long the vanish clip needs before the entity can go: 18 ticks. */
    public static final int VANISH_TICKS = 18;

    /**
     * Plays the vanish (the neck snaps, the body smears and fades) and removes the entity when it has finished.
     * Use this instead of {@code discard()} so players see him go. The entity stops moving and stays where it is.
     */
    public static void vanish(Entity entity) {
        animate(entity, VANISH);
        dev.dread.Removals.schedule(entity, VANISH_TICKS);
    }

    private static void send(ServerPlayer player, DreadPayload payload) {
        if (hasClient(player)) ServerPlayNetworking.send(player, payload);
    }
}
