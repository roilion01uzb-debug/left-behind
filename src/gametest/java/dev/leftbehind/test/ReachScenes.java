package dev.leftbehind.test;

import dev.leftbehind.LeftBehind;
import dev.leftbehind.client.face.FaceClient;
import dev.leftbehind.entity.OriginalSteve;
import dev.leftbehind.entity.Reach;
import dev.leftbehind.entity.SteveWork;
import dev.leftbehind.story.StoryDirector;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.animal.sheep.Sheep;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * His hands and his eyes (LB_QUICK=reach). He gets coal only when he can see it and get at it: not from under the floor, not
 * through a window, and what's on top of it has to come away first. And his eyes are on what he looks at, before his head is.
 * LB_REACH picks parts (h hands, b hilly ground, e eyes), or film: one picture per tick to FILM_DIR.
 */
final class ReachScenes {
    private static final List<String> WRONG = new ArrayList<>();
    private static final String STEVE = "@e[type=leftbehind:original_steve,limit=1]";
    /** The middle of the stone floor he works on. */
    private static BlockPos mid = BlockPos.ZERO;

    private ReachScenes() {}

    static void run(ClientGameTestContext context, TestServerContext server) {
        String only = System.getenv().getOrDefault("LB_REACH", "hbe");
        server.runCommand("gamemode creative @a");
        server.runCommand("leftbehind settings hunt false");
        server.runCommand("gamerule spawn_mobs false");
        server.runCommand("gamerule send_command_feedback false");
        server.runCommand("leftbehind summon");
        server.runCommand("leftbehind trust @p 60");
        server.runCommand("leftbehind sanity 90");
        server.runCommand("time set 1000");
        context.waitTicks(40);
        mid = server.computeOnServer(s -> me(s).blockPosition().offset(0, 6, 40));
        if (only.equals("film")) {
            film(context, server);
            return;
        }
        if (only.contains("h")) hands(context, server);
        if (only.contains("b")) bumps(context, server);
        if (only.contains("e")) eyes(context, server);
        HonestHands.report();
        if (HonestHands.broke < 4 && only.contains("h")) WRONG.add("he hardly broke anything: " + HonestHands.broke);
        WRONG.addAll(HonestHands.CHEATS);
        if (!WRONG.isEmpty()) throw new AssertionError(WRONG.size() + " wrong:\n" + String.join("\n", WRONG));
    }

    private static void check(boolean good, String what) {
        LeftBehind.LOGGER.info("[reach] {} {}", good ? "ok" : "WRONG", what);
        if (!good) WRONG.add(what);
    }

    private static ServerPlayer me(MinecraftServer s) {
        return s.getPlayerList().getPlayers().getFirst();
    }

    private static OriginalSteve steve(MinecraftServer s) {
        return StoryDirector.findSteve(s.overworld());
    }

    private static boolean waits(ClientGameTestContext context, TestServerContext server, int ticks, Predicate<MinecraftServer> what) {
        for (int t = 0; t < ticks; t += 2) {
            if (server.computeOnServer(what::test)) return true;
            context.waitTicks(2);
        }
        return false;
    }

    private static void put(MinecraftServer s, Block block, int x, int y, int z) {
        s.overworld().setBlock(mid.offset(x, y, z), block.defaultBlockState(), 3);
    }

    /** A clean floor of stone, five deep, he at its middle with an iron pickaxe, you a few steps behind him. */
    private static void floor(ClientGameTestContext context, TestServerContext server, ItemStack... more) {
        server.runOnServer(s -> {
            for (BlockPos p : BlockPos.betweenClosed(mid.offset(-12, -5, -12), mid.offset(12, 9, 12))) {
                s.overworld().setBlock(p, (p.getY() < mid.getY() ? Blocks.STONE : Blocks.AIR).defaultBlockState(), 2);
            }
            HonestHands.anew();
            OriginalSteve steve = steve(s);
            steve.work().cancel();
            steve.moves().reset();
            steve.getNavigation().stop();
            steve.work().take(st -> true, 9999);
            steve.work().give(new ItemStack(Items.IRON_PICKAXE));
            for (ItemStack st : more) steve.work().give(st);
            steve.teleportTo(mid.getX() + 0.5, mid.getY(), mid.getZ() + 0.5);
            me(s).teleportTo(mid.getX() + 0.5, mid.getY(), mid.getZ() - 4.5);
        });
        context.waitTicks(15);
    }

    private static void ask(TestServerContext server, Item item, int n, boolean craft) {
        server.runOnServer(s -> steve(s).work().ask(new SteveWork.Request(me(s).getUUID(), item, n, craft)));
    }

    private static boolean is(MinecraftServer s, Block block, int x, int y, int z) {
        return s.overworld().getBlockState(mid.offset(x, y, z)).is(block);
    }

    private static String doing(TestServerContext server) {
        return server.computeOnServer(s -> steve(s).blockPosition().subtract(mid).toShortString() + " " + steve(s).work().jobName() + " " + steve(s).moves().describe());
    }

    private static void hands(ClientGameTestContext context, TestServerContext server) {
        // Coal under the floor, with a little hollow beside it. Nobody could know it's there.
        floor(context, server);
        server.runOnServer(s -> {
            put(s, Blocks.COAL_ORE, 2, -2, 0);
            put(s, Blocks.AIR, 3, -2, 0);
        });
        ask(server, Items.COAL, 1, false);
        boolean went = waits(context, server, 240, s -> mid.offset(2, -2, 0).equals(steve(s).work().jobTarget()) || !is(s, Blocks.COAL_ORE, 2, -2, 0));
        check(!went, "coal he can't see, under the floor, is safe from him (" + doing(server) + ")");

        // Coal behind a window, close enough to touch if the window wasn't there.
        floor(context, server);
        server.runOnServer(s -> {
            for (int x = -3; x <= 3; x++) for (int y = 0; y < 3; y++) put(s, Blocks.GLASS, x, y, 2);
            put(s, Blocks.COAL_ORE, 0, 1, 3);
        });
        ask(server, Items.COAL, 1, false);
        boolean got = waits(context, server, 600, s -> !is(s, Blocks.COAL_ORE, 0, 1, 3));
        check(got, "coal behind a window: he gets it (" + doing(server) + ")");
        check(server.computeOnServer(s -> steve(s).getZ() > mid.getZ() + 2.9), "and he walked round the window for it (" + doing(server) + ")");
        check(server.computeOnServer(s -> is(s, Blocks.GLASS, 0, 1, 2)), "the window is still whole");
        context.takeScreenshot("reach_window");

        // Coal in the floor. While he walks up, a stone goes on top of it: that has to go first.
        floor(context, server);
        server.runOnServer(s -> put(s, Blocks.COAL_ORE, 0, -1, 7));
        ask(server, Items.COAL, 1, false);
        boolean on = waits(context, server, 200, s -> mid.offset(0, -1, 7).equals(steve(s).work().jobTarget()));
        check(on, "coal in the floor: he goes for it (" + doing(server) + ")");
        server.runOnServer(s -> {
            for (int x = -1; x <= 1; x++) for (int z = 6; z <= 8; z++) put(s, Blocks.STONE, x, 0, z);
        });
        boolean first = waits(context, server, 600, s -> !is(s, Blocks.STONE, 0, 0, 7) || !is(s, Blocks.STONE, 0, 0, 6) || !is(s, Blocks.COAL_ORE, 0, -1, 7));
        check(first && server.computeOnServer(s -> is(s, Blocks.COAL_ORE, 0, -1, 7)), "the stone that's in the way comes away first (" + doing(server) + ")");
        check(waits(context, server, 400, s -> !is(s, Blocks.COAL_ORE, 0, -1, 7)), "then the coal (" + doing(server) + ")");
        check(waits(context, server, 100, s -> steve(s).work().count(Items.COAL) > 0 || me(s).getInventory().contains(new ItemStack(Items.COAL))), "and he has it");

        // The same, but it's covered before you ask. He saw it, so he knows where it is.
        floor(context, server);
        server.runOnServer(s -> {
            for (int x = -2; x <= 2; x++) for (int y = 0; y < 3; y++) for (int z = 5; z < 8; z++) put(s, Blocks.STONE, x, y, z);
            put(s, Blocks.COAL_ORE, 0, 1, 5);
        });
        context.waitTicks(50);
        server.runOnServer(s -> {
            for (int x = -1; x <= 1; x++) for (int y = 0; y < 3; y++) put(s, Blocks.STONE, x, y, 4);
        });
        ask(server, Items.COAL, 1, false);
        check(waits(context, server, 500, s -> !is(s, Blocks.COAL_ORE, 0, 1, 5)), "coal he saw before it was covered: he remembers it (" + doing(server) + ")");

        // Round the corner of a wall. He goes and looks, instead of saying there isn't any.
        floor(context, server);
        server.runOnServer(s -> {
            for (int x = -4; x <= 4; x++) for (int y = 0; y < 5; y++) for (int z = 3; z < 6; z++) put(s, Blocks.STONE, x, y, z);
            put(s, Blocks.COAL_ORE, 0, 1, 5);
        });
        ask(server, Items.COAL, 1, false);
        check(waits(context, server, 1400, s -> !is(s, Blocks.COAL_ORE, 0, 1, 5)), "coal behind a wall: he goes and looks for it (" + doing(server) + ")");

        // High up in a wall.
        floor(context, server, new ItemStack(Items.COBBLESTONE, 16));
        server.runOnServer(s -> {
            for (int x = -3; x <= 3; x++) for (int y = 0; y < 9; y++) for (int z = 5; z < 8; z++) put(s, Blocks.STONE, x, y, z);
            put(s, Blocks.COAL_ORE, 0, 7, 5);
        });
        ask(server, Items.COAL, 1, false);
        check(waits(context, server, 900, s -> !is(s, Blocks.COAL_ORE, 0, 7, 5)), "coal high up in a wall: he climbs for it (" + doing(server) + ")");
        context.takeScreenshot("reach_high");

        // He's standing on the coal, and there's nothing under it. He gets it without going down with it.
        floor(context, server);
        server.runOnServer(s -> {
            for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) for (int y = -5; y <= -2; y++) put(s, Blocks.AIR, x, y, z);
            put(s, Blocks.COAL_ORE, 0, -1, 0);
        });
        ask(server, Items.COAL, 1, false);
        check(waits(context, server, 600, s -> !is(s, Blocks.COAL_ORE, 0, -1, 0)), "coal under his own feet, over a drop: he gets it (" + doing(server) + ")");
        context.waitTicks(30);
        check(server.computeOnServer(s -> steve(s).getY() > mid.getY() - 2 && steve(s).getHealth() >= steve(s).getMaxHealth()),
                "and he's still up here in one piece (" + doing(server) + ")");

        // You ask in the middle of a conversation. He says yes, and goes.
        floor(context, server);
        server.runOnServer(s -> {
            put(s, Blocks.COAL_ORE, 0, 0, 7);
            steve(s).startTalking(me(s));
        });
        context.waitTicks(10);
        ask(server, Items.COAL, 1, false);
        check(waits(context, server, 110, s -> steve(s).getZ() > mid.getZ() + 1.5), "asked while you talk: he's on his way within a few seconds (" + doing(server) + ")");
        waits(context, server, 300, s -> !is(s, Blocks.COAL_ORE, 0, 0, 7));

        // Up from a ledge, with nothing in front of him: he can't hang a step in the air.
        floor(context, server, new ItemStack(Items.COBBLESTONE, 32));
        server.runOnServer(s -> {
            for (int x = -6; x <= 6; x++) for (int z = -6; z <= 9; z++) for (int y = 0; y < 3; y++) put(s, z <= 0 ? Blocks.STONE : Blocks.AIR, x, y, z);
            for (int x = -1; x <= 1; x++) for (int y = 5; y <= 7; y++) put(s, Blocks.STONE, x, y, 4);
            put(s, Blocks.COAL_ORE, 0, 8, 4);
            steve(s).teleportTo(mid.getX() + 0.5, mid.getY() + 3, mid.getZ() + 0.5);
            me(s).teleportTo(mid.getX() + 0.5, mid.getY() + 3, mid.getZ() - 4.5);
            HonestHands.anew();
        });
        context.waitTicks(10);
        ask(server, Items.COAL, 1, false);
        check(waits(context, server, 900, s -> !is(s, Blocks.COAL_ORE, 0, 8, 4)), "coal above a ledge: he builds his way up to it (" + doing(server) + ")");

        // His table is behind the window.
        floor(context, server, new ItemStack(Items.OAK_PLANKS, 6), new ItemStack(Items.STICK, 4), new ItemStack(Items.COBBLESTONE, 6));
        server.runOnServer(s -> {
            for (int x = -3; x <= 3; x++) for (int y = 0; y < 3; y++) put(s, Blocks.GLASS, x, y, 2);
            put(s, Blocks.CRAFTING_TABLE, 0, 0, 3);
        });
        ask(server, Items.STONE_SWORD, 1, true);
        boolean made = waits(context, server, 600, s -> steve(s).work().count(Items.STONE_SWORD) > 0);
        check(made, "a sword from the table behind the window (" + doing(server) + ")");
        check(server.computeOnServer(s -> Reach.touches(s.overworld(), steve(s), mid.offset(0, 0, 3), Reach.ARM)), "and he stood at the table for it (" + doing(server) + ")");
    }

    /** Real ground isn't flat: his table is somewhere among little hills, and he has to get his hands on it. */
    private static void bumps(ClientGameTestContext context, TestServerContext server) {
        List<Integer> took = new ArrayList<>();
        for (int i = 0; i < 28; i++) {
            java.util.Random random = new java.util.Random(4200 + i);
            floor(context, server, new ItemStack(Items.OAK_PLANKS, 6), new ItemStack(Items.STICK, 4), new ItemStack(Items.COBBLESTONE, 6));
            // Every other one is of something he won't dig through.
            boolean his = i % 2 == 0;
            double a = random.nextDouble() * 7, b = random.nextDouble() * 7, c = 0.45 + random.nextDouble() * 0.5;
            int tx = (random.nextBoolean() ? 1 : -1) * (3 + random.nextInt(5)), tz = (random.nextBoolean() ? 1 : -1) * (3 + random.nextInt(5));
            BlockPos table = server.computeOnServer(s -> {
                BlockPos at = null;
                for (int x = -12; x <= 12; x++) for (int z = -12; z <= 12; z++) {
                    int h = (int) Math.round(1.6 + 1.7 * Math.sin(x * c + a) + 1.4 * Math.cos(z * c * 1.2 + b) + (random.nextDouble() - 0.5) * 1.3);
                    h = Math.max(0, Math.min(5, h));
                    for (int y = 0; y < h; y++) put(s, !his ? Blocks.OAK_PLANKS : y == h - 1 ? Blocks.GRASS_BLOCK : Blocks.DIRT, x, y, z);
                    if (x == tx && z == tz) {
                        put(s, Blocks.CRAFTING_TABLE, x, h, z);
                        at = mid.offset(x, h, z);
                    }
                    if (x == 0 && z == 0) steve(s).teleportTo(mid.getX() + 0.5, mid.getY() + h, mid.getZ() + 0.5);
                    if (x == 0 && z == -4) me(s).teleportTo(mid.getX() + 0.5, mid.getY() + h, mid.getZ() - 3.5);
                }
                HonestHands.anew();
                me(s).getInventory().clearContent();
                return at;
            });
            context.waitTicks(10);
            ask(server, Items.STONE_SWORD, 1, true);
            int t = 0;
            for (; t < 700 && server.computeOnServer(s -> steve(s).work().count(Items.STONE_SWORD) == 0
                    && !me(s).getInventory().contains(new ItemStack(Items.STONE_SWORD))); t += 5) context.waitTicks(5);
            took.add(t);
            LeftBehind.LOGGER.info("[reach] hills {}: {} ticks, table at {}, he's at {}", i, t, table.subtract(mid).toShortString(), doing(server));
            if (t > 300) context.takeScreenshot("reach_hills_" + i);
        }
        check(took.stream().allMatch(t -> t < 400), "a table among little hills: he gets to it every time, in " + took + " ticks");
    }

    /** What his eyes and head do, tick by tick. */
    private record Seen(int looks, boolean low, float head) {}

    private static Seen seen(ClientGameTestContext context) {
        return context.computeOnClient(c -> {
            OriginalSteve steve = c.level.getEntitiesOfClass(OriginalSteve.class, c.player.getBoundingBox().inflate(16)).getFirst();
            var face = FaceClient.face(steve.getId());
            double dx = c.player.getX() - steve.getX(), dz = c.player.getZ() - steve.getZ();
            float to = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90.0F;
            return new Seen(face.looks(), face.looksDown(), Mth.wrapDegrees(to - steve.yHeadRot));
        });
    }

    private static void around(TestServerContext server, double angle, double distance) {
        double a = Math.toRadians(angle);
        server.runOnServer(s -> {
            OriginalSteve st = steve(s);
            double x = st.getX() - Math.sin(a) * distance, z = st.getZ() + Math.cos(a) * distance;
            double yaw = Math.toDegrees(Math.atan2(st.getZ() - z, st.getX() - x)) - 90;
            me(s).teleportTo(s.overworld(), x, st.getY(), z, java.util.Set.of(), (float) yaw, 0f, false);
        });
    }

    private static void eyes(ClientGameTestContext context, TestServerContext server) {
        floor(context, server);
        server.runOnServer(s -> steve(s).orderStay());
        // In conversation he keeps looking at you, wherever you go.
        server.runOnServer(s -> steve(s).startTalking(me(s)));
        around(server, 0, 3);
        context.waitTicks(40);
        for (int side : new int[] {80, -80}) {
            around(server, 0, 3);
            server.runOnServer(s -> steve(s).startTalking(me(s)));
            context.waitTicks(50);
            around(server, side, 3);
            int first = -1, right = side > 0 ? -1 : 1;
            float headThen = 0;
            StringBuilder log = new StringBuilder();
            int back = -1;
            for (int t = 0; t < 60; t++) {
                context.waitTicks(1);
                Seen now = seen(context);
                if (t < 30) log.append(now.looks()).append('/').append(Math.round(now.head())).append(' ');
                if (first < 0 && now.looks() == right) {
                    first = t;
                    headThen = Math.abs(now.head());
                }
                if (first >= 0 && back < 0 && now.looks() == 0) back = t;
            }
            check(first >= 0 && first < 10 && headThen > 15, "you step to his " + (side > 0 ? "right" : "left") + ": eyes first (after " + first + " ticks, head still "
                    + Math.round(headThen) + " degrees off) " + log);
            check(back > first && back - first < 30, "and they're straight again when his head is there (after " + back + ")");
        }
        // Not a stare, and not shifty either: over a minute with you he looks aside a few times, briefly.
        around(server, 0, 3);
        context.waitTicks(40);
        int aside = 0, times = 0, last = 0, hops = 0;
        for (int t = 0; t < 1200; t++) {
            if (t % 200 == 0) server.runOnServer(s -> steve(s).startTalking(me(s)));
            context.waitTicks(1);
            int l = seen(context).looks();
            if (l != 0) aside++;
            if (l != last) hops++;
            if (l != 0 && last == 0) times++;
            last = l;
        }
        check(times >= 2 && times <= 14 && aside < 300, "a minute face to face: he looks aside " + times + " times, " + aside + " of 1200 ticks, " + hops + " hops");
        server.runOnServer(s -> {
            steve(s).stopTalking();
            steve(s).orderNothing();
        });
        // At work his eyes and head are on the block.
        floor(context, server);
        server.runOnServer(s -> {
            put(s, Blocks.STONE, 0, 0, 3);
            put(s, Blocks.COAL_ORE, 0, 1, 3);
        });
        ask(server, Items.COAL, 1, false);
        boolean on = waits(context, server, 200, s -> mid.offset(0, 1, 3).equals(steve(s).work().jobTarget()) && steve(s).eyesOn() != null
                && steve(s).eyesOn().distanceToSqr(Vec3.atCenterOf(mid.offset(0, 1, 3))) < 0.5);
        check(on, "his eyes are on the coal he's breaking (" + doing(server) + ")");
    }

    // ---- the film ------------------------------------------------------------------------------------

    private static void film(ClientGameTestContext context, TestServerContext server) {
        FaceScenes.set(context, server);
        floor(context, server);
        server.runOnServer(s -> {
            for (BlockPos p : BlockPos.betweenClosed(mid.offset(-12, -1, -12), mid.offset(12, -1, 12))) s.overworld().setBlock(p, Blocks.GRASS_BLOCK.defaultBlockState(), 2);
            steve(s).orderStay();
            steve(s).startTalking(me(s));
        });
        // You walk round him.
        around(server, 0, 2.3);
        context.waitTicks(40);
        FaceScenes.roll(context, 30);
        for (int t = 0; t < 150; t++) {
            double a = Math.sin(t / 150.0 * Math.PI * 2) * 75;
            around(server, a, 2.3);
            FaceScenes.roll(context, 1);
        }
        FaceScenes.roll(context, 20);
        // You're suddenly somewhere else.
        for (int a : new int[] {60, -50, 0}) {
            around(server, a, 2.3);
            FaceScenes.roll(context, 45);
        }
        // A sheep comes by, and he has nothing to do.
        server.runOnServer(s -> steve(s).stopTalking());
        around(server, 0, 4.2);
        // It walks past between the two of you.
        server.runOnServer(s -> {
            var sheep = net.minecraft.world.entity.EntityTypes.SHEEP.create(s.overworld(), net.minecraft.world.entity.EntitySpawnReason.COMMAND);
            sheep.setNoAi(true);
            pass(s, sheep, 0);
            s.overworld().addFreshEntity(sheep);
        });
        for (int t = 0; t < 110; t++) {
            int at = t;
            server.runOnServer(s -> s.overworld().getEntitiesOfClass(Sheep.class, new AABB(mid).inflate(30)).forEach(sheep -> pass(s, sheep, at / 110.0)));
            FaceScenes.roll(context, 1);
        }
        server.runOnServer(s -> s.overworld().getEntitiesOfClass(Sheep.class, new AABB(mid).inflate(30)).forEach(net.minecraft.world.entity.Entity::discard));
        // Coal with a stone on top of it.
        server.runOnServer(s -> {
            steve(s).orderNothing();
            steve(s).stopTalking();
        });
        floor(context, server);
        server.runOnServer(s -> {
            for (int x = -2; x <= 2; x++) for (int y = 0; y < 3; y++) for (int z = 5; z < 8; z++) put(s, Blocks.STONE, x, y, z);
            put(s, Blocks.COAL_ORE, 0, 1, 5);
            me(s).teleportTo(s.overworld(), mid.getX() + 5.6, mid.getY(), mid.getZ() - 0.2, java.util.Set.of(), 63f, 6f, false);
            steve(s).teleportTo(mid.getX() + 0.5, mid.getY(), mid.getZ() + 0.5);
        });
        // He has seen it. Then it's covered, and then you ask.
        FaceScenes.roll(context, 50);
        server.runOnServer(s -> {
            for (int x = -1; x <= 1; x++) for (int y = 0; y < 3; y++) put(s, Blocks.STONE, x, y, 4);
        });
        FaceScenes.roll(context, 20);
        ask(server, Items.COAL, 1, false);
        for (int t = 0; t < 200 && server.computeOnServer(s -> is(s, Blocks.COAL_ORE, 0, 1, 5)); t++) FaceScenes.listen(context, 1);
        FaceScenes.listen(context, 70);
        context.waitTicks(10);
        FaceScenes.save();
    }

    /** How far along its way past him the sheep is: from 0 to 1, two blocks in front of him. */
    private static void pass(MinecraftServer s, net.minecraft.world.entity.LivingEntity sheep, double way) {
        OriginalSteve st = steve(s);
        Vec3 to = me(s).position().subtract(st.position()).multiply(1, 0, 1).normalize();
        Vec3 side = new Vec3(-to.z, 0, to.x);
        Vec3 at = st.position().add(to.scale(1.7)).add(side.scale(4.5 - way * 9));
        float yaw = (float) Math.toDegrees(Math.atan2(side.x, -side.z));
        sheep.snapTo(at.x, st.getY(), at.z, yaw, 0);
        sheep.yBodyRot = yaw;
        sheep.yHeadRot = yaw;
    }
}
