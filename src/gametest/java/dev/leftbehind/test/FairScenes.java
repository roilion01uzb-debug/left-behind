package dev.leftbehind.test;

import dev.dread.api.Command;
import dev.dread.api.Dread;
import dev.dread.api.Form;
import dev.leftbehind.LeftBehind;
import dev.leftbehind.entity.Herobrine;
import dev.leftbehind.story.Notice;
import dev.leftbehind.story.StoryDirector;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;

/**
 * What he may do to you, and what has to happen first (LB_QUICK=fair): his eyes only have you if you look into them
 * yourself, the first time he lets you live and goes, what he writes never kills, and you are told when he's near.
 */
final class FairScenes {
    private static final List<String> WRONG = new ArrayList<>();

    private FairScenes() {}

    private static void check(boolean good, String what) {
        LeftBehind.LOGGER.info("[fair] {} {}", good ? "ok" : "WRONG", what);
        if (!good) WRONG.add(what);
    }

    private static ServerPlayer me(MinecraftServer s) {
        return s.getPlayerList().getPlayers().getFirst();
    }

    private static <T> T get(TestServerContext server, Function<MinecraftServer, T> what) {
        return server.computeOnServer(what::apply);
    }

    private static Herobrine him(MinecraftServer s) {
        for (var e : s.overworld().getAllEntities()) if (e instanceof Herobrine h && h.isAlive() && !h.gone()) return h;
        return null;
    }

    private static float health(TestServerContext server) {
        return get(server, s -> me(s).getHealth());
    }

    private static boolean hunting(TestServerContext server) {
        return get(server, s -> him(s) != null && him(s).isHunting());
    }

    /** What stands above the hotbar. */
    private static String words(ClientGameTestContext context) {
        return context.computeOnClient(c -> {
            try {
                var said = net.minecraft.client.gui.Hud.class.getDeclaredField("overlayMessageString");
                var time = net.minecraft.client.gui.Hud.class.getDeclaredField("overlayMessageTime");
                said.setAccessible(true);
                time.setAccessible(true);
                return time.getInt(c.gui.hud) > 0 && said.get(c.gui.hud) instanceof Component text ? text.getString() : "";
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });
    }

    /** The angle between where you look and his face, and how far off he is. */
    private static double[] toHim(TestServerContext server) {
        return get(server, s -> {
            Herobrine h = him(s);
            if (h == null) return new double[] {-1, -1};
            var to = h.getEyePosition().subtract(me(s).getEyePosition());
            return new double[] {Math.toDegrees(Math.acos(Math.clamp(to.normalize().dot(me(s).getViewVector(1f)), -1, 1))), to.length()};
        });
    }

    private static void faceHim(TestServerContext server) {
        server.runCommand("execute as @p at @s run tp @s ~ ~ ~ facing entity @e[type=leftbehind:herobrine,limit=1,sort=nearest] eyes");
    }

    /** He stands 24 blocks behind you, and it is time. */
    private static void hunt(ClientGameTestContext context, TestServerContext server) {
        server.runCommand("kill @e[type=leftbehind:herobrine]");
        context.waitTicks(25);
        server.runCommand("tp @p 0.5 ~ 0.5 0 0");
        server.runCommand("effect clear @a");
        server.runOnServer(s -> {
            me(s).setHealth(20f);
            me(s).getFoodData().setFoodLevel(17); // nothing heals in between
        });
        context.waitTicks(10);
        server.runOnServer(s -> {
            Herobrine h = new Herobrine(dev.leftbehind.registry.ModEntities.HEROBRINE, s.overworld());
            h.snapTo(me(s).getX() + 6, me(s).getY(), me(s).getZ() - 23, 0f, 0f);
            s.overworld().addFreshEntity(h);
            h.setForm(Form.REAL);
            h.startHunt(s.overworld(), me(s));
        });
        context.waitTicks(3);
    }

    private static boolean stares(ClientGameTestContext context) {
        return context.computeOnClient(c -> dev.dread.client.Stare.active());
    }

    static void run(ClientGameTestContext context, TestServerContext server) {
        server.runCommand("gamemode survival @a");
        server.runCommand("gamerule spawn_mobs false");
        server.runCommand("gamerule natural_health_regeneration false");
        server.runCommand("leftbehind act 3");
        server.runCommand("leftbehind settings hunt false");
        server.runCommand("time set 14000");
        server.runCommand("weather clear");
        context.waitTicks(240); // the act card

        // FAIR_PART: l for his eyes, w for the warning, c for his commands. All together take six minutes.
        String part = System.getenv().getOrDefault("FAIR_PART", "lcw");
        if (part.contains("c")) commands(context, server);
        if (part.contains("w")) warned(context, server);
        if (part.contains("l")) looks(context, server); // last: it ends with you dead
        if (!WRONG.isEmpty()) throw new AssertionError("Not fair yet: " + String.join("; ", WRONG));
    }

    private static void looks(ClientGameTestContext context, TestServerContext server) {
        // You're only walking along at night. He steps into the corner of your eye; you never look at him.
        hunt(context, server);
        double[] at = toHim(server);
        check(at[1] > 3 && at[1] < 13 && at[0] > 20 && at[0] < 60, "he stands near, on your screen, and not where you're looking: " + Math.round(at[0]) + " degrees, " + Math.round(at[1]) + " blocks");
        check(stares(context), "the stare has begun");
        float yaw = context.computeOnClient(c -> c.player.getYRot());
        context.waitTicks(12);
        context.takeScreenshot("fair_1_not_looking");
        check(words(context).contains("Don't look at his eyes"), "you're told what to do: \"" + words(context) + "\"");
        for (int i = 0; i < 60 && stares(context); i++) context.waitTicks(2);
        float turned = Math.abs(net.minecraft.util.Mth.wrapDegrees(context.computeOnClient(c -> c.player.getYRot()) - yaw));
        check(turned < 1, "nothing pulled at your eyes: " + turned + " degrees");
        check(health(server) == 20f && hunting(server), "it didn't have you: health " + health(server) + ", he hunts " + hunting(server));

        // Your eyes only sweep past his face.
        hunt(context, server);
        context.waitTicks(30);
        faceHim(server);
        context.waitTicks(4);
        server.runCommand("execute as @p at @s run tp @s ~ ~ ~ ~50 0");
        for (int i = 0; i < 60 && stares(context); i++) context.waitTicks(2);
        check(health(server) == 20f && hunting(server), "a glance isn't enough: health " + health(server));

        // You were looking right where he steps in, and you look away.
        hunt(context, server);
        faceHim(server);
        context.waitTicks(15);
        server.runCommand("execute as @p at @s run tp @s ~ ~ ~ ~50 0");
        for (int i = 0; i < 60 && stares(context); i++) context.waitTicks(2);
        check(health(server) == 20f && hunting(server), "there is time to look away: health " + health(server));

        // The first time you do look at him.
        hunt(context, server);
        faceHim(server);
        context.waitTicks(30);
        context.takeScreenshot("fair_2_looking");
        for (int i = 0; i < 60 && stares(context); i++) context.waitTicks(2);
        context.waitTicks(10);
        float left = health(server);
        check(left > 6 && left <= 10, "the first time costs half of what you have: " + left);
        check(get(server, s -> him(s) == null), "and he's gone");
        float notice = get(server, s -> Notice.get(me(s)));
        check(notice <= 31, "and has lost interest, as far as he does this late in the story: " + notice);
        context.waitTicks(200);
        check(health(server) == left && get(server, s -> him(s) == null), "ten seconds later he still is, and nothing else hurt you: " + health(server));

        // From far off, looking right at him while he looks at you, with the camera behind you: that counts too.
        for (int far = 0; far < 2; far++) {
            boolean look = far == 1;
            server.runCommand("kill @e[type=leftbehind:herobrine]");
            context.waitTicks(25);
            server.runCommand("effect clear @a");
            server.runCommand("tp @p 0.5 ~ 0.5 0 0");
            server.runOnServer(s -> {
                me(s).setHealth(20f);
                dev.leftbehind.memory.SteveMemory.get(s).clearFlag("death_stare_seen");
                dev.leftbehind.story.Sense.set(me(s), 0f);
                Herobrine h = new Herobrine(dev.leftbehind.registry.ModEntities.HEROBRINE, s.overworld());
                h.snapTo(me(s).getX(), me(s).getY(), me(s).getZ() + 45, 180f, 0f);
                h.setForm(Form.REAL);
                s.overworld().addFreshEntity(h);
            });
            context.waitTicks(10);
            faceHim(server);
            context.runOnClient(c -> c.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK));
            context.waitTicks(5);
            server.runOnServer(s -> him(s).startHunt(s.overworld(), me(s)));
            context.waitTicks(2);
            at = toHim(server);
            check(at[1] > 40, "he does it from where he stands: " + Math.round(at[1]) + " blocks");
            // Five degrees past him at that distance is past him.
            if (!look) server.runCommand("execute as @p at @s run tp @s ~ ~ ~ ~7 ~");
            context.waitTicks(40);
            context.takeScreenshot(look ? "fair_4_far_looking" : "fair_4_far_past_him");
            for (int i = 0; i < 60 && stares(context); i++) context.waitTicks(2);
            context.waitTicks(5);
            float now = health(server);
            check(look ? now > 6 && now <= 10 : now == 20f, (look ? "looking at him from far off counts: " : "looking past him from far off doesn't: ") + now);
        }
        context.runOnClient(c -> c.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON));

        // No room for him to be seen: no stare.
        server.runCommand("execute at @p run fill ~-1 ~-1 ~-1 ~1 ~2 ~1 minecraft:stone hollow");
        hunt(context, server);
        server.runCommand("execute at @p run fill ~-1 ~-1 ~-1 ~1 ~2 ~1 minecraft:air replace minecraft:stone");
        check(hunting(server), "he hunts you there all the same");
        server.runCommand("kill @e[type=leftbehind:herobrine]");
        context.waitTicks(30);

        // The second time you look him in the face, he doesn't let you live.
        hunt(context, server);
        faceHim(server);
        for (int i = 0; i < 90 && stares(context); i++) context.waitTicks(2);
        boolean dead = false;
        for (int i = 0; i < 30 && !dead; i++) {
            context.waitTicks(2);
            dead = get(server, s -> !me(s).isAlive());
        }
        check(dead, "the second time kills");
    }

    private static void warned(ClientGameTestContext context, TestServerContext server) {
        // Nobody with you to tell you that he's near. (On the first day of all he isn't interested in anybody.)
        server.runCommand("time add 24000");
        server.runCommand("leftbehind summon");
        context.waitTicks(20);
        server.runCommand("effect clear @a");
        server.runOnServer(s -> {
            me(s).setHealth(20f);
            Notice.set(me(s), 0f);
        });
        context.waitTicks(60);
        server.runCommand("execute as @e[type=leftbehind:original_steve] at @p run tp @s ~-45 ~ ~");
        context.waitTicks(10);
        check(get(server, s -> StoryDirector.findSteve(s.overworld()) != null && StoryDirector.findSteve(s.overworld()).distanceTo(me(s)) > 25), "Steve is far off");
        server.runOnServer(s -> Notice.set(me(s), 72f));
        String said = "";
        for (int i = 0; i < 40 && !said.contains("He's close"); i++) {
            context.waitTicks(2);
            said = words(context);
        }
        check(said.contains("He's close"), "alone, the screen tells you: \"" + said + "\"");
        context.takeScreenshot("fair_3_close");
        server.runOnServer(s -> Notice.set(me(s), 0f));
    }

    private static void commands(ClientGameTestContext context, TestServerContext server) {
        // Everything he can write, with half a heart left.
        server.runOnServer(s -> {
            Herobrine h = new Herobrine(dev.leftbehind.registry.ModEntities.HEROBRINE, s.overworld());
            h.perform(); // he only writes: no hunt of his own in between
            h.snapTo(me(s).getX(), me(s).getY(), me(s).getZ() + 14, 180f, 0f);
            h.setForm(Form.REAL);
            s.overworld().addFreshEntity(h);
        });
        context.waitTicks(20);
        for (Command c : Command.values()) {
            if (c == Command.KILL) continue;
            server.runCommand("effect clear @a");
            server.runOnServer(s -> me(s).setHealth(1f));
            context.waitTicks(5);
            int runs = get(server, s -> him(s) == null ? -1 : Dread.command(me(s), him(s), c, 5L, 0f, 0f, null));
            context.waitTicks(Math.max(0, runs) + (c == Command.GIANT || c == Command.FREEZE ? 230 : 110));
            float now = health(server);
            check(runs >= 0 && now > 0 && get(server, s -> me(s).isAlive()), "/" + c.name().toLowerCase(java.util.Locale.ROOT) + " with half a heart: " + now);
            if (now <= 0) break;
        }
        // And straight through you.
        server.runCommand("effect clear @a");
        server.runOnServer(s -> {
            me(s).setHealth(1f);
            Dread.through(him(s), me(s), null);
        });
        context.waitTicks(110);
        check(get(server, s -> me(s).isAlive()), "a ghost going through you with half a heart: " + health(server));
        server.runCommand("effect clear @a");
        server.runOnServer(s -> me(s).setHealth(20f));
        context.waitTicks(5);
        int runs = get(server, s -> Dread.command(me(s), him(s), Command.STORM, 5L, 0f, 0f, null));
        context.waitTicks(runs + 110);
        check(health(server) < 20f, "but standing in his storm hurts: " + health(server));
        server.runCommand("kill @e[type=leftbehind:herobrine]");
        context.waitTicks(25);
    }
}
