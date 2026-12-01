package dev.leftbehind.claude;

import com.anthropic.client.AnthropicClientAsync;
import com.anthropic.client.okhttp.AnthropicOkHttpClientAsync;
import com.anthropic.core.JsonValue;
import com.anthropic.models.beta.messages.BetaCacheControlEphemeral;
import com.anthropic.models.beta.messages.BetaJsonOutputFormat;
import com.anthropic.models.beta.messages.BetaMessage;
import com.anthropic.models.beta.messages.BetaOutputConfig;
import com.anthropic.models.beta.messages.BetaStopReason;
import com.anthropic.models.beta.messages.BetaTextBlockParam;
import com.anthropic.models.beta.messages.MessageCreateParams;
import dev.leftbehind.ai.AiConfig;
import dev.leftbehind.ai.AiProvider;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;

/**
 * Steve's AI brain on Claude, through Anthropic's official Java SDK. Quick, low-effort answers (it's a
 * conversation), always in the JSON shape the mod reads, with the long system prompt cached between requests.
 * If Claude declines a request, the API's default fallback model answers instead, in the same call.
 */
final class ClaudeProvider implements AiProvider {
    private AnthropicClientAsync client;
    private String clientKey = "";

    /** {"say": "...", "actions": [{"type": "...", ...}]} */
    private static final BetaJsonOutputFormat.Schema SCHEMA = BetaJsonOutputFormat.Schema.builder()
            .putAdditionalProperty("type", JsonValue.from("object"))
            .putAdditionalProperty("properties", JsonValue.from(Map.of(
                    "say", Map.of("type", "string"),
                    "actions", Map.of(
                            "type", "array",
                            "items", Map.of(
                                    "type", "object",
                                    "properties", Map.of(
                                            "type", Map.of("type", "string", "enum",
                                                    List.of("follow", "stay", "free", "stop", "get", "give", "make", "build", "light", "mine", "remember")),
                                            "item", Map.of("type", "string"),
                                            "count", Map.of("type", "integer"),
                                            "what", Map.of("type", "string"),
                                            "key", Map.of("type", "string"),
                                            "value", Map.of("type", "string")),
                                    "required", List.of("type"),
                                    "additionalProperties", false)))))
            .putAdditionalProperty("required", JsonValue.from(List.of("say", "actions")))
            .putAdditionalProperty("additionalProperties", JsonValue.from(false))
            .build();

    private synchronized AnthropicClientAsync client(AiConfig config) {
        if (client == null || !clientKey.equals(config.api_key)) {
            close();
            AnthropicOkHttpClientAsync.Builder b = AnthropicOkHttpClientAsync.builder()
                    .apiKey(config.api_key)
                    .maxRetries(1)
                    .timeout(Duration.ofSeconds(40));
            if (!config.base_url.isBlank()) b.baseUrl(config.base_url.trim());
            client = b.build();
            clientKey = config.api_key;
        }
        return client;
    }

    /** OkHttp keeps worker threads alive for a minute; without this the game can't quit. */
    @Override
    public synchronized void close() {
        if (client != null) client.close();
        client = null;
        clientKey = "";
    }

    @Override
    public CompletableFuture<String> reply(String system, List<Turn> turns, AiConfig config) {
        MessageCreateParams.Builder params = MessageCreateParams.builder()
                .model(config.model())
                .maxTokens(16000L)
                .systemOfBetaTextBlockParams(List.of(BetaTextBlockParam.builder()
                        .text(system)
                        .cacheControl(BetaCacheControlEphemeral.builder().build())
                        .build()))
                .outputConfig(BetaOutputConfig.builder()
                        .effort(BetaOutputConfig.Effort.LOW)
                        .format(BetaJsonOutputFormat.builder().schema(SCHEMA).build())
                        .build())
                .addBeta("server-side-fallback-2026-07-01")
                .fallbacksDefault();
        for (Turn t : turns) {
            if (t.player()) params.addUserMessage(t.text());
            else params.addAssistantMessage(t.text());
        }
        return client(config).beta().messages().create(params.build()).thenApply(ClaudeProvider::text);
    }

    private static String text(BetaMessage message) {
        if (message.stopReason().map(r -> r.equals(BetaStopReason.REFUSAL)).orElse(false)) {
            throw new IllegalStateException("Claude declined to answer that");
        }
        String text = message.content().stream()
                .flatMap(b -> b.text().stream())
                .map(t -> t.text())
                .collect(Collectors.joining());
        if (text.isBlank()) throw new IllegalStateException("Claude's answer was empty");
        return text;
    }
}
