package dev.leftbehind.today;

import dev.leftbehind.entity.OriginalSteve;
import dev.leftbehind.memory.SteveMemory;
import dev.leftbehind.story.Reactions;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import org.jspecify.annotations.Nullable;

/**
 * What Steve notices by himself: the first time he stands in front of something that came after his time, or that one of your
 * mods brought. Once per thing, and with a good pause in between, so it stays something he says and doesn't become a tour.
 */
public final class Eyes {
    private Eyes() {}

    /** Seconds between two such remarks: about a thing he has a line for, and about one he only knows from his list. */
    private static final int PAUSE = 100;
    private static final int LONG_PAUSE = 220;
    /** How many of an update's things he points out just because they're new. */
    private static final int PER_UPDATE = 3;

    /** Once a second. */
    public static void second(ServerLevel level, OriginalSteve steve, SteveMemory memory) {
        long now = level.getGameTime();
        if (now < memory.counter("cd_new_sight") || memory.sanity < 35f || steve.down()) return;
        ServerPlayer player = null;
        for (ServerPlayer p : level.players()) {
            if (!p.isSpectator() && p.isAlive() && p.distanceToSqr(steve) < 14 * 14 && steve.hasLineOfSight(p)) player = p;
        }
        if (player == null || player.getHealth() < 10f || player.getLastHurtByMob() != null && player.tickCount - player.getLastHurtByMobTimestamp() < 200) return;
        if (sight(level, steve, memory, player) || muse(level, steve, memory, player)) return;
    }

    private static boolean sight(ServerLevel level, OriginalSteve steve, SteveMemory memory, ServerPlayer player) {
        RandomSource random = level.getRandom();
        // Creatures first: they walk off.
        for (Mob mob : level.getEntitiesOfClass(Mob.class, steve.getBoundingBox().inflate(14, 6, 14), m -> m != steve && m.isAlive() && !m.isInvisible())) {
            EntityType<?> type = mob.getType();
            Identifier id = BuiltInRegistries.ENTITY_TYPE.getKey(type);
            if (memory.flag("met:" + id) || ours(id) || !steve.hasLineOfSight(mob)) continue;
            if (notice(steve, memory, id, true, mob instanceof Enemy ? "mod_see_foe" : "mod_see_friend", type.getDescription().getString(), random)) {
                steve.getLookControl().setLookAt(mob);
                return true;
            }
        }
        // What you hold and wear.
        List<ItemStack> stacks = new ArrayList<>(List.of(player.getMainHandItem(), player.getOffhandItem()));
        for (EquipmentSlot slot : EquipmentSlot.values()) if (slot.isArmor()) stacks.add(player.getItemBySlot(slot));
        for (ItemStack stack : stacks) {
            if (stack.isEmpty()) continue;
            Identifier id = BuiltInRegistries.ITEM.getKey(stack.getItem());
            if (memory.flag("met:" + id) || ours(id)) continue;
            if (notice(steve, memory, id, false, "mod_see_item", stack.getItem().getName(stack).getString(), random)) return true;
        }
        // The block you look at, and a few of the ones around.
        if (player.pick(8, 1f, false) instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK && block(level, steve, memory, hit.getBlockPos(), random)) return true;
        BlockPos at = player.blockPosition();
        for (int i = 0; i < 40; i++) {
            BlockPos p = at.offset(random.nextInt(15) - 7, random.nextInt(7) - 2, random.nextInt(15) - 7);
            if (level.getBlockState(p).isAir() || !open(level, p)) continue;
            if (block(level, steve, memory, p, random)) return true;
        }
        if (level.getGameTime() % 160 >= 20) return false;
        // Where you are.
        Identifier biome = level.getBiome(at).unwrapKey().map(k -> k.identifier()).orElse(null);
        if (biome != null && !ours(biome) && place(steve, memory, "biome:", biome, TodayBook.get().thing("biome:" + biome.getPath()), "mod_see_land", random)) return true;
        for (Map.Entry<Structure, ?> e : level.structureManager().getAllStructuresAt(at).entrySet()) {
            Identifier id = level.registryAccess().lookupOrThrow(Registries.STRUCTURE).getKey(e.getKey());
            if (id == null || ours(id) || !level.structureManager().getStructureWithPieceAt(at, holder -> holder.value() == e.getKey()).isValid()) continue;
            if (place(steve, memory, "structure:", id, TodayBook.get().structure(id.getPath()), "mod_see_place", random)) return true;
        }
        return false;
    }

    /** Something he could see: not buried in the rock. */
    private static boolean open(ServerLevel level, BlockPos p) {
        for (net.minecraft.core.Direction d : net.minecraft.core.Direction.values()) if (!level.getBlockState(p.relative(d)).canOcclude()) return true;
        return false;
    }

    private static boolean block(ServerLevel level, OriginalSteve steve, SteveMemory memory, BlockPos p, RandomSource random) {
        BlockState state = level.getBlockState(p);
        Identifier id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        return !memory.flag("met:" + id) && !ours(id) && notice(steve, memory, id, false, "mod_see_block", state.getBlock().getName().getString(), random);
    }

    private static boolean ours(Identifier id) {
        return id.getNamespace().equals("leftbehind") || id.getNamespace().equals("dread");
    }

    private static boolean notice(OriginalSteve steve, SteveMemory memory, Identifier id, boolean creature, String modPool, String name, RandomSource random) {
        Ages.Age age = Ages.age(id, creature);
        if (age == Ages.Age.OLD || age == Ages.Age.UNKNOWN) return false;
        TodayBook book = TodayBook.get();
        if (age == Ages.Age.MOD) return fromMod(steve, memory, id, modPool, name, random);
        TodayBook.Thing thing = book.thing(id.toString());
        if (thing != null) return say(steve, memory, "met:" + id, thing, random);
        String since = creature ? Ages.creature(id) : Ages.thing(id);
        if (age != Ages.Age.NEW || since == null) return false;
        // New, and nothing more to say about it than that. Not for all sixty kinds of new stairs.
        if (memory.counter("new_" + since) >= PER_UPDATE) return false;
        if (!Reactions.remark(steve, "sight", 5, book.pool("see_new").toArray(new String[0]))) return false;
        memory.setFlag("met:" + id);
        memory.setCounter("new_" + since, memory.counter("new_" + since) + 1);
        pause(steve, memory, LONG_PAUSE);
        return true;
    }

    /** One of a mod's things: once per mod and kind of thing, not once per block. */
    private static boolean fromMod(OriginalSteve steve, SteveMemory memory, Identifier id, String pool, String name, RandomSource random) {
        String key = pool + ":" + id.getNamespace();
        if (memory.flag(key)) return false;
        List<String> lines = TodayBook.get().pool(pool);
        if (lines.isEmpty()) return false;
        String line = lines.get(random.nextInt(lines.size()));
        name = dev.leftbehind.talk.Today.sentence(name);
        if (!Reactions.remarkAs(steve, "sight", 5, line + " " + name + ", from " + Mods.name(id.getNamespace()) + ".", line)) return false;
        memory.setFlag(key);
        memory.setFlag("met:" + id);
        pause(steve, memory, LONG_PAUSE);
        return true;
    }

    private static boolean place(OriginalSteve steve, SteveMemory memory, String kind, Identifier id, TodayBook.@Nullable Thing thing, String modPool, RandomSource random) {
        if (memory.flag("met:" + kind + id)) return false;
        if (!id.getNamespace().equals("minecraft")) return fromMod(steve, memory, id, modPool, id.getPath().substring(id.getPath().lastIndexOf('/') + 1).replace('_', ' '), random);
        return thing != null && say(steve, memory, "met:" + kind + id, thing, random);
    }

    private static boolean say(OriginalSteve steve, SteveMemory memory, String flag, TodayBook.Thing thing, RandomSource random) {
        // Another part of the same thing (the log after the leaves) was enough.
        for (String id : thing.ids()) if (memory.flag("met:" + id)) {
            memory.setFlag(flag);
            return false;
        }
        List<String> lines = thing.see().isEmpty() ? thing.say() : thing.see();
        if (lines.isEmpty() || !Reactions.remark(steve, "sight", 5, lines.toArray(new String[0]))) return false;
        memory.setFlag(flag);
        for (String id : thing.ids()) memory.setFlag("met:" + id);
        pause(steve, memory, thing.see().isEmpty() ? LONG_PAUSE : PAUSE);
        return true;
    }

    private static void pause(OriginalSteve steve, SteveMemory memory, int seconds) {
        memory.setCounter("cd_new_sight", steve.level().getGameTime() + seconds * 20L);
        memory.setDirty();
    }

    // ---- when it's quiet -----------------------------------------------------------------------------

    /** Now and then, with nothing going on: that you have mods, what he thinks of one of them, how it was in his day. */
    private static boolean muse(ServerLevel level, OriginalSteve steve, SteveMemory memory, ServerPlayer player) {
        long now = level.getGameTime();
        // Not the first thing he says when he meets you.
        if (memory.counter("cd_today_muse") == 0) memory.setCounter("cd_today_muse", now + 20 * 75);
        if (now < memory.counter("cd_today_muse") || level.isDarkOutside() || level.getRandom().nextInt(20) != 0) return false;
        TodayBook book = TodayBook.get();
        RandomSource random = level.getRandom();
        List<Mods.Mod> mods = Mods.list();
        List<Mods.Mod> known = new ArrayList<>();
        boolean changes = false;
        for (Mods.Mod m : mods) {
            changes |= m.adds();
            if (!book.mod(m.id()).isEmpty()) {
                TodayBook.Kind kind = Mods.kind(m);
                changes |= kind == null || !kind.id().equals("speed") && !kind.id().equals("looks") && !kind.id().equals("screen");
                if (!memory.flag("met:mod:" + m.id())) known.add(m);
            }
        }
        boolean said;
        if (changes && !memory.flag("mods_said")) {
            said = Reactions.remark(steve, "today", 60, book.pool("mods_first").toArray(new String[0]));
            if (said) memory.setFlag("mods_said");
        } else if (!known.isEmpty() && random.nextBoolean()) {
            Mods.Mod m = known.get(random.nextInt(known.size()));
            String line = book.mod(m.id()).get(random.nextInt(book.mod(m.id()).size()));
            said = Reactions.remarkAs(steve, "today", 60, m.name() + ". " + line, line);
            if (said) memory.setFlag("met:mod:" + m.id());
        } else {
            TodayBook.Update current = Ages.current();
            if (current != null && !memory.flag("met:update:" + current.version())) {
                String line = current.say().get(random.nextInt(current.say().size()));
                said = Reactions.remarkAs(steve, "today", 60, current.version() + ". " + line, line);
                if (said) memory.setFlag("met:update:" + current.version());
            } else {
                said = Reactions.remark(steve, "today", 60, book.pool("old_days").toArray(new String[0]));
            }
        }
        if (said) memory.setCounter("cd_today_muse", now + 20 * (600 + random.nextInt(600)));
        return said;
    }
}
