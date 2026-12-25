package dev.leftbehind.command;

import dev.leftbehind.dream.Chapters;
import dev.leftbehind.dream.DreamWorld;
import dev.leftbehind.dream.Endings;
import dev.leftbehind.dream.Expedition;
import dev.leftbehind.dream.FalseHome;
import dev.leftbehind.dream.Finale;
import dev.leftbehind.dream.LastHouse;
import java.util.Locale;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.Vec3;

/** The commands for the end of the story: for testing, and for the host to undo an ending. */
final class End {
    private End() {}

    /** Who a command is about: whoever ran it, or (from the console or a test) the first player in the game. */
    private static ServerPlayer player(CommandSourceStack src) {
        ServerPlayer p = src.getPlayer();
        if (p != null) return p;
        var all = src.getServer().getPlayerList().getPlayers();
        return all.isEmpty() ? null : all.getFirst();
    }

    static int chapterStatus(CommandSourceStack src) {
        MinecraftServer server = src.getServer();
        Chapters.Chapter c = Chapters.current(server);
        src.sendSuccess(() -> Component.literal("Next crossing: " + (c == Chapters.Chapter.DONE ? "none (all done)" : c.numeral + ". " + c.title)
                + " (crossings made: " + Expedition.get(server).crossings + "). " + FalseHome.status()), false);
        return 1;
    }

    static int chapterSet(CommandSourceStack src, String name) {
        Chapters.Chapter target;
        try {
            target = Chapters.Chapter.valueOf(name.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            src.sendFailure(Component.literal("No chapter called " + name + "."));
            return 0;
        }
        if (Expedition.get(src.getServer()).active) {
            src.sendFailure(Component.literal("Not during a crossing. Wake everyone first (/leftbehind crossing end)."));
            return 0;
        }
        Chapters.skipTo(src.getServer(), target);
        src.sendSuccess(() -> Component.literal("The next crossing is " + target.numeral + ". " + target.title + "."), true);
        return 1;
    }

    static int lastHouse(CommandSourceStack src, String what) {
        MinecraftServer server = src.getServer();
        ServerLevel dream = DreamWorld.level(server);
        switch (what) {
            case "snapshot" -> {
                ServerPlayer p = player(src);
                if (p == null || p.level() != server.overworld()) {
                    src.sendFailure(Component.literal("Stand inside your house in the overworld."));
                    return 0;
                }
                LastHouse house = LastHouse.get(server);
                house.take(server.overworld(), p.blockPosition().below());
                house.setDirty();
                src.sendSuccess(() -> Component.literal(house.taken() ? "Copied the house around you." : "Couldn't copy anything here."), true);
                return house.taken() ? 1 : 0;
            }
            case "build" -> {
                if (dream == null) return 0;
                boolean ok = LastHouse.buildInHell(server, dream);
                BlockPos at = LastHouse.hellCenter(server);
                if (ok) src.sendSuccess(() -> Component.literal("The Last House stands in Hell at " + (at == null ? "?" : at.toShortString()) + "."), true);
                else src.sendFailure(Component.literal("No copy has been taken yet (/leftbehind lasthouse snapshot)."));
                return ok ? 1 : 0;
            }
            default -> {
                ServerPlayer p = player(src);
                BlockPos at = LastHouse.hellCenter(server);
                if (p == null || dream == null || at == null) {
                    src.sendFailure(Component.literal("It isn't built yet."));
                    return 0;
                }
                dream.getChunk(at.getX() >> 4, (at.getZ() + 12) >> 4);
                int y = dream.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at.getX(), at.getZ() + 12);
                p.teleport(new TeleportTransition(dream, new Vec3(at.getX() + 0.5, y, at.getZ() + 12.5), Vec3.ZERO, 180f, 0f, TeleportTransition.DO_NOTHING));
                return 1;
            }
        }
    }

    static int falseHome(CommandSourceStack src) {
        src.sendSuccess(() -> Component.literal(FalseHome.status()), false);
        return 1;
    }

    static int finale(CommandSourceStack src, String what, String answer) {
        MinecraftServer server = src.getServer();
        switch (what) {
            case "start" -> {
                ServerPlayer p = player(src);
                ServerLevel dream = DreamWorld.level(server);
                if (p == null || dream == null || !Expedition.get(server).active || !DreamWorld.is(p.level())) {
                    src.sendFailure(Component.literal("Be in the last crossing first (/leftbehind chapter set last, then /leftbehind crossing start)."));
                    return 0;
                }
                BlockPos at = Finale.MIDDLE;
                int x = at.getX() - 24;
                int z = at.getZ() - 24;
                dream.getChunk(x >> 4, z >> 4);
                int y = dream.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
                p.teleport(new TeleportTransition(dream, new Vec3(x + 0.5, y, z + 0.5), Vec3.ZERO, -45f, 0f, TeleportTransition.DO_NOTHING));
                dev.leftbehind.entity.OriginalSteve steve = dev.leftbehind.story.StoryDirector.findSteve(dream);
                if (steve != null) {
                    int sy = dream.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x + 2, z + 1);
                    steve.teleportTo(x + 2.5, sy, z + 1.5);
                }
                src.sendSuccess(() -> Component.literal("Walk to the middle."), false);
                return 1;
            }
            case "ask" -> {
                boolean ok = Finale.forceChoice(server);
                if (!ok) src.sendFailure(Component.literal("Nobody is at the middle."));
                return ok ? 1 : 0;
            }
            case "fight" -> {
                boolean ok = Finale.skipFight(server, answer);
                if (ok) src.sendSuccess(() -> Component.literal(Finale.status()), false);
                else src.sendFailure(Component.literal("Nobody is fighting him. (/leftbehind finale choose stand, as someone Steve trusts.)"));
                return ok ? 1 : 0;
            }
            case "choose" -> {
                ServerPlayer p = player(src);
                if (p == null) return 0;
                if (!Finale.choosing(p)) Finale.forceChoice(server);
                Finale.choose(p, answer);
                src.sendSuccess(() -> Component.literal("Answered: " + answer + ". " + Finale.status()), false);
                return 1;
            }
            default -> {
                src.sendSuccess(() -> Component.literal(Finale.status()), false);
                return 1;
            }
        }
    }

    static int ending(CommandSourceStack src, String what, String id) {
        MinecraftServer server = src.getServer();
        switch (what) {
            case "undo" -> {
                String done = Endings.undo(server);
                src.sendSuccess(() -> Component.literal(done), true);
                return 1;
            }
            case "play" -> {
                Endings.Kind kind = Endings.Kind.byId(id);
                if (kind == null) {
                    src.sendFailure(Component.literal("No ending called " + id + "."));
                    return 0;
                }
                String result = Endings.play(server, kind, player(src));
                src.sendSuccess(() -> Component.literal(result), true);
                return 1;
            }
            default -> {
                src.sendSuccess(() -> Component.literal(Endings.status(server)), false);
                return 1;
            }
        }
    }

    /** Brings a world back from Nothing Left (or Left Behind): the host in singleplayer, or an operator. */
    static int restore(CommandSourceStack src) {
        MinecraftServer server = src.getServer();
        ServerPlayer p = src.getPlayer();
        boolean allowed = Commands.LEVEL_GAMEMASTERS.check(src.permissions()) || (p != null && server.isSingleplayerOwner(p.nameAndId()));
        if (!allowed) {
            src.sendFailure(Component.literal("Only the host or an operator can bring the world back."));
            return 0;
        }
        String done = Endings.undo(server);
        src.sendSuccess(() -> Component.literal(done), true);
        return 1;
    }
}
