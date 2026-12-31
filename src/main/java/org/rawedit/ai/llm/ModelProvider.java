package org.rawedit.ai.llm;

public enum ModelProvider {
    EXTERNAL,
    OLLAMA,
    /** Any server with OpenAI's interface on the own computer or network. */
    LOCAL_AI
}
