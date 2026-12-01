package dev.leftbehind.dream;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.leftbehind.LeftBehind;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/**
 * What the witnesses have told, and what became of them: the written record of the dream. The Torn Canvas is
 * restored from it, the endings will read it, and nothing in it ever comes from the optional AI.
 */
public final class LoreLedger extends SavedData {
    /** Not met yet. */
    public static final int UNMET = 0;
    /** Has told their part. He hasn't come for them yet. */
    public static final int TOLD = 1;
    /** He has them. */
    public static final int POSSESSED = 2;
    /** You broke his hold the way that was theirs: they remembered themselves. */
    public static final int FREED = 3;
    /** You held them until he let go. */
    public static final int RESTRAINED = 4;
    /** Killed while he had them. */
    public static final int KILLED = 5;

    public static final Codec<LoreLedger> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.listOf().optionalFieldOf("stage", List.of()).forGetter(l -> toList(l.stage)),
            Codec.INT.listOf().optionalFieldOf("crossing", List.of()).forGetter(l -> toList(l.crossing)),
            Codec.unboundedMap(UUIDUtil.STRING_CODEC, Codec.STRING.listOf()).optionalFieldOf("heard", Map.of())
                    .forGetter(l -> {
                        Map<UUID, List<String>> out = new HashMap<>();
                        l.heard.forEach((k, v) -> out.put(k, List.copyOf(v)));
                        return out;
                    }),
            Codec.BOOL.optionalFieldOf("steve_strip", false).forGetter(l -> l.steveStrip)
    ).apply(i, LoreLedger::new));

    public static final SavedDataType<LoreLedger> TYPE = new SavedDataType<>(
            Identifier.fromNamespaceAndPath(LeftBehind.MOD_ID, "lore_ledger"), LoreLedger::new, CODEC, null);

    private final int[] stage = new int[Witnesses.Who.values().length];
    /** The crossing in which each one's story last moved on. */
    private final int[] crossing = new int[Witnesses.Who.values().length];
    /** Which parts each player has heard with their own ears. */
    private final Map<UUID, Set<String>> heard = new HashMap<>();
    /** The strip the Cartographer found has been put back in the canvas. */
    private boolean steveStrip;

    public LoreLedger() {}

    private LoreLedger(List<Integer> stage, List<Integer> crossing, Map<UUID, List<String>> heard, boolean steveStrip) {
        this.steveStrip = steveStrip;
        for (int i = 0; i < this.stage.length && i < stage.size(); i++) this.stage[i] = stage.get(i);
        for (int i = 0; i < this.crossing.length && i < crossing.size(); i++) this.crossing[i] = crossing.get(i);
        heard.forEach((k, v) -> this.heard.put(k, new LinkedHashSet<>(v)));
    }

    private static List<Integer> toList(int[] a) {
        List<Integer> out = new ArrayList<>();
        for (int v : a) out.add(v);
        return out;
    }

    public static LoreLedger get(MinecraftServer server) {
        return server.getDataStorage().computeIfAbsent(TYPE);
    }

    public int stage(Witnesses.Who who) {
        return stage[who.ordinal()];
    }

    public int crossing(Witnesses.Who who) {
        return crossing[who.ordinal()];
    }

    public void set(Witnesses.Who who, int stage, int crossing) {
        this.stage[who.ordinal()] = stage;
        this.crossing[who.ordinal()] = crossing;
        setDirty();
    }

    /** Their story is over, one way or another. */
    public boolean settled(Witnesses.Who who) {
        int s = stage(who);
        return s == FREED || s == RESTRAINED || s == KILLED;
    }

    public boolean told(Witnesses.Who who) {
        return stage(who) >= TOLD;
    }

    public boolean saved(Witnesses.Who who) {
        int s = stage(who);
        return s == FREED || s == RESTRAINED;
    }

    /**
     * The Torn Canvas, as a mask of restored strips (bit 0 Steve, 1 Rana, 2 Black Steve, 3 Beast Boy). Each
     * witness's testimony restores their own strip; the Cartographer, who never knew Steve, finds his, and someone
     * has to carry it home and put it back. A strip whose witness was killed tears again.
     */
    public int canvas() {
        int mask = 0;
        for (Witnesses.Who who : Witnesses.Who.values()) {
            if (who == Witnesses.Who.CARTOGRAPHER ? steveStrip : told(who)) {
                if (stage(who) != KILLED) mask |= 1 << who.strip;
            }
        }
        return mask;
    }

    public boolean steveStrip() {
        return steveStrip;
    }

    public void placeSteveStrip() {
        steveStrip = true;
        setDirty();
    }

    public void heard(UUID player, String part) {
        if (heard.computeIfAbsent(player, k -> new LinkedHashSet<>()).add(part)) setDirty();
    }

    public boolean hasHeard(UUID player, String part) {
        Set<String> s = heard.get(player);
        return s != null && s.contains(part);
    }

    /** Everything back to how it was before anyone met them. */
    public void reset() {
        java.util.Arrays.fill(stage, UNMET);
        java.util.Arrays.fill(crossing, 0);
        heard.clear();
        steveStrip = false;
        setDirty();
    }
}
