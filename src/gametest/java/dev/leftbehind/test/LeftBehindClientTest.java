package dev.leftbehind.test;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;

/**
 * Starts a real singleplayer world, walks through the main features and takes screenshots.
 * Run with: ./gradlew runClientGameTest
 */
public class LeftBehindClientTest implements FabricClientGameTest {
    private static final String STEVE = "@e[type=leftbehind:original_steve,limit=1,sort=nearest]";
    private static final String HIM = "@e[type=leftbehind:herobrine,limit=1,sort=nearest]";

    private static void zoom(ClientGameTestContext context, int fov) {
        context.runOnClient(client -> client.options.fov().set(fov));
    }

    private static void hud(ClientGameTestContext context, boolean visible) {
        context.runOnClient(client -> {
            if (client.gui.hud.isHidden() == visible) client.gui.hud.toggle();
        });
    }

    /** A short run of just the ladder, logging what Steve's goals are doing (LB_QUICK=ladder). */
    private static void ladderDebug(ClientGameTestContext context, TestServerContext server) {
        server.runCommand("gamemode creative @a");
        server.runCommand("time set noon");
        server.runCommand("leftbehind settings hunt false");
        server.runCommand("leftbehind summon");
        context.waitTicks(20);
        if (System.getenv("LB_RESPAWN") != null) {
            // Like the full test: he has things with him, you go somewhere new, and he is summoned again.
            server.runOnServer(s -> {
                var steve = dev.leftbehind.story.StoryDirector.findSteve(s.overworld());
                steve.work().give(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STICK, 5));
                var m = dev.leftbehind.memory.SteveMemory.get(s);
                m.belongings = steve.work().snapshot();
            });
            server.runCommand("execute at @p run spreadplayers ~ ~-60 0 1 false @p");
            server.runCommand("leftbehind summon");
            context.waitTicks(20);
        }
        server.runCommand("execute as @a at @s run tp @s ~ ~ ~ 90 0");
        server.runCommand("execute at @p run fill ~-3 ~ ~-4 ~-12 ~6 ~4 stone");
        server.runCommand("execute at @p run fill ~-2 ~ ~ ~-2 ~6 ~ ladder[facing=east]");
        server.runCommand("execute at @p run tp " + STEVE + " ~ ~ ~");
        server.runCommand("execute at @p run tp @p ~-5 ~7 ~ -90 30");
        context.waitTicks(10);
        context.runOnClient(client -> client.player.connection.sendChat("steve follow me"));
        context.waitTicks(40);
        server.runOnServer(s -> dev.leftbehind.story.StoryDirector.findSteve(s.overworld())
                .orderFollow(s.getPlayerList().getPlayers().getFirst()));
        for (int i = 0; i < 30; i++) {
            server.runOnServer(LeftBehindClientTest::ladderLog);
            context.waitTicks(20);
        }
        context.takeScreenshot("ladder_debug");
    }

    private static void ladderLog(net.minecraft.server.MinecraftServer s) {
        var steve = dev.leftbehind.story.StoryDirector.findSteve(s.overworld());
        var player = s.getPlayerList().getPlayers().getFirst();
        if (steve == null) return;
        StringBuilder goals = new StringBuilder();
        steve.getGoalSelector().getAvailableGoals().forEach(g -> {
            if (g.isRunning()) goals.append(g.getGoal().getClass().getSimpleName()).append(' ');
        });
        var path = steve.getNavigation().createPath(player, 1);
        dev.leftbehind.LeftBehind.LOGGER.info("LADDER at {} ticks {} entityTicking {} noAi {} immobile {} player {} goals [{}] path {} reach {} nav {} body {} moves {} climbable {} ladder below player {}",
                steve.position(), steve.tickCount, s.overworld().isPositionEntityTicking(steve.blockPosition()), steve.isNoAi(),
                steve.isSleeping(), player.position(), goals, path == null ? "null" : path.getNodeCount() + " to " + path.getTarget(),
                path != null && path.canReach(), steve.getNavigation().isDone() ? "done" : "moving",
                steve.body().describe(), steve.moves().describe(), steve.onClimbable(),
                s.overworld().getBlockState(player.blockPosition().offset(3, -7, 0)).getBlock());
        var nav = steve.getNavigation();
        var mc = steve.getMoveControl();
        dev.leftbehind.LeftBehind.LOGGER.info("LADDER2 navPath {} next {} stuck {} wanted {} {} {} hasWanted {} delta {} speed {} jumping {} onGround {} sprint {} pose {}",
                nav.getPath() == null ? "null" : nav.getPath().getNextNodeIndex() + "/" + nav.getPath().getNodeCount(),
                nav.getPath() == null || nav.getPath().isDone() ? "-" : nav.getPath().getNextNodePos(), nav.isStuck(),
                mc.getWantedX(), mc.getWantedY(), mc.getWantedZ(), mc.hasWanted(), steve.getDeltaMovement(), steve.getSpeed(),
                steve.isJumping(), steve.onGround(), steve.isSprinting(), steve.getPose());
        StringBuilder near = new StringBuilder();
        for (var e : s.overworld().getEntities(steve, steve.getBoundingBox().inflate(3))) {
            near.append(e.getType().toShortString()).append(String.format("@%.1f,%.1f,%.1f ", e.getX(), e.getY(), e.getZ()));
        }
        dev.leftbehind.LeftBehind.LOGGER.info("LADDER3 yRot {} head {} body {} zza {} xxa {} near [{}]",
                steve.getYRot(), steve.getYHeadRot(), steve.yBodyRot, steve.zza, steve.xxa, near);
    }

    /** Puts you this far from Steve, where nothing is in the way, looking at him. */
    private static void seeSteve(net.minecraft.server.MinecraftServer s, int away) {
        var steve = dev.leftbehind.story.StoryDirector.findSteve(s.overworld());
        if (steve != null) see(s, steve.position().add(0, 0.8, 0), away, 0, 3);
    }

    /** Puts you this far from a spot, from this angle on (radians) and up to this high over the ground, wherever the view is clear. */
    static void see(net.minecraft.server.MinecraftServer s, net.minecraft.world.phys.Vec3 to, int away, double from, int up) {
        var level = s.overworld();
        for (int far = away; far > 2; far--) for (int h = 0; h <= up; h++) for (int k = 0; k < 24; k++) {
            double a = from + (k % 2 == 0 ? 1 : -1) * (k + 1) / 2 * Math.PI / 12;
            int x = (int) Math.floor(to.x + Math.cos(a) * far);
            int z = (int) Math.floor(to.z + Math.sin(a) * far);
            int y = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) + h;
            var feet = new net.minecraft.core.BlockPos(x, y, z);
            if (!level.getBlockState(feet).getCollisionShape(level, feet).isEmpty() || !level.getBlockState(feet.above()).isAir()) continue;
            var eye = new net.minecraft.world.phys.Vec3(x + 0.5, y + 1.62, z + 0.5);
            var hit = level.clip(new net.minecraft.world.level.ClipContext(eye, to, net.minecraft.world.level.ClipContext.Block.COLLIDER,
                    net.minecraft.world.level.ClipContext.Fluid.ANY, me(s)));
            if (hit.getType() != net.minecraft.world.phys.HitResult.Type.MISS && hit.getLocation().distanceToSqr(to) > 1) continue;
            me(s).getAbilities().flying = h > 0;
            me(s).onUpdateAbilities();
            s.getCommands().performPrefixedCommand(s.createCommandSourceStack(),
                    "tp @a " + (x + 0.5) + " " + y + " " + (z + 0.5) + " facing " + to.x + " " + to.y + " " + to.z);
            return;
        }
    }

    /**
     * Steve's nights, in a real world (LB_QUICK=night, LB_SEED for another one): with no house to go to he makes a fire
     * near you and sits by it, and in the morning he finds a place for his house even where nothing is flat, and builds it.
     */
    private static void nightRun(ClientGameTestContext context, TestServerContext server) {
        server.runCommand("gamemode creative @a");
        server.runCommand("leftbehind settings hunt false");
        server.runCommand("gamerule spawn_monsters false");
        server.runCommand("time set 9000");
        // LB_BIOME: straight to the nearest forest (or whatever) instead of wherever the world starts.
        String biome = System.getenv("LB_BIOME");
        if (biome != null) {
            log("the nearest {}: {}", biome, server.computeOnServer(s -> {
                var level = s.overworld();
                var key = net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.BIOME, net.minecraft.resources.Identifier.withDefaultNamespace(biome));
                var found = level.findClosestBiome3d(b -> b.is(key), me(s).blockPosition(), 6400, 32, 64);
                if (found == null) return "none";
                var at = found.getFirst();
                // A way in from the edge.
                int x = at.getX() + Integer.signum(at.getX() - me(s).getBlockX()) * 40;
                int z = at.getZ() + Integer.signum(at.getZ() - me(s).getBlockZ()) * 40;
                level.getChunk(x >> 4, z >> 4);
                int y = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
                s.getCommands().performPrefixedCommand(s.createCommandSourceStack(), "tp @a " + x + " " + y + " " + z);
                return x + " " + y + " " + z;
            }));
            context.waitTicks(300);
        }
        // Trust stays where it starts (20): he works for you all the same.
        server.runCommand("leftbehind summon");
        server.runCommand("execute as @a at @s run spawnpoint @s ~ ~ ~");
        context.waitTicks(100);
        String sites = server.computeOnServer(s -> {
            var level = s.overworld();
            var steve = dev.leftbehind.story.StoryDirector.findSteve(level);
            var build = steve.work().chores().build();
            var p = me(s).blockPosition();
            int all = 0;
            int flat = 0;
            int slope = 0;
            long started = System.nanoTime();
            StringBuilder none = new StringBuilder();
            for (int dx = -96; dx <= 96; dx += 32) for (int dz = -96; dz <= 96; dz += 32) {
                int y = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.OCEAN_FLOOR, p.getX() + dx, p.getZ() + dz);
                var at = new net.minecraft.core.BlockPos(p.getX() + dx, y, p.getZ() + dz);
                if (!level.hasChunkAt(at)) continue;
                all++;
                var site = build.homeSite(level, at);
                if (site == null) none.append(' ').append(at.toShortString()).append(';');
                else if (site.work() == 0 && site.trees() == 0) flat++;
                else slope++;
            }
            return all + " places looked at: flat " + flat + ", a slope he can level " + slope + ", nowhere" + none
                    + " (" + (System.nanoTime() - started) / 1000000 / Math.max(1, all) + " ms each)";
        });
        log("house sites: {}", sites);
        // Everything he'd have by the second evening, so the house is the next thing he wants. But first, a night without one.
        server.runOnServer(s -> {
            var memory = memory(s);
            memory.setCounter("steve_age", 20 * 60 * 30);
            memory.setCounter("home_tries", 4);
            memory.setCounter("home_tried_at", s.overworld().getGameTime());
            var w = dev.leftbehind.story.StoryDirector.findSteve(s.overworld()).work();
            for (var st : new net.minecraft.world.item.ItemStack[]{
                    new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_PICKAXE), new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_SWORD),
                    new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STONE_AXE), new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.SHIELD),
                    new net.minecraft.world.item.ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(net.minecraft.resources.Identifier.withDefaultNamespace("white_bed"))), new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.FURNACE),
                    new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.CRAFTING_TABLE), new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.COOKED_BEEF, 16),
                    new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.TORCH, 24), new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.COAL, 12),
                    new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.OAK_LOG, 40), new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.OAK_PLANKS, 64),
                    new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.OAK_PLANKS, 64), new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.COBBLESTONE, 48)}) {
                // LB_NOWOOD: he has to build with what grows here.
                if (System.getenv("LB_NOWOOD") != null && (st.is(net.minecraft.tags.ItemTags.LOGS) || st.is(net.minecraft.tags.ItemTags.PLANKS))) continue;
                w.give(st);
            }
        });
        boolean onlyHouse = System.getenv("LB_ONLYHOUSE") != null;
        // LB_TREETOP: you spend that night up in the nearest tree.
        String up = System.getenv("LB_TREETOP") == null ? "no" : server.computeOnServer(s -> {
            var level = s.overworld();
            BlockPos at = me(s).blockPosition();
            for (int r = 2; r < 40; r++) for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++) {
                if (Math.max(Math.abs(dx), Math.abs(dz)) != r) continue;
                BlockPos top = level.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, at.offset(dx, 0, dz));
                if (!level.getBlockState(top.below()).is(net.minecraft.tags.BlockTags.LEAVES)) continue;
                me(s).teleportTo(top.getX() + 0.5, top.getY(), top.getZ() + 0.5);
                return top.toShortString() + ", ground at " + dev.leftbehind.story.Places.groundY(level, top.getX(), top.getZ());
            }
            return "no tree";
        });
        log("up in a tree: {}", up);
        if (!onlyHouse) server.runCommand("time set 13200");
        boolean sat = onlyHouse;
        for (int i = 0; i < 120 && !sat; i++) {
            context.waitTicks(20);
            sat = server.computeOnServer(s -> dev.leftbehind.story.StoryDirector.findSteve(s.overworld()).work().chores().together().sitting());
        }
        log("a night without a house: sat by a fire {} ({})", sat, server.computeOnServer(s -> "job " + dev.leftbehind.story.StoryDirector.findSteve(s.overworld()).work().jobName()));
        // Long enough for him to say something, and to see that he stays sitting.
        if (!onlyHouse) context.waitTicks(20 * 15);
        server.runCommand("time set 12850"); // light enough for a picture
        server.runOnServer(s -> seeSteve(s, 5));
        context.waitTicks(30);
        context.takeScreenshot("110_the_fire");
        boolean still = onlyHouse || server.computeOnServer(s -> dev.leftbehind.story.StoryDirector.findSteve(s.overworld()).getState() == dev.leftbehind.entity.OriginalSteve.STATE_SIT);
        if (!sat || !still) throw new AssertionError("No fire for a night without a house: sat " + sat + ", still sitting " + still);

        // Morning: his own house, wherever he can put one.
        server.runCommand("time set 500");
        server.runOnServer(s -> memory(s).setCounter("home_tries", 0));
        boolean built = false;
        boolean away = false;
        boolean blocked = false;
        // LB_ONLYSHELTER: straight to what you ask for.
        boolean onlyShelter = System.getenv("LB_ONLYSHELTER") != null;
        for (int i = 0; i < 480 && !built && !onlyShelter; i++) {
            context.waitTicks(20);
            built = server.computeOnServer(s -> dev.leftbehind.entity.SteveHome.built(memory(s)));
            final int at = i + 1;
            // You find something to do a little way off. He finishes his house all the same.
            if (!away) away = server.computeOnServer(s -> {
                var o = dev.leftbehind.entity.SteveHome.origin(memory(s));
                if (o == null) return false;
                for (int k = 0; k < 16; k++) {
                    int x = o.getX() + (int) Math.round(Math.cos(k * Math.PI / 8) * 30);
                    int z = o.getZ() + (int) Math.round(Math.sin(k * Math.PI / 8) * 30);
                    int y = s.overworld().getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
                    if (!s.overworld().getFluidState(new net.minecraft.core.BlockPos(x, y - 1, z)).isEmpty()) continue;
                    s.getCommands().performPrefixedCommand(s.createCommandSourceStack(), "tp @a " + x + " " + y + " " + z);
                    log("you go to {}, {}, {}, 30 blocks from his house", x, y, z);
                    return true;
                }
                return true;
            });
            // LB_BLOCKDOOR: something in his doorway while the walls go up, and he still needs wood from outside.
            if (System.getenv("LB_BLOCKDOOR") != null && !blocked) blocked = server.computeOnServer(s -> {
                var level = s.overworld();
                var memory = memory(s);
                var o = dev.leftbehind.entity.SteveHome.origin(memory);
                var f = dev.leftbehind.entity.SteveHome.front(level, memory);
                var c = dev.leftbehind.entity.SteveHome.center(memory);
                if (o == null || c == null) return false;
                int walls = 0;
                for (var q : BlockPos.betweenClosed(o.above(), o.offset(6, 1, 6))) if (level.getBlockState(q).is(net.minecraft.tags.BlockTags.PLANKS)) walls++;
                if (walls < 14) return false;
                level.setBlock(c.relative(f, 3).above(), Blocks.DIRT.defaultBlockState(), 3);
                log("his doorway is blocked at {}", c.relative(f, 3).above().toShortString());
                return true;
            });
            if (i % 15 == 14) server.runOnServer(s -> {
                logSteve(s, "NIGHT s=" + at);
                log("NIGHT s={} work {}, scene {}, episode {}, you {} at {}", at,
                        dev.leftbehind.story.StoryDirector.findSteve(s.overworld()).work().describe(s.overworld()), dev.leftbehind.story.Scenes.busy(), memory(s).mood().inEpisode(),
                        dev.leftbehind.entity.Company.doing(me(s)), me(s).blockPosition().toShortString());
            });
            if (i % 30 == 29) log("the house after {} s: {}", i + 1, server.computeOnServer(s -> {
                var steve = dev.leftbehind.story.StoryDirector.findSteve(s.overworld());
                return steve.work().chores().build().progress() + ", job " + steve.work().jobName() + ", he's at " + steve.blockPosition().toShortString();
            }));
            // By day the whole time, or he goes to sleep on it.
            if (i % 60 == 59) server.runCommand("time set 1000");
        }
        String house = server.computeOnServer(s -> {
            var level = s.overworld();
            var memory = memory(s);
            var build = dev.leftbehind.story.StoryDirector.findSteve(level).work().chores().build();
            var step = dev.leftbehind.entity.SteveHome.doorstep(level, memory);
            java.util.function.Predicate<net.minecraft.core.BlockPos> air = q -> level.getBlockState(q).getCollisionShape(level, q).isEmpty();
            // The ground there may be a block higher: a step up is a way out as well.
            boolean open = step != null && air.test(step.above()) && (air.test(step)
                    || air.test(step.above(2)) && air.test(step.above(2).relative(dev.leftbehind.entity.SteveHome.front(level, memory).getOpposite())));
            if (step != null && !open) for (int y = 3; y >= -1; y--) {
                StringBuilder row = new StringBuilder();
                for (int d = -1; d <= 4; d++) {
                    var q = step.relative(dev.leftbehind.entity.SteveHome.front(level, memory), d - 1).above(y);
                    row.append(level.getBlockState(q).getBlock().getName().getString()).append(" | ");
                }
                log("in front of the door, y {}: {}", y, row);
            }
            // Nothing of his scaffolding left against the walls.
            int left = 0;
            var o = dev.leftbehind.entity.SteveHome.origin(memory);
            if (o != null) for (var q : net.minecraft.core.BlockPos.betweenClosed(o.offset(-2, 1, -2), o.offset(8, 6, 8))) {
                boolean outside = q.getX() < o.getX() || q.getX() > o.getX() + 6 || q.getZ() < o.getZ() || q.getZ() > o.getZ() + 6 || q.getY() > o.getY() + 3;
                if (outside && level.getBlockState(q).is(net.minecraft.world.level.block.Blocks.COBBLESTONE)) left++;
            }
            return "scaffolding left " + left + ", standing " + Math.round(build.homeIntact(level, memory) * 100) + "%, doorstep " + (step == null ? "none" : step.toShortString()) + " open " + open;
        });
        log("his house: built {}, {}", built, house);
        server.runCommand("time set 3000");
        server.runOnServer(s -> {
            var memory = memory(s);
            var c = dev.leftbehind.entity.SteveHome.center(memory);
            var f = dev.leftbehind.entity.SteveHome.front(s.overworld(), memory);
            if (c == null || f == null) return;
            // The front and a side, with the ground it stands on.
            var corner = c.relative(f, 3).relative(f.getClockWise(), 3);
            see(s, net.minecraft.world.phys.Vec3.atCenterOf(corner), 9, Math.atan2(corner.getZ() - c.getZ(), corner.getX() - c.getX()), 4);
        });
        context.waitTicks(60);
        context.takeScreenshot("111_the_house");
        if (!onlyShelter && (!built || !house.contains("open true") || !house.contains("left 0,") || !house.contains("standing 100%"))) throw new AssertionError("No house he can get into: built " + built + ", " + house);

        // And what you ask for: a shelter, right here, wherever this is.
        server.runCommand("time set 1000");
        server.runOnServer(s -> {
            me(s).getAbilities().flying = false;
            me(s).onUpdateAbilities();
        });
        server.runCommand("execute at " + STEVE + " run tp @a ~ ~ ~");
        context.waitTicks(20);
        long before = server.computeOnServer(s -> memory(s).counter("builds_done"));
        long askedAt = server.computeOnServer(s -> s.overworld().getGameTime());
        boolean asked = server.computeOnServer(s -> dev.leftbehind.story.StoryDirector.findSteve(s.overworld()).work().chores().build()
                .start(s.overworld(), memory(s), me(s), "shelter"));
        boolean shelter = false;
        for (int i = 0; i < 150 && asked && !shelter; i++) {
            context.waitTicks(20);
            shelter = server.computeOnServer(s -> memory(s).counter("builds_done") > before);
        }
        log("a shelter when you ask: started {}, finished {} after {} s ({})", asked, shelter, server.computeOnServer(s -> (s.overworld().getGameTime() - askedAt) / 20), server.computeOnServer(s ->
                dev.leftbehind.story.StoryDirector.findSteve(s.overworld()).work().chores().build().progress()));
        if (asked && !shelter) throw new AssertionError("He never finished the shelter you asked for");
        log("night test done");
    }

    /** Steve on his own for a while, fast-forwarded, logging how far he gets (LB_QUICK=survival). */
    private static void survivalRun(ClientGameTestContext context, TestServerContext server) {
        server.runCommand("gamemode creative @a");
        server.runCommand("time set 1000");
        server.runCommand("leftbehind settings hunt false");
        server.runCommand("leftbehind summon");
        context.waitTicks(20);
        server.runOnServer(s -> dev.leftbehind.memory.SteveMemory.get(s).setCounter("steve_age", 20 * 60 * 4));
        // The player's home: where they respawn (Steve builds his own house near it).
        server.runCommand("execute as @a at @s run spawnpoint @s ~ ~ ~");
        if (System.getenv("LB_MINE") != null) {
            // Straight to a mining trip: a stone pickaxe, torches and food, and "go get iron".
            server.runOnServer(s -> {
                var steve = dev.leftbehind.story.StoryDirector.findSteve(s.overworld());
                var w = steve.work();
                w.give(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STONE_PICKAXE));
                w.give(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STONE_SWORD));
                w.give(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STONE_AXE));
                w.give(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.TORCH, 16));
                w.give(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.COOKED_BEEF, 8));
                w.give(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.FURNACE));
                w.give(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.COBBLESTONE, 16));
                boolean went = w.goals().goMine(s.overworld(), dev.leftbehind.memory.SteveMemory.get(s), s.getPlayerList().getPlayers().getFirst(),
                        System.getenv("LB_MINE"));
                dev.leftbehind.LeftBehind.LOGGER.info("MINE ordered {}: {}", System.getenv("LB_MINE"), went);
            });
        }
        int total = Integer.parseInt(System.getenv().getOrDefault("LB_SURVIVAL_TICKS", "24000"));
        long started = System.currentTimeMillis();
        for (int done = 0; done < total; done += 1200) {
            server.runCommand("tick sprint 1200");
            waitFor(context, server, 20 * 60 * 10, s -> !s.tickRateManager().isSprinting());
            final int at = done + 1200;
            server.runOnServer(s -> logSteve(s, "SURVIVAL t=" + at));
        }
        dev.leftbehind.LeftBehind.LOGGER.info("SURVIVAL took {} s real time", (System.currentTimeMillis() - started) / 1000);
        server.runCommand("execute at " + STEVE + " anchored eyes rotated ~ 0 run tp @a ^ ^ ^4 facing entity " + STEVE + " eyes");
        context.waitTicks(40);
        context.takeScreenshot("survival_end");
    }

    private static void logSteve(net.minecraft.server.MinecraftServer s, String tag) {
        var steve = dev.leftbehind.story.StoryDirector.findSteve(s.overworld());
        var m = dev.leftbehind.memory.SteveMemory.get(s);
        if (steve == null) {
            dev.leftbehind.LeftBehind.LOGGER.info("{} no Steve (dead {})", tag, m.steveDead);
            return;
        }
        var w = steve.work();
        var g = w.goals();
        int ironNear = 0;
        for (var pos : net.minecraft.core.BlockPos.betweenClosed(steve.blockPosition().offset(-8, -8, -8), steve.blockPosition().offset(8, 8, 8))) {
            if (s.overworld().getBlockState(pos).is(net.minecraft.tags.BlockTags.IRON_ORES)) ironNear++;
        }
        dev.leftbehind.LeftBehind.LOGGER.info("{} iron ore blocks within 8: {}", tag, ironNear);
        StringBuilder running = new StringBuilder();
        steve.getGoalSelector().getAvailableGoals().forEach(gl -> {
            if (gl.isRunning()) running.append(gl.getGoal().getClass().getSimpleName()).append(' ');
        });
        dev.leftbehind.LeftBehind.LOGGER.info("{} state: goals [{}] target {} onGround {} body {} moves {} talking {} following {} staying {} nav {}",
                tag, running, steve.getTarget() == null ? "-" : steve.getTarget().getType().toShortString(), steve.onGround(),
                steve.body().describe(), steve.moves().describe(), steve.isTalking(), steve.followingId() != null, steve.isStaying(),
                steve.getNavigation().isDone() ? "done" : "moving");
        StringBuilder all = new StringBuilder();
        for (var st : w.snapshot()) {
            if (!st.isEmpty()) all.append(st.getCount()).append(' ').append(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(st.getItem()).getPath()).append(", ");
        }
        dev.leftbehind.LeftBehind.LOGGER.info("{} day {} at {} hp {} job {} @ {} goal {} trip {} gear [{}] food {} trips {} carrying [{}] ladder {}",
                tag, s.overworld().getOverworldClockTime() / 24000L, steve.blockPosition().toShortString(), Math.round(steve.getHealth()),
                w.jobName(), w.jobTarget() == null ? "-" : w.jobTarget().toShortString(), g.goal() == null ? "-" : g.goal().what, g.trip() == null ? "-" : g.trip().describe(), g.gear(), g.food(),
                m.counter("trips_done"), all, g.ladder(s.overworld(), m));
    }

    /**
     * The optional AI brain, against a pretend AI server on this computer: what you say goes out with the state of the
     * world, his answer comes back as words and actions, and when the server fails his built-in talk answers instead.
     */
    private static void aiCheck(ClientGameTestContext context, TestServerContext server) {
        java.util.List<String> bodies = java.util.Collections.synchronizedList(new java.util.ArrayList<>());
        boolean[] broken = {false};
        com.sun.net.httpserver.HttpServer http;
        try {
            http = com.sun.net.httpserver.HttpServer.create(new java.net.InetSocketAddress("127.0.0.1", 0), 0);
        } catch (java.io.IOException e) {
            throw new AssertionError("Couldn't start the pretend AI server", e);
        }
        String content = "{\"say\": \"Green. Like the first grass I ever saw. Okay, I'm coming.\", \"actions\": "
                + "[{\"type\": \"follow\"}, {\"type\": \"remember\", \"key\": \"favorite_color\", \"value\": \"green\"}]}";
        // The OpenAI-style answer (Gemini, OpenAI, OpenRouter, Ollama).
        http.createContext("/v1/chat/completions", ex -> {
            bodies.add(new String(ex.getRequestBody().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8));
            com.google.gson.JsonObject message = new com.google.gson.JsonObject();
            message.addProperty("role", "assistant");
            message.addProperty("content", content);
            com.google.gson.JsonObject choice = new com.google.gson.JsonObject();
            choice.add("message", message);
            com.google.gson.JsonArray choices = new com.google.gson.JsonArray();
            choices.add(choice);
            com.google.gson.JsonObject answer = new com.google.gson.JsonObject();
            answer.add("choices", choices);
            reply(ex, broken[0] ? 503 : 200, broken[0] ? "{\"error\": \"pretend outage\"}" : answer.toString());
        });
        // Claude's Messages API answer (the add-on, through Anthropic's SDK).
        http.createContext("/v1/messages", ex -> {
            bodies.add(ex.getRequestHeaders().getFirst("anthropic-beta") + " " + new String(ex.getRequestBody().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8));
            com.google.gson.JsonObject text = new com.google.gson.JsonObject();
            text.addProperty("type", "text");
            text.addProperty("text", content);
            com.google.gson.JsonArray blocks = new com.google.gson.JsonArray();
            blocks.add(text);
            com.google.gson.JsonObject usage = new com.google.gson.JsonObject();
            usage.addProperty("input_tokens", 900);
            usage.addProperty("output_tokens", 40);
            com.google.gson.JsonObject answer = new com.google.gson.JsonObject();
            answer.addProperty("id", "msg_pretend");
            answer.addProperty("type", "message");
            answer.addProperty("role", "assistant");
            answer.addProperty("model", "pretend");
            answer.add("content", blocks);
            answer.addProperty("stop_reason", "end_turn");
            answer.add("stop_sequence", com.google.gson.JsonNull.INSTANCE);
            answer.add("usage", usage);
            reply(ex, 200, answer.toString());
        });
        http.start();
        java.nio.file.Path config = dev.leftbehind.ai.AiConfig.path();
        try {
            java.nio.file.Files.writeString(config, "{\"provider\": \"custom\", \"api_key\": \"test-key-not-real\", \"model\": \"pretend\","
                    + " \"base_url\": \"http://127.0.0.1:" + http.getAddress().getPort() + "/v1/\"}");
            server.runOnServer(s -> dev.leftbehind.ai.SteveAi.reload());
            server.runCommand("steveai");
            server.runOnServer(s -> {
                var steve = dev.leftbehind.story.StoryDirector.findSteve(s.overworld());
                steve.orderNothing();
                steve.work().cancel();
            });
            server.runCommand("execute at " + STEVE + " anchored eyes rotated ~ 0 run tp @a ^ ^ ^4 facing entity " + STEVE + " eyes");
            context.waitTicks(5);
            context.runOnClient(client -> client.player.connection.sendChat("steve my favourite colour is green, come with me"));
            boolean follows = waitFor(context, server, 300, s -> {
                var steve = dev.leftbehind.story.StoryDirector.findSteve(s.overworld());
                return steve != null && s.getPlayerList().getPlayers().getFirst().getUUID().equals(steve.followingId());
            });
            context.takeScreenshot("70_ai_answers");
            if (bodies.isEmpty()) throw new AssertionError("Nothing was sent to the AI");
            String sent = bodies.getFirst();
            if (!sent.contains("Where things stand") || !sent.contains("favourite colour is green") || !sent.contains("Original Steve")) {
                throw new AssertionError("The AI didn't get the state, the line, or who Steve is: " + sent.substring(0, Math.min(400, sent.length())));
            }
            if (sent.contains("test-key-not-real")) throw new AssertionError("The key ended up in the request body");
            if (!follows) throw new AssertionError("Steve didn't follow after the AI said he would");
            String color = server.computeOnServer(s -> dev.leftbehind.memory.SteveMemory.get(s)
                    .relationship(s.getPlayerList().getPlayers().getFirst().getUUID()).note("favorite_color"));
            if (!"green".equals(color)) throw new AssertionError("Steve didn't remember what the AI told him to (" + color + ")");
            // The AI is down: he still answers, with his own words.
            broken[0] = true;
            int failedBefore = server.computeOnServer(s -> dev.leftbehind.ai.SteveAi.failed());
            context.waitTicks(40);
            context.runOnClient(client -> client.player.connection.sendChat("steve tell me a joke"));
            boolean fellBack = waitFor(context, server, 400, s -> dev.leftbehind.ai.SteveAi.failed() > failedBefore);
            context.waitTicks(60);
            context.takeScreenshot("71_ai_down_built_in_talk");
            if (!fellBack) throw new AssertionError("A failed AI request didn't fall back to the built-in talk");
            server.runCommand("steveai");
            // The Claude add-on, when it's in the mods folder: same conversation, through Anthropic's SDK.
            if (dev.leftbehind.ai.AiProviders.get("claude") != null) {
                java.nio.file.Files.writeString(config, "{\"provider\": \"claude\", \"api_key\": \"test-key-not-real\","
                        + " \"base_url\": \"http://127.0.0.1:" + http.getAddress().getPort() + "\"}");
                server.runOnServer(s -> {
                    dev.leftbehind.ai.SteveAi.reload();
                    var steve = dev.leftbehind.story.StoryDirector.findSteve(s.overworld());
                    steve.orderNothing();
                });
                bodies.clear();
                server.runCommand("execute at " + STEVE + " anchored eyes rotated ~ 0 run tp @a ^ ^ ^4 facing entity " + STEVE + " eyes");
                context.waitTicks(20);
                context.runOnClient(client -> client.player.connection.sendChat("steve come here please"));
                boolean claudeFollows = waitFor(context, server, 400, s -> {
                    var steve = dev.leftbehind.story.StoryDirector.findSteve(s.overworld());
                    return steve != null && s.getPlayerList().getPlayers().getFirst().getUUID().equals(steve.followingId());
                });
                context.takeScreenshot("72_ai_claude_addon");
                server.runCommand("steveai");
                if (bodies.isEmpty()) throw new AssertionError("Nothing was sent through the Claude add-on");
                String claude = bodies.getFirst();
                dev.leftbehind.LeftBehind.LOGGER.info("CLAUDE request: {}", claude.length() > 600 ? claude.substring(0, 600) : claude);
                if (!claude.contains("server-side-fallback-2026-07-01") || !claude.contains("cache_control") || !claude.contains("output_config")) {
                    throw new AssertionError("The Claude request is missing the fallback, cache or output settings");
                }
                if (!claudeFollows) throw new AssertionError("Steve didn't follow after the Claude answer");
            } else {
                dev.leftbehind.LeftBehind.LOGGER.info("The Claude add-on isn't in the mods folder; skipping its check");
            }
        } catch (java.io.IOException e) {
            throw new AssertionError("Couldn't write the AI settings", e);
        } finally {
            http.stop(0);
            try {
                java.nio.file.Files.deleteIfExists(config);
            } catch (java.io.IOException ignored) {
            }
            server.runOnServer(s -> dev.leftbehind.ai.SteveAi.reload());
        }
    }

    private static void reply(com.sun.net.httpserver.HttpExchange ex, int code, String body) throws java.io.IOException {
        byte[] out = body.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        ex.getResponseHeaders().add("Content-Type", "application/json");
        ex.sendResponseHeaders(code, out.length);
        ex.getResponseBody().write(out);
        ex.close();
    }

    private static boolean haunt(TestServerContext server, String what) {
        return server.computeOnServer(s -> {
            var player = s.getPlayerList().getPlayers().getFirst();
            return dev.leftbehind.story.Haunt.force(player.level(), player, what);
        });
    }

    /** Waits up to maxTicks for something on the server to become true. */
    private static boolean waitFor(ClientGameTestContext context, TestServerContext server, int maxTicks,
                                   java.util.function.Predicate<net.minecraft.server.MinecraftServer> test) {
        for (int t = 0; t < maxTicks; t += 10) {
            if (server.computeOnServer(test::test)) return true;
            context.waitTicks(10);
        }
        return server.computeOnServer(test::test);
    }

    // ---- 0.8.1: the first crossing ------------------------------------------------------------------

    private static final String DREAM = "leftbehind:world_that_left_behind";

    /** Puts the real Steve (not an old copy) somewhere in the dream. */
    private static void steveTo(TestServerContext server, double x, double y, double z) {
        server.runOnServer(s -> {
            var steve = dev.leftbehind.story.StoryDirector.findSteve(dev.leftbehind.dream.DreamWorld.level(s));
            if (steve == null) log("no Steve in the dream to move");
            else steve.teleportTo(x + 0.5, y, z + 0.5);
        });
    }

    private static String crossing(net.minecraft.server.MinecraftServer s) {
        return dev.leftbehind.dream.Crossing.status(s);
    }

    private static void log(String what, Object... args) {
        dev.leftbehind.LeftBehind.LOGGER.info("CROSSING " + what, args);
    }

    /** A scenery shot in the dream: no HUD, from a spot in the air, looking at a point. */
    private static void view(ClientGameTestContext context, TestServerContext server, String name, int x, int y, int z, int fx, int fy, int fz) {
        server.runCommand("execute in " + DREAM + " run tp @p " + x + " " + y + " " + z + " facing " + fx + " " + fy + " " + fz);
        context.waitTicks(70);
        context.takeScreenshot(name);
    }

    /**
     * Asking Steve to sleep, the beds, "You'll still be here, right?", the House of Four, the places in the dream, the way
     * back through a breach, then a crossing where he dies (it fails) and one in hardcore (he is gone).
     */
    private static void crossingRun(ClientGameTestContext context, TestServerContext server) {
        server.runCommand("gamemode creative @a");
        server.runCommand("leftbehind settings hunt false");
        server.runCommand("leftbehind act 2");
        server.runCommand("leftbehind summon");
        server.runCommand("leftbehind trust @p 70");
        server.runCommand("leftbehind sanity 80");
        server.runOnServer(s -> dev.leftbehind.memory.SteveMemory.get(s).setFlag("relic_seen"));
        server.runCommand("time set 18000");
        context.waitTicks(20);
        // A small room with two beds and a roof.
        BlockPos origin = server.computeOnServer(s -> s.getPlayerList().getPlayers().getFirst().blockPosition());
        server.runCommand("execute at @p run fill ~-5 ~-1 ~-5 ~5 ~4 ~5 minecraft:spruce_planks hollow");
        server.runCommand("execute at @p run fill ~-4 ~3 ~-4 ~4 ~3 ~4 minecraft:air");
        server.runCommand("execute at @p run setblock ~-2 ~ ~2 minecraft:red_bed[facing=south,part=foot]");
        server.runCommand("execute at @p run setblock ~-2 ~ ~3 minecraft:red_bed[facing=south,part=head]");
        server.runCommand("execute at @p run setblock ~2 ~ ~2 minecraft:cyan_bed[facing=south,part=foot]");
        server.runCommand("execute at @p run setblock ~2 ~ ~3 minecraft:cyan_bed[facing=south,part=head]");
        server.runCommand("execute at @p run setblock ~ ~2 ~-4 minecraft:torch");
        server.runCommand("execute at @p run tp " + STEVE + " ~ ~ ~-2");
        server.runCommand("execute at " + STEVE + " anchored eyes rotated ~ 0 run tp @a ^ ^ ^3 facing entity " + STEVE + " eyes");
        context.waitTicks(30);

        // Asking him in the daytime gets a no, at night a yes.
        context.runOnClient(client -> client.player.connection.sendChat("steve, can you sleep tonight?"));
        boolean willing = waitFor(context, server, 200, s -> crossing(s).contains("step WILLING"));
        log("asked: willing {} ({})", willing, server.computeOnServer(LeftBehindClientTest::crossing));
        context.takeScreenshot("40_ask_to_sleep");
        if (!willing) throw new AssertionError("Steve didn't agree to sleep: " + server.computeOnServer(LeftBehindClientTest::crossing));

        // Lie down. He takes the other bed and talks.
        BlockPos bed = origin.offset(-2, 0, 3);
        server.runCommand("tp @p " + (origin.getX() - 1) + " " + origin.getY() + " " + (origin.getZ() + 1) + " 0 20");
        context.waitTicks(5);
        server.runOnServer(s -> {
            var p = s.getPlayerList().getPlayers().getFirst();
            var state = p.level().getBlockState(bed);
            var block = (net.minecraft.world.level.block.AbstractBedBlock) state.getBlock();
            p.startSleepInBed(block, state, block.getBedRule(p.level(), bed), bed)
                    .ifLeft(problem -> log("can't sleep: {}", problem));
        });
        boolean asked = waitFor(context, server, 900, s -> crossing(s).contains("step ASKED") || crossing(s).contains("step TALKING"));
        context.waitTicks(60);
        context.takeScreenshot("41_steve_at_the_bed");
        log("at the bed: {} ({})", asked, server.computeOnServer(LeftBehindClientTest::crossing));
        waitFor(context, server, 900, s -> crossing(s).contains("step ASKED"));
        long nightBefore = server.computeOnServer(s -> s.overworld().getOverworldClockTime() % 24000L);
        context.runOnClient(client -> client.player.connection.sendChat("yes, I'll be here"));
        boolean crossed = waitFor(context, server, 600, s -> dev.leftbehind.dream.Expedition.get(s).active);
        long nightAfter = server.computeOnServer(s -> s.overworld().getOverworldClockTime() % 24000L);
        log("crossed {} night {} -> {} ({})", crossed, nightBefore, nightAfter, server.computeOnServer(LeftBehindClientTest::crossing));
        if (!crossed) throw new AssertionError("The crossing didn't start: " + server.computeOnServer(LeftBehindClientTest::crossing));
        if (nightAfter < 12500 || nightAfter > 23500) throw new AssertionError("The night was skipped while falling asleep: " + nightAfter);

        // Waking up in the House of Four.
        context.waitTicks(100);
        boolean inDream = server.computeOnServer(s -> dev.leftbehind.dream.DreamWorld.is(s.getPlayerList().getPlayers().getFirst().level()));
        if (!inDream) throw new AssertionError("The player didn't wake up in the dream");
        context.takeScreenshot("42_house_of_four");
        boolean home = waitFor(context, server, 700, s -> dev.leftbehind.dream.Expedition.get(s).found.contains("house"));
        log("this is home: {} ({})", home, server.computeOnServer(LeftBehindClientTest::crossing));
        server.runOnServer(s -> {
            var steve = dev.leftbehind.story.StoryDirector.findSteve(dev.leftbehind.dream.DreamWorld.level(s));
            var p = s.getPlayerList().getPlayers().getFirst();
            if (steve != null) p.teleportTo(steve.getX(), steve.getY(), steve.getZ() - 4);
        });
        server.runCommand("execute as @p at @s run tp @s ~ ~ ~ 0 5");
        context.waitTicks(150);
        context.takeScreenshot("43_this_is_home");
        waitFor(context, server, 400, s -> dev.leftbehind.dream.Expedition.get(s).phase == dev.leftbehind.dream.Expedition.EXPLORING);
        log("exploring ({})", server.computeOnServer(LeftBehindClientTest::crossing));

        // The places.
        server.runCommand("gamemode spectator @a");
        hud(context, false);
        int hy = dev.leftbehind.dream.DreamWorld.HOUSE_Y;
        view(context, server, "44_house_outside", 40, hy + 6, 30, 40, hy + 3, 48);
        view(context, server, "45_paradise_walls", 110, 120, 110, 0, 70, 0);
        view(context, server, "46_breach", 44, 80, 30, 44, 75, 0);
        view(context, server, "47_pyramid", 125, dev.leftbehind.dream.DreamWorld.PYRAMID_Y + 14, 118, 150, dev.leftbehind.dream.DreamWorld.PYRAMID_Y + 4, 140);
        view(context, server, "48_hell", -40, 100, -40, -120, 60, -120);
        view(context, server, "49_woods", -30, 95, 30, -110, 65, 110);
        view(context, server, "50_remains", 30, 110, -30, 110, 80, -110);
        view(context, server, "51_middle", 12, 158, 12, 0, 150, 0);
        hud(context, true);
        server.runCommand("gamemode creative @a");

        // The end of the afternoon: a breach wakes up. The compass points at it, the bell rings towards it.
        server.runCommand("execute in " + DREAM + " run tp @p 40 " + (hy + 3) + " 36 180 0");
        steveTo(server, 41, hy + 3, 37);
        context.waitTicks(20);
        server.runCommand("item replace entity @p weapon.mainhand with leftbehind:faded_compass");
        server.runCommand("item replace entity @p weapon.offhand with leftbehind:return_bell");
        server.runCommand("leftbehind crossing fade");
        context.waitTicks(40);
        context.takeScreenshot("52_door_opened");
        BlockPos gate = server.computeOnServer(s -> dev.leftbehind.dream.Expedition.get(s).awakePos());
        log("awake crossing at {} ({})", gate, server.computeOnServer(LeftBehindClientTest::crossing));
        if (gate == null) throw new AssertionError("No crossing point woke up");
        server.runOnServer(s -> dev.leftbehind.dream.Crossing.ringBell(s.getPlayerList().getPlayers().getFirst()));
        context.waitTicks(30);
        context.takeScreenshot("53_bell");
        // Walk up to the breach.
        int gx = gate.getX();
        int gz = gate.getZ();
        boolean eastWest = Math.abs(gz) <= 1;
        int sx = eastWest ? gx : gx + 6;
        int sz = eastWest ? gz + 6 : gz;
        server.runCommand("execute in " + DREAM + " run tp @p " + sx + " " + gate.getY() + " " + sz + " facing " + gx + " " + (gate.getY() + 1) + " " + gz);
        steveTo(server, sx + 1, gate.getY(), sz + 1);
        context.waitTicks(60);
        context.takeScreenshot("54_the_way_out");
        // Through it, alone first (it won't let you), then with him.
        steveTo(server, eastWest ? gx : gx + 30, gate.getY() + 2, eastWest ? gz + 30 : gz);
        server.runCommand("execute in " + DREAM + " run tp @p " + gx + " " + gate.getY() + " " + gz);
        context.waitTicks(30);
        boolean stillIn = server.computeOnServer(s -> dev.leftbehind.dream.DreamWorld.is(s.getPlayerList().getPlayers().getFirst().level()));
        context.takeScreenshot("55_not_without_him");
        if (!stillIn) throw new AssertionError("The breach let the player through without Steve");
        steveTo(server, gx + 1, gate.getY(), gz + 1);
        boolean back = waitFor(context, server, 100, s -> !dev.leftbehind.dream.Expedition.get(s).active);
        context.waitTicks(80);
        context.takeScreenshot("56_woke_up");
        String after = server.computeOnServer(s -> {
            var p = s.getPlayerList().getPlayers().getFirst();
            var steve = dev.leftbehind.story.StoryDirector.findSteve(s.overworld());
            return "player in " + p.level().dimension().identifier() + " at " + p.blockPosition().toShortString() + ", steve "
                    + (steve == null ? "missing" : "at " + steve.blockPosition().toShortString()) + ", time " + s.overworld().getOverworldClockTime() % 24000L
                    + ", " + crossing(s);
        });
        log("back {}: {}", back, after);
        if (!back || after.contains(DREAM) || after.contains("steve missing")) throw new AssertionError("Didn't come back together: " + after);
        context.waitTicks(100);
        context.takeScreenshot("57_after");
        // 0.8.4: every crossing has an aftermath; this one was gentle. And he remembers who said they'd be there.
        String aftermath = server.computeOnServer(s -> dev.leftbehind.dream.Aftermath.describe(s));
        boolean kept = server.computeOnServer(s -> journal(s, "note_promise_kept"));
        log("aftermath: {} (promise kept: {})", aftermath, kept);
        if (!aftermath.startsWith("mild")) throw new AssertionError("No mild aftermath after a safe crossing: " + aftermath);
        if (!kept) throw new AssertionError("The kept promise wasn't remembered");

        // A crossing where he dies in there: it fails, and it costs him.
        server.runCommand("leftbehind crossing start");
        context.waitTicks(60);
        server.runOnServer(s -> {
            var dream = dev.leftbehind.dream.DreamWorld.level(s);
            var steve = dev.leftbehind.story.StoryDirector.findSteve(dream);
            if (steve != null) steve.hurtServer(dream, dream.damageSources().genericKill(), 1000f);
            else log("no Steve in the dream to kill");
        });
        context.waitTicks(40);
        context.takeScreenshot("58_crossing_failed");
        String failed = server.computeOnServer(s -> {
            var steve = dev.leftbehind.story.StoryDirector.findSteve(s.overworld());
            var m = dev.leftbehind.memory.SteveMemory.get(s);
            return "steve " + (steve == null ? "missing" : "alive in overworld, health " + steve.getHealth()) + ", journal note_failed "
                    + m.journal.contains("note_failed") + ", failed counter " + m.counter("crossings_failed") + ", " + crossing(s);
        });
        log("failed: {}", failed);
        if (!failed.contains("alive in overworld") || !failed.contains("note_failed true")) throw new AssertionError("A failed crossing went wrong: " + failed);
        String afterFail = server.computeOnServer(s -> dev.leftbehind.dream.Aftermath.describe(s));
        log("aftermath after dying: {}", afterFail);
        if (!afterFail.startsWith("severe (died")) throw new AssertionError("Dying in there should leave a severe aftermath: " + afterFail);

        // The same in hardcore: he's gone.
        server.runCommand("leftbehind settings hardcore true");
        context.waitTicks(100);
        server.runCommand("leftbehind crossing start");
        context.waitTicks(60);
        server.runOnServer(s -> {
            var dream = dev.leftbehind.dream.DreamWorld.level(s);
            var steve = dev.leftbehind.story.StoryDirector.findSteve(dream);
            if (steve != null) steve.hurtServer(dream, dream.damageSources().genericKill(), 1000f);
        });
        context.waitTicks(200);
        context.takeScreenshot("59_steve_gone");
        String gone = server.computeOnServer(s -> "steve " + (dev.leftbehind.story.StoryDirector.findSteve(s.overworld()) == null ? "gone" : "back")
                + ", flag " + dev.leftbehind.memory.SteveMemory.get(s).flag("steve_gone") + ", " + crossing(s));
        log("hardcore: {}", gone);
        if (!gone.contains("steve gone") || !gone.contains("flag true")) throw new AssertionError("Hardcore death didn't stick: " + gone);
        server.runCommand("leftbehind settings hardcore false");
    }


    // ---- 0.8.2: the Forgotten World ----------------------------------------------------------------

    private static final String[] CREATURES = {"mossback", "stoneback", "amberwing", "bramblefox", "cairn", "burrower", "thornboar", "hollow_owl"};

    private static String modes(net.minecraft.server.MinecraftServer s, BlockPos around, int range) {
        StringBuilder b = new StringBuilder();
        var dream = dev.leftbehind.dream.DreamWorld.level(s);
        for (var e : dream.getEntitiesOfClass(net.minecraft.world.entity.Mob.class, new net.minecraft.world.phys.AABB(around).inflate(range))) {
            if (e instanceof dev.leftbehind.entity.dream.DreamCreature c) {
                b.append(net.minecraft.world.entity.EntityType.getKey(e.getType()).getPath()).append('=').append(c.mode()).append(' ');
            }
        }
        return b.toString().trim();
    }

    /**
     * Into the dream with Steve, a look at every place, the eight creatures (and what they do when Herobrine comes),
     * the seized locks, the bandage, chests with their loot, and the Quiet Lake memory turning a blank disc into a record.
     */
    private static void worldRun(ClientGameTestContext context, TestServerContext server) {
        server.runCommand("gamemode creative @a");
        server.runCommand("leftbehind settings hunt false");
        server.runCommand("leftbehind act 2");
        server.runCommand("leftbehind summon");
        server.runCommand("leftbehind trust @p 70");
        server.runCommand("leftbehind sanity 80");
        server.runCommand("time set 18000");
        context.waitTicks(40);
        boolean marker = server.computeOnServer(s -> java.nio.file.Files.exists(net.minecraft.world.level.dimension.DimensionType.getStorageFolder(
                dev.leftbehind.dream.DreamWorld.LEVEL, s.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT).normalize())
                .resolve("leftbehind_dream_version.txt")));
        log("dream version marker written: {}", marker);
        if (!marker) throw new AssertionError("The dream's version marker wasn't written");
        server.runCommand("leftbehind crossing start");
        boolean in = waitFor(context, server, 400, s -> dev.leftbehind.dream.Expedition.get(s).active
                && dev.leftbehind.dream.DreamWorld.is(s.getPlayerList().getPlayers().getFirst().level()));
        if (!in) throw new AssertionError("Couldn't get into the dream: " + server.computeOnServer(LeftBehindClientTest::crossing));
        waitFor(context, server, 900, s -> dev.leftbehind.dream.Expedition.get(s).phase == dev.leftbehind.dream.Expedition.EXPLORING);
        log("exploring ({})", server.computeOnServer(LeftBehindClientTest::crossing));

        // Every place, from the air.
        server.runCommand("gamemode spectator @a");
        hud(context, false);
        int shot = 60;
        for (var place : dev.leftbehind.dream.DreamPlaces.ALL) {
            if (place.kind() == dev.leftbehind.dream.DreamPlaces.Kind.DEN && !place.id().equals("den_1")) continue;
            if (place == dev.leftbehind.dream.DreamPlaces.HOUSE || place == dev.leftbehind.dream.DreamPlaces.PYRAMID) continue;
            int y = place.y();
            int d = Math.max(9, place.radius() + 4);
            view(context, server, shot++ + "_" + place.id(), place.x() + d, y + d + 2, place.z() + d, place.x(), y + 2, place.z());
        }
        // Underneath: Rana's room, the mine's tunnel and locked room, the workshop.
        var garden = dev.leftbehind.dream.DreamPlaces.GARDEN;
        int cellar = Math.min(garden.y(), dev.leftbehind.dream.DreamPlaces.WELL.y()) - 11;
        view(context, server, shot++ + "_garden_cellar", garden.x() + 3, cellar + 2, garden.z() + 2, garden.x() - 4, cellar, garden.z() - 2);
        var mine = dev.leftbehind.dream.DreamPlaces.MINE;
        view(context, server, shot++ + "_mine_tunnel", mine.x() + 3, 41, mine.z(), mine.x() + 24, 41, mine.z());
        view(context, server, shot++ + "_mine_vault", mine.x() + 26, 42, mine.z() + 2, mine.x() + 31, 40, mine.z());
        var ws = dev.leftbehind.dream.DreamPlaces.WORKSHOP;
        view(context, server, shot++ + "_workshop", ws.x() - 2, ws.top() - 6, ws.z() + 2, ws.x() + 3, ws.top() - 8, ws.z() - 3);
        var hall = dev.leftbehind.dream.DreamPlaces.HALL;
        view(context, server, shot++ + "_hall_inside", hall.x(), hall.top() + 3, hall.z() + 3, hall.x(), hall.top() + 3, hall.z() - 4);
        var lookout = dev.leftbehind.dream.DreamPlaces.LOOKOUT;
        view(context, server, shot++ + "_lookout_maps", lookout.x(), lookout.y() + 19, lookout.z(), lookout.x() - 1, lookout.y() + 20, lookout.z() - 2);
        hud(context, true);

        // Chests come with their loot tables.
        String loot = server.computeOnServer(s -> {
            var dream = dev.leftbehind.dream.DreamWorld.level(s);
            var be = dream.getBlockEntity(new BlockPos(garden.x() + 3, garden.y() + 1, garden.z() + 3));
            return be instanceof net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity c && c.getLootTable() != null
                    ? c.getLootTable().identifier().toString() : "none";
        });
        log("garden chest loot: {}", loot);
        if (!loot.contains("ranas_garden")) throw new AssertionError("The garden chest has no loot table: " + loot);

        // The eight creatures in a row on the grass by the house.
        server.runCommand("gamemode creative @a");
        int hy = dev.leftbehind.dream.DreamWorld.HOUSE_Y;
        BlockPos row = new BlockPos(60, hy, 70);
        // Go there first: a fill only works where the chunks are loaded.
        server.runCommand("execute in " + DREAM + " run tp @p 65 " + (hy + 12) + " 60");
        context.waitTicks(60);
        server.runCommand("execute in " + DREAM + " run fill 52 " + (hy + 1) + " 64 76 " + (hy + 8) + " 76 minecraft:air");
        server.runCommand("execute in " + DREAM + " run fill 52 " + hy + " 64 76 " + hy + " 76 minecraft:grass_block");
        for (int i = 0; i < CREATURES.length; i++) {
            int x = 54 + i * 3;
            int y = CREATURES[i].equals("hollow_owl") || CREATURES[i].equals("amberwing") ? hy + 3 : hy + 1;
            server.runCommand("execute in " + DREAM + " run summon leftbehind:" + CREATURES[i] + " " + x + " " + y + " 70 {NoAI:1b,Rotation:[180f,0f]}");
        }
        server.runCommand("execute in " + DREAM + " run tp @p 65 " + (hy + 3) + " 60 facing 65 " + (hy + 2) + " 70");
        context.waitTicks(60);
        hud(context, false);
        context.takeScreenshot(shot++ + "_creatures");
        server.runCommand("execute in " + DREAM + " run tp @p 58 " + (hy + 2) + " 65 facing 56 " + (hy + 1) + " 70");
        context.waitTicks(30);
        context.takeScreenshot(shot++ + "_creatures_close");
        server.runCommand("execute in " + DREAM + " run tp @p 72 " + (hy + 2) + " 65 facing 73 " + (hy + 1) + " 70");
        context.waitTicks(30);
        context.takeScreenshot(shot++ + "_creatures_close_2");
        hud(context, true);
        server.runCommand("execute in " + DREAM + " run kill @e[type=!player,type=!leftbehind:original_steve,x=52,y=" + hy + ",z=64,dx=24,dy=12,dz=12]");
        log("summoned and cleared the line-up");

        // With AI this time, and then Herobrine comes: the gentle ones hide, the owl and the stones go quiet.
        String[] calm = {"mossback", "stoneback", "amberwing", "thornboar"};
        for (int i = 0; i < calm.length; i++) {
            server.runCommand("execute in " + DREAM + " run summon leftbehind:" + calm[i] + " " + (58 + i * 3) + " " + (hy + (calm[i].equals("amberwing") ? 3 : 1)) + " 72");
        }
        context.waitTicks(60);
        String before = server.computeOnServer(s -> modes(s, row, 16));
        server.runOnServer(s -> {
            var dream = dev.leftbehind.dream.DreamWorld.level(s);
            var p = s.getPlayerList().getPlayers().getFirst();
            dev.leftbehind.story.StoryDirector.spawnHerobrineWatchingAt(dream, p, new BlockPos(66, hy + 1, 84));
        });
        server.runCommand("execute in " + DREAM + " run tp @p 64 " + (hy + 4) + " 58 facing 64 " + (hy + 1) + " 76");
        context.waitTicks(100);
        String after = server.computeOnServer(s -> modes(s, row, 40));
        context.takeScreenshot(shot++ + "_herobrine_near");
        log("creatures before {} / with Herobrine {}", before, after);
        if (!after.contains("stoneback=1")) throw new AssertionError("The Stoneback didn't hide from Herobrine: " + after);
        if (!after.contains("amberwing=1")) throw new AssertionError("The Amberwing didn't land and go dark: " + after);
        server.runCommand("execute in " + DREAM + " run kill " + HIM);
        server.runCommand("execute in " + DREAM + " run kill @e[type=!player,type=!leftbehind:original_steve,x=40,y=" + (hy - 10) + ",z=50,dx=50,dy=30,dz=50]");

        // A Cairn: dormant until you break something near it, then it stands up.
        server.runCommand("execute in " + DREAM + " run summon leftbehind:cairn 64 " + (hy + 1) + " 72");
        server.runCommand("gamemode survival @a");
        context.waitTicks(20);
        // Creative players don't wake it, so this happens in survival.
        server.runOnServer(s -> {
            var dream = dev.leftbehind.dream.DreamWorld.level(s);
            dev.leftbehind.entity.dream.Cairn.disturb(dream, new BlockPos(64, hy, 70), s.getPlayerList().getPlayers().getFirst());
        });
        server.runCommand("execute in " + DREAM + " run tp @p 64 " + (hy + 1) + " 66 facing 64 " + (hy + 2) + " 72");
        context.waitTicks(40);
        context.takeScreenshot(shot++ + "_cairn_awake");
        String cairn = server.computeOnServer(s -> modes(s, row, 16));
        log("cairn after disturbing: {}", cairn);
        if (!cairn.contains("cairn=1") && !cairn.contains("cairn=2") && !cairn.contains("cairn=3"))
            throw new AssertionError("The Cairn didn't wake: " + cairn);
        server.runCommand("gamemode creative @a");
        server.runCommand("execute in " + DREAM + " run kill @e[type=leftbehind:cairn]");

        // The foundation's door opens with an old gear.
        var foundation = dev.leftbehind.dream.DreamPlaces.FOUNDATION;
        server.runCommand("execute in " + DREAM + " run tp @p " + foundation.x() + " " + (foundation.y() + 1) + " " + (foundation.z() - 7)
                + " facing " + foundation.x() + " " + (foundation.y() + 2) + " " + (foundation.z() - 2));
        context.waitTicks(40);
        context.takeScreenshot(shot++ + "_sealed_door");
        int opened = server.computeOnServer(s -> dev.leftbehind.block.SeizedLockBlock.open(dev.leftbehind.dream.DreamWorld.level(s),
                new BlockPos(foundation.x(), foundation.y() + 1, foundation.z() - 2)));
        context.waitTicks(30);
        context.takeScreenshot(shot++ + "_door_open");
        log("seized lock opened {} blocks", opened);
        if (opened != 9) throw new AssertionError("The foundation door should open as 9 blocks, opened " + opened);

        // A woven bandage on yourself.
        float healed = server.computeOnServer(s -> {
            var p = s.getPlayerList().getPlayers().getFirst();
            p.setHealth(8.0F);
            new net.minecraft.world.item.ItemStack(dev.leftbehind.registry.ModItems.WOVEN_BANDAGE).finishUsingItem(p.level(), p);
            return p.getHealth();
        });
        log("bandage: 8 -> {}", healed);
        if (healed < 11.9F) throw new AssertionError("The bandage didn't heal: " + healed);

        // The things you can hold.
        var shelter = dev.leftbehind.dream.DreamPlaces.SHELTER;
        server.runCommand("execute in " + DREAM + " run tp @p " + shelter.x() + " " + (shelter.y() + 1) + " " + (shelter.z() + 5)
                + " facing " + shelter.x() + " " + (shelter.y() + 2) + " " + (shelter.z() - 1));
        server.runCommand("item replace entity @p weapon.mainhand with leftbehind:old_map[minecraft:block_state={variant:\"5\"}]");
        server.runCommand("item replace entity @p weapon.offhand with leftbehind:amber_lantern");
        server.runCommand("item replace entity @p hotbar.1 with leftbehind:old_gear");
        server.runCommand("item replace entity @p hotbar.2 with leftbehind:woven_bandage 4");
        server.runCommand("item replace entity @p hotbar.3 with leftbehind:surveyors_chalk");
        server.runCommand("item replace entity @p hotbar.4 with leftbehind:blank_music_disc");
        server.runCommand("item replace entity @p hotbar.5 with leftbehind:memory_disc_quiet_lake");
        server.runCommand("item replace entity @p hotbar.6 with leftbehind:old_map");
        context.waitTicks(60);
        context.takeScreenshot(shot++ + "_shelter_items");

        // The Quiet Lake: Steve walks out on the dock, remembers, and the blank disc keeps it.
        var lake = dev.leftbehind.dream.DreamPlaces.LAKE;
        BlockPos dock = dev.leftbehind.dream.QuietLake.dockEnd();
        server.runCommand("clear @p");
        server.runCommand("give @p leftbehind:blank_music_disc");
        server.runCommand("execute in " + DREAM + " run tp @p " + (dock.getX() - 4) + " " + (dock.getY() + 1) + " " + (dock.getZ() + 1)
                + " facing " + lake.x() + " " + dock.getY() + " " + lake.z());
        steveTo(server, dock.getX() - 3, dock.getY() + 1, dock.getZ());
        server.runOnServer(s -> dev.leftbehind.dream.Expedition.get(s).find(lake.id()));
        boolean talking = waitFor(context, server, 600, s -> {
            var st = dev.leftbehind.story.StoryDirector.findSteve(dev.leftbehind.dream.DreamWorld.level(s));
            return st != null && dev.leftbehind.story.SteveVoice.isSpeaking(st);
        });
        context.waitTicks(80);
        context.takeScreenshot(shot++ + "_quiet_lake");
        boolean disc = waitFor(context, server, 2400, s -> s.getPlayerList().getPlayers().getFirst().getInventory()
                .contains(new net.minecraft.world.item.ItemStack(dev.leftbehind.registry.ModItems.MEMORY_DISC_QUIET_LAKE)));
        context.waitTicks(40);
        context.takeScreenshot(shot++ + "_memory_disc");
        log("quiet lake: talking {} disc {}", talking, disc);
        if (!disc) throw new AssertionError("The Quiet Lake didn't turn the blank disc into a record");
        boolean journal = server.computeOnServer(s -> dev.leftbehind.memory.SteveMemory.get(s).journal.contains("mem_lake"));
        if (!journal) throw new AssertionError("The lake memory isn't in the journal");
        log("world test done");
    }

    // ---- 0.8.3: the witnesses -------------------------------------------------------------------------

    private static String witnesses(net.minecraft.server.MinecraftServer s) {
        return dev.leftbehind.dream.Witnesses.describe(dev.leftbehind.dream.DreamWorld.level(s));
    }

    private static int stage(net.minecraft.server.MinecraftServer s, dev.leftbehind.dream.Witnesses.Who who) {
        return dev.leftbehind.dream.LoreLedger.get(s).stage(who);
    }

    private static int witnessState(net.minecraft.server.MinecraftServer s, dev.leftbehind.dream.Witnesses.Who who) {
        var w = dev.leftbehind.dream.Witnesses.entity(dev.leftbehind.dream.DreamWorld.level(s), who);
        return w == null ? -1 : w.witnessState();
    }

    private static boolean journal(net.minecraft.server.MinecraftServer s, String id) {
        return dev.leftbehind.memory.SteveMemory.get(s).journal.contains(id);
    }

    /** The next one becomes available only in a later crossing: pretend one has passed. */
    private static void nextCrossing(TestServerContext server) {
        server.runOnServer(s -> dev.leftbehind.dream.Expedition.get(s).crossings++);
    }

    /** Hits a witness as the player would, from where the player stands. */
    private static float hit(TestServerContext server, dev.leftbehind.dream.Witnesses.Who who, float damage) {
        return server.computeOnServer(s -> {
            var dream = dev.leftbehind.dream.DreamWorld.level(s);
            var w = dev.leftbehind.dream.Witnesses.entity(dream, who);
            if (w == null) return -1f;
            var p = s.getPlayerList().getPlayers().getFirst();
            w.setInvulnerableTime(0);
            w.damageCooldownTime = 0;
            w.hurtServer(dream, dream.damageSources().playerAttack(p), damage);
            return w.getHealth();
        });
    }

    /** The camera a few blocks from a witness, flying so nothing underfoot matters, looking them in the eyes. */
    private static void faceWitness(ClientGameTestContext context, TestServerContext server, dev.leftbehind.dream.Witnesses.Who who, double dist) {
        server.runOnServer(s -> {
            var dream = dev.leftbehind.dream.DreamWorld.level(s);
            var w = dev.leftbehind.dream.Witnesses.entity(dream, who);
            var p = s.getPlayerList().getPlayers().getFirst();
            if (w == null) return;
            var from = p.position().subtract(w.position()).multiply(1, 0, 1);
            if (from.lengthSqr() < 0.01) from = new net.minecraft.world.phys.Vec3(1, 0, 0);
            var at = w.position().add(from.normalize().scale(dist));
            p.getAbilities().flying = true;
            p.onUpdateAbilities();
            p.teleportTo(at.x, w.getY() + 0.3, at.z);
            p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, w.getEyePosition());
        });
        context.waitTicks(20);
    }

    /**
     * The four witnesses, one after another: Rana tells her story to Steve and hands over the locket, he takes her and the
     * locket brings her back; Black Steve breaks a bridge support, is held on a lead; Beast Boy is beaten down and killed;
     * the Cartographer's maps are put back in order. Then the canvas, the field map, a phantom and a voice.
     */
    private static void witnessRun(ClientGameTestContext context, TestServerContext server) {
        var RANA = dev.leftbehind.dream.Witnesses.Who.RANA;
        var BLACK = dev.leftbehind.dream.Witnesses.Who.BLACK_STEVE;
        var BEAST = dev.leftbehind.dream.Witnesses.Who.BEAST_BOY;
        var CARTO = dev.leftbehind.dream.Witnesses.Who.CARTOGRAPHER;
        server.runCommand("gamemode creative @a");
        server.runCommand("leftbehind settings hunt false");
        server.runCommand("leftbehind act 2");
        server.runCommand("leftbehind summon");
        server.runCommand("leftbehind trust @p 70");
        server.runCommand("leftbehind sanity 80");
        server.runCommand("time set 18000");
        context.waitTicks(40);
        server.runCommand("leftbehind crossing start");
        boolean in = waitFor(context, server, 400, s -> dev.leftbehind.dream.Expedition.get(s).active
                && dev.leftbehind.dream.DreamWorld.is(s.getPlayerList().getPlayers().getFirst().level()));
        if (!in) throw new AssertionError("Couldn't get into the dream: " + server.computeOnServer(LeftBehindClientTest::crossing));
        waitFor(context, server, 900, s -> dev.leftbehind.dream.Expedition.get(s).phase == dev.leftbehind.dream.Expedition.EXPLORING);
        // Rana only comes from the second crossing.
        server.runOnServer(s -> dev.leftbehind.dream.Expedition.get(s).crossings = Math.max(2, dev.leftbehind.dream.Expedition.get(s).crossings));
        server.runCommand("leftbehind witness reset");
        int shot = 90;

        // ---- Rana, in the garden: her testimony, the locket, then he takes her.
        BlockPos rana = dev.leftbehind.dream.Witnesses.spot(RANA);
        server.runCommand("execute in " + DREAM + " run tp @p " + (rana.getX() + 4) + " " + rana.getY() + " " + (rana.getZ() + 3)
                + " facing " + rana.getX() + " " + (rana.getY() + 1) + " " + rana.getZ());
        steveTo(server, rana.getX() + 2, rana.getY(), rana.getZ() - 1);
        context.waitTicks(60);
        boolean spawned = waitFor(context, server, 200, s -> witnessState(s, RANA) >= 0);
        log("rana spawned near the garden on her own: {} ({})", spawned, server.computeOnServer(LeftBehindClientTest::witnesses));
        if (!spawned) server.runCommand("leftbehind witness rana spawn");
        server.runCommand("leftbehind witness rana testify");
        boolean talking = waitFor(context, server, 400, s -> witnessState(s, RANA) == dev.leftbehind.entity.dream.Witness.TALKING);
        context.waitTicks(100);
        hud(context, true);
        context.takeScreenshot(shot++ + "_rana_tells");
        log("rana talking: {} ({})", talking, server.computeOnServer(LeftBehindClientTest::witnesses));
        if (!talking) throw new AssertionError("Rana never started telling: " + server.computeOnServer(LeftBehindClientTest::witnesses));
        boolean told = waitFor(context, server, 6000, s -> stage(s, RANA) >= dev.leftbehind.dream.LoreLedger.TOLD);
        boolean locket = server.computeOnServer(s -> s.getPlayerList().getPlayers().getFirst().getInventory()
                .contains(new net.minecraft.world.item.ItemStack(dev.leftbehind.registry.ModItems.KEEPSAKE_LOCKET)));
        log("rana told {} locket {} ({})", told, locket, server.computeOnServer(LeftBehindClientTest::witnesses));
        if (!told) throw new AssertionError("Rana's testimony never finished: " + server.computeOnServer(LeftBehindClientTest::witnesses));
        if (!locket) throw new AssertionError("Rana didn't give the locket");
        if (!server.computeOnServer(s -> journal(s, "told_rana"))) throw new AssertionError("Rana's testimony isn't in the journal");
        boolean turning = waitFor(context, server, 200, s -> witnessState(s, RANA) == dev.leftbehind.entity.dream.Witness.TURNING);
        context.waitTicks(60);
        context.takeScreenshot(shot++ + "_rana_turning");
        boolean possessed = waitFor(context, server, 3000, s -> stage(s, RANA) == dev.leftbehind.dream.LoreLedger.POSSESSED
                && witnessState(s, RANA) == dev.leftbehind.entity.dream.Witness.POSSESSED);
        context.waitTicks(60);
        faceWitness(context, server, RANA, 4);
        context.takeScreenshot(shot++ + "_rana_possessed");
        log("rana turning {} possessed {} ({})", turning, possessed, server.computeOnServer(LeftBehindClientTest::witnesses));
        if (!possessed) throw new AssertionError("He never took Rana: " + server.computeOnServer(LeftBehindClientTest::witnesses));
        // 0.8.4, the Last Crossing: no natural healing this close to one of them while he has them.
        boolean noHeal = server.computeOnServer(s -> dev.leftbehind.dream.LastCrossingRules.noNaturalHealing(s.getPlayerList().getPlayers().getFirst()));
        log("natural healing stopped near possessed Rana: {}", noHeal);
        if (!noHeal) throw new AssertionError("Natural healing still works next to a possessed witness");
        // Hitting her only takes her so far down.
        float h1 = hit(server, RANA, 100f);
        log("rana after a big hit: {}", h1);
        if (h1 < 9.9f) throw new AssertionError("A possessed witness went below a quarter of her health: " + h1);
        // The locket, with Steve there, brings her back.
        server.runOnServer(s -> {
            var dream = dev.leftbehind.dream.DreamWorld.level(s);
            var w = dev.leftbehind.dream.Witnesses.entity(dream, RANA);
            var p = s.getPlayerList().getPlayers().getFirst();
            var steve = dev.leftbehind.story.StoryDirector.findSteve(dream);
            if (steve != null && w != null) steve.teleportTo(w.getX() + 2, w.getY(), w.getZ());
            if (w != null) dev.leftbehind.dream.Possession.offered(dream, w, p, new net.minecraft.world.item.ItemStack(dev.leftbehind.registry.ModItems.KEEPSAKE_LOCKET));
        });
        faceWitness(context, server, RANA, 4);
        context.waitTicks(40);
        context.takeScreenshot(shot++ + "_rana_freed");
        log("after the locket: {}", server.computeOnServer(LeftBehindClientTest::witnesses));
        if (server.computeOnServer(s -> stage(s, RANA)) != dev.leftbehind.dream.LoreLedger.FREED)
            throw new AssertionError("The locket didn't free Rana: " + server.computeOnServer(LeftBehindClientTest::witnesses));
        if (!server.computeOnServer(s -> journal(s, "freed_rana"))) throw new AssertionError("Freeing Rana isn't in the journal");
        // Let the scene after it play out before the next one.
        waitFor(context, server, 1600, s -> !dev.leftbehind.dream.Witnesses.busy());

        // ---- Black Steve, on the bridge.
        nextCrossing(server);
        BlockPos black = dev.leftbehind.dream.Witnesses.spot(BLACK);
        server.runCommand("execute in " + DREAM + " run tp @p " + black.getX() + " " + (black.getY() + 2) + " " + black.getZ());
        context.waitTicks(60);
        server.runCommand("leftbehind witness black_steve possess");
        context.waitTicks(20);
        BlockPos firstSupport = server.computeOnServer(s -> dev.leftbehind.dream.Possession.Bridge.at(dev.leftbehind.dream.DreamPlaces.BRIDGE.island() + 4, -2, 1));
        double yaw = server.computeOnServer(s -> (double) dev.leftbehind.dream.Possession.Bridge.yaw());
        server.runCommand("execute in " + DREAM + " run tp @p " + firstSupport.getX() + " " + (firstSupport.getY() + 3) + " " + (firstSupport.getZ() + 0)
                + " facing " + black.getX() + " " + (black.getY() + 1) + " " + black.getZ());
        context.waitTicks(40);
        faceWitness(context, server, BLACK, 5);
        context.takeScreenshot(shot++ + "_black_steve_possessed");
        String supports = server.computeOnServer(s -> {
            var dream = dev.leftbehind.dream.DreamWorld.level(s);
            StringBuilder b = new StringBuilder();
            double i = dev.leftbehind.dream.DreamPlaces.BRIDGE.island();
            for (double t : new double[]{i + 4, i + 12, i + 20}) {
                for (int w : new int[]{-2, 2}) {
                    var st = dream.getBlockState(dev.leftbehind.dream.Possession.Bridge.at(t, w, 1));
                    if (st.is(dev.leftbehind.registry.ModBlocks.BRIDGE_SUPPORT)) b.append(st.getValue(dev.leftbehind.block.BridgeSupportBlock.BROKEN) ? "X" : "|");
                }
            }
            return b.toString();
        });
        log("black steve: {} supports {} yaw {}", server.computeOnServer(LeftBehindClientTest::witnesses), supports, yaw);
        if (supports.length() != 3) throw new AssertionError("The bridge should have three supports: " + supports);
        // He goes for a support.
        boolean broke = waitFor(context, server, 900, s -> {
            var dream = dev.leftbehind.dream.DreamWorld.level(s);
            double i = dev.leftbehind.dream.DreamPlaces.BRIDGE.island();
            int[] ws = {-2, 2, -2};
            double[] ts = {i + 4, i + 12, i + 20};
            for (int k = 0; k < 3; k++) {
                var st = dream.getBlockState(dev.leftbehind.dream.Possession.Bridge.at(ts[k], ws[k], 1));
                if (st.is(dev.leftbehind.registry.ModBlocks.BRIDGE_SUPPORT) && st.getValue(dev.leftbehind.block.BridgeSupportBlock.BROKEN)) return true;
            }
            return false;
        });
        context.takeScreenshot(shot++ + "_support_broken");
        log("a support broke: {}", broke);
        if (!broke) throw new AssertionError("Black Steve never broke a support: " + server.computeOnServer(LeftBehindClientTest::witnesses));
        // The hammer mends it.
        int mended = server.computeOnServer(s -> {
            var dream = dev.leftbehind.dream.DreamWorld.level(s);
            var p = s.getPlayerList().getPlayers().getFirst();
            double i = dev.leftbehind.dream.DreamPlaces.BRIDGE.island();
            int[] ws = {-2, 2, -2};
            double[] ts = {i + 4, i + 12, i + 20};
            int n = 0;
            for (int k = 0; k < 3; k++) {
                BlockPos at = dev.leftbehind.dream.Possession.Bridge.at(ts[k], ws[k], 1);
                if (dev.leftbehind.dream.Possession.repair(dream, at, p)) n++;
            }
            return n;
        });
        log("mended {} supports", mended);
        if (mended == 0) throw new AssertionError("The hammer didn't mend a broken support");
        // From the front, his guard takes the hit; from behind it lands.
        server.runOnServer(s -> {
            var dream = dev.leftbehind.dream.DreamWorld.level(s);
            var w = dev.leftbehind.dream.Witnesses.entity(dream, BLACK);
            var p = s.getPlayerList().getPlayers().getFirst();
            if (w == null) return;
            w.setAction(dev.leftbehind.entity.dream.Witness.ACT_NONE);
            var front = w.position().add(net.minecraft.world.phys.Vec3.directionFromRotation(0, w.getYRot()).scale(2));
            p.getAbilities().flying = true;
            p.onUpdateAbilities();
            p.teleportTo(front.x, w.getY() + 0.3, front.z);
        });
        float before = server.computeOnServer(s -> {
            var w = dev.leftbehind.dream.Witnesses.entity(dev.leftbehind.dream.DreamWorld.level(s), BLACK);
            return w == null ? -1f : w.getHealth();
        });
        float afterFront = hit(server, BLACK, 4f);
        log("black steve hit from the front: {} -> {}", before, afterFront);
        // Beaten down, then held on a lead with Steve close by.
        server.runCommand("leftbehind witness black_steve falter");
        context.waitTicks(10);
        server.runOnServer(s -> {
            var dream = dev.leftbehind.dream.DreamWorld.level(s);
            var w = dev.leftbehind.dream.Witnesses.entity(dream, BLACK);
            var p = s.getPlayerList().getPlayers().getFirst();
            var steve = dev.leftbehind.story.StoryDirector.findSteve(dream);
            if (w == null) return;
            // Along the deck, not off the side of it.
            var along = net.minecraft.world.phys.Vec3.directionFromRotation(0, dev.leftbehind.dream.Possession.Bridge.yaw());
            p.getAbilities().flying = true;
            p.onUpdateAbilities();
            p.teleportTo(w.getX() + along.x * 3, w.getY() + 0.3, w.getZ() + along.z * 3);
            p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, w.getEyePosition());
            if (steve != null) steve.teleportTo(w.getX() - along.x * 2, w.getY(), w.getZ() - along.z * 2);
            w.setLeashedTo(p, true);
        });
        context.waitTicks(40);
        context.takeScreenshot(shot++ + "_black_steve_held");
        boolean held = waitFor(context, server, 400, s -> stage(s, BLACK) == dev.leftbehind.dream.LoreLedger.RESTRAINED);
        log("black steve held: {} ({})", held, server.computeOnServer(LeftBehindClientTest::witnesses));
        if (!held) throw new AssertionError("Holding Black Steve on a lead didn't restrain him: " + server.computeOnServer(LeftBehindClientTest::witnesses));
        waitFor(context, server, 1600, s -> !dev.leftbehind.dream.Witnesses.busy());

        // ---- Beast Boy, at the lookout: beaten down and killed.
        nextCrossing(server);
        var lookout = dev.leftbehind.dream.DreamPlaces.LOOKOUT;
        server.runCommand("execute in " + DREAM + " run tp @p " + (lookout.x() + 6) + " " + (lookout.y() + 4) + " " + (lookout.z() + 6));
        context.waitTicks(60);
        server.runCommand("leftbehind witness beast_boy possess");
        context.waitTicks(40);
        faceWitness(context, server, BEAST, 6);
        context.waitTicks(10);
        context.takeScreenshot(shot++ + "_beast_boy_seen");
        log("beast boy: {}", server.computeOnServer(LeftBehindClientTest::witnesses));
        // A few small hits first: he doesn't go below a quarter, and at the bottom he falls to his knees.
        float b1 = hit(server, BEAST, 7f);
        float b2 = hit(server, BEAST, 100f);
        int beastState = server.computeOnServer(s -> witnessState(s, BEAST));
        log("beast boy hit: {} then {} state {}", b1, b2, beastState);
        if (b1 < 32.9f) throw new AssertionError("A small hit should land in full: " + b1);
        if (beastState != dev.leftbehind.entity.dream.Witness.FALTERING) throw new AssertionError("Beast Boy didn't falter: " + beastState);
        faceWitness(context, server, BEAST, 4);
        context.takeScreenshot(shot++ + "_beast_boy_faltering");
        hit(server, BEAST, 100f);
        context.waitTicks(40);
        int beast = server.computeOnServer(s -> stage(s, BEAST));
        log("beast boy after the last hit: {} ({})", beast, server.computeOnServer(LeftBehindClientTest::witnesses));
        if (beast != dev.leftbehind.dream.LoreLedger.KILLED) throw new AssertionError("Killing a faltering Beast Boy didn't count: " + beast);
        if (!server.computeOnServer(s -> journal(s, "killed_beast_boy"))) throw new AssertionError("Killing Beast Boy isn't in the journal");
        waitFor(context, server, 1600, s -> !dev.leftbehind.dream.Witnesses.busy());

        // ---- The Cartographer, in the hall: the door seals and the maps are wrong until you put them right.
        nextCrossing(server);
        var hall = dev.leftbehind.dream.DreamPlaces.HALL;
        int g = hall.top();
        server.runCommand("execute in " + DREAM + " run tp @p " + hall.x() + " " + (g + 1) + " " + (hall.z() + 3)
                + " facing " + hall.x() + " " + (g + 3) + " " + (hall.z() - 4));
        context.waitTicks(60);
        server.runCommand("leftbehind witness cartographer possess");
        context.waitTicks(60);
        context.takeScreenshot(shot++ + "_cartographer_maps");
        boolean sealed = server.computeOnServer(s -> dev.leftbehind.dream.DreamWorld.level(s)
                .getBlockState(new BlockPos(hall.x(), g + 1, hall.z() + 5)).is(dev.leftbehind.registry.ModBlocks.SEIZED_LOCK));
        boolean turnable = server.computeOnServer(s -> dev.leftbehind.dream.Possession.mapsActive(new BlockPos(hall.x() - 4, g + 3, hall.z() - 4)));
        log("cartographer: sealed {} maps turnable {} ({})", sealed, turnable, server.computeOnServer(LeftBehindClientTest::witnesses));
        if (!sealed) throw new AssertionError("The hall door wasn't sealed");
        if (!turnable) throw new AssertionError("The maps can't be turned during the Cartographer's possession");
        server.runOnServer(s -> {
            var dream = dev.leftbehind.dream.DreamWorld.level(s);
            int[] mx = {hall.x() - 4, hall.x() - 2, hall.x(), hall.x() + 2};
            for (int k = 0; k < 4; k++) {
                BlockPos m = new BlockPos(mx[k], g + 3, hall.z() - 4);
                var st = dream.getBlockState(m);
                if (st.is(dev.leftbehind.registry.ModBlocks.OLD_MAP)) dream.setBlockAndUpdate(m, st.setValue(dev.leftbehind.block.OldMapBlock.VARIANT, k));
            }
        });
        boolean solved = waitFor(context, server, 200, s -> stage(s, CARTO) == dev.leftbehind.dream.LoreLedger.FREED);
        context.waitTicks(20);
        boolean unsealed = server.computeOnServer(s -> dev.leftbehind.dream.DreamWorld.level(s)
                .getBlockState(new BlockPos(hall.x(), g + 1, hall.z() + 5)).getBlock() instanceof net.minecraft.world.level.block.DoorBlock);
        context.takeScreenshot(shot++ + "_cartographer_freed");
        log("maps in order: freed {} door back {} ({})", solved, unsealed, server.computeOnServer(LeftBehindClientTest::witnesses));
        if (!solved) throw new AssertionError("Putting the maps in order didn't free the Cartographer");
        if (!unsealed) throw new AssertionError("The hall door didn't come back");
        boolean strip = server.computeOnServer(s -> s.getPlayerList().getPlayers().getFirst().getInventory()
                .contains(new net.minecraft.world.item.ItemStack(dev.leftbehind.registry.ModItems.CANVAS_STRIP)));
        log("canvas strip handed over: {}", strip);
        waitFor(context, server, 1600, s -> !dev.leftbehind.dream.Witnesses.busy());

        // ---- The canvas in the House of Four: three strips back, Beast Boy's torn out, Steve's still in your pocket.
        BlockPos canvas = dev.leftbehind.dream.Witnesses.canvasPos();
        server.runCommand("execute in " + DREAM + " run tp @p " + (canvas.getX() + 4) + " " + canvas.getY() + " " + canvas.getZ()
                + " facing " + canvas.getX() + " " + (canvas.getY() + 1) + " " + canvas.getZ());
        context.waitTicks(120);
        int restored = server.computeOnServer(s -> {
            var st = dev.leftbehind.dream.DreamWorld.level(s).getBlockState(canvas);
            return st.is(dev.leftbehind.registry.ModBlocks.TORN_CANVAS) ? st.getValue(dev.leftbehind.block.TornCanvasBlock.RESTORED) : -1;
        });
        hud(context, false);
        context.takeScreenshot(shot++ + "_canvas");
        log("canvas restored {} (ledger {})", restored, server.computeOnServer(s -> dev.leftbehind.dream.LoreLedger.get(s).canvas()));
        if (restored != 6) throw new AssertionError("The canvas should show Rana's and Black Steve's strips (6), shows " + restored);
        server.runOnServer(s -> dev.leftbehind.dream.LoreLedger.get(s).placeSteveStrip());
        context.waitTicks(120);
        int after = server.computeOnServer(s -> dev.leftbehind.dream.DreamWorld.level(s).getBlockState(canvas)
                .getValue(dev.leftbehind.block.TornCanvasBlock.RESTORED));
        context.takeScreenshot(shot++ + "_canvas_steve");
        log("canvas with Steve's strip: {}", after);
        if (after != 7) throw new AssertionError("Steve's strip didn't go back on the canvas: " + after);
        context.runOnClient(client -> dev.leftbehind.ClientHooks.openCanvas.accept(7));
        context.waitTicks(10);
        context.takeScreenshot(shot++ + "_canvas_screen");
        context.runOnClient(client -> client.gui.setScreen(null));

        // ---- The field map, with the places found so far.
        server.runCommand("clear @p");
        server.runCommand("item replace entity @p weapon.mainhand with leftbehind:field_map");
        context.waitTicks(60);
        context.runOnClient(client -> dev.leftbehind.ClientHooks.openFieldMap.accept(client.player.getMainHandItem()));
        context.waitTicks(10);
        context.takeScreenshot(shot++ + "_field_map");
        context.runOnClient(client -> client.gui.setScreen(null));
        server.runCommand("item replace entity @p weapon.mainhand with leftbehind:keepsake_locket");
        server.runCommand("item replace entity @p hotbar.1 with leftbehind:black_steves_hammer");
        server.runCommand("item replace entity @p hotbar.2 with leftbehind:field_map");
        server.runCommand("item replace entity @p hotbar.3 with leftbehind:canvas_strip");
        hud(context, true);
        context.waitTicks(20);
        context.takeScreenshot(shot++ + "_witness_items");

        // ---- Seeing things: one of them standing out there, and a voice.
        var garden = dev.leftbehind.dream.DreamPlaces.GARDEN;
        server.runCommand("execute in " + DREAM + " run tp @p " + (garden.x() + 20) + " " + (garden.y() + 1) + " " + garden.z() + " facing "
                + (garden.x() + 50) + " " + (garden.y() + 1) + " " + garden.z());
        server.runCommand("gamemode survival @a");
        // Steve behind you, not in the way.
        steveTo(server, garden.x() + 4, garden.y() + 1, garden.z());
        context.waitTicks(60);
        boolean seen = server.computeOnServer(s -> dev.leftbehind.dream.Hallucinations.force(dev.leftbehind.dream.DreamWorld.level(s),
                s.getPlayerList().getPlayers().getFirst(), true));
        context.waitTicks(20);
        int phantoms = context.computeOnClient(client -> {
            int n = 0;
            for (var e : client.level.entitiesForRendering()) if (e.getId() < 0) n++;
            return n;
        });
        context.takeScreenshot(shot++ + "_phantom");
        log("phantom sent {} on the client {}", seen, phantoms);
        if (seen && phantoms == 0) throw new AssertionError("The phantom never showed up on the client");
        server.runCommand("leftbehind hallucinate hear");
        context.waitTicks(40);
        context.takeScreenshot(shot++ + "_voice");
        server.runCommand("gamemode creative @a");
        log("witness test done: {}", server.computeOnServer(LeftBehindClientTest::witnesses));
    }


    // ---- 0.8.4: Aftermath ------------------------------------------------------------------------------

    private static String aftermath(net.minecraft.server.MinecraftServer s) {
        return dev.leftbehind.dream.Aftermath.describe(s);
    }

    private static int gestures(net.minecraft.server.MinecraftServer s) {
        return dev.leftbehind.dream.Aftermath.get(s).gestures(s.getPlayerList().getPlayers().getFirst().getUUID());
    }

    /** The player a few blocks from Steve, on the ground, looking at him sitting there. */
    private static void lookAtSteve(ClientGameTestContext context, TestServerContext server, double dx, double dz) {
        server.runOnServer(s -> {
            var steve = dev.leftbehind.story.StoryDirector.findSteve(s.overworld());
            var p = s.getPlayerList().getPlayers().getFirst();
            p.getAbilities().flying = false;
            p.onUpdateAbilities();
            p.teleportTo(steve.getX() + dx, steve.getY(), steve.getZ() + dz);
            p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, steve.position().add(0, 0.8, 0));
        });
        context.waitTicks(40);
    }

    private static void say(ClientGameTestContext context, String what) {
        context.runOnClient(client -> client.player.connection.sendChat(what));
    }

    /**
     * The days after a bad crossing, by hand (Rana possessed and freed): Steve goes to the water and sits; won't talk,
     * pushes back when pressed, won't sleep; "You came back" with the bars and the music, and staying with him; a meal,
     * a rose, his house mended, then something of his broken; ready to talk; the end of it. Then the journal's page for
     * the next crossing.
     */
    private static void aftermathRun(ClientGameTestContext context, TestServerContext server) {
        server.runCommand("gamemode creative @a");
        server.runCommand("leftbehind settings hunt false");
        server.runCommand("leftbehind act 2");
        server.runCommand("leftbehind summon");
        server.runCommand("leftbehind trust @p 60");
        server.runCommand("leftbehind sanity 80");
        server.runCommand("time set 1000");
        context.waitTicks(20);
        BlockPos origin = server.computeOnServer(s -> s.getPlayerList().getPlayers().getFirst().blockPosition());
        server.runOnServer(s -> {
            var m = dev.leftbehind.memory.SteveMemory.get(s);
            m.journal.add("mem_rose");
            m.setFlag("relic_seen");
            // His house is where the player stands.
            m.setFlag("steve_home");
            m.setCounter("home_x", origin.getX());
            m.setCounter("home_y", origin.getY());
            m.setCounter("home_z", origin.getZ());
            m.setDirty();
        });
        // A pond to the east (the test world is flat).
        server.runCommand("fill " + (origin.getX() + 14) + " " + (origin.getY() - 3) + " " + (origin.getZ() - 6) + " "
                + (origin.getX() + 26) + " " + (origin.getY() - 1) + " " + (origin.getZ() + 6) + " minecraft:water");
        server.runCommand("execute at @p run tp " + STEVE + " ~2 ~ ~");
        context.waitTicks(20);

        // A severe one: he goes to the water and sits down.
        server.runCommand("leftbehind aftermath start severe rana");
        boolean sat = waitFor(context, server, 1600, s -> dev.leftbehind.dream.Aftermath.sitting() && aftermath(s).contains("(water)"));
        log("by the water: {} ({})", sat, server.computeOnServer(LeftBehindClientTest::aftermath));
        if (!sat) throw new AssertionError("Steve didn't go and sit by the water: " + server.computeOnServer(LeftBehindClientTest::aftermath));
        if (!server.computeOnServer(LeftBehindClientTest::aftermath).contains("lake waiting")) throw new AssertionError("No scene waiting at the lake");
        int state = server.computeOnServer(s -> dev.leftbehind.story.StoryDirector.findSteve(s.overworld()).getState());
        if (state != dev.leftbehind.entity.OriginalSteve.STATE_SIT) throw new AssertionError("He isn't sitting: state " + state);
        lookAtSteve(context, server, -6, -6);
        context.takeScreenshot("60_aftermath_by_the_water");

        // Pressed for answers, and asked to sleep again: no, and it costs.
        say(context, "steve, what happened in there?");
        boolean pressed = waitFor(context, server, 200, s -> dev.leftbehind.dream.Aftermath.get(s).pressure() >= 1);
        say(context, "steve, can you sleep tonight?");
        boolean refused = waitFor(context, server, 200, s -> dev.leftbehind.dream.Aftermath.get(s).pressure() >= 2);
        String asked = server.computeOnServer(LeftBehindClientTest::crossing);
        log("pressed {} refused to sleep {} ({}) ({})", pressed, refused, server.computeOnServer(LeftBehindClientTest::aftermath), asked);
        if (!pressed) throw new AssertionError("Pressing him for answers didn't count");
        if (!refused || asked.contains("WILLING")) throw new AssertionError("He agreed to sleep during the aftermath: " + asked);

        // 'You came back': find him there, and he says it.
        server.runCommand("leftbehind aftermath ready");
        lookAtSteve(context, server, -3, -2);
        // He finishes whatever he's saying first.
        boolean scene = waitFor(context, server, 800, s -> aftermath(s).contains("lake scene"));
        context.waitTicks(60);
        float bars = context.computeOnClient(client -> dev.leftbehind.client.fx.ScreenFx.cinema());
        String music = context.computeOnClient(client -> dev.leftbehind.client.fx.ScoreClient.last());
        context.takeScreenshot("61_you_came_back");
        log("scene {} bars {} music {}", scene, bars, music);
        if (!scene) throw new AssertionError("'You came back' didn't start: " + server.computeOnServer(LeftBehindClientTest::aftermath));
        if (bars < 0.9f) throw new AssertionError("No cutscene bars: " + bars);
        if (!"music.after".equals(music)) throw new AssertionError("The scene played " + music + ", not music.after");
        boolean question = waitFor(context, server, 2400, s -> aftermath(s).contains("lake asked"));
        context.waitTicks(20);
        context.takeScreenshot("62_can_you_stay");
        log("asked to stay: {} ({})", question, server.computeOnServer(LeftBehindClientTest::aftermath));
        if (!question) throw new AssertionError("He never asked: " + server.computeOnServer(LeftBehindClientTest::aftermath));
        // Stay.
        boolean stayed = waitFor(context, server, 900, s -> aftermath(s).contains("lake stayed"));
        float barsAfter = context.computeOnClient(client -> dev.leftbehind.client.fx.ScreenFx.cinema());
        log("stayed {} bars after {} ({})", stayed, barsAfter, server.computeOnServer(LeftBehindClientTest::aftermath));
        if (!stayed || !server.computeOnServer(s -> journal(s, "note_lake_stayed"))) throw new AssertionError("Staying with him didn't count");
        if (barsAfter > 0.1f) throw new AssertionError("The cutscene bars didn't go away");

        // A meal and a rose, his house mended, then something of his broken.
        server.runOnServer(s -> {
            var p = s.getPlayerList().getPlayers().getFirst();
            var steve = dev.leftbehind.story.StoryDirector.findSteve(s.overworld());
            var m = dev.leftbehind.memory.SteveMemory.get(s);
            var r = m.relationship(p.getUUID());
            dev.leftbehind.story.Reactions.item(steve, p, m, r, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BREAD));
            dev.leftbehind.story.Reactions.item(steve, p, m, r, new net.minecraft.world.item.ItemStack(dev.leftbehind.registry.ModItems.OLD_ROSE));
            for (int i = 0; i < 6; i++) dev.leftbehind.dream.Aftermath.placed(s.overworld(), p, origin.offset(i - 3, 0, -4));
        });
        int g = server.computeOnServer(LeftBehindClientTest::gestures);
        log("gestures after a meal, a rose and the house: {} ({})", g, server.computeOnServer(LeftBehindClientTest::aftermath));
        if ((g & 2) == 0 || (g & 4) == 0 || (g & 8) == 0) throw new AssertionError("Missing gestures: " + g);
        float trustBefore = server.computeOnServer(s -> dev.leftbehind.memory.SteveMemory.get(s).trust(s.getPlayerList().getPlayers().getFirst().getUUID()));
        server.runOnServer(s -> dev.leftbehind.dream.Aftermath.broke(s.overworld(), s.getPlayerList().getPlayers().getFirst(), origin.offset(1, 0, 1),
                net.minecraft.world.level.block.Blocks.OAK_PLANKS.defaultBlockState()));
        float trustAfter = server.computeOnServer(s -> dev.leftbehind.memory.SteveMemory.get(s).trust(s.getPlayerList().getPlayers().getFirst().getUUID()));
        log("broke his things: trust {} -> {}", trustBefore, trustAfter);
        if (trustAfter >= trustBefore) throw new AssertionError("Breaking his things didn't hurt");

        // Ready to talk: it's okay.
        server.runCommand("leftbehind aftermath progress 75");
        context.waitTicks(30);
        say(context, "steve, it's okay. you're safe now.");
        boolean talked = waitFor(context, server, 200, s -> (gestures(s) & 16) != 0);
        lookAtSteve(context, server, -3, -2);
        context.waitTicks(60);
        context.takeScreenshot("63_ready_to_talk");
        log("talked it through: {} ({})", talked, server.computeOnServer(LeftBehindClientTest::aftermath));
        if (!talked) throw new AssertionError("Reassurance didn't land once he was ready");

        // The end of it.
        server.runCommand("leftbehind aftermath progress 99");
        boolean over = waitFor(context, server, 1200, s -> !dev.leftbehind.dream.Aftermath.active(s));
        String end = server.computeOnServer(s -> "aftermaths " + dev.leftbehind.memory.SteveMemory.get(s).counter("aftermaths") + ", note "
                + journal(s, "note_aftermath") + ", state " + dev.leftbehind.story.StoryDirector.findSteve(s.overworld()).getState());
        log("over {}: {}", over, end);
        if (!over || !end.contains("aftermaths 1") || !end.contains("note true") || !end.endsWith("state 0")) throw new AssertionError("It didn't end right: " + end);

        // The journal: what to have ready for the next crossing.
        String page = server.computeOnServer(s -> {
            StringBuilder b = new StringBuilder();
            for (var c : dev.leftbehind.dream.Preparation.lines(s.getPlayerList().getPlayers().getFirst())) b.append(c.getString()).append(" | ");
            return b.toString();
        });
        log("preparation: {}", page);
        if (!page.contains("Before the next crossing") || !page.contains("Steve: ready")) throw new AssertionError("The preparation page is wrong: " + page);
        server.runOnServer(s -> dev.leftbehind.story.Journal.open(s.getPlayerList().getPlayers().getFirst()));
        context.waitTicks(20);
        context.takeScreenshot("64_journal_preparation");
        context.runOnClient(client -> client.gui.setScreen(null));
        log("aftermath test done");
    }


    // ---- 0.9: What Is Left ------------------------------------------------------------------------------

    private static String endings(net.minecraft.server.MinecraftServer s) {
        return dev.leftbehind.dream.Endings.status(s);
    }

    private static boolean flag(net.minecraft.server.MinecraftServer s, String f) {
        return dev.leftbehind.memory.SteveMemory.get(s).flag(f);
    }

    private static net.minecraft.server.level.ServerPlayer me(net.minecraft.server.MinecraftServer s) {
        return s.getPlayerList().getPlayers().getFirst();
    }

    /** Steve beside the player in the overworld, the dream started, and everyone through. */
    private static void crossAgain(ClientGameTestContext context, TestServerContext server, String why) {
        boolean steve = waitFor(context, server, 900, s -> dev.leftbehind.story.StoryDirector.findSteve(s.overworld()) != null);
        if (!steve) throw new AssertionError("No Steve in the overworld for " + why);
        server.runCommand("leftbehind aftermath end");
        server.runCommand("execute at @p run tp " + STEVE + " ~1 ~ ~1");
        context.waitTicks(10);
        server.runCommand("leftbehind crossing start");
        boolean in = waitFor(context, server, 200, s -> dev.leftbehind.dream.Expedition.get(s).active
                && dev.leftbehind.dream.DreamWorld.is(me(s).level()));
        if (!in) throw new AssertionError("The crossing for " + why + " didn't start: " + server.computeOnServer(LeftBehindClientTest::crossing));
        context.waitTicks(80);
        log("{}: {}", why, server.computeOnServer(LeftBehindClientTest::crossing));
    }

    /** The last crossing, as far as the middle: he is waiting, and the scene starts. */
    private static void toTheMiddle(ClientGameTestContext context, TestServerContext server, String why) {
        crossAgain(context, server, why);
        server.runCommand("leftbehind finale start");
        boolean waiting = waitFor(context, server, 200, s -> dev.leftbehind.dream.Finale.status().contains("step WAITING"));
        BlockPos mid = dev.leftbehind.dream.Finale.MIDDLE;
        server.runOnServer(s -> {
            var p = me(s);
            var steve = dev.leftbehind.story.StoryDirector.findSteve(dev.leftbehind.dream.DreamWorld.level(s));
            // Clear of the Crossing Walls (x and z of -1 and 0), on the ground.
            var hm = net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES;
            int y = p.level().getHeight(hm, mid.getX() - 5, mid.getZ() - 5);
            p.teleportTo(mid.getX() - 4.5, y, mid.getZ() - 4.5);
            p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, net.minecraft.world.phys.Vec3.atCenterOf(mid).add(0, 1, 0));
            if (steve != null) steve.teleportTo(mid.getX() - 2.5, p.level().getHeight(hm, mid.getX() - 3, mid.getZ() - 6), mid.getZ() - 5.5);
        });
        boolean talk = waitFor(context, server, 200, s -> dev.leftbehind.dream.Finale.status().contains("step TALK"));
        log("{}: waiting {}, talk {} ({})", why, waiting, talk, dev.leftbehind.dream.Finale.status());
        if (!talk) throw new AssertionError("The middle didn't start for " + why + ": " + dev.leftbehind.dream.Finale.status());
    }

    private static void undo(ClientGameTestContext context, TestServerContext server) {
        server.runCommand("leftbehind ending undo");
        context.waitTicks(40);
        server.runCommand("gamemode creative @a");
        server.runCommand("time set noon");
        log("undone: {}", server.computeOnServer(LeftBehindClientTest::endings));
    }

    /**
     * The end of the story, by hand: the player's house copied, the Last House found in Hell, the false home and the way out
     * of it, the middle with the whole scene and the choice window, Before the Seed with the morning and Alex, then Left
     * Behind, One With Him, Nothing Left (and bringing the world back), and It's All a Dream.
     */
    // ---- 0.9.1: his own house, staying busy, mining trips ---------------------------------------------------

    private static dev.leftbehind.entity.OriginalSteve steve(net.minecraft.server.MinecraftServer s) {
        return dev.leftbehind.story.StoryDirector.findSteve(s.overworld());
    }

    private static dev.leftbehind.memory.SteveMemory memory(net.minecraft.server.MinecraftServer s) {
        return dev.leftbehind.memory.SteveMemory.get(s);
    }

    /** Blocks standing in the box his house takes (the flat test world has nothing there on its own). */
    private static int countHouse(net.minecraft.server.MinecraftServer s, BlockPos site) {
        int n = 0;
        for (BlockPos q : BlockPos.betweenClosed(site, site.offset(6, 3, 6))) if (!s.overworld().getBlockState(q).isAir()) n++;
        return n;
    }

    private static boolean said(String what) {
        for (String line : dev.leftbehind.story.SteveVoice.RECENT) if (line.contains(what)) return true;
        return false;
    }

    /**
     * Steve's own house (LB_QUICK=home): he picks one spot and keeps it (a lost build carries on there without tearing
     * down what's up, a broken house is mended there, never a second house), sleeps in it at night when you're home,
     * says why he's going mining and takes no for an answer, talks about his house, and stays put while he's busy
     * instead of snapping to you, then walks after you when he isn't.
     */
    /** You're suddenly far off: he comes straight to you, on foot. */
    private static void farRun(ClientGameTestContext context, TestServerContext server) {
        server.runCommand("gamemode creative @a");
        server.runCommand("leftbehind settings hunt false");
        server.runCommand("leftbehind summon");
        server.runCommand("time set 1000");
        context.waitTicks(60);
        String wrong = null;
        for (int round = 0; round < 4; round++) {
            // Twice while he's on his way to you already, twice from standing around.
            boolean coming = round % 2 == 0;
            final int at = round;
            server.runCommand("execute at @p run tp " + STEVE + " ~14 ~ ~-6");
            if (coming) server.runOnServer(s -> steve(s).seek(me(s)));
            context.waitTicks(coming ? 5 : 100);
            server.runCommand("execute at " + STEVE + " run tp @p ~56 ~ ~");
            double start = server.computeOnServer(s -> (double) steve(s).distanceTo(me(s)));
            if (!coming) server.runOnServer(s -> steve(s).seek(me(s)));
            double most = start;
            StringBuilder way = new StringBuilder();
            double[] now = {start};
            for (int i = 0; i < 40 && now[0] > 12; i++) {
                context.waitTicks(10);
                now[0] = server.computeOnServer(s -> (double) steve(s).distanceTo(me(s)));
                most = Math.max(most, now[0]);
                way.append(Math.round(now[0])).append(' ');
                if (i % 4 == 0) server.runOnServer(s -> logSteve(s, "FAR " + at));
            }
            log("far, round {} ({}): from {} at most {}, then {}", round, coming ? "already coming" : "standing around", Math.round(start), Math.round(most), way);
            if (most > start + 6) wrong = "he first went the wrong way: " + way;
            if (now[0] > 12) wrong = "he never got to you: " + way;
        }
        // Way too far to walk with his ground asleep: he's put near you, and you're off again right after.
        server.runCommand("leftbehind trust @p 60");
        server.runOnServer(s -> steve(s).orderStay());
        BlockPos stayed = server.computeOnServer(s -> steve(s).blockPosition());
        server.runCommand("forceload add " + stayed.getX() + " " + stayed.getZ());
        server.runCommand("execute at " + STEVE + " run tp @p ~120 ~ ~");
        context.waitTicks(100);
        server.runOnServer(s -> steve(s).orderNothing());
        boolean came = waitFor(context, server, 20 * 120, s -> steve(s).distanceTo(me(s)) < 40);
        server.runCommand("forceload remove all");
        server.runCommand("execute at " + STEVE + " run tp @p ~56 ~ ~");
        StringBuilder after = new StringBuilder();
        double worst = 0;
        double gap = 99;
        for (int i = 0; i < 60 && gap > 12; i++) {
            String step = server.computeOnServer(s -> steve(s).blockPosition().getX() + "/" + me(s).blockPosition().getX() + (steve(s).seeking() ? "s" : "") + (steve(s).atHome() ? "h" : "")
                    + String.valueOf(steve(s).work().jobName()).replace("null", "")
                    + (steve(s).getNavigation().getTargetPos() == null ? "" : ">" + steve(s).getNavigation().getTargetPos().getX()));
            after.append(step).append(' ');
            context.waitTicks(10);
            gap = server.computeOnServer(s -> (double) steve(s).distanceTo(me(s)));
            worst = Math.max(worst, gap);
        }
        log("fetched and off again: came {}, at most {}, he/you: {}", came, Math.round(worst), after);
        if (!came || gap > 12 || worst > 64) wrong = "after being fetched: at most " + Math.round(worst) + " away";
        if (wrong != null) throw new AssertionError("Far off, " + wrong);
    }

    /** Up a tree, on a spire, on a ledge, down a hole, with nothing in his pockets: he always gets away from there. */
    private static void stuckRun(ClientGameTestContext context, TestServerContext server) {
        server.runCommand("gamemode creative @a");
        server.runCommand("leftbehind settings hunt false");
        server.runCommand("leftbehind summon");
        server.runCommand("time set 1000");
        context.waitTicks(100);
        java.util.List<String> wrong = new java.util.ArrayList<>();
        BlockPos home = server.computeOnServer(s -> me(s).blockPosition());

        // He never turns up on a treetop, also when the hillside goes right up to one.
        java.util.List<BlockPos> tops = server.computeOnServer(s -> {
            var level = s.overworld();
            java.util.List<BlockPos> out = new java.util.ArrayList<>();
            for (BlockPos c : BlockPos.betweenClosed(home.offset(-44, 0, -44), home.offset(44, 0, 44))) {
                int y = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, c.getX(), c.getZ());
                int ground = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, c.getX(), c.getZ());
                BlockPos top = new BlockPos(c.getX(), y, c.getZ());
                if (y - ground < 4 || !dev.leftbehind.entity.SteveMoves.grown(level, top.below())) continue;
                if (out.stream().allMatch(o -> o.distSqr(top) > 12 * 12)) out.add(top);
            }
            return out;
        });
        log("treetops around: {}", tops.size());
        int[] arrived = server.computeOnServer(s -> {
            var level = s.overworld();
            int n = 0, up = 0;
            for (BlockPos t : tops) {
                BlockPos beside = dev.leftbehind.story.StoryDirector.surfaceNear(level, t, 4, 9);
                if (beside == null) continue;
                me(s).teleportTo(beside.getX() + 0.5, beside.getY(), beside.getZ() + 0.5);
                for (int i = 0; i < 12; i++) {
                    BlockPos at = dev.leftbehind.entity.Arrival.near(level, me(s), 12, 24);
                    if (at == null) continue;
                    n++;
                    if (dev.leftbehind.entity.SteveMoves.grown(level, at.below())) up++;
                }
            }
            return new int[]{n, up};
        });
        log("arrivals: {} of which in a tree {}", arrived[0], arrived[1]);
        if (arrived[0] == 0 || arrived[1] > 0) wrong.add(arrived[1] + " of " + arrived[0] + " arrivals in a tree");

        String only = System.getenv("LB_ONLYSTUCK");
        // LB_REPEAT: the same places again, each time somewhere else.
        int repeat = Integer.parseInt(System.getenv().getOrDefault("LB_REPEAT", "1"));
        for (int n = 0; n < 11 * repeat; n++) {
            int round = n % 11;
            boolean tree = round < 4;
            if (only != null && round != Integer.parseInt(only)) continue;
            if (tree && round >= tops.size()) continue;
            boolean cliff = round == 10 && n / 11 % 2 == 1; // every second time high above the ground
            String what = cliff ? "a flooded hole up on a cliff" : tree ? (round % 2 == 0 ? "treetop, he comes to you" : "treetop, on his own") : round == 4 ? "stone spire" : round == 5 ? "ledge in the air" : round == 6 ? "hole in the ground"
                    : round == 7 ? "under a waterfall" : round == 8 ? "a creeper in the tunnel"
                    : round == 9 ? "a hole full of water" : "a flooded hole with a lid on it";
            final int r = round;
            BlockPos top = server.computeOnServer(s -> {
                var level = s.overworld();
                BlockPos ground = dev.leftbehind.story.StoryDirector.surfaceNear(level, home, 4, 20);
                BlockPos at = tree ? tops.get(r) : ground;
                if (at == null) at = home;
                if (r == 4) {
                    for (int i = 0; i < 9; i++) level.setBlock(at.above(i), Blocks.STONE.defaultBlockState(), 3);
                    at = at.above(9);
                } else if (r == 5) {
                    at = at.above(13);
                    for (BlockPos p : BlockPos.betweenClosed(at.offset(-1, -1, -1), at.offset(1, -1, 1))) level.setBlock(p, Blocks.DIRT.defaultBlockState(), 3);
                } else if (r == 6) {
                    for (int i = 1; i <= 6; i++) level.setBlock(at.below(i), Blocks.AIR.defaultBlockState(), 3);
                    at = at.below(6);
                } else if (r == 7) {
                    // Ankle-deep running water all around him, and you straight above.
                    at = at.above(6);
                    for (BlockPos p : BlockPos.betweenClosed(at.offset(-9, -1, -9), at.offset(9, 18, 9))) {
                        level.setBlock(p, (p.getY() < at.getY() ? Blocks.STONE : Blocks.AIR).defaultBlockState(), 3);
                    }
                    level.setBlock(at.offset(4, 8, 0), Blocks.WATER.defaultBlockState(), 3);
                    level.setBlock(at.above(15), Blocks.GLASS.defaultBlockState(), 3);
                }
                if (r >= 9) {
                    // Six deep, one wide, and water running into it from the side.
                    at = at.above(cliff ? 15 : 2);
                    for (BlockPos p : BlockPos.betweenClosed(at.offset(-3, cliff ? -16 : -1, -3), at.offset(3, 7, 3))) {
                        level.setBlock(p, (p.getY() < at.getY() + 7 ? Blocks.STONE : Blocks.AIR).defaultBlockState(), 3);
                    }
                    for (int i = 0; i < 7; i++) level.setBlock(at.above(i), Blocks.AIR.defaultBlockState(), 3);
                    level.setBlock(at.offset(1, r == 9 ? 6 : 5, 0), Blocks.WATER.defaultBlockState(), 3);
                    if (r == 10) level.setBlock(at.above(6), Blocks.STONE.defaultBlockState(), 3);
                }
                if (r == 8) {
                    // A tunnel one block wide, closed behind him, a calm creeper right in front of him, and you far past it.
                    at = at.above(4);
                    for (BlockPos p : BlockPos.betweenClosed(at.offset(-2, -1, -2), at.offset(12, 2, 2))) level.setBlock(p, Blocks.STONE.defaultBlockState(), 3);
                    for (BlockPos p : BlockPos.betweenClosed(at, at.offset(12, 1, 0))) level.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
                }
                BlockPos you = dev.leftbehind.story.StoryDirector.surfaceNear(level, r == 8 ? at.offset(26, 0, 0) : at, r == 8 ? 0 : 12, r == 8 ? 6 : 18);
                if (r == 7) you = at.above(16);
                if (you != null) me(s).teleportTo(you.getX() + 0.5, you.getY(), you.getZ() + 0.5);
                var who = steve(s);
                who.work().cancel();
                who.moves().reset();
                who.work().take(st -> true, 9999);
                who.getNavigation().stop();
                who.setHealth(who.getMaxHealth());
                who.setAirSupply(who.getMaxAirSupply());
                who.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
                who.teleportTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
                if (r == 7) who.work().give(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.COBBLESTONE, 32));
                if (r == 8) {
                    who.work().give(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STONE_SWORD));
                    net.minecraft.world.entity.EntityTypes.CREEPER.spawn(level, at.offset(2, 0, 0), net.minecraft.world.entity.EntitySpawnReason.COMMAND);
                }
                if (r == 7) who.orderStay();
                else if (r != 1 && r != 3) who.seek(me(s));
                return at.immutable();
            });
            int took = -1;
            String last = "";
            if (r == 7) {
                // Give the water time to spread first.
                if (!waitFor(context, server, 20 * 30, s -> s.overworld().getFluidState(top).getAmount() > 0)) wrong.add("no water in the waterfall case");
                server.runOnServer(s -> {
                    log("water where he stands: {}", s.overworld().getFluidState(top).getAmount());
                    steve(s).teleportTo(top.getX() + 0.5, top.getY(), top.getZ() + 0.5);
                    steve(s).orderNothing();
                    steve(s).seek(me(s));
                });
            }
            // By hand a stone takes him four seconds. When you're at the foot of the hill it's a whole staircase of them.
            for (int i = 0; i < (cliff ? 300 : r == 6 || r == 10 ? 180 : 90) && took < 0; i++) {
                if (r >= 6 && i % 5 == 4 && i < 30) server.runOnServer(s -> {
                    var who = steve(s);
                    logSteve(s, "STUCK " + what);
                    log("   feet {} head {} air {} under {} speed {} y {}", s.overworld().getFluidState(who.blockPosition()).getAmount(),
                            s.overworld().getFluidState(who.blockPosition().above()).getAmount(), who.getAirSupply(), who.isUnderWater(), who.getDeltaMovement(), who.getY());
                });
                context.waitTicks(20);
                last = server.computeOnServer(s -> {
                    var level = s.overworld();
                    var who = steve(s);
                    BlockPos feet = who.blockPosition();
                    boolean offIt = r == 8 ? feet.getX() > top.getX() + 11 : who.onGround() && !dev.leftbehind.entity.SteveMoves.grown(level, feet.below())
                            && (r >= 6 ? feet.getY() >= top.getY() + (r >= 9 ? 7 : 5) : feet.getY() <= top.getY() - (r == 5 ? 9 : 3));
                    // You can be lower than the hole, too: next to you is out as well.
                    if ((r == 6 || r >= 9) && who.distanceTo(me(s)) < 8) offIt = true;
                    // And a tree at the foot of a hill has you standing higher than its top.
                    if (tree && who.onGround() && !dev.leftbehind.entity.SteveMoves.grown(level, feet.below()) && who.distanceTo(me(s)) < 8) offIt = true;
                    String creeper = r != 8 ? "" : level.getEntitiesOfClass(net.minecraft.world.entity.monster.Creeper.class, who.getBoundingBox().inflate(16))
                            .stream().map(c -> " creeper " + c.blockPosition().toShortString() + " hp " + Math.round(c.getHealth()) + " swell " + c.getSwellDir()).reduce("", String::concat);
                    return (offIt ? "OFF " : "") + feet.toShortString() + " on " + level.getBlockState(feet.below()).getBlock().getName().getString() + ", you " + Math.round(who.distanceTo(me(s))) + " away" + creeper + " hp " + Math.round(who.getHealth()) + " job " + who.work().jobName() + " " + who.moves().describe();
                });
                if (last.startsWith("OFF")) took = i + 1;
                else if (i % (r == 8 ? 3 : 10) == (r == 8 ? 2 : 9)) log("{}: after {} s at {}", what, i + 1, last);
            }
            log("STUCK {}: from {} {} ({})", what, top.toShortString(), took < 0 ? "NEVER" : "away in " + took + " s", last);
            if (took < 0) wrong.add(what + ": " + last);
            if (r == 7) context.takeScreenshot("stuck_water");
        }
        if (!wrong.isEmpty()) throw new AssertionError("He stays stuck: " + wrong);
    }

    private static void homeRun(ClientGameTestContext context, TestServerContext server) {
        server.runCommand("gamemode creative @a");
        server.runCommand("leftbehind settings hunt false");
        server.runCommand("leftbehind summon");
        server.runCommand("leftbehind trust @p 60");
        server.runCommand("leftbehind sanity 90");
        server.runCommand("time set 1000");
        context.waitTicks(40);
        server.runCommand("execute at @p run tp " + STEVE + " ~3 ~ ~");
        server.runOnServer(s -> {
            var w = steve(s).work();
            for (int i = 0; i < 4; i++) w.give(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.OAK_PLANKS, 64));
            w.give(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.OAK_LOG, 16));
            w.give(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BED.red()));
            w.give(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.OAK_DOOR));
            w.give(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.TORCH, 16));
            w.give(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.COBBLESTONE, 64));
        });
        context.waitTicks(20);

        // He starts his house, and remembers the spot.
        boolean started = server.computeOnServer(s -> steve(s).work().chores().build().startHome(s.overworld(), memory(s), me(s), me(s).blockPosition()));
        BlockPos site = server.computeOnServer(s -> dev.leftbehind.entity.SteveHome.origin(memory(s)));
        log("house started {} at {}", started, site);
        if (!started || site == null) throw new AssertionError("Steve didn't start his house");

        // Partway, the build is lost (as if he'd died): he goes back to the same spot, and what's up stays up.
        boolean some = waitFor(context, server, 20 * 60 * 3, s -> countHouse(s, site) >= 30);
        int before = server.computeOnServer(s -> countHouse(s, site));
        server.runOnServer(s -> steve(s).work().chores().build().cancel());
        server.runCommand("execute at @p run tp @p ~30 ~ ~");
        context.waitTicks(10);
        boolean resumed = server.computeOnServer(s -> steve(s).work().chores().build().startHome(s.overworld(), memory(s), me(s), me(s).blockPosition()));
        BlockPos again = server.computeOnServer(s -> steve(s).work().chores().build().origin());
        log("half built {} ({} blocks); went back {} to {}", some, before, resumed, again);
        if (!resumed || !site.equals(again)) throw new AssertionError("He started a second house at " + again + " instead of going back to " + site);
        int lowest = before;
        for (int i = 0; i < 15; i++) {
            context.waitTicks(20);
            lowest = Math.min(lowest, server.computeOnServer(s -> countHouse(s, site)));
        }
        log("while going on with it: {} -> lowest {}", before, lowest);
        if (lowest < before - 3) throw new AssertionError("Going back to his house, he tore down what was built: " + before + " -> " + lowest);
        boolean finished = waitFor(context, server, 20 * 60 * 8, s -> dev.leftbehind.entity.SteveHome.built(memory(s)));
        server.runOnServer(s -> {
            var p = me(s);
            p.getAbilities().flying = true;
            p.onUpdateAbilities();
            p.teleportTo(s.overworld(), site.getX() + 14.5, site.getY() + 5, site.getZ() + 14.5, java.util.Set.of(), 135f, 20f, false);
        });
        context.waitTicks(30);
        context.takeScreenshot("90_his_house");
        log("finished {} ({})", finished, server.computeOnServer(s -> steve(s).work().chores().build().progress()));
        if (!finished) throw new AssertionError("Steve never finished his house: " + server.computeOnServer(s -> steve(s).work().chores().build().progress()));

        // Somebody breaks it: two walls. He mends it where it stands.
        server.runOnServer(s -> {
            for (int dx = 0; dx < 7; dx++) {
                for (int y = 0; y < 3; y++) {
                    for (int dz : new int[]{0, 6}) {
                        BlockPos q = site.offset(dx, y, dz);
                        if (!(s.overworld().getBlockState(q).getBlock() instanceof net.minecraft.world.level.block.DoorBlock)) {
                            s.overworld().setBlock(q, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
                        }
                    }
                }
            }
        });
        float broken = server.computeOnServer(s -> steve(s).work().chores().build().homeIntact(s.overworld(), memory(s)));
        long doneBefore = server.computeOnServer(s -> memory(s).counter("builds_done"));
        server.runOnServer(s -> steve(s).work().give(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.OAK_PLANKS, 64)));
        boolean mending = server.computeOnServer(s -> steve(s).work().chores().build().startHome(s.overworld(), memory(s), me(s), me(s).blockPosition()));
        BlockPos mendAt = server.computeOnServer(s -> steve(s).work().chores().build().origin());
        boolean mended = waitFor(context, server, 20 * 60 * 6, s -> memory(s).counter("builds_done") > doneBefore);
        float after = server.computeOnServer(s -> steve(s).work().chores().build().homeIntact(s.overworld(), memory(s)));
        context.takeScreenshot("91_mended");
        log("broken {} -> mending {} at {} -> mended {} ({}; {}; carries {})", broken, mending, mendAt, mended, after,
                server.computeOnServer(s -> steve(s).work().chores().build().progress()), server.computeOnServer(s -> steve(s).work().describe()));
        if (broken >= 0.8f) throw new AssertionError("Breaking two walls didn't count as broken: " + broken);
        if (!mending || !site.equals(mendAt) || !mended || after < 0.95f) throw new AssertionError("He didn't mend his house where it stands: " + after);

        // The last hole is in the roof, and his own head is in it: he stood on two blocks to reach. He comes down and closes it.
        long doneAgain = server.computeOnServer(s -> memory(s).counter("builds_done"));
        server.runOnServer(s -> {
            var air = net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();
            for (int dx = 1; dx < 6; dx++) for (int y = 0; y < 3; y++) {
                BlockPos q = site.offset(dx, y, 0);
                if (!(s.overworld().getBlockState(q).getBlock() instanceof net.minecraft.world.level.block.DoorBlock)) s.overworld().setBlock(q, air, 3);
            }
            s.overworld().setBlock(site.offset(3, 3, 3), air, 3);
            steve(s).work().cancel();
            steve(s).work().give(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.OAK_PLANKS, 32));
            steve(s).work().chores().build().startHome(s.overworld(), memory(s), me(s), me(s).blockPosition());
            // After he made his plan, as if he had put them there himself.
            for (int y = 0; y < 2; y++) s.overworld().setBlock(site.offset(3, y, 3), net.minecraft.world.level.block.Blocks.DIRT.defaultBlockState(), 3);
            steve(s).teleportTo(site.getX() + 3.5, site.getY() + 2, site.getZ() + 3.5);
        });
        boolean closed = waitFor(context, server, 20 * 60 * 3, s -> memory(s).counter("builds_done") > doneAgain);
        String under = server.computeOnServer(s -> steve(s).blockPosition().subtract(site).toShortString() + ", roof " + s.overworld().getBlockState(site.offset(3, 3, 3)).getBlock().getName().getString());
        log("the last hole, with his head in it: closed {} ({})", closed, under);
        if (!closed || server.computeOnServer(s -> s.overworld().getBlockState(site.offset(3, 3, 3)).isAir())) throw new AssertionError("He stood there with his head in his own roof: " + under);
        int otherDoors = server.computeOnServer(s -> {
            int n = 0;
            for (BlockPos q : BlockPos.betweenClosed(site.offset(-48, -2, -48), site.offset(54, 4, 54))) {
                boolean inBox = q.getX() >= site.getX() && q.getX() < site.getX() + 7 && q.getZ() >= site.getZ() && q.getZ() < site.getZ() + 7;
                if (!inBox && s.overworld().getBlockState(q).getBlock() instanceof net.minecraft.world.level.block.DoorBlock) n++;
            }
            return n;
        });
        if (otherDoors > 0) throw new AssertionError("There's another house: " + otherDoors + " doors outside his");

        // A mining trip of his own: he says why first, and "no" means no.
        server.runCommand("time set 2000");
        server.runCommand("execute at " + STEVE + " run tp @p ~4 ~ ~");
        server.runOnServer(s -> {
            var p = me(s);
            p.getAbilities().flying = false;
            p.onUpdateAbilities();
            var w = steve(s).work();
            for (var item : new net.minecraft.world.item.Item[]{net.minecraft.world.item.Items.STONE_PICKAXE, net.minecraft.world.item.Items.STONE_SWORD,
                    net.minecraft.world.item.Items.STONE_AXE, net.minecraft.world.item.Items.FURNACE}) {
                w.give(new net.minecraft.world.item.ItemStack(item));
            }
            w.give(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.COOKED_BEEF, 8));
            w.give(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.TORCH, 16));
            dev.leftbehind.story.SteveVoice.RECENT.clear();
        });
        boolean proposed = waitFor(context, server, 20 * 60 * 2, s -> steve(s).work().goals().tripProposed());
        log("trip proposed {}: {}", proposed, String.join(" | ", dev.leftbehind.story.SteveVoice.RECENT));
        if (!proposed) throw new AssertionError("Steve never said he wanted to go mining: " + server.computeOnServer(s -> steve(s).work().goals().doingLine()));
        if (!said("iron") && !said("stone")) throw new AssertionError("He didn't say why he's going: " + String.join(" | ", dev.leftbehind.story.SteveVoice.RECENT));
        lookAtSteve(context, server, 3, 0);
        context.takeScreenshot("92_about_to_go");
        say(context, "steve, no, stay up here");
        boolean declined = waitFor(context, server, 200, s -> !steve(s).work().goals().tripProposed() && (said("Tomorrow, then") || said("Not today")));
        context.waitTicks(400);
        boolean went = server.computeOnServer(s -> steve(s).work().goals().trip() != null);
        log("declined {}, went anyway {}", declined, went);
        if (!declined || went) throw new AssertionError("He didn't take no for an answer");

        // His house in words.
        dev.leftbehind.story.SteveVoice.RECENT.clear();
        say(context, "steve, where do you live?");
        boolean where = waitFor(context, server, 200, s -> said("I built it myself") || said("My house. Over there"));
        say(context, "steve, why do you have a house?");
        boolean why = waitFor(context, server, 300, s -> said("somewhere to come back to"));
        log("where {} why {}: {}", where, why, String.join(" | ", dev.leftbehind.story.SteveVoice.RECENT));
        if (!where || !why) throw new AssertionError("He couldn't talk about his house");

        // Night, with you home: he goes over, goes in, and sleeps in his own bed. In the morning he gets up.
        server.runOnServer(s -> {
            var p = me(s);
            p.teleportTo(site.getX() + 12.5, site.getY(), site.getZ() + 3.5);
        });
        server.runCommand("time set 14000");
        boolean asleep = waitFor(context, server, 20 * 60 * 2, s -> steve(s).isSleeping()
                && dev.leftbehind.entity.SteveHome.inside(memory(s), steve(s).position()));
        server.runOnServer(s -> {
            var p = me(s);
            BlockPos center = dev.leftbehind.entity.SteveHome.center(memory(s));
            p.teleportTo(center.getX() + 0.5, center.getY(), center.getZ() + 0.5);
            p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, steve(s).position());
        });
        context.waitTicks(30);
        context.takeScreenshot("93_asleep_at_home");
        log("asleep at home {} ({})", asleep, server.computeOnServer(s -> steve(s).position().toString()));
        if (!asleep) throw new AssertionError("Steve didn't sleep in his own house");
        server.runCommand("time set 1000");
        boolean up = waitFor(context, server, 400, s -> !steve(s).isSleeping() && !steve(s).atHome());
        log("up in the morning {} (sleeping {}, at home {})", up, server.computeOnServer(s -> steve(s).isSleeping()),
                server.computeOnServer(s -> steve(s).atHome()));
        if (!up) throw new AssertionError("He didn't get up in the morning");

        // Busy (told to stay), you go far: he stays where he is. Not busy: he comes after you.
        server.runOnServer(s -> steve(s).orderStay());
        BlockPos stayed = server.computeOnServer(s -> steve(s).blockPosition());
        java.util.UUID who = server.computeOnServer(s -> memory(s).steveId);
        server.runCommand("forceload add " + stayed.getX() + " " + stayed.getZ());
        server.runCommand("execute at " + STEVE + " run tp @p ~120 ~ ~");
        context.waitTicks(20 * 30);
        double moved = server.computeOnServer(s -> steve(s) == null ? -1 : Math.sqrt(steve(s).blockPosition().distSqr(stayed)));
        boolean same = server.computeOnServer(s -> who.equals(memory(s).steveId));
        log("busy, you 120 away: he moved {}, same Steve {}", moved, same);
        if (moved > 6 || moved < 0 || !same) throw new AssertionError("He snapped to you while busy: moved " + moved + ", same " + same);
        server.runOnServer(s -> steve(s).orderNothing());
        boolean came = waitFor(context, server, 20 * 120, s -> steve(s).distanceTo(me(s)) < 40);
        log("not busy: came after you {} ({} away)", came, server.computeOnServer(s -> steve(s).distanceTo(me(s))));
        if (!came) throw new AssertionError("He never came after you");
        // Close enough that his ground is awake: he walks the whole way, no jump.
        server.runCommand("forceload remove all");
        server.runCommand("execute at " + STEVE + " run tp @p ~56 ~ ~");
        double[] walk = {Double.NaN, Double.NaN, 0};
        boolean walked = waitFor(context, server, 20 * 90, s -> {
            var st = steve(s);
            if (st == null) return false;
            if (!Double.isNaN(walk[0])) walk[2] = Math.max(walk[2], Math.hypot(st.getX() - walk[0], st.getZ() - walk[1]));
            walk[0] = st.getX();
            walk[1] = st.getZ();
            return st.distanceTo(me(s)) < 16;
        });
        log("56 away, not busy: walked over {}, biggest step {} per half second", walked, walk[2]);
        if (!walked || walk[2] > 12) throw new AssertionError("He didn't walk over to you: " + walked + ", step " + walk[2]);
        log("home test done");
    }

    /**
     * Things Steve starts with you (LB_QUICK=together): food when you're hurt, "come see" (he fetches you and leads you
     * to a calf), hide and seek (he hides where you can't see him, you find him), sitting at sunset with a memory, and
     * torches when it's dark and you have none.
     */
    private static void togetherRun(ClientGameTestContext context, TestServerContext server) {
        server.runCommand("gamemode survival @a");
        server.runCommand("difficulty easy");
        server.runCommand("leftbehind settings hunt false");
        server.runCommand("leftbehind summon");
        server.runCommand("leftbehind trust @p 60");
        server.runCommand("leftbehind sanity 90");
        server.runCommand("time set 1000");
        server.runCommand("gamerule spawn_monsters false");
        context.waitTicks(40);
        server.runCommand("execute at @p run tp " + STEVE + " ~3 ~ ~");
        server.runOnServer(s -> {
            var w = steve(s).work();
            w.give(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BREAD, 8));
            w.give(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.TORCH, 16));
        });
        context.waitTicks(20);

        // You're hurt: he comes over with food.
        server.runOnServer(s -> {
            me(s).setHealth(6f);
            me(s).getFoodData().setFoodLevel(12);
        });
        boolean fed = waitFor(context, server, 20 * 40, s -> {
            int bread = 0;
            for (int i = 0; i < me(s).getInventory().getContainerSize(); i++) {
                if (me(s).getInventory().getItem(i).is(net.minecraft.world.item.Items.BREAD)) bread++;
            }
            return bread > 0;
        });
        log("hurt: he brought food {} ({})", fed, String.join(" | ", dev.leftbehind.story.SteveVoice.RECENT));
        if (!fed) throw new AssertionError("He didn't bring you food when you were hurt");
        server.runOnServer(s -> {
            me(s).setHealth(20f);
            me(s).getFoodData().setFoodLevel(20);
        });

        // Come see: a calf off to the side. He comes and gets you, leads, waits, and shows you.
        server.runCommand("execute at @p run summon minecraft:cow ~-16 ~ ~10 {Age:-24000,NoAI:1b}");
        server.runCommand("execute at @p run summon minecraft:cow ~-17 ~ ~11 {NoAI:1b}");
        context.waitTicks(10);
        boolean calf = server.computeOnServer(s -> !s.overworld().getEntitiesOfClass(net.minecraft.world.entity.animal.Animal.class,
                me(s).getBoundingBox().inflate(30), net.minecraft.world.entity.animal.Animal::isBaby).isEmpty());
        boolean showing = server.computeOnServer(s -> steve(s).work().chores().together().showNow(s.overworld(), memory(s), me(s)));
        log("calf {}, he wants to show it {}", calf, showing);
        if (!calf || !showing) throw new AssertionError("Nothing to show: calf " + calf + ", showing " + showing);
        boolean shown = false;
        for (int i = 0; i < 60 && !shown; i++) {
            context.waitTicks(20);
            // You follow him, a few steps behind.
            server.runOnServer(s -> {
                var st = steve(s);
                if (st.distanceTo(me(s)) > 6) {
                    net.minecraft.world.phys.Vec3 back = st.position().subtract(st.getLookAngle().multiply(3, 0, 3));
                    me(s).teleportTo(back.x, st.getY(), back.z);
                }
            });
            shown = said("little one") || said("how small");
        }
        server.runOnServer(s -> {
            var cows = s.overworld().getEntitiesOfClass(net.minecraft.world.entity.animal.Animal.class, me(s).getBoundingBox().inflate(30),
                    net.minecraft.world.entity.animal.Animal::isBaby);
            if (!cows.isEmpty()) me(s).lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, cows.getFirst().position());
        });
        context.waitTicks(20);
        context.takeScreenshot("95_come_see");
        log("come see: shown {} ({})", shown, String.join(" | ", dev.leftbehind.story.SteveVoice.RECENT));
        if (!shown) throw new AssertionError("He never showed you the calf");
        context.waitTicks(100);

        // Hide and seek, with a few walls around to hide behind.
        server.runCommand("execute at @p run fill ~14 ~ ~-3 ~14 ~2 ~3 minecraft:oak_planks");
        server.runCommand("execute at @p run fill ~-14 ~ ~-3 ~-14 ~2 ~3 minecraft:oak_planks");
        server.runCommand("execute at @p run fill ~-3 ~ ~14 ~3 ~2 ~14 minecraft:oak_planks");
        server.runCommand("execute at @p run fill ~-3 ~ ~-14 ~3 ~2 ~-14 minecraft:oak_planks");
        context.waitTicks(10);
        say(context, "steve, let's play hide and seek");
        boolean counting = waitFor(context, server, 200, s -> said("Count to twenty") || said("Close your eyes"));
        boolean hidden = waitFor(context, server, 20 * 45, s -> "hide".equals(steve(s).work().jobName())
                && steve(s).getPose() == net.minecraft.world.entity.Pose.CROUCHING);
        double far = server.computeOnServer(s -> (double) steve(s).distanceTo(me(s)));
        boolean outOfSight = server.computeOnServer(s -> !me(s).hasLineOfSight(steve(s)));
        log("hide and seek: counting {}, hidden {} {} away, out of sight {} ({})", counting, hidden, far, outOfSight,
                String.join(" | ", dev.leftbehind.story.SteveVoice.RECENT));
        context.takeScreenshot("96_hiding");
        if (!counting || !hidden || far < 8 || !outOfSight) throw new AssertionError("He didn't hide properly");
        server.runOnServer(s -> {
            var st = steve(s);
            me(s).teleportTo(st.getX() + 1.5, st.getY(), st.getZ());
            me(s).lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, st.position().add(0, 1, 0));
        });
        boolean found = waitFor(context, server, 200, s -> said("ound me"));
        context.waitTicks(10);
        context.takeScreenshot("97_found");
        log("found him {}", found);
        if (!found) throw new AssertionError("Finding him did nothing");
        context.waitTicks(20 * 8);

        // Dusk: he asks you to sit with him, sits, looks west and tells you something.
        server.runCommand("execute at @p run fill ~-20 ~ ~-20 ~20 ~3 ~20 minecraft:air replace minecraft:oak_planks");
        server.runCommand("execute at @p run tp " + STEVE + " ~2 ~ ~");
        server.runCommand("time set 11700");
        boolean asked = waitFor(context, server, 20 * 60, s -> said("sun's going down"));
        boolean sat = waitFor(context, server, 20 * 20, s -> steve(s).getState() == dev.leftbehind.entity.OriginalSteve.STATE_SIT);
        boolean memory = waitFor(context, server, 20 * 20, s -> said("count the colours") || said("forget a little") || said("doesn't know what it wants")
                || said("didn't go down") || said("Nobody stops") || said("edges"));
        server.runOnServer(s -> {
            var st = steve(s);
            me(s).teleportTo(st.getX() + 3, st.getY(), st.getZ() + 2);
            me(s).lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, st.position().add(-6, 1.5, -2));
        });
        context.waitTicks(10);
        context.takeScreenshot("98_sunset");
        log("sunset: asked {}, sat {}, memory {} ({})", asked, sat, memory, String.join(" | ", dev.leftbehind.story.SteveVoice.RECENT));
        if (!asked || !sat || !memory) throw new AssertionError("He didn't sit with you at sunset");

        // Dark, and you have no torches: he gives you some.
        server.runCommand("time set 14000");
        boolean torches = waitFor(context, server, 20 * 60, s -> {
            for (int i = 0; i < me(s).getInventory().getContainerSize(); i++) {
                if (me(s).getInventory().getItem(i).is(net.minecraft.world.item.Items.TORCH)) return true;
            }
            return false;
        });
        log("night: torches {}", torches);
        if (!torches) throw new AssertionError("He didn't hand you torches in the dark");
        log("together test done");
    }

    /**
     * Something in the trees (LB_QUICK=presence): at night in a wood, alone, the presence rises (the screen and the
     * drone follow it), things happen around you, a shape passes the edge of the screen, a figure between the trees is
     * gone the moment you look at it; and in a chase, hiding where he can't see you until he loses you.
     */
    private static void presenceRun(ClientGameTestContext context, TestServerContext server) {
        server.runCommand("gamemode creative @a");
        server.runCommand("leftbehind settings hunt false");
        server.runCommand("leftbehind summon");
        server.runCommand("leftbehind act 3");
        server.runCommand("leftbehind sanity 70");
        server.runCommand("gamerule spawn_monsters false");
        server.runCommand("time set 1000");
        context.waitTicks(220); // the act card
        // A wood: trunks every four blocks and a roof of leaves.
        server.runCommand("execute at @p run fill ~-14 ~4 ~-14 ~14 ~6 ~14 minecraft:oak_leaves[persistent=true]");
        for (int dx = -12; dx <= 12; dx += 4) {
            for (int dz = -12; dz <= 12; dz += 4) {
                if (dx == 0 && dz == 0) continue;
                server.runCommand("execute at @p run fill ~" + dx + " ~ ~" + dz + " ~" + dx + " ~4 ~" + dz + " minecraft:oak_log");
            }
        }
        // Steve stays home, far off.
        server.runCommand("execute at @p run tp " + STEVE + " ~70 ~ ~");
        server.runOnServer(s -> steve(s).orderStay());
        server.runCommand("time set 18000");
        boolean risen = waitFor(context, server, 20 * 45, s -> dev.leftbehind.story.Presence.get(me(s)) > 0.6f);
        float level = server.computeOnServer(s -> dev.leftbehind.story.Presence.get(me(s)));
        float onScreen = context.computeOnClient(c -> dev.leftbehind.client.fx.ScreenFx.presence());
        log("presence: risen {} ({}), on screen {}", risen, level, onScreen);
        if (!risen || onScreen < 0.3f) throw new AssertionError("The presence never rose: " + level + ", screen " + onScreen);
        long before = server.computeOnServer(s -> memory(s).counter("presence_events"));
        for (int i = 0; i < 4; i++) {
            server.runOnServer(s -> dev.leftbehind.story.Presence.soon(me(s)));
            context.waitTicks(40);
        }
        long events = server.computeOnServer(s -> memory(s).counter("presence_events")) - before;
        log("presence events: {}", events);
        if (events < 3) throw new AssertionError("Hardly anything happened in the trees: " + events);
        context.takeScreenshot("99_presence");
        server.runOnServer(s -> dev.leftbehind.fx.Fx.edge(me(s), true));
        context.waitTicks(4);
        context.takeScreenshot("100_edge");

        // A figure between the trees, off to the side: look at it and it's gone.
        server.runOnServer(s -> {
            var p = me(s);
            p.teleportTo(p.getX(), p.getY(), p.getZ());
            p.setYRot(0f);
            p.setXRot(0f);
            net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(p, new dev.leftbehind.fx.HallucinationPayload(
                    dev.leftbehind.fx.HallucinationPayload.CLEAR, 0, 0, 0, 0, 0f, 0));
            net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(p, new dev.leftbehind.fx.HallucinationPayload(
                    dev.leftbehind.fx.HallucinationPayload.HIM, dev.leftbehind.fx.HallucinationPayload.SHY, p.getX() + 14, p.getY(), p.getZ() + 14, 135f, 200));
        });
        context.waitTicks(10);
        int seen = context.computeOnClient(c -> dev.leftbehind.client.fx.Phantoms.count());
        server.runCommand("execute as @a at @s run tp @s ~ ~ ~ -45 0");
        context.waitTicks(10);
        int after = context.computeOnClient(c -> dev.leftbehind.client.fx.Phantoms.count());
        log("figure: there {}, after looking {}", seen, after);
        if (seen != 1 || after != 0) throw new AssertionError("The figure didn't vanish when looked at: " + seen + " -> " + after);

        // The chase: shut in where he can't see you, he loses you.
        server.runCommand("execute at @p run fill ~-1 ~-1 ~-1 ~1 ~2 ~1 minecraft:stone hollow");
        server.runCommand("execute at @p run summon leftbehind:herobrine ~22 ~ ~");
        context.waitTicks(5);
        boolean hunting = server.computeOnServer(s -> {
            var list = s.overworld().getEntitiesOfClass(dev.leftbehind.entity.Herobrine.class, me(s).getBoundingBox().inflate(40));
            if (list.isEmpty()) return false;
            list.getFirst().startHunt(s.overworld(), me(s));
            return list.getFirst().isHunting();
        });
        boolean lost = waitFor(context, server, 20 * 50, s -> memory(s).counter("hunts_escaped") > 0);
        context.waitTicks(10);
        context.takeScreenshot("101_he_lost_you");
        log("chase: hunting {}, lost you {}", hunting, lost);
        if (!hunting || !lost) throw new AssertionError("Hiding didn't work: hunting " + hunting + ", lost " + lost);
        // To see it: dusk in the wood, out of the box.
        server.runCommand("execute at @p run fill ~-2 ~-1 ~-2 ~2 ~3 ~2 minecraft:air replace minecraft:stone");
        server.runCommand("title @a clear");
        server.runCommand("time set 12600");
        server.runCommand("execute as @a at @s run tp @s ~2 ~ ~2 30 -5");
        context.waitTicks(60);
        context.takeScreenshot("102_presence_dusk");
        server.runOnServer(s -> dev.leftbehind.fx.Fx.edge(me(s), false));
        context.waitTicks(6);
        context.takeScreenshot("103_edge_dusk");
        log("presence test done");
    }

    /**
     * The structure and event fixes (LB_QUICK=audit): the places stay off your builds and his house, the hallway won't
     * dig through a mine, pillars stand on the ground and not on a tree, the door haunt shuts the door again, the
     * reset haunt leaves your floor, and a sleepwalk with griefing off leaves the page on the ground, not in it.
     */
    private static void auditRun(ClientGameTestContext context, TestServerContext server) {
        server.runCommand("gamemode creative @a");
        server.runCommand("leftbehind settings hunt false");
        server.runCommand("leftbehind summon");
        server.runCommand("leftbehind act 2");
        server.runCommand("gamerule spawn_monsters false");
        server.runCommand("time set 1000");
        context.waitTicks(220); // the act card
        server.runCommand("execute as @a at @s run tp @s ~ ~ ~ 0 0");
        context.waitTicks(5);

        // Builds and his house keep the places away.
        String places = server.computeOnServer(s -> {
            var level = s.overworld();
            var p = me(s).blockPosition();
            net.minecraft.core.BlockPos hut = p.offset(26, 0, 0);
            for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) for (int dy = 0; dy < 3; dy++) {
                if (Math.abs(dx) == 2 || Math.abs(dz) == 2) level.setBlock(hut.offset(dx, dy, dz), net.minecraft.world.level.block.Blocks.OAK_PLANKS.defaultBlockState(), 3);
            }
            boolean byHut = dev.leftbehind.story.Places.builtNear(level, hut.offset(6, 0, 0), 9);
            boolean clear = dev.leftbehind.story.Places.builtNear(level, p.offset(-26, 0, 0), 9);
            var memory = memory(s);
            // The story may have put a place here already (the box, say), and that keeps its own ground clear: take spots with
            // nothing near them yet, so his house is the only thing that can make the difference.
            memory.clearFlag("home_site");
            net.minecraft.core.BlockPos near = null;
            net.minecraft.core.BlockPos far = null;
            for (int dx = 0; dx <= 400 && far == null; dx += 40) {
                near = p.offset(dx + 8, 0, 44);
                net.minecraft.core.BlockPos away = p.offset(dx, 0, -40);
                if (!dev.leftbehind.story.Places.nearOther(memory, near, 40) && !dev.leftbehind.story.Places.nearOther(memory, away, 40)) far = away;
            }
            if (far == null) return "no empty ground to try it on";
            dev.leftbehind.entity.SteveHome.remember(memory, near.offset(-8, 0, -4), net.minecraft.core.Direction.SOUTH);
            boolean byHome = dev.leftbehind.story.Places.nearOther(memory, near, 40);
            boolean farHome = dev.leftbehind.story.Places.nearOther(memory, far, 40);
            memory.clearFlag("home_site");
            return byHut + " " + clear + " " + byHome + " " + farHome;
        });
        log("places: by the hut, in the clear, by his house, far from it: {}", places);
        if (!places.equals("true false true false")) throw new AssertionError("Places don't keep away from builds and his house: " + places);

        // The hallway won't dig through somebody's mine.
        String hall = server.computeOnServer(s -> {
            var level = s.overworld();
            var at = me(s).blockPosition().offset(-12, 0, 6);
            var east = net.minecraft.core.Direction.EAST;
            boolean before = dev.leftbehind.story.Structures.builtAlong(level, at, east);
            level.setBlock(at.relative(east, 2).below(3), net.minecraft.world.level.block.Blocks.COBBLESTONE.defaultBlockState(), 3);
            boolean after = dev.leftbehind.story.Structures.builtAlong(level, at, east);
            return before + " " + after;
        });
        log("hallway path: clear {}, through a mine {}", hall.split(" ")[0], hall.split(" ")[1]);
        if (!hall.equals("false true")) throw new AssertionError("The hallway check doesn't see a mine: " + hall);

        // Pillars on the ground, even where a tree stands.
        String pillars = server.computeOnServer(s -> {
            var level = s.overworld();
            var p = me(s).blockPosition();
            var center = p.offset(0, 0, 22);
            for (int i = 0; i < 8; i++) {
                double a = Math.PI * 2 * i / 8;
                var spot = center.offset((int) Math.round(Math.cos(a) * 7), 0, (int) Math.round(Math.sin(a) * 7));
                for (int dy = 0; dy < 6; dy++) level.setBlock(spot.above(dy), net.minecraft.world.level.block.Blocks.OAK_LOG.defaultBlockState(), 3);
                level.setBlock(spot.above(6), net.minecraft.world.level.block.Blocks.OAK_LEAVES.defaultBlockState()
                        .setValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT, true), 3);
            }
            var tree = center.offset(7, 0, 0);
            int ground = dev.leftbehind.story.Places.groundY(level, tree.getX(), tree.getZ());
            dev.leftbehind.story.Structures.build(level, memory(s), dev.leftbehind.story.Structures.Kind.PILLARS, center, net.minecraft.core.Direction.NORTH);
            int onGround = 0;
            for (int i = 0; i < 8; i++) {
                double a = Math.PI * 2 * i / 8;
                var spot = center.offset((int) Math.round(Math.cos(a) * 7), 0, (int) Math.round(Math.sin(a) * 7));
                var st = level.getBlockState(spot);
                if (st.is(net.minecraft.world.level.block.Blocks.COBBLESTONE) || st.is(net.minecraft.world.level.block.Blocks.MOSSY_COBBLESTONE)) onGround++;
            }
            return (ground == p.getY()) + " " + onGround;
        });
        log("pillars: ground found under a tree {}, pillars standing on the ground {}", pillars.split(" ")[0], pillars.split(" ")[1]);
        if (!pillars.equals("true 7")) throw new AssertionError("Pillars don't stand on the ground: " + pillars);
        double[] home = server.computeOnServer(s -> new double[]{me(s).getX(), me(s).getY(), me(s).getZ()});
        server.runOnServer(s -> {
            me(s).getAbilities().flying = true;
            me(s).onUpdateAbilities();
        });
        server.runCommand("execute as @a at @s run tp @s ~ ~6 ~6 0 15");
        context.waitTicks(30);
        context.takeScreenshot("110_pillars_in_trees");
        server.runCommand(String.format(java.util.Locale.ROOT, "tp @a %.2f %.2f %.2f 0 0", home[0], home[1], home[2]));
        server.runOnServer(s -> {
            me(s).getAbilities().flying = false;
            me(s).onUpdateAbilities();
        });
        context.waitTicks(10);

        // The door haunt shuts the door again.
        server.runCommand("execute at @p run setblock ~ ~ ~-8 minecraft:oak_door[half=lower,facing=south]");
        server.runCommand("execute at @p run setblock ~ ~1 ~-8 minecraft:oak_door[half=upper,facing=south]");
        server.runCommand("time set 18000");
        context.waitTicks(5);
        String doorBefore = server.computeOnServer(s -> {
            var p = me(s);
            var pos = p.blockPosition().offset(0, 0, -8);
            return s.overworld().getBlockState(pos) + " player " + p.position() + " yaw " + p.getYRot() + " near "
                    + s.overworld().getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, new net.minecraft.world.phys.AABB(pos).inflate(1.5)).size();
        });
        log("door before: {}", doorBefore);
        boolean forced = server.computeOnServer(s -> dev.leftbehind.story.Haunt.force(s.overworld(), me(s), "door"));
        context.waitTicks(5);
        boolean open = server.computeOnServer(s -> doorOpen(s, me(s).blockPosition().offset(0, 0, -8)));
        boolean shut = waitFor(context, server, 20 * 20, s -> !doorOpen(s, me(s).blockPosition().offset(0, 0, -8)));
        log("door haunt: ran {}, opened {}, shut again {}", forced, open, shut);
        if (!forced || !open || !shut) throw new AssertionError("The door haunt left the door open: " + forced + " " + open + " " + shut);

        // The reset haunt: the walls go for a moment, the floor stays.
        server.runCommand("execute at @p run fill ~-6 ~-1 ~-6 ~6 ~-1 ~6 minecraft:oak_planks");
        server.runCommand("execute at @p run fill ~-5 ~ ~-5 ~5 ~1 ~5 minecraft:oak_planks hollow");
        server.runCommand("execute at @p run fill ~-4 ~ ~-4 ~4 ~1 ~4 minecraft:air");
        context.waitTicks(10);
        boolean reset = server.computeOnServer(s -> dev.leftbehind.story.Haunt.force(s.overworld(), me(s), "reset"));
        context.waitTicks(20);
        String seen = context.computeOnClient(c -> {
            var at = c.player.blockPosition();
            return c.level.getBlockState(at.offset(4, -1, 0)).getBlock().getDescriptionId() + " " + c.level.getBlockState(at.offset(5, 0, 0)).isAir();
        });
        log("reset haunt: ran {}, floor and wall on screen: {}", reset, seen);
        if (!reset || !seen.equals("block.minecraft.oak_planks true")) throw new AssertionError("The reset haunt hid the floor: " + seen);
        context.waitTicks(60);
        server.runCommand("execute at @p run fill ~-6 ~-1 ~-6 ~6 ~1 ~6 minecraft:air replace minecraft:oak_planks");
        server.runCommand("execute at @p run fill ~-6 ~-1 ~-6 ~6 ~-1 ~6 minecraft:grass_block replace minecraft:air");

        // A sleepwalk with griefing off: nothing dug, so the page is left on the ground.
        server.runCommand("gamerule mob_griefing false");
        server.runCommand("execute at @p run tp " + STEVE + " ~3 ~ ~");
        context.waitTicks(10);
        boolean walk = server.computeOnServer(s -> dev.leftbehind.story.Scenes.start(s.overworld(), steve(s), dev.leftbehind.story.Scenes.Kind.SLEEPWALK));
        boolean over = waitFor(context, server, 20 * 90, s -> dev.leftbehind.story.Scenes.kind() == dev.leftbehind.story.Scenes.Kind.NONE);
        String item = server.computeOnServer(s -> {
            var level = s.overworld();
            var items = level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, steve(s).getBoundingBox().inflate(12));
            if (items.isEmpty()) return "none";
            var it = items.getFirst();
            var pos = it.blockPosition();
            return it.getItem().getHoverName().getString() + " in the open " + level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
        });
        server.runCommand("gamerule mob_griefing true");
        log("sleepwalk without griefing: started {}, over {}, found {}", walk, over, item);
        if (!walk || !over || !item.endsWith("in the open true")) throw new AssertionError("The sleepwalk page is in the ground: " + item);
        log("audit test done");
    }

    private static boolean doorOpen(net.minecraft.server.MinecraftServer s, net.minecraft.core.BlockPos pos) {
        var st = s.overworld().getBlockState(pos);
        return st.getBlock() instanceof net.minecraft.world.level.block.DoorBlock && st.getValue(net.minecraft.world.level.block.DoorBlock.OPEN);
    }

    /**
     * Somebody walks behind you in a tunnel (LB_QUICK=tunnel): steps that follow and go on after you stop, the torches going
     * out one by one (only for you), him standing there, and everything back when you look. And turning round to make him go.
     * Then the hunt: the stare holds until it's over, he comes, and he's gone for good when it ends.
     */
    private static void tunnelRun(ClientGameTestContext context, TestServerContext server) {
        server.runCommand("gamemode survival @a");
        server.runCommand("effect give @a resistance infinite 4 true");
        server.runCommand("gamerule spawn_mobs false");
        server.runCommand("leftbehind act 3");
        server.runCommand("leftbehind settings hunt true");
        server.runCommand("time set 6000");
        BlockPos top = server.computeOnServer(s -> me(s).blockPosition()).offset(0, 0, 60);
        server.runOnServer(s -> {
            for (int x = -4; x <= 84; x++) for (int z = -6; z <= 6; z++) for (int y = -1; y < 18; y++) {
                boolean room = x >= 0 && x <= 80 && Math.abs(z) <= 1 && y >= 0 && y <= 2;
                s.overworld().setBlock(top.offset(x, y, z), (room ? net.minecraft.world.level.block.Blocks.AIR : net.minecraft.world.level.block.Blocks.STONE)
                        .defaultBlockState(), 2);
            }
            for (int x = 4; x <= 80; x += 8) {
                s.overworld().setBlock(top.offset(x, 1, 1), net.minecraft.world.level.block.Blocks.WALL_TORCH.defaultBlockState()
                        .setValue(net.minecraft.world.level.block.WallTorchBlock.FACING, net.minecraft.core.Direction.NORTH), 3);
            }
        });
        for (boolean face : new boolean[]{false, true}) {
            server.runCommand("tp @p " + (top.getX() + 3) + " " + top.getY() + " " + top.getZ() + " -90 5");
            context.waitTicks(20);
            walk(context, server, 14, 1);
            boolean began = server.computeOnServer(s -> dev.leftbehind.story.Tunnels.force(me(s)));
            context.waitTicks(200);
            var stage = server.computeOnServer(s -> dev.leftbehind.story.Tunnels.stage(me(s)));
            log("walk began {}, then {}", began, stage);
            if (!began || stage != dev.leftbehind.story.Tunnels.Stage.BEHIND) throw new AssertionError("Nobody walks behind you: " + began + " " + stage);
            walk(context, server, 24, 1);
            context.takeScreenshot("140_behind_you_" + face);
            if (face) {
                // Round, and straight at him.
                server.runCommand("execute as @p at @s run tp @s ~ ~ ~ 90 5");
                walk(context, server, 9, -1);
                var after = server.computeOnServer(s -> dev.leftbehind.story.Tunnels.stage(me(s)));
                log("faced him: {}", after);
                if (after != dev.leftbehind.story.Tunnels.Stage.IDLE) throw new AssertionError("You walked at him and he didn't go: " + after);
                continue;
            }
            for (int i = 0; i < 3; i++) {
                context.waitTicks(30);
                walk(context, server, 3, 1);
            }
            walk(context, server, 14, 1);
            boolean lights = waitFor(context, server, 200, s -> dev.leftbehind.story.Tunnels.stage(me(s)) == dev.leftbehind.story.Tunnels.Stage.LIGHTS);
            context.waitTicks(120);
            int out = context.computeOnClient(client -> {
                int n = 0;
                for (int x = 4; x <= 80; x += 8) if (client.level.getBlockState(top.offset(x, 1, 1)).isAir()) n++;
                return n;
            });
            int world = server.computeOnServer(s -> {
                int n = 0;
                for (int x = 4; x <= 80; x += 8) if (s.overworld().getBlockState(top.offset(x, 1, 1)).isAir()) n++;
                return n;
            });
            context.takeScreenshot("141_lights_out");
            boolean there = waitFor(context, server, 200, s -> dev.leftbehind.story.Tunnels.stage(me(s)) == dev.leftbehind.story.Tunnels.Stage.THERE);
            server.runCommand("execute as @p at @s run tp @s ~ ~ ~ 90 2");
            context.waitTicks(12);
            context.takeScreenshot("142_he_is_there");
            boolean over = waitFor(context, server, 300, s -> dev.leftbehind.story.Tunnels.stage(me(s)) == dev.leftbehind.story.Tunnels.Stage.IDLE);
            context.waitTicks(20);
            int stillOut = context.computeOnClient(client -> {
                int n = 0;
                for (int x = 4; x <= 80; x += 8) if (client.level.getBlockState(top.offset(x, 1, 1)).isAir()) n++;
                return n;
            });
            context.takeScreenshot("143_over");
            log("lights {} ({} out for you, {} really), there {}, over {}, {} still out", lights, out, world, there, over, stillOut);
            if (!lights || out < 2 || world != 0 || !there || !over || stillOut != 0) throw new AssertionError("The walk went wrong");
        }

        // The hunt starts with the stare, and he stands still until it's over.
        server.runCommand("tp @p " + (top.getX() + 3) + " " + top.getY() + " " + top.getZ() + " -90 5");
        context.waitTicks(10);
        server.runCommand("leftbehind herobrine hunt");
        context.waitTicks(10);
        net.minecraft.world.phys.Vec3 from = server.computeOnServer(s -> dev.leftbehind.story.StoryDirector.activeHerobrine() == null ? null : dev.leftbehind.story.StoryDirector.activeHerobrine().position());
        if (from == null) throw new AssertionError("No hunt");
        server.runCommand("execute as @p at @s run tp @s ~ ~ ~ facing " + from.x + " " + (from.y + 1.6) + " " + from.z);
        for (int i = 0; i < 3; i++) {
            context.waitTicks(16);
            context.takeScreenshot("144_stare_" + i);
        }
        // Look away before it runs. (Caught, he'd let you go: it would be the first time.)
        server.runCommand("execute as @p at @s run tp @s ~ ~ ~ ~120 20");
        net.minecraft.world.phys.Vec3 still = server.computeOnServer(s -> dev.leftbehind.story.StoryDirector.activeHerobrine() == null ? null : dev.leftbehind.story.StoryDirector.activeHerobrine().position());
        boolean held = still != null && still.distanceTo(from) < 0.5;
        boolean came = waitFor(context, server, 200, s -> {
            var h = dev.leftbehind.story.StoryDirector.activeHerobrine();
            return h == null || h.position().distanceTo(from) > 2;
        });
        log("the stare: he stood still {}, then came {}", held, came);
        if (!held || !came) throw new AssertionError("The stare went wrong: " + held + " " + came);
        // He gets to you: face to face, his hand coming up, and then you're gone.
        server.runCommand("effect clear @a");
        double stood = server.computeOnServer(s -> (double) dev.leftbehind.story.StoryDirector.activeHerobrine().distanceTo(me(s)));
        boolean face = waitFor(context, server, 200, s -> {
            var h = dev.leftbehind.story.StoryDirector.activeHerobrine();
            return h != null && h.taking();
        });
        context.waitTicks(9);
        context.takeScreenshot("145_face_to_face");
        boolean died = waitFor(context, server, 60, s -> !me(s).isAlive());
        log("he got to you: from {} blocks, face to face {}, died {}", Math.round(stood), face, died);
        if (!face || !died) throw new AssertionError("He never got to you: " + face + " " + died);
        context.waitTicks(30);
        context.takeScreenshot("146_taken");
        server.runOnServer(s -> s.getPlayerList().respawn(me(s), false, net.minecraft.world.entity.Entity.RemovalReason.KILLED));
        context.waitTicks(40);
        server.runCommand("leftbehind herobrine watch");
        context.waitTicks(20);
        server.runOnServer(s -> {
            var h = dev.leftbehind.story.StoryDirector.activeHerobrine();
            if (h != null) h.vanish(s.overworld(), false);
        });
        context.waitTicks(4);
        context.takeScreenshot("147_vanish");
        boolean counted = server.computeOnServer(s -> dev.leftbehind.story.StoryDirector.activeHerobrine() == null);
        // Coming apart takes him a second and a bit.
        waitFor(context, server, 60, s -> s.overworld().getEntities(dev.leftbehind.registry.ModEntities.HEROBRINE, h -> true).isEmpty());
        int left = server.computeOnServer(s -> {
            var all = s.overworld().getEntities(dev.leftbehind.registry.ModEntities.HEROBRINE, h -> true);
            for (var h : all) log("still here: {} {} {} old, gone {}", h.mode(), h.position(), h.tickCount, h.gone());
            return all.size();
        });
        log("vanished: counts as gone {}, {} left", counted, left);
        if (!counted || left != 0) throw new AssertionError("He didn't go: " + counted + " " + left);
        log("tunnel test done");
    }

    /** Walks along the tunnel at walking pace. */
    private static void walk(ClientGameTestContext context, TestServerContext server, int blocks, int dir) {
        for (int i = 0; i < blocks * 5; i++) {
            server.runCommand("execute as @p at @s run tp @s ~" + (dir * 0.2) + " ~ ~");
            context.waitTicks(1);
        }
    }

    /** Says something to him, and what he said back. */
    private static String said(ClientGameTestContext context, TestServerContext server, String text) {
        server.runOnServer(s -> {
            dev.leftbehind.story.SteveVoice.reset();
            dev.leftbehind.story.SteveVoice.RECENT.clear();
        });
        context.runOnClient(client -> client.player.connection.sendChat(text));
        for (int i = 0; i < 12; i++) {
            context.waitTicks(10);
            String all = server.computeOnServer(s -> String.join(" | ", dev.leftbehind.story.SteveVoice.RECENT));
            if (!all.isEmpty()) return all;
        }
        return "";
    }

    /**
     * Steve is never just gone (LB_QUICK=lost): he comes down into a mine after you, comes when he's called from far
     * away, goes down instead of dying and gets up with help or without, comes back the next morning if you killed him,
     * joins in with what you're doing, leaves his own things when you walk off, and always has an answer.
     */
    private static void lostRun(ClientGameTestContext context, TestServerContext server) {
        server.runCommand("gamemode creative @a");
        server.runCommand("leftbehind settings hunt false");
        server.runCommand("gamerule spawn_mobs false");
        server.runCommand("leftbehind summon");
        server.runCommand("leftbehind trust @p 60");
        server.runCommand("leftbehind sanity 90");
        server.runCommand("time set 1000");
        context.waitTicks(40);

        // He answers anything, and never says he doesn't know the word.
        server.runCommand("execute at @p run tp " + STEVE + " ~3 ~ ~");
        context.waitTicks(20);
        String[] lines = {"what is a blast furnace?", "what is a phantom", "why is the moon square", "my flibberghast is wobbly", "can you juggle",
                "who built the pyramids?", "ugh this is terrible", "how do quantum computers work", "purple monkey dishwasher", "steve where are you"};
        for (String line : lines) {
            server.runCommand("execute at @p run tp " + STEVE + " ~3 ~ ~");
            String back = said(context, server, line);
            log("said \"{}\" -> {}", line, back);
            if (back.isEmpty()) throw new AssertionError("Steve had nothing to say to: " + line);
            String low = back.toLowerCase(java.util.Locale.ROOT);
            if (low.contains("have a word for") || low.contains("know that word") || low.contains("came after me. what") || low.contains("learning words")) {
                throw new AssertionError("Steve still says he doesn't know the word: " + back);
            }
        }

        // You go down into the rock without him: he comes down after you, to where you can walk to.
        BlockPos top = server.computeOnServer(s -> me(s).blockPosition());
        server.runCommand("execute at @p run fill ~-8 -55 ~-3 ~8 -47 ~3 stone");
        server.runOnServer(s -> {
            // The flat test world is only a few blocks deep: a hill over the room makes it a mine.
            for (int x = -12; x <= 12; x++) for (int z = -12; z <= 12; z++) for (int y = 0; y < 34; y++) {
                boolean room = Math.abs(x) <= 9 && Math.abs(z) <= 1 && y >= 1 && y <= 3;
                s.overworld().setBlock(new BlockPos(top.getX() + 60 + x, top.getY() - 1 + y, top.getZ() + z),
                        (room ? net.minecraft.world.level.block.Blocks.AIR : net.minecraft.world.level.block.Blocks.STONE).defaultBlockState(), 2);
            }
        });
        server.runCommand("gamemode survival @a");
        server.runCommand("effect give @a resistance infinite 4 true");
        server.runCommand("tp @p " + (top.getX() + 60) + " " + top.getY() + " " + top.getZ());
        server.runCommand("tp " + STEVE + " " + (top.getX() + 60) + " " + (top.getY() + 33) + " " + top.getZ());
        context.waitTicks(20);
        double before = server.computeOnServer(s -> (double) steve(s).distanceTo(me(s)));
        boolean down = waitFor(context, server, 20 * 75, s -> steve(s) != null && steve(s).distanceTo(me(s)) < 12 && Math.abs(steve(s).getY() - me(s).getY()) < 3);
        log("in the mine: {} blocks above, came down {} ({})", Math.round(before), down, server.computeOnServer(s -> steve(s).blockPosition().toShortString()));
        if (before < 25) throw new AssertionError("Steve wasn't left above the mine: " + before);
        if (!down) throw new AssertionError("Steve never came down into the mine: " + server.computeOnServer(s -> steve(s).blockPosition()));
        context.takeScreenshot("130_in_the_mine");

        // Far away, and called: he says where he is, and comes.
        server.runCommand("tp @p " + top.getX() + " " + top.getY() + " " + top.getZ());
        server.runCommand("tp " + STEVE + " " + (top.getX() - 70) + " " + top.getY() + " " + top.getZ());
        context.waitTicks(20);
        String where = server.computeOnServer(s -> dev.leftbehind.story.Whereabouts.of(me(s)).text());
        context.runOnClient(client -> net.minecraft.client.KeyMapping.click(com.mojang.blaze3d.platform.InputConstants.Type.KEYBOARD.getOrCreate(
                com.mojang.blaze3d.platform.InputConstants.KEY_Y)));
        context.waitTicks(10);
        context.takeScreenshot("131_where_is_steve");
        context.runOnClient(client -> client.player.connection.sendChat("steve come here"));
        context.waitTicks(10);
        boolean came = waitFor(context, server, 20 * 40, s -> steve(s) != null && steve(s).distanceTo(me(s)) < 12);
        log("where: \"{}\"; came when called {}", where, came);
        if (!where.contains("blocks west")) throw new AssertionError("Wrong about where he is: " + where);
        if (!came) throw new AssertionError("Steve didn't come when he was called");

        // The world can't kill him: he goes down, and gets up with you beside him.
        server.runCommand("effect clear @a");
        server.runCommand("gamemode creative @a");
        server.runCommand("execute at @p run tp " + STEVE + " ~8 ~ ~");
        context.waitTicks(10);
        server.runCommand("damage " + STEVE + " 500 minecraft:explosion");
        context.waitTicks(20);
        boolean isDown = server.computeOnServer(s -> steve(s) != null && steve(s).down());
        String hurt = server.computeOnServer(s -> dev.leftbehind.story.Whereabouts.of(me(s)).text());
        server.runCommand("execute at " + STEVE + " run tp @p ~2 ~ ~ facing entity " + STEVE);
        context.waitTicks(30);
        context.takeScreenshot("132_steve_is_hurt");
        boolean up = waitFor(context, server, 200, s -> steve(s) != null && !steve(s).down());
        log("hurt: down {} (\"{}\"), helped up {}", isDown, hurt, up);
        if (!isDown || !up) throw new AssertionError("Going down and being helped up didn't work: " + isDown + " " + up);
        // On his own, somewhere you can't see.
        server.runCommand("tp " + STEVE + " " + (top.getX() - 60) + " " + top.getY() + " " + (top.getZ() + 20));
        context.waitTicks(5);
        server.runCommand("damage " + STEVE + " 500 minecraft:lava");
        context.waitTicks(10);
        boolean again = server.computeOnServer(s -> steve(s) != null && steve(s).down());
        boolean alone = waitFor(context, server, 20 * 70, s -> steve(s) != null && !steve(s).down());
        boolean back = waitFor(context, server, 20 * 60, s -> steve(s) != null && steve(s).distanceTo(me(s)) < 16);
        log("alone: down {}, up {}, near again {}", again, alone, back);
        if (!again || !alone || !back) throw new AssertionError("Hurt out of sight, he was lost: " + again + " " + alone + " " + back);

        // You kill him: he's back the next morning.
        server.runOnServer(s -> steve(s).hurtServer(s.overworld(), s.overworld().damageSources().playerAttack(me(s)), 5000f));
        context.waitTicks(30);
        boolean dead = server.computeOnServer(s -> memory(s).steveDead);
        String gone = server.computeOnServer(s -> dev.leftbehind.story.Whereabouts.of(me(s)).text());
        context.waitTicks(1300);
        server.runCommand("time add 24000");
        boolean returned = waitFor(context, server, 600, s -> steve(s) != null);
        log("killed: dead {} (\"{}\"), back the next morning {}", dead, gone, returned);
        if (!dead || !returned) throw new AssertionError("Killed, he didn't come back in the morning: " + dead + " " + returned);

        // He does what you're doing. You chop, he chops. You leave, he drops it and comes along.
        server.runCommand("leftbehind trust @p 60");
        server.runCommand("leftbehind anger @p 0");
        server.runCommand("execute at @p run tp " + STEVE + " ~3 ~ ~");
        server.runCommand("execute at " + STEVE + " run fill ~6 ~ ~-1 ~6 ~5 ~-1 oak_log");
        server.runCommand("execute at " + STEVE + " run fill ~4 ~4 ~-3 ~8 ~6 ~1 oak_leaves[persistent=true] keep");
        server.runOnServer(s -> {
            for (int i = 0; i < 6; i++) dev.leftbehind.entity.Company.broke(me(s), net.minecraft.world.level.block.Blocks.OAK_LOG.defaultBlockState());
        });
        boolean chops = waitFor(context, server, 260, s -> steve(s) != null && "gather".equals(steve(s).work().jobName()));
        log("you chop, he chops: {}", chops);
        if (!chops) throw new AssertionError("Steve didn't join in with the chopping");
        for (int i = 0; i < 8; i++) {
            server.runCommand("execute at @p run tp @p ~ ~ ~5");
            context.waitTicks(20);
        }
        String doing = server.computeOnServer(s -> dev.leftbehind.entity.Company.doing(me(s)) + " " + steve(s).work().jobName());
        for (int i = 0; i < 10; i++) {
            server.runCommand("execute at @p run tp @p ~ ~ ~4");
            context.waitTicks(20);
        }
        double behind = server.computeOnServer(s -> (double) steve(s).distanceTo(me(s)));
        log("you leave: {}, he's {} blocks behind", doing, Math.round(behind));
        if (!doing.startsWith("TRAVEL") || doing.contains("gather")) throw new AssertionError("You left and he went on with his own thing: " + doing);
        if (behind > 30) throw new AssertionError("Steve didn't keep up: " + behind);
        // The same when you've told him to follow you: he follows, and when you stop to chop, he chops.
        String follows = said(context, server, "steve follow me");
        context.waitTicks(100);
        server.runCommand("execute at @p run tp " + STEVE + " ~3 ~ ~");
        server.runCommand("execute at " + STEVE + " run fill ~6 ~ ~-1 ~6 ~5 ~-1 oak_log");
        server.runCommand("execute at " + STEVE + " run fill ~4 ~4 ~-3 ~8 ~6 ~1 oak_leaves[persistent=true] keep");
        server.runOnServer(s -> {
            for (int i = 0; i < 6; i++) dev.leftbehind.entity.Company.broke(me(s), net.minecraft.world.level.block.Blocks.OAK_LOG.defaultBlockState());
        });
        boolean helps = waitFor(context, server, 200, s -> steve(s) != null && "gather".equals(steve(s).work().jobName()));
        boolean still = server.computeOnServer(s -> steve(s).followingId() != null);
        log("told to follow ({}), he still helps: {} (following {})", follows, helps, still);
        if (!helps || !still) throw new AssertionError("Following you, Steve didn't help: " + helps + " " + still);
        log("lost test done");
    }

    /**
     * The journal book (LB_QUICK=journal): it opens as a book, chapters and entries open on the right-hand page, what
     * you haven't seen yet is marked, and a torn page opens straight to its entry.
     */
    private static void journalRun(ClientGameTestContext context, TestServerContext server) {
        server.runCommand("gamemode creative @a");
        server.runCommand("leftbehind settings hunt false");
        server.runCommand("leftbehind summon");
        server.runCommand("leftbehind act 2");
        server.runCommand("gamerule spawn_monsters false");
        server.runCommand("time set 1000");
        context.waitTicks(220); // the act card
        server.runOnServer(s -> {
            for (String id : new String[]{"note_pillars", "note_hallway", "page_hall", "note_footsteps", "note_box"}) {
                dev.leftbehind.story.Journal.unlock(s, id);
            }
        });
        context.waitTicks(10);
        hud(context, false);
        server.runCommand("execute as @p run steve journal");
        context.waitTicks(20);
        String first = context.computeOnClient(c -> c.gui.screen() instanceof dev.leftbehind.client.screen.JournalScreen j
                ? "book, " + j.freshCount() + " new" : String.valueOf(c.gui.screen()));
        log("journal: {}", first);
        if (!first.startsWith("book")) throw new AssertionError("The journal didn't open as a book: " + first);
        context.takeScreenshot("120_journal_overview");
        context.runOnClient(c -> ((dev.leftbehind.client.screen.JournalScreen) c.gui.screen())
                .showChapter(dev.leftbehind.story.Journal.Section.NOTE.ordinal()));
        context.waitTicks(5);
        context.takeScreenshot("121_journal_notes");
        context.runOnClient(c -> ((dev.leftbehind.client.screen.JournalScreen) c.gui.screen()).showEntry("page_hall"));
        context.waitTicks(5);
        context.takeScreenshot("122_journal_page");
        String open = context.computeOnClient(c -> ((dev.leftbehind.client.screen.JournalScreen) c.gui.screen()).openEntry());
        if (!"page_hall".equals(open)) throw new AssertionError("The entry didn't open: " + open);
        context.runOnClient(c -> c.gui.setScreen(null));
        context.waitTicks(5);

        // Two more found while it was shut: those two are the new ones next time.
        server.runOnServer(s -> {
            dev.leftbehind.story.Journal.unlock(s, "note_glimpse");
            dev.leftbehind.story.Journal.unlock(s, "note_reset");
        });
        server.runCommand("execute as @p run steve journal");
        context.waitTicks(20);
        int fresh = context.computeOnClient(c -> c.gui.screen() instanceof dev.leftbehind.client.screen.JournalScreen j ? j.freshCount() : -1);
        log("journal again: {} new", fresh);
        if (fresh != 2) throw new AssertionError("Expected 2 new entries the second time, got " + fresh);
        context.runOnClient(c -> c.gui.setScreen(null));
        context.waitTicks(5);

        // A torn page opens straight to what's on it.
        server.runCommand("execute as @p run steve journal page_hall");
        context.waitTicks(20);
        String direct = context.computeOnClient(c -> c.gui.screen() instanceof dev.leftbehind.client.screen.JournalScreen j ? j.openEntry() : "none");
        log("journal straight to: {}", direct);
        if (!"page_hall".equals(direct)) throw new AssertionError("Opening an entry by name didn't go to it: " + direct);
        context.runOnClient(c -> c.gui.setScreen(null));
        context.waitTicks(5);

        // And the J key.
        context.runOnClient(c -> net.minecraft.client.KeyMapping.click(com.mojang.blaze3d.platform.InputConstants.Type.KEYBOARD
                .getOrCreate(com.mojang.blaze3d.platform.InputConstants.KEY_J)));
        context.waitTicks(20);
        boolean byKey = context.computeOnClient(c -> c.gui.screen() instanceof dev.leftbehind.client.screen.JournalScreen);
        log("journal by the J key: {}", byKey);
        if (!byKey) throw new AssertionError("The J key didn't open the journal");
        context.runOnClient(c -> c.gui.setScreen(null));
        // Everything found: long chapter names and long lists still fit the pages.
        server.runCommand("leftbehind journal all");
        server.runCommand("execute as @p run steve journal");
        context.waitTicks(20);
        context.runOnClient(c -> ((dev.leftbehind.client.screen.JournalScreen) c.gui.screen())
                .showChapter(dev.leftbehind.story.Journal.Section.MEMORY.ordinal()));
        context.waitTicks(5);
        context.takeScreenshot("123_journal_everything");
        context.runOnClient(c -> c.gui.setScreen(null));
        hud(context, true);
        log("journal test done");
    }

    /** The newest line of the story log, without the day. */
    private static String lastBeat(TestServerContext server) {
        return server.computeOnServer(s -> {
            var log = dev.leftbehind.memory.SteveMemory.get(s).storyLog;
            return log.isEmpty() ? "" : log.getLast().substring(log.getLast().indexOf('|') + 1);
        });
    }

    private static float noticed(TestServerContext server) {
        return server.computeOnServer(s -> dev.leftbehind.story.Notice.get(me(s)));
    }

    /**
     * Events with a reason, a warning and an answer (LB_QUICK=events): a night alone draws his attention and a night
     * with Steve doesn't, the world goes quiet before anything happens, each thing can be answered and is written down
     * with what you did, and when the meter is full he comes himself: a warning in Act II, a hunt in Act III.
     */
    private static void eventsRun(ClientGameTestContext context, TestServerContext server) {
        server.runCommand("gamemode creative @a");
        server.runCommand("leftbehind act 2");
        server.runCommand("leftbehind summon");
        server.runCommand("leftbehind trust @p 60");
        server.runCommand("gamerule spawn_mobs false");
        server.runCommand("gamerule advance_time false");
        server.runCommand("time set 64000"); // the third night, before the hour he sleepwalks
        server.runCommand("kill @e[type=!player,type=!leftbehind:original_steve]");
        context.waitTicks(220); // the act card
        server.runOnServer(s -> steve(s).stayAt(steve(s).blockPosition(), 20 * 60 * 20));
        BlockPos start = server.computeOnServer(s -> me(s).blockPosition());

        // Alone in the dark, the meter climbs, and says why. Next to Steve in the light, it falls.
        server.runCommand("execute as @p at @s run tp @s ~70 ~ ~ -90 5");
        server.runCommand("leftbehind notice @p 30");
        context.waitTicks(20 * 15);
        float alone = noticed(server);
        String why = server.computeOnServer(s -> dev.leftbehind.story.Notice.describe(me(s)));
        server.runCommand("tp @p " + (start.getX() + 2) + " " + start.getY() + " " + start.getZ());
        server.runCommand("execute at @p run setblock ~1 ~ ~ torch");
        server.runCommand("leftbehind notice @p 50");
        context.waitTicks(20 * 12);
        float together = noticed(server);
        log("meter: alone 30 -> {} ({}), with Steve and a light 50 -> {}", alone, why, together);
        if (alone < 31 || !why.contains("ALONE") || together > 49.8f) throw new AssertionError("The meter is wrong: " + alone + " " + why + " " + together);

        // The next thing comes: first the quiet, then the thing.
        server.runCommand("tp @p " + (start.getX() + 90) + " " + start.getY() + " " + start.getZ() + " -90 5");
        server.runCommand("leftbehind notice @p 55");
        server.runCommand("execute at @p run summon cow ~6 ~ ~3");
        server.runCommand("execute at @p run summon cow ~7 ~ ~-3");
        server.runCommand("execute at @p run summon cow ~4 ~ ~5");
        server.runCommand("execute at @p run summon sheep ~5 ~ ~-5");
        context.waitTicks(30);
        server.runOnServer(s -> dev.leftbehind.story.Haunt.soon(me(s)));
        float quiet = 1f;
        for (int i = 0; i < 12 && quiet > 0.2f; i++) {
            context.waitTicks(10);
            quiet = context.computeOnClient(c -> dev.leftbehind.client.fx.Quiet.gain());
        }
        context.waitTicks(400);
        float back = context.computeOnClient(c -> dev.leftbehind.client.fx.Quiet.gain());
        log("the quiet: down to {}, back to {}", quiet, back);
        if (quiet > 0.5f || back < 1f) throw new AssertionError("It didn't go quiet first: " + quiet + " " + back);
        waitFor(context, server, 700, s -> dev.leftbehind.story.StoryDirector.activeHerobrine() == null);
        context.waitTicks(200);

        // Footsteps: walk, hear them, turn round. They stop.
        server.runCommand("leftbehind notice @p 55");
        server.runCommand("execute as @p at @s run tp @s ~ ~ ~ -90 5");
        haunt(server, "footsteps");
        walk(context, server, 12, 1);
        server.runCommand("execute as @p at @s run tp @s ~ ~ ~ 90 5");
        context.waitTicks(8);
        context.takeScreenshot("150_you_turned_round");
        context.waitTicks(20);
        String steps = lastBeat(server);
        float after = noticed(server);
        log("footsteps: {}, notice 55 -> {}", steps, after);
        if (!steps.startsWith("footsteps+") || after > 46) throw new AssertionError("Turning round did nothing: " + steps + " " + after);

        // The animals: look where they look.
        // (Fresh ones: the others may have wandered off by now, or Steve was hungry.)
        for (String at : new String[] {"~6 ~ ~3", "~7 ~ ~-3", "~4 ~ ~5"}) server.runCommand("execute at @p run summon cow " + at);
        context.waitTicks(5);
        if (!haunt(server, "animals")) throw new AssertionError("The animals didn't stare");
        var spot = server.computeOnServer(s -> dev.leftbehind.story.Haunt.stareSpot());
        context.waitTicks(40);
        server.runCommand("execute as @p at @s run tp @s ~ ~ ~ facing " + spot.x + " " + spot.y + " " + spot.z);
        context.waitTicks(20);
        context.takeScreenshot("151_what_they_see");
        context.waitTicks(60);
        String animals = lastBeat(server);
        log("animals: {}", animals);
        if (!animals.startsWith("animals+")) throw new AssertionError("Looking did nothing: " + animals);

        // The voice: walk to it, and it isn't Steve.
        server.runOnServer(s -> dev.leftbehind.story.Haunt.steveSaid("Hey. Over here.", "test"));
        server.runCommand("execute as @p at @s run tp @s ~ ~ ~ 90 5"); // the voice is behind you, so at +x
        if (!haunt(server, "echo")) throw new AssertionError("No voice");
        context.waitTicks(20);
        server.runCommand("execute as @p at @s run tp @s ~ ~ ~ -90 5");
        walk(context, server, 18, 1);
        context.takeScreenshot("152_not_steve");
        String echo = lastBeat(server);
        log("echo: {}, notice {}", echo, noticed(server));
        if (!echo.startsWith("echo-")) throw new AssertionError("Following the voice did nothing: " + echo);

        // Your words on a sign: break it.
        server.runOnServer(s -> dev.leftbehind.story.Haunt.said(me(s), "i think we are alone here"));
        context.waitTicks(20);
        if (!haunt(server, "sign_words")) throw new AssertionError("No sign");
        server.runOnServer(s -> me(s).gameMode.destroyBlock(dev.leftbehind.story.Haunt.signOf(me(s))));
        context.waitTicks(5);
        String sign = lastBeat(server);
        log("sign: {}", sign);
        if (!sign.startsWith("sign_words+")) throw new AssertionError("Breaking the sign did nothing: " + sign);

        // The flicker: put something down.
        server.runCommand("execute at @p run fill ~-5 ~ ~4 ~5 ~2 ~4 minecraft:oak_planks");
        context.waitTicks(5);
        if (!haunt(server, "reset")) throw new AssertionError("No flicker");
        context.waitTicks(70);
        server.runOnServer(s -> dev.leftbehind.story.Haunt.placed(me(s), me(s).blockPosition().offset(3, 0, 0)));
        context.waitTicks(10);
        String reset = lastBeat(server);
        log("flicker: {}", reset);
        if (!reset.startsWith("reset+")) throw new AssertionError("Putting a block down did nothing: " + reset);

        // The door: shut it yourself.
        server.runCommand("execute as @p at @s run tp @s ~ ~ ~ 0 5");
        server.runCommand("execute at @p run setblock ~ ~ ~-8 minecraft:oak_door[half=lower,facing=south]");
        server.runCommand("execute at @p run setblock ~ ~1 ~-8 minecraft:oak_door[half=upper,facing=south]");
        context.waitTicks(5);
        if (!haunt(server, "door")) throw new AssertionError("No door");
        context.waitTicks(20);
        server.runCommand("execute at @p run setblock ~ ~ ~-8 minecraft:oak_door[half=lower,facing=south,open=false]");
        context.waitTicks(10);
        String door = lastBeat(server);
        log("door: {}", door);
        if (!door.startsWith("door+")) throw new AssertionError("Shutting the door did nothing: " + door);

        // Full, in Act II: quiet, and then he is there, and then he isn't.
        server.runCommand("leftbehind notice @p 100");
        boolean there = waitFor(context, server, 300, s -> dev.leftbehind.story.StoryDirector.activeHerobrine() != null);
        context.waitTicks(30);
        context.takeScreenshot("153_the_warning");
        boolean gone = waitFor(context, server, 300, s -> dev.leftbehind.story.StoryDirector.activeHerobrine() == null);
        log("full in act 2: there {}, gone {}, {} notice {}", there, gone, lastBeat(server), noticed(server));
        if (!there || !gone || !lastBeat(server).startsWith("warned") || noticed(server) > 45) throw new AssertionError("The warning went wrong");

        // The journal says all of it.
        hud(context, false);
        server.runCommand("leftbehind notice @p 62");
        for (int[] ch : new int[][]{{-5, 154}, {-4, 155}, {-3, 156}, {-2, 157}, {-1, 158}}) {
            server.runCommand("execute as @p run steve journal");
            context.waitTicks(15);
            context.runOnClient(c -> ((dev.leftbehind.client.screen.JournalScreen) c.gui.screen()).showChapter(ch[0]));
            context.waitTicks(5);
            context.takeScreenshot(ch[1] + "_journal");
            context.runOnClient(c -> c.gui.setScreen(null));
            context.waitTicks(3);
        }
        hud(context, true);

        // Full, in Act III: he hunts you, and getting away takes him down to a third.
        server.runCommand("leftbehind act 3");
        server.runCommand("leftbehind settings hunt true");
        context.waitTicks(220);
        server.runCommand("leftbehind notice @p 100");
        boolean hunts = waitFor(context, server, 300, s -> dev.leftbehind.story.StoryDirector.isHunted(me(s)));
        log("full in act 3: hunted {} ({})", hunts, lastBeat(server));
        if (!hunts) throw new AssertionError("Full, and he didn't come");
        server.runOnServer(s -> dev.leftbehind.story.StoryDirector.activeHerobrine().discard());
        log("events test done");
    }

    /**
     * 1.0, LB_QUICK=fight: the last fight. You stand with Steve; he has his commands and hunts you while you reach the
     * four pieces; Steve takes the commands away; Herobrine fights like a player and is beaten; and the ending comes.
     */
    private static void fightRun(ClientGameTestContext context, TestServerContext server) {
        server.runCommand("gamemode creative @a");
        server.runCommand("leftbehind settings hunt false");
        server.runCommand("leftbehind act 4");
        server.runCommand("leftbehind summon");
        server.runCommand("leftbehind trust @p 90");
        server.runCommand("leftbehind sanity 90");
        server.runCommand("time set noon");
        context.waitTicks(20);
        server.runCommand("leftbehind chapter set last");
        toTheMiddle(context, server, "the fight");
        server.runCommand("gamemode survival @a");
        // He comes with nothing: Steve has to write him a sword.
        server.runCommand("clear @a");
        server.runCommand("leftbehind finale choose stand");
        boolean begun = waitFor(context, server, 20 * 90, s -> dev.leftbehind.dream.LastFight.active());
        log("fight begun {} ({})", begun, dev.leftbehind.dream.Finale.status());
        if (!begun) throw new AssertionError("Standing with him didn't lead to the fight: " + dev.leftbehind.dream.Finale.status());
        context.waitTicks(40);
        context.takeScreenshot("80_the_fight_begins");
        boolean hunted = waitFor(context, server, 20 * 35, s -> hunting(s) != null);
        context.waitTicks(30);
        context.takeScreenshot("81_he_has_his_commands");
        log("hunted {} ({})", hunted, dev.leftbehind.dream.Finale.status());
        if (!hunted) throw new AssertionError("He never came: " + dev.leftbehind.dream.Finale.status());

        // Let him get close once: Steve throws him off. (If he's too quick for that, you go down and get up again.)
        boolean close = waitFor(context, server, 20 * 40, s -> !dev.leftbehind.dream.LastFight.status().endsWith("falls []") || dev.leftbehind.dream.LastFight.shoves() > 0);
        log("steve got in the way {} times, {}", dev.leftbehind.dream.LastFight.shoves(), dev.leftbehind.dream.LastFight.status());
        if (!close) throw new AssertionError("He never got to you, and Steve never threw him off");
        context.waitTicks(10);
        context.takeScreenshot("82_steve_throws_him_off");
        for (dev.leftbehind.dream.LastFight.Piece piece : dev.leftbehind.dream.LastFight.Piece.values()) {
            for (int tries = 0; tries < 12; tries++) {
                server.runOnServer(s -> {
                    var p = me(s);
                    var at = piece.at();
                    if (!dev.leftbehind.dream.LastFight.down(p)) p.teleportTo(at.x, p.level().getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                            net.minecraft.util.Mth.floor(at.x), net.minecraft.util.Mth.floor(at.z)), at.z);
                });
                if (waitFor(context, server, 20 * 7, s -> dev.leftbehind.dream.LastFight.found(piece))) break;
            }
            if (piece == dev.leftbehind.dream.LastFight.Piece.HOUSE) context.takeScreenshot("83_a_piece");
            log("{}: {}", piece, dev.leftbehind.dream.LastFight.status());
            if (!server.computeOnServer(s -> dev.leftbehind.dream.LastFight.found(piece))) throw new AssertionError("Never got " + piece + ": " + dev.leftbehind.dream.LastFight.status());
        }
        // Going down costs a piece, and he's quick: whatever he took back in the meantime, you fetch again.
        for (int tries = 0; tries < 24; tries++) {
            var lost = server.computeOnServer(s -> java.util.Arrays.stream(dev.leftbehind.dream.LastFight.Piece.values()).filter(q -> !dev.leftbehind.dream.LastFight.found(q)).findFirst().orElse(null));
            if (lost == null) break;
            server.runOnServer(s -> {
                var p = me(s);
                if (!dev.leftbehind.dream.LastFight.down(p)) p.teleportTo(lost.at().x, p.level().getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                        net.minecraft.util.Mth.floor(lost.at().x), net.minecraft.util.Mth.floor(lost.at().z)), lost.at().z);
            });
            boolean again = waitFor(context, server, 20 * 7, s -> dev.leftbehind.dream.LastFight.found(lost));
            log("{} fetched again {}: {}", lost, again, dev.leftbehind.dream.LastFight.status());
        }
        // Steve writes one word, in the air, and the other one's command block breaks.
        boolean writes = waitFor(context, server, 20 * 60, s -> {
            var steve = dev.leftbehind.story.StoryDirector.findSteve(dev.leftbehind.dream.DreamWorld.level(s));
            return steve != null && dev.dread.api.Dread.casting(steve);
        });
        server.runOnServer(s -> {
            var steve = dev.leftbehind.story.StoryDirector.findSteve(dev.leftbehind.dream.DreamWorld.level(s));
            var p = me(s);
            if (steve == null) return;
            var look = steve.getViewVector(1f).multiply(1, 0, 1).normalize().scale(4.5);
            p.teleportTo(steve.getX() + look.x, steve.getY() + 0.5, steve.getZ() + look.z);
            p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, steve.position().add(0, 2.2, 0));
        });
        context.waitTicks(40);
        context.takeScreenshot("83b_one_word");
        log("writes {} ({})", writes, dev.leftbehind.dream.LastFight.status());
        if (!writes) throw new AssertionError("Steve never wrote it: " + dev.leftbehind.dream.LastFight.status());
        boolean duel = waitFor(context, server, 20 * 90, s -> dev.leftbehind.dream.LastFight.status().contains("fight DUEL"));
        boolean armed = server.computeOnServer(s -> me(s).getInventory().contains(st -> st.is(net.minecraft.world.item.Items.DIAMOND_SWORD)));
        log("duel {} armed {} ({})", duel, armed, dev.leftbehind.dream.LastFight.status());
        if (!duel || !armed) throw new AssertionError("Steve never took his commands away: " + dev.leftbehind.dream.LastFight.status());

        // The duel: the player fights back badly (turns to him, swings when ready) and wears something decent.
        server.runCommand("item replace entity @p armor.chest with minecraft:diamond_chestplate");
        server.runCommand("item replace entity @p armor.legs with minecraft:diamond_leggings");
        server.runCommand("item replace entity @p armor.head with minecraft:diamond_helmet");
        server.runCommand("item replace entity @p armor.feet with minecraft:diamond_boots");
        var seen = new java.util.TreeMap<String, Integer>();
        float lowest = 1f;
        int shots = 0;
        for (int t = 0; t < 20 * 100; t += 5) {
            String now = server.computeOnServer(s -> {
                var p = me(s);
                var him = dev.leftbehind.story.StoryDirector.activeHerobrine();
                if (him == null || him.duel() == null) return "gone 0";
                if (!dev.leftbehind.dream.LastFight.down(p)) {
                    p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, him.getEyePosition());
                    if (p.distanceTo(him) < 3 && p.getAttackStrengthScale(0f) > 0.95f && p.hasLineOfSight(him)) p.attack(him);
                }
                return him.duel().doing() + " " + Math.round(him.duel().left() * 100) + " " + String.format(java.util.Locale.ROOT, "%.1f %.1f", p.distanceTo(him), p.getHealth());
            });
            String[] w = now.split(" (?=\\d)", 2);
            boolean fresh = !seen.containsKey(w[0]);
            seen.merge(w[0], 1, Integer::sum);
            if (fresh && shots < 8) {
                context.waitTicks(3);
                context.takeScreenshot("84_duel_" + w[0].replace(' ', '_'));
                shots++;
            }
            if (t % 100 == 0) log("duel {}: {} ({})", t / 20, now, dev.leftbehind.dream.LastFight.status());
            lowest = Math.min(lowest, Integer.parseInt(w[1].split(" ")[0]) / 100f);
            if (now.startsWith("beaten")) break;
            context.waitTicks(5);
        }
        log("he did {}, lowest {}", seen, lowest);
        if (seen.containsKey("gone")) throw new AssertionError("He left the duel");
        if (!seen.containsKey("fighting") || !seen.containsKey("blocking") && !seen.containsKey("backing off")) throw new AssertionError("He doesn't fight like a player: " + seen);
        if (lowest > 0.95f) throw new AssertionError("Nothing hurts him");
        server.runCommand("leftbehind finale fight win");
        context.waitTicks(30);
        server.runOnServer(s -> {
            var him = dev.leftbehind.story.StoryDirector.activeHerobrine();
            var p = me(s);
            if (him != null) {
                var look = him.getViewVector(1f).multiply(1, 0, 1).normalize().scale(3);
                p.teleportTo(him.getX() + look.x, him.getY(), him.getZ() + look.z);
                p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, him.position().add(0, 0.9, 0));
            }
        });
        context.waitTicks(10);
        context.takeScreenshot("85_beaten");
        boolean ending = waitFor(context, server, 20 * 40, s -> dev.leftbehind.dream.Finale.status().contains("step ENDING"));
        log("ending {} ({})", ending, dev.leftbehind.dream.Finale.status());
        if (!ending) throw new AssertionError("Beating him didn't lead to the ending: " + dev.leftbehind.dream.Finale.status());
        // He's beaten: water, a fall or a stray arrow can't take the ending away any more.
        server.runCommand("damage @p 100 minecraft:drown");
        context.waitTicks(5);
        if (!server.computeOnServer(s -> me(s).isAlive() && dev.leftbehind.dream.DreamWorld.is(me(s).level()))) throw new AssertionError("You can die while the ending plays");
        boolean woke = waitFor(context, server, 20 * 60 * 3, s -> endings(s).startsWith("ending 'tomorrow'") && me(s).level() == s.overworld());
        log("woke {} ({})", woke, server.computeOnServer(LeftBehindClientTest::endings));
        if (!woke) throw new AssertionError("Nobody woke up after the fight: " + server.computeOnServer(LeftBehindClientTest::endings));
    }

    /** The endings test isn't about the fight (LB_QUICK=fight is): straight to the end of it. */
    private static void throughTheFight(ClientGameTestContext context, TestServerContext server) {
        boolean begun = waitFor(context, server, 20 * 90, s -> dev.leftbehind.dream.LastFight.active());
        if (!begun) throw new AssertionError("Standing with him didn't lead to the fight: " + dev.leftbehind.dream.Finale.status());
        server.runCommand("leftbehind finale fight duel");
        context.waitTicks(40);
        server.runCommand("leftbehind finale fight win");
        log("through the fight ({})", dev.leftbehind.dream.Finale.status());
    }

    private static dev.leftbehind.entity.Herobrine hunting(net.minecraft.server.MinecraftServer s) {
        var him = dev.leftbehind.story.StoryDirector.activeHerobrine();
        return him != null && him.mode() == dev.leftbehind.entity.Herobrine.Mode.HUNT ? him : null;
    }

    private static void finaleRun(ClientGameTestContext context, TestServerContext server) {
        server.runCommand("gamemode creative @a");
        server.runCommand("leftbehind settings hunt false");
        server.runCommand("leftbehind act 4");
        server.runCommand("leftbehind summon");
        server.runCommand("leftbehind trust @p 85");
        server.runCommand("leftbehind sanity 90");
        server.runCommand("time set noon");
        context.waitTicks(20);
        // The player's house: a room with a bed and a door.
        BlockPos origin = server.computeOnServer(s -> me(s).blockPosition());
        server.runCommand("execute at @p run fill ~-4 ~-1 ~-4 ~4 ~4 ~4 minecraft:spruce_planks hollow");
        server.runCommand("execute at @p run setblock ~-2 ~ ~2 minecraft:red_bed[facing=south,part=foot]");
        server.runCommand("execute at @p run setblock ~-2 ~ ~3 minecraft:red_bed[facing=south,part=head]");
        server.runCommand("execute at @p run setblock ~ ~ ~-4 minecraft:oak_door[facing=north,half=lower]");
        server.runCommand("execute at @p run setblock ~ ~1 ~-4 minecraft:oak_door[facing=north,half=upper]");
        server.runCommand("execute at @p run setblock ~2 ~2 ~-3 minecraft:wall_torch[facing=south]");
        server.runCommand("execute at @p run setblock ~3 ~ ~3 minecraft:crafting_table");
        context.waitTicks(10);
        server.runCommand("leftbehind lasthouse snapshot");
        boolean taken = server.computeOnServer(s -> dev.leftbehind.dream.LastHouse.get(s).taken());
        log("house copied: {}", taken);
        if (!taken) throw new AssertionError("The player's house wasn't copied");

        // Crossing VI: No Morning. The Last House stands in Hell.
        server.runCommand("leftbehind chapter set no_morning");
        crossAgain(context, server, "no morning");
        BlockPos hell = server.computeOnServer(dev.leftbehind.dream.LastHouse::hellCenter);
        if (hell == null) throw new AssertionError("The Last House wasn't built in Hell");
        server.runOnServer(s -> {
            var p = me(s);
            p.teleportTo(hell.getX() + 0.5, hell.getY() + 1, hell.getZ() + 6.5);
            p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, net.minecraft.world.phys.Vec3.atCenterOf(hell));
            var steve = dev.leftbehind.story.StoryDirector.findSteve(dev.leftbehind.dream.DreamWorld.level(s));
            if (steve != null) steve.teleportTo(hell.getX() + 2.5, hell.getY() + 1, hell.getZ() + 7.5);
        });
        boolean found = waitFor(context, server, 200, s -> flag(s, "last_house_found"));
        context.waitTicks(40);
        context.takeScreenshot("70_last_house");
        log("last house found {} at {}", found, hell);
        if (!found) throw new AssertionError("Finding the Last House didn't count");
        server.runCommand("leftbehind crossing end");
        context.waitTicks(60);

        // Crossing VII: you wake up at home. You don't.
        String chapter = server.computeOnServer(s -> dev.leftbehind.dream.Chapters.current(s).name());
        if (!chapter.equals("FALSE_HOME")) throw new AssertionError("The next crossing should be the false home, not " + chapter);
        crossAgain(context, server, "false home");
        server.runCommand("leftbehind crossing back");
        boolean fake = waitFor(context, server, 200, s -> dev.leftbehind.dream.FalseHome.is(me(s).level()));
        context.waitTicks(100);
        context.takeScreenshot("71_false_home_wake");
        log("false home {} ({}; {})", fake, dev.leftbehind.dream.FalseHome.status(), server.computeOnServer(LeftBehindClientTest::crossing));
        if (!fake) throw new AssertionError("Nobody woke up in the false home");
        if (!dev.leftbehind.dream.FalseHome.steveSitting()) throw new AssertionError("Steve isn't sitting outside in the false home");
        // Out past the hill, and into the hallway that shouldn't be there: two clues, and he sees it.
        server.runOnServer(s -> {
            var p = me(s);
            var steve = dev.leftbehind.story.StoryDirector.findSteve(p.level());
            int tx = (int) Math.floor(p.getX()) + 22, tz = (int) Math.floor(p.getZ()) + 22;
            int ty = p.level().getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, tx, tz);
            p.teleportTo(tx + 0.5, ty + 0.1, tz + 0.5);
            if (steve != null) p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, steve.getEyePosition());
        });
        context.waitTicks(80);
        BlockPos hallStart = dev.leftbehind.dream.FalseHome.hallStart();
        BlockPos exit = dev.leftbehind.dream.FalseHome.exit();
        if (hallStart == null || exit == null) throw new AssertionError("The false home has no hallway: " + dev.leftbehind.dream.FalseHome.status());
        server.runOnServer(s -> {
            var p = me(s);
            p.teleportTo(hallStart.getX() + 0.5, hallStart.getY(), hallStart.getZ() + 0.5);
            p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, net.minecraft.world.phys.Vec3.atCenterOf(exit));
        });
        boolean realised = waitFor(context, server, 400, s -> dev.leftbehind.dream.FalseHome.status().contains("realised true"));
        context.waitTicks(40);
        context.takeScreenshot("72_the_hallway");
        log("realised {} ({})", realised, dev.leftbehind.dream.FalseHome.status());
        if (!realised) throw new AssertionError("Steve didn't see through the false home: " + dev.leftbehind.dream.FalseHome.status());
        server.runOnServer(s -> {
            var p = me(s);
            var steve = dev.leftbehind.story.StoryDirector.findSteve(p.level());
            p.teleportTo(exit.getX() + 0.5, exit.getY(), exit.getZ() + 0.5);
            if (steve != null) steve.teleportTo(exit.getX() + 0.5, exit.getY(), exit.getZ() + 0.5);
        });
        boolean out = waitFor(context, server, 200, s -> flag(s, "false_home_done") && me(s).level() == s.overworld());
        context.waitTicks(80);
        context.takeScreenshot("73_really_home");
        log("out of the false home {} ({})", out, server.computeOnServer(LeftBehindClientTest::crossing));
        if (!out) throw new AssertionError("Didn't get out of the false home");
        if (!server.computeOnServer(s -> flag(s, "false_home_escaped"))) throw new AssertionError("The escape didn't count as an escape");

        // Crossing VIII: the middle. The whole scene this time, and the secret: every page, and the word taught to him.
        server.runCommand("leftbehind journal all");
        boolean steveBack = waitFor(context, server, 900, s -> dev.leftbehind.story.StoryDirector.findSteve(s.overworld()) != null);
        if (!steveBack) throw new AssertionError("Steve isn't back from the false home");
        lookAtSteve(context, server, 3, 0);
        say(context, "steve, ask what was here before the seed");
        boolean word = waitFor(context, server, 200, s -> flag(s, "word_seed"));
        log("taught the word {}, secret {}", word, server.computeOnServer(dev.leftbehind.dream.Finale::secret));
        if (!word) throw new AssertionError("Steve didn't keep the word");
        toTheMiddle(context, server, "the middle");
        context.waitTicks(200);
        context.takeScreenshot("74_the_middle");
        boolean asked = waitFor(context, server, 20 * 60 * 4, s -> dev.leftbehind.dream.Finale.status().contains("step CHOICE"));
        context.waitTicks(20);
        context.takeScreenshot("75_the_choice");
        boolean locked = context.computeOnClient(client -> client.gui.screen() instanceof net.minecraft.client.gui.screens.dialog.DialogScreen<?>);
        log("asked {} window {} ({})", asked, locked, dev.leftbehind.dream.Finale.status());
        if (!asked) throw new AssertionError("The middle never asked: " + dev.leftbehind.dream.Finale.status());
        // Escape doesn't close it.
        boolean escapes = context.computeOnClient(client -> client.gui.screen() != null && client.gui.screen().shouldCloseOnEsc());
        if (!locked || escapes) throw new AssertionError("The choice window is missing or Escape would close it");
        say(context, "I'm staying with you, Steve");
        throughTheFight(context, server);
        boolean ending = waitFor(context, server, 900, s -> dev.leftbehind.dream.Finale.status().contains("ending SECRET") && dev.leftbehind.dream.Finale.status().contains("step ENDING"));
        log("ending {} ({})", ending, dev.leftbehind.dream.Finale.status());
        if (!ending) throw new AssertionError("Standing with him didn't lead to Before the Seed: " + dev.leftbehind.dream.Finale.status());
        context.waitTicks(400);
        context.takeScreenshot("76_before_the_seed");
        boolean woke = waitFor(context, server, 20 * 60 * 3, s -> endings(s).startsWith("ending 'before_the_seed'") && me(s).level() == s.overworld());
        log("woke {} ({})", woke, server.computeOnServer(LeftBehindClientTest::endings));
        if (!woke) throw new AssertionError("Nobody woke up after Before the Seed: " + server.computeOnServer(LeftBehindClientTest::endings));
        boolean alex = waitFor(context, server, 20 * 60 * 2, s -> endings(s).contains("alex true"));
        context.waitTicks(200);
        server.runOnServer(s -> {
            var a = s.overworld().getEntitiesOfClass(dev.leftbehind.entity.Alex.class, me(s).getBoundingBox().inflate(80));
            if (!a.isEmpty()) {
                var p = me(s);
                p.teleportTo(a.getFirst().getX() - 4, a.getFirst().getY(), a.getFirst().getZ() - 3);
                p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, a.getFirst().getEyePosition());
            }
        });
        context.waitTicks(30);
        context.takeScreenshot("77_alex");
        log("alex {} ({})", alex, server.computeOnServer(LeftBehindClientTest::endings));
        if (!alex) throw new AssertionError("Alex never came: " + server.computeOnServer(LeftBehindClientTest::endings));
        boolean credits = waitFor(context, server, 20 * 60 * 3, s -> endings(s).contains("stage 4"));
        context.waitTicks(20 * 14);
        context.takeScreenshot("78_credits");
        log("credits {} ({})", credits, server.computeOnServer(LeftBehindClientTest::endings));
        if (!credits) throw new AssertionError("The morning never ended: " + server.computeOnServer(LeftBehindClientTest::endings));
        boolean quiet = server.computeOnServer(s -> flag(s, "herobrine_gone"));
        if (!quiet) throw new AssertionError("He isn't gone after Before the Seed");
        undo(context, server);
        boolean noAlex = server.computeOnServer(s -> endings(s).contains("alex false") && endings(s).contains("carriers 0"));
        if (!noAlex) throw new AssertionError("Undo left the ending behind: " + server.computeOnServer(LeftBehindClientTest::endings));

        // Tomorrow, the true ending: stand with him, without the word.
        server.runOnServer(s -> dev.leftbehind.memory.SteveMemory.get(s).clearFlag("word_seed"));
        server.runCommand("leftbehind trust @p 90");
        toTheMiddle(context, server, "tomorrow");
        server.runCommand("leftbehind finale choose stand");
        throughTheFight(context, server);
        boolean tomorrow = waitFor(context, server, 20 * 60 * 3, s -> endings(s).startsWith("ending 'tomorrow'") && me(s).level() == s.overworld());
        boolean tomorrowAlex = waitFor(context, server, 20 * 60 * 2, s -> endings(s).contains("alex true"));
        context.waitTicks(60);
        context.takeScreenshot("78b_tomorrow");
        log("tomorrow {} alex {} ({})", tomorrow, tomorrowAlex, server.computeOnServer(LeftBehindClientTest::endings));
        if (!tomorrow || !tomorrowAlex) throw new AssertionError("Tomorrow didn't play: " + server.computeOnServer(LeftBehindClientTest::endings));
        undo(context, server);

        // Left Behind: walk away.
        toTheMiddle(context, server, "left behind");
        server.runCommand("leftbehind finale choose leave");
        boolean left = waitFor(context, server, 20 * 60 * 2, s -> endings(s).startsWith("ending 'left_behind'"));
        boolean camera = waitFor(context, server, 20 * 30, s -> me(s).isSpectator());
        context.waitTicks(60);
        context.takeScreenshot("79_left_behind");
        log("left behind {} camera {} ({})", left, camera, server.computeOnServer(LeftBehindClientTest::endings));
        if (!left || !camera) throw new AssertionError("Left Behind didn't play: " + server.computeOnServer(LeftBehindClientTest::endings));
        boolean given = waitFor(context, server, 20 * 40, s -> !me(s).isSpectator() && me(s).level() == s.overworld());
        if (!given) throw new AssertionError("The last look at him never let go");
        undo(context, server);

        // One With Him: take some of it.
        toTheMiddle(context, server, "one with him");
        server.runCommand("leftbehind finale choose share");
        context.waitTicks(20 * 12);
        context.takeScreenshot("80_one_with_him_memories");
        boolean one = waitFor(context, server, 20 * 60 * 2, s -> endings(s).startsWith("ending 'one_with_him'") && endings(s).contains("carriers 1"));
        log("one with him {} ({})", one, server.computeOnServer(LeftBehindClientTest::endings));
        if (!one) throw new AssertionError("One With Him didn't play: " + server.computeOnServer(LeftBehindClientTest::endings));
        undo(context, server);

        // Nothing Left: help him. The world comes apart on the screen, and comes back with /steve restore.
        toTheMiddle(context, server, "nothing left");
        server.runCommand("leftbehind finale choose end");
        context.waitTicks(10);
        context.takeScreenshot("81_are_you_sure");
        server.runCommand("leftbehind finale choose end_yes");
        boolean apart = waitFor(context, server, 20 * 60 * 2, s -> endings(s).startsWith("ending 'nothing_left', stage 2"));
        int blocksBefore = context.computeOnClient(client -> countBlocks(client));
        context.waitTicks(20 * 22);
        context.takeScreenshot("82_coming_apart");
        boolean nothing = waitFor(context, server, 20 * 40, s -> endings(s).contains("stage 3"));
        context.waitTicks(40);
        int blocksDuring = context.computeOnClient(client -> countBlocks(client));
        context.takeScreenshot("83_nothing_left");
        log("nothing left: apart {} void {} blocks {} -> {} ({})", apart, nothing, blocksBefore, blocksDuring, server.computeOnServer(LeftBehindClientTest::endings));
        if (!apart || !nothing) throw new AssertionError("Nothing Left didn't play: " + server.computeOnServer(LeftBehindClientTest::endings));
        if (blocksDuring > blocksBefore / 4) throw new AssertionError("The world didn't come apart on the screen: " + blocksBefore + " -> " + blocksDuring);
        boolean serverWhole = server.computeOnServer(s -> !s.overworld().getBlockState(origin.below()).isAir());
        if (!serverWhole) throw new AssertionError("Nothing Left changed the world on the server");
        server.runCommand("steve restore");
        context.waitTicks(100);
        int blocksAfter = context.computeOnClient(client -> countBlocks(client));
        boolean voidGone = context.computeOnClient(client -> !dev.leftbehind.client.fx.EndScreens.voidOn());
        context.takeScreenshot("84_restored");
        log("restored: void gone {}, blocks {} ({})", voidGone, blocksAfter, server.computeOnServer(LeftBehindClientTest::endings));
        if (!voidGone || blocksAfter < blocksBefore / 2) throw new AssertionError("The world didn't come back: " + blocksAfter + " of " + blocksBefore);
        server.runCommand("gamemode creative @a");

        // It's All a Dream: he can't get there. Not this time.
        server.runCommand("leftbehind trust @p 20");
        toTheMiddle(context, server, "dream");
        server.runCommand("leftbehind finale choose stand");
        boolean again = waitFor(context, server, 20 * 60 * 2, s -> endings(s).contains("cycle 1"));
        context.waitTicks(40);
        context.takeScreenshot("85_its_all_a_dream");
        log("a new cycle {} ({})", again, server.computeOnServer(LeftBehindClientTest::endings));
        if (!again) throw new AssertionError("It's All a Dream didn't begin again: " + server.computeOnServer(LeftBehindClientTest::endings));
        log("finale test done");
    }

    /** Solid blocks the client can see around the player, roughly. */
    private static int countBlocks(net.minecraft.client.Minecraft client) {
        if (client.level == null || client.player == null) return 0;
        int n = 0;
        BlockPos at = client.player.blockPosition();
        for (int x = -24; x <= 24; x += 2) for (int z = -24; z <= 24; z += 2) for (int y = -12; y <= 4; y++) {
            if (!client.level.getBlockState(at.offset(x, y, z)).isAir()) n++;
        }
        return n;
    }

    @Override
    public void runTest(ClientGameTestContext context) {
        // How often he talks is what "company" looks at. The others look at what he says.
        if (!"company".equals(System.getenv("LB_QUICK")) && !"film".equals(System.getenv("LB_FACE")) && !"film".equals(System.getenv("LB_REACH")) && !"film".equals(System.getenv("LB_ORDER"))) {
            net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.END_SERVER_TICK.register(s -> {
                if (s.getTickCount() % 20 == 0) dev.leftbehind.story.Manners.eager(dev.leftbehind.memory.SteveMemory.get(s));
            });
        }
        HonestHands.watch();
        // Nobody touches the keyboard here, and after ten minutes of that the game drops to 10 frames a second: a long
        // test then waits on frames and takes twice as long.
        context.runOnClient(c -> c.options.inactivityFpsLimit().set(net.minecraft.client.InactivityFpsLimit.MINIMIZED));
        boolean film = "today".equals(System.getenv("LB_QUICK")) && "film".equals(System.getenv("LB_TODAY"));
        if (film || java.util.Set.of("survival", "night", "stuck", "company", "order").contains(String.valueOf(System.getenv("LB_QUICK")))) {
            // A real world this time (the usual test world is flat, with no trees, stone or ore).
            try (TestSingleplayerContext world = context.worldBuilder().setUseConsistentSettings(false)
                    .adjustSettings(s -> s.setSeed(System.getenv().getOrDefault("LB_SEED", "left behind"))).create()) {
                context.waitTicks(40);
                if (film) TodayScenes.film(context, world.getServer());
                else if ("company".equals(System.getenv("LB_QUICK"))) CompanyScenes.run(context, world.getServer());
                else if ("order".equals(System.getenv("LB_QUICK")) && "film".equals(System.getenv("LB_ORDER"))) OrderFilm.run(context, world.getServer());
                else if ("order".equals(System.getenv("LB_QUICK"))) OrderScenes.line(context, world.getServer());
                else if ("stuck".equals(System.getenv("LB_QUICK"))) stuckRun(context, world.getServer());
                else if ("night".equals(System.getenv("LB_QUICK"))) nightRun(context, world.getServer());
                else survivalRun(context, world.getServer());
            }
            return;
        }
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            TestServerContext server = world.getServer();
            context.waitTicks(40);
            if ("ladder".equals(System.getenv("LB_QUICK"))) {
                ladderDebug(context, server);
                return;
            }
            if ("crossing".equals(System.getenv("LB_QUICK"))) {
                crossingRun(context, server);
                return;
            }
            if ("world".equals(System.getenv("LB_QUICK"))) {
                worldRun(context, server);
                return;
            }
            if ("witness".equals(System.getenv("LB_QUICK"))) {
                witnessRun(context, server);
                return;
            }
            if ("aftermath".equals(System.getenv("LB_QUICK"))) {
                aftermathRun(context, server);
                return;
            }
            if ("finale".equals(System.getenv("LB_QUICK"))) {
                finaleRun(context, server);
                return;
            }
            if ("fight".equals(System.getenv("LB_QUICK"))) {
                fightRun(context, server);
                return;
            }
            if ("far".equals(System.getenv("LB_QUICK"))) {
                farRun(context, server);
                return;
            }
            if ("home".equals(System.getenv("LB_QUICK"))) {
                homeRun(context, server);
                return;
            }
            if ("together".equals(System.getenv("LB_QUICK"))) {
                togetherRun(context, server);
                return;
            }
            if ("reach".equals(System.getenv("LB_QUICK"))) {
                ReachScenes.run(context, server);
                return;
            }
            if ("puzzle".equals(System.getenv("LB_QUICK"))) {
                OrderScenes.puzzles(context, server);
                return;
            }
            if ("fair".equals(System.getenv("LB_QUICK"))) {
                FairScenes.run(context, server);
                return;
            }
            if ("boat".equals(System.getenv("LB_QUICK"))) {
                BoatScenes.run(context, server);
                return;
            }
            if ("glances".equals(System.getenv("LB_QUICK"))) {
                GlanceScenes.run(context, server);
                return;
            }
            if ("today".equals(System.getenv("LB_QUICK"))) {
                TodayScenes.run(context, server);
                return;
            }
            if ("face".equals(System.getenv("LB_QUICK"))) {
                FaceScenes.run(context, server);
                return;
            }
            if ("dread".equals(System.getenv("LB_QUICK"))) {
                DreadScenes.run(context, server);
                return;
            }
            if ("show".equals(System.getenv("LB_QUICK"))) {
                ShowScenes.run(context, server);
                return;
            }
            if ("film".equals(System.getenv("LB_QUICK"))) {
                DreadFilm.run(context, server);
                return;
            }
            if ("presence".equals(System.getenv("LB_QUICK"))) {
                presenceRun(context, server);
                return;
            }
            if ("journal".equals(System.getenv("LB_QUICK"))) {
                journalRun(context, server);
                return;
            }
            if ("events".equals(System.getenv("LB_QUICK"))) {
                eventsRun(context, server);
                return;
            }
            if ("tunnel".equals(System.getenv("LB_QUICK"))) {
                tunnelRun(context, server);
                return;
            }
            if ("lost".equals(System.getenv("LB_QUICK"))) {
                lostRun(context, server);
                return;
            }
            if ("audit".equals(System.getenv("LB_QUICK"))) {
                auditRun(context, server);
                return;
            }
            if ("ai".equals(System.getenv("LB_QUICK"))) {
                server.runCommand("time set noon");
                server.runCommand("leftbehind settings hunt false");
                server.runCommand("leftbehind summon");
                context.waitTicks(40);
                aiCheck(context, server);
                return;
            }

            // The basics still work with the mod installed: placing a block in survival.
            server.runCommand("gamemode survival @a");
            server.runCommand("item replace entity @a weapon.mainhand with minecraft:stone 16");
            BlockPos feet = server.computeOnServer(s -> s.getPlayerList().getPlayers().getFirst().blockPosition());
            context.getInput().lookAt(feet.offset(3, -1, 0));
            context.waitTicks(5);
            context.getInput().pressKey(options -> options.keyUse);
            context.waitTicks(10);
            int placed = server.computeOnServer(s -> {
                int count = 0;
                for (BlockPos pos : BlockPos.betweenClosed(feet.offset(-5, 0, -5), feet.offset(5, 1, 5))) {
                    if (s.overworld().getBlockState(pos).is(Blocks.STONE)) count++;
                }
                return count;
            });
            context.takeScreenshot("00_place_block");
            if (placed == 0) throw new AssertionError("Could not place a block with Left Behind installed");
            server.runCommand("gamemode creative @a");
            server.runCommand("time set noon");
            server.runCommand("leftbehind settings hunt false");

            // Steve, and talking to him by typing in chat.
            server.runCommand("leftbehind summon");
            context.waitTicks(10);
            server.runCommand("execute at " + STEVE + " anchored eyes rotated ~ 0 run tp @a ^ ^ ^4 facing entity " + STEVE + " eyes");
            context.waitTicks(50);
            context.takeScreenshot("01_steve_greets");
            context.runOnClient(client -> {
                String voice = dev.leftbehind.talk.VoiceIndex.sound("steve", "Oh. Hello. You can see me? Most of them just walk through.");
                if (voice.isEmpty() || client.getSoundManager().getSoundEvent(net.minecraft.resources.Identifier.fromNamespaceAndPath("leftbehind_voice", voice)) == null) {
                    throw new AssertionError("Steve's greeting has no recorded voice");
                }
            });
            // He asks your name by himself a few seconds after meeting you.
            context.waitTicks(200);
            context.takeScreenshot("02_steve_asks");
            String[][] conversation = {
                    {"I'm Temur", "03_name"},
                    {"who are you?", "04_who"},
                    {"why?", "05_why"},
                    {"what is a blast furnace?", "06_new_word"},
                    {"a castle means a very big house", "07_learned"},
                    {"tell me a joke", "08_joke"},
                    {"what is a castle", "09_recall"},
                    {"u ok?", "10_okay"},
                    {"follow me", "11_follow"},
            };
            for (String[] line : conversation) {
                server.runCommand("execute at " + STEVE + " anchored eyes rotated ~ 0 run tp @a ^ ^ ^4 facing entity " + STEVE + " eyes");
                context.runOnClient(client -> client.player.connection.sendChat(line[0]));
                context.waitTicks(80);
                context.takeScreenshot(line[1]);
                context.waitTicks(Math.min(200, 90 + line[0].length() * 2));
            }
            context.runOnClient(client -> {
                if (dev.leftbehind.client.talk.SpeechClient.voicedLines() < 5) {
                    throw new AssertionError("Steve only spoke " + dev.leftbehind.client.talk.SpeechClient.voicedLines() + " lines out loud");
                }
            });
            // 0.6: Steve does his part. Ask him for wood, and he goes and chops a tree and brings you the logs.
            server.runCommand("clear @a");
            server.runCommand("execute at " + STEVE + " run fill ~5 ~ ~-1 ~5 ~5 ~-1 oak_log");
            server.runCommand("execute at " + STEVE + " run fill ~3 ~4 ~-3 ~7 ~6 ~1 oak_leaves[persistent=true] keep");
            server.runCommand("execute at " + STEVE + " anchored eyes rotated ~ 0 run tp @a ^ ^ ^4 facing entity " + STEVE + " eyes");
            context.waitTicks(10);
            context.runOnClient(client -> client.player.connection.sendChat("steve can you get me some wood"));
            context.waitTicks(60);
            context.takeScreenshot("32_asked_for_wood");
            boolean chopping = waitFor(context, server, 400, s -> {
                var steve = dev.leftbehind.story.StoryDirector.findSteve(s.overworld());
                return steve != null && "gather".equals(steve.work().jobName());
            });
            if (!chopping) throw new AssertionError("Steve never went to chop the tree he was asked for");
            hud(context, false);
            server.runCommand("execute at " + STEVE + " anchored eyes rotated ~ 0 run tp @a ^2 ^1 ^5 facing entity " + STEVE + " eyes");
            context.waitTicks(30);
            context.takeScreenshot("33_steve_chopping");
            hud(context, true);
            boolean gotLogs = waitFor(context, server, 1400, s -> s.getPlayerList().getPlayers().getFirst().getInventory()
                    .countItem(net.minecraft.world.item.Items.OAK_LOG) > 0);
            context.takeScreenshot("34_here_you_go");
            if (!gotLogs) throw new AssertionError("Steve chopped but never handed over the logs");

            // He watches you make something new, learns the recipe, and offers. Say yes and he makes one, from scratch.
            // (He doesn't offer in the middle of saying something else.)
            waitFor(context, server, 1200, s -> {
                var steve = dev.leftbehind.story.StoryDirector.findSteve(s.overworld());
                return steve != null && dev.leftbehind.story.Manners.free(steve);
            });
            server.runCommand("execute at " + STEVE + " anchored eyes rotated ~ 0 run tp @a ^ ^ ^4 facing entity " + STEVE + " eyes");
            context.waitTicks(10);
            server.runOnServer(s -> {
                var player = s.getPlayerList().getPlayers().getFirst();
                new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.LADDER, 3).onCraftedBy(player, 3);
            });
            context.waitTicks(50);
            context.takeScreenshot("35_learned_ladder");
            boolean learned = server.computeOnServer(s -> dev.leftbehind.entity.SteveWork.knows(
                    dev.leftbehind.memory.SteveMemory.get(s), net.minecraft.world.item.Items.LADDER));
            if (!learned) throw new AssertionError("Steve watched a ladder being made and didn't learn it");
            server.runOnServer(s -> dev.leftbehind.story.StoryDirector.findSteve(s.overworld()).work()
                    .give(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.OAK_LOG, 4)));
            context.runOnClient(client -> client.player.connection.sendChat("yes please"));
            boolean ladder = waitFor(context, server, 2400, s -> s.getPlayerList().getPlayers().getFirst().getInventory()
                    .countItem(net.minecraft.world.item.Items.LADDER) > 0);
            context.takeScreenshot("36_made_ladder");
            server.runCommand("leftbehind status");
            if (!ladder) throw new AssertionError("Steve said yes to making a ladder but never brought one");
            boolean table = server.computeOnServer(s -> {
                BlockPos at = s.getPlayerList().getPlayers().getFirst().blockPosition();
                for (BlockPos pos : BlockPos.betweenClosed(at.offset(-12, -3, -12), at.offset(12, 3, 12))) {
                    if (s.overworld().getBlockState(pos).is(Blocks.CRAFTING_TABLE)) return true;
                }
                return false;
            });
            if (!table) throw new AssertionError("Steve made a ladder without putting down a crafting table");
            // 0.7: one table, his own, not a new one every time (Temur: "why he keeps showing off his crafting table?").
            int tables = server.computeOnServer(s -> {
                BlockPos at = s.getPlayerList().getPlayers().getFirst().blockPosition();
                int n = 0;
                for (BlockPos pos : BlockPos.betweenClosed(at.offset(-24, -4, -24), at.offset(24, 4, 24))) {
                    if (s.overworld().getBlockState(pos).is(Blocks.CRAFTING_TABLE)) n++;
                }
                return n;
            });
            if (tables > 1) throw new AssertionError("Steve put down " + tables + " crafting tables for one ladder");

            // Questions he answers from what he really knows.
            String[][] questions = {
                    {"how do you make a chest?", "37_how_chest"},
                    {"what do you have?", "38_what_he_has"},
                    {"where can i find diamonds", "39_where_diamonds"},
                    {"i like emeralds", "40_likes"},
            };
            for (String[] line : questions) {
                server.runCommand("execute at " + STEVE + " anchored eyes rotated ~ 0 run tp @a ^ ^ ^4 facing entity " + STEVE + " eyes");
                context.runOnClient(client -> client.player.connection.sendChat(line[0]));
                context.waitTicks(70);
                context.takeScreenshot(line[1]);
                context.waitTicks(120);
            }

            server.runCommand("leftbehind status");
            server.runCommand("execute as @a run steve say bye");
            context.waitTicks(60);
            // The poses he falls into during an episode.
            hud(context, false);
            String[] poses = {"cower", "stare", "panic", "rampage"};
            for (int i = 0; i < poses.length; i++) {
                server.runCommand("leftbehind debug pose " + (i + 1));
                server.runCommand("execute at " + STEVE + " anchored eyes rotated ~ 0 run tp @a ^1.8 ^ ^2.8 facing entity " + STEVE + " feet");
                context.waitTicks(15);
                context.takeScreenshot("06_pose_" + poses[i]);
            }
            server.runCommand("leftbehind debug pose -1");

            // Herobrine, by day and by night.
            server.runCommand("execute as @a at @s run tp @s ~30 ~ ~ ~ 0");
            context.waitTicks(10);
            server.runCommand("execute as @a at @s rotated ~ 0 run summon leftbehind:herobrine ^ ^ ^3");
            context.waitTicks(10);
            server.runCommand("execute as @a at @s anchored eyes run tp @s ~ ~ ~ facing entity " + HIM + " eyes");
            context.waitTicks(25);
            context.takeScreenshot("10_herobrine_day");
            // A fresh one for the night shot: in Act I he leaves once he has been stared at for a few seconds.
            server.runCommand("kill @e[type=leftbehind:herobrine]");
            server.runCommand("time set midnight");
            context.waitTicks(30);
            server.runCommand("leftbehind sense @a 0");
            server.runCommand("execute as @a at @s rotated ~ 0 run summon leftbehind:herobrine ^ ^ ^3");
            context.waitTicks(4);
            server.runCommand("execute as @a at @s anchored eyes run tp @s ~ ~ ~ facing entity " + HIM + " eyes");
            context.waitTicks(10);
            context.takeScreenshot("11_herobrine_night");
            zoom(context, 30);
            context.waitTicks(4);
            context.takeScreenshot("11b_herobrine_eyes");
            zoom(context, 70);
            server.runCommand("leftbehind status");
            server.runCommand("kill @e[type=leftbehind:herobrine]");
            server.runCommand("leftbehind debug fx 0 0");

            // The removed ones.
            server.runCommand("execute as @a at @s rotated ~ 0 run summon leftbehind:remnant ^-2.2 ^ ^8.6 {variant:0}");
            server.runCommand("execute as @a at @s rotated ~ 0 run summon leftbehind:remnant ^ ^ ^8.6 {variant:1}");
            server.runCommand("execute as @a at @s rotated ~ 0 run summon leftbehind:remnant ^2.2 ^ ^8.6 {variant:2}");
            server.runCommand("execute as @a at @s anchored eyes run tp @s ~ ~ ~ facing entity @e[type=leftbehind:remnant,limit=1,nbt={variant:1}] eyes");
            context.waitTicks(25);
            context.takeScreenshot("12_ghosts_night");
            server.runCommand("time set noon");
            context.waitTicks(25);
            context.takeScreenshot("13_ghosts_day");
            zoom(context, 30);
            context.waitTicks(5);
            context.takeScreenshot("13b_ghosts_close");
            zoom(context, 70);
            server.runCommand("execute as @a at @s rotated ~ 0 run tp @s ^ ^ ^3");
            context.waitTicks(12);
            context.takeScreenshot("14_ghosts_fading");
            context.waitTicks(30);

            // Screen effects.
            hud(context, true);
            server.runCommand("leftbehind debug fx 0 0.6");
            context.waitTicks(40);
            context.takeScreenshot("15_dread");
            server.runCommand("leftbehind debug fx 0 1.0");
            server.runCommand("leftbehind debug fx 1 60");
            context.waitTicks(30);
            context.takeScreenshot("16_dread_static");
            server.runCommand("leftbehind debug fx 2 40");
            context.waitTicks(6);
            context.takeScreenshot("17_eyes");
            server.runCommand("leftbehind debug fx 0 0");
            context.waitTicks(60);

            // A real memory breach: he runs, then falls apart where he can still be seen.
            hud(context, false);
            server.runCommand("execute at " + STEVE + " anchored eyes rotated ~ 0 run tp @a ^ ^ ^5 facing entity " + STEVE + " eyes");
            context.waitTicks(20);
            server.runCommand("leftbehind breach");
            context.waitTicks(50);
            context.takeScreenshot("18_breach_running");
            server.runCommand("leftbehind status");
            context.waitTicks(450);
            server.runCommand("leftbehind status");
            server.runCommand("execute at " + STEVE + " anchored eyes rotated ~ 0 run tp @a ^ ^ ^12 facing entity " + STEVE + " eyes");
            context.waitTicks(80);
            context.takeScreenshot("19_trauma_from_a_distance");
            context.waitTicks(120);
            context.takeScreenshot("19b_trauma_later");
            server.runCommand("execute at " + STEVE + " anchored eyes rotated ~ 0 run tp @a ^ ^ ^5 facing entity " + STEVE + " eyes");
            context.waitTicks(30);
            context.takeScreenshot("20_too_close");
            server.runCommand("leftbehind status");
            server.runCommand("leftbehind calm");
            context.waitTicks(40);
            server.runCommand("leftbehind status");

            hud(context, true);
            server.runCommand("leftbehind journal all");
            context.waitTicks(10);
            server.runCommand("execute as @a run steve journal");
            context.waitTicks(20);
            context.takeScreenshot("04_journal");
            server.runCommand("execute as @a run steve journal mem_eyes");
            context.waitTicks(20);
            context.takeScreenshot("05_journal_entry");
            context.setScreen(() -> null);
            context.waitTicks(5);

            // 0.6: Herobrine from the first evening, by himself. Far off, facing you. Look properly and he isn't there.
            server.runCommand("leftbehind calm");
            server.runCommand("kill @e[type=leftbehind:herobrine]");
            server.runCommand("execute as @a at @s run tp @s ~ ~ ~ 0 0");
            server.runCommand("time set 12400");
            boolean glimpse = waitFor(context, server, 200, s -> dev.leftbehind.story.StoryDirector.activeHerobrine() != null);
            if (!glimpse) throw new AssertionError("No glimpse of Herobrine on the first evening");
            hud(context, false);
            context.takeScreenshot("41_first_evening");
            server.runCommand("execute as @a at @s anchored eyes run tp @s ~ ~ ~ facing entity " + HIM + " eyes");
            zoom(context, 30);
            context.waitTicks(4);
            context.takeScreenshot("41b_first_evening_close");
            boolean gone = waitFor(context, server, 120, s -> dev.leftbehind.story.StoryDirector.activeHerobrine() == null);
            context.takeScreenshot("42_nobody_there");
            zoom(context, 70);
            hud(context, true);
            if (!gone) throw new AssertionError("The glimpse didn't vanish when looked at");

            // 0.5: the hill. At dusk he walks up somewhere high and talks to someone standing next to him.
            server.runCommand("leftbehind calm");
            server.runCommand("kill @e[type=leftbehind:herobrine]");
            server.runCommand("time set 12000");
            server.runCommand("execute at " + STEVE + " run tp @a ~ ~ ~6");
            context.waitTicks(20);
            server.runCommand("leftbehind scene hill");
            boolean together = waitFor(context, server, 900, s -> dev.leftbehind.story.Scenes.together()
                    && dev.leftbehind.story.StoryDirector.activeHerobrine() != null);
            if (!together) throw new AssertionError("The hill scene never brought Herobrine to Steve");
            hud(context, false);
            zoom(context, 30);
            server.runCommand("execute as @a at @s anchored eyes run tp @s ~ ~ ~ facing entity " + STEVE + " eyes");
            context.waitTicks(8);
            context.takeScreenshot("24_the_hill");
            server.runCommand("execute as @a at @s run tp @s ~ ~ ~ ~180 0");
            zoom(context, 70);
            hud(context, true);
            context.waitTicks(120);
            server.runCommand("execute at " + STEVE + " anchored eyes rotated ~ 0 run tp @a ^ ^ ^4 facing entity " + STEVE + " eyes");
            context.waitTicks(60);
            context.takeScreenshot("25_theres_nobody");
            if (server.computeOnServer(s -> dev.leftbehind.story.StoryDirector.activeHerobrine() != null)) {
                throw new AssertionError("Herobrine was still on the hill when the player got there");
            }
            waitFor(context, server, 400, s -> !dev.leftbehind.story.Scenes.busy());

            // Act II's card plays its own variation of the theme, through the game's music player.
            server.runCommand("leftbehind act 2");
            context.waitTicks(40);
            context.runOnClient(client -> {
                if (!dev.leftbehind.client.fx.ScoreClient.last().equals("music.act_2")) {
                    throw new AssertionError("The act card played \"" + dev.leftbehind.client.fx.ScoreClient.last() + "\", not music.act_2");
                }
            });

            // The sleepwalk: at night he walks off, and someone is waiting where he stops.
            server.runCommand("kill @e[type=leftbehind:herobrine]");
            server.runCommand("time set 18000");
            server.runCommand("execute at " + STEVE + " run tp @a ~ ~ ~6");
            context.waitTicks(20);
            server.runCommand("leftbehind scene sleepwalk");
            boolean digging = waitFor(context, server, 1400, s -> dev.leftbehind.story.Scenes.together());
            if (!digging) throw new AssertionError("Steve never got to where the sleepwalk was taking him");
            hud(context, false);
            server.runCommand("execute at " + STEVE + " rotated ~ 0 run tp @a ^ ^3 ^-13 facing entity " + STEVE + " feet");
            context.waitTicks(10);
            context.takeScreenshot("26_sleepwalk");
            hud(context, true);
            waitFor(context, server, 400, s -> !dev.leftbehind.story.Scenes.busy());
            context.takeScreenshot("27_sleepwalk_wakes");
            int found = server.computeOnServer(s -> s.overworld().getEntities(net.minecraft.world.entity.EntityTypes.ITEM,
                    e -> e.getItem().has(net.minecraft.core.component.DataComponents.CUSTOM_NAME)).size());
            if (found == 0) throw new AssertionError("Steve dug and found nothing");

            // Caves: a tunnel deep down, his old torches ahead, the sign, and someone at the end of the light.
            server.runCommand("time set noon");
            // The test world is flat, so the cave is built: a closed stone tube with a roof, under the ground.
            server.runCommand("execute at @p run fill ~-2 -64 ~-3 ~46 -54 ~3 stone");
            server.runCommand("execute at @p run fill ~ -62 ~-1 ~44 -60 ~1 air");
            server.runCommand("execute at @p run tp @p ~1 -62 ~ -90 0");
            context.waitTicks(40);
            server.runCommand("execute as @a run leftbehind cave sign");
            server.runCommand("execute as @a run leftbehind cave torches");
            context.waitTicks(20);
            context.takeScreenshot("28_cave_torches");
            int torches = server.computeOnServer(s -> {
                BlockPos at = s.getPlayerList().getPlayers().getFirst().blockPosition();
                int n = 0;
                for (BlockPos pos : BlockPos.betweenClosed(at.offset(-2, -2, -3), at.offset(44, 3, 3))) {
                    if (s.overworld().getBlockState(pos).is(Blocks.WALL_TORCH)) n++;
                }
                return n;
            });
            if (torches == 0) throw new AssertionError("No torches were waiting in the cave");
            server.runCommand("execute as @a run leftbehind cave footsteps");
            context.waitTicks(20);
            context.takeScreenshot("29_cave_sign");
            server.runCommand("execute as @a run leftbehind cave end");
            context.waitTicks(12);
            context.takeScreenshot("30_end_of_the_light");
            context.waitTicks(60);
            context.takeScreenshot("31_torch_out");
            server.runCommand("execute at @p run tp @p ~ ~100 ~");
            server.runCommand("execute as @a at @s run spreadplayers ~ ~ 0 1 false @s");
            context.waitTicks(40);
            server.runCommand("leftbehind status");

            // He learns your places and waits where you're going.
            server.runOnServer(s -> {
                var player = s.getPlayerList().getPlayers().getFirst();
                var r = dev.leftbehind.memory.SteveMemory.get(s).relationship(player.getUUID());
                int cx = Math.floorDiv(player.getBlockX() + 50, 24);
                int cz = Math.floorDiv(player.getBlockZ(), 24);
                for (int i = 0; i < 6; i++) r.marks.put("haunt:" + (cx + (i % 2)) + "," + (cz + i / 2 - 1), 5L);
            });
            server.runCommand("leftbehind sense @a 0");
            server.runCommand("execute as @a run leftbehind herobrine ahead");
            context.waitTicks(10);
            BlockPos waiting = server.computeOnServer(s -> {
                var h = dev.leftbehind.story.StoryDirector.activeHerobrine();
                return h == null ? null : h.blockPosition();
            });
            if (waiting == null) throw new AssertionError("Herobrine didn't go to wait where the player goes");
            server.runCommand("execute as @a at @s anchored eyes run tp @s ~ ~ ~ facing entity " + HIM + " eyes");
            zoom(context, 30);
            context.waitTicks(10);
            context.takeScreenshot("43_waiting_ahead");
            zoom(context, 70);
            server.runCommand("tp @a " + waiting.getX() + " " + waiting.getY() + " " + waiting.getZ());
            boolean arrived = waitFor(context, server, 200, s -> dev.leftbehind.memory.SteveMemory.get(s).counter("waited_for") > 0);
            context.takeScreenshot("44_you_always_come_this_way");
            if (!arrived) throw new AssertionError("Arriving where he waited did nothing");

            // Structures: the Pillars (seven, then eight), the Hallway (the lights go out behind you), the Obsidian Box (knocking).
            server.runCommand("time set noon");
            server.runCommand("execute as @a at @s run tp @s ~ ~ ~ -90 10");
            context.waitTicks(10);
            server.runCommand("execute as @a run leftbehind structure pillars");
            context.waitTicks(20);
            hud(context, false);
            server.runCommand("execute as @a at @s run tp @s ~-6 ~4 ~ -90 15");
            context.waitTicks(20);
            context.takeScreenshot("45_pillars");
            server.runOnServer(s -> {
                var memory = dev.leftbehind.memory.SteveMemory.get(s);
                var player = s.getPlayerList().getPlayers().getFirst();
                int x = (int) memory.counter("st_pillars_x"), y = (int) memory.counter("st_pillars_y"), z = (int) memory.counter("st_pillars_z");
                double a = Math.PI * 2 * memory.counter("st_pillars_gap") / 8;
                float yaw = (float) Math.toDegrees(Math.atan2(Math.cos(a), -Math.sin(a)));
                // Beside the book, not on it.
                player.teleportTo(s.overworld(), x + 0.5 + 1.4, y, z + 0.5 + 1.4, java.util.Set.of(), yaw, 0f, false);
            });
            boolean eight = waitFor(context, server, 300, s -> dev.leftbehind.memory.SteveMemory.get(s).flag("st_pillars_done"));
            server.runCommand("execute as @a at @s run tp @s ~ ~ ~ ~180 0");
            context.waitTicks(10);
            context.takeScreenshot("46_eight_pillars");
            hud(context, true);
            if (!eight) throw new AssertionError("The eighth pillar never came");

            server.runCommand("execute as @a at @s run tp @s ~40 ~ ~ -90 0");
            context.waitTicks(20);
            // The test world is flat and shallow, so the hallway gets a hill of stone to go down into.
            server.runCommand("execute at @p run fill ~-12 -60 ~-6 ~54 -46 ~6 stone");
            server.runCommand("execute at @p run tp @p ~ -45 ~ -90 20");
            context.waitTicks(10);
            server.runCommand("execute as @a run leftbehind structure hallway");
            context.waitTicks(20);
            hud(context, false);
            server.runCommand("execute at @p run tp @p ~-6 ~ ~ -90 20");
            context.waitTicks(20);
            context.takeScreenshot("47_hallway_stairs");
            server.runOnServer(s -> {
                var memory = dev.leftbehind.memory.SteveMemory.get(s);
                var player = s.getPlayerList().getPlayers().getFirst();
                var dir = net.minecraft.core.Direction.from2DDataValue((int) memory.counter("st_hallway_dir"));
                BlockPos at = new BlockPos((int) memory.counter("st_hallway_x"), (int) memory.counter("st_hallway_y"), (int) memory.counter("st_hallway_z"));
                BlockPos mid = at.relative(dir, 9 + 14).below(9);
                player.teleportTo(s.overworld(), mid.getX() + 0.5, mid.getY(), mid.getZ() + 0.5, java.util.Set.of(), dir.toYRot(), 0f, false);
            });
            context.waitTicks(30);
            context.takeScreenshot("48_hallway_words");
            server.runOnServer(s -> {
                var memory = dev.leftbehind.memory.SteveMemory.get(s);
                var player = s.getPlayerList().getPlayers().getFirst();
                var dir = net.minecraft.core.Direction.from2DDataValue((int) memory.counter("st_hallway_dir"));
                BlockPos at = new BlockPos((int) memory.counter("st_hallway_x"), (int) memory.counter("st_hallway_y"), (int) memory.counter("st_hallway_z"));
                BlockPos room = at.relative(dir, 9 + 34 + 3).below(9);
                player.teleportTo(s.overworld(), room.getX() + 0.5, room.getY(), room.getZ() + 0.5, java.util.Set.of(), dir.toYRot(), 10f, false);
            });
            boolean lightsOut = waitFor(context, server, 100, s -> dev.leftbehind.memory.SteveMemory.get(s).flag("st_hallway_done"));
            context.waitTicks(10);
            context.takeScreenshot("49_hallway_room");
            server.runCommand("execute as @a at @s run tp @s ~ ~ ~ ~180 0");
            context.waitTicks(60);
            context.takeScreenshot("50_lights_going_out");
            hud(context, true);
            if (!lightsOut) throw new AssertionError("Reaching the room at the end of the hallway did nothing");
            server.runCommand("execute at @p run tp @p ~ ~100 ~");
            server.runCommand("execute as @a at @s run spreadplayers ~ ~ 0 1 false @s");
            context.waitTicks(30);

            server.runCommand("execute as @a at @s run tp @s ~-30 ~ ~ -90 10");
            context.waitTicks(20);
            server.runCommand("execute as @a run leftbehind structure box");
            context.waitTicks(10);
            hud(context, false);
            server.runCommand("execute as @a at @s run tp @s ~-2 ~1 ~ -90 10");
            context.waitTicks(80);
            context.takeScreenshot("51_obsidian_box");
            hud(context, true);
            server.runOnServer(s -> {
                var memory = dev.leftbehind.memory.SteveMemory.get(s);
                BlockPos at = new BlockPos((int) memory.counter("st_box_x"), (int) memory.counter("st_box_y"), (int) memory.counter("st_box_z"));
                s.overworld().setBlock(at.offset(-2, 1, 0), Blocks.AIR.defaultBlockState(), 3);
            });
            boolean opened = waitFor(context, server, 100, s -> dev.leftbehind.memory.SteveMemory.get(s).flag("st_box_done"));
            context.takeScreenshot("52_box_opened");
            if (!opened) throw new AssertionError("Opening the box did nothing");
            server.runCommand("leftbehind status");

            // ---- 0.7 -----------------------------------------------------------------------------------
            // He climbs a ladder to get to you, the way you would.
            server.runCommand("leftbehind calm");
            server.runCommand("kill @e[type=leftbehind:herobrine]");
            server.runCommand("time set noon");
            // Away from the stone hill the hallway test built, onto the flat ground, with Steve.
            server.runCommand("execute at @p run spreadplayers ~ ~-60 0 1 false @p");
            server.runCommand("execute as @a at @s run tp @s ~ ~ ~ 90 0");
            server.runCommand("leftbehind summon");
            context.waitTicks(20);
            server.runCommand("execute at @p run fill ~-3 ~ ~-4 ~-12 ~6 ~4 stone");
            server.runCommand("execute at @p run fill ~-2 ~ ~ ~-2 ~6 ~ ladder[facing=east]");
            server.runCommand("execute at @p run tp " + STEVE + " ~ ~ ~");
            server.runCommand("execute at @p run tp @p ~-5 ~7 ~ -90 30");
            context.waitTicks(10);
            BlockPos top = server.computeOnServer(s -> s.getPlayerList().getPlayers().getFirst().blockPosition());
            context.runOnClient(client -> client.player.connection.sendChat("steve follow me"));
            context.waitTicks(40);
            // Whatever he made of that, he is following now: this part is about the ladder, not the talking.
            server.runOnServer(s -> dev.leftbehind.story.StoryDirector.findSteve(s.overworld())
                    .orderFollow(s.getPlayerList().getPlayers().getFirst()));
            int[] waited = {0};
            boolean climbed = waitFor(context, server, 700, s -> {
                var steve = dev.leftbehind.story.StoryDirector.findSteve(s.overworld());
                if (waited[0]++ % 10 == 0) ladderLog(s);
                return steve != null && steve.getY() >= top.getY() - 0.5;
            });
            hud(context, false);
            server.runCommand("execute as @a at @s anchored eyes run tp @s ~ ~ ~ facing entity " + STEVE + " eyes");
            context.waitTicks(10);
            context.takeScreenshot("53_climbed_up");
            hud(context, true);
            server.runCommand("leftbehind status");
            if (!climbed) {
                server.runOnServer(s -> logSteve(s, "LADDER FAILED"));
                throw new AssertionError("Steve never got up the ladder to the player");
            }

            // He swims out of water instead of sinking.
            server.runCommand("execute as @a at @s run tp @s ~-20 -60 ~");
            context.waitTicks(10);
            server.runCommand("execute at @p run fill ~-14 -64 ~-6 ~-2 -61 ~6 stone");
            server.runCommand("execute at @p run fill ~-13 -63 ~-5 ~-3 -61 ~5 water");
            server.runCommand("execute at @p run tp " + STEVE + " ~-8 -62 ~");
            context.waitTicks(30);
            hud(context, false);
            server.runCommand("execute at " + STEVE + " anchored eyes rotated ~ 0 run tp @a ^ ^2 ^6 facing entity " + STEVE + " eyes");
            context.waitTicks(10);
            context.takeScreenshot("54_swimming");
            hud(context, true);
            server.runCommand("execute at @p run tp @p ~ -60 ~");
            boolean dry = waitFor(context, server, 600, s -> {
                var steve = dev.leftbehind.story.StoryDirector.findSteve(s.overworld());
                return steve != null && !steve.isInWater() && steve.onGround();
            });
            context.takeScreenshot("55_out_of_the_water");
            if (!dry) throw new AssertionError("Steve stayed in the water");

            // Ask him to build a shelter. He picks a flat spot and builds walls, a roof and a door.
            // Somewhere flat and open, away from the cliff and the pool.
            server.runCommand("execute at @p run spreadplayers ~ ~40 0 1 false @p");
            context.waitTicks(10);
            server.runCommand("execute at @p run tp " + STEVE + " ~3 ~ ~");
            server.runOnServer(s -> dev.leftbehind.story.StoryDirector.findSteve(s.overworld()).work()
                    .give(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.COBBLESTONE, 64)));
            server.runOnServer(s -> dev.leftbehind.story.StoryDirector.findSteve(s.overworld()).work()
                    .give(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.OAK_PLANKS, 16)));
            server.runCommand("execute at " + STEVE + " anchored eyes rotated ~ 0 run tp @a ^ ^ ^4 facing entity " + STEVE + " eyes");
            context.waitTicks(10);
            context.runOnClient(client -> client.player.connection.sendChat("can you build us a shelter"));
            boolean started = waitFor(context, server, 200,
                    s -> dev.leftbehind.story.StoryDirector.findSteve(s.overworld()).work().chores().build().building());
            context.takeScreenshot("56_build_shelter");
            if (!started) throw new AssertionError("Steve didn't start building when asked for a shelter");
            boolean built = waitFor(context, server, 3600, s -> dev.leftbehind.memory.SteveMemory.get(s).counter("builds_done") > 0);
            hud(context, false);
            server.runOnServer(s -> {
                var memory = dev.leftbehind.memory.SteveMemory.get(s);
                var player = s.getPlayerList().getPlayers().getFirst();
                player.teleportTo(s.overworld(), memory.counter("base_x") + 8.5, memory.counter("base_y") + 4, memory.counter("base_z") + 8.5,
                        java.util.Set.of(), 135f, 25f, false);
            });
            context.waitTicks(20);
            context.takeScreenshot("57_shelter_built");
            hud(context, true);
            server.runCommand("leftbehind status");
            if (!built) throw new AssertionError("Steve started a shelter and never finished it");

            // The new things that happen to you. Each is forced here once, to see it, out in the open.
            server.runCommand("leftbehind act 3");
            server.runCommand("time set 18000");
            server.runCommand("kill @e[type=leftbehind:herobrine]");
            // Out in the open, 40-odd blocks off: not on top of a ruin that happens to be there, and nothing right in front of you.
            String open = server.computeOnServer(s -> {
                var level = s.overworld();
                BlockPos from = me(s).blockPosition();
                int ground = -60; // the flat test world
                for (int r = 40; r <= 120; r += 10) for (int k = 0; k < 8; k++) {
                    int x = from.getX() + (int) Math.round(Math.sin(k * Math.PI / 4) * r);
                    int z = from.getZ() - (int) Math.round(Math.cos(k * Math.PI / 4) * r);
                    boolean flat = true;
                    for (int dx = -8; dx <= 8 && flat; dx += 2) for (int dz = -8; dz <= 24 && flat; dz += 2) {
                        level.getChunk(x + dx >> 4, z + dz >> 4);
                        flat = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, x + dx, z + dz) == ground;
                    }
                    if (!flat) continue;
                    s.getCommands().performPrefixedCommand(s.createCommandSourceStack(), "tp @a " + x + " " + ground + " " + z + " 0 0");
                    return x + " " + ground + " " + z;
                }
                return "none";
            });
            log("open ground: {}", open);
            context.waitTicks(220); // the act card fades
            // He needs open ground 40-odd blocks ahead of you, in sight: turn until there is some (a shelter can be in the way).
            boolean other = haunt(server, "other_steve");
            for (int yaw = 90; yaw < 360 && !other; yaw += 90) {
                server.runCommand("execute as @a at @s run tp @s ~ ~ ~ " + yaw + " 0");
                context.waitTicks(5);
                other = haunt(server, "other_steve");
            }
            if (!other) throw new AssertionError("The other Steve didn't appear");
            context.waitTicks(4);
            hud(context, false);
            server.runCommand("execute as @a at @s anchored eyes run tp @s ~ ~ ~ facing entity " + HIM + " eyes");
            zoom(context, 25);
            context.waitTicks(3);
            context.takeScreenshot("58_the_other_steve");
            zoom(context, 70);
            hud(context, true);
            boolean otherGone = waitFor(context, server, 200, s -> dev.leftbehind.story.StoryDirector.activeHerobrine() == null);
            if (!otherGone) throw new AssertionError("The other Steve stayed when looked at");
            server.runCommand("execute at @p run summon cow ~4 ~ ~3");
            server.runCommand("execute at @p run summon cow ~-4 ~ ~3");
            server.runCommand("execute at @p run summon sheep ~3 ~ ~-4");
            server.runCommand("execute at @p run summon pig ~-3 ~ ~-4");
            server.runCommand("execute at @p run summon cow ~6 ~ ~-2");
            context.waitTicks(10);
            if (!haunt(server, "animals")) throw new AssertionError("The animals didn't stare");
            context.waitTicks(60);
            hud(context, false);
            context.takeScreenshot("59_animals_stare");
            hud(context, true);
            server.runCommand("execute at @p run fill ~-1 ~ ~-7 ~1 ~1 ~-5 air");
            server.runCommand("execute at @p run setblock ~ ~ ~-6 oak_door[half=lower,facing=north]");
            server.runCommand("execute at @p run setblock ~ ~1 ~-6 oak_door[half=upper,facing=north]");
            server.runCommand("execute as @a at @s run tp @s ~ ~ ~ 0 0");
            context.waitTicks(5);
            if (!haunt(server, "door")) throw new AssertionError("The door didn't open by itself");
            server.runCommand("execute at @p run fill ~-5 ~ ~-5 ~5 ~ ~5 torch replace air");
            if (!haunt(server, "reset")) throw new AssertionError("Nothing flickered");
            context.waitTicks(20);
            context.takeScreenshot("60_world_flickers");
            context.waitTicks(45);
            context.takeScreenshot("61_world_back");
            int torchesBack = server.computeOnServer(s -> {
                BlockPos at = s.getPlayerList().getPlayers().getFirst().blockPosition();
                int n = 0;
                for (BlockPos pos : BlockPos.betweenClosed(at.offset(-5, -1, -5), at.offset(5, 1, 5))) {
                    if (s.overworld().getBlockState(pos).is(Blocks.TORCH)) n++;
                }
                return n;
            });
            if (torchesBack < 20) throw new AssertionError("The flicker really removed blocks (" + torchesBack + " torches left)");
            server.runCommand("execute at @p run fill ~-5 ~ ~-5 ~5 ~ ~5 air replace torch");
            server.runCommand("execute as @a at @s run tp @s ~ ~ ~ 0 0");
            if (!haunt(server, "sign_words")) throw new AssertionError("No sign with the player's words");
            context.waitTicks(10);
            context.takeScreenshot("62_sign_with_your_words");
            haunt(server, "echo");
            haunt(server, "footsteps");
            context.waitTicks(40);
            server.runCommand("execute at " + STEVE + " anchored eyes rotated ~ 0 run tp @a ^ ^ ^4 facing entity " + STEVE + " eyes");
            context.waitTicks(700);
            context.takeScreenshot("63_steve_explains");
            int beats = server.computeOnServer(s -> dev.leftbehind.memory.SteveMemory.get(s).storyLog.size());
            if (beats < 5) throw new AssertionError("The story log only has " + beats + " entries");
            server.runCommand("execute as @a run steve journal");
            context.waitTicks(20);
            context.takeScreenshot("64_where_things_stand");
            context.setScreen(() -> null);
            context.waitTicks(5);
            server.runCommand("leftbehind status");

            // 0.8: the optional AI brain.
            aiCheck(context, server);

            // The hunt.
            server.runCommand("leftbehind settings hunt true");
            server.runCommand("gamemode survival @a");
            server.runCommand("leftbehind herobrine hunt");
            context.waitTicks(30);
            server.runCommand("execute as @a at @s anchored eyes run tp @s ~ ~ ~ facing entity " + HIM + " eyes");
            context.waitTicks(10);
            context.takeScreenshot("21_hunt_start");
            context.waitTicks(60);
            server.runCommand("execute as @a at @s anchored eyes run tp @s ~ ~ ~ facing entity " + HIM + " eyes");
            context.waitTicks(5);
            context.takeScreenshot("22_hunt_chase");
            server.runCommand("leftbehind status");
            context.waitTicks(200);
            context.takeScreenshot("23_removed");
            server.runCommand("leftbehind status");
        }
    }
}
