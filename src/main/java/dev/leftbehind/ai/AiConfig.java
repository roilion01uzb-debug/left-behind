package dev.leftbehind.ai;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import dev.leftbehind.LeftBehind;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import net.fabricmc.loader.api.FabricLoader;

/**
 * The optional AI brain's settings, in {@code config/leftbehind-ai.json} next to your other mod configs.
 * The key stays on your computer: it is only ever sent to the provider you choose.
 */
public final class AiConfig {
    public String _help = "Optional. Gives Steve a real AI to talk and decide with. provider: off, gemini (free key at aistudio.google.com),"
            + " claude (needs the left-behind-claude add-on jar), openai, openrouter, ollama (a free model on your own PC), or custom"
            + " (any OpenAI-compatible server, set base_url). Put your key in api_key. Leave model empty for the default."
            + " Then type /steveai reload in game, or restart.";
    public String provider = "off";
    public String api_key = "";
    public String model = "";
    public String base_url = "";
    public int max_requests_per_minute = 12;

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    public static Path path() {
        return FabricLoader.getInstance().getConfigDir().resolve("leftbehind-ai.json");
    }

    /** Reads the file, writing a blank one the first time so there is something to fill in. */
    public static AiConfig load() {
        Path path = path();
        AiConfig config = new AiConfig();
        try {
            if (Files.exists(path)) {
                AiConfig read = GSON.fromJson(Files.readString(path), AiConfig.class);
                if (read != null) config = read;
            } else {
                Files.createDirectories(path.getParent());
                Files.writeString(path, GSON.toJson(config));
            }
        } catch (IOException | RuntimeException e) {
            LeftBehind.LOGGER.warn("Couldn't read {}: {}", path, e.getMessage());
        }
        // An environment variable wins over the file, for people who'd rather not keep keys in files.
        String env = System.getenv("LEFTBEHIND_AI_KEY");
        if (env != null && !env.isBlank()) config.api_key = env.trim();
        if (config.provider == null) config.provider = "off";
        config.provider = config.provider.trim().toLowerCase(Locale.ROOT);
        if (config.api_key == null) config.api_key = "";
        if (config.model == null) config.model = "";
        if (config.base_url == null) config.base_url = "";
        config.api_key = config.api_key.trim();
        return config;
    }

    public boolean on() {
        return !provider.equals("off") && !provider.isEmpty() && (!api_key.isEmpty() || provider.equals("ollama") || provider.equals("custom"));
    }

    /** The model from the file, or one that fits the provider (last checked against their own lists: 2026-12-30). */
    public String model() {
        if (!model.isBlank()) return model.trim();
        return switch (provider) {
            case "claude" -> "claude-opus-5-5";
            case "gemini" -> "gemini-flash-latest";
            case "openai" -> "gpt-6.1-terra";
            case "openrouter" -> "openai/gpt-6.1-terra";
            case "ollama" -> "llama3.2";
            default -> "";
        };
    }

    public String baseUrl() {
        String url = base_url.isBlank() ? switch (provider) {
            case "gemini" -> "https://generativelanguage.googleapis.com/v1beta/openai/";
            case "openai" -> "https://api.openai.com/v1/";
            case "openrouter" -> "https://openrouter.ai/api/v1/";
            case "ollama" -> "http://localhost:11434/v1/";
            default -> "";
        } : base_url.trim();
        return url.isEmpty() || url.endsWith("/") ? url : url + "/";
    }
}
