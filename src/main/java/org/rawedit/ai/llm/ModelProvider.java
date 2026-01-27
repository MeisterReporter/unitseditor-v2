package org.rawedit.ai.llm;

public enum ModelProvider {
    EXTERNAL,
    OLLAMA,
    LOCAL_AI;

    public String toStringLocalized() {
        return switch (this) {
            case EXTERNAL -> "providers.external";
            case OLLAMA -> "providers.ollama";
            case LOCAL_AI -> "providers.localai";
        };
    }
}
