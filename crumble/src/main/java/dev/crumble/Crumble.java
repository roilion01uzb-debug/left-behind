package dev.crumble;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class Crumble implements ModInitializer {
    public static final Logger LOG = LoggerFactory.getLogger("crumble");

    @Override
    public void onInitialize() {
        Config.load();
        PayloadTypeRegistry.clientboundPlay().register(FellPayload.TYPE, FellPayload.CODEC);
        PlayerBlockBreakEvents.AFTER.register((level, player, pos, state, blockEntity) -> {
            // Crouching breaks one block and nothing else.
            if (!(level instanceof ServerLevel server) || !(player instanceof ServerPlayer who) || who.isShiftKeyDown()) return;
            if (Config.treesFall) Trees.cut(server, who, pos, state);
            if (Config.looseGround) Loose.disturbed(server, pos);
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            Trees.tick();
            Loose.tick();
        });
        // Nothing gets lost when the world closes while a tree is still falling.
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            Trees.finish();
            Loose.clear();
        });
    }
}
