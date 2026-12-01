package dev.leftbehind.dream;

import dev.leftbehind.memory.SteveMemory;
import dev.leftbehind.registry.ModItems;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * The journal's "Before the next crossing" page: is he ready, what you're carrying, what's waiting in there, and the
 * rules of the Last Crossing. Read, never said (it isn't in the voice script's list).
 */
public final class Preparation {
    /** Food worth taking: in there nothing heals on its own while it matters most. */
    private static final int FOOD = 10;

    private Preparation() {}

    public static List<Component> lines(ServerPlayer player) {
        MinecraftServer server = player.level().getServer();
        SteveMemory memory = SteveMemory.get(server);
        List<Component> out = new ArrayList<>();
        out.add(Component.literal("Before the next crossing").withStyle(ChatFormatting.WHITE, ChatFormatting.BOLD));

        // Him.
        String seems = Aftermath.howHeSeems(server);
        if (memory.flag("steve_gone")) {
            out.add(Component.literal("Steve: gone. There won't be another crossing with him.").withStyle(ChatFormatting.DARK_RED));
            return out;
        }
        String no = Crossing.notReady(player);
        if (seems != null) {
            out.add(Component.literal("Steve: not ready. " + seems).withStyle(ChatFormatting.YELLOW));
        } else if (no == null) {
            out.add(Component.literal("Steve: ready. Ask him to sleep after dark, with a bed for each of you under a roof.").withStyle(ChatFormatting.GREEN));
        } else {
            out.add(Component.literal("Steve: not yet. \"" + no + "\"").withStyle(ChatFormatting.YELLOW));
        }

        // What you're carrying.
        Inventory inv = player.getInventory();
        int food = 0;
        int bandages = 0;
        boolean light = false;
        boolean weapon = false;
        boolean finder = false;
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack stack = inv.getItem(i);
            if (stack.isEmpty()) continue;
            if (stack.has(DataComponents.FOOD) && !stack.is(Items.ROTTEN_FLESH) && !stack.is(Items.SPIDER_EYE)) food += stack.getCount();
            if (stack.is(ModItems.WOVEN_BANDAGE)) bandages += stack.getCount();
            if (stack.is(Items.TORCH) || stack.is(Items.LANTERN) || stack.is(ModItems.AMBER_LANTERN)) light = true;
            if (stack.is(ItemTags.SWORDS) || stack.is(ItemTags.AXES) || stack.is(Items.BOW) || stack.is(Items.CROSSBOW)
                    || stack.is(ModItems.BLACK_STEVES_HAMMER)) {
                weapon = true;
            }
            if (stack.is(ModItems.RETURN_BELL) || stack.is(ModItems.FADED_COMPASS)) finder = true;
        }
        int armor = 0;
        for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            if (!player.getItemBySlot(slot).isEmpty()) armor++;
        }
        out.add(Component.literal("Your pack").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
        out.add(check(food >= FOOD, "Food: " + food + (food >= FOOD ? "" : " (take " + FOOD + " or more)")));
        out.add(check(bandages > 0, "Woven Bandages: " + bandages + (bandages > 0 ? "" : " (they heal him, and you)")));
        out.add(check(light, "Light: torches or a lantern"));
        out.add(check(weapon, "Something to fight with"));
        out.add(check(armor >= 2, "Armour: " + armor + " of 4 pieces"));
        out.add(check(finder, "The Return Bell or the Faded Compass, to find the way out"));

        // Who's waiting.
        String next = nextWitness(server);
        if (next != null) out.add(Component.literal("Waiting in there: " + next).withStyle(ChatFormatting.LIGHT_PURPLE));

        // The rules.
        out.add(Component.literal("The Last Crossing").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
        out.add(Component.literal("No respawning in there: if you die, you're out of this crossing, and you wake up without what you carried. "
                + "Beds there don't keep your spawn. Your wounds won't close on their own near one of them while he has them, or while HE hunts you. "
                + "When the light goes, one gap in the walls wakes up: go through it together.").withStyle(ChatFormatting.DARK_GRAY));
        if (memory.flag("set_hardcore")) {
            out.add(Component.literal("Hardcore is on: if Steve dies in there, he's gone.").withStyle(ChatFormatting.DARK_RED));
        }
        return out;
    }

    private static Component check(boolean ok, String text) {
        return Component.literal((ok ? "[x] " : "[ ] ") + text).withStyle(ok ? ChatFormatting.GREEN : ChatFormatting.DARK_GRAY);
    }

    /** Who the next crossing will bring, with the one thing worth knowing about them. */
    private static @org.jspecify.annotations.Nullable String nextWitness(MinecraftServer server) {
        LoreLedger ledger = LoreLedger.get(server);
        Expedition ex = Expedition.get(server);
        for (Witnesses.Who who : Witnesses.Who.values()) {
            int stage = ledger.stage(who);
            if (stage == LoreLedger.KILLED || ledger.settled(who)) continue;
            boolean ready = stage != LoreLedger.UNMET || (who == Witnesses.Who.RANA ? ex.crossings + 1 >= 2
                    : ledger.settled(Witnesses.Who.of(who.ordinal() - 1)) && ex.crossings + 1 > ledger.crossing(Witnesses.Who.of(who.ordinal() - 1)));
            if (!ready) return null;
            return switch (who) {
                case RANA -> "Rana, in her garden. If he takes her, something that was hers can reach her.";
                case BLACK_STEVE -> "Black Steve, on the bridge. Keep the bridge standing. He always kept his guard up in front.";
                case BEAST_BOY -> "Beast Boy, at the lookout. He was always fastest when nobody was looking.";
                case CARTOGRAPHER -> "The Cartographer, in the hall. Every map he drew was of somewhere real.";
            };
        }
        return null;
    }
}
