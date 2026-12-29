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
        // He was in it first, then you got in: the picture Temur sent.
        server.runCommand("ride " + STEVE + " mount " + BOAT);
        context.waitTicks(20);
        server.runCommand("ride @p mount " + BOAT);
        context.waitTicks(40);
        seats(context, server, "he first");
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
