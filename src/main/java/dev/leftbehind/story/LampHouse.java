package dev.leftbehind.story;

import dev.leftbehind.LeftBehind;
import dev.leftbehind.entity.Herobrine;
import dev.leftbehind.entity.OriginalSteve;
import dev.leftbehind.fx.Fx;
import dev.leftbehind.memory.SteveMemory;
import dev.leftbehind.registry.ModSounds;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.RedstoneLampBlock;
import net.minecraft.world.level.block.RepeaterBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.phys.Vec3;

/**
 * The Lamp House. When redstone came, Steve built a light that would stay on without him: a lever, a long line of dust along
 * the floor, a lamp at the end. The line has three holes in it now. All of it is real redstone and nothing here cheats: two
 * holes want dust, and because the line is longer than redstone carries, the third wants the repeater. When the current gets
 * to the end the lamp lights, and the trapdoor beside it opens.
 *
 * Then somebody sees the light.
 *
 * <pre>
 *   d=5   . r r . r r r r L      r dust, . hole, L the lamp, v the lever,
 *   d=4   . r . . . . . . .      the way in is at the front (d = -1)
 *   d=3   . r r r . r r r .
 *   d=2   . . . . . . . r .
 *   d=1   v r r r . r r r .
 *   d=0   . . . . . . . . .
 * </pre>
 */
public final class LampHouse {
    private LampHouse() {}

    private static final int WIDTH = 9;
    private static final int DEPTH = 7;

    /** The line of dust from the lever to the lamp, as {w, d}. */
    private static final int[][] LINE = line();
    /** Where dust is missing, and where it only goes on with a repeater. */
    private static final int[][] HOLES = {{4, 1}, {3, 5}};
    private static final int[] SLOT = {4, 3};

    private static int[][] line() {
        List<int[]> out = new ArrayList<>();
        for (int w = 1; w <= 7; w++) out.add(new int[] {w, 1});
        out.add(new int[] {7, 2});
        for (int w = 7; w >= 1; w--) out.add(new int[] {w, 3});
        out.add(new int[] {1, 4});
        for (int w = 1; w <= 7; w++) out.add(new int[] {w, 5});
        return out.toArray(new int[0][]);
    }

    private static boolean is(int[] a, int[] b) {
        return a[0] == b[0] && a[1] == b[1];
    }

    /** {@code w} to the right, {@code d} away from the front, {@code h} up from the floor. */
    private static BlockPos p(BlockPos at, Direction dir, int w, int h, int d) {
        return at.relative(dir.getClockWise(), w - WIDTH / 2).relative(dir, d - DEPTH / 2).above(h);
    }

    static void build(ServerLevel level, BlockPos at, Direction dir) {
        RandomSource random = level.getRandom();
        Direction right = dir.getClockWise();
        for (int w = -1; w <= WIDTH; w++) {
            for (int d = -1; d <= DEPTH; d++) {
                boolean wall = w == -1 || w == WIDTH || d == -1 || d == DEPTH;
                boolean corner = (w == -1 || w == WIDTH) && (d == -1 || d == DEPTH);
                // Something to stand on, if the ground falls away underneath.
                for (int down = 3; down <= 5; down++) {
                    BlockPos under = p(at, dir, w, -down, d);
                    if (level.getBlockState(under).canBeReplaced()) Structures.set(level, under, Blocks.COBBLESTONE.defaultBlockState());
                }
                Structures.set(level, p(at, dir, w, -2, d), Structures.oldStone(random));
                Structures.set(level, p(at, dir, w, -1, d), wall ? Structures.oldStone(random) : Blocks.SMOOTH_STONE.defaultBlockState());
                for (int h = 0; h < 3; h++) {
                    // Some of the wall has come down since. The corners stand.
                    boolean gone = wall && !corner && h == 2 && random.nextInt(4) == 0;
                    boolean window = (w == -1 || w == WIDTH) && d == 3 && h == 1;
                    Structures.set(level, p(at, dir, w, h, d), wall && !gone && !window ? corner ? Blocks.OAK_LOG.defaultBlockState() : Structures.oldStone(random)
                            : Blocks.AIR.defaultBlockState());
                }
                boolean hole = !wall && random.nextInt(5) == 0;
                Structures.set(level, p(at, dir, w, 3, d), hole ? Blocks.AIR.defaultBlockState() : wall ? Structures.oldStone(random) : Blocks.OAK_PLANKS.defaultBlockState());
                if (!level.getBlockState(p(at, dir, w, 4, d)).isAir()) Structures.set(level, p(at, dir, w, 4, d), Blocks.AIR.defaultBlockState());
            }
        }
        // The way in, and room in front of it.
        for (int w = 3; w <= 5; w++) {
            for (int d = -3; d <= -1; d++) {
                for (int h = 0; h < 3; h++) {
                    if ((d < -1 || w == 4 && h < 2) && !level.getBlockState(p(at, dir, w, h, d)).isAir()) Structures.set(level, p(at, dir, w, h, d), Blocks.AIR.defaultBlockState());
                }
                if (d < -1 && level.getBlockState(p(at, dir, w, -1, d)).canBeReplaced()) Structures.set(level, p(at, dir, w, -1, d), Blocks.GRAVEL.defaultBlockState());
            }
        }
        // The light he wanted. Two of them, one on the other: the current goes up through the first.
        Structures.set(level, p(at, dir, 8, 0, 5), Blocks.REDSTONE_LAMP.defaultBlockState());
        Structures.set(level, p(at, dir, 8, 1, 5), Blocks.REDSTONE_LAMP.defaultBlockState());
        // What it was guarding: under an iron trapdoor next to the end of the line, which opens with the lamp.
        BlockPos under = p(at, dir, 7, -2, 6);
        Structures.set(level, under, Blocks.CHEST.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, dir.getOpposite()));
        if (level.getBlockEntity(under) instanceof ChestBlockEntity chest) {
            chest.setItem(13, Journal.tornPage("page_knock"));
            chest.setItem(10, new ItemStack(Items.REDSTONE_LAMP, 2));
            chest.setItem(11, new ItemStack(Items.IRON_INGOT, 5));
            chest.setItem(15, new ItemStack(Items.CLOCK));
            chest.setItem(16, new ItemStack(Items.REDSTONE_TORCH, 6));
        }
        Structures.set(level, under.above(), Blocks.IRON_TRAPDOOR.defaultBlockState().setValue(TrapDoorBlock.HALF, Half.TOP).setValue(TrapDoorBlock.FACING, dir.getOpposite()));
        // The line, with its three holes.
        Structures.set(level, p(at, dir, 0, 0, 1), Blocks.LEVER.defaultBlockState().setValue(LeverBlock.FACE, AttachFace.FLOOR).setValue(LeverBlock.FACING, right));
        for (int[] c : LINE) {
            if (!is(c, HOLES[0]) && !is(c, HOLES[1]) && !is(c, SLOT)) Structures.set(level, p(at, dir, c[0], 0, c[1]), Blocks.REDSTONE_WIRE.defaultBlockState());
        }
        // Laid like this each piece only knows the ones after it. Now they look around, and join up.
        for (int[] c : LINE) {
            BlockPos pos = p(at, dir, c[0], 0, c[1]);
            BlockState dust = level.getBlockState(pos);
            if (dust.is(Blocks.REDSTONE_WIRE)) level.setBlock(pos, Block.updateFromNeighbourShapes(dust, level, pos), Block.UPDATE_ALL);
        }
        // What's missing, in the corner. He never threw anything away.
        BlockPos parts = p(at, dir, 0, 0, 6);
        Structures.set(level, parts, Blocks.CHEST.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, dir.getOpposite()));
        if (level.getBlockEntity(parts) instanceof ChestBlockEntity chest) {
            chest.setItem(12, new ItemStack(Items.REDSTONE, 3));
            chest.setItem(14, new ItemStack(Items.REPEATER));
        }
        Structures.sign(level, p(at, dir, 0, 1, 2), right, "leave it on");
        Structures.sign(level, p(at, dir, 4, 1, 6), dir.getOpposite(), "it doesn't", "reach");
    }

    // ---- once a second ---------------------------------------------------------------------------

    static void second(ServerLevel level, SteveMemory memory) {
        BlockPos at = Structures.pos(memory, Structures.Kind.MACHINE);
        ServerPlayer player = level.getNearestPlayer(at.getX() + 0.5, at.getY() + 1, at.getZ() + 0.5, 16, false) instanceof ServerPlayer p ? p : null;
        if (player == null || memory.flag("st_machine_done")) return;
        OriginalSteve steve = Structures.nearSteve(level, player);
        if (memory.setFlag("st_machine_found")) {
            Journal.unlock(level.getServer(), "note_lamps");
            StoryLog.beat(level.getServer(), player, "lamps");
            Progress.grant(player, "relic");
            if (steve != null) Reactions.story(steve, "lamps", 60, "I built this. I think I built this. I wanted one light that would stay on without me.");
        }
        Direction dir = Structures.dir(memory, Structures.Kind.MACHINE);
        BlockPos lamp = p(at, dir, 8, 0, 5);
        BlockPos lever = p(at, dir, 0, 0, 1);
        long t = memory.counter("st_machine_seen");
        boolean lit = level.getBlockState(lamp).is(Blocks.REDSTONE_LAMP) && level.getBlockState(lamp).getValue(RedstoneLampBlock.LIT);
        if (t == 0) {
            if (lit) {
                memory.setCounter("st_machine_seen", 1);
                Order.hold(level, 20 * 25);
                Progress.grant(player, "riddle");
                StoryLog.beat(level.getServer(), player, "lamps_lit");
                LeftBehind.LOGGER.info("Puzzle: {} got the light to the lamp", player.getGameProfile().name());
            } else {
                help(level, memory, steve, player, lever);
            }
            return;
        }
        t = memory.addCounter("st_machine_seen", 1);
        BlockPos outside = p(at, dir, 4, 0, -8);
        switch ((int) t) {
            case 3 -> {
                if (steve != null) SteveVoice.steve(steve, "It works. Look at that. It still works.");
            }
            case 8 -> Haunt.hush(player, 160);
            case 10 -> Fx.soundTo(player, Vec3.atCenterOf(outside), ModSounds.FAR_STEPS, SoundSource.HOSTILE, 1.6f, 0.9f);
            case 12 -> Herobrine.whisper(player, "every light you make shows me where you are");
            // The lever goes back by itself.
            case 15 -> {
                pull(level, lever, false);
                Haunt.shape(player, inTheDoorway(level, player, at, dir));
            }
            case 19 -> {
                pull(level, lever, true);
                memory.setFlag("st_machine_done");
                Notice.raise(player, 8f, Notice.Why.LOOKED);
                if (memory.highestTrust() >= 20f) Journal.unlock(level.getServer(), "mem_lamp");
                if (steve != null) {
                    SteveVoice.steve(steve, "He always does that. I make a light, and he comes to look at it. ...It's back on. Good. Leave it on.");
                    memory.addSanity(4f);
                }
            }
            default -> { }
        }
    }

    /** He can see what's wrong with it, he just can't look at it for long. */
    private static void help(ServerLevel level, SteveMemory memory, OriginalSteve steve, ServerPlayer player, BlockPos lever) {
        long here = memory.addCounter("st_machine_here", 1);
        if (steve == null) return;
        if (here > 40 && level.getBlockState(lever).is(Blocks.LEVER) && !level.getBlockState(lever).getValue(LeverBlock.POWERED)) {
            Reactions.tell(steve, "lamps_lever", 600, "The lever's over there. On is on.");
        } else if (here > 60 && here < 150) {
            Reactions.tell(steve, "lamps_dust", 600, "There's a piece missing there. And there. It's only dust. Look in the chest.");
        } else if (here >= 150) {
            Reactions.tell(steve, "lamps_far", 600, "Redstone runs out of breath. Fifteen steps, and then it needs something in the middle to push it on.");
        }
    }

    /** As far off as you can still see all of him through the doorway. On a slope that's nearer, at the worst on the threshold. */
    private static Vec3 inTheDoorway(ServerLevel level, ServerPlayer player, BlockPos at, Direction dir) {
        for (int away = -8; away < -1; away++) {
            Vec3 feet = standing(level, p(at, dir, 4, 0, away));
            if (Math.abs(feet.y - at.getY()) <= 2.5 && seen(level, player, feet.add(0, 1.6, 0)) && seen(level, player, feet.add(0, 0.7, 0))) return feet;
        }
        return Vec3.atBottomCenterOf(p(at, dir, 4, 0, 0));
    }

    private static boolean seen(ServerLevel level, ServerPlayer player, Vec3 point) {
        return level.clip(new net.minecraft.world.level.ClipContext(player.getEyePosition(), point, net.minecraft.world.level.ClipContext.Block.COLLIDER,
                net.minecraft.world.level.ClipContext.Fluid.NONE, player)).getType() == net.minecraft.world.phys.HitResult.Type.MISS;
    }

    private static Vec3 standing(ServerLevel level, BlockPos at) {
        return new Vec3(at.getX() + 0.5, Places.groundY(level, at.getX(), at.getZ()), at.getZ() + 0.5);
    }

    private static void pull(ServerLevel level, BlockPos lever, boolean on) {
        BlockState s = level.getBlockState(lever);
        // The game's own way of pulling it, so everything along the line hears about it.
        if (s.getBlock() instanceof LeverBlock block && s.getValue(LeverBlock.POWERED) != on) block.pull(s, level, lever, null);
        else if (on && !(s.getBlock() instanceof LeverBlock)) level.playSound(null, lever, SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, 0.4f, 0.6f);
    }

    /** Somebody else has put it right: everything in its place and the light on. */
    static void mend(ServerLevel level, SteveMemory memory) {
        BlockPos at = Structures.pos(memory, Structures.Kind.MACHINE);
        Direction dir = Structures.dir(memory, Structures.Kind.MACHINE);
        for (int[] c : LINE) {
            BlockPos pos = p(at, dir, c[0], 0, c[1]);
            if (!level.getBlockState(pos).canBeReplaced() && !level.getBlockState(pos).is(Blocks.REDSTONE_WIRE)) continue;
            level.setBlock(pos, is(c, SLOT) ? repeater(dir) : Blocks.REDSTONE_WIRE.defaultBlockState(), Block.UPDATE_ALL);
            // Put down like this it doesn't look whether there's a current waiting already.
            if (is(c, SLOT)) level.scheduleTick(pos, Blocks.REPEATER, 2);
        }
        pull(level, p(at, dir, 0, 0, 1), true);
    }

    /** The current goes to the left there. A repeater faces where the current comes from. */
    private static BlockState repeater(Direction dir) {
        return Blocks.REPEATER.defaultBlockState().setValue(RepeaterBlock.FACING, dir.getClockWise());
    }

    // ---- for the tests -----------------------------------------------------------------------------

    /** The two holes for dust, the one for the repeater, the lever and the lamp. */
    public static BlockPos[] parts(SteveMemory memory) {
        BlockPos at = Structures.pos(memory, Structures.Kind.MACHINE);
        Direction dir = Structures.dir(memory, Structures.Kind.MACHINE);
        return new BlockPos[] {p(at, dir, HOLES[0][0], 0, HOLES[0][1]), p(at, dir, HOLES[1][0], 0, HOLES[1][1]), p(at, dir, SLOT[0], 0, SLOT[1]),
                p(at, dir, 0, 0, 1), p(at, dir, 8, 0, 5), p(at, dir, 7, -1, 6), p(at, dir, 4, 0, 0)};
    }

    /** How strong the current is along the line, from the lever to the lamp. */
    public static String current(ServerLevel level, SteveMemory memory) {
        BlockPos at = Structures.pos(memory, Structures.Kind.MACHINE);
        Direction dir = Structures.dir(memory, Structures.Kind.MACHINE);
        StringBuilder out = new StringBuilder(level.getBlockState(p(at, dir, 0, 0, 1)).toString()).append(' ');
        for (int[] c : LINE) {
            BlockState s = level.getBlockState(p(at, dir, c[0], 0, c[1]));
            out.append(s.is(Blocks.REDSTONE_WIRE) ? " " + s.getValue(net.minecraft.world.level.block.RedstoneWireBlock.POWER)
                    : s.is(Blocks.REPEATER) ? s.getValue(RepeaterBlock.POWERED) ? " >" : " |" : " _");
        }
        return out.toString();
    }

    /** Which way to look when you put the repeater down. */
    public static Direction flow(SteveMemory memory) {
        return Structures.dir(memory, Structures.Kind.MACHINE).getCounterClockWise();
    }
}
