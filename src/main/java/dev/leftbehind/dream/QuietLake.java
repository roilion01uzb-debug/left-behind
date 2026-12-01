package dev.leftbehind.dream;

import dev.leftbehind.entity.OriginalSteve;
import dev.leftbehind.fx.Fx;
import dev.leftbehind.memory.SteveMemory;
import dev.leftbehind.registry.ModItems;
import dev.leftbehind.registry.ModSounds;
import dev.leftbehind.story.Journal;
import dev.leftbehind.story.SteveVoice;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * At the Quiet Lake, once per crossing, Steve walks out to the end of the dock and remembers the four of them there.
 * A blank music disc that anyone near him is carrying keeps the memory: it becomes "The Quiet Lake".
 */
public final class QuietLake {
    private static final int IDLE = 0;
    private static final int WALKING = 1;
    private static final int TALKING = 2;
    private static final int DONE = 3;

    /** What he remembers, in order. The disc's recording is made from these lines. */
    public static final List<String> LINES = List.of(
            "Rana found this place. She said the water was the only thing here that ever kept still.",
            "We came here when the house got too loud. Nobody talked. That was the whole point.",
            "Black Steve skipped stones. Seven, once. He never got seven again, and he never stopped trying.",
            "Beast Boy fell asleep on the dock and we let him. The moths came down and sat on him like he was a lamp.",
            "...I want to keep this one. Will you keep it for me?");

    private static int stage = IDLE;
    private static long since;

    private QuietLake() {}

    static void reset() {
        stage = IDLE;
        since = 0;
    }

    /** Where he stands: the end of the dock. */
    public static BlockPos dockEnd() {
        DreamPlaces.Place lake = DreamPlaces.LAKE;
        return new BlockPos(lake.x() - 7, DreamWorld.SEA + 1, lake.z());
    }

    static void tick(MinecraftServer server, Expedition ex, ServerLevel dream, @Nullable OriginalSteve steve, List<ServerPlayer> inside, long now) {
        if (now % 20 != 0 || steve == null || stage == DONE) return;
        DreamPlaces.Place lake = DreamPlaces.LAKE;
        boolean danger = DimensionInfluence.approaching() || ex.phase != Expedition.EXPLORING;
        switch (stage) {
            case IDLE -> {
                if (danger || !ex.found.contains(lake.id())) return;
                if (!lake.contains(steve.getBlockX(), steve.getBlockZ(), 10)) return;
                if (nearest(steve, inside, 14) == null) return;
                if (!ex.find("lake_scene_" + ex.crossings)) {
                    stage = DONE;
                    return;
                }
                steve.stayAt(dockEnd(), 20 * 120);
                stage = WALKING;
                since = now;
            }
            case WALKING -> {
                if (danger) {
                    abandon(steve);
                    return;
                }
                if (steve.blockPosition().closerThan(dockEnd(), 3.5) || now - since > 20 * 25) {
                    SteveVoice.steveLines(steve, LINES);
                    stage = TALKING;
                    since = now;
                }
            }
            case TALKING -> {
                if (danger) {
                    SteveVoice.interrupt(steve);
                    abandon(steve);
                    return;
                }
                if (now - since < 20 * 10 || SteveVoice.isSpeaking(steve)) return;
                finish(server, dream, steve, inside);
            }
            default -> { }
        }
    }

    private static void abandon(OriginalSteve steve) {
        steve.orderNothing();
        stage = DONE;
    }

    private static void finish(MinecraftServer server, ServerLevel dream, OriginalSteve steve, List<ServerPlayer> inside) {
        stage = DONE;
        steve.orderNothing();
        boolean kept = false;
        for (ServerPlayer p : inside) {
            if (p.distanceTo(steve) > 16) continue;
            for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
                ItemStack stack = p.getInventory().getItem(i);
                if (!stack.is(ModItems.BLANK_MUSIC_DISC)) continue;
                stack.shrink(1);
                ItemStack disc = new ItemStack(ModItems.MEMORY_DISC_QUIET_LAKE);
                if (stack.isEmpty()) p.getInventory().setItem(i, disc);
                else if (!p.getInventory().add(disc)) p.spawnAtLocation(dream, disc);
                Fx.soundTo(p, ModSounds.DISC_LISTENS, SoundSource.PLAYERS, 0.9f, 1.0f);
                p.sendSystemMessage(Component.literal("The blank disc is warm. Something is on it now.").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
                kept = true;
                break;
            }
        }
        SteveMemory memory = SteveMemory.get(server);
        if (kept) {
            SteveVoice.steve(steve, "Thank you. ...now I can't lose it. Even if I lose me.");
        } else {
            SteveVoice.steve(steve, "...it's all right. I'll remember it. I'll try.");
        }
        Journal.unlock(server, "mem_lake");
        Fx.memoryDust(steve, 16);
        memory.addSanity(kept ? 8f : 4f);
        for (ServerPlayer p : inside) if (p.distanceTo(steve) < 16) memory.relationship(p.getUUID()).addTrust(kept ? 5f : 2f);
        memory.setDirty();
    }

    private static @Nullable ServerPlayer nearest(OriginalSteve steve, List<ServerPlayer> inside, double range) {
        for (ServerPlayer p : inside) if (p.distanceTo(steve) < range) return p;
        return null;
    }
}
