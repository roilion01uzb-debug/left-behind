package dev.leftbehind.client;

import dev.leftbehind.client.fx.ScreenFx;
import dev.leftbehind.client.talk.SpeechClient;
import dev.leftbehind.talk.SpeechPayload;
import dev.leftbehind.client.render.HerobrineRenderer;
import dev.leftbehind.client.render.ModModels;
import dev.leftbehind.client.render.OriginalSteveRenderer;
import dev.leftbehind.client.render.RemnantRenderer;
import dev.leftbehind.fx.FxPayload;
import dev.leftbehind.registry.ModEntities;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;

public class LeftBehindClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        ModModels.register();
        EntityRendererRegistry.register(ModEntities.ORIGINAL_STEVE, OriginalSteveRenderer::new);
        EntityRendererRegistry.register(ModEntities.HEROBRINE, HerobrineRenderer::new);
        EntityRendererRegistry.register(ModEntities.REMNANT, RemnantRenderer::new);
        EntityRendererRegistry.register(ModEntities.WITNESS, dev.leftbehind.client.render.WitnessRenderer::new);
        EntityRendererRegistry.register(ModEntities.ALEX, dev.leftbehind.client.render.AlexRenderer::new);
        dev.leftbehind.client.render.creature.Creatures.register();

        ClientPlayNetworking.registerGlobalReceiver(FxPayload.TYPE, (payload, context) -> context.client().execute(() -> ScreenFx.receive(payload)));
        ClientPlayNetworking.registerGlobalReceiver(SpeechPayload.TYPE, (payload, context) -> context.client().execute(() -> SpeechClient.receive(payload)));
        ClientPlayNetworking.registerGlobalReceiver(dev.leftbehind.story.BeatPayload.TYPE,
                (payload, context) -> context.client().execute(() -> dev.leftbehind.client.beatbox.Beats.receive(payload)));
        ClientPlayNetworking.registerGlobalReceiver(dev.leftbehind.face.FacePayload.TYPE, (payload, context) -> context.client().execute(() -> dev.leftbehind.client.face.FaceClient.receive(payload)));
        ClientTickEvents.END_CLIENT_TICK.register(dev.leftbehind.client.face.FaceClient::tick);
        ClientPlayNetworking.registerGlobalReceiver(dev.leftbehind.fx.HallucinationPayload.TYPE,
                (payload, context) -> context.client().execute(() -> dev.leftbehind.client.fx.Phantoms.receive(payload)));
        ClientPlayNetworking.registerGlobalReceiver(dev.leftbehind.story.JournalPayload.TYPE,
                (payload, context) -> context.client().execute(() -> context.client().gui
                        .setScreen(new dev.leftbehind.client.screen.JournalScreen(payload))));
        // J opens the journal (rebind it in Controls; the command works too: /steve journal).
        net.minecraft.client.KeyMapping.Category keys = net.minecraft.client.KeyMapping.Category.register(
                net.minecraft.resources.Identifier.fromNamespaceAndPath(dev.leftbehind.LeftBehind.MOD_ID, "main"));
        net.minecraft.client.KeyMapping journalKey = net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper.registerKeyMapping(
                new net.minecraft.client.KeyMapping("key.leftbehind.journal", com.mojang.blaze3d.platform.InputConstants.Type.KEYBOARD,
                        com.mojang.blaze3d.platform.InputConstants.KEY_J, keys));
        // Y asks where Steve is; crouching while you press it calls him over. (It was K until 1.0.1, but K turns Iris' shaders on
        // and off. The name changed with it, so a K saved in somebody's options doesn't stay.)
        net.minecraft.client.KeyMapping whereKey = net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper.registerKeyMapping(
                new net.minecraft.client.KeyMapping("key.leftbehind.find", com.mojang.blaze3d.platform.InputConstants.Type.KEYBOARD,
                        com.mojang.blaze3d.platform.InputConstants.KEY_Y, keys));
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (whereKey.consumeClick()) {
                if (client.player != null && client.gui.screen() == null) {
                    client.player.connection.sendCommand(client.player.isShiftKeyDown() ? "steve come" : "steve where");
                }
            }
            while (journalKey.consumeClick()) {
                if (client.player != null && client.gui.screen() == null) client.player.connection.sendCommand("steve journal");
            }
        });
        dev.leftbehind.ClientHooks.openCanvas = mask -> net.minecraft.client.Minecraft.getInstance().gui
                .setScreen(new dev.leftbehind.client.screen.CanvasScreen(mask));
        dev.leftbehind.ClientHooks.openFieldMap = stack -> net.minecraft.client.Minecraft.getInstance().gui
                .setScreen(new dev.leftbehind.client.screen.FieldMapScreen(stack.getOrDefault(dev.leftbehind.registry.ModComponents.FOUND_PLACES, java.util.List.of())));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            ScreenFx.reset();
            dev.leftbehind.client.fx.EndScreens.reset();
            SpeechClient.reset();
            dev.leftbehind.client.fx.Phantoms.reset();
            dev.leftbehind.client.today.ShaderWatch.reset();
            dev.leftbehind.client.beatbox.Beats.forget();
        });
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            ScreenFx.tick(client);
            dev.leftbehind.client.fx.EndScreens.tick(client);
            SpeechClient.tick(client);
            dev.leftbehind.client.fx.Phantoms.tick(client);
            dev.leftbehind.client.today.ShaderWatch.tick(client);
        });
        HudElementRegistry.addLast(SpeechClient.ID, SpeechClient::extract);
        HudElementRegistry.addLast(ScreenFx.ID, ScreenFx::extract);
        HudElementRegistry.attachElementBefore(net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements.TITLE_AND_SUBTITLE,
                dev.leftbehind.client.fx.EndScreens.ID, dev.leftbehind.client.fx.EndScreens::extract);
    }
}
