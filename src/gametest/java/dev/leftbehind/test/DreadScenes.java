package dev.leftbehind.test;

import dev.dread.Script;
import dev.dread.api.Command;
import dev.dread.api.Dread;
import dev.dread.api.Form;
import dev.leftbehind.entity.Herobrine;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * LB_QUICK=dread: Dread's effects on Herobrine, shot by shot. The ghost and how it comes apart, all of him with his
 * command block, a command from the first letter to what it does (and every other command's effect checked), a command
 * that finds nobody, the death stare looked at and looked away from, the block breaking, and the presence in a tunnel.
 * DREAD_PART picks parts (letters: g ghost, r real, c commands, s stare, t tunnel and the rest, n what he does to the world).
 * With LB_IRIS and DREAD_SHADER set, the same with a shader pack on.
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
        server.runCommand("execute at @p run fill ~-20 ~-1 ~-8 ~20 ~-1 ~30 minecraft:stone");
        server.runCommand("execute at @p run fill ~-6 ~ ~14 ~-6 ~4 ~14 minecraft:oak_log");
        server.runCommand("execute at @p run fill ~6 ~ ~18 ~6 ~5 ~18 minecraft:oak_log");
        look(server, "0.5 ~ 0.5 0 0");

        String parts = System.getenv("DREAD_PART") == null ? "grcstn" : System.getenv("DREAD_PART");
        context.runOnClient(c -> c.getWindow().setWindowed(1280, 720));
        context.waitTicks(5);
        context.runOnClient(c -> c.gui.hud.toggle());
        if (parts.contains("e")) eyes(context, server, tag);
        if (parts.contains("g")) ghost(context, server, tag);
        if (parts.contains("r")) real(context, server, tag);
        context.runOnClient(c -> c.gui.hud.toggle());
        if (parts.contains("c")) commands(context, server, tag);
        if (parts.contains("s")) stare(context, server, tag);
        if (parts.contains("t")) rest(context, server, tag);
        if (parts.contains("n")) world(context, server, tag);
        LOG.info("DREAD done");
    }

    /** Only his eyes: every form from the front, the side, behind and far off, and then in motion. */
    private static void eyes(ClientGameTestContext context, TestServerContext server, String tag) {
        for (int time : tag.isEmpty() ? new int[] {13200, 18000} : new int[] {18000}) {
            server.runCommand("time set " + time);
            for (Form form : new Form[] {Form.GHOST, Form.REAL}) {
                summon(context, server, 6, form);
                String name = tag + "e_" + time + "_" + form.name().toLowerCase(java.util.Locale.ROOT) + "_";
                // From the front (at his face), from the side, from behind, from five steps, and from far away.
                String[] from = {"^ ^ ^2.2", "^2 ^ ^0.7", "^ ^ ^-2.2", "^1.2 ^ ^5", "^ ^ ^14"};
                String[] called = {"front", "side", "behind", "five", "far"};
                for (int i = 0; i < from.length; i++) {
                    server.runCommand("execute at @e[type=leftbehind:herobrine,limit=1] rotated 180 0 anchored eyes run tp @p " + from[i] + " facing entity @e[type=leftbehind:herobrine,limit=1] eyes");
                    context.waitTicks(5);
                    // The frost on the glass is for when you play: here it only stands in the way.
                    context.runOnClient(c -> dev.dread.client.Cold.reset());
                    context.waitTicks(1);
                    shot(context, name + called[i]);
                }
                if (form == Form.REAL) {
                    server.runCommand("execute at @e[type=leftbehind:herobrine,limit=1] rotated 180 0 anchored eyes run tp @p ^ ^ ^3 facing entity @e[type=leftbehind:herobrine,limit=1] eyes");
                    server.runOnServer(s -> Dread.shadow(him(s), 60));
                    context.waitTicks(25);
                    shot(context, name + "shadow");
                    context.waitTicks(45);
                }
                // Moving past you, and turning his head.
                server.runCommand("execute at @e[type=leftbehind:herobrine,limit=1] rotated 180 0 anchored eyes run tp @p ^ ^ ^5 facing entity @e[type=leftbehind:herobrine,limit=1] eyes");
                context.waitTicks(4);
                for (int i = 0; i < 16; i++) {
                    server.runOnServer(s -> him(s).setPos(him(s).position().add(0.12, 0, 0)));
                    context.waitTicks(1);
                }
                context.runOnClient(c -> dev.dread.client.Cold.reset());
                shot(context, name + "moving");
                for (int i = 0; i < 8; i++) {
                    int turn = i;
                    server.runOnServer(s -> {
                        him(s).setYRot(180 + turn * 10);
                        him(s).setYHeadRot(180 + turn * 10);
                        him(s).setYBodyRot(180 + turn * 10);
                    });
                    context.waitTicks(1);
                }
                shot(context, name + "turning");
                server.runOnServer(s -> him(s).discard());
                look(server, "0.5 ~ 0.5 0 0");
                context.waitTicks(5);
            }
        }
        server.runCommand("time set 12600");
    }

    private static void ghost(ClientGameTestContext context, TestServerContext server, String tag) {
        summon(context, server, 4, Form.GHOST);
        face(server);
        context.waitTicks(20);
        shot(context, tag + "g1_ghost_near");
        server.runCommand("time set 18000");
        context.waitTicks(20);
        shot(context, tag + "g2_ghost_night");
        // Drifting sideways, so the echoes and the light his eyes leave have something to follow.
        for (int i = 0; i < 14; i++) {
            server.runOnServer(s -> him(s).setPos(him(s).position().add(0.12, 0, 0)));
            context.waitTicks(1);
        }
        shot(context, tag + "g3_ghost_drifting");
        server.runOnServer(s -> Dread.vanish(him(s)));
        context.waitTicks(9);
        shot(context, tag + "g4_ghost_going_a");
        context.waitTicks(4);
        shot(context, tag + "g5_ghost_going_b");
        context.waitTicks(30);
        if (server.computeOnServer(s -> him(s) != null)) throw new AssertionError("He never left");
        server.runCommand("time set 12600");
        look(server, "0.5 ~ 0.5 0 0");
    }

    private static void real(ClientGameTestContext context, TestServerContext server, String tag) {
        summon(context, server, 4, Form.REAL);
        face(server);
        context.waitTicks(30);
        shot(context, tag + "r1_real_near");
        String[] clips = {Dread.CAST, Dread.WIPE, Dread.RUN_COMMAND, Dread.POINT, Dread.TILT, Dread.REACH, Dread.STALK, Dread.PEEK};
        int[] at = {12, 6, 4, 20, 30, 22, 20, 20};
        for (int i = 0; i < clips.length; i++) {
            String clip = clips[i];
            server.runOnServer(s -> Dread.animate(him(s), clip));
            context.waitTicks(at[i]);
            shot(context, tag + "r2_anim_" + clip);
            context.waitTicks(30);
        }
        server.runOnServer(s -> Dread.animate(him(s), "auto"));
        server.runOnServer(s -> Dread.shadow(him(s), 60));
        context.waitTicks(30);
        shot(context, tag + "r3_shadow_form");
        context.waitTicks(50);
        // He steps to another place: what he was comes apart, and he is put together there.
        server.runOnServer(s -> {
            Dread.stepOut(him(s));
            him(s).setPos(him(s).position().add(-2.2, 0, 0.6));
        });
        context.waitTicks(8);
        shot(context, tag + "r4_step_out");
        context.waitTicks(30);
        server.runOnServer(s -> Dread.shatter(him(s)));
        context.waitTicks(7);
        shot(context, tag + "r5_shatter");
        server.runOnServer(s -> him(s).setForm(Form.MORTAL));
        context.waitTicks(50);
        shot(context, tag + "r6_mortal");
        server.runOnServer(s -> him(s).discard());
        look(server, "0.5 ~ 0.5 0 0");
    }

    private static int casting(ClientGameTestContext context, int id) {
        return context.computeOnClient(c -> dev.dread.client.Casts.age(id));
    }

    private static void until(ClientGameTestContext context, int id, int age) {
        for (int guard = 0; guard < 300; guard++) {
            int a = casting(context, id);
            if (a >= age || a < 0 && guard > 5) return;
            context.waitTicks(1);
        }
    }

    private static void commands(ClientGameTestContext context, TestServerContext server, String tag) {
        summon(context, server, 9, Form.REAL);
        look(server, "0.5 ~ 0.5 0 -4");
        context.waitTicks(20);
        int id = server.computeOnServer(s -> him(s).getId());
        String name = server.computeOnServer(s -> me(s).getGameProfile().name());
        // One written with a change of mind in it, start to finish.
        long seed = 1;
        while (new Script(Command.STRIKE, name, seed, 1.0F, 0.0F).lines.getFirst().text().length() < 14) seed++;
        Script script = new Script(Command.STRIKE, name, seed, 1.0F, 0.0F);
        long with = seed;
        int[] ended = {-1};
        server.runOnServer(s -> Dread.command(me(s), him(s), Command.STRIKE, with, 1.0F, 0.0F, how -> ended[0] = how.ordinal()));
        LOG.info("DREAD script: {} runs at {}", script.lines, script.runs);
        context.waitTicks(2);
        until(context, id, script.lines.get(0).typed() - 5);
        shot(context, tag + "c1_writing_something_else");
        until(context, id, script.lines.get(0).wiped() + 2);
        shot(context, tag + "c2_wiping_it");
        until(context, id, script.lines.get(1).typed() - 6);
        shot(context, tag + "c3_writing");
        until(context, id, script.lines.get(1).typed() + 6);
        shot(context, tag + "c4_written");
        until(context, id, script.runs);
        for (int i = 0; i < 12 && !context.computeOnClient(c -> dev.dread.client.Frames.impact()); i++) context.waitTicks(1);
        shot(context, tag + "c5_impact_frame");
        context.waitTicks(4);
        shot(context, tag + "c6_mark");
        for (int i = 0; i < 20 && context.computeOnClient(c -> dev.dread.client.Bolts.kick() < 0.5F); i++) context.waitTicks(1);
        shot(context, tag + "c7_bolt");
        context.waitTicks(60);
        if (ended[0] != 0) throw new AssertionError("The strike didn't run: " + ended[0]);

        // Every other one: written plainly, and then what it does.
        server.runCommand("execute at @p run setblock ~2 ~ ~3 minecraft:torch");
        server.runCommand("time set 6000");
        BlockPos torch = server.computeOnServer(s -> me(s).blockPosition().offset(2, 0, 3));
        for (Command command : new Command[] {Command.LIGHTS, Command.LIFT, Command.DARK, Command.COPIES, Command.SILENCE, Command.NIGHT, Command.COME, Command.BEHIND}) {
            server.runCommand("effect clear @p");
            server.runCommand("execute as @e[type=leftbehind:herobrine] at @s run tp @s 0.5 ~ 9.5 180 0");
            look(server, "0.5 ~ 0.5 0 -4");
            context.waitTicks(12);
            ended[0] = -1;
            Vec3 before = server.computeOnServer(s -> me(s).position());
            int runs = server.computeOnServer(s -> Dread.command(me(s), him(s), command, 5L, 0.0F, 0.0F, how -> ended[0] = how.ordinal()));
            if (command == Command.LIFT) {
                // With your back to him it turns up in your own chat line.
                until(context, id, 6);
                look(server, "~ ~ ~ 150 0");
                until(context, id, runs - 8);
                shot(context, tag + "c8_chat_line");
                look(server, "~ ~ ~ 0 -4");
            }
            until(context, id, runs);
            context.waitTicks(command == Command.COPIES ? 26 : 12);
            String seen = context.computeOnClient(c -> switch (command) {
                case LIGHTS -> c.level.getBlockState(torch).isAir() ? "" : "the torch still burns";
                case LIFT -> c.player.hasEffect(MobEffects.LEVITATION) ? "" : "no levitation";
                case DARK -> c.player.hasEffect(MobEffects.BLINDNESS) ? "" : "no blindness";
                case COPIES -> dev.dread.client.Copies.count() == 3 ? "" : dev.dread.client.Copies.count() + " copies";
                case SILENCE -> dev.dread.client.Hush.silent() && dev.dread.client.Hush.gain("minecraft") == 0.0F ? "" : "not silent: " + dev.dread.client.Hush.gain("minecraft");
                case NIGHT -> dev.dread.client.Midnight.active() ? "" : "no midnight";
                default -> "";
            });
            if (command == Command.COME && server.computeOnServer(s -> me(s).position().distanceTo(him(s).position())) > 6.5) seen = "you weren't brought to him";
            if (command == Command.BEHIND) {
                double at = server.computeOnServer(s -> him(s).position().subtract(me(s).position()).dot(me(s).getViewVector(1)));
                if (at > -2) seen = "he isn't behind you: " + at;
            }
            LOG.info("DREAD {} ran {} from {}: {}", command, ended[0], before, seen.isEmpty() ? "ok" : seen);
            if (command == Command.NIGHT) context.waitTicks(30);
            shot(context, tag + "c9_" + command.name().toLowerCase(java.util.Locale.ROOT));
            if (ended[0] != 0 || !seen.isEmpty()) throw new AssertionError(command + ": ended " + ended[0] + ", " + seen);
            context.waitTicks(20);
            if (command == Command.COPIES) context.waitTicks(200);
            if (command == Command.SILENCE) context.waitTicks(120);
        }
        context.runOnClient(c -> dev.dread.client.Midnight.reset());

        // Something solid between you when it runs: it finds nobody.
        server.runCommand("effect clear @p");
        server.runCommand("time set 12600");
        server.runCommand("execute as @e[type=leftbehind:herobrine] at @s run tp @s 0.5 ~ 9.5 180 0");
        look(server, "0.5 ~ 0.5 0 -14");
        context.waitTicks(12);
        ended[0] = -1;
        int runs = server.computeOnServer(s -> Dread.command(me(s), him(s), Command.LIFT, 9L, 0.0F, 0.0F, how -> ended[0] = how.ordinal()));
        until(context, id, runs - 12);
        server.runCommand("execute at @p run fill ~-3 ~ ~4 ~3 ~1 ~4 minecraft:stone_bricks");
        until(context, id, runs + 6);
        shot(context, tag + "c10_nobody");
        server.runCommand("execute at @p run fill ~-3 ~ ~4 ~3 ~1 ~4 minecraft:air");
        LOG.info("DREAD behind a wall: ended {}", ended[0]);
        if (ended[0] != 1) throw new AssertionError("It found you behind a wall: " + ended[0]);
        server.runOnServer(s -> him(s).discard());
        context.waitTicks(40);
    }

    private static float stareAt(ClientGameTestContext context) {
        return context.computeOnClient(c -> dev.dread.client.Stare.active() ? dev.dread.client.Stare.progress(0) : 2.0F);
    }

    /** How far to the side of him you're looking. He may have moved: Steve can see him too, and then he does. */
    private static float offHim(ClientGameTestContext context) {
        return context.computeOnClient(c -> {
            float least = 180;
            for (var e : c.level.entitiesForRendering()) {
                if (!(e instanceof dev.leftbehind.entity.Herobrine)) continue;
                double want = Math.toDegrees(Math.atan2(c.player.getX() - e.getX(), e.getZ() - c.player.getZ()));
                least = Math.min(least, Math.abs(net.minecraft.util.Mth.wrapDegrees((float) want - c.player.getYRot())));
            }
            return least;
        });
    }

    private static void stare(ClientGameTestContext context, TestServerContext server, String tag) {
        look(server, "0.5 ~ 0.5 0 0");
        context.waitTicks(5);
        summon(context, server, 12, Form.REAL);
        int[] ended = {-1};
        // Never look at his face, and it has nothing to hold you by.
        look(server, "~ ~ ~ 30 10");
        context.waitTicks(5);
        server.runOnServer(s -> Dread.stare(me(s), him(s), Form.REAL, 0, caught -> ended[0] = caught ? 1 : 0));
        context.waitTicks(2);
        for (int guard = 0; guard < 200 && stareAt(context) < 0.6F; guard++) context.waitTicks(1);
        shot(context, tag + "s0_not_looking");
        float aside = offHim(context);
        for (int guard = 0; guard < 200 && stareAt(context) < 2.0F; guard++) context.waitTicks(1);
        context.waitTicks(3);
        LOG.info("DREAD stare not looked at: ended {}, {} degrees off him", ended[0], aside);
        if (ended[0] != 0 || aside < 25) throw new AssertionError("Never looked at him: ended " + ended[0] + ", " + aside + " degrees off");
        context.waitTicks(40);

        // Look at him, then away a little, so the pull has somewhere to go.
        look(server, "~ ~ ~ 0 0");
        context.waitTicks(5);
        ended[0] = -1;
        int length = server.computeOnServer(s -> Dread.stare(me(s), him(s), Form.REAL, 0, caught -> ended[0] = caught ? 1 : 0));
        context.waitTicks(2);
        int[] marks = {13, 21, 26, 35, 48, 58, 68, 74, 81, 88, 93};
        float off = 180;
        for (int mark : marks) {
            // Screenshots take game time too, so wait by the stare's own clock, not by counting ticks.
            for (int guard = 0; guard < 200 && stareAt(context) < mark / 100.0F; guard++) context.waitTicks(1);
            shot(context, tag + "s1_stare_" + mark);
            if (mark == 35) look(server, "~ ~ ~ 25 8");
            if (mark == 81) off = offHim(context);
        }
        for (int guard = 0; guard < 60 && stareAt(context) < 2.0F; guard++) context.waitTicks(1);
        context.waitTicks(2);
        shot(context, tag + "s2_caught");
        LOG.info("DREAD stare: length {}, ended {}, {} degrees off him after the pull", length, ended[0], off);
        if (ended[0] != 1) throw new AssertionError("Looked straight at him and wasn't caught: " + ended[0]);
        if (off > 8) throw new AssertionError("The view wasn't pulled to him: " + off + " degrees off");
        context.waitTicks(30);

        // Again, and this time you turn away before it runs.
        ended[0] = -1;
        server.runOnServer(s -> Dread.stare(me(s), him(s), Form.REAL, 0, caught -> ended[0] = caught ? 1 : 0));
        context.waitTicks(2);
        for (int guard = 0; guard < 200 && stareAt(context) < 0.6F; guard++) context.waitTicks(1);
        look(server, "~ ~ ~ 85 5");
        for (int guard = 0; guard < 200 && stareAt(context) < 0.8F; guard++) context.waitTicks(1);
        shot(context, tag + "s3_turned_away");
        for (int guard = 0; guard < 60 && stareAt(context) < 2.0F; guard++) context.waitTicks(1);
        context.waitTicks(4);
        shot(context, tag + "s4_no_entity");
        float yaw = context.computeOnClient(c -> c.player.getYRot());
        LOG.info("DREAD stare turned away from: ended {}, yaw {}", ended[0], yaw);
        if (ended[0] != 0) throw new AssertionError("Turned away and was still caught: " + ended[0]);
        context.waitTicks(50);

        // And the ghost's.
        server.runOnServer(s -> him(s).setForm(Form.GHOST));
        look(server, "0.5 ~ 0.5 0 0");
        context.waitTicks(10);
        server.runOnServer(s -> Dread.stare(me(s), him(s), Form.GHOST, 0, null));
        context.waitTicks(2);
        for (int mark : new int[] {26, 52, 90}) {
            for (int guard = 0; guard < 200 && stareAt(context) < mark / 100.0F; guard++) context.waitTicks(1);
            shot(context, tag + "s5_ghost_stare_" + mark);
        }
        context.waitTicks(40);
        server.runOnServer(s -> him(s).discard());
    }

    /** What he does to the ground, the air, the sky and what you see it through. */
    private static void world(ClientGameTestContext context, TestServerContext server, String tag) {
        server.runCommand("tp @p 300.5 -60 300.5 0 0");
        server.runCommand("time set 13400");
        context.waitTicks(40);
        String[] trees = {"spruce", "dark_oak", "pine"};
        int[][] at = {{-12, 14}, {-8, 22}, {9, 20}, {14, 12}, {3, 28}, {-3, 30}, {-16, 6}, {17, 24}};
        for (int i = 0; i < at.length; i++) server.runCommand("place feature minecraft:" + trees[i % 3] + " " + (300 + at[i][0]) + " -60 " + (300 + at[i][1]));
        summon(context, server, 9, Form.REAL);
        int id = server.computeOnServer(s -> him(s).getId());
        int[] ended = {-1};

        // The ground comes up while he writes, and opens toward you when it runs.
        look(server, "300.5 -60 300.5 0 6");
        context.waitTicks(10);
        int runs = server.computeOnServer(s -> Dread.command(me(s), him(s), Command.CRACK, 5L, 0.0F, 0.0F, how -> ended[0] = how.ordinal()));
        until(context, id, runs - 6);
        shot(context, tag + "n1_ground_comes_loose");
        until(context, id, runs);
        context.waitTicks(3);
        shot(context, tag + "n2_thrown");
        context.waitTicks(9);
        shot(context, tag + "n3_crack_runs");
        int cracks = context.computeOnClient(c -> dev.dread.client.Cracks.count());
        look(server, "302.7 -60 300.5 14 12");
        context.waitTicks(10);
        shot(context, tag + "n4_crack_opens");
        context.waitTicks(4);
        shot(context, tag + "n5_crack_open");
        context.waitTicks(40);
        shot(context, tag + "n6_crack_cooled");
        if (ended[0] != 0 || cracks == 0) throw new AssertionError("The ground didn't split: " + ended[0] + ", " + cracks);

        // It hits whoever stands on it, and nobody who stepped aside.
        server.runCommand("gamemode survival @p");
        for (double aside : new double[] {0.0, 2.2}) {
            server.runCommand("effect give @p instant_health 1 10 true");
            look(server, "300.5 -60 300.5 0 0");
            context.waitTicks(25);
            float before = server.computeOnServer(s -> me(s).getHealth());
            int in = server.computeOnServer(s -> Dread.command(me(s), him(s), Command.CRACK, 5L, 0.0F, 0.0F, null));
            until(context, id, in);
            context.waitTicks(4);
            look(server, (300.5 + aside) + " -60 300.5 0 0");
            context.waitTicks(24);
            if (aside == 0.0) shot(context, tag + "n7_hit_glass");
            float after = server.computeOnServer(s -> me(s).getHealth());
            LOG.info("DREAD crack {} aside: {} to {}", aside, before, after);
            if (aside == 0.0 ? after >= before : after < before) throw new AssertionError("Standing " + aside + " beside the crack: " + before + " to " + after);
            context.waitTicks(40);
        }
        server.runCommand("gamemode creative @p");

        // The storm, and who is looking down out of it.
        look(server, "300.5 -60 300.5 0 -16");
        ended[0] = -1;
        runs = server.computeOnServer(s -> Dread.command(me(s), him(s), Command.STORM, 5L, 0.0F, 0.0F, how -> ended[0] = how.ordinal()));
        until(context, id, runs);
        for (int i = 0; i < 6; i++) {
            context.waitTicks(i == 0 ? 12 : 9);
            shot(context, tag + "n8_storm_" + i);
            if (i == 1 && !context.computeOnClient(c -> dev.dread.client.SkyEyes.active())) throw new AssertionError("Nobody in the sky");
        }
        context.waitTicks(110);

        // Your head is turned, and he is nearer. He came through a hole.
        look(server, "300.5 -60 290.5 150 10");
        context.waitTicks(10);
        runs = server.computeOnServer(s -> Dread.command(me(s), him(s), Command.TURN, 5L, 0.0F, 0.0F, how -> ended[0] = how.ordinal()));
        until(context, id, runs + 4);
        shot(context, tag + "n9_turned_a");
        context.waitTicks(5);
        shot(context, tag + "n9_turned_b");
        context.waitTicks(4);
        shot(context, tag + "n9_turned_c");
        float yaw = context.computeOnClient(c -> net.minecraft.util.Mth.wrapDegrees(c.player.getYRot()));
        double gap = server.computeOnServer(s -> (double) me(s).distanceTo(him(s)));
        LOG.info("DREAD turned: yaw {}, he is {} away", yaw, gap);
        if (Math.abs(yaw) > 20 || gap > 13) throw new AssertionError("Not turned to him: yaw " + yaw + ", gap " + gap);
        server.runOnServer(s -> him(s).discard());
        context.waitTicks(30);

        // The ghost: mist, and the cold coming in from the edges.
        server.runCommand("time set 18000");
        look(server, "300.5 -60 300.5 0 4");
        summon(context, server, 5, Form.GHOST);
        context.waitTicks(60);
        shot(context, tag + "n10_ghost_cold");
        server.runOnServer(s -> him(s).discard());
        context.waitTicks(20);
        if (context.computeOnClient(c -> dev.dread.client.Cold.frost(1.0F)) < 0.4F) throw new AssertionError("It never got cold");
        server.runCommand("tp @p 0.5 -60 0.5 0 0");
        context.waitTicks(20);
    }

    private static void rest(ClientGameTestContext context, TestServerContext server, String tag) {
        // The game's cave sounds are ours.
        context.runOnClient(c -> {
            var caves = c.getSoundManager().getSoundEvent(net.minecraft.resources.Identifier.withDefaultNamespace("ambient.cave"));
            var random = net.minecraft.util.RandomSource.create();
            java.util.Set<String> all = new java.util.TreeSet<>();
            for (int i = 0; i < 600; i++) all.add(caves.getSound(random).getLocation().toString());
            LOG.info("DREAD cave sounds: {}", all);
            if (all.size() != 20 || !all.stream().allMatch(s -> s.startsWith("leftbehind:cave/"))) throw new AssertionError("Not our cave sounds: " + all);
        });

        // A bolt on its own, seen from the side.
        look(server, "0.5 ~ 0.5 0 -8");
        server.runOnServer(s -> Dread.bolt(me(s), me(s).position().add(5, 0, 16), false));
        context.waitTicks(1);
        shot(context, tag + "t1_bolt");
        context.waitTicks(20);

        // Seeing double.
        server.runOnServer(s -> Dread.frames(me(s), 30));
        context.waitTicks(8);
        shot(context, tag + "t2_double");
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
        shot(context, tag + "t3_tunnel_presence");
        server.runOnServer(s -> Dread.stop(me(s)));
        context.waitTicks(20);
    }

    /** A step to the side, and look him in the chest. */
    private static void face(TestServerContext server) {
        server.runCommand("execute as @p at @s anchored eyes run tp @s ~-1 ~ ~0.8 facing entity @e[type=leftbehind:herobrine,limit=1,sort=nearest] eyes");
        server.runCommand("execute as @p at @s run tp @s ~ ~ ~ ~ ~9");
    }

    private static void look(TestServerContext server, String how) {
        server.runCommand("execute as @p at @s run tp @s " + how);
    }

    private static void shot(ClientGameTestContext context, String name) {
        context.takeScreenshot(TestScreenshotOptions.of(name));
    }

    private static void summon(ClientGameTestContext context, TestServerContext server, int distance, Form form) {
        server.runCommand("execute at @p run summon leftbehind:herobrine ~ ~ ~" + distance + " {Rotation:[180f,0f],NoAI:1b}");
        // Guide mode: he just stands there for the scene instead of reacting to being looked at.
        server.runOnServer(s -> {
            him(s).guide(20 * 60 * 5);
            him(s).setForm(form);
        });
        context.waitTicks(10);
        server.runCommand("execute as @e[type=leftbehind:herobrine] at @s run tp @s ~ ~ ~ 180 0");
        context.waitTicks(10);
    }

    /** With LB_IRIS set (Iris and Sodium on the classpath), switch the given shader pack on. */
    static void shaders(ClientGameTestContext context, String pack) {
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
