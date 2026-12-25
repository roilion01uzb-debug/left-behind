package dev.dread.client;

import dev.dread.client.api.DreadAnimations;
import dev.dread.client.api.DreadLook;
import dev.dread.net.DreadPayload;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;

/** Dread on the client: receives effects, runs them every tick, and draws them. */
public final class DreadClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        DreadConfig.load();
        ClientPlayNetworking.registerGlobalReceiver(DreadPayload.TYPE, (payload, context) -> context.client().execute(() -> receive(payload)));
        ClientTickEvents.END_CLIENT_TICK.register(DreadClient::tick);
        HudElementRegistry.addLast(DreadHud.ID, DreadHud::extract);
        LevelRenderEvents.COLLECT_SUBMITS.register(context -> {
            Bolts.submit(context);
            EyesInDark.submit(context);
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(DreadClient::reset));
    }

    public static void receive(DreadPayload p) {
        switch (p.kind()) {
            case DreadPayload.STARE -> Stare.start(p.entity(), Math.round(p.a()));
            case DreadPayload.PRESENCE -> Presence.receive(p.a(), Double.isNaN(p.x()) ? null : new Vec3(p.x(), p.y(), p.z()));
            case DreadPayload.STOP -> reset();
            case DreadPayload.ANIMATE -> DreadAnimations.play(p.entity(), p.name(), p.a());
            case DreadPayload.BOLT -> Bolts.strike(new Vec3(p.x(), p.y(), p.z()), p.a() > 0);
            case DreadPayload.SHADOW -> DreadLook.setShadow(p.entity(), Math.round(p.a()));
            case DreadPayload.FRAMES -> Frames.kick(Math.round(p.a()), true);
            default -> { }
        }
    }

    public static void reset() {
        Stare.stop();
        Presence.reset();
        Frames.reset();
        Bolts.reset();
    }

    private static void tick(Minecraft mc) {
        if (mc.level == null) {
            reset();
            return;
        }
        if (mc.isPaused()) return;
        Stare.tick(mc);
        Presence.tick(mc);
        Frames.tick();
        Bolts.tick();
        DreadHud.tick();
        DreadLook.tick(mc);
        if (mc.level.getGameTime() % 200 == 0) DreadAnimations.cleanup();
    }
}
