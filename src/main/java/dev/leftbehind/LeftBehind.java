package dev.leftbehind;

import dev.leftbehind.command.LeftBehindCommand;
import dev.leftbehind.dream.Crossing;
import dev.leftbehind.dream.DreamBiomes;
import dev.leftbehind.dream.DreamGenerator;
import dev.leftbehind.registry.ModBlocks;
import dev.leftbehind.registry.ModItems;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import dev.leftbehind.fx.FxPayload;
import dev.leftbehind.story.SteveVoice;
import dev.leftbehind.talk.SpeechPayload;
import dev.leftbehind.talk.Talk;
import dev.leftbehind.registry.ModEntities;
import dev.leftbehind.registry.ModSounds;
import dev.leftbehind.story.Observation;
import dev.leftbehind.story.Caves;
import dev.leftbehind.story.StoryDirector;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class LeftBehind implements ModInitializer {
    public static final String MOD_ID = "leftbehind";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    @Override
    public void onInitialize() {
        ModSounds.init();
        ModBlocks.init();
        dev.leftbehind.registry.ModComponents.init();
        ModItems.init();
        ModEntities.init();
        // The World That Left Behind: its ground and its four regions are made by the mod, everything else is data.
        Registry.register(BuiltInRegistries.CHUNK_GENERATOR, Identifier.fromNamespaceAndPath(MOD_ID, "dream"), DreamGenerator.CODEC);
        Registry.register(BuiltInRegistries.BIOME_SOURCE, Identifier.fromNamespaceAndPath(MOD_ID, "dream"), DreamBiomes.CODEC);
        Crossing.register();
        dev.leftbehind.dream.LastFight.init();
        dev.leftbehind.dream.AwayFromPlaces.register();
        dev.leftbehind.dream.DreamLife.register();
        dev.leftbehind.dream.DreamReset.register();
        PayloadTypeRegistry.clientboundPlay().register(FxPayload.TYPE, FxPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(SpeechPayload.TYPE, SpeechPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(dev.leftbehind.face.FacePayload.TYPE, dev.leftbehind.face.FacePayload.CODEC);
        dev.leftbehind.face.Expression.register();
        PayloadTypeRegistry.clientboundPlay().register(dev.leftbehind.fx.HallucinationPayload.TYPE, dev.leftbehind.fx.HallucinationPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(dev.leftbehind.story.JournalPayload.TYPE, dev.leftbehind.story.JournalPayload.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(dev.leftbehind.today.ShaderPayload.TYPE, dev.leftbehind.today.ShaderPayload.CODEC);
        net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.registerGlobalReceiver(dev.leftbehind.today.ShaderPayload.TYPE,
                (payload, context) -> dev.leftbehind.today.Shaders.receive(context.player(), payload));
        dev.leftbehind.today.Lessons.register();
        Observation.register();
        ServerLifecycleEvents.SERVER_STARTING.register(server -> {
            StoryDirector.resetTransient();
            SteveVoice.reset();
            dev.leftbehind.face.Expression.reset();
            Talk.reset();
            dev.leftbehind.today.Shaders.reset();
            dev.leftbehind.today.Lessons.reset();
            dev.leftbehind.story.Glances.reset();
            dev.leftbehind.story.Discs.reset();
            dev.leftbehind.story.Show.reset();
            dev.leftbehind.ai.SteveAi.reload();
            if (dev.leftbehind.ai.SteveAi.enabled()) LOGGER.info("Steve's AI brain is on ({}).", dev.leftbehind.ai.SteveAi.config().provider);
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> dev.leftbehind.ai.AiProviders.closeAll());
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            StoryDirector.tick(server);
            Crossing.tick(server);
            SteveVoice.tick(server);
            Talk.tick(server);
            Caves.tick(server);
            dev.leftbehind.story.Tunnels.tick(server);
            dev.leftbehind.today.Lessons.tick(server);
            dev.leftbehind.story.Show.tick(server);
        });
        dev.leftbehind.story.Show.register();
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> LeftBehindCommand.register(dispatcher));
        LOGGER.info("Left Behind loaded. He is already here.");
    }
}
