package dev.leftbehind.test;

import dev.leftbehind.LeftBehind;
import dev.leftbehind.client.beatbox.Beats;
import dev.leftbehind.entity.OriginalSteve;
import dev.leftbehind.memory.SteveMemory;
import dev.leftbehind.story.Beatbox;
import dev.leftbehind.story.Manners;
import dev.leftbehind.story.SteveVoice;
import dev.leftbehind.story.StoryDirector;
import dev.leftbehind.story.WitBook;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.JukeboxBlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * What he notices (LB_QUICK=glances): what you hold, once; what's in the chest you open, and where it was when you ask; a disc
 * you play near him, which he learns and beatboxes, until somebody speaks; and that he talks too much, if you tell him so.
 * With LB_BEATS every disc in the game is beatboxed into files (beatbox_*.wav in the screenshots' folder) and nothing else is tested.
 */
final class GlanceScenes {
    private static final List<String> WRONG = new ArrayList<>();
    private static final String STEVE = "@e[type=leftbehind:original_steve,limit=1]";

    private GlanceScenes() {}

    static void run(ClientGameTestContext context, TestServerContext server) {
        server.runCommand("gamemode survival @a");
        server.runCommand("leftbehind settings hunt false");
        server.runCommand("gamerule spawn_mobs false");
        server.runCommand("leftbehind summon");
        server.runCommand("leftbehind trust @p 60");
        server.runCommand("leftbehind sanity 90");
        server.runCommand("time set 1000");
        context.waitTicks(40);
        if (System.getenv("LB_BEATS") != null) {
            everyDisc(context, server);
            return;
        }
        hands(context, server);
        chest(context, server);
        disc(context, server);
        less(context, server);
        if (!WRONG.isEmpty()) throw new AssertionError(WRONG.size() + " wrong:\n" + String.join("\n", WRONG));
    }

    private static void check(boolean good, String what) {
        LeftBehind.LOGGER.info("[glances] {} {}", good ? "ok" : "WRONG", what);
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

    private static boolean said(String pool) {
        for (String line : WitBook.lines(pool)) for (String heard : SteveVoice.RECENT) if (heard.contains(line)) return true;
        return false;
    }

    private static String heard() {
        return String.join(" | ", SteveVoice.RECENT);
    }

    private static void fresh(TestServerContext server) {
        server.runCommand("execute at @p run tp " + STEVE + " ~2 ~ ~2");
        server.runOnServer(s -> {
            SteveVoice.reset();
            SteveVoice.RECENT.clear();
            Manners.rested(SteveMemory.get(s));
        });
    }

    private static void hold(TestServerContext server, ItemStack stack) {
        server.runOnServer(s -> me(s).setItemInHand(InteractionHand.MAIN_HAND, stack.copy()));
    }

    private static void hands(ClientGameTestContext context, TestServerContext server) {
        fresh(server);
        hold(server, new ItemStack(Items.DIAMOND_HOE));
        check(waits(context, server, 1200, s -> said("hand_diamond_hoe")), "a diamond hoe -> " + heard());
        context.takeScreenshot("300_hoe");
        hold(server, ItemStack.EMPTY);
        context.waitTicks(60);
        fresh(server);
        hold(server, new ItemStack(Items.DIAMOND_HOE));
        context.waitTicks(400);
        check(!said("hand_diamond_hoe"), "the same hoe again: nothing new to say -> " + heard());
        hold(server, ItemStack.EMPTY);
    }

    private static void chest(ClientGameTestContext context, TestServerContext server) {
        fresh(server);
        BlockPos at = server.computeOnServer(s -> {
            BlockPos p = me(s).blockPosition().offset(2, 0, 0);
            s.overworld().setBlockAndUpdate(p, Blocks.CHEST.defaultBlockState());
            if (s.overworld().getBlockEntity(p) instanceof ChestBlockEntity c) {
                c.setItem(4, new ItemStack(Items.DIAMOND, 7));
                c.setItem(5, new ItemStack(Items.STICK, 3));
            }
            return p;
        });
        server.runCommand("execute as @p at @s anchored eyes facing " + (at.getX() + 0.5) + " " + (at.getY() + 0.5) + " " + (at.getZ() + 0.5) + " run tp @s ~ ~ ~ ~ ~");
        context.waitTicks(10);
        server.runOnServer(s -> me(s).gameMode.useItemOn(me(s), s.overworld(), ItemStack.EMPTY, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(at), Direction.UP, at, false)));
        check(waits(context, server, 120, s -> said("chest_diamonds")), "diamonds in the chest -> " + heard());
        context.takeScreenshot("301_chest");
        server.runOnServer(s -> me(s).closeContainer());
        context.waitTicks(100);
        fresh(server);
        context.runOnClient(c -> c.player.connection.sendChat("steve, where are my diamonds?"));
        check(waits(context, server, 160, s -> heard().contains("chest")), "where are my diamonds -> " + heard());
        server.runOnServer(s -> s.overworld().removeBlock(at, false));
    }

    private static void disc(ClientGameTestContext context, TestServerContext server) {
        fresh(server);
        Identifier creator = Identifier.withDefaultNamespace("music_disc.creator");
        BlockPos at = server.computeOnServer(s -> {
            BlockPos p = me(s).blockPosition().offset(3, 0, 3);
            s.overworld().setBlockAndUpdate(p, Blocks.JUKEBOX.defaultBlockState());
            return p;
        });
        play(server, at, new ItemStack(Items.MUSIC_DISC_CREATOR));
        check(waits(context, server, 520, s -> said("disc_new")), "a disc he doesn't know -> " + heard());
        context.takeScreenshot("302_listening");
        check(waits(context, server, 20 * 60, s -> Beatbox.repertoire(SteveMemory.get(s)).contains(creator)), "learns it -> " + heard());
        play(server, at, ItemStack.EMPTY);
        context.waitTicks(100);
        fresh(server);
        context.runOnClient(c -> c.player.connection.sendChat("steve, beatbox something"));
        boolean beatboxes = waits(context, server, 600, s -> Beatbox.active(steve(s)));
        boolean here = false;
        for (int i = 0; i < 40 && !here; i++) {
            context.waitTicks(5);
            here = context.computeOnClient(c -> Beats.heard());
        }
        String which = context.computeOnClient(c -> Beats.last + ", " + Beats.lastNotes + " notes, " + Beats.lastSound.length / 24000 + " s");
        check(beatboxes && here && which.contains("creator"), "beatboxes it -> " + which);
        save(context, "creator");
        for (int i = 0; i < 4; i++) {
            server.runCommand("execute as @p at @s anchored eyes facing entity " + STEVE + " eyes run tp @s ~ ~ ~ ~ ~");
            context.waitTicks(4);
            context.takeScreenshot("303_beatboxing_" + i);
        }
        context.runOnClient(c -> c.player.connection.sendChat("what are you beatboxing?"));
        check(waits(context, server, 100, s -> heard().contains("written on the disc") || heard().contains("You know this one")), "what are you beatboxing -> " + heard());
        context.takeScreenshot("304_which");
        context.waitTicks(100);
        fresh(server);
        context.runOnClient(c -> c.player.connection.sendChat("drop a beat"));
        check(waits(context, server, 600, s -> Beatbox.active(steve(s))), "and again when asked");
        context.waitTicks(60);
        context.runOnClient(c -> c.player.connection.sendChat("steve how are you"));
        check(waits(context, server, 100, s -> !Beatbox.active(steve(s))), "stops when you talk to him");
        context.waitTicks(20);
        check(!context.computeOnClient(c -> Beats.heard()), "and it's quiet here, too");
        // His own first disc isn't a song.
        fresh(server);
        play(server, at, new ItemStack(Items.MUSIC_DISC_13));
        check(waits(context, server, 20 * 60, s -> said("box_13")), "thirteen -> " + heard());
        play(server, at, ItemStack.EMPTY);
        server.runOnServer(s -> s.overworld().removeBlock(at, false));
    }

    private static void play(TestServerContext server, BlockPos at, ItemStack disc) {
        server.runOnServer(s -> {
            if (s.overworld().getBlockEntity(at) instanceof JukeboxBlockEntity box) box.setTheItem(disc.copy());
        });
    }

    private static void less(ClientGameTestContext context, TestServerContext server) {
        fresh(server);
        context.runOnClient(c -> c.player.connection.sendChat("steve you talk too much"));
        check(waits(context, server, 160, s -> SteveMemory.get(s).counter("talk_less") > 0), "you talk too much -> " + heard());
        context.waitTicks(100);
        fresh(server);
        context.runOnClient(c -> c.player.connection.sendChat("why are you so quiet?"));
        check(waits(context, server, 160, s -> SteveMemory.get(s).counter("talk_less") <= 0), "why so quiet -> " + heard());
    }

    // ---- every disc, for listening to outside the game -----------------------------------------------------------

    private static void everyDisc(ClientGameTestContext context, TestServerContext server) {
        List<Identifier> discs = server.computeOnServer(s -> s.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.JUKEBOX_SONG)
                .listElements().map(song -> song.value().soundEvent().value().location()).toList());
        String only = System.getenv("LB_BEATS");
        for (Identifier disc : discs) {
            if (!only.equals("all") && !only.contains(disc.getPath().substring(disc.getPath().lastIndexOf('.') + 1))) continue;
            context.runOnClient(c -> Beats.last = null);
            boolean here = false;
            // He may have something to say in between, and then he stops.
            for (int again = 0; again < 3 && !here; again++) {
                server.runOnServer(s -> Beatbox.perform(s.overworld(), steve(s), SteveMemory.get(s), disc, 17));
                for (int i = 0; i < 80 && !here; i++) {
                    context.waitTicks(5);
                    here = context.computeOnClient(c -> disc.equals(Beats.last));
                }
            }
            LeftBehind.LOGGER.info("[glances] {}: {} notes, beatboxed {}", disc, context.computeOnClient(c -> Beats.lastNotes), here);
            if (here) save(context, disc.getPath().substring(disc.getPath().lastIndexOf('.') + 1));
            server.runOnServer(s -> Beatbox.stop(steve(s)));
            context.waitTicks(10);
        }
    }

    private static void save(ClientGameTestContext context, String name) {
        float[] x = context.computeOnClient(c -> Beats.lastSound);
        ByteBuffer out = ByteBuffer.allocate(44 + x.length * 2).order(ByteOrder.LITTLE_ENDIAN);
        out.put("RIFF".getBytes()).putInt(36 + x.length * 2).put("WAVEfmt ".getBytes()).putInt(16).putShort((short) 1).putShort((short) 1)
                .putInt(24000).putInt(48000).putShort((short) 2).putShort((short) 16).put("data".getBytes()).putInt(x.length * 2);
        for (float v : x) out.putShort((short) (v * 32767));
        try {
            Path folder = Path.of("screenshots");
            Files.createDirectories(folder);
            Files.write(folder.resolve("beatbox_" + name + ".wav"), out.array());
        } catch (IOException e) {
            LeftBehind.LOGGER.warn("[glances] {}", e.toString());
        }
    }
}
