package dev.leftbehind.dream;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.leftbehind.LeftBehind;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import org.jspecify.annotations.Nullable;

/**
 * Who went into the dream, how far it has got, and what has been found there. Saved with the world, so a crossing
 * survives a server restart. The dream itself remembers everything else: it is a real place, and what you change
 * there stays changed.
 */
public final class Expedition extends SavedData {
    public static final int NONE = 0;
    /** Waking up in the house: the first cutscene. */
    public static final int ARRIVING = 1;
    /** The long afternoon. */
    public static final int EXPLORING = 2;
    /** The dream is ending: a crossing point has woken up, and the light is going. */
    public static final int FADING = 3;
    /** Night in the dream. He is looking for you now. */
    public static final int CLOSING = 4;
    /** At the middle, with him: the final confrontation (see Finale). The afternoon waits. */
    public static final int FINALE = 5;
    /** Woken up somewhere that only looks like home (see FalseHome). */
    public static final int FALSE_HOME = 6;

    public static final int IN = 0;
    /** Died in there. Out of this expedition. */
    public static final int DROPPED = 1;
    /** Woke up: came back through a crossing point. */
    public static final int WOKE = 2;

    public static final class Member {
        static final Codec<Member> CODEC = RecordCodecBuilder.create(i -> i.group(
                UUIDUtil.STRING_CODEC.fieldOf("id").forGetter(m -> m.id),
                GlobalPos.CODEC.optionalFieldOf("home").forGetter(m -> Optional.ofNullable(m.home)),
                Codec.INT.optionalFieldOf("state", IN).forGetter(m -> m.state)
        ).apply(i, (id, home, state) -> new Member(id, home.orElse(null), state)));

        public final UUID id;
        /** The bed they fell asleep in. */
        public final @Nullable GlobalPos home;
        public int state;

        Member(UUID id, @Nullable GlobalPos home, int state) {
            this.id = id;
            this.home = home;
            this.state = state;
        }
    }

    public static final Codec<Expedition> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.optionalFieldOf("crossings", 0).forGetter(e -> e.crossings),
            Codec.INT.optionalFieldOf("failed", 0).forGetter(e -> e.failed),
            Codec.BOOL.optionalFieldOf("active", false).forGetter(e -> e.active),
            Codec.INT.optionalFieldOf("phase", NONE).forGetter(e -> e.phase),
            Codec.LONG.optionalFieldOf("phase_start", 0L).forGetter(e -> e.phaseStart),
            Member.CODEC.listOf().optionalFieldOf("members", List.of()).forGetter(e -> e.members),
            Codec.STRING.optionalFieldOf("awake").forGetter(e -> Optional.ofNullable(e.awake)),
            Codec.STRING.listOf().optionalFieldOf("found", List.of()).forGetter(e -> List.copyOf(e.found)),
            GlobalPos.CODEC.optionalFieldOf("steve_home").forGetter(e -> Optional.ofNullable(e.steveHome)),
            Codec.BOOL.optionalFieldOf("steve_out", false).forGetter(e -> e.steveOut)
    ).apply(i, Expedition::new));

    public static final SavedDataType<Expedition> TYPE = new SavedDataType<>(
            Identifier.fromNamespaceAndPath(LeftBehind.MOD_ID, "expedition"), Expedition::new, CODEC, null);

    /** How many crossings have started, ever. */
    public int crossings;
    public int failed;
    public boolean active;
    public int phase;
    public long phaseStart;
    public final List<Member> members;
    /** The id of the crossing point that is awake ("E1"), if one is. */
    public @Nullable String awake;
    /** Places found in the dream: "house", "pyramid", "middle", "walls", and regions. */
    public final Set<String> found;
    public @Nullable GlobalPos steveHome;
    /** Steve has woken up (or been pulled out) during this expedition. */
    public boolean steveOut;

    public Expedition() {
        this(0, 0, false, NONE, 0L, List.of(), Optional.empty(), List.of(), Optional.empty(), false);
    }

    private Expedition(int crossings, int failed, boolean active, int phase, long phaseStart, List<Member> members,
                       Optional<String> awake, List<String> found, Optional<GlobalPos> steveHome, boolean steveOut) {
        this.crossings = crossings;
        this.failed = failed;
        this.active = active;
        this.phase = phase;
        this.phaseStart = phaseStart;
        this.members = new ArrayList<>(members);
        this.awake = awake.orElse(null);
        this.found = new LinkedHashSet<>(found);
        this.steveHome = steveHome.orElse(null);
        this.steveOut = steveOut;
    }

    public static Expedition get(MinecraftServer server) {
        return server.getDataStorage().computeIfAbsent(TYPE);
    }

    public @Nullable Member member(UUID id) {
        for (Member m : members) if (m.id.equals(id)) return m;
        return null;
    }

    public boolean isIn(UUID id) {
        Member m = member(id);
        return active && m != null && m.state == IN;
    }

    public void add(UUID id, @Nullable GlobalPos home) {
        members.removeIf(m -> m.id.equals(id));
        members.add(new Member(id, home, IN));
        setDirty();
    }

    public void setPhase(int phase, long now) {
        this.phase = phase;
        this.phaseStart = now;
        setDirty();
    }

    public boolean find(String what) {
        boolean added = found.add(what);
        if (added) setDirty();
        return added;
    }

    public DreamWorld.@Nullable Crossing awakeCrossing() {
        return awake == null ? null : DreamWorld.Crossing.byId(awake);
    }

    public @Nullable BlockPos awakePos() {
        DreamWorld.Crossing c = awakeCrossing();
        return c == null ? null : c.pos();
    }

    /** A new cycle (It's All a Dream): as if nobody had ever crossed. */
    public void reset() {
        crossings = 0;
        failed = 0;
        active = false;
        phase = NONE;
        members.clear();
        awake = null;
        found.clear();
        steveHome = null;
        steveOut = false;
        setDirty();
    }

    /** Ends the expedition. Members and what was found stay for the record. */
    public void close() {
        active = false;
        phase = NONE;
        awake = null;
        setDirty();
    }
}
