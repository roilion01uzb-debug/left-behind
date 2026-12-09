package dev.leftbehind.test;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.core.BlockPos;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * The teaser poster (LB_QUICK=poster): a night path into a forest, Steve from behind with a lantern, the cabin with a
 * lit window, Herobrine far ahead behind a trunk, and a puddle on the path. Vanilla textures, no shader.
 * Local coordinates: f = forward (east, +X), s = side (right, south, +Z).
 */
final class PosterScene {
    private PosterScene() {}

    static int X0, Y0, Z0; // Y0 = feet height on the ground
    static final int W = Integer.parseInt(System.getenv().getOrDefault("POSTER_W", "1600")), H = Integer.parseInt(System.getenv().getOrDefault("POSTER_H", "2400"));

    static String at(double f, double y, double s) {
        return (X0 + f) + " " + (Y0 + y) + " " + (Z0 + s);
    }

    static String bat(int f, int y, int s) {
        return (X0 + f) + " " + (Y0 + y) + " " + (Z0 + s);
    }

    static double pathCenter(double f) {
        return 1.2 * Math.sin(f / 13.0) + 0.6 * Math.sin(f / 5.3 + 1.0);
    }

    static void cmd(TestServerContext server, String c) {
        server.runCommand(c);
    }

    static void run(ClientGameTestContext context, TestServerContext server) {
        cmd(server, "tick freeze");
        cmd(server, "kill @e[type=!minecraft:player]");
        cmd(server, "gamemode spectator @a");
        cmd(server, "time set " + System.getenv().getOrDefault("POSTER_TIME", "14200"));
        cmd(server, "weather clear");
        BlockPos feet = server.computeOnServer(s -> s.getPlayerList().getPlayers().getFirst().blockPosition());
        X0 = feet.getX();
        Y0 = feet.getY();
        Z0 = feet.getZ();
        context.runOnClient(c -> {
            c.options.cloudStatus().set(net.minecraft.client.CloudStatus.OFF);
            c.options.renderDistance().set(10);
            c.options.gamma().set(Double.parseDouble(System.getenv().getOrDefault("POSTER_GAMMA", "0.6")));
            c.options.fov().set(Integer.parseInt(System.getenv().getOrDefault("POSTER_FOV", "60")));
        });
        if (context.computeOnClient(c -> !c.gui.hud.isHidden())) context.runOnClient(c -> c.gui.hud.toggle());

        if ("1".equals(System.getenv("POSTER_ONLYDREAM"))) {
            shaders(context);
            dream(context, server);
            return;
        }
        build(server);
        shaders(context);
        context.waitTicks(60);
        place(context, server);
        context.waitTicks(100);

        String[] cams = System.getenv().getOrDefault("POSTER_CAMS", "-12,3.2,0.2,40,3.5,0.8").split(";");
        int i = 0;
        for (String cam : cams) {
            String[] v = cam.split(",");
            cmd(server, "tp @p " + at(Double.parseDouble(v[0]), Double.parseDouble(v[1]) - 1.62, Double.parseDouble(v[2]))
                    + " facing " + at(Double.parseDouble(v[3]), Double.parseDouble(v[4]), Double.parseDouble(v[5])));
            context.waitTicks(60);
            pose(context);
            context.waitTicks(2);
            context.takeScreenshot(TestScreenshotOptions.of("poster_" + i + "_scene").withSize(W, H).disableCounterPrefix());
            for (String t : System.getenv().getOrDefault("POSTER_TIMES", "").split(",")) {
                if (t.isBlank()) continue;
                cmd(server, "time set " + t);
                context.waitTicks(30);
                context.takeScreenshot(TestScreenshotOptions.of("poster_" + i + "_t" + t).withSize(W, H).disableCounterPrefix());
            }
            cmd(server, "time set " + System.getenv().getOrDefault("POSTER_TIME", "14200"));
            context.waitTicks(20);
            // The same frame with the puddle swapped for magenta wool, to cut the reflection mask in post.
            puddle(server, "minecraft:magenta_concrete");
            context.waitTicks(20);
            context.takeScreenshot(TestScreenshotOptions.of("poster_" + i + "_mask").withSize(W, H).disableCounterPrefix());
            puddle(server, "minecraft:water");
            context.waitTicks(20);
            i++;
        }

        if (!"0".equals(System.getenv("POSTER_DREAM"))) dream(context, server);
    }

    /** With LB_IRIS set (Iris and Sodium on the classpath), switch on the shader pack named by POSTER_SHADER. */
    static void shaders(ClientGameTestContext context) {
        String pack = System.getenv("POSTER_SHADER");
        if (pack == null) return;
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
                dev.leftbehind.LeftBehind.LOGGER.info("POSTER shaders on: {}", src.getFileName());
            } catch (Exception ex) {
                dev.leftbehind.LeftBehind.LOGGER.error("POSTER shaders failed", ex);
            }
        });
        context.waitTicks(100);
    }

    static final List<int[]> PUDDLE = List.of(
            new int[]{-5, -1}, new int[]{-4, -1}, new int[]{-4, 0});

    static void puddle(TestServerContext server, String block) {
        for (int[] p : PUDDLE) cmd(server, "setblock " + bat(p[0], -1, p[1] + (int) Math.round(pathCenter(p[0]))) + " " + block);
    }

    static void build(TestServerContext server) {
        Random r = new Random(7);
        // Ground: grass with podzol and coarse dirt under the trees, the path down the middle.
        cmd(server, "fill " + bat(-30, -1, -40) + " " + bat(100, -1, 40) + " minecraft:grass_block");
        cmd(server, "fill " + bat(-30, 0, -40) + " " + bat(100, 30, 40) + " minecraft:air");
        for (int f = -30; f <= 100; f++) {
            double c = pathCenter(f);
            for (int s = -40; s <= 40; s++) {
                double d = Math.abs(s - c);
                String ground = null;
                if (d < 1.3) ground = f > 6 && r.nextInt(12) == 0 ? "minecraft:coarse_dirt" : "minecraft:dirt_path";
                else if (d < 2.1 && f > 6 && r.nextInt(5) == 0) ground = "minecraft:coarse_dirt";
                else if (d > 3 && f > 6 && r.nextInt(30) == 0) ground = r.nextBoolean() ? "minecraft:podzol" : "minecraft:coarse_dirt";
                if (ground != null) cmd(server, "setblock " + bat(f, -1, s) + " " + ground);
                if (d > 2.2 && ground == null) {
                    int k = r.nextInt(100);
                    if (k < 14) cmd(server, "setblock " + bat(f, 0, s) + " minecraft:short_grass");
                    else if (k < 20) cmd(server, "setblock " + bat(f, 0, s) + " minecraft:fern");
                    else if (k < 21) cmd(server, "setblock " + bat(f, 0, s) + " minecraft:sweet_berry_bush[age=1]");
                }
            }
        }
        puddle(server, "minecraft:water");
        cabin(server);

        // Herobrine's tree, then the forest around the path.
        List<int[]> trees = new ArrayList<>();
        trees.add(new int[]{41, 2});
        cmd(server, "place feature minecraft:dark_oak " + bat(41, 0, 2));
        String[] kinds = {"minecraft:spruce", "minecraft:spruce", "minecraft:pine", "minecraft:dark_oak", "minecraft:oak", "minecraft:spruce", "minecraft:mega_spruce"};
        for (int n = 0; n < 2600 && trees.size() < 260; n++) {
            int f = -26 + r.nextInt(124);
            int s = -38 + r.nextInt(77);
            double d = Math.abs(s - pathCenter(f));
            if (d < 3.2) continue;
            if (f >= 11 && f <= 27 && s >= -16 && s <= -1) continue; // the cabin's clearing
            if (f < -2 && d < 6) continue; // open around the camera
            double a = Math.atan2(s - 0.2, f + 12), dist = Math.hypot(s - 0.2, f + 12);
            if (a > Math.atan2(-13.5, 27) && a < Math.atan2(-5, 27) && dist < 36) continue; // a clear view of the cabin
            if (segDist(f, s, -12, 0.2, 43.5, 4.1) < 4.2 && f < 44) continue; // a clear line to him
            if (segDist(f, s, -12, 0.2, 15, -10.5) < 4.5) continue; // and to the cabin window
            double spacing = f < 20 ? 5.0 : 3.4;
            boolean ok = true;
            for (int[] t : trees) if (Math.hypot(t[0] - f, t[1] - s) < spacing) { ok = false; break; }
            if (!ok) continue;
            trees.add(new int[]{f, s});
            String kind = kinds[r.nextInt(kinds.length)];
            if (kind.endsWith("mega_spruce") && (d < 6 || f < 24)) kind = "minecraft:spruce";
            cmd(server, "place feature " + kind + " " + bat(f, 0, s));
        }
    }

    static double segDist(double px, double py, double ax, double ay, double bx, double by) {
        double dx = bx - ax, dy = by - ay;
        double t = Math.max(0, Math.min(1, ((px - ax) * dx + (py - ay) * dy) / (dx * dx + dy * dy)));
        return Math.hypot(px - ax - t * dx, py - ay - t * dy);
    }

    static void cabin(TestServerContext server) {
        int f0 = 15, f1 = 21, s0 = -12, s1 = -7; // walls
        cmd(server, "fill " + bat(f0, -1, s0) + " " + bat(f1, -1, s1) + " minecraft:cobblestone");
        cmd(server, "fill " + bat(f0, 0, s0) + " " + bat(f1, 2, s1) + " minecraft:spruce_planks hollow");
        for (int[] c : new int[][]{{f0, s0}, {f0, s1}, {f1, s0}, {f1, s1}})
            cmd(server, "fill " + bat(c[0], 0, c[1]) + " " + bat(c[0], 2, c[1]) + " minecraft:spruce_log");
        // Gable roof, ridge running along f.
        for (int k = 0; k < 3; k++) {
            int y = 3 + k;
            cmd(server, "fill " + bat(f0 - 1, y, s0 - 1 + k) + " " + bat(f1 + 1, y, s0 - 1 + k) + " minecraft:dark_oak_stairs[facing=south]");
            cmd(server, "fill " + bat(f0 - 1, y, s1 + 1 - k) + " " + bat(f1 + 1, y, s1 + 1 - k) + " minecraft:dark_oak_stairs[facing=north]");
            if (k < 2) {
                cmd(server, "fill " + bat(f0, y, s0 + k) + " " + bat(f0, y, s1 - k) + " minecraft:spruce_planks");
                cmd(server, "fill " + bat(f1, y, s0 + k) + " " + bat(f1, y, s1 - k) + " minecraft:spruce_planks");
            }
        }
        cmd(server, "fill " + bat(f0 - 1, 6, s0 + 2) + " " + bat(f1 + 1, 6, s1 - 2) + " minecraft:dark_oak_slab");
        cmd(server, "fill " + bat(f0, 5, s0 + 2) + " " + bat(f0, 5, s1 - 2) + " minecraft:spruce_planks");
        cmd(server, "fill " + bat(f1, 5, s0 + 2) + " " + bat(f1, 5, s1 - 2) + " minecraft:spruce_planks");
        // Chimney.
        cmd(server, "fill " + bat(f1 - 1, 3, s0 + 1) + " " + bat(f1 - 1, 7, s0 + 1) + " minecraft:cobblestone");
        // Windows towards the camera (west wall) and the path (south wall), a door on the path side.
        cmd(server, "fill " + bat(f0, 1, -11) + " " + bat(f0, 2, -10) + " minecraft:glass_pane[north=true,south=true]");
        cmd(server, "setblock " + bat(17, 1, s1) + " minecraft:glass_pane[east=true,west=true]");
        cmd(server, "setblock " + bat(20, 1, s1) + " minecraft:glass_pane[east=true,west=true]");
        cmd(server, "setblock " + bat(18, 0, s1) + " minecraft:spruce_door[facing=north,half=lower,hinge=left]");
        cmd(server, "setblock " + bat(18, 1, s1) + " minecraft:spruce_door[facing=north,half=upper,hinge=left]");
        // Inside: warm light, a table with a lantern, a bed.
        cmd(server, "setblock " + bat(16, 0, -9) + " minecraft:crafting_table");
        cmd(server, "setblock " + bat(17, 1, -11) + " minecraft:lantern");
        cmd(server, "setblock " + bat(17, 0, -11) + " minecraft:oak_fence");
        cmd(server, "setblock " + bat(16, 1, -9) + " minecraft:candle[lit=true,candles=3]");
        cmd(server, "setblock " + bat(19, 0, -11) + " minecraft:red_bed[facing=east,part=foot]");
        cmd(server, "setblock " + bat(20, 0, -11) + " minecraft:red_bed[facing=east,part=head]");
        cmd(server, "setblock " + bat(18, 2, -9) + " minecraft:lantern[hanging=true]");
        cmd(server, "setblock " + bat(17, 0, -8) + " minecraft:light[level=15]");
        cmd(server, "setblock " + bat(19, 1, -10) + " minecraft:light[level=15]");
        // A porch light by the door, dim.
        cmd(server, "setblock " + bat(19, 1, s1 + 1) + " minecraft:light[level=6]");
    }

    static void place(ClientGameTestContext context, TestServerContext server) {
        String sp = System.getenv().getOrDefault("POSTER_STEVE", "-2.5,0.4");
        String[] st = sp.split(",");
        double sf = Double.parseDouble(st[0]), ss = Double.parseDouble(st[1]);
        // A held lantern is a few pixels in a mob's hand: hang a real one from his right hand instead, lit.
        String lp = System.getenv().getOrDefault("POSTER_LANTERN", "-0.55,0.19,0.06,0.5");
        String[] l = lp.split(",");
        double ls = Double.parseDouble(l[3]);
        cmd(server, "summon minecraft:block_display " + at(sf + Double.parseDouble(l[0]), Double.parseDouble(l[1]), ss + Double.parseDouble(l[2]))
                + " {block_state:{Name:\"minecraft:lantern\",Properties:{hanging:\"true\"}},brightness:{sky:15,block:15},"
                + "transformation:{left_rotation:[0f,0f,0f,1f],right_rotation:[0f,0f,0f,1f],translation:[0f,0f,0f],scale:[" + ls + "f," + ls + "f," + ls + "f]}}");
        // A display entity only gets its look on a client tick: let the world run a moment, then freeze it again.
        cmd(server, "tick unfreeze");
        context.waitTicks(10);
        cmd(server, "tick freeze");
        cmd(server, "kill @e[type=!minecraft:player,type=!minecraft:block_display]");
        context.waitTicks(5);
        String fp = System.getenv().getOrDefault("POSTER_FALLING", "-0.3,0.13,0.33");
        String[] fl = fp.split(",");
        cmd(server, "summon minecraft:falling_block " + at(sf + Double.parseDouble(fl[0]), Double.parseDouble(fl[1]), ss + Double.parseDouble(fl[2]))
                + " {BlockState:{Name:\"minecraft:lantern\"},NoGravity:1b,Time:1,DropItem:0b}");
        cmd(server, "summon leftbehind:original_steve " + at(sf, 0, ss) + " {NoAI:1b,Silent:1b,Rotation:[-88f,0f],PersistenceRequired:1b}");
        cmd(server, "item replace entity @e[type=leftbehind:original_steve] weapon.offhand with minecraft:air");

        // The lantern's light, where his hand is.
        cmd(server, "setblock " + bat((int) Math.floor(sf), 1, (int) Math.floor(ss + 0.6)) + " minecraft:light[level=14]");
        dev.leftbehind.LeftBehind.LOGGER.info("POSTER displays={}", (Object) server.computeOnServer(sv -> { int n = 0; for (var e : sv.overworld().getAllEntities()) if (e instanceof net.minecraft.world.entity.Display.BlockDisplay) n++; return n; }));
        String hp = System.getenv().getOrDefault("POSTER_HIM", "43.5,4.1");
        String[] h = hp.split(",");
        cmd(server, "summon leftbehind:herobrine " + at(Double.parseDouble(h[0]), 0, Double.parseDouble(h[1])) + " {NoAI:1b,Silent:1b,Rotation:[90f,0f],PersistenceRequired:1b}");
    }

    /** Holds the poses: Steve mid-stride facing down the path, Herobrine facing back up it. */
    static void pose(ClientGameTestContext context) {
        float stride = Float.parseFloat(System.getenv().getOrDefault("POSTER_STRIDE", "4.72"));
        context.runOnClient(c -> {
            for (var e : c.level.entitiesForRendering()) {
                if (e instanceof dev.leftbehind.entity.OriginalSteve steve) {
                    rot(steve, -88f, -84f, 6f);
                    // Equipment changes aren't sent while the server is frozen: give it to him here.

                    dev.leftbehind.LeftBehind.LOGGER.info("POSTER steve main={} right={} arm={} frozen={}", steve.getMainHandItem(), steve.getItemHeldByArm(net.minecraft.world.entity.HumanoidArm.RIGHT), steve.getMainArm(), c.level.tickRateManager().isEntityFrozen(steve));
                    try {
                        var ws = net.minecraft.world.entity.WalkAnimationState.class;
                        for (String name : new String[]{"speed", "speedOld"}) {
                            var fld = ws.getDeclaredField(name);
                            fld.setAccessible(true);
                            fld.setFloat(steve.walkAnimation, 0.42f);
                        }
                        var pos = ws.getDeclaredField("position");
                        pos.setAccessible(true);
                        pos.setFloat(steve.walkAnimation, stride);
                    } catch (ReflectiveOperationException ex) {
                        throw new RuntimeException(ex);
                    }
                } else if (e instanceof net.minecraft.world.entity.item.FallingBlockEntity fb) {
                    try {
                        var bs = net.minecraft.world.entity.item.FallingBlockEntity.class.getDeclaredField("blockState");
                        bs.setAccessible(true);
                        bs.set(fb, net.minecraft.world.level.block.Blocks.LANTERN.defaultBlockState());
                    } catch (ReflectiveOperationException ex) {
                        throw new RuntimeException(ex);
                    }
                } else if (e instanceof net.minecraft.world.entity.Display d) {
                    try {
                        var rs = net.minecraft.world.entity.Display.class.getDeclaredField("renderState");
                        rs.setAccessible(true);
                        dev.leftbehind.LeftBehind.LOGGER.info("POSTER display at {} state={} steve-rel x={}", d.position(), rs.get(d), d.getX() - X0);
                    } catch (ReflectiveOperationException ex) {
                        throw new RuntimeException(ex);
                    }
                } else if (e instanceof dev.leftbehind.entity.Herobrine him) {
                    rot(him, 95f, 100f, 2f);
                }
            }
        });
    }

    static void rot(net.minecraft.world.entity.LivingEntity e, float body, float head, float pitch) {
        e.setYRot(body);
        e.yRotO = body;
        e.yBodyRot = body;
        e.yBodyRotO = body;
        e.yHeadRot = head;
        e.yHeadRotO = head;
        e.setXRot(pitch);
        e.xRotO = pitch;
    }

    /** The other world, seen from low down looking up: flipped in post, it is what the puddle shows. */
    static void dream(ClientGameTestContext context, TestServerContext server) {
        cmd(server, "tick unfreeze");
        cmd(server, "execute as @p at @p run leftbehind crossing visit");
        // Midday in the dream, held there.
        server.runOnServer(s -> {
            try {
                var m = dev.leftbehind.dream.Crossing.class.getDeclaredMethod("setClock", net.minecraft.server.MinecraftServer.class, long.class, boolean.class, float.class);
                m.setAccessible(true);
                m.invoke(null, s, Long.parseLong(System.getenv().getOrDefault("POSTER_DREAMTIME", "5000")), true, 0f);
            } catch (ReflectiveOperationException ex) {
                throw new RuntimeException(ex);
            }
        });
        context.runOnClient(c -> c.options.cloudStatus().set(net.minecraft.client.CloudStatus.FANCY));
        context.waitTicks(300);
        BlockPos p = server.computeOnServer(s -> s.getPlayerList().getPlayers().getFirst().blockPosition());
        dev.leftbehind.LeftBehind.LOGGER.info("POSTER dream at {} in {}", p, server.computeOnServer(s -> s.getPlayerList().getPlayers().getFirst().level().dimension()));
        context.takeScreenshot(TestScreenshotOptions.of("poster_dream_arrive").withSize(800, 1200).disableCounterPrefix());
        String[] views = System.getenv().getOrDefault("POSTER_DREAMVIEWS", "0,0.4,14,0,9,0;6,0.4,18,0,6,-6;-8,0.4,10,0,14,-4").split(";");
        int i = 0;
        for (String v : views) {
            String[] a = v.split(",");
            cmd(server, "execute in leftbehind:world_that_left_behind run tp @p " + (p.getX() + Double.parseDouble(a[0])) + " " + (p.getY() + Double.parseDouble(a[1])) + " "
                    + (p.getZ() + Double.parseDouble(a[2])) + " facing " + (p.getX() + Double.parseDouble(a[3])) + " " + (p.getY() + Double.parseDouble(a[4])) + " "
                    + (p.getZ() + Double.parseDouble(a[5])));
            context.waitTicks(200);
            context.takeScreenshot(TestScreenshotOptions.of("poster_dream_" + i++).withSize(W, H).disableCounterPrefix());
        }
    }
}
