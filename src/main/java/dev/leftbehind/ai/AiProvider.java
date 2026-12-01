package dev.leftbehind.ai;

import java.util.List;
import java.util.concurrent.CompletableFuture;

/** Something that can turn Steve's instructions and the conversation so far into his next answer. */
public interface AiProvider {
    /**
     * One request. {@code system} is the same every time (who Steve is, what he can do); {@code turns} alternate
     * between the player (with the state of the world) and Steve's earlier answers, ending with the player.
     * Completes with the model's text, which should be a JSON object.
     */
    CompletableFuture<String> reply(String system, List<Turn> turns, AiConfig config);

    record Turn(boolean player, String text) {}
}
