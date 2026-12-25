package dev.leftbehind.test;

import dev.dread.api.Dread;
import dev.leftbehind.entity.Herobrine;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * LB_QUICK=dread: Dread's effects on Herobrine, shot by shot. Animations, the shadow form, the whole stare (lock,
 * strikes with the white-out silhouette, eyes only, the cut), a bolt, the presence in a tunnel with the eyes, and
 * effect frames. With LB_IRIS and DREAD_SHADER set, the same with a shader pack on.
 */
final class DreadScenes {
    private static final Logger LOG = LoggerFactory.getLogger("DreadTest");

    private DreadScenes() {}

    private static ServerPlayer me(MinecraftServer s) {
        return s.getPlayerList().getPlayers().get(0);
    }

    private static Herobrine him(MinecraftServer s) {
        List<Herobrine> all = me(s).level().getEntitiesOfClass(Herobrine.class, me(s).getBoundingBox().inflate(80));
        return all.isEmpty() ? null : all.get(0);
    }

    static void run(ClientGameTestContext context, TestServerContext server) {
        String shader = System.getenv("DREAD_SHADER");
        if (shader != null) shaders(context, shader);
        String tag = shader != null ? "iris_" : "";
        server.runCommand("gamemode creative @a");
        server.runCommand("leftbehind settings hunt false");
        server.runCommand("gamerule spawn_monsters false");
        server.runCommand("gamerule advance_time false");
        server.runCommand("time set 12600");
        server.runCommand("weather clear");
        context.waitTicks(60);

        // A backdrop: a stone floor and a few pillars, so the effects have something to land on.
        server.runCommand("execute at @p run fill ~-20 ~-1 ~-4 ~20 ~-1 ~30 minecraft:stone");
        server.runCommand("execute at @p run fill ~-6 ~ ~14 ~-6 ~4 ~14 minecraft:oak_log");
        server.runCommand("execute at @p run fill ~6 ~ ~18 ~6 ~5 ~18 minecraft:oak_log");
        server.runCommand("execute as @p at @s run tp @s ~ ~ ~ 0 0");

        // Animations, close and a little from the side.
        summon(context, server, 4);
        server.runCommand("execute as @p at @s run tp @s ~-1.5 ~ ~ facing ~0.3 ~0.6 ~4");
        context.waitTicks(5);
        String[] clips = {"stare", "stalk", "peek", "reach", "lunge", "twitch", "head_snap"};
        int[] at = {30, 30, 30, 44, 7, 3, 10};
        for (int i = 0; i < clips.length; i++) {
            String clip = clips[i];
            server.runOnServer(s -> Dread.animate(him(s), clip));
            context.waitTicks(at[i]);
            shot(context, tag + "dread_anim_" + clip);
            context.waitTicks(40);
        }
        server.runOnServer(s -> Dread.animate(him(s), "auto"));

        // The shadow form.
        server.runOnServer(s -> Dread.shadow(him(s), 400));
        context.waitTicks(30);
        shot(context, tag + "dread_shadow_form");
        server.runOnServer(s -> Dread.shadow(him(s), 0));
        context.waitTicks(30);

        // The stare, from twelve blocks.
        server.runOnServer(s -> him(s).discard());
        server.runCommand("execute as @p at @s run tp @s 0.5 ~ 0.5 0 0");
        context.waitTicks(5);
        summon(context, server, 12);
        // Look away a little first, so the pull has somewhere to go.
        server.runCommand("execute as @p at @s run tp @s ~ ~ ~ 35 10");
        context.waitTicks(5);
        int length = server.computeOnServer(s -> Dread.stare(me(s), him(s), 0));
        context.waitTicks(2);
        boolean active = context.computeOnClient(c -> dev.dread.client.Stare.active());
        int done = 2;
        int[] marks = {12, 20, 22, 24, 30, 36, 60, 86, 91, 97};
        String[] names = {"lock", "strike_white", "strike_flicker", "strike_white2", "after_strike", "strike_2", "between", "eyes_only", "eyes_close", "cut"};
        for (int m = 0; m < marks.length; m++) {
            // Screenshots take game time too, so wait by the stare's own clock, not by counting ticks.
            float want = marks[m] / 100.0F;
            for (int guard = 0; guard < 200 && context.computeOnClient(c -> dev.dread.client.Stare.active() ? dev.dread.client.Stare.progress(0) : 2.0F) < want; guard++) {
                context.waitTicks(1);
            }
            done = marks[m];
            shot(context, tag + "dread_stare_" + done + "_" + names[m]);
            String info = context.computeOnClient(c -> "p=" + dev.dread.client.Stare.progress(0) + " white=" + dev.dread.client.Stare.white(0)
                    + " dark=" + dev.dread.client.Stare.dark(0) + " sil=" + dev.dread.client.Stare.silhouette(0) + " fov=" + dev.dread.client.Stare.fov(0));
            LOG.info("DREAD mark {} {}", done, info);
        }
        context.waitTicks(Math.max(1, length - done + 15));
        context.waitTicks(20);
        boolean over = !context.computeOnClient(c -> dev.dread.client.Stare.active());
        float yaw = context.computeOnClient(c -> c.player.getYRot());
        LOG.info("DREAD stare: length {}, active mid-way {}, over after {}, yaw after pull {}", length, active, over, yaw);
        if (!active || !over) throw new AssertionError("The stare didn't run its course");
        if (Math.abs(net.minecraft.util.Mth.wrapDegrees(yaw)) > 8) throw new AssertionError("The view wasn't pulled to him: yaw " + yaw);
        shot(context, tag + "dread_stare_after");

        // A bolt on its own, seen from the side.
        server.runOnServer(s -> him(s).discard());
        server.runCommand("execute as @p at @s run tp @s ~ ~ ~ 0 -8");
        server.runOnServer(s -> Dread.bolt(me(s), me(s).position().add(5, 0, 16), false));
        context.waitTicks(1);
        shot(context, tag + "dread_bolt");
        context.waitTicks(8);
        shot(context, tag + "dread_bolt_afterimage");

        // Effect frames.
        server.runOnServer(s -> Dread.frames(me(s), 30));
        context.waitTicks(3);
        shot(context, tag + "dread_frames_a");
        context.waitTicks(4);
        shot(context, tag + "dread_frames_b");
        context.waitTicks(40);

        // A tunnel: stone all round, a torch behind you, the presence at the far end in the dark, and its eyes.
        server.runCommand("execute at @p run fill ~-2 ~-1 ~-2 ~2 ~3 ~40 minecraft:stone hollow");
        server.runCommand("execute at @p run fill ~-1 ~ ~-1 ~1 ~2 ~39 minecraft:air");
        server.runCommand("execute at @p run setblock ~ ~ ~-1 minecraft:torch");
        server.runCommand("time set 18000");
        context.waitTicks(20);
        // Like a mod would: the presence is resent every second while it lasts.
        for (int i = 0; i < 4; i++) {
            server.runOnServer(s -> Dread.presence(me(s), 0.9F, me(s).position().add(0, 1.5, 20)));
            context.waitTicks(20);
        }
        Vec3 eyeAt = server.computeOnServer(s -> me(s).position().add(0.4, 2.2, 20));
        context.runOnClient(c -> dev.dread.client.Presence.forceEyes(eyeAt));
        server.runOnServer(s -> Dread.presence(me(s), 0.9F, me(s).position().add(0, 1.5, 20)));
        context.waitTicks(12);
        float level = context.computeOnClient(c -> dev.dread.client.Presence.level());
        String eyes = context.computeOnClient(c -> dev.dread.client.Presence.eyes() + " open " + dev.dread.client.Presence.eyesOpen());
        LOG.info("DREAD presence level on screen {}, eyes {}", level, eyes);
        if (level < 0.5F) throw new AssertionError("The presence never showed: " + level);
        shot(context, tag + "dread_tunnel_presence");
        server.runOnServer(s -> Dread.stop(me(s)));
        context.waitTicks(20);
        LOG.info("DREAD done");
    }

    private static void shot(ClientGameTestContext context, String name) {
        context.takeScreenshot(TestScreenshotOptions.of(name));
    }

    private static void summon(ClientGameTestContext context, TestServerContext server, int distance) {
        server.runCommand("execute at @p run summon leftbehind:herobrine ~ ~ ~" + distance + " {Rotation:[180f,0f],NoAI:1b}");
        // Guide mode: he just stands there for the scene instead of reacting to being looked at.
        server.runOnServer(s -> him(s).guide(20 * 60 * 5));
        context.waitTicks(10);
        server.runCommand("execute as @e[type=leftbehind:herobrine] at @s run tp @s ~ ~ ~ 180 0");
        context.waitTicks(10);
    }

    /** With LB_IRIS set (Iris and Sodium on the classpath), switch the given shader pack on. */
    private static void shaders(ClientGameTestContext context, String pack) {
        context.runOnClient(c -> {
            try {
                var dir = c.gameDirectory.toPath().resolve("shaderpacks");
                java.nio.file.Files.createDirectories(dir);
                var src = java.nio.file.Path.of(pack);
                java.nio.file.Files.copy(src, dir.resolve(src.getFileName()), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                Class<?> iris = Class.forName("net.irisshaders.iris.Iris");
                Object cfg = iris.getMethod("getIrisConfig").invoke(null);
                cfg.getClass().getMethod("setShaderPackName", String.class).invoke(cfg, src.getFileName().toString());
                cfg.getClass().getMethod("setShadersEnabled", boolean.class).invoke(cfg, true);
                cfg.getClass().getMethod("save").invoke(cfg);
                iris.getMethod("reload").invoke(null);
                LOG.info("DREAD shaders on: {}", src.getFileName());
            } catch (Exception ex) {
                LOG.error("DREAD shaders failed", ex);
            }
        });
        context.waitTicks(100);
    }
}
