package dev.leftbehind.dream;

import dev.leftbehind.LeftBehind;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.storage.LevelResource;

/**
 * When an update adds places to the World That Left Behind, a dream grown by an older version doesn't have them.
 * Before the worlds load, an older dream is moved aside (never deleted: it stays next to the new one, named after
 * the version that replaced it) and the dream grows again from the same seed with everything in it.
 * The waking world is never touched.
 */
public final class DreamReset {
    private static final String MARKER = "leftbehind_dream_version.txt";

    private DreamReset() {}

    public static void register() {
        ServerLifecycleEvents.SERVER_STARTING.register(DreamReset::check);
    }

    static void check(MinecraftServer server) {
        Path dir = DimensionType.getStorageFolder(DreamWorld.LEVEL, server.getWorldPath(LevelResource.ROOT).normalize());
        Path marker = dir.resolve(MARKER);
        try {
            int version = Files.exists(marker) ? Integer.parseInt(Files.readString(marker).trim()) : 0;
            if (version >= DreamSites.VERSION) return;
            if (Files.isDirectory(dir.resolve("region"))) {
                Path aside = dir.resolveSibling(dir.getFileName() + "_before_v" + DreamSites.VERSION);
                if (Files.exists(aside)) aside = dir.resolveSibling(dir.getFileName() + "_before_v" + DreamSites.VERSION + "_" + System.currentTimeMillis());
                Files.move(dir, aside);
                LeftBehind.LOGGER.info("The World That Left Behind changed in this version: the old dream is kept at {} and a new one will grow", aside);
            }
            Files.createDirectories(dir);
            Files.writeString(marker, Integer.toString(DreamSites.VERSION));
        } catch (IOException | NumberFormatException e) {
            LeftBehind.LOGGER.warn("Couldn't check the dream's version", e);
        }
    }
}
