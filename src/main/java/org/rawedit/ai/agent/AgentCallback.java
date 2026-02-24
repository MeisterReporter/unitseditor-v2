package org.rawedit.ai.agent;

/**
 * Callback interface for the {@link CopilotAgent} to communicate status and decisions back to the UI layer during a
 * ReAct loop run.
 *
 * <p>All methods may be called from a background thread. Implementations must use
 * {@code Platform.runLater()} for any JavaFX UI updates.</p>
 */
public interface AgentCallback {

    /**
     * Called when the agent starts processing a user message.
     */
    default void onStart() {
    }

    /**
     * Called for each streaming token during the LLM's response generation. Only called if the underlying
     * {@link org.rawedit.ai.llm.LanguageModel} supports streaming.
     *
     * @param token the next token from the LLM
     */
    default void onToken(String token) {
    }

    /**
     * Called when the agent is about to invoke a tool. The UI can display a status message like "🔍 Searching files..."
     * to the user.
     *
     * @param call the tool call about to be executed
     */
    default void onToolCall(ToolCall call) {
    }

    /**
     * Called after a tool has been executed with its result.
     *
     * @param call   the tool call that was executed
     * @param result the tool's output that was sent back to the LLM
     */
    default void onToolResult(ToolCall call, String result) {
    }

    /**
     * Called when a write tool requires user confirmation before execution.
     *
     * <p>The implementation must call either {@code confirm.approve()} or
     * {@code confirm.reject()} to resume the agent loop. This can be done asynchronously (e.g. after the user clicks a
     * button in the UI).</p>
     *
     * @param call    the tool call awaiting confirmation
     * @param confirm callback to approve or reject the action
     */
    void onConfirmationRequired(ToolCall call, ConfirmationCallback confirm);

    /**
     * Called when the agent has finished and produced a final response.
     *
     * @param finalResponse the complete final text response to show the user
     */
    void onComplete(String finalResponse);

    /**
     * Called if an unrecoverable error occurs during the agent loop.
     *
     * @param e the exception that caused the failure
     */
    void onError(Exception e);

    // --------------------------------
    // ConfirmationCallback (nested) --
    // --------------------------------

    /**
     * Callback passed to {@link #onConfirmationRequired} to let the UI approve or reject a write tool action.
     */
    interface ConfirmationCallback {

        /**
         * Approves the tool call – the agent will execute the tool and continue.
         */
        void approve();

        /**
         * Rejects the tool call – the agent will skip the tool and inform the LLM.
         */
        void reject();
    }
}