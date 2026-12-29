package dev.leftbehind.test;

import dev.leftbehind.LeftBehind;
import dev.leftbehind.entity.OriginalSteve;
import dev.leftbehind.story.StoryDirector;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.minecraft.client.CameraType;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** Steve and you in one boat (LB_QUICK=boat): each on his own seat, he comes along, and he gets out when you do. */
final class BoatScenes {
    private static final List<String> WRONG = new ArrayList<>();
    private static final String STEVE = "@e[type=leftbehind:original_steve,limit=1]";
    private static final String BOAT = "@e[type=minecraft:oak_boat,limit=1,sort=nearest]";

    private BoatScenes() {}

    private static void check(boolean good, String what) {
        LeftBehind.LOGGER.info("[boat] {} {}", good ? "ok" : "WRONG", what);
        if (!good) WRONG.add(what);
    }

    private static ServerPlayer me(MinecraftServer s) {
        return s.getPlayerList().getPlayers().getFirst();
    }

    private static OriginalSteve steve(MinecraftServer s) {
        return StoryDirector.findSteve(s.overworld());
    }

    private static boolean waits(ClientGameTestContext context, TestServerContext server, int ticks, Predicate<MinecraftServer> what) {
        for (int t = 0; t < ticks; t += 5) {
            if (server.computeOnServer(what::test)) return true;
            context.waitTicks(5);
        }
        return false;
    }

    private static <T> T get(TestServerContext server, java.util.function.Function<MinecraftServer, T> what) {
        return server.computeOnServer(what::apply);
    }

    private static Entity boat(MinecraftServer s) {
        for (Entity e : s.overworld().getAllEntities()) if (e instanceof net.minecraft.world.entity.vehicle.boat.AbstractBoat) return e;
        throw new AssertionError("no boat");
    }

    private static String where(TestServerContext server) {
        return get(server, s -> "he's at " + steve(s).blockPosition().toShortString() + (steve(s).isPassenger() ? " in a boat" : "") + (steve(s).isInWater() ? " in the water" : "")
                + ", you at " + me(s).blockPosition().toShortString() + (me(s).isPassenger() ? " in a boat" : ""));
    }

    static void run(ClientGameTestContext context, TestServerContext server) {
        server.runCommand("gamemode survival @a");
        server.runCommand("leftbehind settings hunt false");
        server.runCommand("gamerule spawn_mobs false");
        server.runCommand("leftbehind summon");
        server.runCommand("leftbehind trust @p 60");
        server.runCommand("leftbehind sanity 90");
        server.runCommand("time set 1000");
        context.waitTicks(40);
        // A pond, with a bank around it.
        BlockPos mid = server.computeOnServer(s -> {
            var level = s.overworld();
            BlockPos at = me(s).blockPosition().above(3);
            for (BlockPos p : BlockPos.betweenClosed(at.offset(-14, -4, -14), at.offset(14, 12, 14))) {
                boolean pond = Math.abs(p.getX() - at.getX()) <= 9 && Math.abs(p.getZ() - at.getZ()) <= 9;
                int dy = p.getY() - at.getY();
                level.setBlock(p, (dy > 0 ? Blocks.AIR : dy < -3 || !pond ? Blocks.GRASS_BLOCK : Blocks.WATER).defaultBlockState(), 2);
            }
            return at.immutable();
        });
        String c = (mid.getX() + 0.5) + " " + (mid.getY() + 1) + " " + (mid.getZ() + 0.5);
        server.runCommand("tp @p " + (mid.getX() + 11.5) + " " + (mid.getY() + 1) + " " + (mid.getZ() + 0.5) + " 90 0");
        server.runCommand("tp " + STEVE + " " + (mid.getX() + 11.5) + " " + (mid.getY() + 1) + " " + (mid.getZ() + 3.5));
        server.runCommand("give @p iron_pickaxe");
        server.runCommand("execute positioned " + c + " run summon minecraft:oak_boat ~ ~ ~ {Rotation:[90f,0f]}");
        context.waitTicks(40);
        // An empty boat doesn't pick him up like a sheep, and Herobrine neither.
        check(!get(server, s -> steve(s).startRiding(boat(s))), "an empty boat doesn't pick him up");
        // Told to stay he lets you go alone.
        server.runOnServer(s -> steve(s).orderStay());
        server.runCommand("ride @p mount " + BOAT);
        server.runCommand("tp " + BOAT + " " + (mid.getX() + 8.5) + " " + (mid.getY() + 1) + " " + (mid.getZ() + 2.5));
        context.waitTicks(100);
        check(get(server, s -> !steve(s).isPassenger()), "told to stay, he stays on the bank");
        server.runOnServer(s -> steve(s).orderNothing());
        server.runCommand("give " + STEVE + " iron_pickaxe");
        server.runOnServer(s -> steve(s).setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_PICKAXE)));
        check(waits(context, server, 200, s -> steve(s).getVehicle() != null && steve(s).getVehicle() == me(s).getVehicle()), "you're in a boat, so he gets in: " + where(server));
        context.waitTicks(30);
        seats(context, server, "in the boat");
        check(get(server, s -> steve(s).getMainHandItem().isEmpty()), "nothing in his hands in there");
        context.runOnClient(m -> {
            for (Entity e : m.player.getVehicle().getPassengers()) {
                if (!(e instanceof OriginalSteve he)) continue;
                var st = m.getEntityRenderDispatcher().getRenderer(he).createRenderState(he, 1f);
                if (st instanceof dev.leftbehind.client.render.SteveRenderState r) {
                    LeftBehind.LOGGER.info("[boat] pose {} crouching {} state {} passenger {} walk {} talking {} feelings {} gesture {} head {}", he.getPose(), r.isCrouching, r.pose, r.isPassenger,
                            r.walkAnimationSpeed, r.talking, java.util.Arrays.toString(r.feelings), r.gesture, r.xRot);
                }
            }
        });
        context.runOnClient(m -> m.options.setCameraType(CameraType.THIRD_PERSON_BACK));
        for (int yaw : new int[]{0, 180, 90}) {
            context.runOnClient(m -> {
                m.player.setYRot(yaw);
                m.player.setXRot(12);
            });
            context.waitTicks(30);
            context.takeScreenshot("boat_" + yaw);
        }
        context.runOnClient(m -> m.options.setCameraType(CameraType.FIRST_PERSON));
        // Off you go: he sits still in there, and doesn't get out half way.
        context.getInput().holdKeyFor(o -> o.keyUp, 40);
        context.waitTicks(100);
        check(get(server, s -> steve(s).getVehicle() != null && steve(s).getVehicle() == me(s).getVehicle()), "he's still in it after a stretch: " + where(server));
        seats(context, server, "under way");
        // You get out at the bank: so does he, and he's with you.
        server.runCommand("ride @p dismount");
        server.runCommand("tp @p " + (mid.getX() + 11.5) + " " + (mid.getY() + 1) + " " + (mid.getZ() + 0.5) + " 90 0");
        check(waits(context, server, 100, s -> !steve(s).isPassenger()), "you get out, he gets out");
        check(waits(context, server, 600, s -> steve(s).onGround() && !steve(s).isInWater() && steve(s).distanceTo(me(s)) < 10), "and he's back with you on land: " + where(server));
        // Put in one by a command, he doesn't sit there forever either.
        server.runCommand("ride " + STEVE + " mount " + BOAT);
        check(waits(context, server, 100, s -> !steve(s).isPassenger()), "alone in a boat he gets out again");
        if (!WRONG.isEmpty()) throw new AssertionError(WRONG.size() + " wrong:\n" + String.join("\n", WRONG));
    }

    /** Where the two of them are in the boat, on the server and as you see it. */
    private static void seats(ClientGameTestContext context, TestServerContext server, String when) {
        String there = server.computeOnServer(s -> {
            Entity boat = me(s).getVehicle();
            return boat == null ? "you're not in a boat" : boat.getPassengers().size() + " in it, you " + in(boat, me(s)) + ", he " + in(boat, steve(s))
                    + ", feet " + String.format("%.2f %.2f", me(s).getY() - boat.getY(), steve(s).getY() - boat.getY());
        });
        LeftBehind.LOGGER.info("[boat] {}: server: {}", when, there);
        double[] apart = new double[]{0, 0};
        context.runOnClient(m -> {
            Entity boat = m.player.getVehicle();
            if (boat == null) return;
            for (Entity e : boat.getPassengers()) {
                if (e == m.player) continue;
                apart[0] = Math.hypot(e.getX() - m.player.getX(), e.getZ() - m.player.getZ());
                apart[1] = e.getY() - m.player.getY();
                LeftBehind.LOGGER.info("[boat] {}: client: you {}, he {} ({})", when, in(boat, m.player), in(boat, e), e.getClass().getSimpleName());
            }
        });
        check(apart[0] > 0.7, when + ": each on his own seat (" + Math.round(apart[0] * 100) / 100.0 + " apart)");
        check(Math.abs(apart[1]) < 0.05, when + ": as high as you (" + Math.round(apart[1] * 100) / 100.0 + ")");
    }

    private static String in(Entity boat, Entity who) {
        Vec3 d = who.position().subtract(boat.position()).yRot((float) Math.toRadians(boat.getYRot()));
        return String.format("%.2f right %.2f up %.2f ahead", -d.x, d.y, d.z);
    }
}
