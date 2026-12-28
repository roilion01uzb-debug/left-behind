package dev.leftbehind.entity;

import dev.leftbehind.memory.SteveMemory;
import dev.leftbehind.story.Journal;
import dev.leftbehind.story.Reactions;
import dev.leftbehind.story.SteveVoice;
import dev.leftbehind.story.StoryDirector;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.WallTorchBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Steve builds, like a player: he finds flat ground near you, gets the wood or stone it needs (chopping, digging,
 * making planks), clears the spot, and puts it up block by block. Walls with log corners, windows, a roof, a door,
 * torches inside. A "base" is a proper little house; a "shelter" is the dirt hut you make on your first night.
 *
 * <p>He builds with what you build with, when he can get it.
 */
public final class SteveBuild {
    private final OriginalSteve steve;
    private final SteveWork work;
    private @Nullable Plan plan;
    private long noMaterialSaid;

    /** One block of the build: what goes where. Air means "clear this". */
    record Spot(BlockPos pos, BlockState state) {}

    static final class Plan {
        final String kind;
        final BlockPos origin;
        final Direction front;
        final UUID owner;
        final Block wall;
        final List<Spot> spots = new ArrayList<>();
        int index;
        int digProgress;
        int stage;
        boolean tidied;
        /** How often he looked for scaffolding: taking the last of it down, he sometimes needs another block to stand on. */
        int tidyRounds;
        boolean felled;
        /** How long he has been trying to get within reach of the next block, and the ones he already gave up on once. */
        int waiting;
        final java.util.Set<BlockPos> missed = new java.util.HashSet<>();
        /** How often he took his own steps back because he ran out of blocks. */
        int takenBack;

        Plan(String kind, BlockPos origin, Direction front, UUID owner, Block wall) {
            this.kind = kind;
            this.origin = origin;
            this.front = front;
            this.owner = owner;
            this.wall = wall;
        }

        int size() {
            return kind.equals("shelter") ? 5 : 7;
        }

        int height() {
            return kind.equals("shelter") ? 2 : 3;
        }

        BlockPos center() {
            return origin.offset(size() / 2, 0, size() / 2);
        }
    }

    SteveBuild(OriginalSteve steve, SteveWork work) {
        this.steve = steve;
        this.work = work;
    }

    public boolean building() {
        return plan != null || saved != null;
    }

    /** Building something you asked him for, not his own house. */
    public boolean forYou() {
        return building() && !"home".equals(kind());
    }

    /** "Want me to build a shelter?" Waiting for a yes, until then (game time). */
    private long offerUntil;
    private @Nullable UUID offerTo;

    public boolean offered(UUID player, long now) {
        return offerTo != null && offerTo.equals(player) && now < offerUntil;
    }

    public void clearOffer() {
        offerTo = null;
    }

    /** Dusk, and you have nowhere to sleep: he offers to put something up. */
    public void offerShelter(ServerLevel level, ServerPlayer player) {
        if (building() || StoryDirector.homeOf(player, level) != null) return;
        SteveMemory memory = SteveMemory.get(level.getServer());
        if (!memory.cooldown("offer_shelter", level.getGameTime(), 24000 * 2)) return;
        // He already has a house close by: no new hut, you come to his.
        BlockPos his = SteveHome.center(memory);
        if (SteveHome.built(memory) && his != null && his.distSqr(player.blockPosition()) < 64 * 64) {
            SteveVoice.steve(steve, "It's getting dark. Come to my house. It's just over there. There's room for two.");
            steve.goHome(20 * 60 * 4);
            return;
        }
        offerTo = player.getUUID();
        offerUntil = level.getGameTime() + 1200;
        SteveVoice.steve(steve, "It's getting dark and we have nowhere to go. Want me to build a shelter? Just say yes.");
    }

    /** The corner of what he's building now, or null. */
    public @Nullable BlockPos origin() {
        Plan p = plan != null ? plan : saved;
        return p == null ? null : p.origin;
    }

    public @Nullable String kind() {
        return plan == null ? null : plan.kind;
    }

    public void cancel() {
        plan = null;
    }

    /** He's at a building site: he stays there between two blocks, and doesn't walk over to you and back. */
    public boolean onSite() {
        BlockPos o = origin();
        return plan != null && o != null && o.distSqr(steve.blockPosition()) < 40 * 40;
    }

    /** Where he's building, if he is and hasn't been taken away from it. */
    @Nullable BlockPos site() {
        BlockPos o = origin();
        return plan != null && o != null && o.distSqr(steve.blockPosition()) < 64 * 64 ? o : null;
    }

    public String progress() {
        Plan p = plan != null ? plan : saved;
        if (p == null) return "nothing";
        String next = "";
        if (p.index < p.spots.size()) {
            Spot s = p.spots.get(p.index);
            Item need = itemFor(s.state());
            next = ", next " + BuiltInRegistries.BLOCK.getKey(s.state().getBlock()).getPath() + " at " + s.pos().toShortString()
                    + (need == null ? "" : " (has " + work.count(need) + ")");
        }
        return p.kind + " " + (100 * p.index / Math.max(1, p.spots.size())) + "%" + next;
    }

    // ---- starting ----------------------------------------------------------------------------

    /**
     * His own house, near yours. Quiet if there's nowhere flat; he'll try again later. Once he has chosen a spot he
     * always goes back to it: to finish what he started, or to mend what got broken.
     */
    public boolean startHome(ServerLevel level, SteveMemory memory, ServerPlayer player, BlockPos near) {
        BlockPos site = SteveHome.origin(memory);
        if (site != null) {
            if (!level.hasChunkAt(site) || !level.hasChunkAt(site.offset(SteveHome.SIZE - 1, 0, SteveHome.SIZE - 1))) return false;
            Direction front = SteveHome.front(level, memory);
            plan = new Plan("home", site, front, player.getUUID(), wallAt(level, site, memory));
            blueprint(level, plan);
            dev.leftbehind.LeftBehind.LOGGER.info("Steve goes back to his house at {} ({} blocks to do)", site.toShortString(), plan.spots.size());
            if (SteveHome.built(memory)) {
                Reactions.remark(steve, "mend", 5, "Somebody broke my house. ...I'll fix it. It's still mine.",
                        "My house has holes in it. I'm going to mend it.");
            } else {
                Reactions.remark(steve, "back_to_house", 5, "Back to my house. I'm not finished with it.",
                        "I'm going to finish my house. I left it half done.");
            }
            return true;
        }
        Site found = homeSite(level, near);
        BlockPos origin = found == null ? null : found.origin();
        dev.leftbehind.LeftBehind.LOGGER.info("Steve looks for a place for his own house near {}: {}", near.toShortString(),
                found == null ? "nowhere he can level" : origin.toShortString() + (found.work() == 0 ? "" : ", on a slope, " + found.work() + " blocks to level") + (found.trees() == 0 ? "" : ", " + found.trees() + " trees to fell"));
        if (found == null) return false;
        Direction front = found.front();
        plan = new Plan("home", origin, front, player.getUUID(), wallBlock(memory, "home"));
        blueprint(level, plan);
        SteveHome.remember(memory, origin, front);
        if (found.work() > 0) {
            SteveVoice.steve(steve, "I want a house of my own. There's no flat ground here, so I'll make some.");
        } else {
            SteveVoice.steve(steve, steve.getRandom(), "I'm going to build a house. My own. Near yours, if that's okay.",
                    "I want a place of my own. Just a small one. Next to yours.");
        }
        return true;
    }

    /** Where his own house would go: flat ground near a spot if there is any, or a slope he can level. */
    public @Nullable Site homeSite(ServerLevel level, BlockPos near) {
        for (int r = 8; r <= 22; r += 2) {
            for (int k = 0; k < 12; k++) {
                double angle = k * Math.PI / 6 + r;
                int cx = (int) Math.floor(near.getX() + Math.cos(angle) * r);
                int cz = (int) Math.floor(near.getZ() + Math.sin(angle) * r);
                BlockPos origin = fits(level, cx - 3, cz - 3, 7, 3);
                if (origin != null) return new Site(origin, front(level, origin, 7, facing(origin.offset(3, 0, 3), near)), 0, 0);
            }
        }
        // Nothing flat: he does what you'd do on a hill, and makes it flat.
        return slope(level, near, 7, 3, 9, 34);
    }

    /** The side of a house that looks at a spot. */
    private static Direction facing(BlockPos center, BlockPos at) {
        Direction front = Direction.getApproximateNearest(at.getX() - center.getX(), 0, at.getZ() - center.getZ());
        return front.getAxis().isHorizontal() ? front : Direction.SOUTH;
    }

    /** Someone asked him to build. Returns false if there's nowhere to build here (he says so). */
    public boolean start(ServerLevel level, SteveMemory memory, ServerPlayer player, String kind) {
        int size = kind.equals("base") ? 7 : 5;
        int height = kind.equals("base") ? 3 : 2;
        BlockPos origin = site(level, player, size, height);
        Site slope = origin == null ? slope(level, player.blockPosition(), size, height, size / 2 + 2, 18) : null;
        if (slope != null) origin = slope.origin();
        dev.leftbehind.LeftBehind.LOGGER.info("Steve, asked to build a {}: {}", kind, origin == null ? "no flat ground near " + player.blockPosition().toShortString() : "at " + origin.toShortString());
        if (origin == null) {
            SteveVoice.steve(steve, "There's no flat ground here. Show me somewhere flatter?");
            return false;
        }
        BlockPos center = origin.offset(size / 2, 0, size / 2);
        Direction front = slope != null ? slope.front() : front(level, origin, size, facing(center, player.blockPosition()));
        Block wall = wallBlock(memory, kind);
        plan = new Plan(kind, origin, front, player.getUUID(), wall);
        blueprint(level, plan);
        work.cancel();
        if (slope != null && slope.work() > 0) {
            SteveVoice.steve(steve, "It's not flat here. Give me a minute. I'll make it flat.");
        } else if (kind.equals("base")) {
            SteveVoice.steve(steve, steve.getRandom(), "A real base. Yes. Here's good, it's flat. I'll need a lot of wood.",
                    "A proper house. Alright. Walls first, then the roof. Let's start.");
        } else {
            SteveVoice.steve(steve, "A shelter. Quick, before dark. Dirt is fine. Dirt is enough.");
        }
        if (wall != Blocks.DIRT && memory.habit("builds_with:" + BuiltInRegistries.BLOCK.getKey(wall)) > 0) {
            Reactions.work(steve, "build_match", "I'll use the same blocks you build with. So it matches.");
        }
        memory.observe("asked_build");
        return true;
    }

    /** The blocks you build with most, if he can get them himself. Otherwise planks (or dirt for a quick shelter). */
    private Block wallBlock(SteveMemory memory, String kind) {
        if (kind.equals("shelter")) return work.count(Items.COBBLESTONE) >= 40 ? Blocks.COBBLESTONE : Blocks.DIRT;
        String best = null;
        int bestCount = 0;
        for (String key : memory.habitKeys()) {
            if (!key.startsWith("builds_with:")) continue;
            int n = memory.habit(key);
            if (n > bestCount) {
                bestCount = n;
                best = key.substring("builds_with:".length());
            }
        }
        if (best != null) {
            Identifier id = Identifier.tryParse(best);
            Block block = id == null ? Blocks.AIR : BuiltInRegistries.BLOCK.getValue(id);
            Item item = block.asItem();
            if (block != Blocks.AIR && item != Items.AIR && (work.count(item) >= 60 || block.defaultBlockState().is(BlockTags.PLANKS)
                    || block == Blocks.COBBLESTONE || block == Blocks.STONE_BRICKS && work.count(item) > 0)) {
                return block;
            }
        }
        if (work.count(Items.COBBLESTONE) >= 70) return Blocks.COBBLESTONE;
        Item planks = work.planksType();
        return planks instanceof BlockItem bi ? bi.getBlock() : Blocks.OAK_PLANKS;
    }

    /** Flat, dry ground near the player with nothing built on it. Returns the corner, at floor height. */
    private @Nullable BlockPos site(ServerLevel level, ServerPlayer player, int size, int height) {
        Vec3 look = player.getLookAngle().multiply(1, 0, 1);
        double baseAngle = look.lengthSqr() < 0.01 ? 0 : Math.atan2(look.z, look.x);
        BlockPos best = null;
        for (int r = size / 2 + 2; r <= 12 && best == null; r += 2) {
            for (int k = 0; k < 12 && best == null; k++) {
                double angle = baseAngle + (k % 2 == 0 ? 1 : -1) * (k / 2) * Math.PI / 6;
                int cx = (int) Math.floor(player.getX() + Math.cos(angle) * r);
                int cz = (int) Math.floor(player.getZ() + Math.sin(angle) * r);
                best = fits(level, cx - size / 2, cz - size / 2, size, height);
            }
        }
        return best;
    }

    private @Nullable BlockPos fits(ServerLevel level, int x0, int z0, int size, int height) {
        int min = Integer.MAX_VALUE;
        int max = Integer.MIN_VALUE;
        for (int dx = 0; dx < size; dx++) {
            for (int dz = 0; dz < size; dz++) {
                if (!level.hasChunkAt(new BlockPos(x0 + dx, 0, z0 + dz))) return null;
                int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x0 + dx, z0 + dz);
                BlockState ground = level.getBlockState(new BlockPos(x0 + dx, y - 1, z0 + dz));
                // Real ground only: no treetop, no mushroom cap (flat, and exactly as big as his house), no roof or field of yours.
                if (!ground.getFluidState().isEmpty() || ground.is(BlockTags.LEAVES) || !SteveWork.diggable(ground)) return null;
                min = Math.min(min, y);
                max = Math.max(max, y);
            }
        }
        if (max - min > 1) return null;
        BlockPos origin = new BlockPos(x0, max, z0);
        for (BlockPos p : BlockPos.betweenClosed(origin, origin.offset(size - 1, height + 1, size - 1))) {
            BlockState st = level.getBlockState(p);
            if (st.isAir() || st.canBeReplaced()) continue;
            if (!SteveWork.diggable(st) || st.is(BlockTags.LOGS) || st.is(BlockTags.LEAVES)) return null;
        }
        // Not on top of anyone's home.
        for (ServerPlayer p : level.players()) {
            BlockPos home = StoryDirector.homeOf(p, level);
            if (home != null && home.distSqr(origin) < 9 * 9) return null;
        }
        return origin;
    }

    /** A spot on a slope: the corner at floor height, the side the door goes on, and how much there is to dig and fill. */
    public record Site(BlockPos origin, Direction front, int work, int trees) {}

    /** The most a slope may rise or drop across the house: higher than that and he'd be building a cellar. */
    private static final int STEEP = 3;

    /**
     * Where he can level the ground with the least work: he digs into the high side and puts a foundation under the low
     * side. The door always goes where you can walk up to it. Null if it's all cliffs, water, trees or somebody's place.
     */
    private @Nullable Site slope(ServerLevel level, BlockPos near, int size, int height, int from, int to) {
        Site best = null;
        double bestCost = Double.MAX_VALUE;
        int[][] top = new int[size + 4][size + 4];
        for (int r = from; r <= to; r += 2) {
            for (int k = 0; k < 16; k++) {
                double angle = k * Math.PI / 8 + r;
                int x0 = (int) Math.floor(near.getX() + Math.cos(angle) * r) - size / 2;
                int z0 = (int) Math.floor(near.getZ() + Math.sin(angle) * r) - size / 2;
                int trees = ground(level, x0, z0, size, top);
                if (trees < 0 || trees > 4) continue;
                int min = Integer.MAX_VALUE;
                int max = Integer.MIN_VALUE;
                for (int dx = 0; dx < size; dx++) for (int dz = 0; dz < size; dz++) {
                    min = Math.min(min, top[dx + 2][dz + 2]);
                    max = Math.max(max, top[dx + 2][dz + 2]);
                }
                // Up or down from yours by more than a staircase: too far out of the way.
                if (max - min > 2 * STEEP || Math.abs((min + max) / 2 - near.getY()) > 12) continue;
                for (int y = Math.max(min, max - STEEP); y <= Math.min(max, min + STEEP); y++) {
                    int dig = 0;
                    int fill = 0;
                    for (int dx = 0; dx < size; dx++) for (int dz = 0; dz < size; dz++) {
                        int h = top[dx + 2][dz + 2];
                        boolean edge = dx == 0 || dx == size - 1 || dz == 0 || dz == size - 1;
                        if (h > y) dig += h - y;
                        else if (h < y) fill += edge ? y - h : 1;
                    }
                    // Stone he has to fetch; dirt he only has to dig. And a long walk is work too.
                    double cost = dig + 2 * fill + 10 * trees + r * 0.7;
                    if (cost >= bestCost || dig + fill > 80) continue;
                    BlockPos origin = new BlockPos(x0, y, z0);
                    Direction front = doorSide(level, origin, top, size, facing(origin.offset(size / 2, 0, size / 2), near));
                    if (front == null || !free(level, origin, size, height)) continue;
                    best = new Site(origin, front, dig + fill, trees);
                    bestCost = cost;
                }
            }
        }
        return best;
    }

    /**
     * The height of the ground under a house and two blocks around it. Returns how many trees stand on the spot, or -1 if
     * there's water, something he can't dig, or nothing loaded.
     */
    private static int ground(ServerLevel level, int x0, int z0, int size, int[][] top) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        int trees = 0;
        for (int dx = -2; dx < size + 2; dx++) {
            for (int dz = -2; dz < size + 2; dz++) {
                if (!level.hasChunkAt(p.set(x0 + dx, 0, z0 + dz))) return -1;
                int y = dev.leftbehind.story.Places.groundY(level, x0 + dx, z0 + dz);
                top[dx + 2][dz + 2] = y;
                if (dx < 0 || dz < 0 || dx >= size || dz >= size) continue;
                BlockState st = level.getBlockState(p.set(x0 + dx, y - 1, z0 + dz));
                if (!st.getFluidState().isEmpty() || !SteveWork.diggable(st)) return -1;
                st = level.getBlockState(p.set(x0 + dx, y, z0 + dz));
                if (!st.getFluidState().isEmpty()) return -1;
                if (st.is(BlockTags.LOGS)) trees++;
            }
        }
        return trees;
    }

    /** A side with level ground in front of the door and a way on from there; the one that looks at you if it can be. */
    private static @Nullable Direction doorSide(ServerLevel level, BlockPos origin, int[][] top, int size, Direction wanted) {
        int y = origin.getY();
        for (Direction d : new Direction[]{wanted, wanted.getClockWise(), wanted.getCounterClockWise(), wanted.getOpposite()}) {
            int m = size / 2 + 2;
            int out = size / 2 + 1;
            int step = top[m + d.getStepX() * out][m + d.getStepZ() * out];
            int next = top[m + d.getStepX() * (out + 1)][m + d.getStepZ() * (out + 1)];
            if (step > y || step < y - 1 || Math.abs(next - step) > 1) continue;
            // And no tree right in front of it.
            BlockPos before = origin.offset(size / 2, 0, size / 2).relative(d, out);
            if (walkable(level, before.atY(step)) && walkable(level, before.relative(d).atY(next))) return d;
        }
        return null;
    }

    private static boolean walkable(ServerLevel level, BlockPos p) {
        return level.getBlockState(p).getCollisionShape(level, p).isEmpty() && level.getBlockState(p.above()).getCollisionShape(level, p.above()).isEmpty();
    }

    /** On flat ground: the side you'd like it on, unless a tree or a drop is in front of that one and not of another. */
    private static Direction front(ServerLevel level, BlockPos origin, int size, Direction wanted) {
        int[][] top = new int[size + 4][size + 4];
        if (ground(level, origin.getX(), origin.getZ(), size, top) < 0) return wanted;
        Direction d = doorSide(level, origin, top, size, wanted);
        return d == null ? wanted : d;
    }

    /** Nothing in the way that he shouldn't dig or chop out, nothing built around it, and not on top of anyone's home. */
    private static boolean free(ServerLevel level, BlockPos origin, int size, int height) {
        for (BlockPos p : BlockPos.betweenClosed(origin, origin.offset(size - 1, height + 1, size - 1))) {
            BlockState st = level.getBlockState(p);
            if (st.isAir() || st.canBeReplaced() || st.is(BlockTags.LEAVES)) continue;
            if (st.is(BlockTags.LOGS) ? !SteveWork.naturalLog(level, p, st) : !SteveWork.diggable(st)) return false;
        }
        for (ServerPlayer p : level.players()) {
            BlockPos home = StoryDirector.homeOf(p, level);
            if (home != null && home.distSqr(origin) < 9 * 9) return false;
        }
        return !dev.leftbehind.story.Places.builtNear(level, origin.offset(size / 2, 0, size / 2), size / 2 + 2);
    }

    private void blueprint(ServerLevel level, Plan p) {
        int s = p.size();
        int h = p.height();
        BlockPos o = p.origin;
        boolean base = !p.kind.equals("shelter");
        BlockState foundation = (p.wall == Blocks.DIRT ? Blocks.DIRT : Blocks.COBBLESTONE).defaultBlockState();
        BlockState wall = p.wall.defaultBlockState();
        Block logBlock = logFor(p.wall);
        BlockState roof = base ? planksFor(p.wall).defaultBlockState() : wall;
        int m = s / 2;
        // Where the door goes, on the side facing you.
        int doorX = switch (p.front) {
            case WEST -> 0;
            case EAST -> s - 1;
            default -> m;
        };
        int doorZ = switch (p.front) {
            case NORTH -> 0;
            case SOUTH -> s - 1;
            default -> m;
        };
        // Ground first: fill the dips. On a slope the outside goes all the way down to the ground, or it would hang in the air.
        List<Spot> floor = new ArrayList<>();
        for (int dx = 0; dx < s; dx++) {
            for (int dz = 0; dz < s; dz++) {
                BlockPos under = o.offset(dx, -1, dz);
                if (level.getBlockState(under).isFaceSturdy(level, under, Direction.UP)) continue;
                boolean edge = dx == 0 || dx == s - 1 || dz == 0 || dz == s - 1;
                if (!edge) {
                    floor.add(new Spot(under, foundation));
                    continue;
                }
                int deep = 1;
                while (deep < STEEP && !level.getBlockState(under.below(deep)).isFaceSturdy(level, under.below(deep), Direction.UP)) deep++;
                for (int d = deep - 1; d >= 0; d--) p.spots.add(new Spot(under.below(d), foundation));
            }
        }
        p.spots.addAll(floor);
        int clearAt = p.spots.size();
        // Walls, a layer at a time, with log corners.
        for (int y = 0; y < h; y++) {
            for (int dx = 0; dx < s; dx++) {
                for (int dz = 0; dz < s; dz++) {
                    boolean edge = dx == 0 || dx == s - 1 || dz == 0 || dz == s - 1;
                    if (!edge) continue;
                    BlockPos q = o.offset(dx, y, dz);
                    boolean corner = (dx == 0 || dx == s - 1) && (dz == 0 || dz == s - 1);
                    boolean door = dx == doorX && dz == doorZ && y < 2;
                    boolean window = base && y == 1 && !corner && !door && (dx == m || dz == m);
                    if (door) continue;
                    if (window) {
                        if (work.count(Items.GLASS) >= 3) p.spots.add(new Spot(q, Blocks.GLASS.defaultBlockState()));
                        continue;
                    }
                    BlockState st = corner && base ? logBlock.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.Y) : wall;
                    p.spots.add(new Spot(q, st));
                }
            }
        }
        // The roof, back to front. The corners first, then the rest of the rim: once their neighbours are up, he can't see a
        // side of them any more from inside, and in a hillside he can't always go round.
        for (int turn = 0; turn < 3; turn++) {
            for (int i = 0; i < s; i++) {
                for (int j = 0; j < s; j++) {
                    int dx = p.front == Direction.EAST ? i : p.front == Direction.WEST ? s - 1 - i : j;
                    int dz = p.front == Direction.SOUTH ? i : p.front == Direction.NORTH ? s - 1 - i : j;
                    BlockPos q = o.offset(dx, h, dz);
                    if (roofTurn(p, q) == turn) p.spots.add(new Spot(q, roof));
                }
            }
        }
        // The door, then light inside.
        BlockPos doorPos = o.offset(doorX, 0, doorZ);
        if (base) {
            p.spots.add(new Spot(doorPos, Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING, p.front.getOpposite())
                    .setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER)));
            BlockPos back = doorPos.relative(p.front.getOpposite(), s - 2).above();
            p.spots.add(new Spot(back, Blocks.WALL_TORCH.defaultBlockState().setValue(WallTorchBlock.FACING, p.front)));
            BlockPos overDoor = doorPos.relative(p.front.getOpposite()).above(2);
            if (h >= 3) p.spots.add(new Spot(overDoor, Blocks.WALL_TORCH.defaultBlockState().setValue(WallTorchBlock.FACING, p.front.getOpposite())));
            if (p.kind.equals("home")) {
                // His own: a bed against the back wall, and a chest beside it.
                Direction in = p.front.getOpposite();
                Direction side = in.getClockWise();
                BlockPos foot = doorPos.relative(in, s - 3).relative(side, 1);
                Block bed = bedBlock();
                if (bed != null) {
                    p.spots.add(new Spot(foot, bed.defaultBlockState().setValue(net.minecraft.world.level.block.BedBlock.FACING, in)
                            .setValue(net.minecraft.world.level.block.BedBlock.PART, net.minecraft.world.level.block.state.properties.BedPart.FOOT)));
                }
                p.spots.add(new Spot(doorPos.relative(in, s - 2).relative(side.getOpposite(), 1),
                        Blocks.CHEST.defaultBlockState().setValue(net.minecraft.world.level.block.ChestBlock.FACING, p.front)));
            }
        } else {
            BlockPos inside = o.offset(m, 1, m).relative(p.front.getOpposite(), m - 1);
            p.spots.add(new Spot(inside, Blocks.WALL_TORCH.defaultBlockState().setValue(WallTorchBlock.FACING, p.front)));
        }
        // Then clear what's in the way, before any of it goes up. A wall that's already there stays (going back to a
        // half-built or broken house used to mean tearing it down first), and so do doors, beds, chests and torches.
        // In a house that's already standing, the things inside are somebody's: only plants and the like get cleared.
        java.util.Map<BlockPos, BlockState> wanted = new java.util.HashMap<>();
        int already = 0;
        for (int i = clearAt; i < p.spots.size(); i++) {
            Spot spot = p.spots.get(i);
            wanted.put(spot.pos(), spot.state());
            if (done(level, spot)) already++;
        }
        boolean standing = already > 8;
        List<Spot> clear = new ArrayList<>();
        for (BlockPos q : BlockPos.betweenClosed(o, o.offset(s - 1, h, s - 1))) {
            BlockState now = level.getBlockState(q);
            if (now.isAir()) continue;
            BlockState want = wanted.get(q);
            if (want != null && same(now, want)) continue;
            if (keep(now)) continue;
            if (standing && want == null && !now.canBeReplaced()) continue;
            clear.add(new Spot(q.immutable(), Blocks.AIR.defaultBlockState()));
        }
        // From the top down, like anyone digs into a hill.
        clear.sort(java.util.Comparator.comparingInt((Spot c) -> -c.pos().getY()));
        p.spots.addAll(clearAt, clear);
    }

    /** Things he never knocks out to make room: a door (either half), a bed (either end), a chest, a torch, a table. */
    private static boolean keep(BlockState st) {
        Block b = st.getBlock();
        return b instanceof DoorBlock || b instanceof net.minecraft.world.level.block.BedBlock || b instanceof net.minecraft.world.level.block.ChestBlock
                || b instanceof net.minecraft.world.level.block.TorchBlock || b == Blocks.CRAFTING_TABLE || b == Blocks.FURNACE;
    }

    /** What an existing house is made of, so a repair matches. */
    private Block wallAt(ServerLevel level, BlockPos origin, SteveMemory memory) {
        int m = SteveHome.SIZE / 2;
        for (BlockPos q : new BlockPos[]{origin.offset(1, 0, 0), origin.offset(0, 0, 1), origin.offset(m + 1, 0, 0), origin.offset(1, 2, 0),
                origin.offset(SteveHome.SIZE - 1, 0, 1), origin.offset(1, 0, SteveHome.SIZE - 1)}) {
            BlockState st = level.getBlockState(q);
            if (!st.isAir() && !st.is(BlockTags.LOGS) && !keep(st) && st.isSolid() && st.getBlock().asItem() != Items.AIR) return st.getBlock();
        }
        return wallBlock(memory, "home");
    }

    /** How much of his house still stands, 0 to 1 (walls and roof). 1 if he has none or it isn't loaded. */
    public float homeIntact(ServerLevel level, SteveMemory memory) {
        BlockPos o = SteveHome.origin(memory);
        if (o == null || !SteveHome.built(memory) || !level.hasChunkAt(o) || !level.hasChunkAt(o.offset(SteveHome.SIZE - 1, 0, SteveHome.SIZE - 1))) return 1f;
        Plan check = new Plan("home", o, SteveHome.front(level, memory), steve.getUUID(), wallAt(level, o, memory));
        blueprint(level, check);
        int total = 0;
        int ok = 0;
        for (Spot spot : check.spots) {
            if (spot.state().isAir() || spot.pos().getY() < o.getY() || !spot.state().isSolid()) continue;
            total++;
            if (!level.getBlockState(spot.pos()).isAir()) ok++;
        }
        return total == 0 ? 1f : ok / (float) total;
    }

    /** When {@link #homeIntact} last ran, for {@link SteveGoals}. -1 to look again now. */
    long homeChecked = -1;
    float homeIntactLast = 1f;

    /** The bed he carries, as a block. */
    private @Nullable Block bedBlock() {
        for (int i = 0; i < work.stash.getContainerSize(); i++) {
            ItemStack st = work.stash.getItem(i);
            if (st.is(net.minecraft.tags.ItemTags.BEDS) && st.getItem() instanceof BlockItem bi) {
                return bi.getBlock();
            }
        }
        return null;
    }

    private static Block logFor(Block wall) {
        String id = BuiltInRegistries.BLOCK.getKey(wall).getPath();
        if (id.endsWith("_planks")) {
            Identifier log = Identifier.withDefaultNamespace(id.replace("_planks", "_log"));
            Block b = BuiltInRegistries.BLOCK.getValue(log);
            if (b instanceof RotatedPillarBlock) return b;
        }
        return Blocks.OAK_LOG;
    }

    private Block planksFor(Block wall) {
        if (wall.defaultBlockState().is(BlockTags.PLANKS)) return wall;
        Item planks = work.planksType();
        return planks instanceof BlockItem bi ? bi.getBlock() : Blocks.OAK_PLANKS;
    }

    /** What he has to carry to put this block down (null for clearing). */
    private static @Nullable Item itemFor(BlockState st) {
        if (st.isAir()) return null;
        if (st.is(Blocks.WALL_TORCH)) return Items.TORCH;
        return st.getBlock().asItem();
    }

    private static boolean done(ServerLevel level, Spot s) {
        BlockState now = level.getBlockState(s.pos());
        if (s.state().isAir()) return now.isAir();
        return same(now, s.state());
    }

    /** What's there will do for what he planned: the same block, or the same thing in another wood. */
    private static boolean same(BlockState now, BlockState want) {
        return now.getBlock() == want.getBlock() || now.is(BlockTags.PLANKS) && want.is(BlockTags.PLANKS) || now.is(BlockTags.LOGS) && want.is(BlockTags.LOGS)
                || now.getBlock() instanceof DoorBlock && want.getBlock() instanceof DoorBlock;
    }

    // ---- the work ----------------------------------------------------------------------------

    @Nullable SteveWork.Job next(ServerLevel level, SteveMemory memory, ServerPlayer anchor) {
        if (saved != null && plan == null) {
            blueprint(level, saved);
            plan = saved;
            saved = null;
        }
        Plan p = plan;
        if (p == null) return null;
        ServerPlayer owner = level.getServer().getPlayerList().getPlayer(p.owner);
        if (steve.blockPosition().distSqr(p.origin) > 64 * 64) return null; // you took him somewhere else; it'll wait
        skipDone(level, p);
        if (!p.felled) {
            // Trees on the spot come down first, whole: he needs the wood anyway.
            BlockPos log = tree(level, p);
            if (log != null) return work.fell(log, anchor, (l, q, st) -> over(p, q) && !ownLog(p, q) && SteveWork.naturalLog(l, q, st));
            p.felled = true;
        }
        // Something of his in the doorway (a step he stood on for the roof): out first, or he can't get out for more wood.
        if (p.index < p.spots.size() && !p.spots.get(p.index).state().isAir()) {
            for (int y = 1; y >= 0; y--) {
                BlockPos q = door(p.origin, p.size(), p.front).above(y);
                BlockState st = level.getBlockState(q);
                if (st.isAir() || st.canBeReplaced() || st.getBlock() instanceof DoorBlock || !p.missed.add(q)) continue;
                p.spots.add(p.index, new Spot(q, Blocks.AIR.defaultBlockState()));
            }
        }
        if (p.index >= p.spots.size() && p.tidyRounds < 3) {
            // The house is up. Now what he stood on to reach the roof comes down again.
            p.tidied = true;
            p.tidyRounds++;
            java.util.Set<BlockPos> house = new java.util.HashSet<>();
            for (Spot q : p.spots) if (!q.state().isAir()) house.add(q.pos());
            for (BlockPos q : scaffolding(level, p)) {
                if (!house.contains(q)) p.spots.add(new Spot(q, Blocks.AIR.defaultBlockState()));
            }
            int left = p.spots.size() - p.index;
            if (left > 0) dev.leftbehind.LeftBehind.LOGGER.info("Steve takes his scaffolding down ({} blocks)", left);
        }
        if (p.index >= p.spots.size()) {
            finish(level, memory, p, owner);
            return null;
        }
        Spot s = p.spots.get(p.index);
        Item need = itemFor(s.state());
        if (need != null && work.count(need) == 0) {
            // What he put down to stand on is his too. He takes that back before he looks for more.
            if (p.takenBack < 6 && takeBack(level, p, need)) {
                p.takenBack++;
                return next(level, memory, anchor);
            }
            int total = 0;
            for (int i = p.index; i < p.spots.size(); i++) {
                BlockState st = p.spots.get(i).state();
                if ((itemFor(st) == need || st.is(BlockTags.PLANKS) && s.state().is(BlockTags.PLANKS)) && !done(level, p.spots.get(i))) total++;
            }
            // Out of the wood he planned with: he takes the wood he has. Nobody walks off for oak with a stack of birch on them.
            BlockState other = instead(level, p, s.state());
            if (other != null) {
                p.spots.set(p.index, new Spot(s.pos(), other));
                return next(level, memory, anchor);
            }
            if (s.state().is(BlockTags.PLANKS)) {
                // All the planks he needs in one go, but he keeps the logs for the corners.
                int logs = spareLogs(level, p, need);
                if (logs > 0) return work.planks(need, Math.min(logs, (total + 3) / 4), anchor);
            }
            boolean door = s.state().getBlock() instanceof DoorBlock;
            if (door && noWoodFor()) {
                SteveWork.Job wood = work.obtain(level, memory, anchor, Items.OAK_PLANKS, 8);
                if (wood != null) return wood;
            }
            if (need == Items.GLASS || !worthFetching(need)) {
                // No glass: an open window will do. No coal for torches, no wood for a door: not worth a trip.
                p.spots.remove(p.index);
                return next(level, memory, anchor);
            }
            SteveWork.Job get = work.obtain(level, memory, anchor, need, total);
            if (get == null && s.state().is(BlockTags.PLANKS)) {
                // No more trees: then the logs for the corners go into the walls as well.
                for (Item planks : work.woods()) {
                    if (work.logsFor(planks) == 0 || !(planks instanceof BlockItem bi)) continue;
                    p.spots.set(p.index, new Spot(s.pos(), bi.getBlock().defaultBlockState()));
                    return work.planks(planks, 1, anchor);
                }
            }
            if (get == null && s.state().is(BlockTags.LOGS) && (work.count(p.wall.asItem()) > 0 || work.count(q -> q.is(net.minecraft.tags.ItemTags.PLANKS)) > 0)) {
                // No logs to be had for a corner: the wall blocks will do. Better than a hole.
                p.spots.set(p.index, new Spot(s.pos(), (work.count(p.wall.asItem()) > 0 ? p.wall : planksFor(Blocks.AIR)).defaultBlockState()));
                return next(level, memory, anchor);
            }
            if (get == null && need != Items.DIRT && (s.pos().getY() < p.origin.getY() || p.kind.equals("shelter") && s.state().is(p.wall))) {
                // No stone to be had: a house stands on dirt just as well.
                p.spots.set(p.index, new Spot(s.pos(), Blocks.DIRT.defaultBlockState()));
                return next(level, memory, anchor);
            }
            if (get == null) {
                if (level.getGameTime() - noMaterialSaid > 2400) {
                    noMaterialSaid = level.getGameTime();
                    SteveVoice.steve(steve, need == Items.TORCH ? "I'm out of torches. I need coal for the inside."
                            : steve.getRandom().nextBoolean() ? "There's nothing near enough to build with. Bring me logs and I'll keep going."
                            : "I've run out. Bring me some blocks and I'll finish it.");
                }
                if (need == Items.TORCH || door) p.spots.remove(p.index);
                return null;
            }
            Reactions.work(steve, "build_fetch", "I need more wood. Back in a minute.", "More blocks. Hold on.",
                    "Not enough. I'll get more and come back.");
            return get;
        }
        return work.new Task("build", s.pos(), 1600, (l, m, t) -> step(l, m, t));
    }

    /** Puts his own steps of this kind, all but the one he's standing on, in front of what comes next. False if there are none. */
    private boolean takeBack(ServerLevel level, Plan p, Item need) {
        java.util.Set<BlockPos> house = new java.util.HashSet<>();
        for (Spot q : p.spots) if (!q.state().isAir()) house.add(q.pos());
        int n = 0;
        for (BlockPos q : scaffolding(level, p)) {
            if (house.contains(q) || level.getBlockState(q).getBlock().asItem() != need || q.equals(steve.blockPosition().below())) continue;
            p.spots.add(p.index + n++, new Spot(q, Blocks.AIR.defaultBlockState()));
        }
        return n > 0;
    }

    private List<BlockPos> scaffolding(ServerLevel level, Plan p) {
        return steve.moves().placedIn(level, p.origin.offset(-3, -STEEP, -3), p.origin.offset(p.size() + 2, p.height() + 2, p.size() + 2));
    }

    /** Over the ground the house stands on, up to the top of a tree. */
    private static boolean over(Plan p, BlockPos q) {
        int dx = q.getX() - p.origin.getX();
        int dz = q.getZ() - p.origin.getZ();
        int dy = q.getY() - p.origin.getY();
        return dx >= 0 && dz >= 0 && dx < p.size() && dz < p.size() && dy >= -STEEP && dy < 12;
    }

    /** The lowest log of a tree on the spot that he hasn't tried yet. */
    private static @Nullable BlockPos tree(ServerLevel level, Plan p) {
        for (int y = -STEEP; y < 12; y++) for (int x = 0; x < p.size(); x++) for (int z = 0; z < p.size(); z++) {
            BlockPos q = p.origin.offset(x, y, z);
            BlockState st = level.getBlockState(q);
            if (st.is(BlockTags.LOGS) && !ownLog(p, q) && SteveWork.naturalLog(level, q, st) && p.missed.add(q)) return q;
        }
        return null;
    }

    /** Where the door goes: the middle of the front wall. */
    private static BlockPos door(BlockPos o, int size, Direction front) {
        int m = size / 2;
        return switch (front) {
            case WEST -> o.offset(0, 0, m);
            case EAST -> o.offset(size - 1, 0, m);
            case NORTH -> o.offset(m, 0, 0);
            default -> o.offset(m, 0, size - 1);
        };
    }

    /** The door of what he's building or of his house, and the steps in front of it and behind it, two high. */
    boolean doorway(SteveMemory memory, BlockPos q) {
        Plan p = plan != null ? plan : saved;
        if (p != null && doorway(p.origin, p.size(), p.front, q)) return true;
        BlockPos o = SteveHome.built(memory) ? SteveHome.origin(memory) : null;
        return o != null && steve.level() instanceof ServerLevel level && level.hasChunkAt(o) && doorway(o, SteveHome.SIZE, SteveHome.front(level, memory), q);
    }

    private static boolean doorway(BlockPos o, int size, @Nullable Direction front, BlockPos q) {
        if (front == null) return false;
        BlockPos door = door(o, size, front);
        BlockPos step = door.relative(front);
        // From a block right behind the door he'd hit his head on the way out, and there's no other way.
        BlockPos in = door.relative(front.getOpposite());
        return q.equals(door) || q.equals(door.above()) || q.equals(step) || q.equals(step.above()) || q.equals(in) || q.equals(in.above());
    }

    /** Part of a house of his, finished or not. He doesn't take wood or stone from his own walls. */
    boolean ownHouse(SteveMemory memory, BlockPos q) {
        Plan p = plan != null ? plan : saved;
        // While he's still felling the trees on the spot, a trunk where a wall goes is just a trunk.
        if (p != null && (p == saved || p.felled)) for (Spot spot : p.spots) if (!spot.state().isAir() && spot.pos().equals(q)) return true;
        BlockPos o = SteveHome.built(memory) ? SteveHome.origin(memory) : null;
        if (o == null) return false;
        int dx = q.getX() - o.getX();
        int dy = q.getY() - o.getY();
        int dz = q.getZ() - o.getZ();
        return dx >= 0 && dz >= 0 && dx < SteveHome.SIZE && dz < SteveHome.SIZE && dy >= -STEEP - 1 && dy <= 5;
    }

    /** A log that's part of the house itself. With leaves close by, a corner of it looks just like a tree. */
    private static boolean ownLog(Plan p, BlockPos q) {
        for (Spot spot : p.spots) if (spot.state().is(BlockTags.LOGS) && spot.pos().equals(q)) return true;
        return false;
    }

    /** What he can use instead of a block he has run out of, or null. */
    private @Nullable BlockState instead(ServerLevel level, Plan p, BlockState want) {
        if (!p.kind.equals("shelter")) return otherWood(level, p, want);
        if (want.is(Blocks.DIRT)) return atHand();
        // Out of stone: whatever he has. It only has to last until morning.
        if (!want.is(p.wall) || !(work.buildingBlock() instanceof BlockItem any)) return otherWood(level, p, want);
        return any.getBlock().defaultBlockState();
    }

    /** A shelter is for right now: before he digs for dirt, he uses the blocks he carries. A few stay for a furnace. */
    private @Nullable BlockState atHand() {
        if (work.count(Items.COBBLESTONE) > 8) return Blocks.COBBLESTONE.defaultBlockState();
        if (work.count(Items.COBBLED_DEEPSLATE) > 8) return Blocks.COBBLED_DEEPSLATE.defaultBlockState();
        for (Item planks : work.woods()) if (work.count(planks) > 12 && planks instanceof BlockItem bi) return bi.getBlock().defaultBlockState();
        return null;
    }

    /** The same block in a wood he has, or null if the planned one is fine (or there's nothing else either). */
    private @Nullable BlockState otherWood(ServerLevel level, Plan p, BlockState want) {
        if (want.is(BlockTags.LOGS)) {
            for (int i = 0; i < work.stash.getContainerSize(); i++) {
                ItemStack st = work.stash.getItem(i);
                if (st.is(net.minecraft.tags.ItemTags.LOGS) && st.getItem() instanceof BlockItem bi && bi.getBlock() instanceof RotatedPillarBlock b && b != want.getBlock()) {
                    return b.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.Y);
                }
            }
            return null;
        }
        boolean door = want.getBlock() instanceof DoorBlock;
        if (!door && !want.is(BlockTags.PLANKS)) return null;
        // A door takes six planks. For a wall, one will do.
        int least = door ? 6 : 1;
        Item best = null;
        int most = 0;
        for (Item planks : work.woods()) {
            Block block = door ? doorOf(planks) : planks instanceof BlockItem bi ? bi.getBlock() : null;
            if (block == null) continue;
            int n = work.count(planks) + 4 * (door ? work.logsFor(planks) : spareLogs(level, p, planks)) + (door && work.count(block.asItem()) > 0 ? 64 : 0);
            if (n < least) continue;
            if (door && block == want.getBlock()) return null;
            // Planks he already has come before logs he'd still have to saw.
            if (!door && work.count(planks) > 0) n += 1000;
            if (n > most) {
                most = n;
                best = planks;
            }
        }
        if (best == null || best == want.getBlock().asItem()) return null;
        if (!door) return ((BlockItem) best).getBlock().defaultBlockState();
        return doorOf(best).defaultBlockState().setValue(DoorBlock.FACING, want.getValue(DoorBlock.FACING)).setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER);
    }

    private static @Nullable Block doorOf(Item planks) {
        Identifier id = BuiltInRegistries.ITEM.getKey(planks);
        Block door = BuiltInRegistries.BLOCK.getValue(Identifier.fromNamespaceAndPath(id.getNamespace(), id.getPath().replace("_planks", "_door")));
        return door instanceof DoorBlock ? door : null;
    }

    /** Not six planks of any one wood, not even from logs. */
    private boolean noWoodFor() {
        for (Item planks : work.woods()) if (doorOf(planks) != null && work.count(planks) + 4 * work.logsFor(planks) >= 6) return false;
        return true;
    }

    /** The logs of this wood he can saw up and still have enough for the corners of the house. */
    private int spareLogs(ServerLevel level, Plan p, Item planks) {
        int posts = 0;
        for (int i = p.index; i < p.spots.size(); i++) if (p.spots.get(i).state().is(BlockTags.LOGS) && !done(level, p.spots.get(i))) posts++;
        int all = work.count(st -> st.is(net.minecraft.tags.ItemTags.LOGS));
        return Math.max(0, Math.min(work.logsFor(planks), all - posts));
    }

    /** Torches only get made from what he already carries; nobody walks off to find coal mid-build. */
    private boolean worthFetching(Item need) {
        if (need == Items.TORCH) {
            boolean fuel = work.count(Items.COAL) + work.count(Items.CHARCOAL) > 0;
            return fuel && (work.count(Items.STICK) > 0 || work.count(s -> s.is(net.minecraft.tags.ItemTags.PLANKS)) > 0
                    || work.count(s -> s.is(net.minecraft.tags.ItemTags.LOGS)) > 0);
        }
        return true;
    }

    private void skipDone(ServerLevel level, Plan p) {
        while (p.index < p.spots.size() && done(level, p.spots.get(p.index))) p.index++;
    }

    private boolean step(ServerLevel level, SteveMemory memory, SteveWork.Task t) {
        Plan p = plan;
        if (p == null) return true;
        skipDone(level, p);
        if (p.index >= p.spots.size()) return true;
        Spot s = p.spots.get(p.index);
        if (itemFor(s.state()) != null && work.count(itemFor(s.state())) == 0) {
            // Out of oak with birch in his other hand: he just goes on, he doesn't stop to think about it.
            BlockState other = instead(level, p, s.state());
            if (other == null || work.count(itemFor(other)) == 0) return true;
            s = new Spot(s.pos(), other);
            p.spots.set(p.index, s);
        }
        s = handy(level, p, s);
        Item need = itemFor(s.state());
        t.target(s.pos());
        // Never put a block where he (or you) is standing.
        AABB box = new AABB(s.pos());
        boolean blocked = s.state().isSolid() && (steve.getBoundingBox().intersects(box)
                || !level.getEntitiesOfClass(net.minecraft.world.entity.player.Player.class, box).isEmpty());
        if (blocked) {
            if (t.ticks() % 20 == 19 && comeDown(level, p)) return false;
            if (p.spots.size() - p.index > 1) p.spots.add(p.spots.remove(p.index));
            BlockPos out = p.center().relative(p.front, p.size());
            steve.getNavigation().moveTo(out.getX() + 0.5, out.getY(), out.getZ() + 0.5, 1.0);
            return t.ticks() > 200;
        }
        boolean there = t.hands(s.pos(), 4.2, 1.0);
        // The one spot he can't see from anywhere he can stand (behind his own beam). A hole in the wall would be worse.
        if (!there && p.waiting > 200 && !s.state().isAir() && t.ticks() % 5 == 0 && Vec3.atCenterOf(s.pos()).distanceToSqr(steve.getEyePosition()) < 4.2 * 4.2) {
            dev.leftbehind.LeftBehind.LOGGER.info("Steve works around a corner at {} for his {}", s.pos().toShortString(), p.kind);
            steve.moves().reset();
            there = true;
        }
        if (!there) {
            // Standing on his own step with the roof closed around his head: down first.
            if (p.waiting % 40 == 39 && comeDown(level, p)) {
                p.waiting++;
                return false;
            }
            // No way to get there: he does it last, and if it still can't be done he lets it go, or he'd never be finished.
            if (++p.waiting > (p.tidied ? 200 : 600)) {
                p.waiting = 0;
                p.digProgress = 0;
                p.spots.remove(p.index);
                if (!p.tidied && p.missed.add(s.pos())) p.spots.add(s);
                dev.leftbehind.LeftBehind.LOGGER.info("Steve can't get to {} for his {}", s.pos().toShortString(), p.kind);
                steve.getNavigation().stop();
                return true;
            }
            return false;
        }
        p.waiting = 0;
        steve.getLookControl().setLookAt(Vec3.atCenterOf(s.pos()));
        BlockState now = level.getBlockState(s.pos());
        if (s.state().isAir()) {
            // Clearing: plants go at once, ground takes digging.
            if (now.canBeReplaced()) {
                level.destroyBlock(s.pos(), false, steve);
                p.index++;
                return false;
            }
            if (p.digProgress == 0) steve.setItemSlot(EquipmentSlot.MAINHAND, work.bestTool(now).copyWithCount(1));
            int needed = SteveWork.breakTicks(level, s.pos(), now, work.bestTool(now));
            if (++p.digProgress % 5 == 0) {
                steve.swingArm();
                level.playSound(null, s.pos(), now.getSoundType().getHitSound(), SoundSource.BLOCKS, 0.5f, 0.8f);
            }
            level.destroyBlockProgress(steve.getId() + 11, s.pos(), Math.min(9, p.digProgress * 10 / Math.max(1, needed)));
            if (p.digProgress < needed) return false;
            level.destroyBlockProgress(steve.getId() + 11, s.pos(), -1);
            for (ItemStack drop : Block.getDrops(now, level, s.pos(), level.getBlockEntity(s.pos()), steve, work.bestTool(now))) work.give(drop);
            level.destroyBlock(s.pos(), false, steve);
            p.digProgress = 0;
            p.index++;
            return false;
        }
        if (t.ticks() % 5 != 0) return false;
        if (!now.canBeReplaced()) {
            p.index++;
            return false;
        }
        steve.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(need));
        level.setBlock(s.pos(), s.state(), 3);
        if (s.state().getBlock() instanceof DoorBlock) {
            level.setBlock(s.pos().above(), s.state().setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER), 3);
        }
        if (s.state().getBlock() instanceof net.minecraft.world.level.block.BedBlock) {
            Direction facing = s.state().getValue(net.minecraft.world.level.block.BedBlock.FACING);
            level.setBlock(s.pos().relative(facing), s.state().setValue(net.minecraft.world.level.block.BedBlock.PART,
                    net.minecraft.world.level.block.state.properties.BedPart.HEAD), 3);
            memory.setFlag("steve_bed");
        }
        level.playSound(null, s.pos(), s.state().getSoundType().getPlaceSound(), SoundSource.BLOCKS, 1f, 0.9f);
        steve.swingArm();
        work.take(x -> x.is(need), 1);
        memory.observe("did_build");
        p.index++;
        milestones(p);
        return false;
    }

    /** Which part of the roof is this: 0 a corner, 1 the rim, 2 the middle (or no roof at all, that's 0). */
    private static int roofTurn(Plan p, BlockPos q) {
        if (q.getY() != p.origin.getY() + p.height()) return 0;
        int last = p.size() - 1, dx = q.getX() - p.origin.getX(), dz = q.getZ() - p.origin.getZ();
        boolean x = dx == 0 || dx == last, z = dz == 0 || dz == last;
        return x && z ? 0 : x || z ? 1 : 2;
    }

    /**
     * The next one is out of reach from here, and another one of the same row isn't: that one first, before he walks round.
     * It takes the other one's place in the order.
     */
    private Spot handy(ServerLevel level, Plan p, Spot s) {
        if (p.digProgress > 0 || Reach.touches(level, steve, s.pos(), 4.2)) return s;
        for (int i = p.index + 1; i < Math.min(p.spots.size(), p.index + 24); i++) {
            Spot other = p.spots.get(i);
            if (other.pos().getY() != s.pos().getY() || other.state().isAir() != s.state().isAir() || other.state().isSolid() != s.state().isSolid()) break;
            if (roofTurn(p, other.pos()) > roofTurn(p, s.pos())) continue;
            if (other.state().getBlock() instanceof DoorBlock || done(level, other) || !Reach.touches(level, steve, other.pos(), 4.2)) continue;
            Item item = itemFor(other.state());
            if (item != null && work.count(item) == 0 || other.state().isSolid() && steve.getBoundingBox().intersects(new AABB(other.pos()))) continue;
            p.spots.set(i, s);
            p.spots.set(p.index, other);
            return other;
        }
        return s;
    }

    /**
     * He stood on something to reach the roof, and now the roof is closed around his head: he can't step off to any side.
     * He takes the block out from under himself. False if that isn't what keeps him.
     */
    private boolean comeDown(ServerLevel level, Plan p) {
        BlockPos head = steve.blockPosition().above();
        BlockPos under = steve.blockPosition().below();
        if (!steve.onGround() || under.getY() < p.origin.getY() || !over(p, under)) return false;
        for (Direction d : Direction.Plane.HORIZONTAL) if (SteveNavigation.passable(level, head.relative(d)) && SteveNavigation.passable(level, head.below().relative(d))) return false;
        for (Spot spot : p.spots) if (!spot.state().isAir() && spot.pos().equals(under)) return false;
        BlockState st = level.getBlockState(under);
        if (st.isAir() || st.hasBlockEntity() || st.getDestroySpeed(level, under) < 0) return false;
        for (ItemStack drop : Block.getDrops(st, level, under, null, steve, work.bestTool(st))) work.give(drop);
        level.destroyBlock(under, false, steve);
        steve.swingArm();
        steve.getNavigation().stop();
        return true;
    }

    private void milestones(Plan p) {
        int wallsEnd = 0;
        for (int i = 0; i < p.spots.size(); i++) if (p.spots.get(i).pos().getY() < p.origin.getY() + p.height()) wallsEnd = i;
        if (p.stage == 0 && p.index > p.spots.size() / 4) {
            p.stage = 1;
            Reactions.work(steve, "build_quarter", "It's starting to look like something.", "Look. Walls. Real walls.");
        } else if (p.stage == 1 && p.index > wallsEnd) {
            p.stage = 2;
            Reactions.work(steve, "build_roof", "The walls are up. Now the roof.", "Roof next. A house isn't a house without a roof.");
        }
    }

    private void finish(ServerLevel level, SteveMemory memory, Plan p, @Nullable ServerPlayer owner) {
        plan = null;
        if (p.kind.equals("home")) {
            SteveHome.remember(memory, p.origin, p.front);
            homeChecked = -1;
            if (memory.setFlag("steve_home")) {
                SteveVoice.steve(steve, "My house. I built a house. I think I used to have one. It had a red door.");
                memory.setCounter("home_day", level.getOverworldClockTime() / 24000L + 1);
                dev.leftbehind.story.StoryLog.beat(level.getServer(), null, "steve_home");
            } else {
                Reactions.remark(steve, "mended", 5, "There. Mended. It's still mine.", "Fixed. Nobody's taking this one.");
            }
            memory.addCounter("builds_done", 1);
            memory.setCounter("base_x", p.origin.getX());
            memory.setCounter("base_y", p.origin.getY());
            memory.setCounter("base_z", p.origin.getZ());
            if (owner != null) memory.relationship(owner.getUUID()).addTrust(3f);
            return;
        } else if (p.kind.equals("base")) {
            SteveVoice.steve(steve, steve.getRandom(), "There. A house. Our house. ...your house. I'll stay outside if you want.",
                    "Finished. It has a door. Remember to close it.");
            if (memory.setFlag("steve_built_base")) Journal.unlock(level.getServer(), "note_built");
            dev.leftbehind.story.StoryLog.beat(level.getServer(), null, "built");
        } else {
            SteveVoice.steve(steve, "Done. It's not much. It doesn't have to be much. It just has to have walls.");
        }
        memory.addCounter("builds_done", 1);
        memory.setCounter("base_x", p.origin.getX());
        memory.setCounter("base_y", p.origin.getY());
        memory.setCounter("base_z", p.origin.getZ());
        if (owner != null) memory.relationship(owner.getUUID()).addTrust(3f);
    }

    // ---- saving ------------------------------------------------------------------------------

    void save(ValueOutput output) {
        Plan p = plan != null ? plan : saved;
        if (p == null) return;
        output.putString("build_kind", p.kind);
        output.putLong("build_origin", p.origin.asLong());
        output.putInt("build_front", p.front.get3DDataValue());
        output.putString("build_owner", p.owner.toString());
        output.putString("build_wall", BuiltInRegistries.BLOCK.getKey(p.wall).toString());
    }

    /** A build saved with the world: the plan is drawn again from the ground when he next works. */
    private @Nullable Plan saved;

    void load(ValueInput input) {
        String kind = input.getStringOr("build_kind", "");
        if (kind.isEmpty()) return;
        try {
            BlockPos origin = BlockPos.of(input.getLongOr("build_origin", 0L));
            Direction front = Direction.from3DDataValue(input.getIntOr("build_front", 3));
            UUID owner = UUID.fromString(input.getStringOr("build_owner", ""));
            Identifier wallId = Identifier.tryParse(input.getStringOr("build_wall", "minecraft:oak_planks"));
            Block wall = wallId == null ? Blocks.OAK_PLANKS : BuiltInRegistries.BLOCK.getValue(wallId);
            saved = new Plan(kind, origin, front, owner, wall);
        } catch (IllegalArgumentException e) {
            saved = null;
        }
    }
}
