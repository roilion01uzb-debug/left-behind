package dev.leftbehind.story;

import dev.leftbehind.entity.OriginalSteve;
import dev.leftbehind.entity.SteveHome;
import dev.leftbehind.memory.AngerStage;
import dev.leftbehind.memory.SteveMemory;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.Container;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.PlayerEnderChestContainer;
import net.minecraft.world.inventory.ShulkerBoxMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Steve looks at what you're holding, and over your shoulder when you open a chest near him. Mostly he only looks. Now and
 * then he has something to say about it, once. He never takes anything out, but he does remember what he saw where, so he
 * can tell you which chest your iron is in.
 */
public final class Glances {
    /** Which container each player has open, since when, and where it stands. */
    private static final class Open {
        final int menu;
        final @Nullable BlockPos at;
        int ticks;
        boolean seen;

        Open(int menu, @Nullable BlockPos at) {
            this.menu = menu;
            this.at = at;
        }
    }

    private static final Map<UUID, Open> OPEN = new HashMap<>();
    private static final Map<UUID, Item> HELD = new HashMap<>();
    private static final String CHEST = "chest_at:";
    /** Chests he remembers, and kinds of things he remembers in each. */
    private static final int CHESTS = 24;
    private static final int THINGS = 12;

    private Glances() {}

    public static void reset() {
        OPEN.clear();
        HELD.clear();
    }

    private static boolean interested(OriginalSteve steve, SteveMemory memory, ServerPlayer you) {
        return you.isAlive() && !you.isSpectator() && !steve.down() && steve.getTarget() == null && !memory.mood().inEpisode()
                && !memory.anger(you.getUUID()).atLeast(AngerStage.RESENTMENT) && steve.distanceToSqr(you) < 9 * 9 && steve.hasLineOfSight(you);
    }

    // ---- what's in your chest ---------------------------------------------------------------------------------

    /** Every tick, for the players near him. */
    public static void tick(ServerLevel level, OriginalSteve steve, SteveMemory memory) {
        for (ServerPlayer you : level.players()) {
            AbstractContainerMenu menu = you.containerMenu;
            boolean box = menu instanceof ChestMenu || menu instanceof ShulkerBoxMenu;
            Open open = OPEN.get(you.getUUID());
            if (!box) {
                if (open != null) OPEN.remove(you.getUUID());
                continue;
            }
            if (open == null || open.menu != menu.containerId) {
                open = new Open(menu.containerId, lookedAt(you));
                OPEN.put(you.getUUID(), open);
            }
            open.ticks++;
            if (open.at == null || !interested(steve, memory, you)) continue;
            // He looks in for as long as it's new to him, and back at you now and then.
            if (open.ticks < 70) {
                Vec3 in = Vec3.atCenterOf(open.at);
                if (open.ticks % 40 < 30) steve.getLookControl().setLookAt(in.x, in.y, in.z);
                else steve.getLookControl().setLookAt(you);
            }
            if (open.ticks == 34 && !open.seen) {
                open.seen = true;
                List<ItemStack> inside = inside(menu);
                boolean yours = !(menu instanceof ChestMenu c && c.getContainer() instanceof PlayerEnderChestContainer);
                if (yours) remember(memory, open.at, inside);
                boolean spoke = false;
                for (String topic : topics(level, memory, open.at, inside, !yours)) {
                    if (WitBook.say(steve, topic, Manners.Why.QUIP, 420)) {
                        spoke = true;
                        break;
                    }
                }
                if (!spoke) Manners.gesture(steve, inside.isEmpty() ? "shrug" : "look");
            }
        }
        OPEN.keySet().removeIf(id -> level.getServer().getPlayerList().getPlayer(id) == null);
    }

    private static @Nullable BlockPos lookedAt(ServerPlayer you) {
        return you.pick(6, 1f, false) instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK
                && you.level().getBlockEntity(hit.getBlockPos()) != null ? hit.getBlockPos().immutable() : null;
    }

    /** The box's own slots, not your pockets (which come last in the menu). */
    private static List<ItemStack> inside(AbstractContainerMenu menu) {
        List<ItemStack> out = new ArrayList<>();
        int size = menu instanceof ChestMenu c ? c.getContainer().getContainerSize() : menu.slots.size() - 36;
        for (int i = 0; i < size && i < menu.slots.size(); i++) {
            ItemStack s = menu.getSlot(i).getItem();
            if (!s.isEmpty()) out.add(s);
        }
        return out;
    }

    private static int count(List<ItemStack> in, Predicate<ItemStack> what) {
        int n = 0;
        for (ItemStack s : in) if (what.test(s)) n += s.getCount();
        return n;
    }

    private static boolean head(ItemStack s) {
        return s.is(Items.PLAYER_HEAD) || s.is(Items.ZOMBIE_HEAD) || s.is(Items.SKELETON_SKULL) || s.is(Items.CREEPER_HEAD) || s.is(Items.PIGLIN_HEAD);
    }

    /** Everything worth a word about what's in there, the most worth it first. */
    static List<String> topics(ServerLevel level, SteveMemory memory, BlockPos at, List<ItemStack> in, boolean ender) {
        List<String> t = new ArrayList<>();
        if (ender) {
            t.add("chest_ender");
            return t;
        }
        BlockPos home = SteveHome.center(memory);
        if (home != null && SteveHome.built(memory) && home.distSqr(at) < 7 * 7) {
            t.add("chest_mine");
            return t;
        }
        if (in.isEmpty()) {
            t.add("chest_empty");
            return t;
        }
        int things = 0;
        for (ItemStack s : in) things += s.getCount();
        int tnt = count(in, s -> s.is(Items.TNT));
        int food = count(in, s -> s.has(DataComponents.FOOD) && !s.is(Items.ROTTEN_FLESH));
        int withers = count(in, s -> s.is(Items.WITHER_SKELETON_SKULL));
        if (tnt >= 8 && food > 0) t.add("chest_tnt_food");
        if (tnt >= 8) t.add("chest_tnt");
        if (count(in, Glances::head) > 0) t.add("chest_head");
        if (withers == 1 || withers == 2) t.add("chest_wither");
        if (count(in, s -> s.is(dev.leftbehind.registry.ModItems.OLD_ROSE)) > 0) t.add("chest_roses");
        if (count(in, s -> s.is(Items.POPPY) || s.is(Items.DANDELION)) == 1 && memory.flag("gave_flower")) t.add("chest_gift");
        if (count(in, s -> s.is(Items.DIAMOND)) >= 5 || count(in, s -> s.is(Items.NETHERITE_INGOT) || s.is(Items.DIAMOND_BLOCK)) > 0) t.add("chest_diamonds");
        if (count(in, s -> s.is(Items.OBSIDIAN)) >= 10 && level.dimension() == net.minecraft.world.level.Level.OVERWORLD) t.add("chest_obsidian");
        if (count(in, s -> s.has(DataComponents.JUKEBOX_PLAYABLE)) > 0) t.add("chest_discs");
        if (things == 1) t.add("chest_one");
        if (count(in, s -> s.is(Items.ROTTEN_FLESH)) >= 16) t.add("chest_flesh");
        if (count(in, s -> s.is(Items.BONE)) >= 24) t.add("chest_bones");
        if (count(in, s -> s.isDamageableItem() && s.getDamageValue() > s.getMaxDamage() * 0.9) >= 3) t.add("chest_worn_out");
        if (count(in, s -> s.is(Items.COBBLESTONE) || s.is(Items.COBBLED_DEEPSLATE)) >= 256) t.add("chest_cobblestone");
        if (count(in, s -> s.is(Items.DIRT)) >= 128) t.add("chest_dirt");
        if (count(in, s -> s.is(Items.WHEAT_SEEDS) || s.is(Items.BEETROOT_SEEDS) || s.is(Items.MELON_SEEDS) || s.is(Items.PUMPKIN_SEEDS)) >= 64) t.add("chest_seeds");
        if (count(in, s -> s.is(ItemTags.SAPLINGS)) >= 32) t.add("chest_saplings");
        if (count(in, s -> s.is(ItemTags.WOOL)) >= 96) t.add("chest_wool");
        if (food >= 128) t.add("chest_food");
        if (count(in, s -> s.is(Items.ENCHANTED_BOOK) || s.is(Items.BOOK)) >= 6) t.add("chest_books");
        long kinds = in.stream().map(ItemStack::getItem).distinct().count();
        if (kinds >= 18) t.add("chest_messy");
        if (in.size() >= 12 && kinds <= 2) t.add("chest_sorted");
        return t;
    }

    // ---- which chest it was in -------------------------------------------------------------------------------------

    private static void remember(SteveMemory memory, BlockPos at, List<ItemStack> in) {
        Map<String, Integer> found = new LinkedHashMap<>();
        for (ItemStack s : in) found.merge(BuiltInRegistries.ITEM.getKey(s.getItem()).toString(), s.getCount(), Integer::sum);
        String key = CHEST + at.getX() + "," + at.getY() + "," + at.getZ();
        // Seen last, remembered longest.
        memory.learned.remove(key);
        if (!found.isEmpty()) {
            List<String> things = new ArrayList<>();
            found.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue()).limit(THINGS).forEach(e -> things.add(e.getKey()));
            memory.learned.put(key, String.join(" ", things));
            List<String> chests = new ArrayList<>();
            for (String k : memory.learned.keySet()) if (k.startsWith(CHEST)) chests.add(k);
            for (int i = 0; i < chests.size() - CHESTS; i++) if (!chests.get(i).equals(key)) memory.learned.remove(chests.get(i));
        }
        memory.setDirty();
    }

    /** The nearest chest he saw this in, or null. A chest that's gone, he forgets. */
    public static @Nullable BlockPos chestWith(ServerLevel level, SteveMemory memory, BlockPos from, Predicate<Item> what) {
        BlockPos best = null;
        for (Map.Entry<String, String> e : List.copyOf(memory.learned.entrySet())) {
            if (!e.getKey().startsWith(CHEST)) continue;
            String[] xyz = e.getKey().substring(CHEST.length()).split(",");
            BlockPos at = new BlockPos(Integer.parseInt(xyz[0]), Integer.parseInt(xyz[1]), Integer.parseInt(xyz[2]));
            if (level.hasChunkAt(at) && !(level.getBlockEntity(at) instanceof Container)) {
                memory.learned.remove(e.getKey());
                memory.setDirty();
                continue;
            }
            for (String id : e.getValue().split(" ")) {
                net.minecraft.resources.Identifier key = net.minecraft.resources.Identifier.tryParse(id);
                if (key != null && BuiltInRegistries.ITEM.getOptional(key).filter(what).isPresent()
                        && (best == null || at.distSqr(from) < best.distSqr(from))) best = at;
            }
        }
        return best;
    }

    // ---- what's in your hand -------------------------------------------------------------------------------------------

    /** Once a second. */
    public static void hands(ServerLevel level, OriginalSteve steve, SteveMemory memory, ServerPlayer you) {
        if (!interested(steve, memory, you)) return;
        ItemStack held = you.getMainHandItem();
        Item before = HELD.put(you.getUUID(), held.getItem());
        // Something else in your hand: he has a look at it.
        if (before != null && before != held.getItem() && !held.isEmpty() && steve.getRandom().nextInt(4) == 0) {
            steve.getLookControl().setLookAt(you.getX(), you.getY() + you.getBbHeight() * 0.6, you.getZ());
        }
        // Not while you're only passing it through your hands.
        if (before != held.getItem()) return;
        String topic = held(level, memory, you, held);
        if (topic == null) topic = worn(you);
        if (topic != null) WitBook.say(steve, topic, topic.equals("hand_worn_out") ? Manners.Why.QUIP : Manners.Why.REMARK, topic.equals("hand_worn_out") ? 3600 : 600);
    }

    private static @Nullable String held(ServerLevel level, SteveMemory memory, ServerPlayer you, ItemStack s) {
        if (s.isEmpty()) return null;
        if (s.isDamageableItem() && s.getMaxDamage() >= 50 && s.getMaxDamage() - s.getDamageValue() <= 5) return "hand_worn_out";
        if (s.is(Items.LAVA_BUCKET)) return indoors(level, you) ? "hand_lava_indoors" : null;
        if (s.is(Items.WOODEN_SWORD)) return level.getOverworldClockTime() / 24000L >= 5 ? "hand_wooden_sword" : null;
        if (s.is(Items.GOLDEN_PICKAXE) || s.is(Items.GOLDEN_AXE) || s.is(Items.GOLDEN_SHOVEL) || s.is(Items.GOLDEN_SWORD)) return "hand_gold_tool";
        if (s.is(Items.DIAMOND_HOE)) return "hand_diamond_hoe";
        if (s.is(Items.NETHERITE_HOE)) return "hand_netherite_hoe";
        if (s.is(Items.FLINT_AND_STEEL)) return "hand_flint_and_steel";
        if (s.is(Items.TNT)) return "hand_tnt";
        if (s.is(Items.FISHING_ROD)) return "hand_fishing_rod";
        if (s.is(Items.LEAD)) return "hand_lead";
        if (s.is(Items.SADDLE)) return "hand_saddle";
        if (s.is(Items.EGG)) return "hand_egg";
        if (s.is(Items.NAME_TAG)) return "hand_name_tag";
        if (s.is(Items.BONE)) return "hand_bone";
        if (head(s)) return "hand_head";
        return null;
    }

    private static @Nullable String worn(ServerPlayer you) {
        ItemStack head = you.getItemBySlot(EquipmentSlot.HEAD);
        if (head.is(Items.CARVED_PUMPKIN)) return "wear_pumpkin";
        ItemStack chest = you.getItemBySlot(EquipmentSlot.CHEST), legs = you.getItemBySlot(EquipmentSlot.LEGS);
        if (chest.is(Items.LEATHER_CHESTPLATE) && legs.is(Items.LEATHER_LEGGINGS)) return "wear_leather";
        if (you.getArmorValue() >= 20) return "wear_best";
        return null;
    }

    /** Under a roof somebody built. */
    private static boolean indoors(ServerLevel level, ServerPlayer you) {
        if (level.canSeeSky(you.blockPosition().above())) return false;
        int built = 0;
        for (BlockPos p : BlockPos.betweenClosed(you.blockPosition().offset(-4, -1, -4), you.blockPosition().offset(4, 4, 4))) {
            if (level.getBlockState(p).is(BlockTags.PLANKS) || level.getBlockState(p).is(BlockTags.LOGS)) built++;
        }
        return built >= 12;
    }

    // ---- what you eat -----------------------------------------------------------------------------------------------------

    /** You just ate something. */
    public static void ate(ServerPlayer you, ItemStack food) {
        ServerLevel level = you.level();
        OriginalSteve steve = StoryDirector.findSteve(level);
        SteveMemory memory = SteveMemory.get(level.getServer());
        if (steve == null || !interested(steve, memory, you)) return;
        String topic = food.is(Items.ROTTEN_FLESH) ? "rotten_flesh" : food.is(Items.CHICKEN) ? "raw_chicken" : food.is(Items.SPIDER_EYE) ? "spider_eye"
                : food.is(Items.PUFFERFISH) ? "pufferfish" : food.is(Items.POISONOUS_POTATO) ? "poisonous_potato" : null;
        if (topic != null) WitBook.say(steve, topic, Manners.Why.QUIP, 60);
    }
}
