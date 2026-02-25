package org.rawedit.ai.agent;

import org.json.JSONObject;

/**
 * Interface for tools that the CopilotAgent can invoke during the ReAct loop.
 *
 * <p>Each tool represents a discrete action the AI can request, such as reading a file,
 * searching the project, or modifying a unit's hardpoints.</p>
 *
 * <p>Tools are divided into two categories:</p>
 * <ul>
 *   <li><strong>Read-only tools</strong> – executed immediately without user confirmation</li>
 *   <li><strong>Write tools</strong> – require explicit user confirmation before execution</li>
 * </ul>
 */
public interface CopilotTool {

    /**
     * The tool name used by the LLM to invoke this tool. Must be unique, lowercase, and use underscores (e.g.
     * {@code "read_file"}).
     */
    String getName();

    /**
     * A short description of what this tool does. This is injected into the system prompt so the model knows when to
     * use it.
     */
    String getDescription();

    /**
     * JSON Schema describing the parameters this tool accepts. Used in the system prompt to guide the model's parameter
     * generation.
     *
     * <p>Example:</p>
     * <pre>{@code
     * {
     *   "path": { "type": "string", "description": "Relative path to the file" }
     * }
     * }</pre>
     */
    String getParameterSchema();

    /**
     * Executes the tool with the given parameters.
     *
     * @param params JSON object containing the parameters as described in {@link #getParameterSchema()}
     *
     * @return a string result that will be passed back to the LLM as tool output
     *
     * @throws Exception if the tool fails; the error message will be passed back to the LLM
     */
    String execute(JSONObject params) throws Exception;

    String getStatusMessage();

    /**
     * Whether this tool modifies state and therefore requires user confirmation before execution. Defaults to
     * {@code false} (read-only).
     *
     * <p>When {@code true}, the {@link CopilotAgent} will pause and ask the user via a
     * {@link ConfirmationCallback} before calling {@link #execute(JSONObject)}.</p>
     */
    default boolean requiresConfirmation() {
        return false;
    }
}