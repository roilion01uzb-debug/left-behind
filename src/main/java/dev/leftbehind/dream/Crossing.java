package dev.leftbehind.dream;

import dev.leftbehind.LeftBehind;
import dev.leftbehind.entity.Herobrine;
import dev.leftbehind.entity.OriginalSteve;
import dev.leftbehind.fx.Fx;
import dev.leftbehind.memory.AngerStage;
import dev.leftbehind.memory.Relationship;
import dev.leftbehind.memory.SteveMemory;
import dev.leftbehind.registry.ModSounds;
import dev.leftbehind.story.Journal;
import dev.leftbehind.story.Progress;
import dev.leftbehind.story.Score;
import dev.leftbehind.story.SteveVoice;
import dev.leftbehind.story.StoryDirector;
import dev.leftbehind.story.StoryLog;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.entity.event.v1.EntitySleepEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.clock.ClockTimeMarkers;
import net.minecraft.world.clock.WorldClock;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AbstractBedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * The crossing: convincing Steve to sleep, falling asleep beside him, waking up in the World That Left Behind,
 * and finding the way back before the dream closes. One crossing at a time, with the one Steve.
 *
 * <p>How a crossing goes:
 * <ol>
 *   <li>You ask him to sleep. He only agrees from Act II, when he trusts you, once something from the old world
 *       has turned up, at night, and not too soon after the last time.</li>
 *   <li>You lie down in a bed with a roof over it. He takes the bed next to yours, says what he says, and asks if
 *       you'll still be here. You answer him.</li>
 *   <li>Everyone asleep near him wakes up in the House of Four. The afternoon there lasts a few minutes.</li>
 *   <li>Then the dream starts to end. The light goes, one breach in the walls wakes up, and that is the way home.
 *       Walk through it together. It doesn't let you through without him.</li>
 * </ol>
 * The Last Crossing rules: there is no respawn inside, and dying there wakes you up, out of this expedition, without
 * what you were carrying. If Steve dies, the crossing fails and it costs him; with the hardcore setting he is gone.
 */
public final class Crossing {
    /** The long afternoon, in ticks. The first time is a little shorter. */
    private static final int EXPLORE = 20 * 60 * 8;
    private static final int FIRST_EXPLORE = 20 * 60 * 7;
    /** From the moment a crossing point wakes up until night falls in there. */
    private static final int FADING = 20 * 60 * 3;
    /** The dream's clock: late afternoon when you arrive, night when it closes. */
    private static final long AFTERNOON = 8200;
    private static final long NIGHTFALL = 14500;
    /** How close Steve has to be for a breach to take you through. */
    private static final double TOGETHER = 10.0;

    private enum Step { NONE, WILLING, WALKING, TALKING, ASKED, LYING }

    private static Step step = Step.NONE;
    private static @Nullable UUID asker;
    private static long stepAt;
    private static long willingUntil;
    private static @Nullable BlockPos steveBed;
    private static @Nullable BlockPos askerBed;
    private static long lostSince;
    private static long steveMissingSince;
    private static long homeSaidAt;
    private static @Nullable String afterLine;
    private static long afterAt;
    private static final Set<UUID> SEND_HOME = new HashSet<>();
    private static final Set<UUID> JUST_DROPPED = new HashSet<>();
    private static final Map<UUID, DreamWorld.Region> REGION = new HashMap<>();
    private static final Map<UUID, Long> GAP_WARNED = new HashMap<>();
    /** Steve died in there this tick: 1 the crossing fails, 2 he is gone. Handled on the next tick, not in the middle of a hit. */
    private static int steveDied;

    private Crossing() {}

    public static void register() {
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            resetTransient();
            if (!Expedition.get(server).active) setClock(server, AFTERNOON, true, 1f);
        });
        EntitySleepEvents.ALLOW_RESETTING_TIME.register(player -> !holdsNight(player));
        ServerLivingEntityEvents.ALLOW_DEATH.register(Crossing::allowDeath);
        ServerLivingEntityEvents.AFTER_DEATH.register(Crossing::afterDeath);
        ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> afterRespawn(newPlayer, alive));
        ServerPlayerEvents.JOIN.register(player -> {
            if (DreamWorld.is(player.level()) && !Expedition.get(player.level().getServer()).isIn(player.getUUID())) SEND_HOME.add(player.getUUID());
            if (FalseHome.is(player.level()) && FalseHome.stray(player.level().getServer(), player.getUUID())) SEND_HOME.add(player.getUUID());
            Endings.onJoin(player);
        });
    }

    public static void resetTransient() {
        step = Step.NONE;
        asker = null;
        steveBed = null;
        askerBed = null;
        lostSince = 0;
        steveMissingSince = 0;
        homeSaidAt = 0;
        afterLine = null;
        steveDied = 0;
        SEND_HOME.clear();
        JUST_DROPPED.clear();
        REGION.clear();
        GAP_WARNED.clear();
        DimensionInfluence.reset();
        DreamLife.reset();
        QuietLake.reset();
        Witnesses.reset();
        Hallucinations.reset();
        Aftermath.resetTransient();
        FalseHome.reset();
        Finale.reset();
        Endings.resetTransient();
    }

    // ---- what the rest of the mod asks ----------------------------------------------------------

    /** Steve is in the dream: the overworld story waits, and nobody spawns a second Steve. */
    /** The crossing point that is awake right now, if the dream is ending. */
    public static @Nullable BlockPos awakeGate(MinecraftServer server) {
        Expedition ex = Expedition.get(server);
        DreamWorld.Crossing c = ex.active ? ex.awakeCrossing() : null;
        return c == null ? null : c.pos();
    }

    public static boolean steveAway(MinecraftServer server) {
        Expedition ex = Expedition.get(server);
        return ex.active && !ex.steveOut;
    }

    /** He's busy getting ready to sleep: no chores, no wandering off. */
    public static boolean preparing() {
        return step != Step.NONE && step != Step.WILLING;
    }

    /** Whether a sleeping player is part of a crossing that's about to happen, so the night must not skip. */
    private static boolean holdsNight(net.minecraft.world.entity.player.Player player) {
        return step != Step.NONE && step != Step.WILLING && player instanceof ServerPlayer;
    }

    /** Is he waiting to hear "yes" from this player? */
    public static boolean waitingForAnswer(ServerPlayer player) {
        return (step == Step.ASKED || step == Step.TALKING) && player.getUUID().equals(asker);
    }

    // ---- asking him ---------------------------------------------------------------------------

    /** A player asked Steve to sleep. He says yes, or why not. */
    public static void ask(ServerPlayer player, OriginalSteve steve) {
        MinecraftServer server = player.level().getServer();
        SteveMemory memory = SteveMemory.get(server);
        Expedition ex = Expedition.get(server);
        if (DreamWorld.is(steve.level())) {
            SteveVoice.steve(steve, "We're already asleep. This is the dream. ...I think it is.");
            return;
        }
        if (ex.active) {
            SteveVoice.steve(steve, "Not yet. Someone is still in there.");
            return;
        }
        String no = refusal(player, steve, memory);
        if (no != null) {
            Aftermath.pushedToSleep(player, steve);
            LeftBehind.LOGGER.info("Asked to sleep; Steve says no: {}", no);
            SteveVoice.steve(steve, no);
            memory.setFlag("asked_to_sleep");
            return;
        }
        step = Step.WILLING;
        asker = player.getUUID();
        willingUntil = server.overworld().getGameTime() + 20 * 60 * 5;
        steve.orderFollow(player);
        if (memory.setFlag("agreed_to_sleep")) {
            SteveVoice.steve(steve, "...okay. Okay. If you're there, I'll try.");
        } else {
            SteveVoice.steve(steve, steve.getRandom(), "Again? ...alright. Stay close.", "Okay. Same as last time. You first.");
        }
        player.sendSystemMessage(Component.literal("Lie down in a bed under a roof. Steve will take a bed near yours.")
                .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
    }

    private static @Nullable String refusal(ServerPlayer player, OriginalSteve steve, SteveMemory memory) {
        ServerLevel level = (ServerLevel) steve.level();
        long now = level.getGameTime();
        if (steve.inEpisode()) return "Not now. Not now.";
        String after = Aftermath.notReady(level.getServer());
        if (after != null) return after;
        if (memory.act() < 2) {
            return "No. I don't sleep. If I close my eyes I go somewhere, and I don't know the way back yet.";
        }
        if (memory.anger(player.getUUID()).atLeast(AngerStage.RESENTMENT)) return "Not near you. Not with my eyes closed.";
        if (memory.trust(player.getUUID()) < 50f) return "I don't know you well enough to close my eyes in the same room.";
        if (!memory.flag("relic_seen") && memory.count("mem_") < 3) {
            return "There's nothing calling me yet. I'd just lie there and listen.";
        }
        if (memory.sanity < 25f) return "Not tonight. My head's too loud. I'd bring him with me.";
        if (now - memory.counter("last_crossing_end") < 12000 && memory.counter("last_crossing_end") > 0) {
            return "Not again. Not tonight. Let me be awake for a while.";
        }
        if (level.isBrightOutside()) return DAYLIGHT;
        return null;
    }

    private static final String DAYLIGHT = "Now? It's the middle of the day. Ask me when it's dark.";

    /** For the journal: what he'd say if this player asked him to sleep tonight (null: he'd say yes). */
    public static @Nullable String notReady(ServerPlayer player) {
        OriginalSteve steve = StoryDirector.findSteve(player.level().getServer().overworld());
        if (steve == null) return "He isn't here.";
        if (Expedition.get(player.level().getServer()).active) return "Not yet. Someone is still in there.";
        String no = refusal(player, steve, SteveMemory.get(player.level().getServer()));
        return DAYLIGHT.equals(no) ? null : no;
    }

    /** His answer to "You'll still be here, right?". */
    public static void promise(ServerPlayer player, boolean yes) {
        ServerLevel level = player.level().getServer().overworld();
        OriginalSteve steve = StoryDirector.findSteve(level);
        if (steve == null || !waitingForAnswer(player)) return;
        if (yes) {
            Aftermath.promised(player);
            SteveVoice.steve(steve, steve.getRandom(), "Okay.", "Okay. Okay.");
            lieDown(steve, level);
            go(Step.LYING, level.getGameTime());
        } else {
            SteveVoice.steve(steve, "Then I'm not closing my eyes.");
            reset();
        }
    }

    // ---- every tick ---------------------------------------------------------------------------

    public static void tick(MinecraftServer server) {
        long now = server.overworld().getGameTime();
        Endings.tick(server);
        if (!SEND_HOME.isEmpty()) {
            for (UUID id : List.copyOf(SEND_HOME)) {
                ServerPlayer p = server.getPlayerList().getPlayer(id);
                SEND_HOME.remove(id);
                if (p != null && (DreamWorld.is(p.level()) || FalseHome.is(p.level()))) {
                    sendHome(server, p, null);
                    p.sendSystemMessage(Component.literal("You wake up. Whatever you were dreaming is over.").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
                }
            }
        }
        if (afterLine != null && now >= afterAt) {
            OriginalSteve steve = StoryDirector.findSteve(server.overworld());
            if (steve != null) {
                SteveVoice.steve(steve, afterLine);
                afterLine = null;
            } else if (now > afterAt + 400) {
                afterLine = null;
            }
        }
        if (step != Step.NONE) beforeTick(server, now);
        Expedition ex = Expedition.get(server);
        if (steveDied != 0) {
            boolean gone = steveDied == 2;
            steveDied = 0;
            if (ex.active && !ex.steveOut) {
                ServerLevel dream = ex.phase == Expedition.FALSE_HOME ? FalseHome.level(server) : DreamWorld.level(server);
                if (ex.phase == Expedition.FALSE_HOME) SteveMemory.get(server).setFlag("false_home_done");
                failed(server, ex, dream == null || gone ? null : StoryDirector.findSteve(dream), gone);
            }
        }
        if (ex.active && ex.phase == Expedition.FALSE_HOME) FalseHome.tick(server, ex, now);
        else if (ex.active) dreamTick(server, ex, now);
        Aftermath.tick(server);
    }

    // ---- before: falling asleep in the overworld ---------------------------------------------------

    private static void beforeTick(MinecraftServer server, long now) {
        ServerLevel level = server.overworld();
        ServerPlayer player = asker == null ? null : server.getPlayerList().getPlayer(asker);
        OriginalSteve steve = StoryDirector.findSteve(level);
        if (player == null || steve == null || player.level() != level || steve.inEpisode()) {
            if (steve != null && steve.isSleeping()) steve.stopSleeping();
            reset();
            return;
        }
        switch (step) {
            case WILLING -> {
                if (now > willingUntil || level.isBrightOutside()) {
                    SteveVoice.steve(steve, "...it's getting light. Another night, then.");
                    reset();
                    return;
                }
                if (!player.isSleeping()) return;
                BlockPos bed = player.getSleepingPos().orElse(null);
                if (bed == null) return;
                if (level.canSeeSky(bed.above())) {
                    if (steve.distanceToSqr(player) < 24 * 24 && SteveMemory.get(server).cooldown("sleep_roof", now, 400)) {
                        SteveVoice.steve(steve, "Not here. There's no roof. Anything could look in.");
                    }
                    return;
                }
                askerBed = bed;
                steveBed = freeBed(level, bed);
                if (steveBed == null) SteveVoice.steve(steve, "There's only one bed. ...I'll take the floor. I've slept on worse.");
                steve.work().goals().abort();
                steve.work().cancel();
                go(Step.WALKING, now);
            }
            case WALKING -> {
                if (!stillAsleep(player, steve)) return;
                BlockPos target = steveBed != null ? steveBed : askerBed;
                if (target == null) {
                    reset();
                    return;
                }
                if (steve.position().distanceToSqr(Vec3.atBottomCenterOf(target)) < 2.6 * 2.6 || now - stepAt > 300) {
                    steve.getNavigation().stop();
                    talkAtTheBed(steve, SteveMemory.get(server));
                    go(Step.TALKING, now);
                } else if ((now - stepAt) % 20 == 1) {
                    steve.getNavigation().moveTo(target.getX() + 0.5, target.getY(), target.getZ() + 0.5, 0.8);
                }
            }
            case TALKING -> {
                if (!stillAsleep(player, steve)) return;
                steve.getLookControl().setLookAt(player);
                if (!SteveVoice.isSpeaking(steve)) go(Step.ASKED, now);
            }
            case ASKED -> {
                if (!stillAsleep(player, steve)) return;
                steve.getLookControl().setLookAt(player);
                if (now - stepAt > 20 * 20) {
                    SteveVoice.steve(steve, "...I'll take that as a yes.");
                    lieDown(steve, level);
                    go(Step.LYING, now);
                }
            }
            case LYING -> {
                if (!stillAsleep(player, steve)) return;
                long t = now - stepAt;
                if (t == 40) {
                    // The rain goes away. A wooden door opens somewhere.
                    for (ServerPlayer p : sleepersNear(level, steve)) {
                        Fx.blackout(p, 140);
                        Fx.soundTo(p, Fx.behind(p, 4.0), ModSounds.DOOR_OPEN, SoundSource.AMBIENT, 0.8f, 0.9f);
                    }
                }
                if (t >= 110) {
                    List<ServerPlayer> sleepers = sleepersNear(level, steve);
                    if (!sleepers.contains(player)) sleepers.add(player);
                    reset();
                    begin(server, steve, sleepers);
                }
            }
            default -> { }
        }
    }

    private static boolean stillAsleep(ServerPlayer player, OriginalSteve steve) {
        if (player.isSleeping()) return true;
        if (steve.isSleeping()) steve.stopSleeping();
        SteveVoice.steve(steve, steve.getRandom(), "...okay. Another time.", "You got up. ...that's fine. I'm fine.");
        // Still willing tonight, if you lie down again.
        step = Step.WILLING;
        return false;
    }

    private static void talkAtTheBed(OriginalSteve steve, SteveMemory memory) {
        if (memory.setFlag("first_crossing_words")) {
            SteveVoice.steve(steve, "I used to like sleeping.");
            SteveVoice.steve(steve, "There were four of us. Somebody was always awake.");
            SteveVoice.steve(steve, "Now, every time I close my eyes, I go somewhere I shouldn't be able to remember.");
        } else {
            SteveVoice.steve(steve, steve.getRandom(), "Same as last time. Right there, where I can see you.", "It's always the same house. Did you know that?");
        }
        SteveVoice.steve(steve, "You'll still be here, right?");
    }

    private static void lieDown(OriginalSteve steve, ServerLevel level) {
        if (steveBed != null) {
            BlockState state = level.getBlockState(steveBed);
            if (state.is(BlockTags.BEDS) && !state.getValue(AbstractBedBlock.OCCUPIED)) {
                steve.startSleeping(steveBed);
                return;
            }
        }
        steve.getNavigation().stop();
    }

    private static @Nullable BlockPos freeBed(ServerLevel level, BlockPos mine) {
        BlockPos best = null;
        double bestDist = Double.MAX_VALUE;
        for (BlockPos pos : BlockPos.betweenClosed(mine.offset(-10, -3, -10), mine.offset(10, 3, 10))) {
            BlockState state = level.getBlockState(pos);
            if (!state.is(BlockTags.BEDS) || state.getValue(AbstractBedBlock.PART) != BedPart.HEAD || state.getValue(AbstractBedBlock.OCCUPIED)) continue;
            double d = pos.distSqr(mine);
            if (d < 2.5 || d >= bestDist) continue;
            best = pos.immutable();
            bestDist = d;
        }
        return best;
    }

    private static List<ServerPlayer> sleepersNear(ServerLevel level, Entity steve) {
        List<ServerPlayer> out = new ArrayList<>();
        for (ServerPlayer p : level.players()) {
            if (p.isSleeping() && !p.isSpectator() && p.distanceToSqr(steve) < 24 * 24) out.add(p);
        }
        return out;
    }

    private static void go(Step next, long now) {
        step = next;
        stepAt = now;
    }

    private static void reset() {
        step = Step.NONE;
        asker = null;
        steveBed = null;
        askerBed = null;
    }

    // ---- the crossing ------------------------------------------------------------------------------

    /** Everyone falls asleep together and wakes up in the House of Four. Also used by the test command. */
    public static boolean begin(MinecraftServer server, OriginalSteve steve, List<ServerPlayer> sleepers) {
        ServerLevel dream = DreamWorld.level(server);
        if (dream == null || sleepers.isEmpty()) {
            LeftBehind.LOGGER.error("The World That Left Behind isn't loaded; no crossing.");
            return false;
        }
        Expedition ex = Expedition.get(server);
        if (ex.active) return false;
        SteveMemory memory = SteveMemory.get(server);
        long now = server.overworld().getGameTime();
        Aftermath.crossingStarted(server);
        BlockPos shelter = askerBed != null ? askerBed : sleepers.getFirst().getSleepingPos().orElse(sleepers.getFirst().blockPosition());
        if (sleepers.getFirst().level() == server.overworld()) LastHouse.takeIfNeeded(server.overworld(), shelter);
        ex.members.clear();
        ex.active = true;
        ex.crossings++;
        ex.steveOut = false;
        ex.awake = null;
        BlockPos steveHome = steveBed != null ? steveBed : steve.getSleepingPos().orElse(steve.blockPosition());
        ex.steveHome = GlobalPos.of(steve.level().dimension(), steveHome);
        for (ServerPlayer p : sleepers) {
            BlockPos bed = p.getSleepingPos().orElse(p.blockPosition());
            ex.add(p.getUUID(), GlobalPos.of(p.level().dimension(), bed));
        }
        ex.setPhase(Expedition.ARRIVING, now);
        homeSaidAt = 0;
        lostSince = 0;
        steveMissingSince = 0;
        REGION.clear();
        GAP_WARNED.clear();
        setClock(server, AFTERNOON, true, 1f);
        // Make sure the house is there before anyone wakes up in it.
        for (int cx = 2; cx <= 2 + 1; cx++) for (int cz = 2; cz <= 3; cz++) dream.getChunk(cx, cz);
        int i = 1;
        for (ServerPlayer p : sleepers) {
            if (p.isSleeping()) p.stopSleepInBed(true, true);
            BlockPos at = DreamBuild.ARRIVALS[i++ % DreamBuild.ARRIVALS.length];
            p.teleport(new TeleportTransition(dream, Vec3.atBottomCenterOf(at), Vec3.ZERO, 180f, 0f, TeleportTransition.DO_NOTHING));
            Fx.blackout(p, 80);
            Progress.grant(p, "crossing");
        }
        if (steve.isSleeping()) steve.stopSleeping();
        steve.getNavigation().stop();
        steve.orderNothing();
        Entity moved = steve.teleport(new TeleportTransition(dream, Vec3.atBottomCenterOf(DreamBuild.ARRIVALS[0]), Vec3.ZERO, 180f, 0f, TeleportTransition.DO_NOTHING));
        if (moved == null) LeftBehind.LOGGER.warn("Steve didn't make it into the dream; he'll be found there.");
        memory.setCounter("crossing_at", now);
        memory.setDirty();
        StoryLog.beat(server, null, "crossing");
        LeftBehind.LOGGER.info("Crossing #{}: {} asleep with Steve, waking up in the House of Four", ex.crossings, sleepers.size());
        return true;
    }

    private static void dreamTick(MinecraftServer server, Expedition ex, long now) {
        ServerLevel dream = DreamWorld.level(server);
        if (dream == null) return;
        SteveMemory memory = SteveMemory.get(server);
        OriginalSteve steve = ex.steveOut ? null : StoryDirector.findSteve(dream);
        List<ServerPlayer> inside = inside(server, ex);

        // Nobody left in there.
        if (inside.isEmpty()) {
            if (lostSince == 0) lostSince = now;
            boolean anyOnline = false;
            for (Expedition.Member m : ex.members) if (m.state == Expedition.IN && server.getPlayerList().getPlayer(m.id) != null) anyOnline = true;
            if (now - lostSince > (anyOnline ? 100 : 600)) {
                if (!ex.steveOut) abandoned(server, ex, steve);
                else finish(server, ex);
            }
            return;
        }
        lostSince = 0;
        Aftermath.watch(dream, steve, inside);

        // He isn't anywhere we can see (an unloaded chunk, or a restart): he finds you, as he always does.
        if (!ex.steveOut && steve == null) {
            if (steveMissingSince == 0) steveMissingSince = now;
            if (now - steveMissingSince > 100) {
                ServerPlayer p = inside.getFirst();
                steve = StoryDirector.spawnSteveAt(dream, memory, p.blockPosition(), 3, 8);
                steveMissingSince = 0;
                if (steve != null) {
                    placeNear(dream, steve, p.blockPosition(), 3, 8);
                    if (ex.phase != Expedition.ARRIVING) steve.orderFollow(p);
                    LeftBehind.LOGGER.info("Steve found the others in the dream again.");
                }
            }
        } else {
            steveMissingSince = 0;
        }

        long t = now - ex.phaseStart;
        if (ex.phase == Expedition.FINALE) {
            Finale.tick(server, ex, dream, steve, inside, now);
            return;
        }
        switch (ex.phase) {
            case Expedition.ARRIVING -> arriving(server, ex, dream, steve, inside, memory, now, t);
            case Expedition.EXPLORING -> {
                // A witness telling their part, or a fight for one of them, holds the afternoon a while.
                long limit = ex.crossings <= 1 ? FIRST_EXPLORE : EXPLORE;
                if (t > limit && !Finale.holdsAfternoon(server) && (!Witnesses.holdsAfternoon(inside) || t > limit + 20 * 60 * 6)) {
                    fade(server, ex, dream, steve, inside, now);
                }
            }
            case Expedition.FADING -> {
                // He comes at dusk: see DimensionInfluence.
                if (t > FADING) close(server, ex, steve, now);
            }
            case Expedition.CLOSING -> {
                if (t % (20 * 50) == 20 * 15 && StoryDirector.activeHerobrine() == null) {
                    ServerPlayer p = inside.get(dream.getRandom().nextInt(inside.size()));
                    StoryDirector.spawnHunt(dream, p);
                    StoryLog.beat(server, p, "hunt");
                }
            }
            default -> { }
        }
        if (!ex.active) return;
        DimensionInfluence.tick(server, ex, dream, steve, inside, now);
        DreamLife.tick(server, ex, dream, steve, inside, now);
        QuietLake.tick(server, ex, dream, steve, inside, now);
        Witnesses.tick(server, ex, dream, steve, inside, now);

        // The way out.
        DreamWorld.Crossing awake = ex.awakeCrossing();
        if (awake != null) {
            BlockPos gate = awake.pos();
            if (now % 10 == 0) {
                dream.sendParticles(ParticleTypes.END_ROD, gate.getX() + 0.5, gate.getY() + 1.2, gate.getZ() + 0.5, 5, 0.5, 1.2, 0.5, 0.01);
                dream.sendParticles(ParticleTypes.REVERSE_PORTAL, gate.getX() + 0.5, gate.getY() + 1.0, gate.getZ() + 0.5, 8, 0.6, 1.0, 0.6, 0.02);
            }
            if (now % 80 == 0) Fx.sound(dream, Vec3.atCenterOf(gate), ModSounds.CROSSING_HUM, SoundSource.AMBIENT, 3.0f, 1.0f);
            for (ServerPlayer p : inside) {
                if (!awake.equals(DreamWorld.crossingAt(p.blockPosition()))) continue;
                if (ex.steveOut) {
                    wake(server, ex, p, "back");
                } else if (steve != null && steve.distanceTo(p) < TOGETHER) {
                    cameBack(server, ex, steve, inside, memory, now);
                    return;
                } else if (now - GAP_WARNED.getOrDefault(p.getUUID(), -400L) > 400) {
                    GAP_WARNED.put(p.getUUID(), now);
                    Fx.title(p, Component.empty(), Component.literal("It won't let you through without him.").withStyle(ChatFormatting.GRAY), 5, 50, 15);
                    if (steve != null && steve.distanceTo(p) < 40) SteveVoice.steve(steve, "Wait! Don't leave before I wake up!");
                }
            }
        }
        // Off the edge of an island, or anywhere into nothing: the dream doesn't let him go that way. It catches him.
        if (steve != null && steve.getY() < 12 && !steve.isInWater() && !steve.isInLava()) {
            ServerPlayer p = inside.getFirst();
            for (ServerPlayer other : inside) if (other.distanceToSqr(steve) < p.distanceToSqr(steve)) p = other;
            if (placeNear(dream, steve, p.blockPosition(), 2, 6)) {
                steve.resetFallDistance();
                steve.setDeltaMovement(Vec3.ZERO);
                if (memory.cooldown("dream_caught", now, 2400)) {
                    SteveVoice.steve(steve, steve.getRandom(), "I fell. And then I was here. ...it caught me. It doesn't usually.",
                            "I keep falling in here. It keeps putting me back.");
                }
            }
        }
        if (now % 20 == 0) {
            second(server, ex, dream, steve, inside, memory, now);
            Chapters.second(server, ex, dream, steve, inside, now);
            Finale.second(server, ex, dream, steve, inside, now);
        }
    }

    /** Somewhere to stand near a point in the dream, never on top of the walls. */
    private static boolean placeNear(ServerLevel dream, Entity entity, BlockPos center, int min, int max) {
        for (int i = 0; i < 6; i++) {
            BlockPos at = StoryDirector.surfaceNear(dream, center, min, max + i * 2);
            if (at == null || DreamWorld.wallDistance(at.getX(), at.getZ()) <= 1 || at.getY() > DreamWorld.WALL_TOP - 30) continue;
            entity.teleportTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
            if (entity instanceof OriginalSteve s) s.getNavigation().stop();
            return true;
        }
        return false;
    }

    private static List<ServerPlayer> inside(MinecraftServer server, Expedition ex) {
        List<ServerPlayer> out = new ArrayList<>();
        for (Expedition.Member m : ex.members) {
            if (m.state != Expedition.IN) continue;
            ServerPlayer p = server.getPlayerList().getPlayer(m.id);
            if (p != null && p.isAlive() && DreamWorld.is(p.level())) out.add(p);
        }
        return out;
    }

    /** Waking up in the house, the first time with the whole scene. */
    private static void arriving(MinecraftServer server, Expedition ex, ServerLevel dream, @Nullable OriginalSteve steve, List<ServerPlayer> inside,
                                 SteveMemory memory, long now, long t) {
        boolean first = !memory.flag("first_crossing_done");
        if (steve == null) {
            if (t > 600) explore(ex, steve, inside, now);
            return;
        }
        if (!first) {
            if (t == 20) Chapters.arrive(server, ex, steve, inside);
            if (t == 60 && Chapters.current(server) != Chapters.Chapter.LAST) {
                SteveVoice.steve(steve, steve.getRandom(), "Same house. It's always the same house.", "We're here. Stay where I can see you.");
            }
            if (t >= 120) explore(ex, steve, inside, now);
            return;
        }
        BlockPos outside = DreamBuild.DOORSTEP.north(3).above();
        if (t == 2) for (ServerPlayer p : inside) Fx.blackout(p, 70);
        if (t == 80) SteveVoice.steve(steve, "...No.");
        if (t >= 130 && homeSaidAt == 0) {
            BlockPos door = new BlockPos(40, DreamBuild.FLOOR + 1, 43);
            BlockState state = dream.getBlockState(door);
            if (steve.blockPosition().distSqr(door) < 4 * 4 && state.getBlock() instanceof DoorBlock doorBlock && !state.getValue(DoorBlock.OPEN)) {
                doorBlock.setOpen(steve, dream, state, door, true);
            }
            if ((t - 130) % 20 == 0) steve.getNavigation().moveTo(outside.getX() + 0.5, outside.getY(), outside.getZ() + 0.5, 0.7);
            if (steve.blockPosition().distSqr(outside) < 2 * 2 || t > 460) {
                steve.getNavigation().stop();
                steve.getLookControl().setLookAt(Vec3.atCenterOf(outside.north(10)));
                SteveVoice.steve(steve, "This is home.");
                homeSaidAt = now;
                ex.find("house");
            }
        }
        if (homeSaidAt > 0) {
            long h = now - homeSaidAt;
            if (h == 70) {
                for (ServerPlayer p : inside) {
                    Fx.title(p, Component.literal("DIMENSION DISCOVERED").withStyle(ChatFormatting.GRAY), Component.empty(), 15, 40, 10);
                }
            }
            if (h == 135) {
                for (ServerPlayer p : inside) {
                    Fx.title(p, Component.literal("THE WORLD THAT LEFT BEHIND"),
                            Component.literal("Some places never stopped waiting.").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC), 25, 110, 40);
                    Score.play(p, Score.HOME);
                }
                Journal.unlock(server, "note_crossing");
                Journal.unlock(server, "mem_four");
            }
            if (h >= 260) {
                memory.setFlag("first_crossing_done");
                explore(ex, steve, inside, now);
            }
        }
    }

    private static void explore(Expedition ex, @Nullable OriginalSteve steve, List<ServerPlayer> inside, long now) {
        ex.setPhase(Expedition.EXPLORING, now);
        homeSaidAt = 0;
        if (steve != null && !inside.isEmpty()) steve.orderFollow(inside.getFirst());
        if (ex.crossings > 1) for (ServerPlayer p : inside) Score.play(p, Score.DREAM);
    }

    /** The dream starts to end: the light goes, and one of the breaches wakes up. */
    public static void fade(MinecraftServer server, Expedition ex, ServerLevel dream, @Nullable OriginalSteve steve, List<ServerPlayer> inside, long now) {
        double cx = 0;
        double cz = 0;
        for (ServerPlayer p : inside) {
            cx += p.getX();
            cz += p.getZ();
        }
        cx /= Math.max(1, inside.size());
        cz /= Math.max(1, inside.size());
        DreamWorld.Crossing best = null;
        double bestScore = Double.MAX_VALUE;
        for (DreamWorld.Crossing c : DreamWorld.Crossing.all()) {
            // The first time, it's one that opens onto Paradise. Later, anywhere.
            if (ex.crossings <= 1 && c.arm() != DreamWorld.Arm.EAST && c.arm() != DreamWorld.Arm.SOUTH) continue;
            BlockPos p = c.pos();
            double d = Math.hypot(p.getX() - cx, p.getZ() - cz);
            double score = Math.abs(d - 75) + (d < 35 ? 200 : 0) + dream.getRandom().nextDouble() * 25;
            if (score < bestScore) {
                bestScore = score;
                best = c;
            }
        }
        if (best == null) best = new DreamWorld.Crossing(DreamWorld.Arm.SOUTH, 0);
        ex.awake = best.id();
        ex.setPhase(Expedition.FADING, now);
        Possession.dusk(dream);
        BlockPos gate = best.pos();
        for (BlockPos light : new BlockPos[]{gate, gate.above()}) {
            if (dream.getBlockState(light).isAir()) dream.setBlockAndUpdate(light, Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, 13));
        }
        // From late afternoon to dark, over the next three minutes.
        float rate = (float) Math.max(0.5, (NIGHTFALL - AFTERNOON) / (double) FADING);
        setClock(server, AFTERNOON, false, rate);
        for (ServerPlayer p : inside) {
            Fx.title(p, Component.empty(), Component.literal("Somewhere, a door has opened.").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC), 20, 70, 30);
            Fx.soundTo(p, Vec3.atCenterOf(gate), ModSounds.CROSSING_HUM, SoundSource.AMBIENT, 4.0f, 0.9f);
        }
        if (steve != null) {
            SteveVoice.steve(steve, "Do you hear that? It's ending. We have to find the way out before it closes.");
        }
        LeftBehind.LOGGER.info("The dream is ending: crossing point {} at {} is awake", best.id(), gate);
    }

    private static void close(MinecraftServer server, Expedition ex, @Nullable OriginalSteve steve, long now) {
        ex.setPhase(Expedition.CLOSING, now);
        setClock(server, NIGHTFALL, false, 1f);
        if (steve != null) SteveVoice.steve(steve, "It's closing. Please. Hurry.");
        ServerLevel dream = DreamWorld.level(server);
        if (dream != null) for (ServerPlayer p : dream.players()) if (ex.isIn(p.getUUID())) Score.play(p, Score.STAY);
    }

    /** Once a second in the dream: where everyone is, what they've found, Steve keeping up. */
    private static void second(MinecraftServer server, Expedition ex, ServerLevel dream, @Nullable OriginalSteve steve, List<ServerPlayer> inside,
                               SteveMemory memory, long now) {
        if (steve != null) {
            // An episode in there ends the way it does out here, only sooner.
            if (steve.inEpisode() && now - memory.counter("episode_start") > 900) steve.beginReturn(dream, memory);
            double nearest = Double.MAX_VALUE;
            ServerPlayer closest = null;
            for (ServerPlayer p : inside) {
                double dx = p.getX() - steve.getX();
                double dz = p.getZ() - steve.getZ();
                double d = dx * dx + dz * dz;
                if (d < nearest) {
                    nearest = d;
                    closest = p;
                }
            }
            if (closest != null && nearest > 48 * 48 && !steve.inEpisode() && ex.phase != Expedition.ARRIVING) {
                placeNear(dream, steve, closest.blockPosition(), 4, 10);
            }
        }
        for (ServerPlayer p : inside) {
            int x = p.getBlockX();
            int z = p.getBlockZ();
            DreamWorld.Region region = DreamWorld.region(x, z);
            if (REGION.get(p.getUUID()) != region && !DreamWorld.wallColumn(x, z)) {
                boolean firstVisit = REGION.containsKey(p.getUUID()) || region != DreamWorld.Region.PARADISE;
                REGION.put(p.getUUID(), region);
                if (firstVisit && ex.phase != Expedition.ARRIVING) {
                    Fx.title(p, Component.empty(), Component.literal(region.title + "  ·  " + region.subtitle).withStyle(ChatFormatting.GRAY), 10, 50, 20);
                }
                if (ex.find("region_" + region.name().toLowerCase()) && steve != null && steve.distanceTo(p) < 24) {
                    switch (region) {
                        case WOODS -> SteveVoice.steve(steve, "Beast Boy knew every path in there. I only remember the ones that end.");
                        case REMAINS -> SteveVoice.steve(steve, "This used to be one piece. Black Steve kept building bridges until there was nothing left to build them from.");
                        case HELL -> SteveVoice.steve(steve, "Not that way. Nothing grows there. Nothing should.");
                        default -> { }
                    }
                }
            }
            if (DreamWorld.wallDistance(x, z) <= 2 && ex.find("walls")) {
                if (steve != null && steve.distanceTo(p) < 24) SteveVoice.steve(steve, "The walls were here before any of us. We used to walk along them to find the middle.");
                Journal.unlock(server, "mem_walls");
            }
            if (Math.abs(x) < 8 && Math.abs(z) < 8 && ex.find("middle")) {
                if (steve != null && steve.distanceTo(p) < 24) SteveVoice.steve(steve, "The middle. Don't stand here long. Everything starts here. I think everything ends here too.");
            }
            if (Math.abs(x - DreamWorld.PYRAMID_X) < 16 && Math.abs(z - DreamWorld.PYRAMID_Z) < 16 && ex.find("pyramid")) {
                if (steve != null && steve.distanceTo(p) < 24) SteveVoice.steve(steve, "The first thing anyone ever built here. Nobody knows who. We used to argue about it for days.");
                Journal.unlock(server, "mem_foundation");
            }
            DreamPlaces.Place place = DreamPlaces.at(x, z, 4);
            if (place != null && place.steveLine() != null && ex.find(place.id())) {
                if (DreamPlaces.at(x, z, -2) == place || place.radius() < 6) {
                    Fx.title(p, Component.empty(), Component.literal(place.title()).withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC), 10, 50, 20);
                }
                if (steve != null && steve.distanceTo(p) < 24) SteveVoice.steve(steve, place.steveLine());
                if (place.journal() != null) Journal.unlock(server, place.journal());
                if (place == DreamPlaces.GARDEN) for (ServerPlayer q : inside) if (q.distanceTo(p) < 32) Score.play(q, Score.GARDEN);
                LeftBehind.LOGGER.info("Found {} in the dream", place.title());
            }
            if (DreamGenerator.trailDistance(x, z) < 3 && ex.find("roses") && steve != null && steve.distanceTo(p) < 16) {
                SteveVoice.steve(steve, "She left these so nobody would get lost. ...we got lost anyway.");
            }
        }
    }

    // ---- coming back -------------------------------------------------------------------------------

    /** Through the breach together: everyone near him wakes up with him. */
    static void cameBack(MinecraftServer server, Expedition ex, OriginalSteve steve, List<ServerPlayer> inside, SteveMemory memory, long now) {
        List<ServerPlayer> together = new ArrayList<>();
        for (ServerPlayer p : inside) if (p.distanceTo(steve) < 24) together.add(p);
        boolean fromFalseHome = FalseHome.is(steve.level());
        // The seventh crossing: you wake up at home. You don't.
        if (!fromFalseHome && FalseHome.comesNext(server) && FalseHome.begin(server, ex, steve, together)) return;
        Set<UUID> stillIn = new HashSet<>();
        for (Expedition.Member m : ex.members) if (m.state == Expedition.IN) stillIn.add(m.id);
        for (ServerPlayer p : together) {
            Relationship r = memory.relationship(p.getUUID());
            r.addTrust(4f);
            wake(server, ex, p, "back");
        }
        wakeSteve(server, ex, steve);
        memory.addSanity(8f);
        memory.setFlag("crossed");
        memory.setDirty();
        morning(server);
        StoryLog.beat(server, null, "crossing_back");
        sayAfter(now, memory.flag("came_back_once") ? "We're back. ...we're back." : "...you're here. You stayed. You actually stayed.");
        memory.setFlag("came_back_once");
        LeftBehind.LOGGER.info("Crossing #{}: came back through {} with {} player(s)", ex.crossings, ex.awake, together.size());
        Aftermath.begin(server, ex, fromFalseHome ? "false" : "back", stillIn);
        if (fromFalseHome) {
            sayAfter(now, "Is this real? ...tell me this one's real.");
            finish(server, ex);
        } else if (inside(server, ex).isEmpty()) {
            finish(server, ex);
        }
    }

    /** Everyone has gone, and he is still in there. */
    private static void abandoned(MinecraftServer server, Expedition ex, @Nullable OriginalSteve steve) {
        SteveMemory memory = SteveMemory.get(server);
        if (steve != null) wakeSteve(server, ex, steve);
        ex.steveOut = true;
        memory.addSanity(-10f);
        for (Expedition.Member m : ex.members) memory.relationship(m.id).addTrust(-4f);
        memory.setFlag("left_in_dream");
        morning(server);
        sayAfter(server.overworld().getGameTime(), "You left before I woke up. I was alone in there. I'm always alone in there.");
        StoryLog.beat(server, null, "crossing_alone");
        LeftBehind.LOGGER.info("Crossing #{}: nobody left in the dream; Steve woke up alone", ex.crossings);
        Aftermath.begin(server, ex, "alone", Set.of());
        finish(server, ex);
    }

    /** Steve died in there. The crossing fails, and it costs him. */
    private static void failed(MinecraftServer server, Expedition ex, @Nullable OriginalSteve steve, boolean gone) {
        SteveMemory memory = SteveMemory.get(server);
        Set<UUID> stillIn = new HashSet<>();
        for (Expedition.Member m : ex.members) if (m.state == Expedition.IN) stillIn.add(m.id);
        List<ServerPlayer> all = new ArrayList<>(inside(server, ex));
        all.addAll(FalseHome.inside(server, ex));
        for (ServerPlayer p : all) {
            Fx.title(p, Component.literal(gone ? "STEVE DID NOT WAKE UP" : "THE CROSSING FAILED").withStyle(ChatFormatting.DARK_RED),
                    Component.literal(gone ? "Some places keep what they take." : "Steve woke up without part of himself.").withStyle(ChatFormatting.GRAY), 10, 80, 30);
            Fx.staticFlash(p, 20);
            wake(server, ex, p, "failed");
        }
        ex.failed++;
        memory.addCounter("crossings_failed", 1);
        memory.addCounter("herobrine_strength", 1);
        memory.setFlag("crossing_failed");
        for (Expedition.Member m : ex.members) memory.relationship(m.id).addTrust(-8f);
        if (gone) {
            ex.steveOut = true;
            memory.setFlag("steve_gone");
            Journal.unlock(server, "note_gone");
            StoryLog.beat(server, null, "steve_gone");
            LeftBehind.LOGGER.info("Crossing #{}: Steve died in the dream (hardcore). He is gone.", ex.crossings);
        } else {
            if (steve != null) {
                steve.setHealth(steve.getMaxHealth() * 0.4f);
                steve.clearFire();
                steve.removeAllEffects();
                wakeSteve(server, ex, steve);
            } else {
                // Lost somewhere in there: he finds his way back out on his own, the way he always does.
                ex.steveOut = true;
            }
            memory.addSanity(-30f);
            sayAfter(server.overworld().getGameTime(), "I was there. And then I wasn't. ...what did I lose this time?");
            Journal.unlock(server, "note_failed");
            StoryLog.beat(server, null, "crossing_failed");
            LeftBehind.LOGGER.info("Crossing #{}: Steve died in the dream; the crossing failed", ex.crossings);
            Aftermath.begin(server, ex, "failed", stillIn);
        }
        memory.setDirty();
        morning(server);
        finish(server, ex);
    }

    static void finish(MinecraftServer server, Expedition ex) {
        ServerLevel dream = DreamWorld.level(server);
        DreamWorld.Crossing awake = ex.awakeCrossing();
        if (dream != null && awake != null) {
            for (BlockPos light : new BlockPos[]{awake.pos(), awake.pos().above()}) {
                if (dream.getBlockState(light).is(Blocks.LIGHT)) dream.setBlockAndUpdate(light, Blocks.AIR.defaultBlockState());
            }
        }
        // Anyone still in there without being part of it now wakes up too.
        for (Expedition.Member m : ex.members) {
            if (m.state != Expedition.IN) continue;
            ServerPlayer p = server.getPlayerList().getPlayer(m.id);
            if (p != null && DreamWorld.is(p.level())) wake(server, ex, p, "back");
            else m.state = Expedition.WOKE;
        }
        ex.close();
        SteveMemory memory = SteveMemory.get(server);
        memory.setCounter("last_crossing_end", server.overworld().getGameTime());
        setClock(server, AFTERNOON, true, 1f);
        Herobrine h = StoryDirector.activeHerobrine();
        if (h != null && DreamWorld.is(h.level())) {
            h.discard();
            StoryDirector.clearActiveHerobrine();
        }
        DimensionInfluence.reset();
        DreamLife.reset();
        QuietLake.reset();
        if (dream != null) Possession.dusk(dream);
        Witnesses.reset();
        Hallucinations.reset();
        if (dream != null) Finale.clearFragments(dream);
        Finale.reset();
        ServerLevel fh = FalseHome.level(server);
        if (fh != null) {
            for (Expedition.Member m : ex.members) {
                ServerPlayer p = server.getPlayerList().getPlayer(m.id);
                if (p != null && FalseHome.is(p.level())) wake(server, ex, p, "back");
            }
        }
    }

    /** Sends one player back to the bed they fell asleep in. */
    static void wake(MinecraftServer server, Expedition ex, ServerPlayer player, String how) {
        Expedition.Member m = ex.member(player.getUUID());
        if (m != null) m.state = Expedition.WOKE;
        ex.setDirty();
        Fx.blackout(player, 50);
        sendHome(server, player, m == null ? null : m.home);
        Fx.soundTo(player, ModSounds.WAKE, SoundSource.PLAYERS, 0.8f, 1.0f);
    }

    static void wakeSteve(MinecraftServer server, Expedition ex, OriginalSteve steve) {
        ex.steveOut = true;
        ex.setDirty();
        ServerLevel overworld = server.overworld();
        BlockPos home = ex.steveHome != null ? ex.steveHome.pos() : overworld.getRespawnData().pos();
        Vec3 at = standUp(overworld, home);
        steve.getNavigation().stop();
        steve.orderNothing();
        steve.teleport(new TeleportTransition(overworld, at, Vec3.ZERO, steve.getYRot(), 0f, TeleportTransition.DO_NOTHING));
    }

    private static void sendHome(MinecraftServer server, ServerPlayer player, @Nullable GlobalPos home) {
        ServerLevel overworld = server.overworld();
        ServerLevel target = overworld;
        BlockPos pos = null;
        if (home != null) {
            ServerLevel level = server.getLevel(home.dimension());
            if (level != null && !DreamWorld.is(level) && !FalseHome.is(level)) {
                target = level;
                pos = home.pos();
            }
        }
        if (pos == null) {
            ServerPlayer.RespawnConfig config = player.getRespawnConfig();
            if (config != null && !config.respawnData().globalPos().dimension().equals(DreamWorld.LEVEL)
                    && !config.respawnData().globalPos().dimension().equals(FalseHome.LEVEL)) {
                ServerLevel level = server.getLevel(config.respawnData().globalPos().dimension());
                if (level != null) {
                    target = level;
                    pos = config.respawnData().pos();
                }
            }
        }
        if (pos == null) pos = overworld.getRespawnData().pos();
        Vec3 at = standUp(target, pos);
        player.teleport(new TeleportTransition(target, at, Vec3.ZERO, player.getYRot(), 0f, TeleportTransition.DO_NOTHING));
    }

    static Vec3 standUp(ServerLevel level, BlockPos bed) {
        level.getChunk(bed);
        BlockState state = level.getBlockState(bed);
        if (state.is(BlockTags.BEDS)) {
            Direction facing = state.getValue(AbstractBedBlock.FACING);
            Optional<Vec3> stand = AbstractBedBlock.findStandUpPosition(net.minecraft.world.entity.EntityTypes.PLAYER, level, bed, facing, 0f);
            if (stand.isPresent()) return stand.get();
        }
        int y = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, bed.getX(), bed.getZ());
        return new Vec3(bed.getX() + 0.5, Math.max(y, bed.getY()), bed.getZ() + 0.5);
    }

    static void morning(MinecraftServer server) {
        ServerLevel overworld = server.overworld();
        if (!overworld.isDarkOutside()) return;
        Optional<Holder<WorldClock>> clock = overworld.dimensionType().defaultClock();
        clock.ifPresent(c -> server.clockManager().moveToTimeMarker(c, ClockTimeMarkers.WAKE_UP_FROM_SLEEP));
    }

    static void sayAfter(long now, String line) {
        afterLine = line;
        afterAt = now + 70;
    }

    // ---- deaths and comings and goings ------------------------------------------------------------

    private static boolean allowDeath(LivingEntity entity, DamageSource source, float amount) {
        if (!(entity instanceof OriginalSteve steve) || !(DreamWorld.is(steve.level()) || FalseHome.is(steve.level()))) return true;
        MinecraftServer server = steve.level().getServer();
        if (!isHim(server, steve)) return true;
        LeftBehind.LOGGER.info("Steve was killed in the dream by {} at {}", source.getMsgId(), steve.blockPosition());
        Expedition ex = Expedition.get(server);
        if (!ex.active || ex.steveOut) return true;
        if (SteveMemory.get(server).flag("set_hardcore")) return true; // he dies; afterDeath does the rest
        // He doesn't die. He wakes up, without part of himself (next tick, once this hit is over).
        steve.setHealth(1f);
        if (steveDied == 0) steveDied = 1;
        return false;
    }

    private static void afterDeath(LivingEntity entity, DamageSource source) {
        if (!DreamWorld.is(entity.level()) && !FalseHome.is(entity.level())) return;
        MinecraftServer server = entity.level().getServer();
        Expedition ex = Expedition.get(server);
        if (!ex.active) return;
        if (entity instanceof OriginalSteve steve && !ex.steveOut && isHim(server, steve)) {
            steveDied = 2;
            return;
        }
        if (entity instanceof ServerPlayer player) {
            Expedition.Member m = ex.member(player.getUUID());
            if (m != null && m.state == Expedition.IN) {
                m.state = Expedition.DROPPED;
                ex.setDirty();
                JUST_DROPPED.add(player.getUUID());
                SteveMemory.get(server).addSanity(-5f);
                OriginalSteve steve = StoryDirector.findSteve((ServerLevel) entity.level());
                if (steve != null && steve.distanceTo(player) < 40) SteveVoice.steve(steve, "No. No, no. Wake up. Please wake up.");
            }
        }
    }

    /** The one Steve, not an old copy left behind in a chunk that went to sleep. */
    private static boolean isHim(MinecraftServer server, OriginalSteve steve) {
        UUID id = SteveMemory.get(server).steveId;
        return id == null || id.equals(steve.getUUID());
    }

    private static void afterRespawn(ServerPlayer player, boolean alive) {
        if (alive || !JUST_DROPPED.remove(player.getUUID())) return;
        Fx.title(player, Component.empty(), Component.literal("You woke up. The others are still in there.").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC), 10, 70, 30);
    }

    // ---- the things you carry ---------------------------------------------------------------------

    /** Where the Faded Compass points: the crossing point that's awake, or the next place you haven't found. */
    public static GlobalPos compassTarget(MinecraftServer server) {
        Expedition ex = Expedition.get(server);
        BlockPos awake = ex.active ? ex.awakePos() : null;
        if (awake != null) return GlobalPos.of(DreamWorld.LEVEL, awake);
        BlockPos goal = Chapters.target(server);
        if (goal != null) return GlobalPos.of(DreamWorld.LEVEL, goal);
        if (!ex.found.contains("pyramid")) return GlobalPos.of(DreamWorld.LEVEL, DreamBuild.PYRAMID_DOOR);
        if (!ex.found.contains("middle")) return GlobalPos.of(DreamWorld.LEVEL, new BlockPos(2, DreamWorld.SEA + 3, 2));
        return GlobalPos.of(DreamWorld.LEVEL, DreamBuild.DOORSTEP);
    }

    /** The Return Bell. It rings towards the way out and calls him to you. It can't carry anyone. */
    public static void ringBell(ServerPlayer player) {
        ServerLevel level = player.level();
        MinecraftServer server = level.getServer();
        Fx.sound(player, ModSounds.RETURN_BELL, SoundSource.PLAYERS, 2.5f, 1.0f);
        if (!DreamWorld.is(level)) {
            player.sendSystemMessage(Component.literal("It sounds muffled, as if it's ringing in another room.").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC), true);
            return;
        }
        Expedition ex = Expedition.get(server);
        BlockPos gate = ex.active ? ex.awakePos() : null;
        if (gate == null) {
            player.sendSystemMessage(Component.literal("The bell rings, and nothing answers. Not yet.").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC), true);
        } else {
            Vec3 dir = Vec3.atCenterOf(gate).subtract(player.position());
            double dist = dir.horizontalDistance();
            Vec3 flat = new Vec3(dir.x, 0, dir.z).normalize();
            Fx.soundTo(player, player.position().add(flat.scale(Math.min(18, dist))).add(0, 1.5, 0), ModSounds.BELL_ANSWER, SoundSource.AMBIENT, 1.6f, 1.0f);
            for (int i = 2; i <= 12; i += 2) {
                Vec3 at = player.getEyePosition().add(flat.scale(i)).add(0, -0.2, 0);
                level.sendParticles(player, ParticleTypes.END_ROD, true, false, at.x, at.y, at.z, 1, 0.05, 0.05, 0.05, 0.0);
            }
            player.sendSystemMessage(Component.literal("Something answers from the " + direction(dir.x, dir.z) + ", about " + (int) dist + " blocks away.")
                    .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC), true);
        }
        OriginalSteve steve = StoryDirector.findSteve(level);
        if (steve != null && steve.distanceTo(player) < 128 && !steve.inEpisode()) {
            steve.orderFollow(player);
            if (steve.distanceTo(player) > 24) StoryDirector.moveNear(level, steve, player.blockPosition(), 3, 8);
            SteveVoice.steve(steve, steve.getRandom(), "I hear it. I'm coming.", "Coming! Don't move!", "I'm here. I'm here.");
        }
        for (ServerPlayer other : inside(server, ex)) {
            if (other != player && other.distanceTo(player) > 16) {
                other.sendSystemMessage(Component.literal(player.getName().getString() + " is ringing the bell, to the "
                        + direction(player.getX() - other.getX(), player.getZ() - other.getZ()) + ".").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC), true);
            }
        }
    }

    private static String direction(double dx, double dz) {
        double angle = Math.toDegrees(Math.atan2(dz, dx));
        String[] names = {"east", "south-east", "south", "south-west", "west", "north-west", "north", "north-east"};
        int index = (int) Math.round(((angle % 360) + 360) % 360 / 45.0) % 8;
        return names[index];
    }

    // ---- the dream's clock ------------------------------------------------------------------------

    private static void setClock(MinecraftServer server, long time, boolean paused, float rate) {
        var lookup = server.registryAccess().lookupOrThrow(Registries.WORLD_CLOCK);
        Optional<? extends Holder<WorldClock>> clock = lookup.get(DreamWorld.CLOCK);
        if (clock.isEmpty()) return;
        var manager = server.clockManager();
        manager.setTotalTicks(clock.get(), time);
        manager.setRate(clock.get(), rate);
        manager.setPaused(clock.get(), paused);
    }

    // ---- for the test command ---------------------------------------------------------------------

    /** Jumps straight to the end of the afternoon. */
    public static boolean forceFade(MinecraftServer server) {
        Expedition ex = Expedition.get(server);
        ServerLevel dream = DreamWorld.level(server);
        if (!ex.active || dream == null || ex.phase >= Expedition.FADING) return false;
        OriginalSteve steve = ex.steveOut ? null : StoryDirector.findSteve(dream);
        if (ex.phase == Expedition.ARRIVING) SteveMemory.get(server).setFlag("first_crossing_done");
        fade(server, ex, dream, steve, inside(server, ex), server.overworld().getGameTime());
        return true;
    }

    /** Wakes everyone up now, as if they had come back together. */
    /** For the test command: everyone comes back out through the walls with Steve, the way they would through a breach. */
    public static boolean forceComeBack(MinecraftServer server) {
        Expedition ex = Expedition.get(server);
        ServerLevel dream = DreamWorld.level(server);
        if (!ex.active || dream == null || ex.phase == Expedition.FALSE_HOME) return false;
        OriginalSteve steve = StoryDirector.findSteve(dream);
        if (steve == null) return false;
        List<ServerPlayer> inside = new ArrayList<>();
        for (ServerPlayer p : dream.players()) if (ex.isIn(p.getUUID())) inside.add(p);
        cameBack(server, ex, steve, inside, SteveMemory.get(server), server.overworld().getGameTime());
        return true;
    }

    public static boolean forceEnd(MinecraftServer server) {
        Expedition ex = Expedition.get(server);
        ServerLevel dream = DreamWorld.level(server);
        if (!ex.active || dream == null) return false;
        ServerLevel fh = FalseHome.level(server);
        OriginalSteve steve = ex.steveOut ? null : StoryDirector.findSteve(dream);
        if (steve == null && !ex.steveOut && fh != null) steve = StoryDirector.findSteve(fh);
        for (ServerPlayer p : inside(server, ex)) wake(server, ex, p, "back");
        if (steve != null) wakeSteve(server, ex, steve);
        finish(server, ex);
        return true;
    }

    public static String status(MinecraftServer server) {
        Expedition ex = Expedition.get(server);
        String[] phases = {"none", "arriving", "exploring", "fading", "closing", "finale", "false home"};
        return "crossings " + ex.crossings + ", failed " + ex.failed + ", active " + ex.active + ", phase " + phases[Math.max(0, Math.min(6, ex.phase))]
                + ", chapter " + Chapters.current(server).title
                + ", awake " + ex.awake + ", steve out " + ex.steveOut + ", found " + ex.found + ", step " + step;
    }

    /** True in the dream, and in the place he makes to look like home. */
    public static boolean dreaming(Level level) {
        return DreamWorld.is(level) || FalseHome.is(level);
    }
}
