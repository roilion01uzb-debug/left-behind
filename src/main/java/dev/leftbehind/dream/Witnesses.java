package dev.leftbehind.dream;

import dev.leftbehind.LeftBehind;
import dev.leftbehind.block.TornCanvasBlock;
import dev.leftbehind.entity.Herobrine;
import dev.leftbehind.entity.OriginalSteve;
import dev.leftbehind.entity.dream.Witness;
import dev.leftbehind.fx.Fx;
import dev.leftbehind.memory.SteveMemory;
import dev.leftbehind.registry.ModBlocks;
import dev.leftbehind.registry.ModEntities;
import dev.leftbehind.registry.ModItems;
import dev.leftbehind.registry.ModSounds;
import dev.leftbehind.story.Journal;
import dev.leftbehind.story.Score;
import dev.leftbehind.story.SteveVoice;
import dev.leftbehind.story.StoryDirector;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * The witnesses: the ones Steve left behind, still here, each where they were when the world stopped.
 *
 * <p>One comes forward each crossing, from the second on, in order: Rana, Black Steve, Beast Boy, then the
 * Cartographer, who never knew Steve at all. Each tells their part of what happened, with Steve there to hear it,
 * and gives something they kept. Then he comes for them, because they told. What happens next is up to you: break
 * his hold the way that was theirs, hold them until he lets go, or kill them while he has them. Whatever you choose
 * is written down in the {@link LoreLedger} and stays that way.
 */
public final class Witnesses {
    public enum Who {
        RANA("rana", "Rana", 0xF28CA0, 1, Testimony.Voice.RANA, Testimony.Voice.RANA_P),
        BLACK_STEVE("black_steve", "Black Steve", 0xD9A66B, 2, Testimony.Voice.BLACK_STEVE, Testimony.Voice.BLACK_STEVE_P),
        BEAST_BOY("beast_boy", "Beast Boy", 0x9ED36A, 3, Testimony.Voice.BEAST_BOY, Testimony.Voice.BEAST_BOY_P),
        CARTOGRAPHER("cartographer", "The Cartographer", 0xE6CF9A, 0, Testimony.Voice.CARTOGRAPHER, Testimony.Voice.CARTOGRAPHER_P);

        public final String id;
        public final String title;
        public final int color;
        /** Their strip of the Torn Canvas (the Cartographer's is Steve's, which he found). */
        public final int strip;
        public final Testimony.Voice voice;
        public final Testimony.Voice possessed;

        Who(String id, String title, int color, int strip, Testimony.Voice voice, Testimony.Voice possessed) {
            this.id = id;
            this.title = title;
            this.color = color;
            this.strip = strip;
            this.voice = voice;
            this.possessed = possessed;
        }

        public DreamPlaces.Place place() {
            return switch (this) {
                case RANA -> DreamPlaces.GARDEN;
                case BLACK_STEVE -> DreamPlaces.BRIDGE;
                case BEAST_BOY -> DreamPlaces.LOOKOUT;
                case CARTOGRAPHER -> DreamPlaces.HALL;
            };
        }

        public List<Testimony.Line> tells() {
            return switch (this) {
                case RANA -> Testimony.RANA_TELLS;
                case BLACK_STEVE -> Testimony.BLACK_STEVE_TELLS;
                case BEAST_BOY -> Testimony.BEAST_BOY_TELLS;
                case CARTOGRAPHER -> Testimony.CARTOGRAPHER_TELLS;
            };
        }

        public List<Testimony.Line> turns() {
            return switch (this) {
                case RANA -> Testimony.RANA_TURNS;
                case BLACK_STEVE -> Testimony.BLACK_STEVE_TURNS;
                case BEAST_BOY -> Testimony.BEAST_BOY_TURNS;
                case CARTOGRAPHER -> Testimony.CARTOGRAPHER_TURNS;
            };
        }

        public List<Testimony.Line> hints() {
            return switch (this) {
                case RANA -> Testimony.RANA_HINTS;
                case BLACK_STEVE -> Testimony.BLACK_STEVE_HINTS;
                case BEAST_BOY -> Testimony.BEAST_BOY_HINTS;
                case CARTOGRAPHER -> Testimony.CARTOGRAPHER_HINTS;
            };
        }

        public List<Testimony.Line> freed() {
            return switch (this) {
                case RANA -> Testimony.RANA_FREED;
                case BLACK_STEVE -> Testimony.BLACK_STEVE_FREED;
                case BEAST_BOY -> Testimony.BEAST_BOY_FREED;
                case CARTOGRAPHER -> Testimony.CARTOGRAPHER_FREED;
            };
        }

        public List<Testimony.Line> held() {
            return switch (this) {
                case RANA -> Testimony.RANA_HELD;
                case BLACK_STEVE -> Testimony.BLACK_STEVE_HELD;
                case BEAST_BOY -> Testimony.BEAST_BOY_HELD;
                case CARTOGRAPHER -> Testimony.CARTOGRAPHER_HELD;
            };
        }

        public List<Testimony.Line> idle() {
            return switch (this) {
                case RANA -> Testimony.RANA_IDLE;
                case BLACK_STEVE -> Testimony.BLACK_STEVE_IDLE;
                case BEAST_BOY -> Testimony.BEAST_BOY_IDLE;
                case CARTOGRAPHER -> Testimony.CARTOGRAPHER_IDLE;
            };
        }

        public List<Testimony.Line> alone() {
            return switch (this) {
                case RANA -> Testimony.RANA_ALONE;
                case BLACK_STEVE -> Testimony.BLACK_STEVE_ALONE;
                case BEAST_BOY -> Testimony.BEAST_BOY_ALONE;
                case CARTOGRAPHER -> Testimony.CARTOGRAPHER_ALONE;
            };
        }

        public List<Testimony.Line> killed() {
            return switch (this) {
                case RANA -> Testimony.RANA_KILLED;
                case BLACK_STEVE -> Testimony.BLACK_STEVE_KILLED;
                case BEAST_BOY -> Testimony.BEAST_BOY_KILLED;
                case CARTOGRAPHER -> Testimony.CARTOGRAPHER_KILLED;
            };
        }

        /** What they give at the end of their part. */
        public ItemStack gift() {
            return switch (this) {
                case RANA -> new ItemStack(ModItems.KEEPSAKE_LOCKET);
                case BLACK_STEVE -> new ItemStack(ModItems.BLACK_STEVES_HAMMER);
                case BEAST_BOY -> new ItemStack(ModItems.FIELD_MAP);
                case CARTOGRAPHER -> new ItemStack(ModItems.CANVAS_STRIP);
            };
        }

        public static Who of(int i) {
            Who[] all = values();
            return all[Mth.clamp(i, 0, all.length - 1)];
        }

        public static @Nullable Who byId(String id) {
            for (Who w : values()) if (w.id.equals(id)) return w;
            return null;
        }
    }

    /** The colour their name takes while he speaks through them. */
    public static final int POSSESSED_COLOR = 0x9C8F8F;

    private static final int NONE = 0;
    private static final int TELLING = 1;
    private static final int TURNING = 2;
    private static final int ENCOUNTER = 3;
    private static final int SETTLING = 4;

    /** The witness that is really here this crossing. Any other copy (from an older crossing, or a restart) fades. */
    private static final Map<Who, UUID> CURRENT = new EnumMap<>(Who.class);
    private static final Map<Who, Long> NEXT_IDLE = new EnumMap<>(Who.class);
    private static @Nullable Scene scene;
    private static @Nullable Who active;
    private static int phase = NONE;
    private static long phaseSince;
    private static long nextHint;
    private static int hintIndex;

    private Witnesses() {}

    public static void reset() {
        CURRENT.clear();
        NEXT_IDLE.clear();
        scene = null;
        active = null;
        phase = NONE;
        nextHint = 0;
        hintIndex = 0;
        Possession.reset();
    }

    // ---- what the rest of the mod asks ----------------------------------------------------------

    /** A witness is telling, turning or fighting: the afternoon waits, and he doesn't come from outside. */
    public static boolean busy() {
        return active != null && phase != NONE;
    }

    /** As {@link #busy()}, but only while somebody is actually there for it. */
    public static boolean holdsAfternoon(List<ServerPlayer> inside) {
        if (!busy()) return false;
        Witness w = Possession.witness();
        BlockPos at = w != null ? w.blockPosition() : active.place().center();
        for (ServerPlayer p : inside) if (p.blockPosition().closerThan(at, 64)) return true;
        return false;
    }

    public static boolean isCurrent(Witness witness) {
        return witness.getUUID().equals(CURRENT.get(witness.who()));
    }

    public static @Nullable Who active() {
        return active;
    }

    public static boolean inEncounter(Who who) {
        return active == who && phase == ENCOUNTER;
    }

    /** Where each of them waits. */
    public static BlockPos spot(Who who) {
        return switch (who) {
            case RANA -> {
                DreamPlaces.Place p = DreamPlaces.GARDEN;
                yield new BlockPos(p.x(), p.y() + 1, p.z() - 3);
            }
            case BLACK_STEVE -> Possession.Bridge.at(DreamPlaces.BRIDGE.island() - 2, 0, 1);
            case BEAST_BOY -> {
                DreamPlaces.Place p = DreamPlaces.LOOKOUT;
                yield new BlockPos(p.x() - 1, p.y() + 19, p.z() - 1);
            }
            case CARTOGRAPHER -> {
                DreamPlaces.Place p = DreamPlaces.HALL;
                yield new BlockPos(p.x() - 1, p.top() + 1, p.z() - 2);
            }
        };
    }

    /** Where Steve stands to hear them. */
    static BlockPos steveSpot(Who who) {
        return switch (who) {
            case RANA -> spot(who).offset(2, 0, -1);
            case BLACK_STEVE -> Possession.Bridge.at(DreamPlaces.BRIDGE.island() - 4, 1, 1);
            case BEAST_BOY -> spot(who).offset(2, 0, 2);
            case CARTOGRAPHER -> spot(who).offset(2, 0, 2);
        };
    }

    /** Who can be met in this crossing: one more each crossing, from the second, once the one before is settled. */
    public static boolean available(Expedition ex, LoreLedger ledger, Who who) {
        int s = ledger.stage(who);
        if (s == LoreLedger.KILLED) return false;
        if (s != LoreLedger.UNMET) return true;
        if (who == Who.RANA) return ex.crossings >= 2;
        Who before = Who.of(who.ordinal() - 1);
        return ledger.settled(before) && ex.crossings > ledger.crossing(before);
    }

    public static @Nullable Witness entity(ServerLevel dream, Who who) {
        UUID id = CURRENT.get(who);
        if (id == null) return null;
        Entity e = dream.getEntity(id);
        if (e instanceof Witness w && w.isAlive()) return w;
        return null;
    }

    // ---- every tick of a crossing ---------------------------------------------------------------

    static void tick(MinecraftServer server, Expedition ex, ServerLevel dream, @Nullable OriginalSteve steve, List<ServerPlayer> inside, long now) {
        if (inside.isEmpty()) return;
        LoreLedger ledger = LoreLedger.get(server);
        if (scene != null) scene.tick(dream, steve, inside, now);
        if (phase == ENCOUNTER && active != null) {
            Witness w = entity(dream, active);
            if (w != null) Possession.tick(server, dream, w, steve, inside, now);
        }
        Hallucinations.tick(server, ex, dream, steve, inside, now);
        if (now % 20 != 0) return;
        if (now % 100 == 0) updateCanvas(dream, ledger, inside);
        for (Who who : Who.values()) {
            Witness w = entity(dream, who);
            if (!available(ex, ledger, who)) {
                if (w != null && ledger.stage(who) != LoreLedger.KILLED) w.discard();
                continue;
            }
            if (w == null) {
                if (CURRENT.containsKey(who) && dream.getEntity(CURRENT.get(who)) != null) continue;
                if (nearest(inside, who.place().center(), 56) != null) w = spawn(dream, ledger, who);
                if (w == null) continue;
            }
            second(server, ex, dream, ledger, w, steve, inside, now);
        }
        // The hold lets go if everybody walks away from it.
        if (busy() && phase != SETTLING && now - phaseSince > 40) {
            Witness w = entity(dream, active);
            if (w == null || nearest(inside, w.blockPosition(), 72) == null) {
                if (phase == TELLING) abandonTelling(dream, steve);
                else if (phase == ENCOUNTER || phase == TURNING) pauseEncounter(dream, steve);
            }
        }
        if (phase == ENCOUNTER && active != null && now >= nextHint && steve != null && !SteveVoice.isSpeaking(steve)) {
            List<Testimony.Line> hints = active.hints();
            Testimony.Line hint = hints.get(hintIndex++ % hints.size());
            SteveVoice.steve(steve, hint.text());
            nextHint = now + 20 * 22;
        }
    }

    private static @Nullable Witness spawn(ServerLevel dream, LoreLedger ledger, Who who) {
        BlockPos at = spot(who);
        if (!dream.isLoaded(at)) return null;
        Witness w = ModEntities.WITNESS.create(dream, EntitySpawnReason.EVENT);
        if (w == null) return null;
        w.setWho(who);
        w.setHome(at);
        float yaw = switch (who) {
            case RANA -> 0f;
            case BLACK_STEVE -> Possession.Bridge.yaw();
            case BEAST_BOY -> 90f;
            case CARTOGRAPHER -> 180f;
        };
        w.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, yaw, 0);
        w.setYHeadRot(yaw);
        int stage = ledger.stage(who);
        if (stage == LoreLedger.POSSESSED) {
            w.setWitnessState(Witness.POSSESSED);
            w.setEyes(20);
        }
        dream.addFreshEntity(w);
        CURRENT.put(who, w.getUUID());
        LeftBehind.LOGGER.info("{} is at {} (stage {})", who.title, at, stage);
        return w;
    }

    /** Once a second, for each witness who is here. */
    private static void second(MinecraftServer server, Expedition ex, ServerLevel dream, LoreLedger ledger, Witness w, @Nullable OriginalSteve steve,
                               List<ServerPlayer> inside, long now) {
        Who who = w.who();
        if (active == who) return;
        if (busy()) return;
        int stage = ledger.stage(who);
        ServerPlayer near = nearest(inside, w.blockPosition(), who == Who.BEAST_BOY ? 9 : 14);
        if (near != null) w.getLookControl().setLookAt(near, 30, 30);
        boolean danger = DimensionInfluence.approaching() || ex.phase == Expedition.CLOSING || herobrineIn(dream);
        switch (stage) {
            case LoreLedger.UNMET -> {
                if (near == null) return;
                boolean steveHere = steve != null && steve.distanceTo(w) < (who == Who.BEAST_BOY ? 40 : 24);
                if (!steveHere || danger) {
                    if (now >= NEXT_IDLE.getOrDefault(who, 0L)) {
                        say(w, steve, who.alone().get(0));
                        NEXT_IDLE.put(who, now + 20 * 45);
                    }
                    return;
                }
                startTelling(dream, w, steve, inside, now);
            }
            case LoreLedger.TOLD -> {
                if (nearest(inside, w.blockPosition(), 20) != null && !danger) startTurning(dream, w, steve, inside, now);
            }
            case LoreLedger.POSSESSED -> {
                if (nearest(inside, w.blockPosition(), 24) != null) {
                    w.setWitnessState(Witness.POSSESSED);
                    w.setEyes(20);
                    say(w, steve, who.turns().get(0));
                    startEncounter(dream, w, steve, inside, now);
                }
            }
            default -> {
                if (near != null && nearest(inside, w.blockPosition(), 8) != null && now >= NEXT_IDLE.getOrDefault(who, 0L)) {
                    List<Testimony.Line> idle = who.idle();
                    say(w, steve, idle.get((int) ((now / 20) % idle.size())));
                    NEXT_IDLE.put(who, now + 20 * 70);
                }
            }
        }
    }

    // ---- the parts of a witness's story ------------------------------------------------------------

    private static void startTelling(ServerLevel dream, Witness w, OriginalSteve steve, List<ServerPlayer> inside, long now) {
        Who who = w.who();
        active = who;
        phase = TELLING;
        phaseSince = now;
        w.setWitnessState(Witness.TALKING);
        steve.stayAt(steveSpot(who), 20 * 240);
        if (who == Who.BEAST_BOY) Possession.bringSteveUp(dream, steve, steveSpot(who));
        if (who == Who.RANA) for (ServerPlayer p : inside) if (p.distanceTo(w) < 48) Score.play(p, Score.ROSE);
        scene = new Scene(who, who.tells(), now, () -> told(dream, who));
        LeftBehind.LOGGER.info("{} begins to tell their part", who.title);
    }

    private static void abandonTelling(ServerLevel dream, @Nullable OriginalSteve steve) {
        Witness w = active == null ? null : entity(dream, active);
        if (w != null) {
            SteveVoice.interrupt(w);
            w.setWitnessState(Witness.CALM);
        }
        if (steve != null) {
            SteveVoice.interrupt(steve);
            steve.orderNothing();
        }
        scene = null;
        active = null;
        phase = NONE;
    }

    /** They have told it. It's written down, the canvas mends where it can, and they give what they kept. */
    private static void told(ServerLevel dream, Who who) {
        MinecraftServer server = dream.getServer();
        Expedition ex = Expedition.get(server);
        LoreLedger ledger = LoreLedger.get(server);
        ledger.set(who, LoreLedger.TOLD, ex.crossings);
        Witness w = entity(dream, who);
        for (ServerPlayer p : dream.players()) {
            if (w != null && p.distanceTo(w) < 32) {
                ledger.heard(p.getUUID(), who.id);
            }
        }
        Journal.unlock(server, "told_" + who.id);
        if (who == Who.RANA) Journal.unlock(server, "canvas");
        LeftBehind.LOGGER.info("{} has told their part", who.title);
        updateCanvas(dream, ledger, dream.players());
        if (w != null) startTurning(dream, w, StoryDirector.findSteve(dream), dream.players(), dream.getGameTime());
    }

    /** Handed to whoever is nearest, or dropped at their feet. */
    static void give(ServerLevel dream, Who who) {
        Witness w = entity(dream, who);
        if (w == null) return;
        ServerPlayer to = nearest(dream.players(), w.blockPosition(), 24);
        ItemStack gift = who.gift();
        if (to == null) {
            w.spawnAtLocation(dream, gift);
            return;
        }
        if (!to.getInventory().add(gift)) to.spawnAtLocation(dream, gift);
        Fx.soundTo(to, ModSounds.GIFT, SoundSource.PLAYERS, 0.9f, 1.0f);
        to.sendSystemMessage(Component.literal(who.title + " gives you ").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC)
                .append(who.gift().getHoverName().copy().withStyle(ChatFormatting.WHITE)));
    }

    private static void startTurning(ServerLevel dream, Witness w, @Nullable OriginalSteve steve, List<ServerPlayer> inside, long now) {
        Who who = w.who();
        active = who;
        phase = TURNING;
        phaseSince = now;
        w.setWitnessState(Witness.TURNING);
        for (ServerPlayer p : inside) {
            if (p.distanceTo(w) > 48) continue;
            Score.play(p, Score.POSSESSION);
            Fx.dread(p, 0.6f);
        }
        Fx.sound(w, ModSounds.POSSESSION_TAKE, SoundSource.HOSTILE, 1.6f, 1.0f);
        scene = new Scene(who, who.turns(), now + 60, () -> {
            LoreLedger.get(dream.getServer()).set(who, LoreLedger.POSSESSED, Expedition.get(dream.getServer()).crossings);
            Witness again = entity(dream, who);
            if (again != null) startEncounter(dream, again, StoryDirector.findSteve(dream), dream.players(), dream.getGameTime());
        });
    }

    private static void startEncounter(ServerLevel dream, Witness w, @Nullable OriginalSteve steve, List<ServerPlayer> inside, long now) {
        Who who = w.who();
        active = who;
        phase = ENCOUNTER;
        phaseSince = now;
        nextHint = now + 20 * 12;
        hintIndex = 0;
        w.setWitnessState(Witness.POSSESSED);
        w.setEyes(20);
        if (steve != null) steve.orderNothing();
        if (steve != null) {
            ServerPlayer p = nearest(inside, steve.blockPosition(), 64);
            if (p != null) steve.orderFollow(p);
        }
        Possession.start(dream, w, steve, inside, now);
        // He watches from a long way off. He wants to see what you'll do.
        ServerPlayer p = nearest(inside, w.blockPosition(), 48);
        if (p != null && StoryDirector.activeHerobrine() == null) {
            Vec3 away = p.position().subtract(w.position()).multiply(1, 0, 1);
            if (away.lengthSqr() < 1) away = new Vec3(1, 0, 0);
            Vec3 at = w.position().subtract(away.normalize().scale(46));
            Herobrine h = StoryDirector.spawnHerobrineWatchingAt(dream, p, BlockPos.containing(at));
            if (h != null) Possession.setWatcher(h);
        }
        for (ServerPlayer q : inside) if (q.distanceTo(w) < 48) Score.play(q, Score.POSSESSION);
        LeftBehind.LOGGER.info("{} is possessed: the encounter begins", who.title);
    }

    /** Everybody left: he keeps them, and it picks up where it stopped next time somebody comes. */
    private static void pauseEncounter(ServerLevel dream, @Nullable OriginalSteve steve) {
        Witness w = active == null ? null : entity(dream, active);
        if (active != null && LoreLedger.get(dream.getServer()).stage(active) == LoreLedger.POSSESSED && w != null) {
            w.setWitnessState(Witness.POSSESSED);
            w.getNavigation().stop();
            w.teleportHome();
        }
        Possession.end(dream, steve, false);
        scene = null;
        active = null;
        phase = NONE;
    }

    // ---- how it ends ----------------------------------------------------------------------------------

    /** His hold is broken, one way or another. */
    public static void settle(ServerLevel dream, Who who, int outcome, @Nullable ServerPlayer by) {
        if (phase == SETTLING && active == who) return;
        MinecraftServer server = dream.getServer();
        Expedition ex = Expedition.get(server);
        LoreLedger ledger = LoreLedger.get(server);
        SteveMemory memory = SteveMemory.get(server);
        OriginalSteve steve = StoryDirector.findSteve(dream);
        Witness w = entity(dream, who);
        ledger.set(who, outcome, ex.crossings);
        Possession.end(dream, steve, true);
        active = who;
        phase = SETTLING;
        phaseSince = dream.getGameTime();
        List<ServerPlayer> near = dream.players().stream().filter(p -> w == null || p.distanceTo(w) < 48 || (steve != null && p.distanceTo(steve) < 48)).toList();
        Runnable done = () -> {
            Witness after = entity(dream, who);
            if (after != null) {
                after.dropLeash();
                after.setWitnessState(Witness.CALM);
                after.setEyes(0);
                after.teleportHome();
            }
            OriginalSteve s = StoryDirector.findSteve(dream);
            if (s != null) {
                s.setState(OriginalSteve.STATE_NORMAL);
                ServerPlayer p = nearest(dream.players(), s.blockPosition(), 64);
                if (p != null) s.orderFollow(p);
            }
            active = null;
            phase = NONE;
            scene = null;
        };
        switch (outcome) {
            case LoreLedger.FREED -> {
                if (w != null) {
                    w.setWitnessState(Witness.CALM);
                    w.setEyes(0);
                    Fx.memoryDust(w, 30);
                    Fx.sound(w, ModSounds.POSSESSION_FREED, SoundSource.NEUTRAL, 1.4f, 1.0f);
                }
                memory.addSanity(15f);
                for (ServerPlayer p : near) memory.relationship(p.getUUID()).addTrust(5f);
                for (ServerPlayer p : near) Score.play(p, who == Who.RANA ? Score.ROSE : Score.DREAM);
                scene = new Scene(who, who.freed(), dream.getGameTime() + 40, done);
            }
            case LoreLedger.RESTRAINED -> {
                if (w != null) {
                    w.setWitnessState(Witness.RESTRAINED);
                    w.setEyes(0);
                    Fx.vanishPuff(w);
                    Fx.sound(w, ModSounds.POSSESSION_FREED, SoundSource.NEUTRAL, 1.0f, 0.8f);
                }
                memory.addSanity(5f);
                for (ServerPlayer p : near) memory.relationship(p.getUUID()).addTrust(2f);
                scene = new Scene(who, who.held(), dream.getGameTime() + 40, done);
            }
            default -> {
                memory.addSanity(-25f);
                memory.addCounter("herobrine_strength", 1);
                for (ServerPlayer p : near) memory.relationship(p.getUUID()).addTrust(p == by ? -10f : -5f);
                for (ServerPlayer p : near) {
                    Fx.dread(p, 0.8f);
                    Fx.soundTo(p, ModSounds.CANVAS_TEAR, SoundSource.AMBIENT, 0.8f, 0.9f);
                }
                if (steve != null) {
                    steve.setState(OriginalSteve.STATE_NORMAL);
                    steve.orderNothing();
                    Fx.tears(steve);
                }
                CURRENT.remove(who);
                scene = new Scene(who, who.killed(), dream.getGameTime() + 30, done);
            }
        }
        memory.setDirty();
        String how = outcome == LoreLedger.FREED ? "freed" : outcome == LoreLedger.RESTRAINED ? "held" : "killed";
        Journal.unlock(server, how + "_" + who.id);
        updateCanvas(dream, ledger, dream.players());
        LeftBehind.LOGGER.info("{}: {}", who.title, how);
    }

    /** A witness died. Only while they falter does that count: then he loses them, and so do we. */
    public static void died(Witness w, @Nullable Entity killer) {
        if (!(w.level() instanceof ServerLevel dream) || !isCurrent(w)) return;
        if (w.witnessState() != Witness.FALTERING && w.witnessState() != Witness.POSSESSED) return;
        settle(dream, w.who(), LoreLedger.KILLED, killer instanceof ServerPlayer sp ? sp : null);
    }

    // ---- the canvas -------------------------------------------------------------------------------------

    /** Where the Torn Canvas hangs: the west wall of the House of Four, between the windows. */
    public static BlockPos canvasPos() {
        return new BlockPos(35, DreamBuild.FLOOR + 2, 48);
    }

    static void updateCanvas(ServerLevel dream, LoreLedger ledger, List<ServerPlayer> inside) {
        BlockPos pos = canvasPos();
        if (!dream.isLoaded(pos) || nearest(inside, pos, 80) == null) return;
        BlockState now = dream.getBlockState(pos);
        BlockState want = ModBlocks.TORN_CANVAS.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, Direction.EAST)
                .setValue(TornCanvasBlock.RESTORED, ledger.canvas());
        if (now.is(ModBlocks.TORN_CANVAS) && now.getValue(TornCanvasBlock.RESTORED) == ledger.canvas()) return;
        if (!now.isAir() && !now.is(ModBlocks.TORN_CANVAS)) return;
        dream.setBlockAndUpdate(pos, want);
    }

    // ---- saying things -----------------------------------------------------------------------------------

    /** One line of testimony, in the right mouth and the right voice. */
    static void say(@Nullable Witness w, @Nullable OriginalSteve steve, Testimony.Line line) {
        Testimony.Voice v = line.voice();
        if (v == null) return;
        if (v == Testimony.Voice.STEVE) {
            if (steve != null) SteveVoice.steve(steve, line.text());
            return;
        }
        if (w == null) return;
        boolean possessed = v.name().endsWith("_P");
        SteveVoice.sayAs(w, w.who().title, possessed ? POSSESSED_COLOR : w.who().color, line.text(), voiceKey(v));
    }

    public static String voiceKey(Testimony.Voice v) {
        return v.name().toLowerCase(Locale.ROOT);
    }

    static boolean herobrineIn(ServerLevel dream) {
        Herobrine h = StoryDirector.activeHerobrine();
        return h != null && h.isAlive() && h.level() == dream && !Possession.isWatcher(h);
    }

    static @Nullable ServerPlayer nearest(List<ServerPlayer> players, BlockPos at, double range) {
        ServerPlayer best = null;
        double bestD = range * range;
        for (ServerPlayer p : players) {
            if (p.isSpectator() || !p.isAlive()) continue;
            double d = p.distanceToSqr(Vec3.atCenterOf(at));
            if (d < bestD) {
                bestD = d;
                best = p;
            }
        }
        return best;
    }

    // ---- for the test command ---------------------------------------------------------------------------

    /** Puts the witness here now, whatever the crossing. */
    public static @Nullable Witness forceSpawn(ServerLevel dream, Who who) {
        Witness old = entity(dream, who);
        if (old != null) return old;
        return spawn(dream, LoreLedger.get(dream.getServer()), who);
    }

    public static void forceTestify(ServerLevel dream, Who who) {
        Witness w = forceSpawn(dream, who);
        OriginalSteve steve = StoryDirector.findSteve(dream);
        if (w == null || steve == null) return;
        abandonTelling(dream, steve);
        startTelling(dream, w, steve, dream.players(), dream.getGameTime());
    }

    /** Skips straight to the end of their testimony and into his hold. */
    public static void forcePossess(ServerLevel dream, Who who) {
        Witness w = forceSpawn(dream, who);
        if (w == null) return;
        scene = null;
        LoreLedger.get(dream.getServer()).set(who, LoreLedger.POSSESSED, Expedition.get(dream.getServer()).crossings);
        startEncounter(dream, w, StoryDirector.findSteve(dream), dream.players(), dream.getGameTime());
    }

    public static void forceFalter(ServerLevel dream, Who who) {
        Witness w = entity(dream, who);
        if (w != null && w.witnessState() == Witness.POSSESSED) w.falter();
    }

    public static void forceSettle(ServerLevel dream, Who who, int outcome, @Nullable ServerPlayer by) {
        Witness w = entity(dream, who);
        if (outcome == LoreLedger.KILLED && w != null) {
            w.setWitnessState(Witness.FALTERING);
            w.kill(dream);
            return;
        }
        settle(dream, who, outcome, by);
    }

    public static void forceReset(ServerLevel dream, @Nullable Who who) {
        LoreLedger ledger = LoreLedger.get(dream.getServer());
        if (who == null) ledger.reset();
        else ledger.set(who, LoreLedger.UNMET, 0);
        for (Who w : Who.values()) {
            if (who != null && w != who) continue;
            Witness e = entity(dream, w);
            if (e != null) e.discard();
            CURRENT.remove(w);
        }
        if (who == null || active == who) {
            Possession.end(dream, StoryDirector.findSteve(dream), true);
            scene = null;
            active = null;
            phase = NONE;
        }
        updateCanvas(dream, ledger, dream.players());
    }

    public static String describe(ServerLevel dream) {
        LoreLedger ledger = LoreLedger.get(dream.getServer());
        StringBuilder out = new StringBuilder();
        for (Who who : Who.values()) {
            String[] names = {"unmet", "told", "possessed", "freed", "held", "killed"};
            out.append(who.title).append(": ").append(names[Mth.clamp(ledger.stage(who), 0, 5)]);
            Witness w = entity(dream, who);
            if (w != null) out.append(" (here, ").append(Witness.stateName(w.witnessState())).append(")");
            out.append(". ");
        }
        out.append("Canvas ").append(ledger.canvas()).append(". Phase ").append(phase);
        if (active != null) out.append(" (").append(active.title).append(")");
        return out.toString();
    }

    // ---- a scene: lines in order, one speaker at a time ---------------------------------------------------

    private static final class Scene {
        private final Who who;
        private final List<Testimony.Line> lines;
        private final Runnable onDone;
        private int index;
        private long startAt;
        private long quietSince = -1;
        private long pausedSince = -1;

        Scene(Who who, List<Testimony.Line> lines, long startAt, Runnable onDone) {
            this.who = who;
            this.lines = lines;
            this.startAt = startAt;
            this.onDone = onDone;
        }

        void tick(ServerLevel dream, @Nullable OriginalSteve steve, List<ServerPlayer> inside, long now) {
            if (now < startAt) return;
            Witness w = entity(dream, who);
            boolean telling = phase == TELLING;
            // They wait for someone to be there to hear it, and while it's their story, for Steve.
            BlockPos anchor = w != null ? w.blockPosition() : steve != null ? steve.blockPosition() : null;
            boolean listener = anchor != null && nearest(inside, anchor, 32) != null;
            boolean steveThere = !telling || (steve != null && w != null && steve.distanceTo(w) < (who == Who.BEAST_BOY ? 40 : 24));
            if (!listener || !steveThere || (w == null && phase != SETTLING)) {
                if (pausedSince < 0) pausedSince = now;
                if (now - pausedSince > 1200) {
                    if (telling) abandonTelling(dream, steve);
                    else finish();
                }
                return;
            }
            pausedSince = -1;
            if (w != null && steve != null && phase != ENCOUNTER) {
                w.getLookControl().setLookAt(steve, 30, 30);
                if (steve.distanceTo(w) < 8) steve.getLookControl().setLookAt(w, 30, 30);
            }
            if ((w != null && SteveVoice.isSpeaking(w)) || (steve != null && SteveVoice.isSpeaking(steve))) {
                quietSince = -1;
                return;
            }
            if (quietSince < 0) quietSince = now;
            if (now - quietSince < 12) return;
            quietSince = -1;
            if (index >= lines.size()) {
                finish();
                return;
            }
            Testimony.Line line = lines.get(index++);
            if (line.isCue()) {
                cue(dream, line.text());
            } else {
                say(w, steve, line);
            }
        }

        private void cue(ServerLevel dream, String what) {
            switch (what) {
                case "gift" -> give(dream, who);
                case "watcher" -> Possession.watcherAtTheTrees(dream);
                default -> LeftBehind.LOGGER.warn("Unknown cue {}", what);
            }
        }

        private void finish() {
            if (scene == this) scene = null;
            onDone.run();
        }
    }
}
