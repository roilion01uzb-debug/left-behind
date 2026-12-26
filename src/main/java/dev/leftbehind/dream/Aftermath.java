package dev.leftbehind.dream;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.leftbehind.LeftBehind;
import dev.leftbehind.entity.Herobrine;
import dev.leftbehind.entity.OriginalSteve;
import dev.leftbehind.entity.Remnant;
import dev.leftbehind.fx.Fx;
import dev.leftbehind.fx.FxPayload;
import dev.leftbehind.memory.AngerStage;
import dev.leftbehind.memory.Relationship;
import dev.leftbehind.memory.SteveMemory;
import dev.leftbehind.registry.ModItems;
import dev.leftbehind.story.Journal;
import dev.leftbehind.story.Scenes;
import dev.leftbehind.story.Score;
import dev.leftbehind.story.SteveVoice;
import dev.leftbehind.story.StoryDirector;
import dev.leftbehind.story.StoryLog;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * After every crossing, Steve needs time. Not another meter: a stretch of days where he keeps to himself, by water or a
 * fire if he can find one, and the way you treat him changes how long it lasts.
 *
 * <p>How bad it is depends on what happened in there: <b>mild</b> when you came back safe, <b>severe</b> when he saw one
 * of them possessed, saw someone die, died himself, or woke up alone, <b>critical</b> when HE came within a few blocks.
 * Left alone it takes about 5, 8 or 11 minutes. The timer is never shown: he shows it. First he wants to be left
 * alone, then he's afraid you'll disappear like the others, then he's ready to talk about it.
 *
 * <p>What helps, each once per player: sitting near him quietly, fixing his house, an old rose, a meal, telling him it's
 * okay once he's ready to hear it, keeping the promise he asked for before he closed his eyes. What doesn't: pushing him
 * to talk, breaking his things, asking him to sleep again straight away.
 *
 * <p>After a severe crossing he goes to a lake, and whoever finds him there gets 'You came back'.
 */
public final class Aftermath extends SavedData {
    public static final int MILD = 0;
    public static final int SEVERE = 1;
    public static final int CRITICAL = 2;
    public static final String[] SEVERITY = {"mild", "severe", "critical"};

    /** How far along he is, as he shows it. */
    public static final int NONE = 0;
    /** He doesn't want anyone near him. */
    public static final int AWAY = 1;
    /** He keeps checking you're still there. */
    public static final int AFRAID = 2;
    /** He can talk about it, if you ask. */
    public static final int OPENING = 3;

    // The gestures, once each per player per aftermath.
    private static final int SAT = 1;
    private static final int HOME = 2;
    private static final int ROSE = 4;
    private static final int MEAL = 8;
    private static final int TALKED = 16;

    // The lake.
    public static final int LAKE_NO = 0;
    public static final int LAKE_WAITING = 1;
    public static final int LAKE_SCENE = 2;
    public static final int LAKE_ASKED = 3;
    public static final int LAKE_STAYED = 4;
    public static final int LAKE_LEFT = 5;

    /** How long it takes on its own, by severity. */
    private static final int[] BASE = {20 * 60 * 5, 20 * 60 * 8, 20 * 60 * 11};
    /** How long he sits by the water before he's ready to say it. */
    public static final int SCENE_READY = 20 * 30;
    /** HE came this close: that was a narrow escape. */
    private static final double CLOSE_CALL = 8.0;
    /** The pause after each line of 'You came back': he falls silent before the question. */
    private static final int[] PAUSE = {30, 50, 30, 70, 20, 20};

    public static final Codec<Aftermath> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.BOOL.optionalFieldOf("active", false).forGetter(a -> a.active),
            Codec.INT.optionalFieldOf("severity", 0).forGetter(a -> a.severity),
            Codec.INT.optionalFieldOf("total", 0).forGetter(a -> a.total),
            Codec.DOUBLE.optionalFieldOf("left", 0.0).forGetter(a -> a.left),
            Codec.LONG.optionalFieldOf("started", 0L).forGetter(a -> a.startedAt),
            Codec.INT.optionalFieldOf("crossing", 0).forGetter(a -> a.crossing),
            Codec.STRING.optionalFieldOf("witness", "").forGetter(a -> a.witness),
            Codec.INT.optionalFieldOf("outcome", 0).forGetter(a -> a.outcome),
            Codec.STRING.optionalFieldOf("why", "safe").forGetter(a -> a.why),
            BlockPos.CODEC.optionalFieldOf("spot").forGetter(a -> Optional.ofNullable(a.spot)),
            Codec.INT.optionalFieldOf("lake", 0).forGetter(a -> a.lake),
            UUIDUtil.STRING_CODEC.optionalFieldOf("lake_with").forGetter(a -> Optional.ofNullable(a.lakeWith)),
            UUIDUtil.STRING_CODEC.optionalFieldOf("promiser").forGetter(a -> Optional.ofNullable(a.promiser)),
            Codec.unboundedMap(UUIDUtil.STRING_CODEC, Codec.INT).optionalFieldOf("gestures", Map.of()).forGetter(a -> Map.copyOf(a.gestures)),
            Codec.INT.optionalFieldOf("pressure", 0).forGetter(a -> a.pressure),
            Codec.BOOL.optionalFieldOf("by_water", false).forGetter(a -> a.byWater)
    ).apply(i, Aftermath::new));

    public static final SavedDataType<Aftermath> TYPE = new SavedDataType<>(
            Identifier.fromNamespaceAndPath(LeftBehind.MOD_ID, "aftermath"), Aftermath::new, CODEC, null);

    private boolean active;
    private int severity;
    private int total;
    private double left;
    private long startedAt;
    private int crossing;
    /** The witness whose story moved on in that crossing, if any. */
    private String witness = "";
    private int outcome;
    /** What it was about: possession, died, herobrine, alone, fell, told or safe. */
    private String why = "safe";
    private @Nullable BlockPos spot;
    private int lake;
    private @Nullable UUID lakeWith;
    /** Whoever said they'd still be here, before the crossing. Settled when he wakes up. */
    private @Nullable UUID promiser;
    private final Map<UUID, Integer> gestures = new HashMap<>();
    private int pressure;
    private boolean byWater;

    // Not saved: what happens from second to second.
    private static boolean withdrawn;
    private static boolean sitting;
    private static long sitSince;
    private static double closestHerobrine = Double.MAX_VALUE;
    private static final Map<UUID, Integer> COMPANY = new HashMap<>();
    private static final Map<UUID, Integer> PLACED = new HashMap<>();
    private static final Map<UUID, Long> SPOKE = new HashMap<>();
    private static final Map<UUID, Vec3> WAS_AT = new HashMap<>();
    private static long nextMurmur;
    private static long lastShoo;
    private static int shooed;
    private static long lonelySince;
    private static @Nullable UUID seeking;
    private static int lastPhase;
    private static List<String> firstWords = new ArrayList<>();
    private static long firstWordsAt;
    private static long lastBreak;
    private static @Nullable Vec3 focus;
    private static @Nullable UUID sceneFor;
    private static @Nullable Vec3 sceneEyes;
    private static List<String> sceneLines = List.of();
    private static int sceneLine;
    private static long sceneNext;
    private static long askedAt;
    private static int stayed;

    public Aftermath() {}

    private Aftermath(boolean active, int severity, int total, double left, long startedAt, int crossing, String witness, int outcome, String why,
                      Optional<BlockPos> spot, int lake, Optional<UUID> lakeWith, Optional<UUID> promiser, Map<UUID, Integer> gestures,
                      int pressure, boolean byWater) {
        this.active = active;
        this.severity = severity;
        this.total = total;
        this.left = left;
        this.startedAt = startedAt;
        this.crossing = crossing;
        this.witness = witness;
        this.outcome = outcome;
        this.why = why;
        this.spot = spot.orElse(null);
        this.lake = lake;
        this.lakeWith = lakeWith.orElse(null);
        this.promiser = promiser.orElse(null);
        this.gestures.putAll(gestures);
        this.pressure = pressure;
        this.byWater = byWater;
    }

    public static Aftermath get(MinecraftServer server) {
        return server.getDataStorage().computeIfAbsent(TYPE);
    }

    public static void resetTransient() {
        withdrawn = false;
        sitting = false;
        sitSince = 0;
        COMPANY.clear();
        PLACED.clear();
        SPOKE.clear();
        WAS_AT.clear();
        nextMurmur = 0;
        lastShoo = 0;
        shooed = 0;
        lonelySince = 0;
        seeking = null;
        lastPhase = NONE;
        firstWords = new ArrayList<>();
        firstWordsAt = 0;
        lastBreak = 0;
        focus = null;
        sceneFor = null;
        sceneEyes = null;
        sceneLines = List.of();
        sceneLine = 0;
        sceneNext = 0;
        askedAt = 0;
        stayed = 0;
    }

    // ---- what the rest of the mod asks -------------------------------------------------------------

    /** He is still coming back from a crossing. For Steve's own ticking, where there's no server at hand. */
    public static boolean withdrawn() {
        return withdrawn;
    }

    /** He is sitting at his spot: his body keeps the pose. */
    public static boolean sitting() {
        return sitting;
    }

    public static boolean active(MinecraftServer server) {
        return get(server).active;
    }

    public boolean isActive() {
        return active;
    }

    public int severity() {
        return severity;
    }

    public int lake() {
        return lake;
    }

    public int pressure() {
        return pressure;
    }

    public String why() {
        return why;
    }

    public @Nullable BlockPos spot() {
        return spot;
    }

    public int gestures(UUID player) {
        return gestures.getOrDefault(player, 0);
    }

    public double progress() {
        return total <= 0 ? 1.0 : Math.max(0.0, 1.0 - left / total);
    }

    /** Pushing him only goes so far: it can't make it last forever. */
    private void longer(double ticks) {
        left = Math.min(left + ticks, total * 1.5);
    }

    public int phase() {
        if (!active) return NONE;
        double p = progress();
        return p < 0.35 ? AWAY : p < 0.7 ? AFRAID : OPENING;
    }

    // ---- from the crossing ---------------------------------------------------------------------

    /** A new crossing: nothing has come close yet. If he somehow went back in before he was over the last one, it's over. */
    static void crossingStarted(MinecraftServer server) {
        closestHerobrine = Double.MAX_VALUE;
        Aftermath a = get(server);
        if (a.active) {
            a.active = false;
            a.setDirty();
            resetTransient();
        }
    }

    /** Every tick of a crossing: how close did HE come, to Steve or to any of you? */
    static void watch(ServerLevel dream, @Nullable OriginalSteve steve, List<ServerPlayer> inside) {
        Herobrine h = StoryDirector.activeHerobrine();
        if (h == null || h.level() != dream) return;
        if (steve != null) closestHerobrine = Math.min(closestHerobrine, h.distanceTo(steve));
        for (ServerPlayer p : inside) closestHerobrine = Math.min(closestHerobrine, h.distanceTo(p));
    }

    /** You'll still be here, right? Yes. He holds you to it. */
    static void promised(ServerPlayer player) {
        Aftermath a = get(player.level().getServer());
        a.promiser = player.getUUID();
        a.setDirty();
    }

    /** Steve is awake again (not gone for good). How: back, alone or failed. stillIn: who was still in there with him. */
    static void begin(MinecraftServer server, Expedition ex, String how, Set<UUID> stillIn) {
        Aftermath a = get(server);
        SteveMemory memory = SteveMemory.get(server);
        LoreLedger ledger = LoreLedger.get(server);
        long now = server.overworld().getGameTime();
        Witnesses.Who met = null;
        int stage = LoreLedger.UNMET;
        for (Witnesses.Who w : Witnesses.Who.values()) {
            if (ledger.crossing(w) == ex.crossings && ledger.stage(w) != LoreLedger.UNMET) {
                met = w;
                stage = ledger.stage(w);
            }
        }
        boolean someoneFell = false;
        for (Expedition.Member m : ex.members) if (m.state == Expedition.DROPPED) someoneFell = true;
        boolean close = closestHerobrine < CLOSE_CALL;
        String why = how.equals("false") ? "false" : stage >= LoreLedger.POSSESSED ? "possession" : how.equals("failed") ? "died" : close ? "herobrine"
                : how.equals("alone") ? "alone" : someoneFell ? "fell" : met != null ? "told" : "safe";
        int severity = close ? CRITICAL : why.equals("told") || why.equals("safe") ? MILD : SEVERE;
        int total = BASE[severity];
        if (stage == LoreLedger.KILLED) total += total / 4;
        if (memory.sanity < 30f) total += total / 5;

        // The promise he asked for before he closed his eyes.
        String promiseLine = null;
        if (a.promiser != null) {
            Relationship r = memory.relationship(a.promiser);
            if (stillIn.contains(a.promiser) && !how.equals("alone")) {
                r.addTrust(6f);
                r.setMark("promises_kept", r.mark("promises_kept") + 1);
                memory.setFlag("promise_kept");
                total -= total / 4;
                Journal.unlock(server, "note_promise_kept");
                StoryLog.beat(server, null, "promise_kept");
                promiseLine = "You said you'd still be here. ...you were. I won't forget that.";
            } else {
                r.addTrust(-6f);
                r.setMark("promises_broken", r.mark("promises_broken") + 1);
                memory.setFlag("promise_broken");
                total += total / 5;
                Journal.unlock(server, "note_promise_broken");
                StoryLog.beat(server, null, "promise_broken");
                promiseLine = "You said you'd still be here.";
            }
            a.promiser = null;
        }

        a.active = true;
        a.severity = severity;
        a.total = total;
        a.left = total;
        a.startedAt = now;
        a.crossing = ex.crossings;
        a.witness = met == null ? "" : met.id;
        a.outcome = stage;
        a.why = why;
        a.spot = null;
        a.lake = LAKE_NO;
        a.lakeWith = null;
        a.gestures.clear();
        a.pressure = 0;
        a.byWater = false;
        a.setDirty();
        resetTransient();
        withdrawn = true;
        closestHerobrine = Double.MAX_VALUE;

        // What he says once he's on his feet, after "we're back".
        List<String> first = new ArrayList<>();
        if (promiseLine != null) first.add(promiseLine);
        first.add(switch (severity) {
            case MILD -> "I'm going to sit for a while. Just... for a while.";
            case SEVERE -> "I need to be somewhere quiet. Don't follow me. ...not yet.";
            default -> "He was right there. He was RIGHT there. ...I need to go somewhere he isn't.";
        });
        if (severity >= SEVERE && memory.flag("lake_stayed")) first.add("I'll be by the water. ...if you want.");
        firstWords = first;
        firstWordsAt = now + 200;
        nextMurmur = now + 1600;
        memory.setDirty();
        StoryLog.beat(server, null, "aftermath");
        LeftBehind.LOGGER.info("Aftermath of crossing #{}: {} ({}), about {} s on his own", ex.crossings, SEVERITY[severity], why, total / 20);
    }

    /** For testing and the command: start one by hand. */
    public static void force(MinecraftServer server, int severity, Witnesses.@Nullable Who who, int stage) {
        Aftermath a = get(server);
        a.active = true;
        a.severity = severity;
        a.total = BASE[severity];
        a.left = a.total;
        a.startedAt = server.overworld().getGameTime();
        a.crossing = Expedition.get(server).crossings;
        a.witness = who == null ? "" : who.id;
        a.outcome = who == null ? LoreLedger.UNMET : stage;
        a.why = who != null && stage >= LoreLedger.POSSESSED ? "possession" : severity == CRITICAL ? "herobrine" : severity == SEVERE ? "fell" : "safe";
        a.spot = null;
        a.lake = LAKE_NO;
        a.lakeWith = null;
        a.gestures.clear();
        a.pressure = 0;
        a.byWater = false;
        a.setDirty();
        resetTransient();
        withdrawn = true;
        firstWordsAt = a.startedAt;
        nextMurmur = a.startedAt + 1600;
    }

    /** For testing: as if he'd been sitting at the water long enough. */
    public static void forceReady() {
        sitSince -= SCENE_READY;
    }

    /** For testing and the command: skip ahead to this far along (0 to 1). */
    public static void forceProgress(MinecraftServer server, double progress) {
        Aftermath a = get(server);
        if (!a.active) return;
        a.left = Math.max(1, a.total * (1.0 - progress));
        a.setDirty();
    }

    /** Ends it now. Quietly: no last words. */
    public static boolean forceEnd(MinecraftServer server) {
        Aftermath a = get(server);
        if (!a.active) return false;
        OriginalSteve steve = StoryDirector.findSteve(server.overworld());
        if (steve != null) {
            stand(steve);
            steve.orderNothing();
        }
        a.active = false;
        a.setDirty();
        resetTransient();
        return true;
    }

    // ---- every tick ---------------------------------------------------------------------------------

    public static void tick(MinecraftServer server) {
        Aftermath a = get(server);
        withdrawn = a.active;
        if (!a.active) {
            sitting = false;
            return;
        }
        ServerLevel level = server.overworld();
        OriginalSteve steve = StoryDirector.findSteve(level);
        // Not here yet (still finding his way out on his own), or in there again: it waits.
        if (steve == null || Expedition.get(server).active) {
            sitting = false;
            return;
        }
        long now = level.getGameTime();
        if (steve.inEpisode() || Scenes.busy() || steve.isSleeping()) {
            stand(steve);
            return;
        }
        if (sceneFor != null) a.sceneTick(server, level, steve, now);
        if (server.getTickCount() % 20 == 0) a.second(server, level, steve, now);
        if (a.active) a.pose(steve, now);
    }

    private void pose(OriginalSteve steve, long now) {
        boolean following = steve.followingId() != null;
        boolean atSpot = spot != null && !following && steve.getTarget() == null && !steve.isInWater() && steve.onGround()
                && steve.position().distanceToSqr(Vec3.atBottomCenterOf(spot)) < 2.6 * 2.6 && steve.getNavigation().isDone();
        if (!atSpot) {
            stand(steve);
            return;
        }
        if (!sitting) sitSince = now;
        sitting = true;
        steve.setState(OriginalSteve.STATE_SIT);
        // He looks at the water while he's somewhere else, and at you when he gets to the part that matters.
        Vec3 look = null;
        if (sceneFor != null) look = sceneLine >= 2 && sceneEyes != null ? sceneEyes : focus;
        else if (phase() == AWAY || lake == LAKE_WAITING) look = focus;
        steve.gaze(look);
    }

    private static void stand(OriginalSteve steve) {
        sitting = false;
        if (steve.getState() == OriginalSteve.STATE_SIT) steve.setState(OriginalSteve.STATE_NORMAL);
        steve.gaze(null);
    }

    // ---- every second ---------------------------------------------------------------------------------

    private void second(MinecraftServer server, ServerLevel level, OriginalSteve steve, long now) {
        SteveMemory memory = SteveMemory.get(server);
        RandomSource random = steve.getRandom();
        int phase = phase();

        // His first words, once he's on his feet. Until then, he stands where he woke up.
        if (!firstWords.isEmpty()) {
            if (now >= firstWordsAt && !SteveVoice.isSpeaking(steve)) {
                SteveVoice.steveLines(steve, firstWords);
                firstWords = new ArrayList<>();
                firstWordsAt = now;
            }
            steve.stayAt(steve.blockPosition(), 200);
            return;
        }
        if (now - firstWordsAt < 80 || SteveVoice.isSpeaking(steve) && spot == null) return;

        // Where he goes.
        boolean following = phase == OPENING && steve.followingId() != null;
        if (!following) {
            if (spot == null) chooseSpot(level, steve, memory, null);
            if (spot != null) {
                if (focus == null) focus = findFocus(level, spot);
                steve.stayAt(spot, 20 * 60);
            }
        }

        // Who is around, and how.
        List<ServerPlayer> near = new ArrayList<>();
        double nearest = Double.MAX_VALUE;
        ServerPlayer closest = null;
        for (ServerPlayer p : level.players()) {
            if (p.isSpectator() || !p.isAlive()) continue;
            double d = p.distanceTo(steve);
            if (d < nearest) {
                nearest = d;
                closest = p;
            }
            if (d < 32) near.add(p);
        }
        double rate = 1.0;
        boolean company = false;
        boolean trusted = false;
        for (ServerPlayer p : near) {
            UUID id = p.getUUID();
            Vec3 was = WAS_AT.put(id, p.position());
            boolean still = p.isShiftKeyDown() || p.isPassenger() || (was != null && was.distanceToSqr(p.position()) < 0.6 * 0.6);
            boolean quiet = now - SPOKE.getOrDefault(id, -100000L) > 400;
            double d = p.distanceTo(steve);
            if (d < 6 && quiet && still && !memory.anger(id).atLeast(AngerStage.RESENTMENT) && sceneFor == null && lake != LAKE_ASKED) {
                company = true;
                if (memory.trust(id) >= 70f) trusted = true;
                int t = COMPANY.merge(id, 1, Integer::sum);
                if (t >= 30 && d < 4.5 && gesture(server, p, SAT, 0.12)) {
                    SteveVoice.steve(steve, switch (phase) {
                        case AWAY -> "...you can stay. If you don't talk.";
                        case AFRAID -> "Thank you for staying.";
                        default -> "It helps. You being here. It helps.";
                    });
                }
            } else {
                COMPANY.remove(id);
            }
        }
        if (company) rate += trusted ? 1.0 : 0.5;
        if (phase == AWAY && nearest > 16) rate += 0.25;
        if (phase == AFRAID && nearest > 32) rate -= 0.25;
        if (memory.sanity < 30f) rate *= 0.75;
        if (level.isDarkOutside() && !level.getEntitiesOfClass(Mob.class, steve.getBoundingBox().inflate(12), m -> m instanceof Enemy).isEmpty()) {
            rate *= 0.5;
        }
        left -= 20 * rate;
        setDirty();
        if (left <= 0) {
            recover(server, level, steve, memory);
            return;
        }

        int now2 = phase();
        if (now2 != lastPhase) {
            if (lastPhase != NONE && closest != null && nearest < 24 && sceneFor == null) {
                if (now2 == AFRAID) SteveVoice.steve(steve, "Are you still there? ...okay. Okay.");
                if (now2 == OPENING) SteveVoice.steve(steve, "I think I can talk about it now. A little. If you ask.");
            }
            lastPhase = now2;
        }
        phase = now2;

        // The lake.
        if (lake == LAKE_WAITING && sitting && sceneFor == null && now - sitSince >= SCENE_READY && closest != null && nearest < 6
                && !SteveVoice.isSpeaking(steve)) {
            startScene(level, steve, closest, memory, now);
            return;
        }
        if (lake == LAKE_ASKED) {
            answerTick(server, level, steve, memory, now);
            return;
        }
        if (sceneFor != null) return;

        // Too close, too soon.
        if (phase == AWAY && closest != null && nearest < 3.5 && !closest.isShiftKeyDown() && now - lastShoo > 600) {
            lastShoo = now;
            if (lake == LAKE_WAITING) {
                SteveVoice.steve(steve, "Not yet. Please.");
            } else if (shooed < 3) {
                shooed++;
                SteveVoice.steve(steve, random, "Please. Not now.", "I just need some space. Just a little.");
                chooseSpot(level, steve, memory, closest);
            } else if (shooed == 3) {
                shooed++;
                SteveVoice.steve(steve, "...fine. Stay. Just don't talk.");
            }
        }

        // Afraid you've gone the way they did: he comes to find you.
        if (phase == AFRAID && lake != LAKE_WAITING) {
            if (nearest > 32) {
                if (lonelySince == 0) lonelySince = now;
                else if (now - lonelySince > 900 && seeking == null) seek(level, steve, memory);
            } else {
                lonelySince = 0;
            }
        }
        if (seeking != null && sitting) {
            ServerPlayer p = level.getServer().getPlayerList().getPlayer(seeking);
            seeking = null;
            if (p != null && p.distanceTo(steve) < 12) SteveVoice.steve(steve, "There you are. Sorry. I just needed to see you were still here.");
        }

        // Things he says to nobody in particular.
        if (now >= nextMurmur && closest != null && nearest < 16 && !SteveVoice.isSpeaking(steve) && now - lastSpoke() > 300) {
            nextMurmur = now + 1400 + random.nextInt(1400);
            switch (phase) {
                case AWAY -> SteveVoice.steve(steve, random, "I'm okay. I just need to sit.", "It's so quiet here. It's not quiet there.",
                        "Every time I close my eyes I'm still on the other side.", "Don't. ...sorry. I'm fine.");
                case AFRAID -> SteveVoice.steve(steve, random, "You're still here. Good. ...good.", "Don't go too far. Please.",
                        "They all said they'd be right back.", "Are you still there? ...okay.");
                default -> SteveVoice.steve(steve, random, "It's getting easier. A little.", "I keep thinking about the house. The good parts, this time.",
                        "Thank you for not asking. ...you can ask now. If you want.");
            }
        }
    }

    private static long lastSpoke() {
        long last = -100000L;
        for (long t : SPOKE.values()) last = Math.max(last, t);
        return last;
    }

    // ---- where he goes ---------------------------------------------------------------------------------

    /** His house, or else the bed he slept in for the crossing. Null if he has neither. */
    private static @Nullable BlockPos house(MinecraftServer server, OriginalSteve steve) {
        SteveMemory memory = SteveMemory.get(server);
        if (memory.flag("steve_home")) {
            return new BlockPos((int) memory.counter("home_x"), (int) memory.counter("home_y"), (int) memory.counter("home_z"));
        }
        Expedition ex = Expedition.get(server);
        if (ex.steveHome != null && ex.steveHome.dimension().equals(steve.level().dimension())) return ex.steveHome.pos();
        return null;
    }

    /** Where he looks for somewhere quiet from: his house, his bed, or wherever he is. */
    private static BlockPos home(MinecraftServer server, OriginalSteve steve) {
        BlockPos house = house(server, steve);
        return house != null ? house : steve.blockPosition();
    }

    /** Somewhere quiet. After a bad crossing, by water. Away from whoever he's getting away from. */
    private void chooseSpot(ServerLevel level, OriginalSteve steve, SteveMemory memory, @Nullable ServerPlayer from) {
        BlockPos home = home(level.getServer(), steve);
        BlockPos chosen = null;
        boolean water = false;
        if (from == null) {
            BlockPos lakeSpot = severity >= SEVERE ? lakeSpot(level, steve, home) : null;
            BlockPos fire = lakeSpot == null ? fireSpot(level, steve, home) : null;
            if (lakeSpot != null) {
                chosen = lakeSpot;
                water = true;
            } else if (fire != null) {
                chosen = fire;
            } else if ((lakeSpot = lakeSpot(level, steve, home)) != null) {
                chosen = lakeSpot;
                water = true;
            }
        }
        if (chosen == null) chosen = awaySpot(level, steve, from != null ? from.blockPosition() : home, from != null);
        if (chosen == null) chosen = steve.blockPosition();
        spot = chosen;
        focus = findFocus(level, chosen);
        byWater = water;
        if (water && severity >= SEVERE && lake == LAKE_NO) lake = LAKE_WAITING;
        if (from != null && lake == LAKE_WAITING) lake = LAKE_NO;
        sitting = false;
        steve.stayAt(chosen, 20 * 60);
        setDirty();
        LeftBehind.LOGGER.info("Aftermath: Steve goes to sit at {}{}", chosen.toShortString(), water ? " by the water" : "");
    }

    /** A shore: dry ground next to open water, a little way from everyone. */
    private static @Nullable BlockPos lakeSpot(ServerLevel level, OriginalSteve steve, BlockPos home) {
        BlockPos best = null;
        double bestScore = Double.MAX_VALUE;
        List<BlockPos> found = new ArrayList<>();
        for (int dx = -48; dx <= 48; dx += 2) {
            for (int dz = -48; dz <= 48; dz += 2) {
                int x = home.getX() + dx;
                int z = home.getZ() + dz;
                if (!level.hasChunkAt(new BlockPos(x, 0, z))) continue;
                int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z) - 1;
                if (!level.getFluidState(new BlockPos(x, y, z)).is(FluidTags.WATER)) continue;
                if (openWater(level, x, y, z) < 10) continue;
                for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                    for (int k = 1; k <= 2; k++) {
                        int sx = x + d[0] * k;
                        int sz = z + d[1] * k;
                        int sy = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, sx, sz);
                        BlockPos stand = new BlockPos(sx, sy, sz);
                        BlockState ground = level.getBlockState(stand.below());
                        if (!ground.getFluidState().isEmpty() || ground.isAir() || Math.abs(sy - (y + 1)) > 1) continue;
                        if (!level.getBlockState(stand).isAir() || !level.getBlockState(stand.above()).isAir()) continue;
                        found.add(stand);
                        break;
                    }
                }
            }
        }
        for (BlockPos stand : found) {
            double d = Math.sqrt(stand.distSqr(home));
            double score = Math.abs(d - 20) + 30.0 / (1 + nearestPlayer(level, stand));
            if (score < bestScore) {
                bestScore = score;
                best = stand;
            }
        }
        if (best == null) return null;
        // The best few he can actually walk to.
        found.sort((a, b) -> Double.compare(Math.abs(Math.sqrt(a.distSqr(home)) - 20), Math.abs(Math.sqrt(b.distSqr(home)) - 20)));
        int tries = 0;
        for (BlockPos stand : found) {
            if (++tries > 8) break;
            Path path = steve.getNavigation().createPath(stand, 1);
            if (path != null && path.canReach()) return stand;
        }
        return best;
    }

    private static int openWater(ServerLevel level, int x, int y, int z) {
        int n = 0;
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                if (level.getFluidState(new BlockPos(x + dx, y, z + dz)).is(FluidTags.WATER)) n++;
            }
        }
        return n;
    }

    /** A lit campfire near his house: he asked once if he could sit by one. */
    private static @Nullable BlockPos fireSpot(ServerLevel level, OriginalSteve steve, BlockPos home) {
        for (BlockPos pos : BlockPos.betweenClosed(home.offset(-20, -4, -20), home.offset(20, 6, 20))) {
            BlockState state = level.getBlockState(pos);
            if (!state.is(BlockTags.CAMPFIRES) || !state.getValue(CampfireBlock.LIT)) continue;
            for (int[] d : new int[][]{{2, 0}, {-2, 0}, {0, 2}, {0, -2}, {2, 1}, {-1, 2}}) {
                BlockPos stand = pos.offset(d[0], 0, d[1]);
                if (level.getBlockState(stand).isAir() && level.getBlockState(stand.above()).isAir()
                        && level.getBlockState(stand.below()).isFaceSturdy(level, stand.below(), net.minecraft.core.Direction.UP)) {
                    return stand.immutable();
                }
            }
        }
        return null;
    }

    /** Anywhere dry, out of the way. With away=true, as far from that point as he can get. */
    private static @Nullable BlockPos awaySpot(ServerLevel level, OriginalSteve steve, BlockPos center, boolean away) {
        BlockPos best = null;
        double bestDist = -1;
        for (int i = 0; i < 10; i++) {
            BlockPos pos = StoryDirector.surfaceNear(level, away ? steve.blockPosition() : center, away ? 8 : 10, away ? 16 : 22);
            if (pos == null) continue;
            Path path = steve.getNavigation().createPath(pos, 1);
            if (path == null || !path.canReach()) continue;
            double d = away ? pos.distSqr(center) : nearestPlayer(level, pos);
            if (d > bestDist) {
                bestDist = d;
                best = pos;
            }
        }
        return best;
    }

    /** What he looks at from there: the water, or the fire. */
    private static @Nullable Vec3 findFocus(ServerLevel level, BlockPos from) {
        for (int r = 1; r <= 4; r++) {
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    if (Math.abs(dx) != r && Math.abs(dz) != r) continue;
                    for (int dy = -2; dy <= 1; dy++) {
                        BlockPos p = from.offset(dx, dy, dz);
                        BlockState s = level.getBlockState(p);
                        if (s.is(BlockTags.CAMPFIRES) || level.getFluidState(p).is(FluidTags.WATER) && level.getBlockState(p.above()).isAir()) {
                            Vec3 dir = new Vec3(dx, 0, dz).normalize().scale(6);
                            return Vec3.atCenterOf(from).add(dir.x, -0.4, dir.z);
                        }
                    }
                }
            }
        }
        return null;
    }

    private static double nearestPlayer(ServerLevel level, BlockPos pos) {
        double best = 1000;
        for (ServerPlayer p : level.players()) if (!p.isSpectator()) best = Math.min(best, Math.sqrt(p.blockPosition().distSqr(pos)));
        return best;
    }

    private void seek(ServerLevel level, OriginalSteve steve, SteveMemory memory) {
        ServerPlayer best = null;
        float bestTrust = -1;
        for (ServerPlayer p : level.players()) {
            if (p.isSpectator() || p.distanceTo(steve) > 128 || memory.anger(p.getUUID()).atLeast(AngerStage.RESENTMENT)) continue;
            float t = memory.trust(p.getUUID());
            if (t > bestTrust) {
                bestTrust = t;
                best = p;
            }
        }
        if (best == null) return;
        BlockPos near = StoryDirector.surfaceNear(level, best.blockPosition(), 4, 7);
        if (near == null) return;
        spot = near;
        focus = null;
        byWater = false;
        seeking = best.getUUID();
        lonelySince = 0;
        steve.stayAt(near, 20 * 60);
        setDirty();
        LeftBehind.LOGGER.info("Aftermath: Steve goes to find {}", best.getName().getString());
    }

    // ---- 'You came back' -------------------------------------------------------------------------------

    private void startScene(ServerLevel level, OriginalSteve steve, ServerPlayer player, SteveMemory memory, long now) {
        lake = LAKE_SCENE;
        lakeWith = player.getUUID();
        setDirty();
        sceneFor = player.getUUID();
        sceneEyes = player.getEyePosition();
        sceneLines = sceneLines(memory);
        sceneLine = 0;
        sceneNext = now + 40;
        SteveVoice.interrupt(steve);
        for (ServerPlayer p : level.players()) {
            if (p.distanceTo(steve) > 24) continue;
            Fx.screen(p, FxPayload.CINEMA, 20 * 45);
            Score.play(p, Score.AFTER);
        }
        LeftBehind.LOGGER.info("Aftermath: \"You came back\" by the water, with {}", player.getName().getString());
    }

    private List<String> sceneLines(SteveMemory memory) {
        Witnesses.Who who = Witnesses.Who.byId(witness);
        boolean killed = outcome == LoreLedger.KILLED;
        List<String> out = new ArrayList<>();
        if (why.equals("possession") && who != null) {
            boolean her = who == Witnesses.Who.RANA;
            switch (who) {
                case RANA -> {
                    out.add("I saw her again.");
                    out.add("For a moment, I thought we could just stay there. Go home. Start over.");
                }
                case BLACK_STEVE -> {
                    out.add("I saw him again.");
                    out.add("He was still fixing that bridge. For a moment, I thought we could all just walk across it. Go home. Start over.");
                }
                case BEAST_BOY -> {
                    out.add("I saw him again.");
                    out.add("He was up at the lookout, waiting, like he used to. For a moment, I thought we could just go home. Start over.");
                }
                case CARTOGRAPHER -> {
                    out.add("I saw him again.");
                    out.add("He had all his maps out. For a moment, I thought he'd found the way home for us. That we could start over.");
                }
            }
            out.add(her ? "Then her eyes changed." : "Then his eyes changed.");
            if (killed) out.add(her ? "I knew it wasn't her anymore. And now she isn't anywhere." : "I knew it wasn't him anymore. And now he isn't anywhere.");
            else out.add(her ? "I knew it wasn't her anymore. But I still couldn't..." : "I knew it wasn't him anymore. But I still couldn't...");
        } else {
            switch (why) {
                case "false" -> {
                    out.add("It looked exactly like home. Every block of it.");
                    out.add("For a moment, I was happy. I sat outside in the sun and I was happy.");
                    out.add("Then the sun didn't move.");
                    out.add("He knows where we live. He's been looking at it. I know we're really back. But I still can't...");
                }
                case "died" -> {
                    out.add("I died in there. I felt it.");
                    out.add("For a moment, everything was quiet. Like the house, before.");
                    out.add("Then I woke up here.");
                    out.add("I don't know what I left in there. But I still can't...");
                }
                case "alone" -> {
                    out.add("I woke up and you were gone.");
                    out.add("For a moment, I thought you'd stayed there. That I'd lost you too.");
                    out.add("Then I saw the house was empty.");
                    out.add("I knew you'd only woken up. But I still couldn't...");
                }
                case "fell" -> {
                    out.add("I saw you fall.");
                    out.add("For a moment, I thought it was the same as before. All of it, again.");
                    out.add("Then you were gone.");
                    out.add("I knew you'd wake up. But I still couldn't...");
                }
                default -> {
                    out.add("He was right behind us.");
                    out.add("For a moment, I thought we could just stay in the house. Lock the door. Start over.");
                    out.add("Then the light changed.");
                    out.add("I knew we had to run. But I still couldn't...");
                }
            }
        }
        if (memory.flag("lake_left")) out.add("Last time you went. That's okay. I'm asking anyway.");
        out.add("Can you stay here a little longer?");
        return out;
    }

    private void sceneTick(MinecraftServer server, ServerLevel level, OriginalSteve steve, long now) {
        ServerPlayer p = sceneFor == null ? null : server.getPlayerList().getPlayer(sceneFor);
        if (p == null || p.level() != level || p.distanceTo(steve) > 20) {
            // Gone before he got to ask.
            endScene(level, steve);
            leftHim(server, steve, SteveMemory.get(server), p);
            return;
        }
        sceneEyes = p.getEyePosition();
        if (SteveVoice.isSpeaking(steve)) {
            sceneNext = Math.max(sceneNext, now + PAUSE[Math.min(Math.max(sceneLine - 1, 0), PAUSE.length - 1)]);
            return;
        }
        if (now < sceneNext) return;
        if (sceneLine < sceneLines.size()) {
            SteveVoice.steve(steve, sceneLines.get(sceneLine++));
            sceneNext = now + 20;
            return;
        }
        // All said. The question hangs there.
        endScene(level, steve);
        lake = LAKE_ASKED;
        askedAt = now;
        stayed = 0;
        setDirty();
        // not spoken
        p.sendSystemMessage(Component.literal("Stay with him a while, or walk away. He'll remember either.").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
        // spoken again
    }

    private static void endScene(ServerLevel level, OriginalSteve steve) {
        for (ServerPlayer p : level.players()) if (p.distanceTo(steve) < 48) Fx.screen(p, FxPayload.CINEMA, 0);
        sceneFor = null;
        sceneLines = List.of();
        sceneLine = 0;
    }

    /** He asked. Whoever he asked either stays, or goes. */
    private void answerTick(MinecraftServer server, ServerLevel level, OriginalSteve steve, SteveMemory memory, long now) {
        ServerPlayer p = lakeWith == null ? null : server.getPlayerList().getPlayer(lakeWith);
        double d = p == null || p.level() != level ? 999 : p.distanceTo(steve);
        if (d < 6) {
            stayed += p.isShiftKeyDown() ? 2 : 1;
            if (stayed >= 30) stayedWith(server, steve, memory, p);
        } else if (d > 16 || (p == null && now - askedAt > 1200)) {
            leftHim(server, steve, memory, p);
        } else if (now - askedAt > 2400) {
            // Not right beside him, but they never left either.
            stayedWith(server, steve, memory, p);
        }
    }

    private void stayedWith(MinecraftServer server, OriginalSteve steve, SteveMemory memory, @Nullable ServerPlayer p) {
        lake = LAKE_STAYED;
        left = Math.max(1, left - total * 0.25);
        memory.setFlag("lake_stayed");
        if (p != null) {
            Relationship r = memory.relationship(p.getUUID());
            r.addTrust(8f);
            r.setMark("lake_stayed", r.mark("lake_stayed") + 1);
            gestures.merge(p.getUUID(), SAT, (a, b) -> a | b);
        }
        memory.setDirty();
        setDirty();
        SteveVoice.steve(steve, "...thank you. It's quiet here. Like the roof of the house, before.");
        Journal.unlock(server, "note_lake_stayed");
        StoryLog.beat(server, p, "lake_stayed");
        LeftBehind.LOGGER.info("Aftermath: stayed with him by the water");
    }

    private void leftHim(MinecraftServer server, OriginalSteve steve, SteveMemory memory, @Nullable ServerPlayer p) {
        lake = LAKE_LEFT;
        longer(total * 0.1);
        memory.setFlag("lake_left");
        if (p != null) {
            Relationship r = memory.relationship(p.getUUID());
            r.addTrust(-2f);
            r.setMark("lake_left", r.mark("lake_left") + 1);
        }
        memory.setDirty();
        setDirty();
        SteveVoice.steve(steve, "...okay.");
        Journal.unlock(server, "note_lake_left");
        StoryLog.beat(server, p, "lake_left");
        LeftBehind.LOGGER.info("Aftermath: left him by the water");
    }

    // ---- the end of it ------------------------------------------------------------------------------------

    private void recover(MinecraftServer server, ServerLevel level, OriginalSteve steve, SteveMemory memory) {
        if (sceneFor != null) endScene(level, steve);
        active = false;
        withdrawn = false;
        setDirty();
        stand(steve);
        steve.orderNothing();
        memory.addCounter("aftermaths", 1);
        memory.addSanity(5f);
        List<String> lines = new ArrayList<>();
        lines.add(switch (severity) {
            case MILD -> "I'm okay now. Thanks for waiting.";
            case SEVERE -> "I think I'm okay now. Not good. Okay.";
            default -> "He's not here. He's not here. ...I'm here. Okay.";
        });
        boolean comforted = false;
        for (Map.Entry<UUID, Integer> e : gestures.entrySet()) {
            if (e.getValue() == 0) continue;
            comforted = true;
            Relationship r = memory.relationship(e.getKey());
            r.setMark("comforted", r.mark("comforted") + 1);
        }
        if (comforted || lake == LAKE_STAYED) lines.add("You stayed with me. I'll remember that.");
        else if (pressure >= 3) lines.add("You kept asking. I know you wanted to help.");
        SteveVoice.steveLines(steve, lines);
        memory.setDirty();
        Journal.unlock(server, "note_aftermath");
        StoryLog.beat(server, null, "aftermath_end");
        LeftBehind.LOGGER.info("Aftermath over after {} s", (level.getGameTime() - startedAt) / 20);
        resetTransient();
    }

    // ---- what you do -----------------------------------------------------------------------------------

    /** Marks a gesture done; false if this player already did that one this time. */
    private boolean gesture(MinecraftServer server, ServerPlayer player, int which, double share) {
        int had = gestures.getOrDefault(player.getUUID(), 0);
        if ((had & which) != 0) return false;
        gestures.put(player.getUUID(), had | which);
        left = Math.max(1, left - total * share);
        setDirty();
        SteveMemory memory = SteveMemory.get(server);
        memory.relationship(player.getUUID()).addTrust(which == SAT || which == MEAL ? 2f : 3f);
        memory.setDirty();
        LeftBehind.LOGGER.info("Aftermath: {} from {}", gestureName(which), player.getName().getString());
        return true;
    }

    private static String gestureName(int which) {
        return switch (which) {
            case SAT -> "quiet company";
            case HOME -> "his house mended";
            case ROSE -> "a rose";
            case MEAL -> "a meal";
            default -> "reassurance";
        };
    }

    private void press(ServerPlayer player, OriginalSteve steve, SteveMemory memory, @Nullable String line) {
        pressure++;
        longer(1200);
        Relationship r = memory.relationship(player.getUUID());
        r.addTrust(-1f);
        r.setMark("pressed", r.mark("pressed") + 1);
        if (pressure >= 3) r.addAnger(5f);
        memory.setDirty();
        setDirty();
        if (line != null) SteveVoice.steve(steve, line);
        else SteveVoice.steve(steve, pressure == 1 ? "I don't want to talk about it." : pressure == 2 ? "Stop asking. Please." : "STOP. ...I'm sorry. Just stop.");
        if (phase() != OPENING && lake != LAKE_WAITING && lake != LAKE_ASKED && sceneFor == null && steve.level() instanceof ServerLevel level) {
            chooseSpot(level, steve, memory, player);
        }
    }

    private static final Pattern DEMAND = Pattern.compile(" (?:what happened|tell me|talk to me|answer me|what did you see|say something"
            + "|why (?:are you|will you|wont you) (?:not talking|ignoring|not answer)|what is wrong|what is the matter|speak|explain"
            + "|why did you|stop ignoring) ");
    private static final Pattern REASSURE = Pattern.compile(" (?:it is (?:okay|alright|all right|over|fine)|you are (?:safe|okay|home|not alone|fine)"
            + "|we made it|we are (?:home|back|safe|okay|together)|i am here|i am (?:with you|staying|not going anywhere)|not your fault"
            + "|you did (?:good|well|great|fine|everything)|take your time|i got you|i have got you|i will stay|it will be (?:okay|alright|fine)"
            + "|everything is (?:okay|fine|alright)|i am sorry|we are okay|you are not on your own|i understand) ");

    /** Something said to him while he's like this. True if that was all the answer there is. */
    public static boolean hear(ServerPlayer player, OriginalSteve steve, String text) {
        MinecraftServer server = player.level().getServer();
        Aftermath a = get(server);
        if (!a.active) return false;
        long now = player.level().getGameTime();
        SPOKE.put(player.getUUID(), now);
        SteveMemory memory = SteveMemory.get(server);
        int phase = a.phase();
        boolean reassure = REASSURE.matcher(text).find();
        boolean demand = DEMAND.matcher(text).find();
        if (phase == OPENING) {
            if (!reassure && !demand) return false;
            if (a.gesture(server, player, TALKED, 0.18)) {
                List<String> lines = new ArrayList<>();
                lines.add(a.whatHappened());
                lines.add("Thank you. For letting me say it.");
                SteveVoice.steveLines(steve, lines);
            } else {
                SteveVoice.steve(steve, steve.getRandom(), "I know. ...thank you.", "I'm getting there.");
            }
            return true;
        }
        if (sceneFor != null || a.lake == LAKE_ASKED) return true;
        if (demand) {
            a.press(player, steve, memory, null);
            return true;
        }
        if (reassure) {
            SteveVoice.steve(steve, steve.getRandom(), "I know. ...not yet.", "Thank you. I just can't yet.");
            return true;
        }
        if (phase == AWAY) SteveVoice.steve(steve, steve.getRandom(), "...", "Not now.", "Mm.");
        else SteveVoice.steve(steve, steve.getRandom(), "I'm here. I'm okay.", "...stay a bit. You don't have to say anything.");
        return true;
    }

    /** What he can say about it, once he can. */
    private String whatHappened() {
        Witnesses.Who who = Witnesses.Who.byId(witness);
        if (who != null && (why.equals("possession") || why.equals("told"))) {
            int o = outcome;
            return switch (who) {
                case RANA -> o == LoreLedger.FREED ? "She remembered herself. At the end, she knew me. ...I keep holding on to that part."
                        : o == LoreLedger.RESTRAINED ? "We held her until he let go. She was shaking. I don't know if it was her or him."
                        : o == LoreLedger.KILLED ? "We killed her. I know it wasn't her anymore. I know. ...it was her face."
                        : "She told you about the garden. I didn't know she remembered it like that.";
                case BLACK_STEVE -> o == LoreLedger.FREED ? "He kept the bridge up until he could see us again. That's him. That was always him."
                        : o == LoreLedger.RESTRAINED ? "We held him down. He's so strong. He was holding back, I think. Even then."
                        : o == LoreLedger.KILLED ? "The bridge is going to fall now. Nobody's left to fix it."
                        : "He told you about the bridge. He never told me why he kept fixing it.";
                case BEAST_BOY -> o == LoreLedger.FREED ? "He stopped every time we looked at him. Like he wanted to be caught. Like he wanted us to see him."
                        : o == LoreLedger.RESTRAINED ? "We held him until he went quiet. He used to hate being held still."
                        : o == LoreLedger.KILLED ? "He was the fastest of us. He's not going to be first anywhere anymore."
                        : "He told you about the lookout. He was always the first to see things. Even the bad things.";
                case CARTOGRAPHER -> o == LoreLedger.FREED ? "The maps were right again. He looked at them like he'd never seen anything so good."
                        : o == LoreLedger.RESTRAINED ? "We held him until he let go. He kept saying where we were. Over and over."
                        : o == LoreLedger.KILLED ? "Nobody knows where anything is now. He was the one who knew."
                        : "He told you about the maps. He drew all of us once. I was smaller than I thought.";
            };
        }
        return switch (why) {
            case "died" -> "I was gone for a moment. It was like the dark before the first world. Nothing, and then you.";
            case "herobrine" -> "He looked at me like he was waiting. Like he knows how this ends and he's just letting me get there.";
            case "alone" -> "When I woke up in there, the house was empty again. That's the part I can't... It's always empty.";
            case "fell" -> "You fell and I couldn't do anything. I've done that before. Stood there.";
            default -> "It was just the house and the flowers and you. That's what makes it hard. It was nice.";
        };
    }

    /** A rose, or a meal. True if he took it as what it is. */
    public static boolean gift(OriginalSteve steve, ServerPlayer player, SteveMemory memory, ItemStack stack) {
        MinecraftServer server = player.level().getServer();
        Aftermath a = get(server);
        if (!a.active || sceneFor != null) return false;
        int phase = a.phase();
        boolean rose = stack.is(ModItems.OLD_ROSE) || Remnant.isRose(stack) || stack.is(Items.POPPY) && memory.flag("seen_0");
        if (rose && memory.journal.contains("mem_rose")) {
            if (!a.gesture(server, player, ROSE, 0.15)) return false;
            stack.shrink(1);
            Fx.memoryDust(steve, 14);
            memory.addSanity(4f);
            memory.setDirty();
            if (phase == AWAY) {
                SteveVoice.steve(steve, "Hers. ...thank you.");
            } else {
                SteveVoice.steveLines(steve, List.of(
                        "She'd put one behind your ear if she saw you now. She did that to everyone she liked.",
                        "She used to say the roses were for finding your way back. I think that's why I can't stop looking at them."));
            }
            return true;
        }
        if (stack.has(DataComponents.FOOD) && !stack.is(Items.ROTTEN_FLESH)) {
            if (!a.gesture(server, player, MEAL, 0.10)) return false;
            stack.shrink(1);
            steve.heal(6f);
            Relationship r = memory.relationship(player.getUUID());
            r.gifts++;
            memory.setDirty();
            player.level().playSound(null, steve.blockPosition(), SoundEvents.GENERIC_EAT.value(), SoundSource.NEUTRAL, 0.8f, 1.0f);
            if (phase == AWAY) SteveVoice.steve(steve, "...I'll eat. Later. ...thank you.");
            else SteveVoice.steve(steve, "We used to eat on the roof. All four of us. ...this is nice.");
            return true;
        }
        return false;
    }

    /** Within his house: what counts as his things. */
    private static boolean atHome(MinecraftServer server, OriginalSteve steve, BlockPos pos) {
        BlockPos home = house(server, steve);
        if (home == null) return false;
        int dx = pos.getX() - home.getX();
        int dz = pos.getZ() - home.getZ();
        int dy = pos.getY() - home.getY();
        return dx * dx + dz * dz <= 9 * 9 && dy >= -3 && dy <= 9;
    }

    /** Something put down. Near his house, enough of it, is mending his house. */
    public static void placed(ServerLevel level, ServerPlayer player, BlockPos pos) {
        if (!withdrawn || level != level.getServer().overworld()) return;
        MinecraftServer server = level.getServer();
        Aftermath a = get(server);
        OriginalSteve steve = StoryDirector.findSteve(level);
        if (!a.active || steve == null || !atHome(server, steve, pos)) return;
        int n = PLACED.merge(player.getUUID(), 1, Integer::sum);
        if (n >= 6 && a.gesture(server, player, HOME, 0.12)) {
            SteveVoice.steve(steve, steve.getRandom(), "You fixed it. ...you didn't have to fix it.", "Someone cares if it stays standing. ...okay.");
        }
    }

    /** Something broken. His things, now, of all times. */
    public static void broke(ServerLevel level, ServerPlayer player, BlockPos pos, BlockState state) {
        if (!withdrawn || level != level.getServer().overworld() || natural(state)) return;
        MinecraftServer server = level.getServer();
        Aftermath a = get(server);
        OriginalSteve steve = StoryDirector.findSteve(level);
        if (!a.active || steve == null || !atHome(server, steve, pos)) return;
        long now = level.getGameTime();
        SteveMemory memory = SteveMemory.get(server);
        Relationship r = memory.relationship(player.getUUID());
        a.longer(1800);
        a.setDirty();
        r.setMark("broke_home", r.mark("broke_home") + 1);
        if (now - lastBreak < 200) return;
        lastBreak = now;
        r.addTrust(-5f);
        r.addAnger(8f);
        memory.addSanity(-3f);
        memory.setDirty();
        if (steve.distanceTo(player) < 32) {
            SteveVoice.steve(steve, steve.getRandom(), "That's mine. That was... that was mine.", "Why? Why would you break it now?");
            if (a.phase() != OPENING && a.lake != LAKE_WAITING && a.lake != LAKE_ASKED && sceneFor == null) a.chooseSpot(level, steve, memory, player);
        }
        LeftBehind.LOGGER.info("Aftermath: {} broke something of his", player.getName().getString());
    }

    private static boolean natural(BlockState state) {
        return state.is(BlockTags.SUBSTRATE_OVERWORLD) || state.is(BlockTags.DIRT) || state.is(BlockTags.BASE_STONE_OVERWORLD) || state.is(BlockTags.LEAVES) || state.is(BlockTags.SAND)
                || state.is(BlockTags.REPLACEABLE) || state.is(BlockTags.FLOWERS) || state.is(Blocks.GRAVEL) || state.is(Blocks.SNOW)
                || state.is(BlockTags.SAPLINGS) || state.is(BlockTags.CROPS);
    }

    /** Asked to sleep again too soon. The line he says instead (no side effects: the journal asks too). */
    public static @Nullable String notReady(MinecraftServer server) {
        Aftermath a = get(server);
        if (!a.active) return null;
        return switch (a.severity) {
            case MILD -> "Not yet. I'm still half there.";
            case SEVERE -> "No. I'm not closing my eyes. Not after that.";
            default -> "He's waiting on the other side. I can feel it. Not yet.";
        };
    }

    /** ...and asking him anyway counts as pushing. */
    static void pushedToSleep(ServerPlayer player, OriginalSteve steve) {
        Aftermath a = get(player.level().getServer());
        if (!a.active) return;
        a.pressure++;
        a.longer(1500);
        a.setDirty();
        SteveMemory memory = SteveMemory.get(player.level().getServer());
        Relationship r = memory.relationship(player.getUUID());
        r.setMark("pressed", r.mark("pressed") + 1);
        if (a.pressure >= 3) r.addAnger(5f);
        memory.setDirty();
    }

    // not spoken (tools/make_voice.py skips everything from here to "spoken again")
    // ---- for the journal, the AI and the command ---------------------------------------------------------

    /** How he seems, in words, never numbers. */
    public static @Nullable String howHeSeems(MinecraftServer server) {
        Aftermath a = get(server);
        if (!a.active) return null;
        return switch (a.phase()) {
            case AWAY -> "He came back from the last crossing hurt. He doesn't want anyone near him yet.";
            case AFRAID -> "He keeps checking that you're still around, like he expects you to disappear.";
            default -> "He seems ready to talk about what happened in there, if someone asks gently.";
        };
    }

    public static @Nullable String aiContext(MinecraftServer server) {
        Aftermath a = get(server);
        SteveMemory memory = SteveMemory.get(server);
        List<String> out = new ArrayList<>();
        if (a.active) {
            String about = switch (a.why) {
                case "possession" -> "you saw " + whoTitle(a.witness) + " possessed by HIM";
                case "died" -> "you died in there and woke up wrong";
                case "herobrine" -> "HE came within a few steps of you";
                case "alone" -> "you woke up in there alone, everyone had left";
                case "fell" -> "you watched someone die in there";
                case "told" -> whoTitle(a.witness) + " told their part of the story";
                default -> "it went fine, but seeing home again hurts";
            };
            out.add("You just came back from a crossing into the World That Left Behind (" + about + ") and you are not over it.");
            out.add(switch (a.phase()) {
                case AWAY -> "You don't want to talk or be near anyone yet. Answer in a few words at most.";
                case AFRAID -> "You're afraid this player will disappear like your old friends did. Short answers; you want them to stay.";
                default -> "You're ready to talk about what happened in there, quietly, if they ask.";
            });
        }
        if (memory.flag("lake_stayed")) out.add("After a bad crossing, a player once stayed with you by the lake when you asked them to.");
        if (memory.flag("lake_left")) out.add("After a bad crossing, you asked a player to stay with you by the lake, and they left.");
        if (memory.flag("promise_kept")) out.add("Someone promised they'd still be there when you woke up from a crossing, and they were.");
        if (memory.flag("promise_broken")) out.add("Someone promised they'd still be there when you woke up from a crossing, and they weren't.");
        return out.isEmpty() ? null : String.join(" ", out);
    }

    private static String whoTitle(String id) {
        Witnesses.Who who = Witnesses.Who.byId(id);
        return who == null ? "one of your old friends" : who.title;
    }

    public static String describe(MinecraftServer server) {
        Aftermath a = get(server);
        if (!a.active) {
            SteveMemory memory = SteveMemory.get(server);
            return "No aftermath. Over " + memory.counter("aftermaths") + " time(s) so far.";
        }
        String[] phases = {"none", "away", "afraid", "opening"};
        String[] lakes = {"no", "waiting", "scene", "asked", "stayed", "left"};
        return SEVERITY[a.severity] + " (" + a.why + (a.witness.isEmpty() ? "" : ", " + a.witness + " " + a.outcome) + "), phase " + phases[a.phase()]
                + ", " + Math.round(a.progress() * 100) + "% through, " + Math.round(a.left / 20) + " s left alone, spot "
                + (a.spot == null ? "none" : a.spot.toShortString()) + (a.byWater ? " (water)" : "") + ", lake " + lakes[a.lake]
                + ", pressure " + a.pressure + ", gestures " + a.gestures + (sitting ? ", sitting" : "");
    }
    // spoken again
}
