package dev.leftbehind.ai;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * Any service that speaks the OpenAI chat-completions format: OpenAI itself, Google Gemini (its OpenAI-compatible
 * endpoint), OpenRouter, Ollama on your own computer, LM Studio, and so on. Plain HTTP, no extra libraries.
 */
final class OpenAiCompatible implements AiProvider {
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    @Override
    public CompletableFuture<String> reply(String system, List<Turn> turns, AiConfig config) {
        String base = config.baseUrl();
        if (base.isEmpty()) return CompletableFuture.failedFuture(new IllegalStateException("no base_url set for provider " + config.provider));
        return send(system, turns, config, true).exceptionallyCompose(e -> {
            // Some servers don't know response_format. Ask once more without it.
            if (e.getCause() instanceof BadRequest || e instanceof BadRequest) return send(system, turns, config, false);
            return CompletableFuture.failedFuture(e);
        });
    }

    private CompletableFuture<String> send(String system, List<Turn> turns, AiConfig config, boolean jsonMode) {
        JsonObject body = new JsonObject();
        body.addProperty("model", config.model());
        JsonArray messages = new JsonArray();
        JsonObject sys = new JsonObject();
        sys.addProperty("role", "system");
        sys.addProperty("content", system);
        messages.add(sys);
        for (Turn t : turns) {
            JsonObject m = new JsonObject();
            m.addProperty("role", t.player() ? "user" : "assistant");
            m.addProperty("content", t.text());
            messages.add(m);
        }
        body.add("messages", messages);
        if (jsonMode) {
            JsonObject format = new JsonObject();
            format.addProperty("type", "json_object");
            body.add("response_format", format);
        }
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(config.baseUrl() + "chat/completions"))
                .timeout(Duration.ofSeconds(40))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body.toString()));
        if (!config.api_key.isEmpty()) request.header("Authorization", "Bearer " + config.api_key);
        return http.sendAsync(request.build(), HttpResponse.BodyHandlers.ofString()).thenApply(response -> {
            int code = response.statusCode();
            if (code == 400 && jsonMode) throw new BadRequest(response.body());
            if (code / 100 != 2) throw new IllegalStateException("HTTP " + code + ": " + shorten(response.body()));
            JsonObject json = JsonParser.parseString(response.body()).getAsJsonObject();
            JsonArray choices = json.getAsJsonArray("choices");
            if (choices == null || choices.isEmpty()) throw new IllegalStateException("no answer in " + shorten(response.body()));
            JsonObject message = choices.get(0).getAsJsonObject().getAsJsonObject("message");
            if (message == null || !message.has("content") || message.get("content").isJsonNull()) {
                throw new IllegalStateException("empty answer: " + shorten(response.body()));
            }
            return message.get("content").getAsString();
        });
    }

    private static String shorten(String s) {
        s = s.replaceAll("\\s+", " ");
        return s.length() > 300 ? s.substring(0, 300) + "..." : s;
    }

    private static final class BadRequest extends RuntimeException {
        BadRequest(String body) {
            super("HTTP 400: " + shorten(body));
        }
    }
}
