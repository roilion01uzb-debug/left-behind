package dev.leftbehind.dream;

import dev.leftbehind.LeftBehind;
import dev.leftbehind.entity.Herobrine;
import dev.leftbehind.entity.OriginalSteve;
import dev.leftbehind.fx.Fx;
import dev.leftbehind.fx.FxPayload;
import dev.leftbehind.fx.HallucinationPayload;
import dev.leftbehind.memory.Relationship;
import dev.leftbehind.memory.SteveMemory;
import dev.leftbehind.registry.ModBlocks;
import dev.leftbehind.registry.ModEntities;
import dev.leftbehind.registry.ModItems;
import dev.leftbehind.story.Dialogs;
import dev.leftbehind.story.Journal;
import dev.leftbehind.story.Score;
import dev.leftbehind.story.SteveVoice;
import dev.leftbehind.story.StoryDirector;
import dev.leftbehind.story.StoryLog;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * The last crossing ends at the middle, where the walls meet. He is already there, and behind him, the people he
 * kept. He says what he wants. Then Steve looks at you, and you answer.
 *
 * <p>What you answer, and everything you did before it, decides the ending (see {@link Endings}): stand with Steve
 * (the True ending, or the Secret one; or, if he can't get there, It's All a Dream), take some of it from him (One
 * With Him), walk away (Left Behind), or help him end it (Nothing Left).
 */
public final class Finale {
    /** Where the Paradise corner of the walls is. */
    private static final int GROUND = Math.max(DreamWorld.SEA + 2, DreamWorld.height(4, 4));
    public static final BlockPos MIDDLE = new BlockPos(7, Math.max(DreamWorld.SEA + 2, DreamWorld.height(7, 7)) + 1, 7);
    private static final Vec3 HIM = new Vec3(3.5, GROUND + 1, 3.5);
    /** Behind him, along the walls: Rana, Black Steve, Beast Boy. */
    private static final double[][] FIGURES = {{1.6, 6.5}, {6.5, 1.6}, {1.6, 1.6}};
    private static final BlockPos STEVE_AT = new BlockPos(7, GROUND + 1, 8);

    private enum Step { NONE, WAITING, TALK, CHOICE, FIGHT, ENDING }

    public enum Answer {
        STAND("Stand with Steve"), SHARE("Take some of what he carries"), LEAVE("Walk away"), END("Help him end it");

        public final String label;

        Answer(String label) {
            this.label = label;
        }
    }

    private static Step step = Step.NONE;
    private static @Nullable Herobrine him;
    private static Script.@Nullable Runner runner;
    private static @Nullable UUID decider;
    private static final Map<UUID, Answer> ANSWERS = new LinkedHashMap<>();
    private static long choiceAt;
    private static long firstAnswerAt;
    private static Endings.@Nullable Kind ending;
    private static long phantomsAt;
    private static long cinemaAt;
    private static boolean looking;
    // The fragments of the old world: what's still to appear, and what has (to take away again).
    private static final List<Map.Entry<BlockPos, BlockState>> GROWING = new ArrayList<>();
    private static final List<BlockPos> PLACED = new ArrayList<>();
    private static boolean crumbling;

    private Finale() {}

    public static void reset() {
        step = Step.NONE;
        if (him != null && !him.gone()) him.discard();
        him = null;
        runner = null;
        decider = null;
        ANSWERS.clear();
        choiceAt = 0;
        firstAnswerAt = 0;
        ending = null;
        phantomsAt = 0;
        cinemaAt = 0;
        looking = false;
        GROWING.clear();
        crumbling = false;
        LastFight.reset();
    }

    /** True from when Steve and the players arrive at the middle until the ending takes over. Steve doesn't chat. */
    public static boolean busy() {
        return step == Step.TALK || step == Step.CHOICE || step == Step.FIGHT || step == Step.ENDING;
    }

    /** While they talk and while the ending plays nothing hurts you: whoever beat him must not lose the ending to a puddle. */
    static boolean spared(ServerPlayer player) {
        return busy() && !LastFight.active() && DreamWorld.is(player.level());
    }

    public static boolean choosing(ServerPlayer player) {
        return step == Step.CHOICE && !ANSWERS.containsKey(player.getUUID());
    }

    /** The last crossing has no afternoon to run out: it lasts until the middle. */
    static boolean holdsAfternoon(MinecraftServer server) {
        return Chapters.current(server) == Chapters.Chapter.LAST && !SteveMemory.get(server).flag("middle_done");
    }

    // ---- getting there ------------------------------------------------------------------------------

    /** Once a second in the dream during the last crossing: is he waiting yet, are you there yet? */
    static void second(MinecraftServer server, Expedition ex, ServerLevel dream, @Nullable OriginalSteve steve, List<ServerPlayer> inside, long now) {
        if (Chapters.current(server) != Chapters.Chapter.LAST || inside.isEmpty()) return;
        if (step != Step.NONE && step != Step.WAITING) return;
        if (ex.phase != Expedition.EXPLORING && ex.phase != Expedition.FADING) return;
        ServerPlayer nearest = null;
        double best = Double.MAX_VALUE;
        for (ServerPlayer p : inside) {
            double d = p.position().distanceTo(Vec3.atBottomCenterOf(MIDDLE));
            if (d < best) {
                best = d;
                nearest = p;
            }
        }
        if (nearest == null) return;
        if (step == Step.NONE && best < 56) {
            step = Step.WAITING;
            summon(dream, inside, now);
            if (steve != null) SteveVoice.steve(steve, "There. Where the walls meet. ...he's already there.");
            LeftBehind.LOGGER.info("The last crossing: he is waiting at the middle");
        }
        if (step == Step.WAITING) {
            if (him == null || him.isRemoved()) summon(dream, inside, now);
            if (now - phantomsAt > 20 * 50) figures(inside, now);
            if (best < 12 && steve != null && steve.distanceTo(nearest) < 24) start(server, ex, dream, steve, inside, now);
        }
    }

    private static void summon(ServerLevel dream, List<ServerPlayer> inside, long now) {
        Herobrine old = StoryDirector.activeHerobrine();
        if (old != null && !old.isRemoved()) old.discard();
        Herobrine h = ModEntities.HEROBRINE.create(dream, EntitySpawnReason.EVENT);
        if (h == null) return;
        h.snapTo(HIM.x, HIM.y, HIM.z, -45f, 0f);
        h.guide(20 * 60 * 30);
        dream.addFreshEntity(h);
        StoryDirector.adopt(h);
        him = h;
        figures(inside, now);
    }

    /** The people he kept, standing behind him. Only you see them, and they don't go when you look. */
    private static void figures(List<ServerPlayer> inside, long now) {
        phantomsAt = now;
        LoreLedger ledger = LoreLedger.get(inside.getFirst().level().getServer());
        Witnesses.Who[] who = {Witnesses.Who.RANA, Witnesses.Who.BLACK_STEVE, Witnesses.Who.BEAST_BOY};
        for (ServerPlayer p : inside) {
            if (!ServerPlayNetworking.canSend(p, HallucinationPayload.TYPE)) continue;
            for (int i = 0; i < who.length; i++) {
                int state = ledger.stage(who[i]) == LoreLedger.KILLED ? dev.leftbehind.entity.dream.Witness.FALTERING : dev.leftbehind.entity.dream.Witness.POSSESSED;
                ServerPlayNetworking.send(p, new HallucinationPayload(who[i].ordinal(), state | HallucinationPayload.STEADY,
                        FIGURES[i][0], GROUND + 1, FIGURES[i][1], -45f, 20 * 60));
            }
        }
    }

    private static void clearFigures(MinecraftServer server) {
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (ServerPlayNetworking.canSend(p, HallucinationPayload.TYPE)) {
                ServerPlayNetworking.send(p, new HallucinationPayload(HallucinationPayload.CLEAR, 0, 0, 0, 0, 0f, 0));
            }
        }
    }

    // ---- the scene ------------------------------------------------------------------------------------

    static void start(MinecraftServer server, Expedition ex, ServerLevel dream, OriginalSteve steve, List<ServerPlayer> inside, long now) {
        ex.setPhase(Expedition.FINALE, now);
        step = Step.TALK;
        runner = new Script.Runner(Script.MIDDLE, now);
        decider = mostTrusted(server, inside).getUUID();
        if (him == null || him.isRemoved()) summon(dream, inside, now);
        steve.orderNothing();
        steve.getNavigation().moveTo(STEVE_AT.getX() + 0.5, STEVE_AT.getY(), STEVE_AT.getZ() + 0.5, 0.5);
        for (ServerPlayer p : inside) {
            Fx.screen(p, FxPayload.CINEMA, 20 * 60);
            Score.play(p, Score.NEXT);
            Fx.title(p, Component.literal("THE MIDDLE").withStyle(ChatFormatting.GRAY), Component.empty(), 20, 50, 20);
        }
        cinemaAt = now;
        StoryLog.beat(server, null, "middle");
        dev.leftbehind.story.Progress.grantAll(server, "middle");
        LeftBehind.LOGGER.info("The middle: the final confrontation begins ({} player(s))", inside.size());
    }

    static void tick(MinecraftServer server, Expedition ex, ServerLevel dream, @Nullable OriginalSteve steve, List<ServerPlayer> inside, long now) {
        if (step == Step.NONE || step == Step.WAITING) {
            // After a restart in the middle of it: start again from the beginning, they're still standing there.
            if (steve != null && !inside.isEmpty()) start(server, ex, dream, steve, inside, now);
            return;
        }
        if (him == null || him.isRemoved()) {
            // Once the dream has started to come apart, whoever left is gone for good.
            if (!crumbling) summon(dream, inside, now);
        }
        // In the fight nobody stands still and nobody watches a film.
        boolean fighting = LastFight.active() && step == Step.FIGHT;
        if (now - cinemaAt > 20 * 50 && !fighting) {
            cinemaAt = now;
            for (ServerPlayer p : inside) Fx.screen(p, FxPayload.CINEMA, 20 * 60);
        }
        if (now - phantomsAt > 20 * 50 && !crumbling) figures(inside, now);
        growFragments(dream);
        if (steve != null && !fighting) {
            ServerPlayer d = decider == null ? null : server.getPlayerList().getPlayer(decider);
            Entity faceOf = looking && d != null ? d : him;
            if (faceOf != null) steve.getLookControl().setLookAt(faceOf, 30f, 30f);
            if (steve.blockPosition().distSqr(STEVE_AT) > 2 * 2 && now % 40 == 0 && step == Step.TALK) {
                steve.getNavigation().moveTo(STEVE_AT.getX() + 0.5, STEVE_AT.getY(), STEVE_AT.getZ() + 0.5, 0.5);
            }
        }
        if (him != null && !him.isRemoved() && !fighting) {
            ServerPlayer d = decider == null ? null : server.getPlayerList().getPlayer(decider);
            Entity at = looking && d != null && d.level() == dream ? d : steve;
            if (at != null) him.lookAt(EntityAnchorArgument.Anchor.EYES, at.getEyePosition());
            him.setDeltaMovement(Vec3.ZERO);
        }
        Script.Cast cast = cast(server, steve, inside);
        switch (step) {
            case TALK -> {
                if (runner != null && runner.tick(now, cast)) openChoice(server, inside, now);
            }
            case CHOICE -> choiceTick(server, ex, dream, steve, inside, now);
            case FIGHT -> {
                if (!LastFight.active()) {
                    if (runner != null) runner.tick(now, cast);
                } else if (LastFight.tick(server, dream, him != null && !him.gone() ? him : null, steve, inside, now, cast)) {
                    LastFight.reset();
                    cinemaAt = now;
                    for (ServerPlayer p : inside) Fx.screen(p, FxPayload.CINEMA, 20 * 60);
                    begin(server, ending == null ? Endings.Kind.TRUE : ending, decider == null ? null : server.getPlayerList().getPlayer(decider), now);
                }
            }
            case ENDING -> {
                if (runner != null && ending != null && runner.tick(now, cast)) {
                    Endings.afterMiddle(server, ex, ending, decider, steve);
                    clearFigures(server);
                    reset();
                }
            }
            default -> { }
        }
    }

    private static Script.Cast cast(MinecraftServer server, @Nullable OriginalSteve steve, List<ServerPlayer> inside) {
        return new Script.Cast() {
            @Override
            public @Nullable Entity speaker(Script.Voice voice) {
                return switch (voice) {
                    case STEVE -> steve;
                    case HEROBRINE -> him != null && !him.isRemoved() ? him : null;
                    default -> null;
                };
            }

            @Override
            public List<ServerPlayer> audience() {
                return inside;
            }

            @Override
            public void cue(String what) {
                Finale.cue(server, what, steve, inside);
            }
        };
    }

    private static void cue(MinecraftServer server, String what, @Nullable OriginalSteve steve, List<ServerPlayer> inside) {
        ServerLevel dream = DreamWorld.level(server);
        if (LastFight.cue(server, what, him, steve, inside, server.overworld().getGameTime())) {
            if (what.equals("fight")) {
                for (ServerPlayer p : inside) Fx.screen(p, FxPayload.CINEMA, 0);
                LastFight.begin(server, inside, server.overworld().getGameTime());
            }
            return;
        }
        switch (what) {
            case "arrive" -> {
                if (steve != null) steve.getNavigation().stop();
            }
            case "fragments" -> {
                if (dream != null) fragments(dream);
                for (ServerPlayer p : inside) Fx.shake(p, 30);
            }
            case "offer", "look" -> {
                looking = true;
                if (what.equals("look") && steve != null && runner != null) {
                    ServerPlayer d = decider == null ? null : server.getPlayerList().getPlayer(decider);
                    Script.say(recognition(server, d), cast(server, steve, inside));
                }
            }
            default -> Endings.cueAtMiddle(server, what, steve, him, inside);
        }
        if (what.equals("release") || what.equals("withdraw") || what.equals("taken") || what.equals("white") || what.equals("leave")) {
            crumbling = true;
            clearFigures(server);
        }
    }

    // ---- what's between you ---------------------------------------------------------------------------

    static ServerPlayer mostTrusted(MinecraftServer server, List<ServerPlayer> inside) {
        SteveMemory memory = SteveMemory.get(server);
        ServerPlayer best = inside.getFirst();
        for (ServerPlayer p : inside) if (memory.trust(p.getUUID()) > memory.trust(best.getUUID())) best = p;
        return best;
    }

    private static Script.Line recognition(MinecraftServer server, @Nullable ServerPlayer p) {
        if (p == null) return Script.LOOK_NONE;
        SteveMemory memory = SteveMemory.get(server);
        Relationship r = memory.relationship(p.getUUID());
        if (holds(p, ModItems.OLD_ROSE) || holds(p, ModItems.KEEPSAKE_LOCKET)) return Script.LOOK_ROSE;
        if (r.mark("promises_kept") > 0) return Script.LOOK_PROMISE;
        if (memory.flag("lake_stayed")) return Script.LOOK_LAKE;
        if (r.note("name") != null) return Script.LOOK_NAME;
        return Script.LOOK_NONE;
    }

    private static boolean holds(ServerPlayer p, net.minecraft.world.item.Item item) {
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) if (p.getInventory().getItem(i).is(item)) return true;
        return false;
    }

    /** Whether he can get to "tomorrow" with this player: what they did together, not one answer. */
    public static boolean redeemed(MinecraftServer server, @Nullable ServerPlayer p) {
        return score(server, p) >= 5 && p != null && SteveMemory.get(server).trust(p.getUUID()) >= 55f && SteveMemory.get(server).sanity > 15f;
    }

    public static int score(MinecraftServer server, @Nullable ServerPlayer p) {
        if (p == null) return 0;
        SteveMemory memory = SteveMemory.get(server);
        LoreLedger ledger = LoreLedger.get(server);
        Relationship r = memory.relationship(p.getUUID());
        int points = (int) Math.min(4, r.mark("promises_kept") * 2);
        if (memory.flag("lake_stayed")) points += 2;
        points += Integer.bitCount(ledger.canvas());
        for (Witnesses.Who who : Witnesses.Who.values()) {
            if (ledger.saved(who)) points++;
            if (ledger.stage(who) == LoreLedger.KILLED) points -= 2;
        }
        points -= (int) Math.min(3, memory.counter("crossings_failed"));
        if (holds(p, ModItems.OLD_ROSE) || holds(p, ModItems.KEEPSAKE_LOCKET)) points++;
        if (r.note("name") != null) points++;
        if (memory.trust(p.getUUID()) >= 80f) points += 2;
        return points;
    }

    /** All eight torn pages, and the word from the last of them taught to Steve. */
    public static boolean secret(MinecraftServer server) {
        SteveMemory memory = SteveMemory.get(server);
        return memory.flag("word_seed") && memory.count("page_") >= Journal.total(Journal.Section.PAGE);
    }

    // ---- the choice --------------------------------------------------------------------------------------

    private static void openChoice(MinecraftServer server, List<ServerPlayer> inside, long now) {
        step = Step.CHOICE;
        choiceAt = now;
        for (ServerPlayer p : inside) showChoice(p);
        LeftBehind.LOGGER.info("The middle: waiting for an answer");
    }

    private static void showChoice(ServerPlayer p) {
        List<Component> body = List.of(
                Component.literal("He is waiting for an answer.").withStyle(ChatFormatting.GRAY),
                Component.literal("So is Steve. He's looking at you.").withStyle(ChatFormatting.WHITE));
        List<Dialogs.Choice> choices = new ArrayList<>();
        for (Answer a : Answer.values()) choices.add(new Dialogs.Choice(a.label, "/steve choose " + a.name().toLowerCase(java.util.Locale.ROOT)));
        Dialogs.showLocked(p, "The Middle", body, choices, 1);
    }

    private static void showConfirm(ServerPlayer p) {
        List<Component> body = List.of(
                Component.literal("There won't be anything after this.").withStyle(ChatFormatting.DARK_RED),
                Component.literal("Not for Steve. Not for this world. Not for you.").withStyle(ChatFormatting.GRAY));
        Dialogs.showLocked(p, "Help him end it?", body, List.of(new Dialogs.Choice("Do it", "/steve choose end_yes"),
                new Dialogs.Choice("No", "/steve choose end_no")), 2);
    }

    /** A player's answer, from the window (or "/steve choose"). */
    public static void choose(ServerPlayer player, String what) {
        if (step != Step.CHOICE || !Expedition.get(player.level().getServer()).isIn(player.getUUID())) return;
        switch (what) {
            case "end" -> {
                showConfirm(player);
                return;
            }
            case "end_no" -> {
                showChoice(player);
                return;
            }
            case "end_yes" -> ANSWERS.put(player.getUUID(), Answer.END);
            default -> {
                Answer a;
                try {
                    a = Answer.valueOf(what.toUpperCase(java.util.Locale.ROOT));
                } catch (IllegalArgumentException e) {
                    return;
                }
                if (a == Answer.END) return;
                ANSWERS.put(player.getUUID(), a);
            }
        }
        Dialogs.close(player);
        if (firstAnswerAt == 0) firstAnswerAt = player.level().getGameTime();
        LeftBehind.LOGGER.info("The middle: {} answered {}", player.getName().getString(), ANSWERS.get(player.getUUID()));
    }

    /** Typed instead of clicked: the plain words count too. */
    public static boolean hear(ServerPlayer player, String text) {
        if (step != Step.CHOICE) return busy();
        String t = " " + text.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z' ]", " ").replaceAll(" +", " ") + " ";
        if (t.contains(" help him ") || t.contains(" end it ")) choose(player, "end");
        else if (t.contains(" walk away ") || t.contains(" leave ") || t.contains(" goodbye ")) choose(player, "leave");
        else if (t.contains(" share ") || t.contains(" carry ") || t.contains(" take some ")) choose(player, "share");
        else if (t.contains(" stand ") || t.contains(" with you ") || t.contains(" stay ") || t.contains(" staying ") || t.contains(" tomorrow ")) choose(player, "stand");
        return true;
    }

    private static void choiceTick(MinecraftServer server, Expedition ex, ServerLevel dream, @Nullable OriginalSteve steve, List<ServerPlayer> inside, long now) {
        // Walking off is an answer too.
        boolean allGone = true;
        for (ServerPlayer p : inside) if (p.position().distanceTo(Vec3.atBottomCenterOf(MIDDLE)) < 40) allGone = false;
        int answered = 0;
        for (ServerPlayer p : inside) if (ANSWERS.containsKey(p.getUUID())) answered++;
        boolean decided = allGone || (answered > 0 && (answered >= inside.size() || now - firstAnswerAt > 20 * 30))
                || now - choiceAt > 20 * 150;
        if (!decided) {
            if ((now - choiceAt) % (20 * 25) == 0 && now > choiceAt && steve != null && answered == 0) {
                SteveVoice.steve(steve, steve.getRandom(), "...please say something.", "You don't have to know. Just say something.");
            }
            return;
        }
        // Steve looks at the one he trusts most of those who answered. That answer is the one that counts.
        Answer answer = Answer.LEAVE;
        ServerPlayer who = null;
        SteveMemory memory = SteveMemory.get(server);
        for (Map.Entry<UUID, Answer> e : ANSWERS.entrySet()) {
            ServerPlayer p = server.getPlayerList().getPlayer(e.getKey());
            if (p == null) continue;
            if (who == null || memory.trust(p.getUUID()) > memory.trust(who.getUUID())) {
                who = p;
                answer = e.getValue();
            }
        }
        if (allGone && ANSWERS.isEmpty()) answer = Answer.LEAVE;
        if (who == null) who = mostTrusted(server, inside);
        decider = who.getUUID();
        for (ServerPlayer p : inside) Dialogs.close(p);
        Endings.Kind kind = switch (answer) {
            case STAND -> redeemed(server, who) ? (secret(server) ? Endings.Kind.SECRET : Endings.Kind.TRUE) : Endings.Kind.DREAM;
            case SHARE -> Endings.Kind.ONE_WITH_HIM;
            case LEAVE -> Endings.Kind.LEFT_BEHIND;
            case END -> Endings.Kind.NOTHING_LEFT;
        };
        if (answer == Answer.STAND && kind != Endings.Kind.DREAM) stand(kind, who);
        else begin(server, kind, who, now);
    }

    /** You stand with Steve, and he wants tomorrow. Herobrine won't have it: first there's a fight (see {@link LastFight}). */
    public static void stand(Endings.Kind kind, ServerPlayer who) {
        decider = who.getUUID();
        ending = kind;
        step = Step.FIGHT;
        looking = false;
        runner = new Script.Runner(Script.STANDS, who.level().getServer().overworld().getGameTime());
        LeftBehind.LOGGER.info("The middle: {} stands with Steve, and he won't let go without a fight", who.getName().getString());
    }

    /** For the test command: moves the fight along. */
    public static boolean skipFight(MinecraftServer server, String what) {
        ServerLevel dream = DreamWorld.level(server);
        if (step != Step.FIGHT || dream == null) return false;
        List<ServerPlayer> inside = new ArrayList<>();
        for (ServerPlayer p : dream.players()) if (Expedition.get(server).isIn(p.getUUID())) inside.add(p);
        long now = server.overworld().getGameTime();
        if (!LastFight.active()) {
            runner = null;
            LastFight.begin(server, inside, now);
            if (what.equals("begin")) return true;
        }
        return LastFight.skipTo(server, what, him, inside, now);
    }

    /** Plays one ending from here (also the test command's way in). */
    public static void begin(MinecraftServer server, Endings.Kind kind, @Nullable ServerPlayer who, long now) {
        if (who != null) decider = who.getUUID();
        ending = kind;
        step = Step.ENDING;
        looking = false;
        SteveMemory memory = SteveMemory.get(server);
        memory.setFlag("middle_done");
        memory.setDirty();
        runner = new Script.Runner(Endings.middleLines(kind), now);
        LeftBehind.LOGGER.info("The middle: the ending is {} (score {} for {})", kind, score(server, who), who == null ? "nobody" : who.getName().getString());
    }

    /** For the test command: skips the talking and asks now. */
    public static boolean forceChoice(MinecraftServer server) {
        Expedition ex = Expedition.get(server);
        ServerLevel dream = DreamWorld.level(server);
        if (!ex.active || dream == null) return false;
        List<ServerPlayer> inside = new ArrayList<>();
        for (ServerPlayer p : dream.players()) if (ex.isIn(p.getUUID())) inside.add(p);
        OriginalSteve steve = StoryDirector.findSteve(dream);
        if (inside.isEmpty() || steve == null) return false;
        long now = server.overworld().getGameTime();
        if (step == Step.NONE || step == Step.WAITING) start(server, ex, dream, steve, inside, now);
        runner = null;
        openChoice(server, inside, now);
        return true;
    }

    public static String status() {
        return (LastFight.active() ? LastFight.status() + ", " : "") + "step " + step + ", answers " + ANSWERS.values() + ", ending " + ending + ", him " + (him != null && !him.isRemoved())
                + ", fragments " + PLACED.size() + (GROWING.isEmpty() ? "" : " (+" + GROWING.size() + ")");
    }

    // ---- the fragments of the old world ---------------------------------------------------------------

    /** A house, a tree, a bridge, a bed of roses: pieces of the world he lost, coming up out of the ground around you. */
    private static void fragments(ServerLevel dream) {
        GROWING.clear();
        Map<BlockPos, BlockState> parts = new HashMap<>();
        house(dream, parts, 19, 9);
        tree(dream, parts, 10, 19);
        bridge(dream, parts, 20, 19);
        roses(dream, parts, 15, 14);
        List<Map.Entry<BlockPos, BlockState>> list = new ArrayList<>(parts.entrySet());
        list.sort((a, b) -> Integer.compare(a.getKey().getY() * 64 + a.getKey().getX() + a.getKey().getZ(), b.getKey().getY() * 64 + b.getKey().getX() + b.getKey().getZ()));
        GROWING.addAll(list);
    }

    private static int ground(ServerLevel dream, int x, int z) {
        return Math.max(DreamWorld.SEA + 1, DreamWorld.height(x, z));
    }

    private static void house(ServerLevel dream, Map<BlockPos, BlockState> parts, int x0, int z0) {
        int g = ground(dream, x0 + 2, z0 + 2);
        var random = dream.getRandom();
        for (int x = 0; x < 5; x++) {
            for (int z = 0; z < 5; z++) {
                boolean edge = x == 0 || z == 0 || x == 4 || z == 4;
                boolean corner = (x == 0 || x == 4) && (z == 0 || z == 4);
                for (int y = 1; y <= 4; y++) {
                    BlockState s = null;
                    if (y == 4) s = Blocks.OAK_SLAB.defaultBlockState();
                    else if (corner) s = Blocks.OAK_LOG.defaultBlockState();
                    else if (edge && !(z == 0 && x == 2 && y < 3)) s = y == 2 && (x == 2 || z == 2) ? Blocks.GLASS_PANE.defaultBlockState() : Blocks.OAK_PLANKS.defaultBlockState();
                    if (s != null && random.nextFloat() > 0.22f) parts.put(new BlockPos(x0 + x, g + y, z0 + z), s);
                }
            }
        }
    }

    private static void tree(ServerLevel dream, Map<BlockPos, BlockState> parts, int x0, int z0) {
        int g = ground(dream, x0, z0);
        for (int y = 1; y <= 5; y++) parts.put(new BlockPos(x0, g + y, z0), Blocks.OAK_LOG.defaultBlockState());
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                for (int y = 4; y <= 6; y++) {
                    if (Math.abs(dx) + Math.abs(dz) + (y - 4) > 3 || (dx == 0 && dz == 0 && y < 6)) continue;
                    parts.put(new BlockPos(x0 + dx, g + y, z0 + dz), Blocks.OAK_LEAVES.defaultBlockState()
                            .setValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT, true));
                }
            }
        }
    }

    private static void bridge(ServerLevel dream, Map<BlockPos, BlockState> parts, int x0, int z0) {
        int g = ground(dream, x0, z0);
        for (int i = 0; i < 8; i++) {
            parts.put(new BlockPos(x0 + i, g + 2, z0), Blocks.SPRUCE_PLANKS.defaultBlockState());
            if (i % 3 == 0) parts.put(new BlockPos(x0 + i, g + 1, z0), Blocks.SPRUCE_FENCE.defaultBlockState());
            if (i % 2 == 0) parts.put(new BlockPos(x0 + i, g + 3, z0 - 1), Blocks.SPRUCE_FENCE.defaultBlockState());
        }
    }

    private static void roses(ServerLevel dream, Map<BlockPos, BlockState> parts, int x0, int z0) {
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if ((dx + dz) % 2 != 0) continue;
                int g = ground(dream, x0 + dx, z0 + dz);
                if (dream.getBlockState(new BlockPos(x0 + dx, g, z0 + dz)).is(Blocks.GRASS_BLOCK)) {
                    parts.put(new BlockPos(x0 + dx, g + 1, z0 + dz), ModBlocks.OLD_ROSE.defaultBlockState());
                }
            }
        }
    }

    private static void growFragments(ServerLevel dream) {
        int flags = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
        if (crumbling) {
            // They go the way they came, a little at a time, as dust.
            for (int i = 0; i < 6 && !PLACED.isEmpty(); i++) {
                BlockPos pos = PLACED.removeLast();
                dream.setBlock(pos, Blocks.AIR.defaultBlockState(), flags);
                dream.sendParticles(ParticleTypes.ASH, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 4, 0.3, 0.3, 0.3, 0.01);
            }
            GROWING.clear();
            return;
        }
        for (int i = 0; i < 3 && !GROWING.isEmpty(); i++) {
            Map.Entry<BlockPos, BlockState> e = GROWING.removeFirst();
            BlockPos pos = e.getKey();
            if (!dream.getBlockState(pos).isAir()) continue;
            BlockState s = e.getValue();
            if (s.getBlock() instanceof FenceBlock || s.is(Blocks.GLASS_PANE)) s = Block.updateFromNeighbourShapes(s, dream, pos);
            dream.setBlock(pos, s, flags);
            PLACED.add(pos);
            dream.sendParticles(ParticleTypes.END_ROD, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 1, 0.2, 0.2, 0.2, 0.01);
        }
    }

    /** Takes every fragment away at once (when everyone leaves, or after a restart). */
    public static void clearFragments(ServerLevel dream) {
        for (BlockPos pos : PLACED) dream.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        PLACED.clear();
        GROWING.clear();
    }

    static void forgetHim() {
        him = null;
    }
}
