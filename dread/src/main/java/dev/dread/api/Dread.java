package dev.dread.api;

import dev.dread.BehindYou;
import dev.dread.Casting;
import dev.dread.Removals;
import dev.dread.net.DreadPayload;
import java.util.function.Consumer;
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
    /** How long the stare lasts when you don't say: 6 seconds. */
    public static final int STARE_TICKS = 120;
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
    public static final String PEEK = "peek";
    public static final String REACH = "reach";
    public static final String RECEDE = "recede";
    /** A ghost standing in the air: legs trailing, everything slow. */
    public static final String DRIFT = "drift";
    /** The right hand up, writing. */
    public static final String CAST = "cast";
    /** The hand closes, and it happens. */
    public static final String RUN_COMMAND = "run_command";
    /** Never mind: he wipes it away. */
    public static final String WIPE = "wipe";
    /** One arm, straight at you. */
    public static final String POINT = "point";
    /** The head goes a little to one side. He is thinking about you. */
    public static final String TILT = "tilt";
    /** The head turns to you, unhurried, before the rest of him does. */
    public static final String NOTICE = "notice";
    /** Somewhere else a moment ago, here now. */
    public static final String ARRIVE = "arrive";
    /** One foot comes up and comes down. It lands {@link #STOMP_LANDS} ticks after it began. */
    public static final String STOMP = "stomp";
    public static final String STOMP_LEFT = "stomp_left";
    public static final int STOMP_LANDS = 17;

    private Dread() {}

    /** True when this player's game has Dread, so the effects will show. */
    public static boolean hasClient(ServerPlayer player) {
        return ServerPlayNetworking.canSend(player, DreadPayload.TYPE);
    }

    /**
     * Something unseen is near this player. Send it about once a second while it lasts; it fades by itself
     * about two seconds after you stop. The edges darken toward {@code from}, a house's empty wind comes from there with
     * now and then a door, a chair or a step in it, and sometimes he says something close to one ear. Above 0.6 the
     * darkness at the end of a tunnel looks back.
     *
     * @param level 0 (nothing) to 1 (right behind you)
     * @param from  where it is, or null if it is everywhere
     */
    public static void presence(ServerPlayer player, float level, @Nullable Vec3 from) {
        float l = Math.max(0.0F, Math.min(1.0F, level));
        sendTo(player, new DreadPayload(DreadPayload.PRESENCE, -1, l, 0.0F,
                from == null ? Double.NaN : from.x, from == null ? Double.NaN : from.y, from == null ? Double.NaN : from.z, ""));
    }

    /** The stare of the real one, without asking whether it caught anybody. */
    public static int stare(ServerPlayer player, Entity who, int ticks) {
        return stare(player, who, Form.REAL, ticks, null);
    }

    /**
     * The death stare. The world drains and your eyes are drawn to him; lightning comes down around him, and each strike
     * blinds everything white except his black shape and his eyes. If it is all of him, every strike leaves one more piece
     * of a command standing in the white: /kill, and then your name. It only takes hold of somebody who looks him in the
     * face themselves ({@link #meets}); from then on their eyes are drawn to him, and whoever is still looking when it
     * runs is caught. Not looking, turning away, or getting something solid between you, is the whole answer, and it says
     * so in red.
     *
     * <p>Dread only tells you who was caught. What it costs them is up to you: the real one kills, a ghost of him takes
     * half of what you have.
     *
     * @param who   who stares (his model takes the shadow form and the stare animation for everyone watching)
     * @param form  a {@link Form#GHOST} writes nothing
     * @param ticks how long, or 0 for {@link #STARE_TICKS}; kept between {@link #STARE_MIN} and {@link #STARE_MAX}
     * @param end   called at the end with true if they were still looking at him (never called if they left the game)
     * @return the real length in ticks
     */
    public static int stare(ServerPlayer player, Entity who, Form form, int ticks, @Nullable Consumer<Boolean> end) {
        int length = ticks <= 0 ? STARE_TICKS : Math.max(STARE_MIN, Math.min(STARE_MAX, ticks));
        sendTo(player, new DreadPayload(DreadPayload.STARE, who.getId(), length, form.ordinal(), Double.NaN, Double.NaN, Double.NaN, player.getGameProfile().name()));
        animate(who, STARE);
        Casting.gaze(player, who, Math.round(length * 0.95F), end == null ? caught -> { } : end);
        return length;
    }

    /** From how far off the stare still has somebody who looks him in the face. */
    public static final double MEETS_WITHIN = 72.0;
    /** And for how long at a stretch, in ticks: sweeping past his face while you look around isn't looking at it. */
    public static final int MEETS_FOR = 7;
    /** What part of the stare goes by before looking counts: time to see that it's him, and to look away. */
    public static final float MEETS_AFTER = 0.2F;

    /** Are they looking him in the face right now, near enough to see it? */
    public static boolean meets(ServerPlayer player, Entity who) {
        float degrees = meetsAt(player.distanceTo(who));
        return degrees > 0.0F && looksAt(player, who, degrees);
    }

    /**
     * How close to his face somebody's eyes have to come at this distance, in degrees: near him it is hard to miss, far off
     * you have to look right at him, with a spyglass or without. 0 if that is too far.
     */
    public static float meetsAt(double distance) {
        return distance > MEETS_WITHIN ? 0.0F : (float) Math.clamp(Math.toDegrees(Math.atan2(2.1, distance)), 3.0, 12.0);
    }

    /** Is this player looking at them, within this many degrees, with nothing solid in the way? */
    public static boolean looksAt(ServerPlayer player, Entity who, float degrees) {
        Vec3 to = who.getEyePosition().subtract(player.getEyePosition());
        if (to.lengthSqr() < 1.0E-4) return true;
        return player.getViewVector(1.0F).dot(to.normalize()) > Math.cos(Math.toRadians(degrees)) && player.hasLineOfSight(who);
    }

    /**
     * He writes a command in the air and runs it. Everybody near him sees it being written; {@code target} is the one it
     * happens to. Now and then he writes something else first and wipes it away.
     *
     * @return ticks until it runs
     */
    public static int command(ServerPlayer target, Entity who, Command command) {
        return command(target, who, command, target.getRandom().nextLong(), 0.35F, 0.0F, null);
    }

    /**
     * @param seed   the same seed is written the same way
     * @param feints how likely he is to write something else first, 0 to 1
     * @param mercy  how likely he is to wipe it and do nothing, 0 to 1
     * @param end    called once with how it ended
     * @return ticks until it runs, or -1 if he is going to change his mind
     */
    public static int command(ServerPlayer target, Entity who, Command command, long seed, float feints, float mercy, @Nullable Consumer<Casting.End> end) {
        return Casting.start(target, who, command, seed, feints, mercy, end);
    }

    /** While this is on, his commands do everything to this player except hurt them: for showing him to somebody. Not saved. */
    public static void harmless(ServerPlayer player, boolean on) {
        Casting.harmless(player, on);
    }

    /** Is he writing right now? */
    public static boolean casting(Entity who) {
        return Casting.casting(who);
    }

    /** Whatever he was writing, he doesn't finish it. */
    public static void interrupt(Entity who) {
        Casting.interrupt(who);
    }

    /** His command block breaks, in front of everybody. Use {@link Form#MORTAL} for him from then on. */
    public static void shatter(Entity who) {
        interrupt(who);
        if (who.level() instanceof ServerLevel) sendTracking(who, null, DreadPayload.of(DreadPayload.SHATTER, who.getId(), 0.0F));
    }

    /** One phrase, in his voice, from about where he is. The names are the "whisper." sounds in assets/dread/sounds.json, without the prefix. */
    public static void whisper(ServerPlayer player, String phrase) {
        sendTo(player, new DreadPayload(DreadPayload.WHISPER, -1, 0.0F, 0.0F, Double.NaN, Double.NaN, Double.NaN, phrase));
    }

    /** The ground glows here for this many ticks: something is about to hit it. */
    public static void mark(ServerPlayer player, Vec3 at, int ticks) {
        sendTo(player, new DreadPayload(DreadPayload.MARK, -1, ticks, 0.0F, at.x, at.y, at.z, ""));
    }

    /** He comes apart where he stands and is put together somewhere else. Call it before you move him. */
    public static void stepOut(Entity who) {
        if (who.level() instanceof ServerLevel) sendTracking(who, null, DreadPayload.of(DreadPayload.STEP_OUT, who.getId(), 0.0F));
    }

    /** What this player sees breaks like a pane of glass, and mends again. {@code how} hard: 0 to 1. */
    public static void glass(ServerPlayer player, float how) {
        sendTo(player, DreadPayload.of(DreadPayload.GLASS, -1, how));
    }

    /** Two eyes as wide as a hill open in the sky for this many ticks, on the side where {@code from} is (null: where they are looking). */
    public static void sky(ServerPlayer player, int ticks, @Nullable Vec3 from) {
        sendTo(player, new DreadPayload(DreadPayload.SKY, -1, ticks, 0.0F,
                from == null ? Double.NaN : from.x, from == null ? Double.NaN : from.y, from == null ? Double.NaN : from.z, ""));
    }

    /** The ground splits from someone's feet to a place, for everybody near, and opens after this many ticks. Only what you see: who it hurts is up to you. */
    public static void crack(Entity who, @Nullable ServerPlayer also, Vec3 to, int ticks) {
        sendTracking(who, also, new DreadPayload(DreadPayload.CRACK, who.getId(), ticks, 0.0F, to.x, to.y, to.z, ""));
    }

    /** This player's head is turned to someone. */
    public static void turn(ServerPlayer player, Entity to) {
        sendTo(player, DreadPayload.of(DreadPayload.TURN, to.getId(), 0.0F));
    }

    /** He grows until he is this many times his own size, and after so many ticks he is as he was. For everybody near; 0 ticks ends it. Only what you see. */
    public static void giant(Entity who, @Nullable ServerPlayer also, int ticks, float size) {
        sendTracking(who, also, new DreadPayload(DreadPayload.GIANT, who.getId(), ticks, size, Double.NaN, Double.NaN, Double.NaN, ""));
    }

    /** The ground rolls away from a place in a ring, this many blocks a tick and this far. Only what you see: who it hurts is up to you. */
    public static void wave(ServerPlayer player, Vec3 from, float speed, float reach) {
        sendTo(player, new DreadPayload(DreadPayload.WAVE, -1, speed, reach, from.x, from.y, from.z, ""));
    }

    /**
     * For this player the world stands still for so many ticks (0 lets it go on): whatever flies, falls or walks hangs where
     * it is, without a sound. Only {@code who} goes on, in steps: move him and he is there. The world itself, and what it
     * can do to you, doesn't stop.
     */
    public static void still(ServerPlayer player, Entity who, int ticks) {
        sendTo(player, DreadPayload.of(DreadPayload.STILL, who.getId(), ticks));
    }

    /**
     * A ghost gathers himself and goes straight through this player, and a little further. Step aside at the last moment and
     * he misses. {@code end} hears whether he went through.
     */
    public static void through(Entity who, ServerPlayer player, @Nullable Consumer<Boolean> end) {
        Casting.through(who, player, end);
    }

    /**
     * He is gone from this player's sight, and then he is behind them: his shadow falls past their feet, the ground trembles a
     * little, the picture draws in from his side. They turn round and he turns with them, once or twice; then he is there, for a
     * blink. He does nothing to them, and it works for a ghost as well as for all of him. {@code end} hears whether they saw him;
     * it is up to you what he does then (as a rule: {@link #vanish}).
     */
    public static void behindYou(ServerPlayer player, Entity who, @Nullable Consumer<Boolean> end) {
        BehindYou.begin(who, player, end);
    }

    /** Eyes open in the dark all round this player, one pair after another, for so many ticks. Look straight at them and they shut. */
    public static void watched(ServerPlayer player, int ticks, int pairs) {
        sendTo(player, new DreadPayload(DreadPayload.WATCHED, -1, ticks, pairs, Double.NaN, Double.NaN, Double.NaN, ""));
    }

    /** Stops every effect on this player at once (the stare, presence, frames). */
    public static void stop(ServerPlayer player) {
        Casting.forget(player);
        sendTo(player, DreadPayload.of(DreadPayload.STOP, -1, 0.0F));
    }

    /**
     * Plays a named animation on an entity, for everyone who can see it. Looping clips (idle, walk, stalk, stare,
     * peek, recede, drift, cast) keep going until another one starts; the rest play once and return to what the model was doing.
     */
    public static void animate(Entity entity, String name) {
        animate(entity, name, 1.0F);
    }

    public static void animate(Entity entity, String name, float speed) {
        if (!(entity.level() instanceof ServerLevel)) return;
        DreadPayload payload = new DreadPayload(DreadPayload.ANIMATE, entity.getId(), speed, 0.0F, Double.NaN, Double.NaN, Double.NaN, name);
        sendTracking(entity, entity instanceof ServerPlayer self ? self : null, payload);
    }

    /** The entity takes its dark shadow form for this many ticks, for everyone who can see it (0 ends it). */
    public static void shadow(Entity entity, int ticks) {
        if (!(entity.level() instanceof ServerLevel)) return;
        DreadPayload payload = DreadPayload.of(DreadPayload.SHADOW, entity.getId(), ticks);
        sendTracking(entity, null, payload);
    }

    /** A lightning bolt only this player sees and hears, at a place. Nothing burns. */
    public static void bolt(ServerPlayer player, Vec3 at, boolean blinding) {
        sendTo(player, new DreadPayload(DreadPayload.BOLT, -1, blinding ? 1.0F : 0.0F, 0.0F, at.x, at.y, at.z, ""));
    }

    /** The picture slips for a moment: you see double, as if somebody else was looking through your eyes. */
    public static void frames(ServerPlayer player, int ticks) {
        sendTo(player, DreadPayload.of(DreadPayload.FRAMES, -1, ticks));
    }

    /** How long the vanish needs before the entity can go: 24 ticks. */
    public static final int VANISH_TICKS = 24;

    /**
     * He comes apart, slowly and quietly, from the feet up, and this removes the entity when it has finished.
     * Use this instead of {@code discard()} so players see him go. The entity stops moving and stays where it is.
     */
    public static void vanish(Entity entity) {
        animate(entity, VANISH);
        Removals.schedule(entity, VANISH_TICKS);
    }

    /** Dread's own: one packet to one player, if their game knows what to do with it. */
    public static void sendTo(ServerPlayer player, DreadPayload payload) {
        if (hasClient(player)) ServerPlayNetworking.send(player, payload);
    }

    /** Dread's own: to everybody who can see the entity, and this player whether they can or not. */
    public static void sendTracking(Entity entity, @Nullable ServerPlayer also, DreadPayload payload) {
        for (ServerPlayer p : PlayerLookup.tracking(entity)) if (p != also) sendTo(p, payload);
        if (also != null) sendTo(also, payload);
    }
}
