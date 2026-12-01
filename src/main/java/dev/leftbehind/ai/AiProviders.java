package dev.leftbehind.ai;

import dev.leftbehind.LeftBehind;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.fabricmc.loader.api.FabricLoader;
import org.jspecify.annotations.Nullable;

/**
 * The AI services Steve can use. The OpenAI-style ones are built in; the Claude one comes with the separate
 * left-behind-claude add-on jar, which registers itself here through the "leftbehind-ai" entrypoint.
 */
public final class AiProviders {
    /** Implemented by add-ons, listed under "leftbehind-ai" in their fabric.mod.json. */
    public interface Addon {
        void registerProviders();
    }

    private static final Map<String, AiProvider> PROVIDERS = new ConcurrentHashMap<>();
    private static boolean loaded;

    public static void register(String name, AiProvider provider) {
        PROVIDERS.put(name, provider);
        LeftBehind.LOGGER.info("Steve can use {} for his AI brain.", name);
    }

    public static @Nullable AiProvider get(String name) {
        if (!loaded) {
            loaded = true;
            OpenAiCompatible openai = new OpenAiCompatible();
            for (String n : new String[]{"gemini", "openai", "openrouter", "ollama", "custom"}) PROVIDERS.putIfAbsent(n, openai);
            for (Addon addon : FabricLoader.getInstance().getEntrypoints("leftbehind-ai", Addon.class)) {
                try {
                    addon.registerProviders();
                } catch (RuntimeException | LinkageError e) {
                    LeftBehind.LOGGER.warn("An AI add-on failed to load", e);
                }
            }
        }
        return PROVIDERS.get(name);
    }

    /** Called when the world closes. */
    public static void closeAll() {
        for (AiProvider provider : new java.util.HashSet<>(PROVIDERS.values())) {
            try {
                provider.close();
            } catch (RuntimeException e) {
                LeftBehind.LOGGER.warn("An AI provider didn't close cleanly", e);
            }
        }
    }

    private AiProviders() {}
}
