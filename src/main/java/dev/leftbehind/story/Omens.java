package dev.leftbehind.story;

import dev.leftbehind.LeftBehind;
import dev.leftbehind.entity.OriginalSteve;
import dev.leftbehind.fx.Fx;
import dev.leftbehind.memory.SteveMemory;
import dev.leftbehind.registry.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Slight signs of what comes next, before it comes: a sound a long way off, something small on the ground that wasn't there,
 * a word from Steve who doesn't know why he says it. Seven pebbles in a ring before the Pillars. One stair in the grass before
 * the Hallway. Nobody explains them. The journal only writes down what you saw.
 *
 * Once the place itself stands and nobody has found it, they get plainer: it makes itself heard from where it is, and Steve
 * looks that way.
 */
final class Omens {
    private Omens() {}

    private static final String SHOWN = "omen_shown";
    private static final String MARK = "omen";
    private static final String MARKED = "omen_on";

    /** What Steve is looking at, and until when. */
    private static @Nullable Vec3 look;
    private static long lookUntil;

    static void resetTransient() {
        look = null;
    }

    static void begin(SteveMemory memory) {
        memory.setCounter(SHOWN, 0);
    }

    // ---- before it comes -------------------------------------------------------------------------

    /** Once a second while something is on its way: the sound, the thing on the ground, what Steve says, and the sound again. */
    static void second(ServerLevel level, SteveMemory memory, @Nullable OriginalSteve steve, Order.Step step, long seconds) {
        long shown = memory.counter(SHOWN);
        if (memory.flag(MARKED)) noticed(level, memory, step);
        if ((shown & 1) == 0 && seconds >= 15) {
            memory.setCounter(SHOWN, shown | 1);
            for (ServerPlayer player : level.players()) sound(level, player, step, null);
        } else if ((shown & 2) == 0 && seconds >= 55 && seconds % 4 == 0) {
            if (mark(level, memory, step) || seconds > 160) memory.setCounter(SHOWN, shown | 2);
        } else if ((shown & 4) == 0 && seconds >= 90 && steve != null && !steve.inEpisode() && !Scenes.busy()) {
            ServerPlayer near = level.getNearestPlayer(steve, 14) instanceof ServerPlayer p ? p : null;
            if (near != null && Reactions.story(steve, "omen_" + step.id, 300, words(step))) memory.setCounter(SHOWN, shown | 4);
        } else if ((shown & 8) == 0 && seconds >= 140) {
            memory.setCounter(SHOWN, shown | 8);
            for (ServerPlayer player : level.players()) sound(level, player, step, null);
        }
    }

    /** What he says without knowing why. */
    private static String[] words(Order.Step step) {
        return switch (step) {
            case PILLARS -> new String[] {"Do you ever count things without meaning to? I've been doing it all day. Seven. It's always seven.",
                    "Somebody's been putting little stones in rings. I stepped on one."};
            case HILL -> new String[] {"If I go for a walk later, don't wait up. I just want to see the view.",
                    "You can see a long way from up there. I keep thinking about going up."};
            case HALLWAY -> new String[] {"Do you hear digging? Under us. I'm up here, so it isn't me.",
                    "The ground sounds hollow today. Stamp on it. ...No. Don't stamp on it."};
            case LAMPS -> new String[] {"Something keeps clicking. A long way off. On, off. On, off.",
                    "I can taste redstone. Like a coin on your tongue. Do you have any? ...Then who does?"};
            case TREE -> new String[] {"The leaves are coming down. We don't even have an autumn.", "Listen to the trees. That isn't wind."};
            case BOX -> new String[] {"Something's knocking. Not at the door. Further down than that.",
                    "If something knocks today, don't answer it. Whatever it knocks."};
            case NIGHT_1, NIGHT_2, NIGHT_3 -> new String[] {"My eyes hurt. They always hurt before he shows up.",
                    "If he comes tonight, he's coming for me. Get in between us. Don't let me see his face.",
                    "Stay close tonight, all right? If I stop talking in the middle of something, turn me around."};
            case SLEEPWALK -> new String[] {"I woke up with dirt under my nails. I didn't dig anything.",
                    "If I get up in the night, don't wake me. Just come along."};
            case HOUSE -> new String[] {"I keep thinking about a house. Planks and green stone. I never lived in it. I think I never lived in it.",
                    "Does it smell like a new house to you? Fresh planks?"};
            case PYRAMID -> new String[] {"I found a brick. One brick. Who makes one brick?",
                    "There's building going on. Something big. I can feel it in the ground."};
            case ZERO -> new String[] {"We're close to the middle. I don't like the middle."};
            case PILLAR -> new String[] {"The light's doing something odd out there. Like a window with no house around it.",
                    "Everything's very clear today. Too clear. I don't trust it."};
        };
    }

    /** What you'd hear of it. From where it stands, or, before it stands anywhere, from behind you. */
    private static void sound(ServerLevel level, ServerPlayer player, Order.Step step, @Nullable BlockPos from) {
        if (player.isSpectator()) return;
        Vec3 at;
        if (from == null) {
            at = Fx.behind(player, 20.0);
        } else {
            Vec3 to = Vec3.atCenterOf(from).subtract(player.getEyePosition());
            // Far off it would be lost: it comes from that way, not from that far.
            at = player.getEyePosition().add(to.length() < 24 ? to : to.normalize().scale(24));
        }
        float pitch = 0.92f + level.getRandom().nextFloat() * 0.12f;
        switch (step) {
            case PILLARS -> Fx.soundTo(player, at, ModSounds.COUNT, SoundSource.AMBIENT, 2.0f, pitch);
            case HILL -> Fx.soundTo(player, at, ModSounds.TUNE_FAR, SoundSource.AMBIENT, 2.0f, pitch);
            case HALLWAY -> Fx.soundTo(player, from == null ? player.position().add(0, -7, 0) : at, ModSounds.DIGGING_DOWN, SoundSource.AMBIENT, 1.6f, pitch);
            case LAMPS -> {
                Fx.soundTo(player, at, holder(SoundEvents.LEVER_CLICK), SoundSource.AMBIENT, 2.4f, 0.6f);
                Fx.soundTo(player, at, ModSounds.GEAR_FIT, SoundSource.AMBIENT, 1.4f, 0.7f);
            }
            case TREE -> Fx.soundTo(player, at, ModSounds.RUSTLE, SoundSource.AMBIENT, 2.0f, 0.8f);
            case BOX -> Fx.soundTo(player, from == null ? inYourChest(level, player) : at, ModSounds.KNOCK, SoundSource.AMBIENT, from == null ? 0.8f : 1.8f, 0.8f);
            case NIGHT_1, NIGHT_2, NIGHT_3 -> Fx.soundTo(player, at, ModSounds.TUNE_WRONG, SoundSource.AMBIENT, 1.7f, pitch);
            case SLEEPWALK -> Fx.soundTo(player, at, ModSounds.FAR_STEPS, SoundSource.AMBIENT, 1.2f, 0.85f);
            case HOUSE -> Fx.soundTo(player, at, ModSounds.DOOR_FAR, SoundSource.AMBIENT, 1.6f, pitch);
            case PYRAMID, ZERO -> Fx.soundTo(player, at, ModSounds.BUILDING_FAR, SoundSource.AMBIENT, 2.2f, 0.85f);
            case PILLAR -> Fx.soundTo(player, at, holder(SoundEvents.AMETHYST_BLOCK_CHIME), SoundSource.AMBIENT, 2.4f, 0.6f);
        }
        LeftBehind.LOGGER.info("Omen: the sound of {} for {}{}", step, player.getGameProfile().name(), from == null ? "" : ", from where it is");
    }

    static Holder<SoundEvent> holder(SoundEvent sound) {
        return BuiltInRegistries.SOUND_EVENT.wrapAsHolder(sound);
    }

    /** Something knocks in the chest next to you, or else under the floor. */
    private static Vec3 inYourChest(ServerLevel level, ServerPlayer player) {
        for (BlockPos pos : BlockPos.betweenClosed(player.blockPosition().offset(-7, -3, -7), player.blockPosition().offset(7, 3, 7))) {
            BlockState s = level.getBlockState(pos);
            if (s.is(Blocks.CHEST) || s.is(Blocks.BARREL)) return Vec3.atCenterOf(pos);
        }
        return player.position().add(0, -4, 0);
    }

    // ---- something small on the ground ------------------------------------------------------------

    /** Near where you live, or near you: close enough to walk past, never while you're looking. */
    private static boolean mark(ServerLevel level, SteveMemory memory, Order.Step step) {
        if (step == Order.Step.HILL || step == Order.Step.ZERO) return true; // these have none
        if (!StoryDirector.griefingAllowed(level) || memory.flag(MARKED)) return false;
        ServerPlayer player = StoryDirector.randomPlayer(level);
        if (player == null || player.getY() < level.getSeaLevel() - 8) return false;
        BlockPos home = StoryDirector.homeOf(player, level);
        BlockPos center = home != null && home.distSqr(player.blockPosition()) < 48 * 48 ? home : player.blockPosition();
        for (int attempt = 0; attempt < 6; attempt++) {
            BlockPos at = StoryDirector.surfaceNear(level, center, 9, 20);
            if (at == null || !natural(level, at) || Order.across(player, at) < 6 || Places.builtNear(level, at, 3)) continue;
            Vec3 to = Vec3.atCenterOf(at).subtract(player.getEyePosition()).normalize();
            if (player.getLookAngle().dot(to) > 0.5) continue;
            boolean[] put = new boolean[1];
            Ground.cover(level, MARK, () -> put[0] = put(level, step, at));
            if (!put[0]) {
                Ground.putBack(level, MARK);
                continue;
            }
            memory.setFlag(MARKED);
            memory.setCounter("omen_x", at.getX());
            memory.setCounter("omen_y", at.getY());
            memory.setCounter("omen_z", at.getZ());
            LeftBehind.LOGGER.info("Omen: a mark for {} at {}", step, at.toShortString());
            return true;
        }
        return false;
    }

    private static boolean natural(ServerLevel level, BlockPos at) {
        BlockState ground = level.getBlockState(at.below());
        return (ground.is(BlockTags.DIRT) || ground.is(Blocks.GRASS_BLOCK) || ground.is(BlockTags.SAND) || ground.is(BlockTags.BASE_STONE_OVERWORLD)
                || ground.is(Blocks.SNOW_BLOCK)) && level.getBlockState(at).canBeReplaced() && level.getFluidState(at).isEmpty();
    }

    /** The thing itself. Returns false if the ground here doesn't take it. */
    private static boolean put(ServerLevel level, Order.Step step, BlockPos at) {
        RandomSource random = level.getRandom();
        return switch (step) {
            case PILLARS -> {
                // Seven, in a ring of eight.
                int[][] ring = {{2, 0}, {1, 1}, {0, 2}, {-1, 1}, {-2, 0}, {-1, -1}, {0, -2}, {1, -1}};
                int gap = random.nextInt(ring.length);
                BlockState pebble = Blocks.STONE_BUTTON.defaultBlockState().setValue(ButtonBlock.FACE, AttachFace.FLOOR);
                int n = 0;
                for (int i = 0; i < ring.length; i++) {
                    if (i != gap && lay(level, at.offset(ring[i][0], 0, ring[i][1]), pebble)) n++;
                }
                yield n == 7;
            }
            case HALLWAY -> {
                // One step down, and no stairs.
                Direction dir = Direction.Plane.HORIZONTAL.getRandomDirection(random);
                if (!level.getBlockState(at).isAir()) Ground.set(level, at, Blocks.AIR.defaultBlockState());
                Ground.set(level, at.below(), Blocks.STONE_BRICK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, dir));
                yield true;
            }
            case LAMPS -> {
                // A line of red dust that starts nowhere and stops.
                Direction dir = Direction.Plane.HORIZONTAL.getRandomDirection(random);
                int n = 0;
                for (int i = 0; i < 6; i++) if (lay(level, at.relative(dir, i), Blocks.REDSTONE_WIRE.defaultBlockState())) n++;
                yield n >= 4;
            }
            case TREE -> {
                // Leaves, and no tree.
                int n = 0;
                for (int i = 0; i < 9; i++) {
                    if (lay(level, at.offset(random.nextInt(4) - 1, 0, random.nextInt(4) - 1), Blocks.LEAF_LITTER.defaultBlockState())) n++;
                }
                yield n >= 3;
            }
            case BOX -> {
                if (!level.getBlockState(at).isAir()) Ground.set(level, at, Blocks.AIR.defaultBlockState());
                Ground.set(level, at.below(), Blocks.OBSIDIAN.defaultBlockState());
                yield true;
            }
            case NIGHT_1, NIGHT_2, NIGHT_3 -> lay(level, at, Blocks.REDSTONE_TORCH.defaultBlockState());
            case SLEEPWALK -> {
                // The grass worn down, in a straight line, as if somebody had walked there all night.
                Direction dir = Direction.Plane.HORIZONTAL.getRandomDirection(random);
                int n = 0;
                for (int i = 0; i < 9; i++) {
                    BlockPos p = at.relative(dir, i);
                    BlockPos top = new BlockPos(p.getX(), Places.groundY(level, p.getX(), p.getZ()) - 1, p.getZ());
                    if (Math.abs(top.getY() + 1 - at.getY()) > 2 || !level.getBlockState(top).is(Blocks.GRASS_BLOCK)) continue;
                    if (!level.getBlockState(top.above()).isAir()) {
                        if (!level.getBlockState(top.above()).canBeReplaced()) continue;
                        Ground.set(level, top.above(), Blocks.AIR.defaultBlockState());
                    }
                    Ground.set(level, top, Blocks.DIRT_PATH.defaultBlockState());
                    n++;
                }
                yield n >= 5;
            }
            case HOUSE -> lay(level, at, Blocks.MOSSY_COBBLESTONE.defaultBlockState()) && lay(level, at.east(), Blocks.OAK_PLANKS.defaultBlockState());
            case PYRAMID -> {
                if (!level.getBlockState(at).isAir()) Ground.set(level, at, Blocks.AIR.defaultBlockState());
                Ground.set(level, at.below(), Blocks.BRICKS.defaultBlockState());
                yield true;
            }
            case PILLAR -> lay(level, at, Blocks.GLASS.defaultBlockState());
            default -> true;
        };
    }

    /** Puts one small thing on the ground of this column, if the ground is about level with where the mark is. */
    private static boolean lay(ServerLevel level, BlockPos near, BlockState state) {
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, near.getX(), near.getZ());
        BlockPos at = new BlockPos(near.getX(), y, near.getZ());
        if (Math.abs(y - near.getY()) > 1 || !natural(level, at) || !state.canSurvive(level, at)) return false;
        Ground.set(level, at, state);
        return true;
    }

    private static BlockPos markAt(SteveMemory memory) {
        return new BlockPos((int) memory.counter("omen_x"), (int) memory.counter("omen_y"), (int) memory.counter("omen_z"));
    }

    /** You came across it: the journal writes down what you saw, not what it means. */
    private static void noticed(ServerLevel level, SteveMemory memory, Order.Step step) {
        BlockPos at = markAt(memory);
        for (ServerPlayer player : level.players()) {
            if (player.isSpectator() || memory.flag("omen_seen_" + step.id) || player.blockPosition().distSqr(at) > 8 * 8) continue;
            Vec3 to = Vec3.atBottomCenterOf(at).subtract(player.getEyePosition()).normalize();
            if (player.getLookAngle().dot(to) < 0.8) continue;
            memory.setFlag("omen_seen_" + step.id);
            StoryLog.beat(level.getServer(), player, "omen_" + step.id);
            LeftBehind.LOGGER.info("Omen: {} saw the mark for {}", player.getGameProfile().name(), step);
        }
    }

    /** Its time is over: the mark goes, once nobody is standing next to it. And Steve goes on looking where he was looking. */
    static void tidy(ServerLevel level, SteveMemory memory, boolean coming) {
        if (look != null) {
            OriginalSteve steve = StoryDirector.findSteve(level);
            if (steve == null || level.getGameTime() > lookUntil || steve.inEpisode()) look = null;
            else steve.getLookControl().setLookAt(look.x, look.y, look.z, 20f, 20f);
        }
        if (coming || !memory.flag(MARKED)) return;
        BlockPos at = markAt(memory);
        for (ServerPlayer player : level.players()) if (player.blockPosition().distSqr(at) < 14 * 14) return;
        Ground.putBack(level, MARK);
        memory.clearFlag(MARKED);
    }

    // ---- once it's there -------------------------------------------------------------------------

    /** It's there now. Something heavy moved, a long way off. */
    static void arrived(ServerLevel level, BlockPos at) {
        for (ServerPlayer player : level.players()) {
            if (player.isSpectator() || Order.across(player, at) > 200) continue;
            Vec3 to = Vec3.atCenterOf(at).subtract(player.getEyePosition()).normalize();
            Fx.soundTo(player, player.getEyePosition().add(to.scale(22)), ModSounds.STONE_GRIND, SoundSource.AMBIENT, 1.4f, 0.55f);
        }
    }

    /** Nobody has found it yet: it makes itself heard from where it stands, and Steve has seen it before you did. */
    static void lead(ServerLevel level, SteveMemory memory, @Nullable OriginalSteve steve, Order.Step step, BlockPos at, long seconds) {
        if (seconds % 90 == 40) {
            for (ServerPlayer player : level.players()) if (Order.across(player, at) < 220) sound(level, player, step, at);
        }
        if (seconds < 120 || seconds % 5 != 0 || steve == null || steve.inEpisode() || Scenes.busy()) return;
        ServerPlayer near = level.getNearestPlayer(steve, 14) instanceof ServerPlayer p ? p : null;
        if (near == null || near.getY() < level.getSeaLevel() - 8) return;
        if (Reactions.story(steve, "lead_" + step.id, 240, "That wasn't there yesterday. Over there. Do you see it?",
                "Something's standing over there that shouldn't be. I'm not going first.",
                "I know every hill around here. That one has something on it now. Over there.",
                "Go and look, if you want. Over there. I'll be right behind you. Well behind you.")) {
            look = Vec3.atCenterOf(at).add(0, 2, 0);
            lookUntil = level.getGameTime() + 20 * 5;
        }
    }

    // not spoken
    /** For the journal: you've been there and it isn't over. */
    static String waiting(Order.Step step) {
        return switch (step) {
            case PILLARS -> "The pillars haven't been counted.";
            case HALLWAY -> "The stairs still go down.";
            case LAMPS -> "The light still doesn't reach.";
            case BOX -> "It's still knocking.";
            default -> "It isn't finished with you.";
        };
    }
    // spoken again
}
