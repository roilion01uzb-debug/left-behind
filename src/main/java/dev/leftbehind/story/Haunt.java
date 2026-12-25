package dev.leftbehind.story;

import dev.leftbehind.entity.OriginalSteve;
import dev.leftbehind.fx.Fx;
import dev.leftbehind.fx.HallucinationPayload;
import dev.leftbehind.memory.SteveMemory;
import dev.leftbehind.registry.ModSounds;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.StandingSignBlock;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Small wrong things that happen to you, one at a time, with long quiet gaps between them. None of them hurt. Each is
 * part of the story: he walks where you walk, the world forgets what you built, he keeps the things Steve said, he can
 * wear Steve's face, the animals know where he is, he was listening to you, and he can take a few seconds from you.
 *
 * They all work the same way, so you can learn it. They only happen when he has noticed you ({@link Notice}), and the
 * one that happens fits what you've been doing. The world goes quiet first. There is something you can do about each
 * one, and it ends better if you do. The first time, Steve tells you what it was and what to do ({@link StoryLog}).
 */
public final class Haunt {
    private Haunt() {}

    public enum Kind { FOOTSTEPS, RESET, ECHO, OTHER_STEVE, ANIMALS, SIGN_WORDS, LOST_TIME, DOOR }

    /** The blocks each player placed most recently, for the flicker. */
    private static final Map<UUID, Deque<BlockPos>> PLACED = new HashMap<>();
    /** The last few things each player said, for the sign. */
    private static final Map<UUID, Deque<String>> SAID = new HashMap<>();
    /** Where each player was, once a second, for lost time. */
    private static final Map<UUID, Deque<Vec3>> TRAIL = new HashMap<>();
    private static final Map<UUID, Long> NEXT = new HashMap<>();
    /** When each player last built something, and last said something. */
    private static final Map<UUID, Long> PLACED_AT = new HashMap<>();
    private static final Map<UUID, Long> SAID_AT = new HashMap<>();
    /** The last sign with your words on it, so taking it down counts. */
    private static final Map<UUID, BlockPos> SIGN = new HashMap<>();
    /** Things Steve said out loud with a recording: line, then recording. */
    private static final Deque<String[]> STEVE_SAID = new ArrayDeque<>();
    private static final List<Running> RUNNING = new ArrayList<>();

    public static void resetTransient() {
        for (Running r : RUNNING) r.stop();
        RUNNING.clear();
        PLACED.clear();
        SAID.clear();
        TRAIL.clear();
        NEXT.clear();
        PLACED_AT.clear();
        SAID_AT.clear();
        SIGN.clear();
        STEVE_SAID.clear();
    }

    // ---- what it remembers ------------------------------------------------------------------

    public static void placed(ServerPlayer player, BlockPos pos) {
        Deque<BlockPos> list = PLACED.computeIfAbsent(player.getUUID(), k -> new ArrayDeque<>());
        list.addLast(pos.immutable());
        while (list.size() > 48) list.removeFirst();
        PLACED_AT.put(player.getUUID(), player.level().getGameTime());
    }

    public static void said(ServerPlayer player, String text) {
        String clean = text.strip();
        if (clean.length() < 4 || clean.length() > 60 || clean.startsWith("/")) return;
        Deque<String> list = SAID.computeIfAbsent(player.getUUID(), k -> new ArrayDeque<>());
        list.addLast(clean);
        while (list.size() > 12) list.removeFirst();
        SAID_AT.put(player.getUUID(), player.level().getGameTime());
    }

    /** You took a block down. If it was the sign with your words on it, good. */
    public static void broke(ServerLevel level, ServerPlayer player, BlockPos pos) {
        BlockPos sign = SIGN.get(player.getUUID());
        if (sign == null || !sign.equals(pos)) return;
        SIGN.remove(player.getUUID());
        answered(level, player, "sign_words", true, null);
    }

    public static void steveSaid(String line, String voice) {
        if (voice.isEmpty() || line.length() > 70) return;
        for (String[] old : STEVE_SAID) if (old[1].equals(voice)) return;
        STEVE_SAID.addLast(new String[]{line, voice});
        while (STEVE_SAID.size() > 24) STEVE_SAID.removeFirst();
    }

    // ---- when -------------------------------------------------------------------------------

    /**
     * Once a second. Keeps the trail, and when he has noticed a player enough and it has been quiet long enough, picks
     * the thing that fits what they have been doing. The world always goes quiet first (see {@link Hush}).
     */
    static void second(ServerLevel level, SteveMemory memory, @Nullable OriginalSteve steve) {
        long time = level.getGameTime();
        RandomSource random = level.getRandom();
        for (ServerPlayer player : level.players()) {
            Deque<Vec3> trail = TRAIL.computeIfAbsent(player.getUUID(), k -> new ArrayDeque<>());
            trail.addLast(player.position());
            while (trail.size() > 40) trail.removeFirst();
        }
        // Nothing before the second day, and nothing while something bigger is going on.
        if (level.getOverworldClockTime() < 24000L || memory.mood().inEpisode() || Scenes.busy()) return;
        if (StoryDirector.activeHerobrine() != null || !RUNNING.isEmpty()) return;
        for (ServerPlayer player : level.players()) {
            if (player.isSpectator() || player.isSleeping() || StoryDirector.isHunted(player) || Tunnels.active(player)) continue;
            Notice.Level noticed = Notice.level(player);
            if (noticed == Notice.Level.NONE) {
                // He isn't interested: nothing happens to you, and nothing is on its way.
                NEXT.remove(player.getUUID());
                continue;
            }
            Long next = NEXT.get(player.getUUID());
            if (next == null) {
                NEXT.put(player.getUUID(), time + gap(noticed, random) / 3);
                continue;
            }
            if (time < next) continue;
            NEXT.put(player.getUUID(), time + gap(noticed, random));
            Kind kind = pick(level, memory, player, noticed, random);
            if (kind == null) continue;
            memory.setCounter("haunt_last", kind.ordinal() + 1);
            run(new Hush(player, kind));
            return;
        }
    }

    /** How long he leaves you alone in between: five to ten minutes when he can only hear you, one and a half to three when he's close. */
    private static int gap(Notice.Level noticed, RandomSource random) {
        int base = switch (noticed) {
            case NONE, LISTENING -> 6000;
            case FOLLOWING -> 3400;
            default -> 1800;
        };
        return base + random.nextInt(base);
    }

    /** Everything that could happen here and now, the ones that answer what you've been doing three times as likely. */
    private static @Nullable Kind pick(ServerLevel level, SteveMemory memory, ServerPlayer player, Notice.Level noticed, RandomSource random) {
        int act = memory.act();
        boolean dark = level.isDarkOutside();
        boolean outside = level.canSeeSky(player.blockPosition().above());
        OriginalSteve steve = StoryDirector.findSteve(level);
        boolean alone = steve == null || steve.distanceToSqr(player) > 24 * 24;
        long now = level.getGameTime();
        Map<Kind, Integer> fits = new java.util.EnumMap<>(Kind.class);
        // He can hear you: things a long way off, and things that have heard him.
        fits.put(Kind.ANIMALS, 2);
        // Steve's voice from the dark only makes sense when Steve isn't standing next to you.
        if (dark && alone && !STEVE_SAID.isEmpty()) fits.put(Kind.ECHO, 3);
        if (dark && SAID.containsKey(player.getUUID())) fits.put(Kind.SIGN_WORDS, now - SAID_AT.getOrDefault(player.getUUID(), 0L) < 20 * 60 * 6 ? 6 : 1);
        if (noticed.ordinal() >= Notice.Level.FOLLOWING.ordinal()) {
            // He's following you.
            if (dark && outside && alone) fits.put(Kind.FOOTSTEPS, Notice.why(player) == Notice.Why.ALONE ? 8 : 3);
            if (outside && alone && steve != null) fits.put(Kind.OTHER_STEVE, 3);
            if (dark && !outside) fits.put(Kind.DOOR, 6);
        }
        if (noticed.ordinal() >= Notice.Level.CLOSE.ordinal() && act >= 2) {
            // He's close: what you built, and your own time.
            fits.put(Kind.RESET, now - PLACED_AT.getOrDefault(player.getUUID(), 0L) < 20 * 60 * 5 ? 8 : 2);
            if (act >= 3) fits.put(Kind.LOST_TIME, Notice.why(player) == Notice.Why.LOOKED ? 8 : 2);
        }
        int last = (int) memory.counter("haunt_last") - 1;
        fits.entrySet().removeIf(e -> e.getKey().ordinal() == last);
        int total = 0;
        for (int w : fits.values()) total += w;
        if (total == 0) return null;
        int roll = random.nextInt(total);
        for (Map.Entry<Kind, Integer> e : fits.entrySet()) {
            roll -= e.getValue();
            if (roll < 0) return e.getKey();
        }
        return null;
    }

    /** Is something happening, or about to? */
    static boolean running() {
        return !RUNNING.isEmpty();
    }

    /** The sign that always comes first: the birds, the wind and the music drop away for a few seconds. */
    static void hush(ServerPlayer player, int ticks) {
        Fx.hush(player, ticks);
        Fx.soundTo(player, ModSounds.HUSH, SoundSource.HOSTILE, 0.8f, 1.0f);
    }

    /** Four seconds of nothing. If Steve is with you, he hears it too. Then it happens. */
    private static final class Hush extends Running {
        private final Kind kind;

        Hush(ServerPlayer player, Kind kind) {
            super(player);
            this.kind = kind;
        }

        @Override
        boolean tick(ServerLevel level, int age) {
            if (age == 1) {
                hush(player, 100);
                OriginalSteve steve = StoryDirector.findSteve(level);
                if (steve != null && !steve.inEpisode() && steve.distanceToSqr(player) < 16 * 16) {
                    Reactions.remark(steve, "hush", 420, "It got quiet. Do you hear that? No. Exactly.",
                            "The birds stopped. That's never just the birds.", "Shh. Something's here. Wait.",
                            "Hold on. It went quiet. It always goes quiet first.");
                }
            }
            if (age < 80) return true;
            if (!busyElsewhere(level)) begin(level, SteveMemory.get(level.getServer()), player, kind);
            return false;
        }

        private boolean busyElsewhere(ServerLevel level) {
            return StoryDirector.activeHerobrine() != null || Scenes.busy() || StoryDirector.isHunted(player);
        }
    }

    // ---- how it ends ------------------------------------------------------------------------

    /**
     * Most of these can be answered. Do the right thing and it stops, and he loses some interest in you. Do the wrong
     * thing and he comes a little closer. Either way it's written down with why it happened and what you did.
     */
    private static void answered(ServerLevel level, ServerPlayer player, String id, boolean well, Notice.@Nullable Why worse) {
        if (well) {
            Fx.soundTo(player, ModSounds.LET_GO, SoundSource.PLAYERS, 0.8f, 1.0f);
            Notice.lower(player, 12f);
        } else if (worse != null) {
            Notice.raise(player, 9f, worse);
        }
        StoryLog.beat(level.getServer(), player, id + (well ? "+" : "-"));
        dev.leftbehind.LeftBehind.LOGGER.info("Haunt: {} answered {} by {}, notice {}", id, well ? "well" : "badly", player.getName().getString(), Notice.describe(player));
    }

    /** Someone was standing there. Only for a moment, only on your screen: the dark shape of him, and then he smears away. */
    private static void shape(ServerPlayer player, Vec3 at) {
        if (!net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.canSend(player, HallucinationPayload.TYPE)) return;
        float face = (float) Math.toDegrees(Math.atan2(at.x - player.getX(), player.getZ() - at.z));
        net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(player,
                new HallucinationPayload(HallucinationPayload.HIM, HallucinationPayload.DARK, at.x, at.y, at.z, face, 30));
    }

    /** The ground at a spot near the player's own height, or null if there's no room to stand there. */
    private static @Nullable Vec3 standing(ServerLevel level, ServerPlayer player, Vec3 spot) {
        for (int dy = 2; dy >= -4; dy--) {
            BlockPos feet = BlockPos.containing(spot.x, player.getY() + dy, spot.z);
            if (level.getBlockState(feet.below()).isSolid() && level.getBlockState(feet).getCollisionShape(level, feet).isEmpty()
                    && level.getBlockState(feet.above()).getCollisionShape(level, feet.above()).isEmpty()) {
                return new Vec3(feet.getX() + 0.5, feet.getY(), feet.getZ() + 0.5);
            }
        }
        return null;
    }

    /** For the test command. */
    public static boolean force(ServerLevel level, ServerPlayer player, String name) {
        Kind kind;
        try {
            kind = Kind.valueOf(name.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return false;
        }
        return begin(level, SteveMemory.get(level.getServer()), player, kind);
    }

    private static boolean begin(ServerLevel level, SteveMemory memory, ServerPlayer player, Kind kind) {
        boolean ok = switch (kind) {
            case FOOTSTEPS -> run(new Footsteps(player));
            case RESET -> reset(level, player);
            case ECHO -> echo(level, player);
            case OTHER_STEVE -> Stalker.otherSteve(level, player);
            case ANIMALS -> animals(level, player);
            case SIGN_WORDS -> signWords(level, player);
            case LOST_TIME -> lostTime(level, player);
            case DOOR -> door(level, player);
        };
        if (ok) dev.leftbehind.LeftBehind.LOGGER.info("Haunt: {} for {}", kind, player.getName().getString());
        return ok;
    }

    private static boolean run(Running r) {
        RUNNING.add(r);
        return true;
    }

    /** Every tick, for the things that take a while. */
    public static void tick(MinecraftServer server) {
        if (RUNNING.isEmpty()) return;
        Iterator<Running> it = RUNNING.iterator();
        while (it.hasNext()) {
            Running r = it.next();
            if (r.player.isRemoved() || !(r.player.level() instanceof ServerLevel level) || !r.tick(level, ++r.age)) {
                r.stop();
                it.remove();
            }
        }
    }

    private abstract static class Running {
        final ServerPlayer player;
        int age;

        Running(ServerPlayer player) {
            this.player = player;
        }

        /** Returns false when it is over. */
        abstract boolean tick(ServerLevel level, int age);

        /** Puts everything back, however it ended. */
        void stop() {}
    }

    // ---- he walks where you walk ------------------------------------------------------------

    /**
     * Your footsteps, one step behind you, on whatever you just walked on. When you stop, there is one more. Turn round
     * and face them, and they stop. Keep walking, and by the end they're right at your back.
     */
    private static final class Footsteps extends Running {
        private Vec3 heading = Vec3.ZERO;
        private int played;
        private int facing;
        private Vec3 last;
        private double moved;
        private int steps = 10 + 4;
        private int still;
        private final Deque<Integer> due = new ArrayDeque<>();
        private int endAt = -1;

        Footsteps(ServerPlayer player) {
            super(player);
            this.last = player.position();
        }

        @Override
        boolean tick(ServerLevel level, int age) {
            Vec3 now = player.position();
            double d = Math.sqrt((now.x - last.x) * (now.x - last.x) + (now.z - last.z) * (now.z - last.z));
            Vec3 stride = new Vec3(now.x - last.x, 0, now.z - last.z);
            last = now;
            // Looking back the way you came: whoever it was, there's nobody there now.
            Vec3 view = player.getViewVector(1f).multiply(1, 0, 1);
            if (played >= 3 && heading.lengthSqr() > 0.5 && view.lengthSqr() > 0.01 && view.normalize().dot(heading) < -0.45) {
                if (++facing == 4) {
                    Vec3 at = standing(level, player, now.add(heading.scale(-7)));
                    if (at != null && SteveMemory.get(level.getServer()).act() >= 2) shape(player, at);
                    answered(level, player, "footsteps", true, null);
                    note(level);
                    return false;
                }
            } else {
                facing = 0;
            }
            if (d > 0.02 && player.onGround() && !player.isShiftKeyDown()) {
                if (stride.dot(view) > 0) heading = stride.normalize();
                moved += d;
                still = 0;
                if (moved >= (player.isSprinting() ? 2.2 : 1.7) && steps > 0) {
                    moved = 0;
                    steps--;
                    due.addLast(age + 7);
                }
            } else {
                still++;
            }
            if (!due.isEmpty() && due.peekFirst() <= age) {
                due.removeFirst();
                played++;
                // Each one a little nearer than the last.
                step(level, endAt > 0 ? 1.2 : Math.max(1.5, 4.5 - played * 0.25));
            }
            // You stop. It takes one more step.
            if (endAt < 0 && age > 60 && (still == 16 || steps <= 0)) {
                endAt = age + 50;
                due.clear();
                due.addLast(age + 12);
            }
            if (endAt > 0 && age == endAt - 14) Fx.soundTo(player, Fx.behind(player, 0.7), ModSounds.BREATH, SoundSource.HOSTILE, 1.0f, 0.85f);
            if (endAt > 0 && age >= endAt) {
                answered(level, player, "footsteps", false, Notice.Why.IGNORED);
                note(level);
                return false;
            }
            return age < 1800;
        }

        private void note(ServerLevel level) {
            if (SteveMemory.get(level.getServer()).setFlag("haunt_footsteps")) Journal.unlock(level.getServer(), "note_footsteps");
        }

        private void step(ServerLevel level, double behind) {
            Vec3 at = Fx.behind(player, behind).add(0, -0.9, 0);
            BlockPos ground = BlockPos.containing(at).below();
            BlockState state = level.getBlockState(ground);
            if (state.isAir()) state = level.getBlockState(player.getOnPos());
            SoundType type = state.getSoundType();
            Holder<SoundEvent> sound = BuiltInRegistries.SOUND_EVENT.wrapAsHolder(type.getStepSound());
            Fx.soundTo(player, at, sound, SoundSource.HOSTILE, type.getVolume() * 0.32f, type.getPitch() * 0.94f);
        }
    }

    // ---- the world forgets ------------------------------------------------------------------

    /** Everything you built goes, for a second, twice. Only on your screen. Then it comes back. */
    private static boolean reset(ServerLevel level, ServerPlayer player) {
        List<BlockPos> gone = new ArrayList<>();
        Deque<BlockPos> placed = PLACED.get(player.getUUID());
        if (placed != null) {
            for (BlockPos pos : placed) {
                if (pos.distSqr(player.blockPosition()) < 40 * 40 && !level.getBlockState(pos).isAir()) gone.add(pos);
            }
        }
        // And everything around you that somebody made: torches, planks, cobblestone, glass, doors, beds, chests.
        BlockPos c = player.blockPosition();
        for (BlockPos pos : BlockPos.betweenClosed(c.offset(-16, -6, -16), c.offset(16, 6, 16))) {
            if (gone.size() >= 600) break;
            if (made(level.getBlockState(pos))) gone.add(pos.immutable());
        }
        // Never what you're standing on or could step onto: only the world goes, not the floor. (Hiding a floor on your
        // screen lets you fall through it there, and the server pulls you back.)
        BlockPos feet = player.blockPosition();
        gone.removeIf(pos -> pos.getY() < feet.getY() || pos.closerThan(feet, 2.5));
        if (gone.size() < 3) return false;
        return run(new Flicker(player, gone));
    }

    private static boolean made(BlockState s) {
        return s.is(Blocks.TORCH) || s.is(Blocks.WALL_TORCH) || s.is(Blocks.LANTERN) || s.is(BlockTags.BEDS) || s.is(BlockTags.PLANKS)
                || s.is(BlockTags.DOORS) || s.is(BlockTags.WOODEN_STAIRS) || s.is(BlockTags.WOODEN_SLABS) || s.is(BlockTags.WOODEN_FENCES)
                || s.is(BlockTags.WOOL) || s.is(Blocks.COBBLESTONE) || s.is(Blocks.GLASS) || s.is(Blocks.GLASS_PANE) || s.is(Blocks.STONE_BRICKS)
                || s.is(Blocks.BRICKS) || s.is(Blocks.CRAFTING_TABLE) || s.is(Blocks.FURNACE) || s.is(Blocks.CHEST) || s.is(Blocks.BARREL);
    }

    private static final class Flicker extends Running {
        private final List<BlockPos> gone;
        private long since = Long.MAX_VALUE;

        Flicker(ServerPlayer player, List<BlockPos> gone) {
            super(player);
            this.gone = gone;
        }

        @Override
        boolean tick(ServerLevel level, int age) {
            if (age == 1) {
                Fx.soundTo(player, ModSounds.RESET, SoundSource.AMBIENT, 0.9f, 1.0f);
                Fx.staticFlash(player, 4);
                hide();
            } else if (age == 4) {
                show(level);
            } else if (age == 7) {
                hide();
                Fx.staticFlash(player, 3);
            } else if (age == 46) {
                show(level);
                since = PLACED_AT.getOrDefault(player.getUUID(), 0L);
                if (SteveMemory.get(level.getServer()).setFlag("haunt_reset")) Journal.unlock(level.getServer(), "note_reset");
            }
            // It came back. Put one more block down, and the world has to remember that you're here.
            if (age > 46 && PLACED_AT.getOrDefault(player.getUUID(), 0L) > since) {
                answered(level, player, "reset", true, null);
                return false;
            }
            if (age >= 46 + 20 * 25) {
                answered(level, player, "reset", false, null);
                return false;
            }
            return true;
        }

        private void hide() {
            for (BlockPos pos : gone) player.connection.send(new ClientboundBlockUpdatePacket(pos, Blocks.AIR.defaultBlockState()));
        }

        private void show(ServerLevel level) {
            for (BlockPos pos : gone) player.connection.send(new ClientboundBlockUpdatePacket(level, pos));
        }

        @Override
        void stop() {
            if (age < 46 && player.level() instanceof ServerLevel level && !player.isRemoved()) show(level);
        }
    }

    // ---- he keeps the things Steve said -----------------------------------------------------

    /** Steve's own voice, out in the dark, slower, saying something he said days ago. */
    private static boolean echo(ServerLevel level, ServerPlayer player) {
        if (STEVE_SAID.isEmpty()) return false;
        List<String[]> lines = new ArrayList<>(STEVE_SAID);
        String[] pick = lines.get(level.getRandom().nextInt(Math.max(1, lines.size() - 3)));
        Vec3 at = Fx.behind(player, 20 + level.getRandom().nextInt(8));
        Holder<SoundEvent> voice = Holder.direct(SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath("leftbehind_voice", pick[1])));
        Fx.soundTo(player, at, voice, SoundSource.VOICE, 2.0f, 0.78f);
        SteveVoice.whisper(player, null, "Steve?", 0x8A8A8A, pick[0], false);
        return run(new Voice(player, at));
    }

    /** For half a minute: walk towards the voice, and you find who was using it. Stay where you are, and he gives up. */
    private static final class Voice extends Running {
        private final Vec3 at;

        Voice(ServerPlayer player, Vec3 at) {
            super(player);
            this.at = at;
        }

        @Override
        boolean tick(ServerLevel level, int age) {
            double dx = at.x - player.getX();
            double dz = at.z - player.getZ();
            if (dx * dx + dz * dz < 11 * 11) {
                Vec3 spot = standing(level, player, player.position().add(new Vec3(dx, 0, dz).normalize().scale(7)));
                if (spot != null) shape(player, spot);
                Fx.soundTo(player, at, ModSounds.STING, SoundSource.HOSTILE, 0.7f, 0.9f);
                answered(level, player, "echo", false, Notice.Why.FOLLOWED);
                return false;
            }
            if (age >= 20 * 30) {
                answered(level, player, "echo", true, null);
                return false;
            }
            return true;
        }
    }

    // ---- he wears Steve's face --------------------------------------------------------------

    /** Called when the other Steve is gone again. Walking up to him is what he wants. */
    public static void afterOtherSteve(ServerLevel level, ServerPlayer player, boolean walkedUp) {
        answered(level, player, "other_steve", !walkedUp, walkedUp ? Notice.Why.FOLLOWED : null);
        if (SteveMemory.get(level.getServer()).setFlag("haunt_other")) Journal.unlock(level.getServer(), "note_other");
    }

    // ---- the animals know where he is -------------------------------------------------------

    /** Every animal around you stops and looks at the same empty place. */
    private static boolean animals(ServerLevel level, ServerPlayer player) {
        List<Animal> animals = level.getEntitiesOfClass(Animal.class, player.getBoundingBox().inflate(28), a -> a.isAlive() && !a.isLeashed());
        if (animals.size() < 3) return false;
        Vec3 view = player.getViewVector(1f);
        Vec3 flat = new Vec3(view.x, 0, view.z);
        if (flat.lengthSqr() < 1e-4) flat = new Vec3(1, 0, 0);
        flat = flat.normalize();
        // Off to one side, where you'd have to turn to look.
        double side = level.getRandom().nextBoolean() ? 1 : -1;
        Vec3 dir = new Vec3(-flat.z * side, 0, flat.x * side).add(flat.scale(-0.4)).normalize();
        Vec3 spot = player.position().add(dir.scale(14 + level.getRandom().nextInt(6)));
        int y = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(spot.x), Mth.floor(spot.z));
        if (Math.abs(y - player.getY()) > 12) y = Mth.floor(player.getY());
        return run(new Stare(player, animals, new Vec3(spot.x, y + 1.6, spot.z)));
    }

    private static final class Stare extends Running {
        private final List<Animal> animals;
        private final Vec3 spot;
        private int looked;

        Stare(ServerPlayer player, List<Animal> animals, Vec3 spot) {
            super(player);
            this.animals = animals;
            this.spot = spot;
            for (Animal a : animals) {
                a.getGoalSelector().disableControlFlag(Goal.Flag.MOVE);
                a.getGoalSelector().disableControlFlag(Goal.Flag.LOOK);
            }
        }

        @Override
        boolean tick(ServerLevel level, int age) {
            for (Animal a : animals) {
                if (!a.isAlive()) continue;
                a.getNavigation().stop();
                a.getLookControl().setLookAt(spot.x, spot.y, spot.z, 40f, 40f);
                double dx = spot.x - a.getX();
                double dz = spot.z - a.getZ();
                float yaw = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90f;
                a.setYBodyRot(Mth.approachDegrees(a.yBodyRot, yaw, 12f));
            }
            // Look where they're looking, and for a moment you see what they see. Then he's gone, and they go back to eating.
            Vec3 to = spot.subtract(player.getEyePosition()).multiply(1, 0, 1);
            Vec3 view = player.getViewVector(1f).multiply(1, 0, 1);
            if (age > 30 && to.lengthSqr() > 1 && view.lengthSqr() > 0.01 && view.normalize().dot(to.normalize()) > 0.93) {
                if (++looked == 6) {
                    Vec3 stand = standing(level, player, spot);
                    if (stand != null) shape(player, stand);
                }
                if (looked >= 40) {
                    answered(level, player, "animals", true, null);
                    return false;
                }
                return true;
            }
            if (age == 190) Fx.soundTo(player, spot, ModSounds.COUNT, SoundSource.HOSTILE, 0.8f, 1.0f);
            if (age >= 240) {
                // Nobody looked. Something runs, from there to right behind you.
                answered(level, player, "animals", false, Notice.Why.IGNORED);
                Fx.soundTo(player, Fx.behind(player, 2.0), ModSounds.STALK_STEP, SoundSource.HOSTILE, 1.0f, 0.8f);
                return false;
            }
            return true;
        }

        @Override
        void stop() {
            for (Animal a : animals) {
                a.getGoalSelector().enableControlFlag(Goal.Flag.MOVE);
                a.getGoalSelector().enableControlFlag(Goal.Flag.LOOK);
            }
        }
    }

    // ---- he was listening -------------------------------------------------------------------

    /** A sign on your way, in the dark, with something you said on it. */
    private static boolean signWords(ServerLevel level, ServerPlayer player) {
        Deque<String> said = SAID.get(player.getUUID());
        if (said == null || said.isEmpty() || !StoryDirector.griefingAllowed(level)) return false;
        BlockPos home = StoryDirector.homeOf(player, level);
        List<String> options = new ArrayList<>(said);
        String words = options.get(level.getRandom().nextInt(options.size())).toLowerCase(Locale.ROOT);
        Vec3 view = player.getViewVector(1f);
        Vec3 flat = new Vec3(view.x, 0, view.z);
        if (flat.lengthSqr() < 1e-4) return false;
        flat = flat.normalize();
        for (int d = 12; d <= 20; d += 2) {
            BlockPos around = BlockPos.containing(player.position().add(flat.scale(d)));
            for (BlockPos pos : BlockPos.betweenClosed(around.offset(-2, -3, -2), around.offset(2, 3, 2))) {
                if (!level.getBlockState(pos).isAir() || !level.getBlockState(pos.above()).isAir()) continue;
                if (!level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), net.minecraft.core.Direction.UP)) continue;
                if (!level.getFluidState(pos.below()).isEmpty() || level.getMaxLocalRawBrightness(pos) > 7) continue;
                if (home != null && pos.distSqr(home) < 10 * 10) continue;
                BlockPos at = pos.immutable();
                // Facing you, the way you'd place it yourself.
                float yaw = (float) (Mth.atan2(player.getZ() - (at.getZ() + 0.5), player.getX() - (at.getX() + 0.5)) * Mth.RAD_TO_DEG) - 90f;
                int rotation = net.minecraft.world.level.block.state.properties.RotationSegment.convertToSegment(yaw);
                level.setBlock(at, Blocks.OAK_SIGN.defaultBlockState().setValue(StandingSignBlock.ROTATION, rotation), 3);
                if (level.getBlockEntity(at) instanceof SignBlockEntity sign) {
                    List<String> rows = rows(words);
                    sign.updateText(text -> write(text, rows), net.minecraft.world.level.block.entity.SignTextSlot.FRONT);
                    sign.updateText(text -> write(text, rows), net.minecraft.world.level.block.entity.SignTextSlot.BACK);
                    sign.setWaxed(true);
                }
                SIGN.put(player.getUUID(), at);
                StoryLog.beat(level.getServer(), player, "sign_words");
                return true;
            }
        }
        return false;
    }

    private static SignText write(SignText text, List<String> rows) {
        SignText.Mutable out = text.asMutable();
        for (int i = 0; i < 4; i++) out = out.setLine(i, Component.literal(i < rows.size() ? rows.get(i) : ""));
        return out.asImmutable();
    }

    private static List<String> rows(String words) {
        List<String> rows = new ArrayList<>();
        StringBuilder row = new StringBuilder();
        for (String word : words.split("\\s+")) {
            if (row.length() > 0 && row.length() + 1 + word.length() > 15) {
                rows.add(row.toString());
                row.setLength(0);
                if (rows.size() == 4) return rows;
            }
            if (row.length() > 0) row.append(' ');
            row.append(word.length() > 15 ? word.substring(0, 15) : word);
        }
        if (row.length() > 0 && rows.size() < 4) rows.add(row.toString());
        return rows;
    }

    // ---- he takes a few seconds -------------------------------------------------------------

    /** Black for two seconds. When it comes back, you are where you were twenty seconds ago. */
    private static boolean lostTime(ServerLevel level, ServerPlayer player) {
        if (player.isPassenger() || player.isFallFlying() || player.isSleeping() || player.isInWater()) return false;
        Deque<Vec3> trail = TRAIL.get(player.getUUID());
        if (trail == null || trail.size() < 25) return false;
        List<Vec3> past = new ArrayList<>(trail);
        Vec3 back = past.get(past.size() - 22);
        if (back.distanceToSqr(player.position()) < 8 * 8 || back.distanceToSqr(player.position()) > 60 * 60) return false;
        BlockPos feet = BlockPos.containing(back);
        if (!level.getBlockState(feet).getCollisionShape(level, feet).isEmpty()
                || !level.getBlockState(feet.above()).getCollisionShape(level, feet.above()).isEmpty()
                || level.getBlockState(feet.below()).getCollisionShape(level, feet.below()).isEmpty()
                || !level.getFluidState(feet).isEmpty() || !level.getFluidState(feet.below()).isEmpty()
                || level.getBlockState(feet).is(BlockTags.FIRE)) return false;
        if (!level.noCollision(player, player.getDimensions(player.getPose()).makeBoundingBox(back))) return false;
        return run(new LostTime(player, back));
    }

    private static final class LostTime extends Running {
        private final Vec3 back;

        LostTime(ServerPlayer player, Vec3 back) {
            super(player);
            this.back = back;
        }

        @Override
        boolean tick(ServerLevel level, int age) {
            if (age == 1) {
                Fx.blackout(player, 46);
                Fx.soundTo(player, ModSounds.WINDING_DOWN, SoundSource.AMBIENT, 0.7f, 1.0f);
            } else if (age == 16) {
                player.teleportTo(back.x, back.y, back.z);
                player.resetFallDistance();
            } else if (age == 50) {
                player.sendSystemMessage(Component.literal("...").withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC), true);
                StoryLog.beat(level.getServer(), player, "lost_time");
                return false;
            }
            return true;
        }
    }

    // ---- your door --------------------------------------------------------------------------

    /** Closes the door again after a while, unless you already did or something is standing in it. */
    private static final class DoorShut extends Running {
        static final int AFTER = 20 * 12;
        private final BlockPos door;

        DoorShut(ServerPlayer player, BlockPos door) {
            super(player);
            this.door = door;
        }

        @Override
        boolean tick(ServerLevel level, int age) {
            BlockState state = level.getBlockState(door);
            if (age < AFTER) {
                // You shut it yourself.
                if (age > 5 && state.getBlock() instanceof DoorBlock && !state.getValue(DoorBlock.OPEN)) {
                    answered(level, player, "door", true, null);
                    return false;
                }
                return true;
            }
            if (state.getBlock() instanceof DoorBlock block && state.getValue(DoorBlock.OPEN)
                    && level.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, new AABB(door).inflate(0.6)).isEmpty()) {
                block.setOpen(null, level, state, door, false);
                // It shuts by itself. Whatever opened it isn't outside any more.
                Fx.soundTo(player, Fx.behind(player, 3.0), ModSounds.KNOCK, SoundSource.HOSTILE, 1.0f, 0.8f);
                answered(level, player, "door", false, Notice.Why.HOUSE);
                return false;
            }
            // Someone is in the doorway: wait for them to move.
            return state.getBlock() instanceof DoorBlock && state.getValue(DoorBlock.OPEN) && age < AFTER + 20 * 30;
        }
    }

    /** For the test: where the animals are looking, and the sign with your words. */
    public static @Nullable Vec3 stareSpot() {
        for (Running r : RUNNING) if (r instanceof Stare s) return s.spot;
        return null;
    }

    public static @Nullable BlockPos signOf(ServerPlayer player) {
        return SIGN.get(player.getUUID());
    }

    /** For the test: the next thing comes now, whatever it is. */
    public static void soon(ServerPlayer player) {
        NEXT.put(player.getUUID(), 0L);
    }

    /** For the test: is the door haunt still waiting to shut a door? */
    public static boolean doorWaiting() {
        for (Running r : RUNNING) if (r instanceof DoorShut) return true;
        return false;
    }

    /** A wooden door near you, behind you, opens by itself. Slowly. Nobody comes through. */
    private static boolean door(ServerLevel level, ServerPlayer player) {
        Vec3 view = player.getViewVector(1f);
        BlockPos c = player.blockPosition();
        for (BlockPos pos : BlockPos.betweenClosed(c.offset(-16, -4, -16), c.offset(16, 4, 16))) {
            BlockState state = level.getBlockState(pos);
            if (!(state.getBlock() instanceof DoorBlock door) || !state.is(BlockTags.WOODEN_DOORS)) continue;
            if (state.getValue(DoorBlock.HALF) != DoubleBlockHalf.LOWER || state.getValue(DoorBlock.OPEN)) continue;
            Vec3 to = Vec3.atCenterOf(pos).subtract(player.getEyePosition());
            double dist = to.length();
            if (dist < 4 || dist > 16 || view.dot(to.normalize()) > 0.2) continue;
            if (!level.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, new AABB(pos).inflate(1.5)).isEmpty()) continue;
            BlockPos at = pos.immutable();
            Fx.soundTo(player, Vec3.atCenterOf(at), ModSounds.DOOR_OPEN, SoundSource.BLOCKS, 0.8f, 1.0f);
            door.setOpen(null, level, state, at, true);
            // It doesn't stay open for whatever is out there: a little later it swings shut again on its own.
            return run(new DoorShut(player, at));
        }
        return false;
    }
}
