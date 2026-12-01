package dev.leftbehind.dream;

import dev.leftbehind.entity.Herobrine;
import dev.leftbehind.entity.dream.Witness;
import dev.leftbehind.story.StoryDirector;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/**
 * The parts of the Last Crossing that bend the game's own survival rules. Here: during the encounters that matter (near a
 * witness while he has them, or while HE hunts you), wounds don't close on their own. Food still keeps you on your feet,
 * bandages still work.
 */
public final class LastCrossingRules {
    /** Who has been told, per crossing. */
    private static final Map<UUID, Integer> TOLD = new HashMap<>();

    private LastCrossingRules() {}

    /** Called from the hunger code, every tick, for every player. */
    public static boolean noNaturalHealing(ServerPlayer player) {
        if (!DreamWorld.is(player.level())) return false;
        boolean held = false;
        Witness w = Possession.witness();
        if (w != null && w.isPossessed() && w.level() == player.level() && w.distanceToSqr(player) < 48 * 48) held = true;
        Herobrine h = StoryDirector.activeHerobrine();
        if (!held && h != null && h.level() == player.level() && h.isHunting() && h.distanceToSqr(player) < 64 * 64) held = true;
        if (held && player.isHurt()) {
            int crossing = Expedition.get(player.level().getServer()).crossings;
            if (TOLD.getOrDefault(player.getUUID(), -1) != crossing) {
                TOLD.put(player.getUUID(), crossing);
                player.sendOverlayMessage(Component.literal("Your wounds won't close on their own while he's this close.")
                        .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
            }
        }
        return held;
    }
}
