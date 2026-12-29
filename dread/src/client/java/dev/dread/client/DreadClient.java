package dev.dread.client;

import dev.dread.Casting;
import dev.dread.api.Dread;
import dev.dread.api.Form;
import dev.dread.client.api.DreadAnimations;
import dev.dread.client.api.DreadEyes;
import dev.dread.client.api.DreadLook;
import dev.dread.net.DreadPayload;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Dread on the client: receives effects, runs them every tick, and draws them. */
public final class DreadClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        DreadConfig.load();
        ClientPlayNetworking.registerGlobalReceiver(DreadPayload.TYPE, (payload, context) -> context.client().execute(() -> receive(payload)));
        ClientTickEvents.END_CLIENT_TICK.register(DreadClient::tick);
        HudElementRegistry.addLast(DreadHud.ID, DreadHud::extract);
        // While he has your eyes there is nothing else to read.
        for (Identifier id : List.of(VanillaHudElements.CROSSHAIR, VanillaHudElements.HOTBAR, VanillaHudElements.ARMOR_BAR, VanillaHudElements.HEALTH_BAR,
                VanillaHudElements.FOOD_BAR, VanillaHudElements.AIR_BAR, VanillaHudElements.MOUNT_HEALTH, VanillaHudElements.INFO_BAR, VanillaHudElements.EXPERIENCE_LEVEL,
                VanillaHudElements.INFO_BAR_FOREGROUND, VanillaHudElements.HELD_ITEM_TOOLTIP, VanillaHudElements.MOB_EFFECTS, VanillaHudElements.SCOREBOARD,
                VanillaHudElements.OVERLAY_MESSAGE, VanillaHudElements.TITLE_AND_SUBTITLE, VanillaHudElements.CHAT, VanillaHudElements.SUBTITLES)) {
            HudElementRegistry.replaceElement(id, element -> (graphics, delta) -> {
                if (!Stare.silhouette(delta.getGameTimeDeltaPartialTick(true))) element.extractRenderState(graphics, delta);
            });
        }
        LevelRenderEvents.COLLECT_SUBMITS.register(context -> {
            Bolts.submit(context);
            EyesInDark.submit(context);
            Copies.submit(context);
            CommandBlocks.submit(context);
            AirText.submit(context);
            Marks.submit(context);
            DreadEyes.trails(context);
            Cracks.submit(context);
            Embers.submit(context);
            Fumes.submit(context);
            Debris.submit(context);
            Waves.submit(context);
            Watchers.submit(context);
            Behind.submit(context);
            Rifts.submit(context);
            SkyEyes.submit(context);
            Ash.submit(context);
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(DreadClient::reset));
    }

    public static void receive(DreadPayload p) {
        switch (p.kind()) {
            case DreadPayload.STARE -> Stare.start(p.entity(), Math.round(p.a()), Form.of(Math.round(p.b())), p.name());
            case DreadPayload.PRESENCE -> Presence.receive(p.a(), Double.isNaN(p.x()) ? null : new Vec3(p.x(), p.y(), p.z()));
            case DreadPayload.STOP -> reset();
            case DreadPayload.ANIMATE -> DreadAnimations.play(p.entity(), p.name(), p.a());
            case DreadPayload.BOLT -> Bolts.strike(new Vec3(p.x(), p.y(), p.z()), p.a() > 0);
            case DreadPayload.SHADOW -> DreadLook.setShadow(p.entity(), Math.round(p.a()));
            case DreadPayload.FRAMES -> Frames.kick(Math.round(p.a()), true);
            case DreadPayload.COMMAND -> Casts.begin(p);
            case DreadPayload.COMMAND_END -> Casts.finish(p.entity(), Casting.End.values()[Math.clamp(Math.round(p.a()), 0, Casting.End.values().length - 1)]);
            case DreadPayload.STARE_END -> Stare.end(p.a() > 0);
            case DreadPayload.MARK -> Marks.add(new Vec3(p.x(), p.y(), p.z()), Math.round(p.a()));
            case DreadPayload.STEP_OUT -> stepOut(p.entity());
            case DreadPayload.WHISPER -> Whispers.say(p.name());
            case DreadPayload.SHATTER -> CommandBlocks.shatter(p.entity());
            case DreadPayload.GLASS -> Glass.crack(p.a());
            case DreadPayload.SKY -> SkyEyes.open(Math.round(p.a()), Double.isNaN(p.x()) ? null : new Vec3(p.x(), p.y(), p.z()));
            case DreadPayload.CRACK -> crack(p.entity(), new Vec3(p.x(), p.y(), p.z()), Math.round(p.a()));
            case DreadPayload.TURN -> Turn.to(p.entity());
            case DreadPayload.GIANT -> Giants.begin(p.entity(), Math.round(p.a()), p.b());
            case DreadPayload.WAVE -> Waves.begin(new Vec3(p.x(), p.y(), p.z()), p.a(), p.b());
            case DreadPayload.STILL -> Still.begin(p.entity(), Math.round(p.a()));
            case DreadPayload.THROUGH -> Passing.begin(new Vec3(p.x(), p.y(), p.z()));
            case DreadPayload.BEHIND -> Behind.receive(p.entity(), Math.round(p.a()));
            case DreadPayload.WATCHED -> Watchers.begin(Math.round(p.a()), Math.round(p.b()));
            default -> { }
        }
    }

    /** What he leaves behind comes apart, and he is put together where he is now. */
    private static void stepOut(int id) {
        Minecraft mc = Minecraft.getInstance();
        Entity e = mc.level == null ? null : mc.level.getEntity(id);
        if (e == null) return;
        Copies.leaveBehind(e);
        DreadAnimations.play(id, Dread.ARRIVE, 1.0F);
        // A ghost has no need of a door. All of him goes into one hole and comes out of another.
        if (DreadLook.forms().get(id) != Form.REAL) return;
        Rifts.open(e.position(), 14);
        LEFT.put(id, e.position());
    }

    /** Who has just stepped out of where, until we have seen where to. */
    private static final Map<Integer, Vec3> LEFT = new HashMap<>();

    private static void arrivals(Minecraft mc) {
        LEFT.entrySet().removeIf(left -> {
            Entity e = mc.level.getEntity(left.getKey());
            if (e == null) return true;
            if (e.position().distanceToSqr(left.getValue()) < 2.0) return false;
            // Behind him, seen from you: he comes out of it.
            Vec3 back = mc.player == null ? Vec3.ZERO : e.position().subtract(mc.player.position()).multiply(1, 0, 1).normalize().scale(0.45);
            Rifts.open(e.position().add(back), 26);
            return true;
        });
    }

    private static void crack(int who, Vec3 to, int ticks) {
        Minecraft mc = Minecraft.getInstance();
        Entity e = mc.level == null ? null : mc.level.getEntity(who);
        if (e != null) Cracks.run(e.position(), to, ticks);
    }

    public static void reset() {
        Stare.stop();
        Presence.reset();
        Frames.reset();
        Bolts.reset();
        Casts.reset();
        CommandBlocks.reset();
        Copies.reset();
        Marks.reset();
        Whispers.reset();
        Hush.reset();
        Midnight.reset();
        DreadEyes.reset();
        Cracks.reset();
        Embers.reset();
        Fumes.reset();
        Ash.reset();
        Debris.reset();
        Rifts.reset();
        SkyEyes.reset();
        Cold.reset();
        Glass.reset();
        Turn.stop();
        Still.reset();
        Giants.reset();
        Waves.reset();
        Passing.reset();
        Watchers.reset();
        Behind.reset();
        LEFT.clear();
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
        DreadShake.tick();
        DreadLook.tick(mc);
        CommandBlocks.tick(mc);
        Casts.tick(mc);
        Copies.tick(mc);
        Marks.tick(mc);
        Whispers.tick();
        Hush.tick();
        Midnight.tick(mc);
        Still.tick(mc);
        if (!Still.frozen()) {
            Cracks.tick(mc);
            Embers.tick(mc);
            Fumes.tick(mc);
            Ash.tick();
            Debris.tick(mc);
            Rifts.tick(mc);
            Waves.tick(mc);
        }
        Giants.tick(mc);
        Passing.tick();
        Watchers.tick(mc);
        Behind.tick(mc);
        SkyEyes.tick(mc);
        Cold.tick(mc);
        Glass.tick();
        Turn.tick(mc);
        arrivals(mc);
        Sign.tick(mc);
        if (mc.level.getGameTime() % 200 == 0) DreadAnimations.cleanup();
    }
}
