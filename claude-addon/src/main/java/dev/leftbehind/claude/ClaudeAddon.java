package dev.leftbehind.claude;

import dev.leftbehind.ai.AiProviders;

/** Adds "claude" to the AI services Steve's brain can use. */
public final class ClaudeAddon implements AiProviders.Addon {
    @Override
    public void registerProviders() {
        AiProviders.register("claude", new ClaudeProvider());
    }
}
