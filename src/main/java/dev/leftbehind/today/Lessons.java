package dev.leftbehind.today;

import dev.leftbehind.LeftBehind;
import dev.leftbehind.entity.OriginalSteve;
import dev.leftbehind.entity.SteveGear;
import dev.leftbehind.entity.SteveMining;
import dev.leftbehind.memory.SteveMemory;
import dev.leftbehind.story.Reactions;
import dev.leftbehind.story.StoryDirector;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Changed rules, learned by watching. Some mods fell a whole tree with one cut, or empty a whole vein with one hit. Steve
 * doesn't read that anywhere: he sees it happen when a player does it, says so, and from then on works that way himself
 * (SteveWork.theRest). If it stops working for the player, he goes back to one block at a time.
 */
public final class Lessons {
    private Lessons() {}

    /** A block somebody just broke, and the same blocks that hung on it. */
    private record Cut(ServerLevel level, ServerPlayer player, long at, Block block, boolean tree, List<BlockPos> rest) {}

    private static final List<Cut> CUTS = new ArrayList<>();
    private static final int LOOK_AFTER = 8;

    /** What he saw and hasn't said yet: somebody was talking, or he was. */
    private static String unsaid = "";
    private static long unsaidUntil;

    public static void reset() {
        CUTS.clear();
        unsaid = "";
    }

    /** He took a tree down himself: whatever is gone now, it wasn't the player's cut that did it. */
    public static void hisOwn() {
        CUTS.clear();
    }

    public static void register() {
        // Before everybody else: the mods that do this take the block away themselves, and then nobody after them hears of it.
        Identifier first = Identifier.fromNamespaceAndPath(LeftBehind.MOD_ID, "watching");
        PlayerBlockBreakEvents.BEFORE.addPhaseOrdering(first, Event.DEFAULT_PHASE);
        PlayerBlockBreakEvents.BEFORE.register(first, (level, player, pos, state, blockEntity) -> {
            if (level instanceof ServerLevel server && player instanceof ServerPlayer p && !p.isCreative()) watch(server, p, pos, state);
            return true;
        });
    }

    private static void watch(ServerLevel level, ServerPlayer player, BlockPos pos, BlockState state) {
        boolean tree = state.is(BlockTags.LOGS) && SteveGear.tierOf(player.getMainHandItem(), "axe") > 0;
        if (!tree && !SteveMining.isOre(state) || CUTS.size() > 8) return;
        OriginalSteve steve = StoryDirector.findSteve(level);
        if (steve == null || steve.distanceToSqr(player) > 24 * 24) return;
        List<BlockPos> rest = connected(level, pos, state.getBlock(), tree);
        if (rest.size() < (tree ? 3 : 2)) return;
        CUTS.add(new Cut(level, player, level.getGameTime(), state.getBlock(), tree, rest));
    }

    private static List<BlockPos> connected(ServerLevel level, BlockPos from, Block block, boolean up) {
        ArrayDeque<BlockPos> open = new ArrayDeque<>(List.of(from));
        Set<BlockPos> seen = new HashSet<>(open);
        List<BlockPos> rest = new ArrayList<>();
        while (!open.isEmpty() && rest.size() < 24) {
            BlockPos at = open.poll();
            for (BlockPos p : BlockPos.betweenClosed(at.offset(-1, up ? 0 : -1, -1), at.offset(1, 1, 1))) {
                BlockPos next = p.immutable();
                if (rest.size() >= 24 || !seen.add(next) || !level.getBlockState(next).is(block)) continue;
                rest.add(next);
                open.add(next);
            }
        }
        return rest;
    }

    public static void tick(MinecraftServer server) {
        if (!unsaid.isEmpty() && server.overworld().getGameTime() % 10 == 0) say(server);
        if (CUTS.isEmpty()) return;
        for (Iterator<Cut> it = CUTS.iterator(); it.hasNext(); ) {
            Cut cut = it.next();
            long since = cut.level.getGameTime() - cut.at;
            if (since < LOOK_AFTER) continue;
            int left = 0;
            for (BlockPos p : cut.rest) if (cut.level.getBlockState(p).is(cut.block)) left++;
            // Some take a tree down piece by piece: as long as it's going, wait for the end of it.
            if (left > 0 && left < cut.rest.size() && since < 60) continue;
            it.remove();
            OriginalSteve steve = StoryDirector.findSteve(cut.level);
            if (steve == null || cut.player.isRemoved()) continue;
            learn(SteveMemory.get(server), cut, left);
        }
    }

    private static void say(MinecraftServer server) {
        OriginalSteve steve = StoryDirector.findSteve(server.overworld());
        if (steve == null || server.overworld().getGameTime() > unsaidUntil) {
            unsaid = "";
        } else if (Reactions.remark(steve, unsaid, 20, TodayBook.get().pool(unsaid.equals("trees_fall") ? "tree_fell" : "vein_out").toArray(new String[0]))) {
            SteveMemory.get(server).setFlag(unsaid + "_seen");
            unsaid = "";
        }
    }

    private static void learn(SteveMemory memory, Cut cut, int left) {
        String flag = cut.tree ? "trees_fall" : "veins_fall";
        if (left == 0) {
            memory.setCounter(flag + "_not", 0);
            memory.setFlag(flag);
            if (memory.flag(flag + "_seen")) return;
            unsaid = flag;
            unsaidUntil = cut.level.getServer().overworld().getGameTime() + 20 * 30;
        } else if (left == cut.rest.size() && memory.flag(flag) && !cut.player.isShiftKeyDown()) {
            // It didn't happen this time. Once can be anything; three times in a row, and it doesn't work like that any more.
            long not = memory.counter(flag + "_not") + 1;
            memory.setCounter(flag + "_not", not);
            if (not >= 3) memory.clearFlag(flag);
        }
    }
}
