package dev.leftbehind.entity.dream;

import dev.leftbehind.dream.DimensionInfluence;
import java.util.EnumSet;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** What the creatures of the dream have in common: above all, that they feel him coming before anyone else does. */
public final class Creatures {
    private Creatures() {}

    /** Where he is, if he is close enough for this creature to feel it. */
    public static @Nullable Vec3 threat(Entity entity, double range) {
        return DimensionInfluence.threat(entity.level(), entity.position(), range);
    }

    /** Ground a burrowing thing can move through. */
    public static boolean soft(BlockState state) {
        return state.is(BlockTags.DIRT) || state.is(Blocks.GRAVEL) || state.is(BlockTags.SAND) || state.is(Blocks.CLAY)
                || state.is(Blocks.GRASS_BLOCK) || state.is(Blocks.SOUL_SAND) || state.is(Blocks.SOUL_SOIL);
    }

    /** The y of the first air block above the ground here. */
    public static int surface(Level level, int x, int z) {
        return level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
    }

    public static BlockPos ground(Level level, BlockPos pos) {
        return new BlockPos(pos.getX(), surface(level, pos.getX(), pos.getZ()), pos.getZ());
    }

    /** Leave, quietly, the way an animal leaves when the air changes. */
    public static final class FleeThreatGoal extends Goal {
        private final PathfinderMob mob;
        private final double speed;
        private final Supplier<@Nullable Vec3> threat;
        private final Runnable onStart;
        private final Runnable onStop;
        private int repath;

        public FleeThreatGoal(PathfinderMob mob, double speed, Supplier<@Nullable Vec3> threat, Runnable onStart, Runnable onStop) {
            this.mob = mob;
            this.speed = speed;
            this.threat = threat;
            this.onStart = onStart;
            this.onStop = onStop;
            this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            return threat.get() != null;
        }

        @Override
        public void start() {
            repath = 0;
            onStart.run();
        }

        @Override
        public void stop() {
            mob.getNavigation().stop();
            onStop.run();
        }

        @Override
        public void tick() {
            Vec3 from = threat.get();
            if (from == null) return;
            if (--repath <= 0 || mob.getNavigation().isDone()) {
                repath = 30;
                Vec3 to = DefaultRandomPos.getPosAway(mob, 20, 7, from);
                if (to != null) mob.getNavigation().moveTo(to.x, to.y, to.z, speed);
            }
        }
    }
}
