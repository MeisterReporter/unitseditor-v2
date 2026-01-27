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
            case GPT -> List.of("GPT-5 mini", "GPT-5", "GPT-5.1", "GPT-5.2", "GPT-4.1", "GPT-4o");
            case CLAUDE -> List.of("claude-sonnet-4-5", "claude-sonnet-4-5", "claude-opus-4-5");
            case GEMINI ->
                    List.of("gemini-2.0-flash-lite", "gemini-2.0-flash", "gemini-2.5-pro", "gemini-2.5-flash-lite",
                            "gemini-2.5-flash", "gemini-3-flash-preview", "gemini-3-pro-preview");
            default -> List.of();
        };
    }
}
