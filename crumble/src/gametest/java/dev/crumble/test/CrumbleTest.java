package dev.crumble.test;

import dev.crumble.Config;
import dev.crumble.client.FallingTrees;
import dev.crumble.client.Pieces;
import dev.crumble.client.SettingsScreen;
import java.util.Arrays;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/**
 * Digs at things in the real game and takes pictures. CR_SCENES picks scenes, CR_FILM=1 writes a picture every tick,
 * CR_PACK=file name in resourcepacks/, CR_SHADER=1 waits for Iris (set up in run dir), CR_W/CR_H the size.
 */
public class CrumbleTest implements FabricClientGameTest {
    static int X, Y, Z;
    static final boolean FILM = System.getenv("CR_FILM") != null;
    static ClientGameTestContext c;
    static TestServerContext s;
    static int bad;

    static String p(int x, int y, int z) { return (X + x) + " " + (Y + y) + " " + (Z + z); }
    static void cmd(String t) { s.runCommand(t); }
    static void check(boolean ok, String what) { System.out.println((ok ? "CRUMBLE ok   " : "CRUMBLE FAIL ") + what); if (!ok) bad++; }
    static void shot(String name) { c.takeScreenshot(TestScreenshotOptions.of(name).withDeltaTicks(1.0F).disableCounterPrefix()); }
    static Block at(int x, int y, int z) { return s.computeOnServer(v -> v.overworld().getBlockState(new BlockPos(X + x, Y + y, Z + z)).getBlock()); }
    static int items(String id) {
        return s.computeOnServer(v -> { int n = 0; for (var e : v.overworld().getAllEntities()) if (e instanceof net.minecraft.world.entity.item.ItemEntity i && net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(i.getItem().getItem()).getPath().equals(id)) n += i.getItem().getCount(); return n; })
             + s.computeOnServer(v -> { int n = 0; var inv = v.getPlayerList().getPlayers().getFirst().getInventory(); for (int k = 0; k < inv.getContainerSize(); k++) if (net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(inv.getItem(k).getItem()).getPath().equals(id)) n += inv.getItem(k).getCount(); return n; });
    }
    static void look(double x, double y, double z, double tx, double ty, double tz) {
        double dx = tx - x, dy = ty - y - 1.62, dz = tz - z;
        cmd(String.format(java.util.Locale.ROOT, "tp @p %.3f %.3f %.3f %.3f %.3f", X + x, Y + y, Z + z, Math.toDegrees(Math.atan2(-dx, dz)), -Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz)))));
        c.waitTicks(4);
    }
    /** Lets time pass, taking pictures at these ticks (or at all of them when filming). */
    static void watch(String name, int ticks, int... shots) {
        for (int i = 0; i <= ticks; i++) {
            final int n = i;
            if (FILM) film(name);
            else if (Arrays.stream(shots).anyMatch(k -> k == n)) shot(name + "_" + String.format("%03d", i));
            c.waitTick();
        }
    }
    static int frame;
    static final List<String> HEARD = java.util.Collections.synchronizedList(new java.util.ArrayList<>());
    static final List<java.util.concurrent.CompletableFuture<Void>> WRITING = new java.util.ArrayList<>();
    static volatile String filming = "";

    /** One picture for this tick, without stopping the game for it. */
    static void film(String name) {
        filming = name;
        int n = frame++;
        var written = new java.util.concurrent.CompletableFuture<Void>();
        WRITING.add(written);
        var file = java.nio.file.Path.of(System.getenv("CR_FILM"), String.format("%s_%04d.png", name, n));
        c.runOnClient(mc -> net.minecraft.client.Screenshot.takeScreenshot(mc.gameRenderer.mainRenderTarget(), image -> java.util.concurrent.CompletableFuture.runAsync(() -> {
            try (image) { java.nio.file.Files.createDirectories(file.getParent()); image.writeToFile(file); } catch (java.io.IOException e) { e.printStackTrace(); } finally { written.complete(null); }
        })));
    }

    public static void heard(net.minecraft.client.sounds.SoundManager manager, net.minecraft.client.resources.sounds.SoundInstance s) {
        if (!FILM || filming.isEmpty()) return;
        s.getOrResolve(manager);
        if (s.getSound() == null) return;
        double d = s.isRelative() ? 0 : Minecraft.getInstance().gameRenderer.mainCamera().position().distanceTo(new net.minecraft.world.phys.Vec3(s.getX(), s.getY(), s.getZ()));
        HEARD.add(filming + " " + frame + " " + s.getSound().getLocation() + " " + s.getVolume() + " " + s.getPitch() + " " + d);
    }

    /** The game only digs while it has the mouse, which there is none of here. */
    static void grab() {
        c.runOnClient(mc -> { try { var f = net.minecraft.client.MouseHandler.class.getDeclaredField("mouseGrabbed"); f.setAccessible(true); f.setBoolean(mc.mouseHandler, true); } catch (ReflectiveOperationException e) { throw new RuntimeException(e); } });
    }
    /** Holds the button until the block is gone. */
    static int dig(String name, int x, int y, int z) {
        grab();
        c.getInput().holdKey(o -> o.keyAttack);
        int t = 0;
        while (at(x, y, z) != Blocks.AIR && t < 120) {
            if (FILM) film(name);
            c.waitTick();
            if (++t == 9 && !FILM) shot(name + "_hit");
        }
        c.getInput().releaseKey(o -> o.keyAttack);
        return t;
    }

    @Override
    public void runTest(ClientGameTestContext context) {
        c = context;
        context.getInput().resizeWindow(Integer.parseInt(System.getenv().getOrDefault("CR_W", "1280")), Integer.parseInt(System.getenv().getOrDefault("CR_H", "720")));
        String shader = System.getenv("CR_SHADER");
        if (shader != null) context.runOnClient(mc -> {
            try {
                var dir = mc.gameDirectory.toPath().resolve("shaderpacks");
                java.nio.file.Files.createDirectories(dir);
                var src = java.nio.file.Path.of(shader);
                java.nio.file.Files.copy(src, dir.resolve(src.getFileName()), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                Class<?> iris = Class.forName("net.irisshaders.iris.Iris");
                Object cfg = iris.getMethod("getIrisConfig").invoke(null);
                cfg.getClass().getMethod("setShaderPackName", String.class).invoke(cfg, src.getFileName().toString());
                cfg.getClass().getMethod("setShadersEnabled", boolean.class).invoke(cfg, true);
                cfg.getClass().getMethod("save").invoke(cfg);
                iris.getMethod("reload").invoke(null);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        String pack = System.getenv("CR_PACK");
        if (pack != null) {
            context.runOnClient(mc -> { try { var from = java.nio.file.Path.of(pack); java.nio.file.Files.copy(from, mc.getResourcePackDirectory().resolve(from.getFileName()), java.nio.file.StandardCopyOption.REPLACE_EXISTING); } catch (java.io.IOException e) { throw new RuntimeException(e); } PackRepository r = mc.getResourcePackRepository(); r.reload(); List<String> on = new java.util.ArrayList<>(r.getSelectedIds()); on.add("file/" + java.nio.file.Path.of(pack).getFileName()); r.setSelected(on); mc.options.resourcePacks.clear(); mc.options.resourcePacks.addAll(on); mc.reloadResourcePacks(); });
            context.waitTicks(20);
            context.waitFor(mc -> mc.gui.overlay() == null, 4000);
        }
        List<String> scenes = List.of(System.getenv().getOrDefault("CR_SCENES", "stone,planks,log,glass,leaves,dirt,sand,flower,tree,bigtree,sneak,house,slide,over,settings").split(","));
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            s = world.getServer();
            world.getConnection().waitForChunksRender();
            for (String g : new String[] {"advance_time false", "advance_weather false", "spawn_mobs false", "show_advancement_messages false"}) cmd("gamerule " + g);
            cmd("time set " + System.getenv().getOrDefault("CR_TIME", "2600"));
            BlockPos feet = s.computeOnServer(v -> v.getPlayerList().getPlayers().getFirst().blockPosition());
            X = feet.getX(); Y = feet.getY(); Z = feet.getZ();
            context.runOnClient(mc -> { mc.options.renderDistance().set(8); mc.options.bobView().set(false); });
            cmd("gamemode survival @p");
            cmd("effect give @p minecraft:saturation infinite 0 true");
            cmd("recipe give @p *"); cmd("advancement grant @p everything");
            context.waitTicks(FILM ? 200 : 20);
            context.runOnClient(mc -> mc.gui.toastManager().clear());
            check(!Config.others && !Config.looseGround, "the others are off at first");
            for (String scene : scenes) {
                frame = 0;
                filming = "";
                try {
                    run(scene);
                } catch (RuntimeException e) {
                    e.printStackTrace();
                    check(false, scene + " " + e);
                }
                cmd("kill @e[type=item]");
                cmd("clear @p");
                cmd("fill " + p(-14, 0, -20) + " " + p(14, 14, 0) + " air");
                cmd("fill " + p(-14, 0, 1) + " " + p(14, 14, 12) + " air");
                cmd("fill " + p(-14, -1, -20) + " " + p(14, -1, 12) + " grass_block");
                if (scenes.indexOf(scene) < scenes.size() - 1) context.waitTicks(FILM ? 100 : 60);
            }
            if (FILM) {
                context.waitTicks(10);
                WRITING.forEach(java.util.concurrent.CompletableFuture::join);
                try { java.nio.file.Files.write(java.nio.file.Path.of(System.getenv("CR_FILM"), "heard_" + scenes.getFirst() + ".txt"), HEARD); } catch (java.io.IOException e) { throw new RuntimeException(e); }
            }
            System.out.println("CRUMBLE done, " + bad + " failed");
        }
        if (bad > 0) throw new AssertionError(bad + " checks failed");
    }

    static void one(String name, String block, String tool, boolean wall) {
        if (wall) cmd("fill " + p(-2, 0, -4) + " " + p(2, 2, -4) + " " + block); else cmd("setblock " + p(0, 0, -3) + " " + block);
        cmd("give @p " + tool);
        look(0.5, 0, 0.2, 0.5, wall ? 1.5 : 0.5, wall ? -3 : -2.4);
        c.waitTicks(20);
        int t = dig(name, 0, wall ? 1 : 0, wall ? -4 : -3);
        int n = c.computeOnClient(mc -> Pieces.count());
        System.out.println("CRUMBLE " + name + " took " + t + " ticks, pieces " + n);
        check(n > 6, name + " breaks into pieces");
        watch(name, 60, 0, 2, 5, 10, 18, 40);
        if (FILM) return;
        c.waitTicks(130);
        check(c.computeOnClient(mc -> Pieces.count()) == 0, name + " pieces are gone in the end");
    }

    static void run(String scene) {
        boolean rest = !scene.equals("defaults");
        Config.others = Config.looseGround = rest;
        switch (scene) {
            case "defaults" -> {
                check(Config.glass && Config.leaves && Config.treesFall, "the main three are on");
                String[][] all = {{"stone", "iron_pickaxe", "no"}, {"oak_planks", "iron_axe", "no"}, {"glass", "stick", "yes"}, {"oak_leaves[persistent=true]", "stick", "yes"}, {"oak_log", "iron_axe", "yes"}};
                for (String[] b : all) {
                    cmd("clear @p"); cmd("give @p " + b[1]); cmd("setblock " + p(0, 0, -3) + " " + b[0]);
                    look(0.5, 0, 0.2, 0.5, 0.5, -2.4);
                    c.waitTicks(15);
                    dig(scene, 0, 0, -3);
                    int n = c.computeOnClient(mc -> Pieces.count());
                    check(n > 6 == b[2].equals("yes"), b[0] + " pieces with the first settings: " + n);
                    c.waitTicks(170);
                }
            }
            case "stone" -> one(scene, "stone", "iron_pickaxe", true);
            case "planks" -> one(scene, "oak_planks", "iron_axe", true);
            case "log" -> one(scene, "oak_log", "iron_axe", false);
            case "glass" -> one(scene, "glass", "stick", true);
            case "leaves" -> one(scene, "oak_leaves[persistent=true]", "stick", true);
            case "dirt" -> one(scene, "grass_block", "iron_shovel", false);
            case "sand" -> one(scene, "sand", "iron_shovel", false);
            case "flower" -> one(scene, "poppy", "stick", false);
            case "tree", "bigtree", "sneak" -> {
                boolean big = scene.equals("bigtree");
                if (big) { for (int x = 0; x < 2; x++) for (int z = 0; z < 2; z++) cmd("setblock " + p(x, 0, -6 - z) + " dark_oak_sapling"); }
                for (int i = 0; i < 12; i++) { if (big) cmd("fill " + p(0, 0, -7) + " " + p(1, 0, -6) + " air"); cmd("place feature minecraft:" + (big ? "dark_oak" : "oak") + " " + p(0, 0, -6)); if (at(0, 0, -6) != Blocks.AIR && !big || at(0, 1, -6) == Blocks.DARK_OAK_LOG) break; }
                c.waitTicks(20);
                int before = logs();
                System.out.println("CRUMBLE " + scene + " has logs " + before);
                cmd("give @p diamond_axe");
                look(0.5, 0, -2.6, 0.5, 0.6, -5);
                if (big) {
                    dig(scene, 0, 0, -6);
                    check(c.computeOnClient(mc -> FallingTrees.count()) == 0, "a thick trunk still stands with three of four logs");
                    for (int[] b : new int[][] {{1, -6}, {0, -7}, {1, -7}}) { cmd("setblock " + p(b[0], 0, b[1]) + " stone"); }
                    cmd("setblock " + p(0, 0, -7) + " air"); cmd("setblock " + p(1, 0, -7) + " air"); cmd("setblock " + p(1, 0, -6) + " dark_oak_log");
                    look(1.5, 0, -2.6, 1.5, 0.6, -5);
                    dig(scene, 1, 0, -6);
                } else {
                    if (scene.equals("sneak")) { c.getInput().holdKey(o -> o.keyShift); c.waitTicks(5); }
                    dig(scene, 0, 0, -6);
                }
                c.waitTicks(2);
                if (scene.equals("sneak")) {
                    c.getInput().releaseKey(o -> o.keyShift);
                    check(logs() == before - 1, "crouching cuts one log");
                    return;
                }
                check(c.computeOnClient(mc -> FallingTrees.count()) == 1, scene + " falls");
                check(logs() == 0, scene + " no logs left standing: " + logs());
                look(9.5, 0, -1.5, 0.5, 2.5, -9);
                watch(scene, 95, 6, 16, 24, 30, 34, 38, 41, 44, 48, 54, 70, 90);
                String log = big ? "dark_oak_log" : "oak_log";
                check(items(log) >= before - (big ? 3 : 0), scene + " drops all its wood: " + items(log) + " of " + before);
            }
            case "house" -> {
                cmd("fill " + p(0, 0, -5) + " " + p(0, 4, -5) + " oak_log"); cmd("fill " + p(1, 0, -5) + " " + p(4, 4, -5) + " oak_planks"); cmd("fill " + p(-2, 5, -7) + " " + p(4, 5, -4) + " oak_leaves[persistent=true]");
                cmd("give @p diamond_axe");
                look(0.5, 0, -2.6, 0.5, 0.35, -4);
                c.waitTicks(10);
                int n = logs();
                shot("house");
                dig(scene, 0, 0, -5);
                c.waitTicks(10);
                check(logs() == n - 1, "a house doesn't fall over: " + logs() + " of " + n);
            }
            case "slide" -> {
                cmd("fill " + p(-3, 0, -8) + " " + p(3, 4, -5) + " gravel"); cmd("give @p iron_shovel");
                look(0.5, 0, -2.2, 0.5, 0.5, -4.5);
                dig(scene, 0, 0, -5);
                c.waitTicks(1);
                look(4.5, 1, 2, 0.5, 1.5, -5);
                watch(scene, 90, 2, 6, 12, 24, 45, 90);
                int out = 0;
                for (int x = -4; x <= 4; x++) for (int y = 0; y < 3; y++) for (int z = -4; z <= 1; z++) if (at(x, y, z) == Blocks.GRAVEL) out++;
                check(out > 2, "gravel slides out of the wall: " + out);
                check(items("gravel") + items("flint") <= 3, "and doesn't turn into items: " + items("gravel"));
            }
            case "over" -> {
                cmd("fill " + p(-1, 0, -8) + " " + p(1, 3, -6) + " stone"); cmd("setblock " + p(0, 2, -5) + " dirt"); cmd("setblock " + p(0, 2, -4) + " grass_block"); cmd("setblock " + p(0, 3, -5) + " dirt");
                cmd("give @p iron_shovel");
                look(0.5, 0, -2.0, 0.5, 2.5, -4);
                dig(scene, 0, 2, -4);
                c.waitTicks(40);
                check(at(0, 2, -5) == Blocks.AIR && at(0, 0, -5) != Blocks.AIR, "an overhang of earth drops");
            }
            case "settings" -> {
                c.runOnClient(mc -> mc.player.connection.sendChat("x"));
                c.runOnClient(mc -> mc.gui.setScreen(new SettingsScreen(null)));
                c.waitTicks(5);
                shot("settings");
                boolean[] was = {Config.treesFall, Config.leaves, Config.glass, Config.others, Config.looseGround};
                String[] names = {"Trees", "Leaves", "Glass", "Other blocks", "Loose ground"};
                for (String name : names) press(name);
                boolean[] is = {Config.treesFall, Config.leaves, Config.glass, Config.others, Config.looseGround};
                for (int i = 0; i < 5; i++) check(was[i] != is[i], "the switch works: " + names[i]);
                c.runOnClient(mc -> mc.gui.screen().onClose());
                boolean others = Config.others, trees = Config.treesFall;
                Config.others = !others; Config.treesFall = !trees;
                Config.load();
                check(Config.others == others && Config.treesFall == trees, "and is remembered");
            }
            default -> throw new IllegalArgumentException(scene);
        }
    }

    /** Clicks on this switch as a mouse does. */
    static void press(String name) {
        c.runOnClient(mc -> {
            var w = find(mc.gui.screen(), name);
            if (w == null) throw new AssertionError("no switch " + name);
            w.mouseClicked(new net.minecraft.client.input.MouseButtonEvent(w.getX() + 5, w.getY() + 5, new net.minecraft.client.input.MouseButtonInfo(1, 0)), false);
        });
        c.waitTick();
    }

    static net.minecraft.client.gui.components.AbstractWidget find(net.minecraft.client.gui.components.events.ContainerEventHandler in, String name) {
        for (var e : in.children()) {
            if (e instanceof net.minecraft.client.gui.components.CycleButton<?> b && b.getMessage().getString().startsWith(name + ":")) return b;
            if (e instanceof net.minecraft.client.gui.components.events.ContainerEventHandler more) { var f = find(more, name); if (f != null) return f; }
        }
        return null;
    }

    static int logs() {
        return s.computeOnServer(v -> { int n = 0; for (BlockPos q : BlockPos.betweenClosed(X - 9, Y, Z - 15, X + 9, Y + 14, Z + 3)) if (v.overworld().getBlockState(q).is(net.minecraft.tags.BlockTags.LOGS)) n++; return n; });
    }
}
