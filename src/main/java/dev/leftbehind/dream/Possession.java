package dev.leftbehind.dream;

import dev.leftbehind.LeftBehind;
import dev.leftbehind.block.BridgeSupportBlock;
import dev.leftbehind.block.OldMapBlock;
import dev.leftbehind.entity.Herobrine;
import dev.leftbehind.entity.OriginalSteve;
import dev.leftbehind.entity.dream.Witness;
import dev.leftbehind.fx.Fx;
import dev.leftbehind.registry.ModBlocks;
import dev.leftbehind.registry.ModItems;
import dev.leftbehind.registry.ModSounds;
import dev.leftbehind.story.SteveVoice;
import dev.leftbehind.story.StoryDirector;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * What a witness does while he has them, and the one way out that was theirs.
 *
 * <ul>
 *   <li>Rana goes for Steve, slowly, and he can't bring himself to move. She knew the roses, and she'd know the
 *   locket she kept for him: give her either, with him there.</li>
 *   <li>Black Steve goes for the supports of his own bridge. Keep all three standing (his hammer mends them) until
 *   he remembers that he built them to stand. If all three go at once, the far end of the bridge goes with them.</li>
 *   <li>Beast Boy is fast and stays where you can't see him, calling in voices you know. He hates being looked at:
 *   catch him in your eyes, properly, three times.</li>
 *   <li>The Cartographer shuts the hall and redraws the way out. Put his maps back in his own order, left to right,
 *   largest to smallest, faster than he can change them.</li>
 * </ul>
 *
 * Or beat them down until they falter, and hold them with a lead until he lets go. Or don't hold them.
 */
public final class Possession {
    private static final int SUPPORT_HOLD = 600;
    private static final int CATCHES = 3;
    private static final int LOOK_TICKS = 20;

    private static @Nullable Witness current;
    private static @Nullable UUID watcherId;
    private static long startedAt;
    private static int cooldown;
    private static int meleeCooldown;
    private static int falters;
    private static long nextMutter;

    // Black Steve
    private static final List<BlockPos> SUPPORTS = new ArrayList<>();
    private static int intactTicks;
    private static boolean collapsed;
    private static int target = -1;

    // Beast Boy
    private static int catches;
    private static final Map<UUID, Integer> LOOKING = new HashMap<>();
    private static long graceUntil;
    private static long nextMimic;
    private static int mode;
    private static int modeTicks;
    private static @Nullable BlockPos runTo;

    // The Cartographer
    private static final List<BlockPos> MAPS = new ArrayList<>();
    private static final Map<BlockPos, BlockState> SEALED = new HashMap<>();
    private static long nextScramble;
    private static int drawing = -1;

    private Possession() {}

    public static void reset() {
        current = null;
        watcherId = null;
        SUPPORTS.clear();
        LOOKING.clear();
        MAPS.clear();
        SEALED.clear();
        intactTicks = 0;
        collapsed = false;
        target = -1;
        catches = 0;
        falters = 0;
        drawing = -1;
    }

    public static @Nullable Witness witness() {
        return current != null && current.isAlive() ? current : null;
    }

    // ---- the start and the end -------------------------------------------------------------------------

    static void start(ServerLevel dream, Witness w, @Nullable OriginalSteve steve, List<ServerPlayer> inside, long now) {
        reset();
        current = w;
        startedAt = now;
        cooldown = 60;
        meleeCooldown = 40;
        nextMutter = now + 20 * 15;
        switch (w.who()) {
            case BLACK_STEVE -> {
                double i = DreamPlaces.BRIDGE.island();
                double[] ts = {i + 4, i + 12, i + 20};
                int[] ws = {-2, 2, -2};
                for (int k = 0; k < 3; k++) {
                    BlockPos p = Bridge.at(ts[k], ws[k], 1);
                    SUPPORTS.add(p);
                    if (!dream.isLoaded(p)) continue;
                    BlockState s = dream.getBlockState(p);
                    if (!s.is(ModBlocks.BRIDGE_SUPPORT)) {
                        dream.setBlockAndUpdate(p, ModBlocks.BRIDGE_SUPPORT.defaultBlockState()
                                .setValue(HorizontalDirectionalBlock.FACING, Direction.fromYRot(Bridge.yaw())));
                    }
                }
                collapsed = !dream.getBlockState(Bridge.at(i + 24, 0, 0)).is(Blocks.SPRUCE_PLANKS)
                        && !dream.getBlockState(Bridge.at(i + 25, 0, 0)).is(Blocks.SPRUCE_PLANKS);
            }
            case BEAST_BOY -> {
                // Down from the tower in one movement, into the trees.
                Fx.vanishPuff(w);
                relocate(dream, w, 12, 20);
                nextMimic = now + 20 * 10;
                mode = 0;
            }
            case CARTOGRAPHER -> {
                DreamPlaces.Place p = DreamPlaces.HALL;
                int x = p.x(), z = p.z(), g = p.top();
                int[] mx = {x - 4, x - 2, x, x + 2};
                for (int k = 0; k < 4; k++) {
                    BlockPos m = new BlockPos(mx[k], g + 3, z - 4);
                    MAPS.add(m);
                }
                int[] scramble = {2, 0, 3, 1};
                for (int k = 0; k < 4; k++) setMap(dream, k, scramble[k]);
                // The door was never there.
                for (BlockPos d : new BlockPos[]{new BlockPos(x, g + 1, z + 5), new BlockPos(x, g + 2, z + 5)}) {
                    BlockState s = dream.getBlockState(d);
                    if (s.getBlock() instanceof DoorBlock) SEALED.put(d, s);
                }
                for (BlockPos d : SEALED.keySet()) dream.setBlock(d, ModBlocks.SEIZED_LOCK.defaultBlockState(), 2 | 16);
                if (!SEALED.isEmpty()) Fx.sound(dream, Vec3.atCenterOf(SEALED.keySet().iterator().next()), ModSounds.GEAR_FIT, SoundSource.BLOCKS, 1.4f, 0.5f);
                nextScramble = now + 20 * 40;
            }
            default -> { }
        }
    }

    /** It's over, or everybody left. Steve stands up, the doors come back. */
    static void end(ServerLevel dream, @Nullable OriginalSteve steve, boolean settled) {
        if (steve != null) steve.setState(OriginalSteve.STATE_NORMAL);
        unseal(dream);
        if (settled) removeWatcher(dream);
        Witness w = current;
        if (w != null && w.isAlive()) w.setAction(Witness.ACT_NONE);
        current = null;
    }

    private static void unseal(ServerLevel dream) {
        for (Map.Entry<BlockPos, BlockState> e : SEALED.entrySet()) {
            if (dream.getBlockState(e.getKey()).is(ModBlocks.SEIZED_LOCK) || dream.getBlockState(e.getKey()).isAir()) {
                dream.setBlock(e.getKey(), e.getValue(), 2 | 16);
            }
        }
        SEALED.clear();
    }

    /** The light is going: whatever he shut, opens, so nobody is kept from the way out. */
    static void dusk(ServerLevel dream) {
        unseal(dream);
    }

    // ---- him, watching -----------------------------------------------------------------------------------

    static void setWatcher(Herobrine h) {
        watcherId = h.getUUID();
    }

    static boolean isWatcher(Herobrine h) {
        return h.getUUID().equals(watcherId);
    }

    private static void removeWatcher(ServerLevel dream) {
        Herobrine h = StoryDirector.activeHerobrine();
        if (h != null && h.getUUID().equals(watcherId)) {
            Fx.vanishPuff(h);
            h.discard();
            StoryDirector.clearActiveHerobrine();
        }
        watcherId = null;
    }

    /** Beast Boy's cue: there he is, standing where the drawing says. */
    static void watcherAtTheTrees(ServerLevel dream) {
        DreamPlaces.Place p = DreamPlaces.LOOKOUT;
        ServerPlayer near = Witnesses.nearest(dream.players(), p.center(), 64);
        if (near == null) return;
        Herobrine h = StoryDirector.spawnHerobrineWatchingAt(dream, near, new BlockPos(p.x() - 30, p.y(), p.z()));
        if (h != null) {
            h.glimpse(near, 20 * 30);
            setWatcher(h);
        }
    }

    /** Beast Boy's lookout is a long ladder. If Steve hasn't climbed it, he is helped up. */
    static void bringSteveUp(ServerLevel dream, OriginalSteve steve, BlockPos spot) {
        if (Math.abs(steve.getY() - spot.getY()) < 4) return;
        Fx.vanishPuff(steve);
        steve.teleportTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5);
        steve.getNavigation().stop();
    }

    // ---- every tick ----------------------------------------------------------------------------------------

    static void tick(MinecraftServer server, ServerLevel dream, Witness w, @Nullable OriginalSteve steve, List<ServerPlayer> inside, long now) {
        current = w;
        if (cooldown > 0) cooldown--;
        if (meleeCooldown > 0) meleeCooldown--;
        if (w.witnessState() != Witness.POSSESSED) {
            if (steve != null && w.who() == Witnesses.Who.RANA) steve.setState(OriginalSteve.STATE_NORMAL);
            return;
        }
        switch (w.who()) {
            case RANA -> rana(dream, w, steve, inside, now);
            case BLACK_STEVE -> blackSteve(dream, w, inside, now);
            case BEAST_BOY -> beastBoy(dream, w, inside, now);
            case CARTOGRAPHER -> cartographer(dream, w, inside, now);
        }
    }

    // ---- Rana --------------------------------------------------------------------------------------------

    private static void rana(ServerLevel dream, Witness w, @Nullable OriginalSteve steve, List<ServerPlayer> inside, long now) {
        LivingEntity target = steve;
        if (steve != null) {
            boolean close = w.distanceTo(steve) < 10;
            steve.setState(close ? OriginalSteve.STATE_COWER : OriginalSteve.STATE_NORMAL);
            if (close) steve.getLookControl().setLookAt(w, 30, 30);
        } else {
            target = Witnesses.nearest(inside, w.blockPosition(), 32);
        }
        if (target == null) return;
        w.getLookControl().setLookAt(target, 20, 20);
        double d = w.distanceTo(target);
        if (d > 1.8) {
            if (now % 10 == 0) w.getNavigation().moveTo(target, 0.55);
        } else {
            w.getNavigation().stop();
            boolean spare = target == steve && steve.getHealth() <= 8f;
            if (meleeCooldown <= 0 && !spare) {
                w.strike(dream, target, 2f, 0.2);
                meleeCooldown = 40;
            }
        }
        if (now >= nextMutter) {
            Witnesses.say(w, steve, Witnesses.Who.RANA.turns().get(1));
            nextMutter = now + 20 * 18;
        }
    }

    // ---- Black Steve -------------------------------------------------------------------------------------

    private static void blackSteve(ServerLevel dream, Witness w, List<ServerPlayer> inside, long now) {
        ServerPlayer near = Witnesses.nearest(inside, w.blockPosition(), 32);
        if (collapsed) {
            // Nothing left of it to break. Only you.
            if (near == null) return;
            w.getLookControl().setLookAt(near, 30, 30);
            if (w.distanceTo(near) > 2.4) {
                if (now % 10 == 0) w.getNavigation().moveTo(near, 0.9);
            } else if (meleeCooldown <= 0) {
                w.strike(dream, near, 6f, 0.9);
                meleeCooldown = 30;
            }
            return;
        }
        boolean allUp = true;
        int up = 0;
        for (BlockPos p : SUPPORTS) {
            if (broken(dream, p)) allUp = false;
            else up++;
        }
        if (up == 0) {
            collapse(dream);
            return;
        }
        if (allUp) {
            intactTicks++;
            w.setEyes(20 - intactTicks * 14 / SUPPORT_HOLD);
            if (intactTicks % 150 == 0) Fx.sound(dream, Vec3.atCenterOf(SUPPORTS.get(1)), ModSounds.BRIDGE_CREAK, SoundSource.BLOCKS, 1.4f, 1.2f);
            if (intactTicks >= SUPPORT_HOLD) {
                Witnesses.settle(dream, Witnesses.Who.BLACK_STEVE, LoreLedger.FREED, near);
                return;
            }
        }
        switch (w.action()) {
            case Witness.ACT_WINDUP -> {
                w.getNavigation().stop();
                if (target >= 0) w.getLookControl().setLookAt(Vec3.atCenterOf(SUPPORTS.get(target)));
                if (w.actionTicks() >= 40) smash(dream, w);
            }
            case Witness.ACT_SMASH -> {
                if (w.actionTicks() > 12) w.setAction(Witness.ACT_NONE);
            }
            default -> {
                if (near != null && w.distanceTo(near) < 2.6 && meleeCooldown <= 0) {
                    w.getLookControl().setLookAt(near, 30, 30);
                    w.strike(dream, near, 6f, 0.7);
                    meleeCooldown = 30;
                    return;
                }
                if (cooldown > 0) {
                    if (near != null) w.getLookControl().setLookAt(near, 20, 20);
                    return;
                }
                if (target < 0 || broken(dream, SUPPORTS.get(target))) target = pickSupport(dream, w);
                if (target < 0) return;
                BlockPos s = SUPPORTS.get(target);
                BlockPos stand = standBy(s);
                if (w.position().distanceTo(Vec3.atBottomCenterOf(stand)) < 1.6 || w.position().distanceTo(Vec3.atCenterOf(s)) < 2.0) {
                    w.setAction(Witness.ACT_WINDUP);
                    Fx.sound(w, ModSounds.HAMMER_WINDUP, SoundSource.HOSTILE, 1.4f, 0.9f);
                } else if (now % 10 == 0 || w.getNavigation().isDone()) {
                    w.getNavigation().moveTo(stand.getX() + 0.5, stand.getY(), stand.getZ() + 0.5, 0.8);
                }
            }
        }
    }

    private static int pickSupport(ServerLevel dream, Witness w) {
        int best = -1;
        double bestD = Double.MAX_VALUE;
        for (int k = 0; k < SUPPORTS.size(); k++) {
            if (broken(dream, SUPPORTS.get(k))) continue;
            double d = w.distanceToSqr(Vec3.atCenterOf(SUPPORTS.get(k)));
            if (d < bestD) {
                bestD = d;
                best = k;
            }
        }
        return best;
    }

    /** Where he stands to reach a support: on the deck, next to the rail it's in. */
    private static BlockPos standBy(BlockPos support) {
        double i = DreamPlaces.BRIDGE.island();
        double[] ts = {i + 4, i + 12, i + 20};
        int[] ws = {-1, 1, -1};
        int k = SUPPORTS.indexOf(support);
        return k < 0 ? support : Bridge.at(ts[k], ws[k], 1);
    }

    private static boolean broken(ServerLevel dream, BlockPos p) {
        BlockState s = dream.getBlockState(p);
        return !s.is(ModBlocks.BRIDGE_SUPPORT) || s.getValue(BridgeSupportBlock.BROKEN);
    }

    private static void smash(ServerLevel dream, Witness w) {
        w.setAction(Witness.ACT_SMASH);
        w.swingForAttack(net.minecraft.world.InteractionHand.MAIN_HAND);
        cooldown = 90;
        if (target < 0) return;
        BlockPos p = SUPPORTS.get(target);
        BlockState s = dream.getBlockState(p);
        if (s.is(ModBlocks.BRIDGE_SUPPORT)) dream.setBlockAndUpdate(p, s.setValue(BridgeSupportBlock.BROKEN, true));
        intactTicks = Math.max(0, intactTicks - 60);
        Fx.sound(dream, Vec3.atCenterOf(p), ModSounds.SUPPORT_BREAK, SoundSource.BLOCKS, 2.0f, 0.9f + dream.getRandom().nextFloat() * 0.2f);
        dream.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.SPRUCE_PLANKS.defaultBlockState()),
                p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5, 30, 0.3, 0.4, 0.3, 0.15);
        for (ServerPlayer pl : dream.players()) if (pl.distanceToSqr(Vec3.atCenterOf(p)) < 24 * 24) Fx.shake(pl, 6);
        target = -1;
    }

    /** All three gone: everything past the first support goes into the dark. */
    private static void collapse(ServerLevel dream) {
        collapsed = true;
        double i = DreamPlaces.BRIDGE.island();
        int fell = 0;
        for (double t = i + 21; t <= Bridge.BUILT + 1; t += 0.5) {
            for (int wv = -2; wv <= 2; wv++) {
                for (int dy = -3; dy <= 2; dy++) {
                    BlockPos p = Bridge.at(t, wv, dy);
                    BlockState s = dream.getBlockState(p);
                    if (s.is(Blocks.SPRUCE_PLANKS) || s.is(Blocks.SPRUCE_FENCE) || s.is(Blocks.IRON_CHAIN) || s.is(Blocks.SCAFFOLDING) || s.is(Blocks.BARREL)) {
                        if (s.is(Blocks.SPRUCE_PLANKS) && fell++ % 3 == 0) FallingBlockEntity.fall(dream, p, s);
                        else dream.removeBlock(p, false);
                    }
                }
            }
        }
        for (BlockPos p : SUPPORTS) if (dream.getBlockState(p).is(ModBlocks.BRIDGE_SUPPORT)) dream.removeBlock(p, false);
        Vec3 mid = Vec3.atCenterOf(Bridge.at(i + 26, 0, 0));
        Fx.sound(dream, mid, ModSounds.BRIDGE_COLLAPSE, SoundSource.BLOCKS, 4.0f, 0.8f);
        for (ServerPlayer pl : dream.players()) {
            if (pl.distanceToSqr(mid) > 64 * 64) continue;
            Fx.shake(pl, 30);
            pl.sendSystemMessage(Component.literal("The far end of the bridge is gone.").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC), true);
        }
        LeftBehind.LOGGER.info("The Unfinished Bridge collapsed");
    }

    /** Black Steve's hammer on a support he broke: it stands again. */
    public static boolean repair(ServerLevel dream, BlockPos p, ServerPlayer by) {
        BlockState s = dream.getBlockState(p);
        if (!s.is(ModBlocks.BRIDGE_SUPPORT) || !s.getValue(BridgeSupportBlock.BROKEN)) return false;
        dream.setBlockAndUpdate(p, s.setValue(BridgeSupportBlock.BROKEN, false));
        Fx.sound(dream, Vec3.atCenterOf(p), ModSounds.SUPPORT_MEND, SoundSource.BLOCKS, 1.4f, 1.0f);
        dream.sendParticles(ParticleTypes.WAX_ON, p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5, 12, 0.3, 0.4, 0.3, 0.1);
        return true;
    }

    // ---- Beast Boy ---------------------------------------------------------------------------------------

    private static void beastBoy(ServerLevel dream, Witness w, List<ServerPlayer> inside, long now) {
        // Being looked at, properly, stops him dead. Long enough, and he remembers who's looking.
        boolean seen = false;
        if (now >= graceUntil) {
            for (ServerPlayer p : inside) {
                if (p.isSpectator() || p.distanceTo(w) > 20 || !looksAt(p, w)) {
                    LOOKING.remove(p.getUUID());
                    continue;
                }
                seen = true;
                int t = LOOKING.merge(p.getUUID(), 1, Integer::sum);
                if (t == 2) Fx.soundTo(p, w.position(), ModSounds.WITNESS_SEEN, SoundSource.HOSTILE, 0.9f, 1.0f);
                if (t >= LOOK_TICKS) {
                    caught(dream, w, p, now);
                    return;
                }
            }
        }
        if (seen) {
            w.setAction(Witness.ACT_SEEN);
            w.getNavigation().stop();
            w.setDeltaMovement(w.getDeltaMovement().multiply(0, 1, 0));
            return;
        }
        if (w.action() == Witness.ACT_SEEN) w.setAction(Witness.ACT_NONE);
        if (now >= nextMimic) mimic(dream, w, inside, now);
        ServerPlayer near = Witnesses.nearest(inside, w.blockPosition(), 40);
        BlockPos base = DreamPlaces.LOOKOUT.center();
        modeTicks++;
        if (near == null) {
            if (now % 20 == 0) w.getNavigation().moveTo(base.getX() + 0.5, base.getY(), base.getZ() + 0.5, 1.0);
            return;
        }
        switch (mode) {
            case 0 -> {
                // Stalking: round you, at the edge of what you can see.
                if (runTo == null || modeTicks % 60 == 0 || w.blockPosition().closerThan(runTo, 2)) {
                    double a = Math.atan2(w.getZ() - near.getZ(), w.getX() - near.getX()) + (dream.getRandom().nextBoolean() ? 0.8 : -0.8);
                    int r = 11 + dream.getRandom().nextInt(5);
                    runTo = StoryDirector.surfaceNear(dream, BlockPos.containing(near.getX() + Math.cos(a) * r, near.getY(), near.getZ() + Math.sin(a) * r), 0, 3);
                    if (runTo != null) w.getNavigation().moveTo(runTo.getX() + 0.5, runTo.getY(), runTo.getZ() + 0.5, 1.0);
                }
                if (modeTicks > 120 + dream.getRandom().nextInt(80)) setMode(1);
            }
            case 1 -> {
                // At you.
                w.getLookControl().setLookAt(near, 30, 30);
                if (now % 5 == 0) w.getNavigation().moveTo(near, 1.55);
                if (w.distanceTo(near) < 1.7 && meleeCooldown <= 0) {
                    w.strike(dream, near, 3f, 0.5);
                    meleeCooldown = 20;
                    setMode(2);
                } else if (modeTicks > 100) {
                    setMode(2);
                }
            }
            default -> {
                // Away, into the trees.
                if (runTo == null || modeTicks == 1) {
                    Vec3 away = w.position().subtract(near.position()).multiply(1, 0, 1);
                    if (away.lengthSqr() < 0.01) away = new Vec3(1, 0, 0);
                    Vec3 to = w.position().add(away.normalize().scale(16));
                    if (to.distanceTo(Vec3.atCenterOf(base)) > 30) to = Vec3.atCenterOf(base).add(away.normalize().scale(-10));
                    runTo = StoryDirector.surfaceNear(dream, BlockPos.containing(to), 0, 4);
                    if (runTo != null) w.getNavigation().moveTo(runTo.getX() + 0.5, runTo.getY(), runTo.getZ() + 0.5, 1.45);
                }
                if (modeTicks > 70 || (runTo != null && w.blockPosition().closerThan(runTo, 2))) setMode(0);
            }
        }
    }

    private static void setMode(int m) {
        mode = m;
        modeTicks = 0;
        runTo = null;
    }

    /** Whether the player's crosshair is on him: within about twelve degrees, and nothing in between. */
    public static boolean looksAt(ServerPlayer p, LivingEntity e) {
        Vec3 eye = p.getEyePosition();
        Vec3 to = new Vec3(e.getX(), e.getY() + e.getBbHeight() * 0.6, e.getZ()).subtract(eye);
        double d = to.length();
        if (d < 0.5) return true;
        double dot = p.getViewVector(1f).dot(to.scale(1 / d));
        return dot > Math.cos(Math.toRadians(12)) && p.hasLineOfSight(e);
    }

    private static void caught(ServerLevel dream, Witness w, ServerPlayer by, long now) {
        catches++;
        LOOKING.clear();
        graceUntil = now + 60;
        Fx.sound(w, ModSounds.WITNESS_CAUGHT, SoundSource.HOSTILE, 1.4f, 1.0f);
        w.setEyes(20 - catches * 6);
        if (catches >= CATCHES) {
            w.setAction(Witness.ACT_NONE);
            Witnesses.settle(dream, Witnesses.Who.BEAST_BOY, LoreLedger.FREED, by);
            return;
        }
        Fx.vanishPuff(w);
        relocate(dream, w, 14, 22);
        w.setAction(Witness.ACT_NONE);
        setMode(2);
    }

    private static void relocate(ServerLevel dream, Witness w, int min, int max) {
        BlockPos at = StoryDirector.surfaceNear(dream, DreamPlaces.LOOKOUT.center(), min, max);
        if (at == null) return;
        w.teleportTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        w.getNavigation().stop();
        w.setDeltaMovement(Vec3.ZERO);
        w.resetFallDistance();
    }

    /** A voice from the trees that only you hear. */
    private static void mimic(ServerLevel dream, Witness w, List<ServerPlayer> inside, long now) {
        nextMimic = now + 20 * (14 + dream.getRandom().nextInt(10));
        List<ServerPlayer> near = inside.stream().filter(p -> p.distanceTo(w) < 48).toList();
        if (near.isEmpty()) return;
        ServerPlayer p = near.get(dream.getRandom().nextInt(near.size()));
        List<Testimony.Line> calls = Testimony.BEAST_BOY_MIMIC;
        Testimony.Line line = calls.get(dream.getRandom().nextInt(calls.size()));
        SteveVoice.whisperAs(p, w, "???", Witnesses.POSSESSED_COLOR, line.text(), Witnesses.voiceKey(line.voice()));
    }

    // ---- the Cartographer -----------------------------------------------------------------------------------

    private static void cartographer(ServerLevel dream, Witness w, List<ServerPlayer> inside, long now) {
        if (now % 10 == 0 && solved(dream)) {
            Witnesses.settle(dream, Witnesses.Who.CARTOGRAPHER, LoreLedger.FREED, Witnesses.nearest(inside, w.blockPosition(), 24));
            return;
        }
        ServerPlayer near = Witnesses.nearest(inside, w.blockPosition(), 24);
        if (w.action() == Witness.ACT_PUSH) {
            if (w.actionTicks() > 10) w.setAction(Witness.ACT_NONE);
            return;
        }
        if (near != null && w.distanceTo(near) < 2.2 && meleeCooldown <= 0) {
            // Out of his way.
            w.getLookControl().setLookAt(near, 30, 30);
            w.setAction(Witness.ACT_PUSH);
            w.swingForAttack(net.minecraft.world.InteractionHand.MAIN_HAND);
            Vec3 push = near.position().subtract(w.position()).multiply(1, 0, 1);
            if (push.lengthSqr() < 0.01) push = new Vec3(0, 0, 1);
            near.knockback(1.2, -push.x, -push.z, w.damageSources().mobAttack(w), 0f);
            near.syncVelocity = true;
            Fx.sound(w, ModSounds.WITNESS_PUSH, SoundSource.HOSTILE, 1.0f, 1.0f);
            meleeCooldown = 50;
            return;
        }
        if (drawing >= 0) {
            BlockPos m = MAPS.get(drawing);
            BlockPos stand = m.below(2).south(1);
            w.getLookControl().setLookAt(Vec3.atCenterOf(m));
            if (w.position().distanceTo(Vec3.atBottomCenterOf(stand)) > 1.3) {
                if (now % 10 == 0) w.getNavigation().moveTo(stand.getX() + 0.5, stand.getY(), stand.getZ() + 0.5, 0.8);
                return;
            }
            w.getNavigation().stop();
            if (w.action() != Witness.ACT_DRAW) w.setAction(Witness.ACT_DRAW);
            if (w.actionTicks() >= 30) {
                scrambleOne(dream, drawing);
                Fx.sound(dream, Vec3.atCenterOf(m), ModSounds.MAP_REDRAWN, SoundSource.BLOCKS, 1.2f, 0.8f);
                w.setAction(Witness.ACT_NONE);
                drawing = -1;
                nextScramble = now + 20 * (30 + dream.getRandom().nextInt(15));
            }
            return;
        }
        if (now >= nextScramble) {
            drawing = dream.getRandom().nextInt(MAPS.size());
            return;
        }
        if (near != null) w.getLookControl().setLookAt(near, 20, 20);
    }

    private static void scrambleOne(ServerLevel dream, int k) {
        int other = (k + 1 + dream.getRandom().nextInt(MAPS.size() - 1)) % MAPS.size();
        int a = mapVariant(dream, k);
        int b = mapVariant(dream, other);
        setMap(dream, k, b);
        setMap(dream, other, a);
        if (solved(dream)) {
            setMap(dream, k, a);
            setMap(dream, other, (a + 1) % 4);
        }
    }

    private static boolean solved(ServerLevel dream) {
        if (MAPS.size() != 4) return false;
        for (int k = 0; k < 4; k++) if (mapVariant(dream, k) != k) return false;
        return true;
    }

    private static int mapVariant(ServerLevel dream, int k) {
        BlockState s = dream.getBlockState(MAPS.get(k));
        return s.is(ModBlocks.OLD_MAP) ? s.getValue(OldMapBlock.VARIANT) : -1;
    }

    private static void setMap(ServerLevel dream, int k, int variant) {
        BlockPos p = MAPS.get(k);
        BlockState s = dream.getBlockState(p);
        if (!s.is(ModBlocks.OLD_MAP)) s = ModBlocks.OLD_MAP.defaultBlockState().setValue(OldMapBlock.FACING, Direction.SOUTH);
        dream.setBlockAndUpdate(p, s.setValue(OldMapBlock.VARIANT, Mth.clamp(variant, 0, 3)));
    }

    /** While he has the Cartographer, the four maps on the wall can be turned over, one land after another. */
    public static boolean mapsActive(BlockPos pos) {
        Witness w = witness();
        return w != null && w.who() == Witnesses.Who.CARTOGRAPHER && w.isPossessed() && MAPS.contains(pos);
    }

    // ---- what the witness feels --------------------------------------------------------------------------

    /** Black Steve keeps his guard up in front: only from the side, from behind, or mid-swing does anything land. */
    public static boolean blocks(Witness w, DamageSource source) {
        if (w.who() != Witnesses.Who.BLACK_STEVE || w.action() == Witness.ACT_WINDUP) return false;
        if (!(source.getEntity() instanceof LivingEntity attacker) || source.getDirectEntity() != attacker) return false;
        Vec3 facing = Vec3.directionFromRotation(0, w.getYRot());
        Vec3 to = attacker.position().subtract(w.position()).multiply(1, 0, 1);
        if (to.lengthSqr() < 0.01) return false;
        return facing.dot(to.normalize()) > 0.45;
    }

    public static void hurt(Witness w, DamageSource source) {
        switch (w.who()) {
            case BLACK_STEVE -> {
                if (w.action() == Witness.ACT_WINDUP) {
                    w.setAction(Witness.ACT_NONE);
                    cooldown = 50;
                    target = -1;
                }
            }
            case BEAST_BOY -> setMode(2);
            default -> { }
        }
    }

    /** They falter: Steve begs you to stop. */
    public static void faltered(Witness w) {
        OriginalSteve steve = w.level() instanceof ServerLevel level ? StoryDirector.findSteve(level) : null;
        if (steve == null) return;
        List<Testimony.Line> lines = Testimony.FALTER;
        SteveVoice.interrupt(steve);
        if (falters == 0) {
            SteveVoice.steve(steve, lines.get(0).text());
            SteveVoice.steve(steve, lines.get(1).text());
        } else {
            SteveVoice.steve(steve, lines.get(1 + (falters % 2)).text());
        }
        falters++;
    }

    /** Something held out to them. For Rana, the right thing, with Steve there, is the way back. */
    public static boolean offered(ServerLevel dream, Witness w, ServerPlayer player, ItemStack stack) {
        if (w.who() != Witnesses.Who.RANA || !w.isPossessed()) return false;
        boolean rose = stack.is(ModItems.OLD_ROSE);
        boolean locket = stack.is(ModItems.KEEPSAKE_LOCKET);
        if (!rose && !locket) return false;
        OriginalSteve steve = StoryDirector.findSteve(dream);
        if (steve == null || steve.distanceTo(w) > 16) {
            player.sendSystemMessage(Component.literal("She doesn't even look at it. She's looking for Steve.").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC), true);
            return true;
        }
        if (rose) stack.shrink(1);
        Fx.sound(w, ModSounds.LOCKET_OPEN, SoundSource.PLAYERS, 1.0f, 1.0f);
        Witnesses.settle(dream, Witnesses.Who.RANA, LoreLedger.FREED, player);
        return true;
    }

    // ---- the bridge, as DreamSites builds it ----------------------------------------------------------------

    public static final class Bridge {
        private static final DreamPlaces.Place A = DreamPlaces.BRIDGE;
        private static final DreamPlaces.Place B = DreamPlaces.BRIDGE_FAR;
        private static final double LEN = Math.sqrt(Mth.square(B.x() - A.x()) + Mth.square(B.z() - A.z()));
        private static final double UX = (B.x() - A.x()) / LEN;
        private static final double UZ = (B.z() - A.z()) / LEN;
        private static final double SPAN = LEN - A.island() - B.island();
        public static final double BUILT = A.island() + SPAN * 0.6;

        private Bridge() {}

        public static int deckY(double t) {
            int y = A.top() + (int) Math.round((t - A.island()) / SPAN * (B.top() - A.top()));
            return Math.max(A.top(), y);
        }

        /** The block t along the bridge, w across it (the deck is -1 to 1, the rails ±2), dy above the deck. */
        public static BlockPos at(double t, int w, int dy) {
            int x = Mth.floor(A.x() + UX * t - UZ * w + 0.5);
            int z = Mth.floor(A.z() + UZ * t + UX * w + 0.5);
            return new BlockPos(x, deckY(t) + dy, z);
        }

        /** Facing out along the bridge, towards the far island. */
        public static float yaw() {
            return (float) Math.toDegrees(Math.atan2(-UX, UZ));
        }
    }
}
