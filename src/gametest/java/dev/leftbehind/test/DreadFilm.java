package dev.leftbehind.test;

import dev.dread.Script;
import dev.dread.api.Command;
import dev.dread.api.Dread;
import dev.dread.api.Form;
import dev.dread.client.DreadSoundPlayer;
import dev.leftbehind.entity.Herobrine;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.minecraft.client.Screenshot;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * Films Dread: one picture for every game tick (20 a second) into FILM_DIR, with a list of every sound that started and
 * when, so they can be put together into a video on a machine with no sound card. LB_QUICK=film, FILM_DIR=/tmp/film,
 * FILM_PART=letters of the scenes, FILM_EVERY=n to keep only every n-th picture (for a quick look).
 */
final class DreadFilm {
    private static final double Y = -60;
    private static final List<String> SOUNDS = new ArrayList<>();
    private static final List<CompletableFuture<?>> WRITING = new ArrayList<>();
    private static Path dir;
    private static int every = 1;
    private static volatile int frame;
    private static ClientGameTestContext context;
    private static TestServerContext server;

    private DreadFilm() {}

    private interface Shot {
        /** Where the camera is, and where it looks: x, z, yaw, pitch. Null leaves it alone. */
        double[] at(int tick);
    }

    private static ServerPlayer me(MinecraftServer s) {
        return s.getPlayerList().getPlayers().getFirst();
    }

    private static Herobrine him(MinecraftServer s) {
        return me(s).level().getEntitiesOfClass(Herobrine.class, me(s).getBoundingBox().inflate(80)).getFirst();
    }

    static void run(ClientGameTestContext c, TestServerContext s) {
        context = c;
        server = s;
        dir = Path.of(System.getenv().getOrDefault("FILM_DIR", "/tmp/film"));
        every = Integer.parseInt(System.getenv().getOrDefault("FILM_EVERY", "1"));
        String parts = System.getenv().getOrDefault("FILM_PART", "abhcijkf");
        try {
            Files.createDirectories(dir);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        for (String command : new String[] {"gamemode creative @a", "leftbehind settings hunt false", "gamerule spawn_monsters false", "gamerule advance_time false",
                "gamerule send_command_feedback false", "time set 12750", "weather clear"}) s.runCommand(command);
        if (System.getenv("DREAD_SHADER") != null) DreadScenes.shaders(c, System.getenv("DREAD_SHADER"));
        c.waitTicks(40);
        s.runCommand("clear @a");
        // A clearing in a wood.
        String[] trees = {"dark_oak", "spruce", "pine", "mega_spruce"};
        int[][] places = {{-11, 7}, {-9, 14}, {-13, 20}, {-6, 24}, {2, 26}, {9, 23}, {13, 16}, {11, 9}, {13, 1}, {-13, -1}, {-10, -9}, {-2, -14}, {7, -13}, {14, -7}, {-17, 12}, {16, 24}, {-3, 30}, {6, 31}, {17, 10}, {-17, 25}, {-15, -12}, {2, -19}, {14, -15}};
        for (int i = 0; i < places.length; i++) {
            s.runCommand("place feature minecraft:" + trees[i % trees.length] + " " + places[i][0] + " " + (int) Y + " " + places[i][1]);
        }
        c.runOnClient(m -> {
            m.getWindow().setWindowed(1280, 720);
            m.options.fov().set(60);
            DreadSoundPlayer.listener = sound -> {
                var at = m.player == null ? Vec3.ZERO : m.player.getEyePosition();
                boolean near = sound.isRelative();
                Vec3 d = near ? new Vec3(sound.getX(), sound.getY(), sound.getZ()) : new Vec3(sound.getX(), sound.getY(), sound.getZ()).subtract(at);
                Vec3 look = m.player == null || near ? new Vec3(0, 0, 1) : m.player.getViewVector(1);
                double pan = d.lengthSqr() < 0.01 ? 0 : (near ? d.x : d.normalize().dot(new Vec3(-look.z, 0, look.x)));
                boolean known = sound.getOrResolve(m.getSoundManager()) != null;
                boolean loop = sound instanceof DreadSoundPlayer.Loop;
                if (known) SOUNDS.add(frame + " " + sound.getSound().getLocation() + (loop ? " loop " : " once ") + (loop ? 0.5 : sound.getVolume()) + " " + sound.getPitch() + " " + (near ? 0 : d.length()) + " " + pan);
            };
        });
        c.waitTicks(40);
        if (parts.contains("b")) real();
        if (parts.contains("c")) lightning();
        if (parts.contains("d")) copies();
        if (parts.contains("e")) behind();
        if (parts.contains("h")) step();
        if (parts.contains("i")) crack();
        if (parts.contains("j")) storm();
        if (parts.contains("k")) turned();
        if (parts.contains("f")) stare(false);
        // Last: the frost he leaves on the picture stays a while.
        if (parts.contains("a")) ghost();
        if (parts.contains("g")) stare(true);
        c.runOnClient(m -> DreadSoundPlayer.listener = null);
        // The last picture is only read back a frame or two later.
        c.waitTicks(10);
        CompletableFuture.allOf(WRITING.toArray(new CompletableFuture[0])).join();
        try {
            Files.write(dir.resolve("sounds.txt"), SOUNDS);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void scene(String name) {
        SOUNDS.add(frame + " SCENE " + name);
    }

    private static void roll(int ticks, Shot shot) {
        for (int i = 0; i < ticks; i++) {
            double[] at = shot.at(i);
            context.runOnClient(m -> {
                if (at == null) return;
                m.player.setPos(at[0], Y, at[1]);
                m.player.setYRot((float) at[2]);
                m.player.setXRot((float) at[3]);
            });
            context.waitTick();
            int n = frame++;
            if (n % every != 0) continue;
            CompletableFuture<Void> written = new CompletableFuture<>();
            WRITING.add(written);
            context.runOnClient(m -> Screenshot.takeScreenshot(m.gameRenderer.mainRenderTarget(), image -> CompletableFuture.runAsync(() -> {
                try (image) {
                    image.writeToFile(dir.resolve(String.format("%05d.png", n)));
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                } finally {
                    written.complete(null);
                }
            })));
        }
    }

    private static double ease(double from, double to, double t) {
        t = Mth.clamp(t, 0, 1);
        return from + (to - from) * t * t * (3 - 2 * t);
    }

    private static void summon(double x, double z, Form form) {
        server.runOnServer(s -> me(s).level().getEntitiesOfClass(Herobrine.class, me(s).getBoundingBox().inflate(80)).forEach(Herobrine::discard));
        context.waitTicks(5);
        server.runCommand("summon leftbehind:herobrine " + x + " " + Y + " " + z + " {Rotation:[180f,0f],NoAI:1b}");
        server.runOnServer(s -> {
            him(s).guide(20 * 60 * 5);
            him(s).setForm(form);
        });
        context.waitTicks(4);
        server.runCommand("execute as @e[type=leftbehind:herobrine] at @s run tp @s ~ ~ ~ 180 0");
    }

    private static void cut(double x, double z, double yaw, double pitch) {
        server.runCommand("tp @p " + x + " " + Y + " " + z + " " + yaw + " " + pitch);
        context.waitTicks(12);
    }

    private static void hud(boolean on) {
        context.runOnClient(m -> {
            if (m.gui.hud.isHidden() == on) m.gui.hud.toggle();
        });
    }

    private static void ghost() {
        server.runCommand("time set 17000");
        summon(3.2, 7.5, Form.GHOST);
        cut(0.5, 0.5, 0, -2);
        hud(false);
        scene("ghost");
        server.runOnServer(s -> Dread.whisper(me(s), "ghost_6"));
        roll(80, i -> {
            server.runOnServer(s -> him(s).setPos(3.2 - ease(0, 3.0, i / 70.0), Y, 7.5 - ease(0, 1.6, i / 70.0)));
            return new double[] {0.5, 0.5 + i * 0.02, ease(-14, 0, i / 75.0), 1};
        });
        server.runOnServer(s -> Dread.vanish(him(s)));
        roll(40, i -> new double[] {0.5, 2.1, 0, 1});
    }

    private static void real() {
        server.runCommand("time set 12750");
        summon(0.5, 6.5, Form.REAL);
        cut(3.0, 2.0, 30, 0);
        hud(false);
        scene("real");
        roll(80, i -> {
            if (i == 34) server.runOnServer(s -> Dread.animate(him(s), Dread.TILT));
            double x = ease(3.4, -0.9, i / 80.0), z = 3.3;
            double yaw = Math.toDegrees(Math.atan2(-(0.5 - x), 6.5 - z));
            return new double[] {x, z, yaw, 3};
        });
    }

    private static void lightning() {
        summon(0.5, 8.0, Form.REAL);
        cut(0.5, 1.5, 0, -8);
        hud(false);
        scene("command");
        String name = server.computeOnServer(s -> me(s).getGameProfile().name());
        long seed = 1;
        while (new Script(Command.STRIKE, name, seed, 1.0F, 0.0F).lines.getFirst().text().length() < 14) seed++;
        long with = seed;
        int runs = server.computeOnServer(s -> Dread.command(me(s), him(s), Command.STRIKE, with, 1.0F, 0.0F, null));
        roll(runs + 70, i -> {
            // It has run: get moving.
            double go = Math.max(0, i - runs - 3);
            return new double[] {0.5 - go * 0.05, 1.5 - go * 0.17, 0, -8 + Math.min(12, go * 0.8)};
        });
    }

    private static void copies() {
        summon(0.5, 6.0, Form.REAL);
        cut(0.5, 0.5, 0, -9);
        hud(false);
        scene("copies");
        int runs = server.computeOnServer(s -> Dread.command(me(s), him(s), Command.COPIES, 5L, 0.0F, 0.0F, null));
        roll(runs + 150, i -> new double[] {0.5, 0.5, i < runs + 24 ? 0 : ease(0, 360, (i - runs - 24) / 120.0), -9 + ease(0, 9, (i - runs - 20) / 20.0)});
    }

    private static void behind() {
        summon(0.5, 6.5, Form.REAL);
        cut(0.5, 0.5, 0, -8);
        hud(false);
        scene("behind");
        int runs = server.computeOnServer(s -> Dread.command(me(s), him(s), Command.BEHIND, 5L, 0.0F, 0.0F, null));
        roll(runs + 60, i -> new double[] {0.5, 0.5, ease(0, 180, (i - runs - 12) / 14.0), -8 + ease(0, 8, (i - runs - 12) / 14.0)});
    }

    /** Out of one hole in the air and into another, nearer each time. */
    private static void step() {
        server.runCommand("time set 13000");
        summon(2.8, 9.5, Form.REAL);
        cut(0.5, 0.5, -10, 0);
        hud(false);
        scene("step");
        double[][] steps = {{-1.6, 6.6}, {0.9, 3.7}};
        roll(110, i -> {
            if (i == 24 || i == 62) {
                double[] to = steps[i == 24 ? 0 : 1];
                server.runOnServer(s -> {
                    Dread.stepOut(him(s));
                    him(s).setPos(to[0], Y, to[1]);
                });
            }
            return new double[] {0.5, 0.5, i < 28 ? -10 : i < 66 ? ease(-10, 14, (i - 28) / 13.0) : ease(14, -5, (i - 66) / 11.0), ease(0, 3, (i - 66) / 10.0)};
        });
    }

    private static void crack() {
        server.runCommand("time set 13000");
        summon(0.5, 11.0, Form.REAL);
        cut(0.5, 0.5, 0, -4);
        hud(false);
        scene("crack");
        int runs = server.computeOnServer(s -> Dread.command(me(s), him(s), Command.CRACK, 5L, 0.0F, 0.0F, null));
        // One step to the side, and see what it was that you stepped out of.
        roll(runs + 90, i -> {
            double aside = ease(0, 1, (i - runs - 7) / 9.0);
            return new double[] {0.5 + 2.6 * aside, 0.5 - 0.6 * aside, 17 * aside, -4 + 15 * aside};
        });
    }

    private static void storm() {
        server.runCommand("time set 14500");
        summon(3.4, 12.0, Form.REAL);
        cut(0.5, 0.5, -13, -5);
        hud(false);
        scene("storm");
        int runs = server.computeOnServer(s -> Dread.command(me(s), him(s), Command.STORM, 5L, 0.0F, 0.0F, null));
        roll(runs + 125, i -> {
            double back = Math.max(0, i - runs - 4) * 0.045;
            return new double[] {0.5 - 0.5 * back, 0.5 - back, -13, -5 - ease(0, 13, (i - runs + 4) / 16.0)};
        });
    }

    private static void turned() {
        server.runCommand("time set 13000");
        summon(0.5, 15.0, Form.REAL);
        cut(0.5, -1.5, 150, 2);
        hud(true);
        scene("turned");
        int runs = server.computeOnServer(s -> Dread.command(me(s), him(s), Command.TURN, 5L, 0.0F, 0.0F, null));
        roll(runs + 55, i -> i < runs - 2 ? new double[] {0.5, -1.5, 150 + 8 * Math.sin(i * 0.05), 2} : null);
    }

    private static void stare(boolean turn) {
        summon(0.5, 8.5, Form.REAL);
        cut(0.5, 0.5, turn ? 0 : 24, turn ? -1 : 6);
        hud(true);
        scene(turn ? "turn" : "stare");
        int length = server.computeOnServer(s -> Dread.stare(me(s), him(s), Form.REAL, 0, null));
        if (turn) roll(length + 40, i -> i < length * 0.55 ? null : new double[] {0.5, 0.5, ease(0, 110, (i - length * 0.55) / 22.0), 0});
        else roll(length + 34, i -> null);
        server.runOnServer(s -> Dread.stop(me(s)));
        context.waitTicks(20);
    }
}
