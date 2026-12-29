package dev.leftbehind.test;

import dev.leftbehind.entity.Herobrine;
import dev.leftbehind.memory.SteveMemory;
import dev.leftbehind.story.Show;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * LB_QUICK=show: {@code /leftbehind show}, typed by a player in survival. Every part comes on in order and does what its
 * name says, nothing hurts, and afterwards he is gone and everything is as it was. SHOW_PART=a or b plays only the first
 * or second half (the rest is skipped with {@code next}); b also stops one in the middle and asks for things that can't be.
 * SHOW_ONLY=storm,sky plays just those, each by its name. With LB_IRIS and DREAD_SHADER set, the same with a shader pack on
 * (slow without a graphics card: choose a few with SHOW_ONLY, and set SDL_VIDEO_FORCE_EGL=1 under xvfb).
 */
final class ShowScenes {
    private static final Logger LOG = LoggerFactory.getLogger("ShowTest");

    private ShowScenes() {}

    private static ServerPlayer me(MinecraftServer s) {
        return s.getPlayerList().getPlayers().get(0);
    }

    private static List<Herobrine> him(MinecraftServer s) {
        return me(s).level().getEntitiesOfClass(Herobrine.class, me(s).getBoundingBox().inflate(80), Herobrine::performing);
    }

    /** When to look, counted from the moment his command runs, or from the beginning of the part. */
    private static final Map<String, int[]> LOOK = Map.ofEntries(
            Map.entry("ghost", new int[] {30, 80, 110}), Map.entry("leave", new int[] {24, 30}), Map.entry("through", new int[] {44, 53, 56, 58, 60, 62, 66, 80}),
            Map.entry("back", new int[] {26, 40, 92, 124, 137, 146, 158, 172, 187, 196, 199, 204, 212}), Map.entry("eyes", new int[] {60, 130, 200, 266, 270, 274, 278, 282, 286}), Map.entry("giant", new int[] {6, 20, 36, 52, 62, 70, 80, 110, 200}), Map.entry("freeze", new int[] {5, 14, 40, 80, 130, 174}), Map.entry("real", new int[] {20, 95, 145}),
            Map.entry("shadow", new int[] {45}), Map.entry("rift", new int[] {14, 24, 58}), Map.entry("walk", new int[] {40, 100, 146}),
            Map.entry("strike", new int[] {-8, 10, 14, 16, 29, 31, 45}), Map.entry("crack", new int[] {-6, 10, 28, 45}), Map.entry("storm", new int[] {20, 45, 70}),
            Map.entry("lights", new int[] {-20, 10, 70}), Map.entry("dark", new int[] {15}), Map.entry("lift", new int[] {25}), Map.entry("come", new int[] {6, 20}),
            Map.entry("behind", new int[] {8, 40}), Map.entry("turn", new int[] {6, 20}), Map.entry("copies", new int[] {26, 60}), Map.entry("silence", new int[] {30, 75, 120}),
            Map.entry("night", new int[] {12, 45, 100}), Map.entry("glass", new int[] {18, 40}), Map.entry("double", new int[] {25}), Map.entry("sky", new int[] {30, 80}),
            Map.entry("presence", new int[] {60, 100}), Map.entry("stare", new int[] {40, 60, 90, 110, 128, 150}), Map.entry("shatter", new int[] {15, 30, 90}));

    static void run(ClientGameTestContext context, TestServerContext server) {
        String shader = System.getenv("DREAD_SHADER");
        if (shader != null) DreadScenes.shaders(context, shader);
        String half = System.getenv("SHOW_PART") == null ? "ab" : System.getenv("SHOW_PART");
        String tag = shader != null ? "iris_" : "";
        server.runCommand("gamerule spawn_monsters false");
        server.runCommand("gamerule advance_time true");
        server.runCommand("weather clear");
        server.runCommand("time set 13400");
        // Typed by the player, as an operator (a test world has no cheats).
        server.runOnServer(s -> s.getPlayerList().op(me(s).nameAndId()));
        server.runCommand("gamemode survival @a");
        server.runCommand("gamerule send_command_feedback false");
        server.runCommand("leftbehind settings hunt false");
        context.runOnClient(c -> c.getWindow().setWindowed(shader != null ? 854 : 1280, shader != null ? 480 : 720));
        context.waitTicks(60);
        String[] trees = {"spruce", "dark_oak", "pine"};
        int[][] at = {{-12, 14}, {-9, 22}, {11, 20}, {14, 12}, {4, 28}, {-4, 30}, {-16, 6}, {17, 24}};
        for (int i = 0; i < at.length; i++) server.runCommand("execute at @p run place feature minecraft:" + trees[i % 3] + " ~" + at[i][0] + " ~ ~" + at[i][1]);
        server.runCommand("execute as @p at @s run tp @s ~ ~ ~ 0 0");
        context.waitTicks(20);

        context.runOnClient(c -> c.gui.hud.getChat().clearMessages(true));

        Vec3 start = server.computeOnServer(s -> me(s).position());
        long day = server.computeOnServer(s -> SteveMemory.get(s).counter("herobrine_day"));
        List<String> names = Show.names();
        int middle = names.indexOf("dark");
        String only = System.getenv("SHOW_ONLY");
        if (only != null) {
            for (String name : only.split(",")) {
                say(context, "leftbehind show " + name);
                part(context, server, tag, String.format("%02d_%s", names.indexOf(name) + 1, name), name);
                say(context, "leftbehind show stop");
            }
            context.waitTicks(40);
            after(context, server, "a few of them");
            LOG.info("SHOW done");
            return;
        }
        say(context, "leftbehind show");
        context.waitTicks(3);
        shot(context, tag + "00_start");
        for (int i = 0; i < names.size(); i++) {
            String name = names.get(i);
            boolean watch = half.contains(i < middle ? "a" : "b");
            for (int guard = 0; guard < 400 && !name.equals(server.computeOnServer(s -> Show.playing())); guard++) context.waitTicks(1);
            String on = server.computeOnServer(s -> Show.playing());
            if (!name.equals(on)) throw new AssertionError("Expected " + name + ", but " + on + " is on");
            if (!watch) {
                say(context, "leftbehind show next");
                context.waitTicks(3);
                continue;
            }
            part(context, server, tag, String.format("%02d_%s", i + 1, name), name);
            // These throw you, and nobody puts you back: you walk.
            if (List.of("through", "back", "giant", "freeze").contains(name)) {
                for (int guard = 0; guard < 400 && name.equals(server.computeOnServer(s -> Show.playing())); guard++) context.waitTicks(1);
                server.runCommand("tp @p " + start.x + " " + start.y + " " + start.z + " 0 0");
            }
        }
        for (int guard = 0; guard < 400 && server.computeOnServer(s -> Show.playing()) != null; guard++) context.waitTicks(1);
        context.waitTicks(40);
        after(context, server, "the whole show");
        double moved = server.computeOnServer(s -> me(s).position().distanceTo(start));
        long dayNow = server.computeOnServer(s -> SteveMemory.get(s).counter("herobrine_day"));
        LOG.info("SHOW ended, {} blocks from where it began, his day {} (was {})", moved, dayNow, day);
        if (moved > 3) throw new AssertionError("You ended up " + moved + " blocks away");
        if (dayNow != day) throw new AssertionError("The story counted it as a visit");
        if (half.contains("b")) controls(context, server, tag);
        LOG.info("SHOW done");
    }

    private static void part(ClientGameTestContext context, TestServerContext server, String tag, String file, String name) {
        for (int guard = 0; guard < 100 && server.computeOnServer(s -> Show.age()) < 1; guard++) context.waitTicks(1);
        int from = Math.max(0, server.computeOnServer(s -> Show.runsAt()));
        boolean command = from > 0;
        int n = 0;
        for (int mark : LOOK.get(name)) {
            for (int guard = 0; guard < 400; guard++) {
                int age = server.computeOnServer(s -> name.equals(Show.playing()) ? Show.age() : 9999);
                if (age >= from + mark) break;
                // Do what the hints say.
                if (name.equals("behind") && age == from + 14) server.runCommand("execute as @p at @s run tp @s ~ ~ ~ ~180 0");
                if (name.equals("storm") && age == from + 4) server.runCommand("execute as @p at @s run tp @s ~ ~ ~ ~ -18");
                // You turn round, and round again, and round again.
                if (name.equals("back") && (age >= 134 && age < 140 || age >= 154 && age < 160 || age >= 184 && age < 190)) server.runCommand("execute as @p at @s run tp @s ~ ~ ~ ~30 0");
                if (name.equals("back") && age == 193) server.runCommand("execute as @p at @s anchored eyes run tp @s ~ ~ ~ facing entity @e[type=leftbehind:herobrine,limit=1] eyes");
                // The first one where you stand, then out of the way.
                if (name.equals("strike") && age == from + 19) server.runCommand("execute as @p at @s run tp @s ^ ^ ^-4");
                if (name.equals("sky") && age == 6) server.runCommand("execute as @p at @s run tp @s ~ ~ ~ ~ -20");
                context.waitTicks(1);
            }
            shot(context, tag + file + "_" + n++);
            if (name.equals("back") && (n == 2 || n == 3)) {
                boolean hidden = n == 2;
                if (!context.computeOnClient(c -> hidden ? dev.dread.client.Behind.hides(theirs(c)) : dev.dread.client.Behind.there())) throw new AssertionError(hidden ? "He is still to be seen" : "He isn't behind you");
            }
            if (command && mark > 5 && n == (LOOK.get(name)[0] < 0 ? 2 : 1)) check(context, server, name);
        }
        if (name.equals("storm") || name.equals("sky")) {
            for (int guard = 0; guard < 400 && System.getenv("SHOW_ONLY") == null && name.equals(server.computeOnServer(s -> Show.playing())); guard++) context.waitTicks(1);
            server.runCommand("execute as @p at @s run tp @s ~ ~ ~ ~ 0");
        }
        if (name.equals("strike")) server.runCommand("execute as @p at @s run tp @s ^ ^ ^4"); // and back, for what comes next
        if (name.equals("night")) {
            // By now it has got there, whatever has been going on before.
            long hour = context.computeOnClient(c -> Math.floorMod(c.level.getOverworldClockTime(), 24000L));
            LOG.info("SHOW night: the sky says {}", hour);
            if (Math.abs(hour - 18000) > 200) throw new AssertionError("It isn't midnight: " + hour);
        }
        float health = server.computeOnServer(s -> me(s).getHealth());
        int count = server.computeOnServer(s -> him(s).size());
        LOG.info("SHOW {}: health {}, {} of him", name, health, count);
        if (health < 20) throw new AssertionError(name + " hurt you: " + health);
        if (count > 1) throw new AssertionError(name + ": " + count + " of him");
    }

    private static void check(ClientGameTestContext context, TestServerContext server, String name) {
        String wrong = context.computeOnClient(c -> switch (name) {
            case "lights" -> torches(c) == 0 ? "" : torches(c) + " torches still burn";
            case "lift" -> c.player.hasEffect(MobEffects.LEVITATION) ? "" : "no levitation";
            case "dark" -> c.player.hasEffect(MobEffects.BLINDNESS) ? "" : "no blindness";
            case "copies" -> dev.dread.client.Copies.count() == 3 ? "" : dev.dread.client.Copies.count() + " copies";
            case "silence" -> dev.dread.client.Hush.silent() ? "" : "not silent";
            case "night" -> dev.dread.client.Midnight.active() ? "" : "no midnight";
            case "storm" -> dev.dread.client.SkyEyes.active() ? "" : "nobody in the sky";
            case "giant" -> dev.dread.client.Giants.size(theirs(c), 1.0F) > 1.0F ? "" : "he hasn't grown";
            case "freeze" -> dev.dread.client.Still.active() ? "" : "time goes on";
            case "crack" -> dev.dread.client.Cracks.count() > 0 ? "" : "the ground didn't split";
            default -> "";
        });
        if (name.equals("come") && server.computeOnServer(s -> me(s).distanceTo(him(s).get(0))) > 6.5) wrong = "you weren't brought to him";
        if (name.equals("behind") && server.computeOnServer(s -> him(s).get(0).position().subtract(me(s).position()).dot(me(s).getViewVector(1))) > -2) wrong = "he isn't behind you";
        LOG.info("SHOW {} does what it says: {}", name, wrong.isEmpty() ? "yes" : wrong);
        if (!wrong.isEmpty()) throw new AssertionError(name + ": " + wrong);
    }

    private static int theirs(Minecraft c) {
        for (var e : c.level.entitiesForRendering()) if (e instanceof Herobrine) return e.getId();
        return -1;
    }

    private static int torches(Minecraft c) {
        int n = 0;
        for (BlockPos pos : BlockPos.betweenClosed(c.player.blockPosition().offset(-12, -4, -12), c.player.blockPosition().offset(12, 4, 12))) if (c.level.getBlockState(pos).is(Blocks.TORCH)) n++;
        return n;
    }

    /** Nothing of it is left. */
    private static void after(ClientGameTestContext context, TestServerContext server, String what) {
        int left = server.computeOnServer(s -> him(s).size());
        float health = server.computeOnServer(s -> me(s).getHealth());
        String still = context.computeOnClient(c -> (c.player.hasEffect(MobEffects.LEVITATION) ? "lifted " : "") + (c.player.hasEffect(MobEffects.BLINDNESS) ? "blind " : "")
                + (dev.dread.client.Copies.count() > 0 ? "copies " : "") + (dev.dread.client.Hush.silent() ? "silent " : "") + (dev.dread.client.Midnight.active() ? "midnight " : "")
                + (dev.dread.client.Stare.active() ? "stare " : "") + (dev.dread.client.Still.active() || !c.level.tickRateManager().runsNormally() ? "stopped " : "")
                + (dev.dread.client.Watchers.count() > 0 ? "watched " : "") + (dev.dread.client.Waves.count() > 0 ? "waves " : "") + (dev.dread.client.Giants.size(theirs(c), 1.0F) > 1.0F ? "giant " : "") + (torches(c) > 0 ? "torches " : ""));
        long sky = context.computeOnClient(c -> c.level.getOverworldClockTime()), clock = server.computeOnServer(s -> s.overworld().getOverworldClockTime());
        if (Math.abs(sky - clock) > 40) still += "the sky says " + sky + " instead of " + clock;
        LOG.info("SHOW after {}: {} of him, health {}, still: {}", what, left, health, still.isEmpty() ? "nothing" : still);
        if (left > 0 || health < 20 || !still.isEmpty()) throw new AssertionError("After " + what + ": " + left + " of him, health " + health + ", still " + still);
    }

    private static void controls(ClientGameTestContext context, TestServerContext server, String tag) {
        // Only one, then stopped with bolts still on their way: they don't hit anybody.
        say(context, "leftbehind show storm");
        for (int guard = 0; guard < 300 && !(server.computeOnServer(s -> Show.runsAt() > 0 && Show.age() > Show.runsAt() + 25)); guard++) context.waitTicks(1);
        say(context, "leftbehind show stop");
        context.waitTicks(4);
        if (server.computeOnServer(s -> Show.playing()) != null) throw new AssertionError("It didn't stop");
        context.waitTicks(130);
        after(context, server, "stopping the storm");

        // He can't be hit away while he's acting.
        say(context, "leftbehind show shadow");
        context.waitTicks(30);
        server.runOnServer(s -> him(s).get(0).hurtServer(me(s).level(), me(s).damageSources().playerAttack(me(s)), 5F));
        context.waitTicks(5);
        if (server.computeOnServer(s -> him(s).get(0).gone())) throw new AssertionError("One hit and he was gone");
        say(context, "leftbehind show next");
        context.waitTicks(40);
        after(context, server, "skipping the only one");

        // A box with no room in it, and a name there isn't.
        server.runCommand("execute at @p run fill ~-1 ~-1 ~-1 ~1 ~2 ~1 minecraft:stone hollow");
        context.waitTicks(5);
        String room = server.computeOnServer(s -> Show.start(me(s), null)), name = server.computeOnServer(s -> Show.start(me(s), "bogus"));
        LOG.info("SHOW in a box: {} / bogus: {}", room, name);
        if (room == null || name == null) throw new AssertionError("It should have refused: " + room + ", " + name);
        server.runCommand("execute at @p run fill ~-1 ~ ~-1 ~1 ~2 ~1 minecraft:air");
        context.waitTicks(5);
        shot(context, tag + "99_refused");
    }

    private static void say(ClientGameTestContext context, String command) {
        context.runOnClient(c -> c.player.connection.sendCommand(command));
        context.waitTicks(2);
    }

    private static void shot(ClientGameTestContext context, String name) {
        context.takeScreenshot(TestScreenshotOptions.of(name));
    }
}
