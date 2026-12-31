package org.rawedit.ai.llm;

import java.util.List;

public enum LargeLanguageModels {
    GPT,
    CLAUDE,
    GEMINI,
    LOCAL;

    @Override
    public String toString() {
        return super.toString();
    }

    public List<String> getSubModels() {
        return switch (this) {
            case GPT -> List.of("gpt-5-mini", "gpt-5", "gpt-5.1", "gpt-5.2");
            case CLAUDE -> List.of("claude-sonnet-5-6", "claude-opus-5-6", "claude-haiku-5-5");
            case GEMINI -> List.of("gemini-2.5-flash", "gemini-2.5-pro", "gemini-3-flash-preview",
                    "gemini-3-pro-preview");
            default -> List.of();
        };
    }
}
