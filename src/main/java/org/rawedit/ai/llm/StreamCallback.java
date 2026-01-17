package org.rawedit.ai.llm;

@FunctionalInterface
public interface StreamCallback {
    void onToken(String token);

    default void onStart() {
    }

    default void onComplete(String fullResponse) {
    }

    default void onError(Exception e) {
    }
}