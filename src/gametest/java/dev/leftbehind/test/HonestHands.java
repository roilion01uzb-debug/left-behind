package dev.leftbehind.test;

import dev.leftbehind.LeftBehind;
import dev.leftbehind.entity.OriginalSteve;
import dev.leftbehind.entity.Reach;
import dev.leftbehind.story.StoryDirector;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Watches every block around Steve, every tick. One that breaks or appears while he's at work, and that he couldn't have got
 * his hands on from where he stood, is written down: a player couldn't have done that.
 */
final class HonestHands {
    static final List<String> CHEATS = new ArrayList<>();
    static int broke, placed;
    private static final int R = 7;
    private static final int W = R * 2 + 1;
    private static BlockState[] before;
    private static BlockPos corner = BlockPos.ZERO;
    private static Vec3 eyeBefore = Vec3.ZERO;

    private HonestHands() {}

    static void watch() {
        ServerTickEvents.END_SERVER_TICK.register(HonestHands::tick);
    }

    private static void tick(MinecraftServer server) {
        ServerLevel level = server.overworld();
        OriginalSteve steve = StoryDirector.findSteve(level);
        if (steve == null) {
            before = null;
            return;
        }
        BlockPos from = steve.blockPosition().offset(-R, -R, -R);
        BlockState[] now = new BlockState[W * W * W];
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        List<BlockPos> changed = new ArrayList<>();
        for (int i = 0; i < now.length; i++) {
            p.set(from.getX() + i % W, from.getY() + i / W % W, from.getZ() + i / (W * W));
            now[i] = level.getBlockState(p);
            if (before == null) continue;
            int x = p.getX() - corner.getX(), y = p.getY() - corner.getY(), z = p.getZ() - corner.getZ();
            if (x < 0 || y < 0 || z < 0 || x >= W || y >= W || z >= W) continue;
            BlockState was = before[z * W * W + y * W + x];
            if (was.getBlock() != now[i].getBlock() && counts(was, now[i])) changed.add(p.immutable());
        }
        // A lot at once is the test building something, or something blowing up.
        if (before != null && !changed.isEmpty() && changed.size() <= 3 && (steve.work().busy() || steve.moves().active())) {
            for (BlockPos c : changed) {
                BlockState was = before[(c.getZ() - corner.getZ()) * W * W + (c.getY() - corner.getY()) * W + c.getX() - corner.getX()];
                boolean gone = level.getBlockState(c).isAir();
                if (gone) broke++;
                else placed++;
                if (Reach.touches(level, steve, c, 5.0) || Reach.touches(level, steve, eyeBefore, c, 5.0) || yours(server, c)) continue;
                String what = (gone ? "broke " + was.getBlock().getName().getString() : "put down " + level.getBlockState(c).getBlock().getName().getString())
                        + " at " + c.toShortString() + " from " + steve.blockPosition().toShortString() + ", job " + steve.work().jobName() + " " + steve.moves().describe();
                CHEATS.add(what);
                LeftBehind.LOGGER.info("[hands] WRONG {}", what);
            }
        }
        before = now;
        corner = from;
        eyeBefore = steve.getEyePosition();
    }

    /** Things that come and go by themselves don't count. */
    private static boolean counts(BlockState was, BlockState now) {
        if (was.is(BlockTags.LEAVES) || now.is(BlockTags.LEAVES)) return false;
        if (was.canBeReplaced() && now.canBeReplaced()) return false;
        if (!was.getFluidState().isEmpty() && now.isAir() || !now.getFluidState().isEmpty()) return false;
        if (was.is(Blocks.GRASS_BLOCK) && now.is(Blocks.DIRT) || was.is(Blocks.DIRT) && now.is(Blocks.GRASS_BLOCK)) return false;
        return was.isAir() || was.canBeReplaced() || now.isAir();
    }

    /** You did that one. */
    private static boolean yours(MinecraftServer server, BlockPos c) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) if (player.getAttackAnim(1f) > 0 && player.getEyePosition().distanceToSqr(Vec3.atCenterOf(c)) < 36) return true;
        return false;
    }

    static void report() {
        LeftBehind.LOGGER.info("[hands] {} blocks broken, {} put down, {} he couldn't have reached", broke, placed, CHEATS.size());
    }
}
