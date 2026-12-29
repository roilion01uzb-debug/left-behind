package dev.leftbehind.story;

import dev.leftbehind.LeftBehind;
import dev.leftbehind.entity.Herobrine;
import dev.leftbehind.entity.OriginalSteve;
import dev.leftbehind.entity.Remnant;
import dev.leftbehind.fx.Fx;
import dev.leftbehind.memory.SteveMemory;
import dev.leftbehind.registry.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.block.entity.SignTextSlot;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Things in the world that nobody built: the first house, a stripped tree, a pyramid with no inside,
 * black stone at the middle of the map, a pillar of glass. They are all things the game once had and took away.
 */
public final class Relics {
    private Relics() {}

    private record Relic(String id, String memory, @Nullable String page) {}

    private static final Relic[] RELICS = {
            new Relic("tree", "", "page_5"),
            new Relic("house", "mem_house", null),
            new Relic("pyramid", "mem_pyramid", null),
            new Relic("zero", "mem_zero", null),
            new Relic("pillar", "", null),
    };

    /** Once a second. When one of them turns up, and where, is up to {@link Order}. */
    public static void second(ServerLevel level, SteveMemory memory) {
        for (Relic relic : RELICS) {
            if (!memory.flag("relic_" + relic.id)) continue;
            BlockPos at = position(memory, relic.id);
            if (memory.flag("found_" + relic.id)) {
                // Steve only remembers the place once he has stood in front of it again.
                if (!relic.memory.isEmpty() && !memory.journal.contains(relic.memory)) {
                    OriginalSteve steve = StoryDirector.findSteve(level);
                    if (steve != null && !steve.inEpisode() && steve.blockPosition().distSqr(at) < 24 * 24) {
                        steve.getLookControl().setLookAt(at.getX(), at.getY() + 1, at.getZ());
                        SteveVoice.steve(steve, switch (relic.id) {
                            case "house" -> "That's... that was mine. I didn't build it. It was just there when I woke up. It was always just there.";
                            case "pyramid" -> "They used to be bigger than mountains. Nothing inside. I checked. I checked all of them.";
                            default -> "This is the middle. Everything is counted from here. Don't stand on it.";
                        });
                        memory.addSanity(-4f);
                        Journal.unlock(level.getServer(), relic.memory);
                    }
                }
                if (!done(memory, relic.id) && !memory.flag("herobrine_gone")) happen(level, memory, relic.id, at);
                continue;
            }
            for (ServerPlayer player : level.players()) {
                if (!player.isSpectator() && player.blockPosition().distSqr(at) < 9 * 9) {
                    memory.setFlag("found_" + relic.id);
                    if (memory.setFlag("relic_seen")) Journal.unlock(level.getServer(), "note_signs");
                    if (relic.page != null) Journal.unlock(level.getServer(), relic.page);
                    Progress.grant(player, "relic");
                    if (relic.id.equals("zero")) Progress.grant(player, "zero");
                    break;
                }
            }
        }
        // A mark Herobrine left where he stood.
        if (memory.flag("mark_pending")) {
            BlockPos at = position(memory, "mark");
            for (ServerPlayer player : level.players()) {
                if (player.blockPosition().distSqr(at) < 6 * 6) {
                    memory.clearFlag("mark_pending");
                    if (memory.setFlag("relic_seen")) Journal.unlock(level.getServer(), "note_signs");
                    if (memory.flag("mark_is_sign")) Journal.unlock(level.getServer(), "page_5");
                    break;
                }
            }
        }
    }

    /**
     * What happens at the place, once it has been found and somebody stands there. Small, each its own, and only once:
     * then it's just a thing in the world, and the next one may come.
     */
    private static void happen(ServerLevel level, SteveMemory memory, String id, BlockPos at) {
        ServerPlayer player = null;
        for (ServerPlayer p : level.players()) {
            if (!p.isSpectator() && p.blockPosition().distSqr(at) < 12 * 12) player = p;
        }
        if (player == null) return;
        // Steve first, if he has something to remember here.
        OriginalSteve steve = Structures.nearSteve(level, player);
        long t = memory.addCounter("here_" + id, 1);
        switch (id) {
            case "tree" -> {
                if (t == 4) Haunt.hush(player, 140);
                if (t == 7) Fx.soundTo(player, Vec3.atCenterOf(at).add(0, 5, 0), ModSounds.TWIG, SoundSource.HOSTILE, 1.2f, 0.7f);
                if (t == 9) Herobrine.whisper(player, "that tree was older than you");
                if (t >= 12) finish(level, memory, id, player);
            }
            case "house" -> {
                // It waits until you're in it.
                boolean inside = Math.abs(player.getBlockX() - at.getX()) <= 2 && Math.abs(player.getBlockZ() - at.getZ()) <= 2 && Math.abs(player.getY() - at.getY()) < 2.5;
                long in = memory.counter("in_house");
                if (inside || in >= 6) in = memory.addCounter("in_house", 1);
                if (in == 6) {
                    Haunt.hush(player, 160);
                    for (int side = -2; side <= 2; side += 4) {
                        BlockPos torch = at.offset(side, 0, 2);
                        if (!level.getBlockState(torch).is(Blocks.TORCH)) continue;
                        level.setBlock(torch, Blocks.AIR.defaultBlockState(), 3);
                        Fx.soundTo(player, Vec3.atCenterOf(torch), ModSounds.TORCH_OUT, SoundSource.BLOCKS, 1.0f, 0.9f);
                    }
                }
                if (in == 8) Fx.soundTo(player, Vec3.atCenterOf(at).add(0, 4, 0), ModSounds.CREAK, SoundSource.HOSTILE, 1.1f, 0.9f);
                if (in == 11) Herobrine.whisper(player, "i have been inside");
                if (in >= 14) finish(level, memory, id, player);
            }
            case "pyramid" -> {
                if (t == 8 || t == 9 || t == 10) Fx.soundTo(player, Vec3.atCenterOf(at).add(0, 1, 0), ModSounds.KNOCK, SoundSource.HOSTILE, 1.1f, 0.6f);
                if (t == 12 && steve != null) SteveVoice.steve(steve, "There's nothing in there. There was never anything in there. So who's knocking?");
                if (t == 17) Herobrine.whisper(player, "one of these walls is hollow");
                if (t >= 20) finish(level, memory, id, player);
            }
            case "zero" -> {
                if (t == 6) Fx.soundTo(player, Vec3.atCenterOf(at), ModSounds.SEED, SoundSource.AMBIENT, 0.8f, 0.8f);
                if (t == 9) Herobrine.whisper(player, "it always points to where i started");
                if (t >= 13) finish(level, memory, id, player);
            }
            default -> {
                if (t == 5) Fx.soundTo(player, Vec3.atCenterOf(at).add(0, 8, 0), Omens.holder(SoundEvents.AMETHYST_BLOCK_CHIME), SoundSource.AMBIENT, 1.4f, 0.5f);
                if (t == 6) dev.dread.api.Dread.sky(player, 160, Vec3.atCenterOf(at));
                if (t == 9) Herobrine.whisper(player, "what is left when something is removed");
                if (t >= 14) finish(level, memory, id, player);
            }
        }
        if (!done(memory, id)) Order.hold(level, 100);
    }

    private static void finish(ServerLevel level, SteveMemory memory, String id, ServerPlayer player) {
        if (!memory.setFlag("done_" + id)) return;
        StoryLog.beat(level.getServer(), player, "relic_" + id);
    }

    /** It has been found, and what belongs to it has happened. */
    static boolean done(SteveMemory memory, String id) {
        return memory.flag("done_" + id);
    }

    /** Found, and then left alone: it stays what it is. */
    static void leave(SteveMemory memory, String id) {
        memory.setFlag("done_" + id);
    }

    /** Puts one into the world, or, if nobody found it where it was, somewhere nearer. */
    static boolean put(ServerLevel level, SteveMemory memory, String id, boolean nearer) {
        String key = "relic_" + id;
        BlockPos[] at = {null};
        BlockPos before = position(memory, id);
        if (memory.flag(key) && !nearer) return true;
        Runnable place = () -> at[0] = place(level, id, nearer);
        // Where it stood is as it was, before it stands anywhere else.
        if (nearer) {
            if (id.equals("tree")) return false; // leaves don't grow back over night
            BlockPos spot = spot(level, id, true);
            if (spot == null) return false;
            Ground.putBack(level, key);
            place = () -> at[0] = build(level, id, spot);
        }
        Ground.cover(level, key, place);
        if (at[0] == null) {
            Ground.forget(level, key);
            return false;
        }
        LeftBehind.LOGGER.info("Relic {} at {}{}", id, at[0].toShortString(), nearer ? ", before at " + before.toShortString() : "");
        remember(memory, id, at[0]);
        return true;
    }

    /** By a command: here, now, and as if it had never happened. */
    public static @Nullable BlockPos byHand(ServerLevel level, SteveMemory memory, String id) {
        BlockPos at = place(level, id);
        if (at == null) return null;
        memory.clearFlag("done_" + id);
        memory.clearFlag("found_" + id);
        memory.setCounter("here_" + id, 0);
        memory.setCounter("in_" + id, 0);
        remember(memory, id, at);
        Order.built(level, memory, id);
        return at;
    }

    private static void remember(SteveMemory memory, String id, BlockPos at) {
        String key = "relic_" + id;
        memory.setFlag(key);
        memory.setCounter(key + "_x", at.getX());
        memory.setCounter(key + "_y", at.getY());
        memory.setCounter(key + "_z", at.getZ());
    }

    static BlockPos position(SteveMemory memory, String id) {
        String key = "relic_" + id;
        return new BlockPos((int) memory.counter(key + "_x"), (int) memory.counter(key + "_y"), (int) memory.counter(key + "_z"));
    }

    public static @Nullable BlockPos place(ServerLevel level, String id) {
        return place(level, id, false);
    }

    private static @Nullable BlockPos place(ServerLevel level, String id, boolean nearer) {
        ServerPlayer player = StoryDirector.randomPlayer(level);
        if (player == null) return null;
        if (id.equals("tree")) return stripTree(level, player);
        BlockPos at = spot(level, id, nearer);
        return at == null ? null : build(level, id, at);
    }

    /** Somewhere for it to stand. */
    private static @Nullable BlockPos spot(ServerLevel level, String id, boolean nearer) {
        ServerPlayer player = StoryDirector.randomPlayer(level);
        if (player == null) return null;
        BlockPos from = player.blockPosition();
        return switch (id) {
            case "house" -> flatGround(level, from, nearer ? 36 : 44, nearer ? 56 : 80, 3);
            case "pyramid" -> flatGround(level, from, nearer ? 38 : 56, nearer ? 60 : 96, 4);
            case "zero" -> {
                if (from.distSqr(new BlockPos(0, player.getBlockY(), 0)) > 72 * 72 || !level.hasChunkAt(BlockPos.ZERO)) yield null;
                yield new BlockPos(0, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, 0, 0), 0);
            }
            case "pillar" -> flatGround(level, from, nearer ? 33 : 40, nearer ? 50 : 72, 1);
            default -> null;
        };
    }

    private static BlockPos build(ServerLevel level, String id, BlockPos at) {
        switch (id) {
            case "house" -> buildHouse(level, at);
            case "pyramid" -> buildPyramid(level, at);
            case "zero" -> buildZero(level, at);
            default -> buildPillar(level, at);
        }
        return at;
    }

    /** Finds natural, dry, fairly level ground away from players, beds, his house, builds and the other places. */
    public static @Nullable BlockPos flatGround(ServerLevel level, BlockPos center, int min, int max, int radius) {
        for (int attempt = 0; attempt < 14; attempt++) {
            BlockPos pos = StoryDirector.surfaceNear(level, center, min, max);
            // Out in the open if there is any open ground: under the trees you'd walk past it.
            if (pos == null || attempt < 9 && !open(level, pos, radius + 2)) continue;
            BlockState ground = level.getBlockState(pos.below());
            if (!(ground.is(BlockTags.DIRT) || ground.is(BlockTags.SAND) || ground.is(BlockTags.BASE_STONE_OVERWORLD) || ground.is(Blocks.GRASS_BLOCK)
                    || ground.is(Blocks.SNOW_BLOCK) || ground.is(Blocks.GRAVEL))) continue;
            boolean ok = true;
            for (int dx = -radius; dx <= radius && ok; dx += radius) {
                for (int dz = -radius; dz <= radius && ok; dz += radius) {
                    int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, pos.getX() + dx, pos.getZ() + dz);
                    if (Math.abs(y - pos.getY()) > 2 || !level.getBlockState(new BlockPos(pos.getX() + dx, y - 1, pos.getZ() + dz)).getFluidState().isEmpty()) ok = false;
                }
            }
            for (ServerPlayer player : level.players()) {
                if (player.blockPosition().distSqr(pos) < 32 * 32) ok = false;
                BlockPos home = StoryDirector.homeOf(player, level);
                if (home != null && home.distSqr(pos) < 40 * 40) ok = false;
            }
            // Never on top of something somebody built, or on top of another one of these.
            if (ok && Places.nearOther(SteveMemory.get(level.getServer()), pos, 40)) ok = false;
            if (ok && Places.builtNear(level, pos, radius + 6)) ok = false;
            if (ok) return pos;
        }
        return null;
    }

    /** Hardly any trees standing on it, or over it. */
    private static boolean open(ServerLevel level, BlockPos pos, int radius) {
        int covered = 0;
        for (int dx = -radius; dx <= radius; dx += 2) {
            for (int dz = -radius; dz <= radius; dz += 2) {
                int x = pos.getX() + dx;
                int z = pos.getZ() + dz;
                if (level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z) > level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z)
                        && ++covered > 3) return false;
            }
        }
        return true;
    }

    private static void set(ServerLevel level, BlockPos pos, BlockState state) {
        Ground.set(level, pos, state);
    }

    /** The Indev starting house: planks, mossy cobblestone, two torches, a chest. Seven by seven. */
    private static void buildHouse(ServerLevel level, BlockPos at) {
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                boolean wall = Math.abs(dx) == 3 || Math.abs(dz) == 3;
                set(level, at.offset(dx, -1, dz), Blocks.MOSSY_COBBLESTONE.defaultBlockState());
                // Something to stand on, if the ground falls away underneath.
                for (int dy = -2; dy >= -4; dy--) {
                    BlockPos under = at.offset(dx, dy, dz);
                    if (level.getBlockState(under).canBeReplaced()) set(level, under, Blocks.COBBLESTONE.defaultBlockState());
                }
                for (int dy = 0; dy < 3; dy++) {
                    set(level, at.offset(dx, dy, dz), wall ? Blocks.OAK_PLANKS.defaultBlockState() : Blocks.AIR.defaultBlockState());
                }
                set(level, at.offset(dx, 3, dz), Blocks.OAK_PLANKS.defaultBlockState());
            }
        }
        // The doorway. There was never a door.
        set(level, at.offset(0, 0, -3), Blocks.AIR.defaultBlockState());
        set(level, at.offset(0, 1, -3), Blocks.AIR.defaultBlockState());
        set(level, at.offset(-2, 0, 2), Blocks.TORCH.defaultBlockState());
        set(level, at.offset(2, 0, 2), Blocks.TORCH.defaultBlockState());
        BlockPos chestPos = at.offset(0, 0, 2);
        set(level, chestPos, Blocks.CHEST.defaultBlockState());
        if (level.getBlockEntity(chestPos) instanceof ChestBlockEntity chest) {
            chest.setItem(4, Journal.tornPage("page_4"));
            chest.setItem(10, new ItemStack(Items.OAK_PLANKS, 16));
            chest.setItem(11, new ItemStack(Items.TORCH, 8));
            chest.setItem(12, new ItemStack(Items.BREAD, 3));
            chest.setItem(13, Remnant.rose());
            chest.setItem(14, new ItemStack(Items.WOODEN_PICKAXE));
            chest.setItem(15, new ItemStack(Items.PAPER, 4));
            chest.setItem(16, new ItemStack(Items.BRICKS, 8));
        }
    }

    /** Brick, solid all the way through. The old ones were bigger than mountains. This is what is left of the idea. */
    private static void buildPyramid(ServerLevel level, BlockPos at) {
        for (int layer = 0; layer < 5; layer++) {
            int r = 4 - layer;
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    set(level, at.offset(dx, layer, dz), Blocks.BRICKS.defaultBlockState());
                    if (layer == 0) {
                        for (int dy = -1; dy >= -3; dy--) {
                            BlockPos under = at.offset(dx, dy, dz);
                            if (level.getBlockState(under).canBeReplaced()) set(level, under, Blocks.BRICKS.defaultBlockState());
                        }
                    }
                }
            }
        }
    }

    /** Obsidian walls used to run out from zero in every direction. Four short arms are still here. */
    private static void buildZero(ServerLevel level, BlockPos at) {
        for (int i = -4; i <= 4; i++) {
            for (BlockPos column : new BlockPos[]{new BlockPos(i, 0, 0), new BlockPos(0, 0, i)}) {
                int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column.getX(), column.getZ());
                int height = Math.abs(i) <= 1 ? 3 : Math.abs(i) <= 3 ? 2 : 1;
                for (int dy = -1; dy < height; dy++) set(level, new BlockPos(column.getX(), y + dy, column.getZ()), Blocks.OBSIDIAN.defaultBlockState());
            }
        }
        BlockPos chestPos = new BlockPos(1, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, 1, 1), 1);
        set(level, chestPos, Blocks.CHEST.defaultBlockState());
        if (level.getBlockEntity(chestPos) instanceof ChestBlockEntity chest) chest.setItem(13, Journal.tornPage("page_7"));
    }

    /** A pillar of glass. They used to mark the way to somewhere else. */
    private static void buildPillar(ServerLevel level, BlockPos at) {
        for (int dy = 0; dy < 14; dy++) set(level, at.above(dy), Blocks.GLASS.defaultBlockState());
        BlockPos chestPos = at.north();
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, chestPos.getX(), chestPos.getZ());
        chestPos = new BlockPos(chestPos.getX(), y, chestPos.getZ());
        set(level, chestPos, Blocks.CHEST.defaultBlockState());
        if (level.getBlockEntity(chestPos) instanceof ChestBlockEntity chest) chest.setItem(13, Journal.tornPage("page_8"));
    }

    /** A tree with every leaf taken off, and one word at the bottom of it. */
    private static @Nullable BlockPos stripTree(ServerLevel level, ServerPlayer player) {
        RandomSource random = level.getRandom();
        for (int attempt = 0; attempt < 24; attempt++) {
            double angle = random.nextDouble() * Math.PI * 2;
            int dist = 18 + random.nextInt(22);
            int x = player.getBlockX() + (int) (Math.cos(angle) * dist);
            int z = player.getBlockZ() + (int) (Math.sin(angle) * dist);
            if (!level.hasChunkAt(new BlockPos(x, 0, z))) continue;
            int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
            if (!level.getBlockState(new BlockPos(x, top - 1, z)).is(BlockTags.LEAVES)) continue;
            BlockPos crown = new BlockPos(x, top - 2, z);
            BlockPos trunk = null;
            for (BlockPos pos : BlockPos.betweenClosed(crown.offset(-3, -6, -3), crown.offset(3, 1, 3))) {
                if (level.getBlockState(pos).is(BlockTags.LOGS) && (trunk == null || pos.getY() < trunk.getY())) trunk = pos.immutable();
            }
            if (trunk == null) continue;
            // Down to where it comes out of the ground. A giant (or a branch in the air) isn't one for him.
            while (level.getBlockState(trunk.below()).is(BlockTags.LOGS)) trunk = trunk.below();
            if (crown.getY() - trunk.getY() > 12 || level.getBlockState(trunk.below()).canBeReplaced()) continue;
            BlockPos signPos = null;
            for (Direction side : Direction.Plane.HORIZONTAL.shuffledCopy(random)) {
                BlockPos beside = trunk.relative(side);
                BlockPos spot = new BlockPos(beside.getX(), Places.groundY(level, beside.getX(), beside.getZ()), beside.getZ());
                if (Math.abs(spot.getY() - trunk.getY()) <= 1 && level.getBlockState(spot).canBeReplaced() && level.getFluidState(spot).isEmpty()
                        && level.getBlockState(spot.below()).isSolid() && !level.getBlockState(spot.below()).is(BlockTags.LOGS)) signPos = spot;
            }
            if (signPos == null) continue;
            for (BlockPos pos : BlockPos.betweenClosed(trunk.offset(-4, 0, -4), trunk.offset(4, crown.getY() - trunk.getY() + 3, 4))) {
                if (level.getBlockState(pos).is(BlockTags.LEAVES)) set(level, pos, Blocks.AIR.defaultBlockState());
            }
            if (placeSign(level, signPos, "stop")) return signPos;
        }
        return null;
    }

    static boolean placeSign(ServerLevel level, BlockPos pos, String word) {
        if (!level.getBlockState(pos).canBeReplaced() || !level.getBlockState(pos.below()).isSolid()) return false;
        set(level, pos, Blocks.OAK_SIGN.defaultBlockState());
        if (level.getBlockEntity(pos) instanceof SignBlockEntity sign) {
            sign.updateText(text -> withLine(text, word), SignTextSlot.FRONT);
            sign.updateText(text -> withLine(text, word), SignTextSlot.BACK);
            sign.setWaxed(true);
        }
        return true;
    }

    private static SignText withLine(SignText text, String word) {
        return text.asMutable().setLine(1, Component.literal(word)).asImmutable();
    }

    /** Something Herobrine leaves where he was standing. */
    public static void leaveMark(ServerLevel level, BlockPos pos) {
        if (!StoryDirector.griefingAllowed(level)) return;
        SteveMemory memory = SteveMemory.get(level.getServer());
        if (memory.flag("mark_pending")) return;
        if (!level.getBlockState(pos).canBeReplaced() || !level.getBlockState(pos.below()).isSolid()) return;
        boolean sign = !memory.journal.contains("page_5") && level.getRandom().nextBoolean();
        if (sign) {
            if (!placeSign(level, pos, "stop")) return;
            memory.setFlag("mark_is_sign");
        } else {
            level.setBlock(pos, Blocks.REDSTONE_TORCH.defaultBlockState(), 3);
            memory.clearFlag("mark_is_sign");
        }
        memory.setFlag("mark_pending");
        memory.setCounter("relic_mark_x", pos.getX());
        memory.setCounter("relic_mark_y", pos.getY());
        memory.setCounter("relic_mark_z", pos.getZ());
    }
}
