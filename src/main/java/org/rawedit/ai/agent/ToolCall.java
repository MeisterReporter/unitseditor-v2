package org.rawedit.ai.agent;

import org.json.JSONObject;

/**
 * Represents a single tool invocation parsed from the LLM's response.
 *
 * <p>The LLM signals a tool call using XML tags:</p>
 * <pre>{@code
 * <tool_call>
 *   <n>read_file</n>
 *   <params>{"path": "units/Imperial/StarDestroyer.xml"}</params>
 * </tool_call>
 * }</pre>
 */
public class ToolCall {

    /**
     * The name of the tool to invoke (matches {@link CopilotTool#getName()}).
     */
    public final String toolName;

    /**
     * The parameters to pass to the tool.
     */
    public final JSONObject params;

    /**
     * The raw XML string of the tool call as it appeared in the LLM response.
     */
    public final String rawXml;

    public ToolCall(String toolName, JSONObject params, String rawXml) {
        this.toolName = toolName;
        this.params = params;
        this.rawXml = rawXml;
    }

    @Override
    public String toString() {
        return "ToolCall{name='" + toolName + "', params=" + params + "}";
    }
}