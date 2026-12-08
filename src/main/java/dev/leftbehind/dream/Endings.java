package dev.leftbehind.dream;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.leftbehind.LeftBehind;
import dev.leftbehind.entity.Alex;
import dev.leftbehind.entity.Herobrine;
import dev.leftbehind.entity.OriginalSteve;
import dev.leftbehind.fx.Fx;
import dev.leftbehind.fx.FxPayload;
import dev.leftbehind.fx.HallucinationPayload;
import dev.leftbehind.memory.Relationship;
import dev.leftbehind.memory.SteveMemory;
import dev.leftbehind.registry.ModEntities;
import dev.leftbehind.registry.ModSounds;
import dev.leftbehind.story.Journal;
import dev.leftbehind.story.Progress;
import dev.leftbehind.story.Score;
import dev.leftbehind.story.SteveVoice;
import dev.leftbehind.story.StoryDirector;
import dev.leftbehind.story.StoryLog;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.clock.ClockTimeMarkers;
import net.minecraft.world.clock.WorldClock;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * The six endings, and the world after each one. Saved with the world: an ending stays ended.
 *
 * <ul>
 *   <li><b>Tomorrow</b> (True): he chooses tomorrow, Herobrine lets go, and the next morning someone walks up from the
 *       hill. Her name is Alex. She stays.</li>
 *   <li><b>Before the Seed</b> (Secret): the same, and one more question, asked in the word you taught him. Herobrine
 *       has no answer he wants to give.</li>
 *   <li><b>It's All a Dream</b>: he can't get there. The world begins again, and Steve says good morning as if
 *       nothing happened. Almost nothing.</li>
 *   <li><b>One With Him</b>: you take some of it. He's lighter after. You remember things that never happened to you.</li>
 *   <li><b>Left Behind</b>: you walk away. He goes back to the House of Four, sits down, and waits.</li>
 *   <li><b>Nothing Left</b>: you help Herobrine. Steve is taken, and then everything else is too, you included.
 *       The world isn't deleted: it's in an ending state that the host or an operator can undo.</li>
 * </ul>
 */
public final class Endings extends SavedData {
    public enum Kind {
        TRUE("tomorrow", "TOMORROW", "The True Ending"),
        SECRET("before_the_seed", "BEFORE THE SEED", "The Secret Ending"),
        DREAM("dream", "IT'S ALL A DREAM", "An Ending"),
        ONE_WITH_HIM("one_with_him", "ONE WITH HIM", "An Ending"),
        LEFT_BEHIND("left_behind", "LEFT BEHIND", "An Ending"),
        NOTHING_LEFT("nothing_left", "NOTHING LEFT", "His Ending");

        public final String id;
        public final String title;
        public final String subtitle;

        Kind(String id, String title, String subtitle) {
            this.id = id;
            this.title = title;
            this.subtitle = subtitle;
        }

        public static @Nullable Kind byId(String id) {
            for (Kind k : values()) if (k.id.equals(id) || k.name().equalsIgnoreCase(id)) return k;
            return null;
        }
    }

    public static final Codec<Endings> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.optionalFieldOf("ending", "").forGetter(e -> e.ending),
            Codec.LONG.optionalFieldOf("ended_at", 0L).forGetter(e -> e.endedAt),
            UUIDUtil.STRING_CODEC.optionalFieldOf("decider").forGetter(e -> Optional.ofNullable(e.decider)),
            UUIDUtil.STRING_CODEC.listOf().optionalFieldOf("carriers", List.of()).forGetter(e -> List.copyOf(e.carriers)),
            Codec.unboundedMap(Codec.STRING, Codec.STRING).optionalFieldOf("gamemodes", Map.of()).forGetter(e -> e.gamemodes),
            Codec.INT.optionalFieldOf("cycle", 0).forGetter(e -> e.cycle),
            Codec.STRING.optionalFieldOf("echo", "").forGetter(e -> e.echo),
            UUIDUtil.STRING_CODEC.optionalFieldOf("alex").forGetter(e -> Optional.ofNullable(e.alex)),
            Codec.INT.optionalFieldOf("stage", 0).forGetter(e -> e.stage),
            Codec.LONG.optionalFieldOf("stage_at", 0L).forGetter(e -> e.stageAt),
            Codec.STRING.listOf().optionalFieldOf("seen", List.of()).forGetter(e -> List.copyOf(e.seen))
    ).apply(i, Endings::new));

    public static final SavedDataType<Endings> TYPE = new SavedDataType<>(
            Identifier.fromNamespaceAndPath(LeftBehind.MOD_ID, "ending"), Endings::new, CODEC, null);

    /** The ending this world is in ("" for none; It's All a Dream starts a new story, so it doesn't stay here). */
    public String ending;
    public long endedAt;
    public @Nullable UUID decider;
    /** One With Him: who carries some of his memories now. */
    public final Set<UUID> carriers;
    /** Game modes to give back (Nothing Left, and the last look at the House of Four). */
    public final Map<String, String> gamemodes;
    /** How many times the world has begun again. */
    public int cycle;
    /** What got through the last reset: "name:<name>", or "tomorrow". Said once, then forgotten. */
    public String echo;
    public @Nullable UUID alex;
    /** How far the aftermath of the ending has got (see tick). */
    public int stage;
    public long stageAt;
    /** Every ending this world has reached, across cycles. */
    public final Set<String> seen;

    public Endings() {
        this("", 0L, Optional.empty(), List.of(), Map.of(), 0, "", Optional.empty(), 0, 0L, List.of());
    }

    private Endings(String ending, long endedAt, Optional<UUID> decider, List<UUID> carriers, Map<String, String> gamemodes, int cycle, String echo,
                    Optional<UUID> alex, int stage, long stageAt, List<String> seen) {
        this.ending = ending;
        this.endedAt = endedAt;
        this.decider = decider.orElse(null);
        this.carriers = new LinkedHashSet<>(carriers);
        this.gamemodes = new HashMap<>(gamemodes);
        this.cycle = cycle;
        this.echo = echo;
        this.alex = alex.orElse(null);
        this.stage = stage;
        this.stageAt = stageAt;
        this.seen = new LinkedHashSet<>(seen);
    }

    public static Endings get(MinecraftServer server) {
        return server.getDataStorage().computeIfAbsent(TYPE);
    }

    public @Nullable Kind kind() {
        return ending.isEmpty() ? null : Kind.byId(ending);
    }

    private static Script.@Nullable Runner epilogue;
    private static long nextAlexLine;
    private static final Map<UUID, Long> NEXT_ECHO = new HashMap<>();
    private static final List<Later> LATER = new ArrayList<>();
    private static boolean leftSitting;

    private record Later(long at, Runnable what) {}

    public static void resetTransient() {
        epilogue = null;
        nextAlexLine = 0;
        NEXT_ECHO.clear();
        LATER.clear();
        leftSitting = false;
    }

    private static void later(MinecraftServer server, int ticks, Runnable what) {
        LATER.add(new Later(server.overworld().getGameTime() + ticks, what));
    }

    /** Steve sits in the House of Four, waiting (Left Behind). */
    public static boolean steveSitting() {
        return leftSitting;
    }

    public static boolean over(MinecraftServer server) {
        return !get(server).ending.isEmpty();
    }

    // ---- at the middle -------------------------------------------------------------------------------

    static List<Script.Line> middleLines(Kind kind) {
        return switch (kind) {
            case TRUE -> Script.TOMORROW;
            case SECRET -> Script.BEFORE_THE_SEED;
            case DREAM -> Script.DREAM;
            case ONE_WITH_HIM -> Script.ONE_WITH_HIM;
            case LEFT_BEHIND -> Script.LEFT_BEHIND;
            case NOTHING_LEFT -> Script.NOTHING_LEFT;
        };
    }

    /** What happens between the lines at the middle. */
    static void cueAtMiddle(MinecraftServer server, String what, @Nullable OriginalSteve steve, @Nullable Herobrine him, List<ServerPlayer> inside) {
        switch (what) {
            case "release" -> {
                // He lets go. Not beaten: there's nothing left for him to hold.
                if (him != null && !him.isRemoved()) him.vanish((ServerLevel) him.level(), false);
                Finale.forgetHim();
                for (ServerPlayer p : inside) {
                    Fx.screen(p, FxPayload.WHITE, 110);
                    Fx.soundTo(p, ModSounds.CROSSING_HUM, SoundSource.AMBIENT, 1.5f, 1.3f);
                }
            }
            case "withdraw" -> {
                // He doesn't go in a puff of smoke. He just isn't there any more.
                if (him != null && !him.isRemoved()) him.discard();
                Finale.forgetHim();
                for (ServerPlayer p : inside) Fx.screen(p, FxPayload.WHITE, 110);
            }
            case "white" -> {
                for (ServerPlayer p : inside) {
                    Fx.screen(p, FxPayload.WHITE, 110);
                    Fx.staticFlash(p, 10);
                }
            }
            case "memories" -> memories(server, inside);
            case "taken" -> {
                for (ServerPlayer p : inside) {
                    Fx.eyes(p, 40);
                    Fx.shake(p, 60);
                    Fx.staticFlash(p, 30);
                }
                if (steve != null) {
                    Fx.vanishPuff(steve);
                    steve.discard();
                }
                SteveMemory memory = SteveMemory.get(server);
                memory.setFlag("steve_gone");
                memory.setFlag("steve_taken");
                memory.setDirty();
            }
            default -> { }
        }
    }

    /** One With Him: his memories come through, too fast to hold on to. */
    private static void memories(MinecraftServer server, List<ServerPlayer> inside) {
        String[] seen = {"A hill, the first night. A hole dug with bare hands.", "Four of them on a roof, counting the stars wrong on purpose.",
                "A bridge, half built. Someone shouting to hold the door.", "A boy with a notebook, drawing a man on a hill.",
                "Roses by a well. Somebody waiting.", "A world, going quiet. Then another one."};
        for (ServerPlayer p : inside) {
            Score.play(p, Score.FOUR);
            Fx.staticFlash(p, 16);
        }
        for (int i = 0; i < seen.length; i++) {
            final String line = seen[i];
            final int k = i;
            later(server, 20 + i * 40, () -> {
                for (ServerPlayer p : inside) {
                    if (p.isRemoved()) continue;
                    Fx.title(p, Component.empty(), Component.literal(line).withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC), 4, 30, 6);
                    Fx.staticFlash(p, 6);
                    if (k % 2 == 0 && ServerPlayNetworking.canSend(p, HallucinationPayload.TYPE)) {
                        Vec3 at = p.position().add(p.getLookAngle().multiply(1, 0, 1).normalize().scale(10)).add(k - 2, 0, 2 - k);
                        ServerPlayNetworking.send(p, new HallucinationPayload(k / 2 % 3, 0, at.x, p.getY(), at.z, p.getYRot() + 180f, 60));
                    }
                }
            });
        }
    }

    // ---- after the middle -----------------------------------------------------------------------------

    /** The ending's lines at the middle are done: everyone wakes up into it. */
    static void afterMiddle(MinecraftServer server, Expedition ex, Kind kind, @Nullable UUID deciderId, @Nullable OriginalSteve steve) {
        Endings e = get(server);
        SteveMemory memory = SteveMemory.get(server);
        long now = server.overworld().getGameTime();
        ServerLevel dream = DreamWorld.level(server);
        if (dream != null) Finale.clearFragments(dream);
        List<ServerPlayer> inside = new ArrayList<>();
        for (Expedition.Member m : ex.members) {
            ServerPlayer p = server.getPlayerList().getPlayer(m.id);
            if (p != null && m.state == Expedition.IN && DreamWorld.is(p.level())) inside.add(p);
        }
        e.seen.add(kind.id);
        e.decider = deciderId;
        e.endedAt = now;
        memory.setFlag("ending_seen_" + kind.id);
        Journal.unlock(server, "ending_" + kind.id);
        Progress.grantAll(server, "ending_" + kind.id);
        StoryLog.beat(server, null, "ending_" + kind.id);
        LeftBehind.LOGGER.info("Ending reached: {}", kind.title);
        switch (kind) {
            case TRUE, SECRET -> {
                memory.setFlag("herobrine_gone");
                memory.sanity = 100f;
                if (deciderId != null) memory.relationship(deciderId).addTrust(10f);
                wakeAll(server, ex, inside, steve, true);
                e.ending = kind.id;
                e.stage = 1;
                e.stageAt = now + 120;
            }
            case ONE_WITH_HIM -> {
                memory.setFlag("herobrine_gone");
                memory.sanity = Math.max(memory.sanity, 80f);
                if (deciderId != null) e.carriers.add(deciderId);
                wakeAll(server, ex, inside, steve, true);
                e.ending = kind.id;
                e.stage = 1;
                e.stageAt = now + 120;
            }
            case LEFT_BEHIND -> {
                memory.setFlag("steve_gone");
                memory.setFlag("steve_left_behind");
                for (ServerPlayer p : inside) Crossing.wake(server, ex, p, "back");
                ex.steveOut = true;
                Crossing.finish(server, ex);
                if (steve != null && dream != null) {
                    // Back to the house, to the place where they used to sit.
                    steve.getNavigation().stop();
                    steve.orderNothing();
                    BlockPos seat = DreamBuild.ARRIVALS[4];
                    steve.teleportTo(seat.getX() + 0.5, seat.getY(), seat.getZ() + 0.5);
                    steve.setState(OriginalSteve.STATE_SIT);
                    steve.gaze(Vec3.atCenterOf(DreamBuild.DOORSTEP).add(0, 1, 0));
                    leftSitting = true;
                }
                e.ending = kind.id;
                e.stage = 1;
                e.stageAt = now + 80;
                for (ServerPlayer p : inside) e.carriers.add(p.getUUID());
            }
            case NOTHING_LEFT -> {
                memory.setFlag("steve_gone");
                memory.setFlag("steve_taken");
                memory.setFlag("herobrine_won");
                if (steve != null && !steve.isRemoved()) steve.discard();
                ex.steveOut = true;
                for (ServerPlayer p : inside) Crossing.wake(server, ex, p, "back");
                Crossing.finish(server, ex);
                e.ending = kind.id;
                e.stage = 1;
                e.stageAt = now + 60;
            }
            case DREAM -> {
                wakeAll(server, ex, inside, steve, false);
                newCycle(server, deciderId);
            }
        }
        memory.setDirty();
        e.setDirty();
    }

    private static void wakeAll(MinecraftServer server, Expedition ex, List<ServerPlayer> inside, @Nullable OriginalSteve steve, boolean morning) {
        for (ServerPlayer p : inside) Crossing.wake(server, ex, p, "back");
        if (steve != null && !steve.isRemoved()) Crossing.wakeSteve(server, ex, steve);
        ex.steveOut = true;
        Crossing.finish(server, ex);
        if (morning) Crossing.morning(server);
        SteveMemory.get(server).setCounter("last_crossing_end", server.overworld().getGameTime());
    }

    // ---- the world after ------------------------------------------------------------------------------

    /** Every tick, from the crossing's tick. */
    public static void tick(MinecraftServer server) {
        long now = server.overworld().getGameTime();
        if (!LATER.isEmpty()) {
            List<Later> due = new ArrayList<>();
            for (Iterator<Later> it = LATER.iterator(); it.hasNext(); ) {
                Later l = it.next();
                if (now >= l.at()) {
                    due.add(l);
                    it.remove();
                }
            }
            for (Later l : due) l.what().run();
        }
        Endings e = get(server);
        Kind kind = e.kind();
        if (kind == null) {
            if (!e.echo.isEmpty() && now % 20 == 0) echoTick(server, e, now);
            return;
        }
        switch (kind) {
            case TRUE, SECRET -> tomorrowTick(server, e, kind, now);
            case ONE_WITH_HIM -> oneTick(server, e, now);
            case LEFT_BEHIND -> leftTick(server, e, now);
            case NOTHING_LEFT -> nothingTick(server, e, now);
            default -> { }
        }
    }

    // ---- Tomorrow, and Before the Seed -----------------------------------------------------------------

    private static void tomorrowTick(MinecraftServer server, Endings e, Kind kind, long now) {
        ServerLevel level = server.overworld();
        OriginalSteve steve = StoryDirector.findSteve(level);
        if (e.stage == 1 && now >= e.stageAt && steve != null) {
            e.stage = 2;
            e.setDirty();
            epilogue = new Script.Runner(Script.MORNING, now);
            for (ServerPlayer p : level.players()) Score.stop(p);
        }
        if (e.stage == 2 || e.stage == 3) {
            if (epilogue == null) {
                // A restart in the middle of the morning: pick it up where it makes sense.
                epilogue = new Script.Runner(e.stage == 2 ? Script.MORNING : Script.ALEX, now);
            }
            Alex alex = findAlex(server, e);
            if (e.stage == 3 && alex != null && steve != null && !alex.arrived()) {
                alex.walkTo(steve.position().add(steve.getLookAngle().multiply(1, 0, 1).normalize().scale(2.0)));
                if (now - e.stageAt < 20 * 50) return; // she's still walking over
            }
            Script.Cast cast = epilogueCast(server, steve, alex, kind);
            if (epilogue.tick(now, cast)) epilogue = null;
        }
        if (e.stage >= 4 && now % 20 == 0) {
            Alex alex = findAlex(server, e);
            if (alex == null && steve != null && now - e.stageAt > 24000 && level.isBrightOutside()) {
                spawnAlex(server, e, steve, 12);
                e.stageAt = now;
            }
            if (alex != null && now > nextAlexLine) {
                nextAlexLine = now + 20 * 60 * 8 + level.getRandom().nextInt(20 * 60 * 6);
                for (ServerPlayer p : level.players()) {
                    if (p.distanceTo(alex) < 8) {
                        Script.say(Script.ALEX_IDLE.get(level.getRandom().nextInt(Script.ALEX_IDLE.size())), epilogueCast(server, steve, alex, kind));
                        break;
                    }
                }
            }
        }
    }

    private static Script.Cast epilogueCast(MinecraftServer server, @Nullable OriginalSteve steve, @Nullable Alex alex, Kind kind) {
        return new Script.Cast() {
            @Override
            public @Nullable Entity speaker(Script.Voice voice) {
                return switch (voice) {
                    case STEVE -> steve;
                    case ALEX -> alex;
                    default -> null;
                };
            }

            @Override
            public List<ServerPlayer> audience() {
                return server.overworld().players();
            }

            @Override
            public void cue(String what) {
                Endings e = get(server);
                long now = server.overworld().getGameTime();
                if (what.equals("alex")) {
                    if (steve != null) spawnAlex(server, e, steve, 26);
                    for (ServerPlayer p : server.overworld().players()) Score.play(p, Score.TOMORROW);
                    e.stage = 3;
                    e.stageAt = now;
                    e.setDirty();
                    epilogue = new Script.Runner(Script.ALEX, now + 20);
                } else if (what.equals("end")) {
                    e.stage = 4;
                    e.stageAt = now;
                    e.setDirty();
                    credits(server, kind);
                    if (kind == Kind.SECRET) {
                        later(server, 20 * 34, () -> {
                            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                                Fx.title(p, Component.literal("LEFT BEHIND II").withStyle(ChatFormatting.DARK_GRAY),
                                        Component.literal("Before the Seed").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC), 30, 100, 40);
                            }
                            Journal.unlock(server, "note_before_the_seed");
                        });
                    }
                }
            }
        };
    }

    private static @Nullable Alex findAlex(MinecraftServer server, Endings e) {
        if (e.alex == null) return null;
        Entity found = server.overworld().getEntity(e.alex);
        return found instanceof Alex a && a.isAlive() ? a : null;
    }

    private static void spawnAlex(MinecraftServer server, Endings e, OriginalSteve steve, int distance) {
        ServerLevel level = server.overworld();
        for (Alex old : level.getEntitiesOfClass(Alex.class, new AABB(steve.blockPosition()).inflate(96))) old.discard();
        Alex alex = ModEntities.ALEX.create(level, EntitySpawnReason.EVENT);
        if (alex == null) return;
        // From the east, where the sun comes up.
        BlockPos from = StoryDirector.surfaceNear(level, steve.blockPosition().east(distance), 0, 6);
        if (from == null) from = StoryDirector.surfaceNear(level, steve.blockPosition(), distance - 6, distance + 6);
        if (from == null) from = steve.blockPosition().east(4);
        alex.snapTo(from.getX() + 0.5, from.getY(), from.getZ() + 0.5, 90f, 0f);
        level.addFreshEntity(alex);
        alex.walkTo(steve.position().add(2, 0, 0));
        e.alex = alex.getUUID();
        e.setDirty();
        LeftBehind.LOGGER.info("Alex walks up from the east, at {}", from);
    }

    // ---- One With Him ---------------------------------------------------------------------------------

    private static void oneTick(MinecraftServer server, Endings e, long now) {
        ServerLevel level = server.overworld();
        OriginalSteve steve = StoryDirector.findSteve(level);
        if (e.stage == 1 && now >= e.stageAt) {
            e.stage = 2;
            e.stageAt = now;
            e.setDirty();
            if (steve != null) SteveVoice.steve(steve, Script.ONE_AFTER.text());
            credits(server, Kind.ONE_WITH_HIM);
        }
        if (e.stage < 2 || now % 20 != 0) return;
        // Now and then, something of his comes back to you.
        for (UUID id : e.carriers) {
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            if (p == null || p.level() != level) continue;
            long next = NEXT_ECHO.computeIfAbsent(id, k -> now + 20 * 60 * 4 + level.getRandom().nextInt(20 * 60 * 4));
            if (now < next) continue;
            NEXT_ECHO.put(id, now + 20 * 60 * 12 + level.getRandom().nextInt(20 * 60 * 10));
            Script.Line line = Script.ECHOES.get(level.getRandom().nextInt(Script.ECHOES.size()));
            Script.say(line, new Script.Cast() {
                @Override
                public @Nullable Entity speaker(Script.Voice voice) {
                    return null;
                }

                @Override
                public List<ServerPlayer> audience() {
                    return List.of(p);
                }

                @Override
                public void cue(String what) { }
            });
            Fx.staticFlash(p, 6);
            if (level.getRandom().nextBoolean() && ServerPlayNetworking.canSend(p, HallucinationPayload.TYPE)) {
                Vec3 at = Fx.behind(p, -22);
                ServerPlayNetworking.send(p, new HallucinationPayload(level.getRandom().nextInt(3), 0, at.x, p.getY(), at.z, p.getYRot() + 180f, 20 * 8));
            }
            Journal.unlock(server, "note_echoes");
            LeftBehind.LOGGER.info("{} remembers something that isn't theirs", p.getName().getString());
        }
    }

    // ---- Left Behind ------------------------------------------------------------------------------------

    private static void leftTick(MinecraftServer server, Endings e, long now) {
        ServerLevel dream = DreamWorld.level(server);
        if (e.stage == 1 && now >= e.stageAt) {
            e.stage = 2;
            e.stageAt = now;
            e.setDirty();
            if (dream != null) {
                for (ServerPlayer p : server.getPlayerList().getPlayers()) lastLook(server, e, dream, p);
            }
            later(server, 120, () -> {
                ServerLevel d = DreamWorld.level(server);
                OriginalSteve steve = d == null ? null : StoryDirector.findSteve(d);
                if (steve != null) SteveVoice.steve(steve, Script.LEFT_WAITS.text());
            });
        }
        if (e.stage == 2 && now - e.stageAt > 20 * 18) {
            e.stage = 3;
            e.stageAt = now;
            e.setDirty();
            for (ServerPlayer p : server.getPlayerList().getPlayers()) giveBack(server, e, p);
            credits(server, Kind.LEFT_BEHIND);
        }
        if (dream != null && now % 100 == 0) {
            OriginalSteve steve = StoryDirector.findSteve(dream);
            leftSitting = steve != null;
            if (steve != null) steve.setState(OriginalSteve.STATE_SIT);
        }
    }

    /** One last look: the House of Four, from the doorway, and him at the table. */
    private static void lastLook(MinecraftServer server, Endings e, ServerLevel dream, ServerPlayer p) {
        e.gamemodes.putIfAbsent(p.getUUID().toString(), p.gameMode.getGameModeForPlayer().getName());
        e.setDirty();
        p.setGameMode(GameType.SPECTATOR);
        BlockPos seat = DreamBuild.ARRIVALS[4];
        Vec3 eye = Vec3.atBottomCenterOf(DreamBuild.DOORSTEP).add(0, 1.2, 4.5);
        Vec3 to = Vec3.atCenterOf(seat).subtract(eye);
        float yaw = (float) (Math.toDegrees(Math.atan2(to.z, to.x)) - 90.0);
        float pitch = (float) -Math.toDegrees(Math.atan2(to.y, Math.hypot(to.x, to.z)));
        p.teleport(new TeleportTransition(dream, eye, Vec3.ZERO, yaw, pitch, TeleportTransition.DO_NOTHING));
        Fx.blackout(p, 30);
        Score.play(p, Score.LEFT);
        Fx.title(p, Component.literal(Kind.LEFT_BEHIND.title).withStyle(ChatFormatting.GRAY),
                Component.literal("He waits.").withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC), 40, 160, 60);
    }

    private static void giveBack(MinecraftServer server, Endings e, ServerPlayer p) {
        String mode = e.gamemodes.remove(p.getUUID().toString());
        if (mode == null) return;
        e.setDirty();
        p.setGameMode(GameType.byName(mode, GameType.SURVIVAL));
        if (!p.level().dimension().equals(server.overworld().dimension())) {
            ServerPlayer.RespawnConfig config = p.getRespawnConfig();
            BlockPos at = config != null && config.respawnData().globalPos().dimension().equals(server.overworld().dimension())
                    ? config.respawnData().pos() : server.overworld().getRespawnData().pos();
            Vec3 stand = Crossing.standUp(server.overworld(), at);
            p.teleport(new TeleportTransition(server.overworld(), stand, Vec3.ZERO, p.getYRot(), 0f, TeleportTransition.DO_NOTHING));
        }
        Fx.blackout(p, 40);
    }

    // ---- Nothing Left -------------------------------------------------------------------------------------

    private static void nothingTick(MinecraftServer server, Endings e, long now) {
        if (e.stage == 1 && now >= e.stageAt) {
            e.stage = 2;
            e.stageAt = now;
            e.setDirty();
            stopTheSun(server, true);
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                e.gamemodes.putIfAbsent(p.getUUID().toString(), p.gameMode.getGameModeForPlayer().getName());
                p.setGameMode(GameType.SPECTATOR);
                Fx.screen(p, FxPayload.UNMAKE, 45);
                Score.play(p, Score.NOTHING);
            }
            LeftBehind.LOGGER.info("Nothing Left: the world is coming apart (on every screen; nothing is deleted)");
        }
        if (e.stage == 2 && now - e.stageAt > 20 * 46) {
            e.stage = 3;
            e.stageAt = now;
            e.setDirty();
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                Fx.screen(p, FxPayload.VOID, 1);
                Fx.title(p, Component.literal(Kind.NOTHING_LEFT.title).withStyle(ChatFormatting.DARK_RED),
                        Component.literal("There was no next time.").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC), 40, 140, 40);
            }
        }
        if (e.stage == 3 && now - e.stageAt > 20 * 12) {
            e.stage = 4;
            e.stageAt = now;
            e.setDirty();
            for (ServerPlayer p : List.copyOf(server.getPlayerList().getPlayers())) {
                p.connection.disconnect(Component.literal("Nothing is left.").withStyle(ChatFormatting.GRAY));
            }
        }
        if (e.stage >= 3 && now % 40 == 0) {
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                if (!p.isSpectator()) {
                    e.gamemodes.putIfAbsent(p.getUUID().toString(), p.gameMode.getGameModeForPlayer().getName());
                    e.setDirty();
                    p.setGameMode(GameType.SPECTATOR);
                }
            }
        }
    }

    private static void stopTheSun(MinecraftServer server, boolean stop) {
        Optional<Holder<WorldClock>> clock = server.overworld().dimensionType().defaultClock();
        if (clock.isEmpty()) return;
        if (stop) server.clockManager().setTotalTicks(clock.get(), 18000);
        server.clockManager().setPaused(clock.get(), stop);
    }

    /** Someone joins a world that's in an ending. */
    public static void onJoin(ServerPlayer p) {
        MinecraftServer server = p.level().getServer();
        Endings e = get(server);
        Kind kind = e.kind();
        if (kind == Kind.NOTHING_LEFT && e.stage >= 3) {
            e.gamemodes.putIfAbsent(p.getUUID().toString(), p.gameMode.getGameModeForPlayer().getName());
            e.setDirty();
            p.setGameMode(GameType.SPECTATOR);
            later(server, 20, () -> {
                Fx.screen(p, FxPayload.VOID, 1);
                p.sendSystemMessage(Component.literal("Nothing is left.").withStyle(ChatFormatting.GRAY));
                p.sendSystemMessage(Component.literal("(This world was not deleted. The host or an operator can bring it back with /steve restore.)")
                        .withStyle(ChatFormatting.DARK_GRAY));
            });
        } else if (kind == Kind.LEFT_BEHIND && e.stage >= 3) {
            giveBack(server, e, p);
        }
    }

    // ---- It's All a Dream --------------------------------------------------------------------------------

    /** Everything begins again: the story, him, the dream. Not the world you built (that stays), and not quite all of Steve. */
    static void newCycle(MinecraftServer server, @Nullable UUID deciderId) {
        Endings e = get(server);
        SteveMemory memory = SteveMemory.get(server);
        String name = deciderId == null ? null : memory.relationship(deciderId).note("name");
        e.echo = name != null ? "name:" + name : "tomorrow";
        e.cycle++;
        e.ending = "";
        e.stage = 0;
        e.decider = deciderId;
        e.setDirty();
        // His memory: as if he had only just arrived.
        List<String> keep = new ArrayList<>();
        for (String f : memory.flags) if (f.startsWith("set_") || f.startsWith("ending_seen_")) keep.add(f);
        memory.flags.clear();
        memory.flags.addAll(keep);
        memory.relationships.clear();
        memory.habits.clear();
        memory.counters.clear();
        memory.journal.clear();
        memory.nightLog.clear();
        memory.learned.clear();
        memory.storyLog.clear();
        memory.breaches = 0;
        memory.sanity = 100f;
        memory.steveDead = false;
        memory.setCounter("cycle", e.cycle);
        memory.setDirty();
        Expedition.get(server).reset();
        LoreLedger.get(server).reset();
        Aftermath.forceEnd(server);
        LastHouse.get(server).forgetHell();
        // Morning, at the beginning.
        ServerLevel level = server.overworld();
        Optional<Holder<WorldClock>> clock = level.dimensionType().defaultClock();
        clock.ifPresent(c -> server.clockManager().moveToTimeMarker(c, ClockTimeMarkers.WAKE_UP_FROM_SLEEP));
        BlockPos spawn = level.getRespawnData().pos();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            Vec3 at = Crossing.standUp(level, StoryDirector.surfaceNear(level, spawn, 0, 4) == null ? spawn : StoryDirector.surfaceNear(level, spawn, 0, 4));
            p.teleport(new TeleportTransition(level, at, Vec3.ZERO, p.getYRot(), 0f, TeleportTransition.DO_NOTHING));
            Fx.screen(p, FxPayload.WHITE, 60);
            Fx.title(p, Component.literal(Kind.DREAM.title).withStyle(ChatFormatting.WHITE),
                    Component.literal(Kind.DREAM.subtitle).withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC), 30, 100, 40);
        }
        later(server, 20 * 7, () -> {
            OriginalSteve steve = StoryDirector.findSteve(level);
            ServerPlayer who = deciderId == null ? null : server.getPlayerList().getPlayer(deciderId);
            if (who == null && !level.players().isEmpty()) who = level.players().getFirst();
            if (steve != null && who != null) {
                StoryDirector.moveNear(level, steve, who.blockPosition(), 2, 4);
                steve.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, who.getEyePosition());
                SteveVoice.steve(steve, Script.GOOD_MORNING.text());
            }
            credits(server, Kind.DREAM);
        });
        get(server).stageAt = level.getGameTime() + 20 * 60 * 4;
        LeftBehind.LOGGER.info("It's All a Dream: the world begins again (cycle {}); what got through: {}", e.cycle, e.echo);
    }

    /** The one thing that got through, said once, when the player who chose is close. */
    private static void echoTick(MinecraftServer server, Endings e, long now) {
        if (now < e.stageAt) return;
        ServerLevel level = server.overworld();
        OriginalSteve steve = StoryDirector.findSteve(level);
        ServerPlayer who = e.decider == null ? null : server.getPlayerList().getPlayer(e.decider);
        if (steve == null || who == null || who.level() != level || who.distanceTo(steve) > 8) return;
        if (e.echo.startsWith("name:")) {
            String name = e.echo.substring(5);
            SteveVoice.steve(steve, "I know your name. " + name + ". Nobody told me. ...that's strange, isn't it?", Script.KNOWS_NAME.text());
            SteveMemory.get(server).relationship(who.getUUID()).notes.put("name", name);
        } else {
            SteveVoice.steve(steve, Script.KNOWS_TOMORROW.text());
        }
        e.echo = "";
        e.setDirty();
        LeftBehind.LOGGER.info("Something got through the reset");
    }

    // ---- the end card ---------------------------------------------------------------------------------------

    private static void credits(MinecraftServer server, Kind kind) {
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            Fx.title(p, Component.literal(kind.title).withStyle(kind == Kind.NOTHING_LEFT ? ChatFormatting.DARK_RED : ChatFormatting.WHITE),
                    Component.literal(kind.subtitle).withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC), 40, 120, 40);
            if (kind != Kind.DREAM) later(server, 20 * 9, () -> Fx.screen(p, FxPayload.CREDITS, kind.ordinal()));
        }
    }

    // ---- for the host -----------------------------------------------------------------------------------------

    /** Undoes an ending's state (Nothing Left above all): game modes back, the sun moving, him and Steve back. */
    public static String undo(MinecraftServer server) {
        Endings e = get(server);
        SteveMemory memory = SteveMemory.get(server);
        String was = e.ending;
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            Fx.screen(p, FxPayload.VOID, 0);
            p.connection.send(new net.minecraft.network.protocol.game.ClientboundClearTitlesPacket(true));
            // The world was only ever taken apart on their screens: send it to them again, whole.
            ServerLevel here = p.level();
            p.getChunkTrackingView().forEach(c -> {
                net.minecraft.world.level.chunk.LevelChunk chunk = here.getChunkSource().getChunkNow(c.x(), c.z());
                if (chunk != null) p.connection.chunkSender.markChunkPendingToSend(chunk);
            });
            String mode = e.gamemodes.remove(p.getUUID().toString());
            if (mode != null) p.setGameMode(GameType.byName(mode, GameType.SURVIVAL));
            if (!p.level().dimension().equals(server.overworld().dimension()) && !Crossing.dreaming(p.level())) continue;
            if (Crossing.dreaming(p.level())) {
                BlockPos at = server.overworld().getRespawnData().pos();
                p.teleport(new TeleportTransition(server.overworld(), Crossing.standUp(server.overworld(), at), Vec3.ZERO, 0f, 0f, TeleportTransition.DO_NOTHING));
            }
        }
        stopTheSun(server, false);
        for (String flag : new String[]{"steve_gone", "steve_taken", "steve_left_behind", "herobrine_gone", "herobrine_won", "middle_done"}) memory.clearFlag(flag);
        memory.steveDead = false;
        memory.setDirty();
        ServerLevel dream = DreamWorld.level(server);
        OriginalSteve left = dream == null ? null : StoryDirector.findSteve(dream);
        if (left != null) left.discard();
        leftSitting = false;
        e.carriers.clear();
        NEXT_ECHO.clear();
        // Undone means before it happened: she hasn't come walking up the hill yet either.
        Alex alex = findAlex(server, e);
        if (alex != null) alex.discard();
        e.alex = null;
        e.ending = "";
        e.stage = 0;
        e.setDirty();
        LeftBehind.LOGGER.info("The ending '{}' was undone by the host", was);
        return was.isEmpty() ? "No ending to undo." : "Undid the ending '" + was + "'. Steve will find you again, and the last crossing is open.";
    }

    /** For the test command: plays an ending now, from the middle if they're there, or straight to what comes after. */
    public static String play(MinecraftServer server, Kind kind, @Nullable ServerPlayer who) {
        long now = server.overworld().getGameTime();
        if (Finale.busy()) {
            Finale.begin(server, kind, who, now);
            return "Playing " + kind.title + " at the middle.";
        }
        Expedition ex = Expedition.get(server);
        ServerLevel dream = DreamWorld.level(server);
        OriginalSteve steve = dream == null ? null : StoryDirector.findSteve(dream);
        if (steve == null) steve = StoryDirector.findSteve(server.overworld());
        SteveMemory.get(server).setFlag("middle_done");
        afterMiddle(server, ex, kind, who == null ? null : who.getUUID(), steve);
        return "Playing what comes after " + kind.title + ".";
    }

    public static String status(MinecraftServer server) {
        Endings e = get(server);
        return "ending '" + e.ending + "', stage " + e.stage + ", cycle " + e.cycle + ", echo '" + e.echo + "', seen " + e.seen
                + ", carriers " + e.carriers.size() + ", alex " + (e.alex != null) + "; middle: " + Finale.status();
    }
}
