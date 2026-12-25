package dev.leftbehind.story;

import dev.leftbehind.dream.DreamWorld;
import dev.leftbehind.entity.Herobrine;
import dev.leftbehind.entity.OriginalSteve;
import dev.leftbehind.memory.SteveMemory;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.jspecify.annotations.Nullable;

/**
 * What Herobrine is. Out here he is a ghost of himself, half as strong, for as long as the rest of him is shut in the
 * obsidian box. Somebody opens it, or the story gets far enough that it can't hold him, and from then on he is all of
 * himself. In the World That Left Behind he always was.
 */
public final class Freed {
    private Freed() {}

    /** All of him, or only the ghost? */
    public static boolean real(ServerLevel level) {
        return level.dimension() == DreamWorld.LEVEL || SteveMemory.get(level.getServer()).flag(HerobrineMind.FREE)
                || SteveMemory.get(level.getServer()).act() >= 3; // a world that was already this far before there was a flag
    }

    /**
     * He gets out. Only the first time counts.
     *
     * @param byBox somebody opened the box, so the world has already said so ("you let it out")
     */
    public static void out(ServerLevel level, @Nullable ServerPlayer player, boolean byBox) {
        SteveMemory memory = SteveMemory.get(level.getServer());
        if (!memory.setFlag(HerobrineMind.FREE)) return;
        Journal.unlock(level.getServer(), "note_free");
        if (player == null) return;
        StoryLog.beat(level.getServer(), player, "free");
        if (byBox) return;
        Herobrine.whisper(player, "i got tired of waiting for you to open it");
        OriginalSteve steve = StoryDirector.findSteve(level);
        if (steve != null && !steve.inEpisode() && steve.distanceToSqr(player) < 24 * 24) {
            SteveVoice.steve(steve, "Did you hear that? Something broke. Something big, a long way off.");
        }
    }

    /** The first time you get a proper look at him while he's only half there. */
    public static void seen(ServerLevel level) {
        if (!real(level)) Journal.unlock(level.getServer(), "note_ghost_form");
    }
}
