package dev.leftbehind.entity;

import dev.leftbehind.dream.Aftermath;
import dev.leftbehind.memory.AngerStage;
import dev.leftbehind.memory.Relationship;
import dev.leftbehind.memory.SteveMemory;
import dev.leftbehind.story.Scenes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.item.ItemStack;

/**
 * Boats. You get in, he gets in behind you if there's a seat and he's with you. His hands are empty in there and he leaves
 * his work alone. You get out, he gets out. An empty boat never picks him up the way it picks up a sheep.
 */
final class SteveBoat {
    private final OriginalSteve steve;
    /** How long he has been sitting in there without you. */
    private int alone;
    private boolean boarding;

    SteveBoat(OriginalSteve steve) {
        this.steve = steve;
    }

    /** Only when he wants to. */
    boolean lets(Entity vehicle) {
        return boarding;
    }

    void tick(ServerLevel level, SteveMemory memory) {
        Entity in = steve.getVehicle();
        if (in == null) {
            alone = 0;
            if (steve.tickCount % 5 == 0) board(level, memory);
            return;
        }
        boolean company = in.getPassengers().stream().anyMatch(p -> p instanceof Player);
        alone = company ? 0 : alone + 1;
        if (alone > 30 || !comes(memory)) {
            steve.stopRiding();
            return;
        }
        steve.getNavigation().stop();
        steve.moves().reset();
        if (steve.work().busy()) steve.work().cancel();
        if (!steve.getMainHandItem().isEmpty()) steve.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
    }

    private void board(ServerLevel level, SteveMemory memory) {
        if (!comes(memory) || steve.work().request() != null) return;
        for (ServerPlayer you : level.players()) {
            if (!(you.getVehicle() instanceof AbstractBoat boat) || you.isSpectator() || you.distanceToSqr(steve) > 4 * 4) continue;
            Relationship r = memory.relationships.get(you.getUUID());
            if (r == null || r.stage().atLeast(AngerStage.RESENTMENT) || r.trust <= 5f && !you.getUUID().equals(steve.followingId())) continue;
            boarding = true;
            boolean seated = steve.startRiding(boat);
            boarding = false;
            if (seated) return;
        }
    }

    /** Not when he's told to stay, not himself, hurt, asleep, in a scene, or wants to be alone. */
    private boolean comes(SteveMemory memory) {
        return !memory.mood().inEpisode() && !steve.isStaying() && !steve.down() && !steve.isSleeping() && !Scenes.busy() && !Aftermath.withdrawn();
    }
}
