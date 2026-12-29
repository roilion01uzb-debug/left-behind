package dev.leftbehind.test;

import dev.leftbehind.LeftBehind;
import dev.leftbehind.entity.OriginalSteve;
import dev.leftbehind.memory.SteveMemory;
import dev.leftbehind.story.LampHouse;
import dev.leftbehind.story.Order;
import dev.leftbehind.story.Puzzles;
import dev.leftbehind.story.Scenes;
import dev.leftbehind.story.SteveVoice;
import dev.leftbehind.story.StoryDirector;
import dev.leftbehind.story.Structures;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.RedstoneLampBlock;
import net.minecraft.world.level.block.RedstoneTorchBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * One thing at a time (LB_QUICK=order, in a real world): every place and big event comes in its turn, with signs before it,
 * and never while the last one is still waiting for you. And the riddles at the places (LB_QUICK=puzzle, in the flat test
 * world), solved the way a player does it: pages, buttons, dust, a repeater, a lever.
 */
final class OrderScenes {
    private static final List<String> WRONG = new ArrayList<>();
    private static final String STEVE = "@e[type=leftbehind:original_steve,limit=1]";

    private OrderScenes() {}

    private static void check(boolean good, String what) {
        LeftBehind.LOGGER.info("[order] {} {}", good ? "ok" : "WRONG", what);
        if (!good) WRONG.add(what);
    }

    private static void verdict() {
        if (!WRONG.isEmpty()) throw new AssertionError(WRONG.size() + " wrong:\n" + String.join("\n", WRONG));
    }

    private static ServerPlayer me(MinecraftServer s) {
        return s.getPlayerList().getPlayers().getFirst();
    }

    private static SteveMemory memory(MinecraftServer s) {
        return SteveMemory.get(s);
    }

    private static <T> T get(TestServerContext server, Function<MinecraftServer, T> what) {
        return server.computeOnServer(what::apply);
    }

    private static boolean waits(ClientGameTestContext context, TestServerContext server, int ticks, Predicate<MinecraftServer> what) {
        for (int t = 0; t < ticks; t += 5) {
            if (server.computeOnServer(what::test)) return true;
            context.waitTicks(5);
        }
        return false;
    }

    private static void hud(ClientGameTestContext context, boolean visible) {
        context.runOnClient(c -> {
            if (c.gui.hud.isHidden() == visible) c.gui.hud.toggle();
        });
    }

    private static BlockPos at(MinecraftServer s, String key) {
        SteveMemory m = memory(s);
        return new BlockPos((int) m.counter(key + "_x"), (int) m.counter(key + "_y"), (int) m.counter(key + "_z"));
    }

    private static Direction dir(MinecraftServer s, String key) {
        return Direction.from2DDataValue((int) memory(s).counter(key + "_dir"));
    }

    private static void stand(TestServerContext server, Vec3 feet, Vec3 look) {
        server.runOnServer(s -> {
            Vec3 to = look.subtract(feet.add(0, 1.62, 0));
            float yaw = (float) Math.toDegrees(Math.atan2(-to.x, to.z));
            float pitch = (float) -Math.toDegrees(Math.atan2(to.y, Math.hypot(to.x, to.z)));
            me(s).teleportTo(s.overworld(), feet.x, feet.y, feet.z, Set.of(), yaw, pitch, false);
        });
    }

    /** Presses or places, through the same door as a player's right-click. */
    private static void use(TestServerContext server, BlockPos pos, Direction side, ItemStack with) {
        server.runOnServer(s -> {
            ServerPlayer me = me(s);
            me.setItemInHand(InteractionHand.MAIN_HAND, with.copy());
            me.gameMode.useItemOn(me, s.overworld(), me.getMainHandItem(), InteractionHand.MAIN_HAND,
                    new BlockHitResult(Vec3.atCenterOf(pos), side, pos, false));
        });
    }

    private static boolean lit(MinecraftServer s, BlockPos pos) {
        BlockState b = s.overworld().getBlockState(pos);
        return b.is(Blocks.REDSTONE_LAMP) && b.getValue(RedstoneLampBlock.LIT);
    }

    // ---- the line -------------------------------------------------------------------------------------

    /** Everything that stands in the world because of the story, right now. */
    private static List<String> standing(MinecraftServer s) {
        SteveMemory m = memory(s);
        List<String> out = new ArrayList<>();
        for (String key : List.of("st_pillars", "st_hallway", "st_machine", "st_box", "relic_tree", "relic_house", "relic_pyramid", "relic_zero", "relic_pillar")) {
            if (m.flag(key)) out.add(key);
        }
        return out;
    }

    private static Order.Phase phase(MinecraftServer s) {
        return Order.phase(memory(s));
    }

    private static Order.Step now(MinecraftServer s) {
        return Order.now(memory(s));
    }

    private static String hurry(TestServerContext server) {
        String text = get(server, s -> Order.hurry(s.overworld(), memory(s)));
        LeftBehind.LOGGER.info("[order] -- {}", text);
        return text;
    }

    static void line(ClientGameTestContext context, TestServerContext server) {
        // In two halves, so that they can run side by side: early, up to the box, and late, from the first bad night on.
        String half = System.getenv().getOrDefault("LB_ORDER", "");
        if (half.equals("late")) server.runOnServer(s -> {
            for (String id : List.of("pillars", "hill", "hallway", "lamps", "tree", "box")) memory(s).setFlag("passed_" + id);
            memory(s).setCounter("order_rest", 500);
        });
        server.runCommand("gamemode creative @a");
        server.runCommand("leftbehind settings hunt false");
        server.runCommand("gamerule spawn_mobs false");
        server.runCommand("gamerule send_command_feedback false");
        server.runCommand("leftbehind summon");
        server.runCommand("leftbehind trust @p 60");
        server.runCommand("leftbehind sanity 90");
        server.runCommand("time set " + (half.equals("late") ? 105000 : 25000));
        context.waitTicks(100);
        server.runOnServer(s -> {
            memory(s).setCounter("act", half.equals("late") ? 2 : 1);
            StoryDirector.findSteve(s.overworld()).orderStay();
        });
        if (!half.equals("late")) early(context, server);
        if (!half.equals("early")) late(context, server);
        String end = get(server, s -> Order.describe(s.overworld(), memory(s)));
        LeftBehind.LOGGER.info("[order] at the end: {}", end);
        verdict();
    }

    private static void early(ClientGameTestContext context, TestServerContext server) {
        check(get(server, s -> standing(s).isEmpty() && phase(s) != Order.Phase.THERE), "the second morning: nothing stands anywhere");

        // First the signs. Nothing stands yet.
        hurry(server);
        check(waits(context, server, 100, s -> now(s) == Order.Step.PILLARS && phase(s) == Order.Phase.COMING), "the pillars are next, only signs so far");
        server.runOnServer(s -> memory(s).setCounter("order_sec", 52));
        boolean marked = waits(context, server, 900, s -> memory(s).flag("omen_on"));
        check(marked, "something small lies on the ground");
        check(get(server, s -> standing(s).isEmpty()), "and still nothing stands anywhere");
        if (marked) {
            BlockPos mark = get(server, s -> at(s, "omen"));
            int pebbles = get(server, s -> count(s.overworld(), mark, 4, Blocks.STONE_BUTTON));
            check(pebbles == 7, "seven pebbles: " + pebbles);
            hud(context, false);
            stand(server, Vec3.atBottomCenterOf(mark).add(4, 1, 0), Vec3.atBottomCenterOf(mark));
            context.waitTicks(40);
            context.takeScreenshot("400_pebbles");
            hud(context, true);
            check(waits(context, server, 60, s -> memory(s).flag("omen_seen_pillars")), "and the journal writes down that you saw them");
        }
        server.runCommand("execute at @p run tp " + STEVE + " ~2 ~ ~2");
        server.runOnServer(s -> {
            SteveVoice.RECENT.clear();
            memory(s).setCounter("order_sec", 89);
        });
        check(waits(context, server, 400, s -> String.join(" ", SteveVoice.RECENT).matches("(?s).*(count things|stones in rings).*")), "Steve says something odd: " + String.join(" | ", SteveVoice.RECENT));

        // Then the place, and only that. Nobody goes there: nothing else comes.
        hurry(server);
        check(waits(context, server, 1200, s -> phase(s) == Order.Phase.THERE && standing(s).equals(List.of("st_pillars"))), "the pillars stand: " + get(server, OrderScenes::standing));
        BlockPos first = get(server, s -> at(s, "st_pillars"));
        check(waits(context, server, 200, s -> !memory(s).flag("omen_on")) || get(server, s -> me(s).blockPosition().distSqr(at(s, "omen")) < 14 * 14), "the pebbles are gone again");
        server.runOnServer(s -> memory(s).setCounter("order_sec", 300));
        context.waitTicks(200);
        check(get(server, s -> standing(s).size() == 1 && now(s) == Order.Step.PILLARS), "nobody has been there: nothing else has come");

        // Not found: it goes, the ground is as it was, and it stands nearer.
        hurry(server);
        boolean moved = waits(context, server, 1200, s -> !at(s, "st_pillars").equals(first));
        check(moved, "nobody found them, so they stand somewhere else");
        if (moved) {
            int left = get(server, s -> count(s.overworld(), first, 9, Blocks.COBBLESTONE, Blocks.MOSSY_COBBLESTONE, Blocks.LECTERN, Blocks.CHEST, Blocks.REDSTONE_TORCH, Blocks.COMPARATOR));
            check(left == 0, "where they stood is as it was before (" + left + " blocks left over)");
            stand(server, Vec3.atBottomCenterOf(first).add(9, 3, 0), Vec3.atBottomCenterOf(first));
            context.waitTicks(60);
            hud(context, false);
            context.takeScreenshot("401_as_it_was");
            hud(context, true);
        }

        // You go there. Everything else keeps away while you do.
        finish(context, server, Order.Step.PILLARS, "st_pillars", 402);
        check(get(server, s -> now(s) == null && phase(s) == Order.Phase.QUIET), "the pillars have happened: quiet");
        check(get(server, s -> Order.live(s.overworld())), "and nothing starts straight afterwards");
        context.waitTicks(200);
        check(get(server, s -> now(s) == null), "still quiet");

        // The hill, at dusk.
        clearOff(context, server);
        server.runCommand("time set 34500");
        hurry(server);
        check(waits(context, server, 100, s -> now(s) == Order.Step.HILL), "the hill is next: " + get(server, OrderScenes::now));
        hurry(server);
        server.runCommand("execute at @p run tp " + STEVE + " ~3 ~ ~2");
        server.runOnServer(s -> StoryDirector.findSteve(s.overworld()).orderNothing());
        server.runCommand("time set 35650");
        boolean hill = waits(context, server, 700, s -> Scenes.busy());
        check(hill || get(server, s -> now(s) != Order.Step.HILL), "Steve goes up a hill at dusk (" + hill + ")");
        if (hill) {
            check(get(server, s -> Order.live(s.overworld()) || phase(s) == Order.Phase.THERE), "it has the evening to itself");
            server.runOnServer(s -> Scenes.stop(s.overworld()));
            check(waits(context, server, 200, s -> now(s) == null), "and then it's quiet again");
        }
        // The rest of the places, one after the other.
        server.runOnServer(s -> memory(s).setFlag("passed_hill"));
        place(context, server, Order.Step.HALLWAY, "st_hallway", 1, 49000, 403);
        place(context, server, Order.Step.LAMPS, "st_machine", 1, 73000, 404);
        place(context, server, Order.Step.TREE, "relic_tree", 2, 97000, 405);
        place(context, server, Order.Step.BOX, "st_box", 2, 98000, 406);
    }

    private static void late(ClientGameTestContext context, TestServerContext server) {
        // A night Steve loses.
        clearOff(context, server);
        // He may have been left behind asleep, a hundred blocks back.
        server.runCommand("leftbehind summon");
        check(waits(context, server, 200, s -> StoryDirector.findSteve(s.overworld()) != null), "Steve is here for his night");
        server.runOnServer(s -> memory(s).setFlag("passed_sleepwalk"));
        server.runCommand("time set 109500");
        hurry(server);
        check(waits(context, server, 100, s -> now(s) == Order.Step.NIGHT_1), "Steve's first bad night is next: " + get(server, OrderScenes::now));
        hurry(server);
        server.runCommand("execute at @p run tp " + STEVE + " ~3 ~ ~2");
        server.runCommand("time set 109800");
        check(waits(context, server, 600, s -> StoryDirector.activeHerobrine() != null), "he comes for Steve after dark");
        server.runCommand("leftbehind breach");
        context.waitTicks(100);
        check(get(server, s -> now(s) == Order.Step.NIGHT_1), "as long as he isn't himself, nothing else is next: " + get(server, OrderScenes::now));
        server.runCommand("leftbehind calm");
        server.runCommand("kill @e[type=leftbehind:herobrine]");
        server.runCommand("execute at @p run tp " + STEVE + " ~2 ~ ~2");
        check(waits(context, server, 900, s -> now(s) == null), "he comes back, and that was it: " + get(server, OrderScenes::now) + ", " + get(server, s -> memory(s).mood()));
        server.runCommand("leftbehind sanity 90");
        place(context, server, Order.Step.HOUSE, "relic_house", 2, 121000, 407);
        server.runOnServer(s -> {
            memory(s).setFlag("passed_night_2");
            memory(s).setFlag("passed_night_3");
        });
        place(context, server, Order.Step.PYRAMID, "relic_pyramid", 3, 122000, 408);
        place(context, server, Order.Step.ZERO, "relic_zero", 3, 122500, 409);
        place(context, server, Order.Step.PILLAR, "relic_pillar", 4, 123000, 409);
    }

    /** Somewhere else, on the surface, in broad daylight, with nothing going on. */
    private static void clearOff(ClientGameTestContext context, TestServerContext server) {
        server.runCommand("execute at @p run spreadplayers ~120 ~ 0 20 false @p");
        context.waitTicks(120);
        waits(context, server, 900, s -> !Order.live(s.overworld()));
    }

    private static void place(ClientGameTestContext context, TestServerContext server, Order.Step step, String key, int act, int time, int shot) {
        clearOff(context, server);
        if (step == Order.Step.ZERO) {
            // That one only comes when you're near the middle of the world.
            check(get(server, s -> now(s) == null), "far from the middle, nothing comes of it");
            server.runCommand("execute positioned 45 0 45 run spreadplayers ~ ~ 0 8 false @p");
            context.waitTicks(120);
        }
        server.runCommand("time set " + time);
        server.runOnServer(s -> {
            memory(s).setCounter("act", act);
            memory(s).setCounter("act_start", s.overworld().getGameTime());
        });
        List<String> before = get(server, OrderScenes::standing);
        hurry(server);
        boolean next = waits(context, server, 200, s -> now(s) == step);
        check(next, step + " is next: " + get(server, OrderScenes::now));
        if (!next) return;
        check(get(server, OrderScenes::standing).equals(before), step + ": signs first, nothing there yet");
        boolean there = false;
        // No room here? Then somewhere else.
        for (int go = 0; go < 6 && !there; go++) {
            if (go > 0) clearOff(context, server);
            if (step == Order.Step.TREE) server.runCommand("execute at @p run place feature minecraft:oak ~24 ~ ~3");
            hurry(server);
            there = waits(context, server, 400, s -> phase(s) == Order.Phase.THERE);
        }
        check(there, step + " is there: " + get(server, OrderScenes::standing));
        if (!there) return;
        check(get(server, s -> standing(s).size()) == before.size() + 1, step + ": and nothing else came with it");
        finish(context, server, step, key, shot);
    }

    /** Goes there and lets it happen. */
    private static void finish(ClientGameTestContext context, TestServerContext server, Order.Step step, String key, int shot) {
        BlockPos at = get(server, s -> at(s, key));
        Direction dir = get(server, s -> dir(s, key));
        BlockPos from = switch (step) {
            case HALLWAY -> at.relative(dir, -6);
            case PILLARS -> at.offset(-10, 0, 0);
            case LAMPS -> at.relative(dir, -9);
            case HOUSE -> at.north(8);
            default -> at.offset(-7, 0, 0);
        };
        BlockPos feet = get(server, s -> room(s.overworld(), from, at.getY()));
        stand(server, Vec3.atBottomCenterOf(feet), Vec3.atCenterOf(at).add(0, 1, 0));
        context.waitTicks(40);
        hud(context, false);
        context.takeScreenshot(shot + "_" + step.id);
        hud(context, true);
        check(get(server, s -> now(s) == step), step + ": you're there, and it's still about this");
        switch (step) {
            case PILLARS -> {
                // It only happens behind your back.
                double gap = Math.PI * 2 * get(server, s -> memory(s).counter("st_pillars_gap")) / 8;
                Vec3 toGap = new Vec3(Math.cos(gap), 0, Math.sin(gap));
                stand(server, Vec3.atBottomCenterOf(at).add(toGap.scale(1.6)), Vec3.atCenterOf(at).add(toGap.scale(-4)));
            }
            case HALLWAY -> {
                BlockPos room = at.relative(dir, 9 + 34 + 3).below(9);
                stand(server, Vec3.atBottomCenterOf(room), Vec3.atCenterOf(room.relative(dir)));
            }
            case LAMPS -> solveLamps(context, server);
            case BOX -> server.runOnServer(s -> s.overworld().setBlock(at.offset(0, 3, 0), Blocks.AIR.defaultBlockState(), 3));
            case HOUSE -> stand(server, Vec3.atBottomCenterOf(at), Vec3.atCenterOf(at.south(2)));
            default -> { }
        }
        context.waitTicks(20);
        check(get(server, s -> Order.live(s.overworld())), step + ": it has the moment to itself");
        boolean over = waits(context, server, 1000, s -> now(s) != step);
        check(over, step + " has happened: " + get(server, s -> Order.describe(s.overworld(), memory(s))));
        check(get(server, s -> now(s) == null), step + ": quiet after it");
        if (step == Order.Step.HALLWAY) server.runCommand("execute as @p at @s run spreadplayers ~ ~ 0 5 false @s");
        if (step == Order.Step.BOX) server.runCommand("kill @e[type=leftbehind:herobrine]");
    }

    /** Somewhere to stand near there, about level with the place. */
    private static BlockPos room(ServerLevel level, BlockPos near, int y) {
        for (int r = 0; r < 5; r++) {
            for (BlockPos c : BlockPos.betweenClosed(near.offset(-r, 0, -r), near.offset(r, 0, r))) {
                for (int up : new int[] {0, 1, -1, 2, -2, 3, -3, 4, -4}) {
                    BlockPos p = new BlockPos(c.getX(), y + up, c.getZ());
                    if (level.getBlockState(p.below()).isSolid() && level.getBlockState(p).getCollisionShape(level, p).isEmpty()
                            && level.getBlockState(p.above()).getCollisionShape(level, p.above()).isEmpty()) return p;
                }
            }
        }
        return near;
    }

    private static int count(ServerLevel level, BlockPos center, int r, Block... what) {
        int n = 0;
        for (BlockPos p : BlockPos.betweenClosed(center.offset(-r, -5, -r), center.offset(r, 12, r))) {
            for (Block b : what) {
                if (!level.getBlockState(p).is(b)) continue;
                n++;
                if (what.length > 1) LeftBehind.LOGGER.info("[order]    {} at {} ({} from the middle)", b, p.toShortString(), p.subtract(center).toShortString());
            }
        }
        return n;
    }

    // ---- the riddles ------------------------------------------------------------------------------------

    static void puzzles(ClientGameTestContext context, TestServerContext server) {
        String only = System.getenv().getOrDefault("LB_PUZZLE", "phlb");
        server.runCommand("gamemode survival @a");
        server.runCommand("effect give @a resistance infinite 255 true");
        server.runCommand("leftbehind settings hunt false");
        server.runCommand("gamerule spawn_mobs false");
        server.runCommand("gamerule send_command_feedback false");
        server.runCommand("leftbehind summon");
        server.runCommand("leftbehind trust @p 60");
        server.runCommand("leftbehind sanity 90");
        server.runCommand("time set 13500");
        context.waitTicks(40);
        server.runOnServer(s -> {
            memory(s).setCounter("act", 1);
            StoryDirector.findSteve(s.overworld()).orderStay();
        });
        if (only.contains("p")) pillars(context, server);
        if (only.contains("h")) hallway(context, server);
        if (only.contains("l")) lamps(context, server);
        if (only.contains("b")) box(context, server);
        verdict();
    }

    private static BlockPos build(ClientGameTestContext context, TestServerContext server, Structures.Kind kind, int dx, Direction dir) {
        BlockPos at = get(server, s -> {
            BlockPos p = new BlockPos(dx, 0, 0);
            int y = s.overworld().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, p.getX(), p.getZ());
            return new BlockPos(p.getX(), y, p.getZ());
        });
        stand(server, Vec3.atBottomCenterOf(at).add(-18, 0, 0), Vec3.atCenterOf(at));
        context.waitTicks(60);
        server.runOnServer(s -> Structures.build(s.overworld(), memory(s), kind, at, dir));
        context.waitTicks(10);
        return at;
    }

    private static void pillars(ClientGameTestContext context, TestServerContext server) {
        BlockPos at = build(context, server, Structures.Kind.PILLARS, 60, Direction.NORTH);
        check(get(server, s -> now(s) == Order.Step.PILLARS), "built by hand, it's the one thing going on");
        Direction out = get(server, s -> s.overworld().getBlockState(at).getValue(net.minecraft.world.level.block.LecternBlock.FACING));
        // In front of the book you have the gap behind you.
        stand(server, Vec3.atBottomCenterOf(at.relative(out, 2)), Vec3.atCenterOf(at));
        context.waitTicks(30);
        hud(context, false);
        context.takeScreenshot("410_the_book");
        hud(context, true);
        check(get(server, s -> torches(s, at)) == 7, "seven lights, all burning");
        page(server, at, 4);
        check(waits(context, server, 60, s -> torches(s, at) == 4), "page four: four of them burn: " + get(server, s -> torches(s, at)));
        context.takeScreenshot("411_page_four");
        check(!get(server, s -> memory(s).flag("st_pillars_told")), "four isn't an answer");
        close(server);
        ask(context, server, "steve what do we do here?", "Look at the lights");
        ask(context, server, "steve i'm stuck, any hint?", "Count the pillars");
        page(server, at, 7);
        check(waits(context, server, 200, s -> memory(s).flag("st_pillars_done")), "page seven, left open: and then there are eight");
        context.waitTicks(20);
        close(server);
        stand(server, Vec3.atBottomCenterOf(at.relative(out, -12)).add(0, 3, 0), Vec3.atCenterOf(at).add(0, 3, 0));
        context.waitTicks(20);
        hud(context, false);
        context.takeScreenshot("412_eight");
        hud(context, true);
        check(!get(server, s -> memory(s).flag("st_pillars_solved")), "seven isn't right any more");
        stand(server, Vec3.atBottomCenterOf(at.relative(out, 2)), Vec3.atCenterOf(at));
        context.waitTicks(30);
        page(server, at, 8);
        check(waits(context, server, 200, s -> memory(s).flag("st_pillars_solved")), "page eight is");
        close(server);
        check(get(server, s -> torches(s, at)) == 8, "all eight lights burn");
        BlockPos chest = at.relative(out.getOpposite()).below(2);
        check(get(server, s -> s.overworld().getBlockState(chest).is(Blocks.CHEST) && s.overworld().getBlockState(chest.above()).isAir()), "the ground is open, and there's a chest");
        stand(server, Vec3.atBottomCenterOf(at.relative(out.getOpposite(), 3)), Vec3.atCenterOf(chest));
        context.waitTicks(20);
        hud(context, false);
        context.takeScreenshot("413_the_chest");
        hud(context, true);
        check(get(server, s -> now(s) == null), "and that was it");
    }

    /** You ask Steve, who stands next to you, and he says something with this in it. */
    private static void ask(ClientGameTestContext context, TestServerContext server, String what, String answer) {
        server.runCommand("execute at @p run tp @e[type=leftbehind:original_steve,limit=1] ~1 ~ ~1");
        context.waitTicks(20);
        server.runOnServer(s -> dev.leftbehind.story.SteveVoice.RECENT.clear());
        context.runOnClient(c -> c.player.connection.sendChat(what));
        check(waits(context, server, 160, s -> String.join(" / ", dev.leftbehind.story.SteveVoice.RECENT).contains(answer)),
                "\"" + what + "\" -> " + get(server, s -> String.join(" / ", dev.leftbehind.story.SteveVoice.RECENT)));
    }

    private static int torches(MinecraftServer s, BlockPos center) {
        int n = 0;
        for (BlockPos p : BlockPos.betweenClosed(center.offset(-8, 0, -8), center.offset(8, 14, 8))) {
            BlockState b = s.overworld().getBlockState(p);
            if (b.is(Blocks.REDSTONE_TORCH) && b.getValue(RedstoneTorchBlock.LIT)) n++;
        }
        return n;
    }

    /** Opens the book on the stand and turns to this page, the way the screen does it. */
    private static void page(TestServerContext server, BlockPos stand, int page) {
        use(server, stand, Direction.UP, ItemStack.EMPTY);
        server.runOnServer(s -> {
            ServerPlayer me = me(s);
            boolean ok = me.containerMenu.clickMenuButton(me, 100 + page - 1);
            LeftBehind.LOGGER.info("[order] turned to page {}: {} ({})", page, ok, me.containerMenu.getClass().getSimpleName());
        });
    }

    private static void close(TestServerContext server) {
        server.runOnServer(s -> me(s).closeContainer());
    }

    private static void hallway(ClientGameTestContext context, TestServerContext server) {
        // The test world is flat and shallow: it gets a hill to go down into.
        server.runCommand("execute in overworld run tp @p 130 -30 0");
        context.waitTicks(80);
        for (int x = 100; x < 180; x += 20) server.runCommand("fill " + x + " -60 -7 " + (x + 19) + " -46 7 stone");
        BlockPos at = build(context, server, Structures.Kind.HALLWAY, 118, Direction.EAST);
        BlockPos start = at.relative(Direction.EAST, 9).below(9);
        BlockPos door = start.relative(Direction.EAST, 33);
        BlockPos stand = start.relative(Direction.EAST, 29);
        stand(server, Vec3.atBottomCenterOf(start.relative(Direction.EAST, 20)), Vec3.atCenterOf(door).add(0, 1, 0));
        context.waitTicks(40);
        hud(context, false);
        context.takeScreenshot("420_the_door");
        stand(server, Vec3.atBottomCenterOf(stand).add(0, 0, -0.9), Vec3.atCenterOf(stand).add(1, 1, 1));
        context.waitTicks(20);
        context.takeScreenshot("421_the_buttons");
        hud(context, true);
        check(get(server, s -> closed(s, door)), "the iron door is shut");
        List<BlockPos> right = get(server, s -> Puzzles.rightButtons(memory(s)));
        check(right.size() == 5, "five buttons");
        press(context, server, right.get(0));
        press(context, server, right.get(1));
        check(get(server, s -> memory(s).counter("st_hallway_said")) == 2 && get(server, s -> lit(s, start.relative(Direction.EAST, 28).above(3)) && lit(s, start.relative(Direction.EAST, 29).above(3))),
                "two right words, two lamps");
        int before = get(server, s -> hallTorches(s, start));
        press(context, server, right.get(4));
        check(get(server, s -> memory(s).counter("st_hallway_said")) == 0, "a wrong word: from the beginning");
        check(get(server, s -> hallTorches(s, start)) == before - 1 && get(server, s -> !s.overworld().getBlockState(start.relative(Direction.EAST, 3).south().above()).is(Blocks.REDSTONE_WALL_TORCH)),
                "and the light by the stairs is out");
        for (BlockPos b : right) press(context, server, b);
        check(waits(context, server, 20, s -> memory(s).flag("st_hallway_open") && !closed(s, door)), "the whole sentence, and the door is open");
        stand(server, Vec3.atBottomCenterOf(start.relative(Direction.EAST, 27)), Vec3.atCenterOf(door).add(2, 0.5, 0));
        context.waitTicks(30);
        hud(context, false);
        context.takeScreenshot("422_open");
        hud(context, true);
        check(!get(server, s -> memory(s).flag("st_hallway_done")), "it isn't over before you're in the room");
        BlockPos room = start.relative(Direction.EAST, 37);
        stand(server, Vec3.atBottomCenterOf(room), Vec3.atCenterOf(start).add(0, 1, 0));
        check(waits(context, server, 100, s -> memory(s).flag("st_hallway_done")), "in the room the lights go out behind you");
        context.waitTicks(120);
        check(get(server, s -> hallTorches(s, start)) == 0 && get(server, s -> !lit(s, start.relative(Direction.EAST, 30).above(3))), "all of them");
        server.runCommand("tp @p 100 -30 40");
        context.waitTicks(60);
    }

    private static boolean closed(MinecraftServer s, BlockPos door) {
        BlockState b = s.overworld().getBlockState(door);
        return b.is(Blocks.IRON_DOOR) && !b.getValue(DoorBlock.OPEN);
    }

    private static int hallTorches(MinecraftServer s, BlockPos start) {
        int n = 0;
        for (int i = 0; i < 33; i++) if (s.overworld().getBlockState(start.offset(i, 1, 1)).is(Blocks.REDSTONE_WALL_TORCH)) n++;
        return n;
    }

    private static void press(ClientGameTestContext context, TestServerContext server, BlockPos button) {
        waits(context, server, 40, s -> {
            BlockState b = s.overworld().getBlockState(button);
            return b.is(Blocks.STONE_BUTTON) && !b.getValue(net.minecraft.world.level.block.ButtonBlock.POWERED);
        });
        use(server, button, Direction.UP, ItemStack.EMPTY);
        context.waitTicks(4);
    }

    private static void lamps(ClientGameTestContext context, TestServerContext server) {
        int x = 200;
        for (Direction dir : Direction.Plane.HORIZONTAL) {
            // Redstone runs the same whichever way the house stands? That's what this is for.
            BlockPos at = build(context, server, Structures.Kind.MACHINE, x, dir);
            boolean last = dir == Direction.WEST;
            stand(server, Vec3.atBottomCenterOf(at.relative(dir, -8)).add(0, 0.5, 0), Vec3.atCenterOf(at));
            context.waitTicks(30);
            if (dir == Direction.NORTH) {
                hud(context, false);
                context.takeScreenshot("430_lamp_house");
                hud(context, true);
            }
            BlockPos[] p = get(server, s -> LampHouse.parts(memory(s)));
            stand(server, Vec3.atBottomCenterOf(p[6]), Vec3.atCenterOf(p[2]).add(0, -0.5, 0));
            context.waitTicks(20);
            if (dir == Direction.NORTH) {
                hud(context, false);
                context.takeScreenshot("431_the_line");
                hud(context, true);
            }
            use(server, p[3], Direction.UP, ItemStack.EMPTY); // the lever
            use(server, p[0].below(), Direction.UP, new ItemStack(Items.REDSTONE));
            use(server, p[1].below(), Direction.UP, new ItemStack(Items.REDSTONE));
            use(server, p[2].below(), Direction.UP, new ItemStack(Items.REDSTONE));
            context.waitTicks(20);
            LeftBehind.LOGGER.info("[order]    " + get(server, s -> LampHouse.current(s.overworld(), memory(s))));
            check(!get(server, s -> lit(s, p[4])), dir + ": only dust, and it doesn't reach");
            if (dir == Direction.NORTH) ask(context, server, "steve how does this work?", "Follow the line");
            server.runOnServer(s -> s.overworld().removeBlock(p[2], false));
            repeater(context, server, p);
            context.waitTicks(20);
            LeftBehind.LOGGER.info("[order]    " + get(server, s -> LampHouse.current(s.overworld(), memory(s))));
            check(get(server, s -> lit(s, p[4]) && lit(s, p[4].above())), dir + ": with the repeater the lamps are lit");
            check(get(server, s -> s.overworld().getBlockState(p[5]).getValue(TrapDoorBlock.OPEN)), dir + ": and the trapdoor is open");
            if (last) {
                stand(server, Vec3.atBottomCenterOf(p[6]), Vec3.atCenterOf(p[4]));
                context.waitTicks(20);
                hud(context, false);
                context.takeScreenshot("432_lit");
                hud(context, true);
                stand(server, Vec3.atBottomCenterOf(p[6].relative(dir, 2)), Vec3.atBottomCenterOf(p[6].relative(dir, -8)).add(0, 1.5, 0));
                boolean off = waits(context, server, 500, s -> !lit(s, p[4]));
                check(off, "the lever goes back by itself");
                context.waitTicks(8);
                hud(context, false);
                context.takeScreenshot("433_somebody_saw_it");
                hud(context, true);
                check(waits(context, server, 200, s -> memory(s).flag("st_machine_done") && lit(s, p[4])), "and on again, and that was it");
            }
            x += 30;
        }
    }

    /** By hand, looking the way the current should go. */
    private static void repeater(ClientGameTestContext context, TestServerContext server, BlockPos[] p) {
        Direction flow = get(server, s -> LampHouse.flow(memory(s)));
        stand(server, Vec3.atBottomCenterOf(p[6]), Vec3.atCenterOf(p[6].relative(flow, 3)));
        context.waitTicks(3);
        use(server, p[2].below(), Direction.UP, new ItemStack(Items.REPEATER));
    }

    /** For the line test: the same, quicker. */
    private static void solveLamps(ClientGameTestContext context, TestServerContext server) {
        BlockPos[] p = get(server, s -> LampHouse.parts(memory(s)));
        stand(server, Vec3.atBottomCenterOf(p[6]), Vec3.atCenterOf(p[2]).add(0, -0.5, 0));
        context.waitTicks(20);
        use(server, p[0].below(), Direction.UP, new ItemStack(Items.REDSTONE));
        use(server, p[1].below(), Direction.UP, new ItemStack(Items.REDSTONE));
        repeater(context, server, p);
        use(server, p[3], Direction.UP, ItemStack.EMPTY);
    }

    private static void box(ClientGameTestContext context, TestServerContext server) {
        BlockPos at = build(context, server, Structures.Kind.BOX, 360, Direction.EAST);
        BlockPos button = get(server, s -> Puzzles.boxButton(memory(s)));
        stand(server, Vec3.atBottomCenterOf(at).add(-6, 0, 0), Vec3.atCenterOf(at).add(0, 1, 0));
        context.waitTicks(30);
        hud(context, false);
        context.takeScreenshot("440_box");
        hud(context, true);
        stand(server, Vec3.atBottomCenterOf(button.below()).add(-1.5, 0, 0), Vec3.atCenterOf(button));
        context.waitTicks(20);
        press(context, server, button);
        check(waits(context, server, 260, s -> Puzzles.wanted() == 3), "one knock, and it knocks three times");
        // Two back: wrong.
        press(context, server, button);
        press(context, server, button);
        check(waits(context, server, 100, s -> Puzzles.wanted() == 0), "two back isn't three");
        Map<Integer, Integer> asked = new HashMap<>();
        for (int round = 0; round < 3; round++) {
            boolean listens = waits(context, server, 600, s -> Puzzles.wanted() > 0);
            int n = get(server, s -> Puzzles.wanted());
            check(listens, "round " + (round + 1) + ": it knocks " + n + " times and listens");
            asked.put(round, n);
            for (int i = 0; i < n; i++) press(context, server, button);
            if (round == 0) context.takeScreenshot("441_knocking");
            if (round < 2) check(waits(context, server, 100, s -> Puzzles.wanted() == 0), n + " back");
        }
        LeftBehind.LOGGER.info("[order] it asked for {}", asked);
        check(waits(context, server, 200, s -> memory(s).flag("st_box_done")), "three times right, and it opens");
        context.waitTicks(6);
        hud(context, false);
        context.takeScreenshot("442_open");
        hud(context, true);
        check(get(server, s -> s.overworld().getBlockState(at.offset(-2, 1, 0)).isAir()), "the front is gone");
        check(get(server, s -> memory(s).flag("herobrine_free") || memory(s).flags.toString().contains("free")), "and he's out");
    }
}
