package org.rawedit.ai.agent;

import org.json.JSONObject;
import org.rawedit.unitseditor.settings.Language;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.ResourceBundle;

/**
 * Registry for all {@link CopilotTool} instances available to the {@link CopilotAgent}.
 *
 * <p>Tools are registered by name and can be looked up and executed by the agent during
 * the ReAct loop. The registry also generates the tool documentation block that is injected into the system
 * prompt.</p>
 */
public class ToolRegistry {

    private final Map<String, CopilotTool> tools = new LinkedHashMap<>();

    /**
     * Registers a tool. If a tool with the same name already exists, it is replaced.
     *
     * @param tool the tool to register
     */
    public void register(CopilotTool tool) {
        tools.put(tool.getName(), tool);
    }

    /**
     * Removes a tool by name.
     *
     * @param name the tool name to remove
     */
    public void unregister(String name) {
        tools.remove(name);
    }

    /**
     * Returns the tool registered under the given name, or {@code null} if not found.
     *
     * @param name tool name
     *
     * @return the tool, or {@code null}
     */
    public CopilotTool get(String name) {
        return tools.get(name);
    }

    /**
     * Returns all registered tools as an unmodifiable list.
     */
    public List<CopilotTool> getAll() {
        return new ArrayList<>(tools.values());
    }

    /**
     * Returns {@code true} if no tools are registered.
     */
    public boolean isEmpty() {
        return tools.isEmpty();
    }

    /**
     * Executes a tool by name with the given parameters.
     *
     * @param name   the tool name
     * @param params the parameters to pass
     *
     * @return the tool's result string
     *
     * @throws ToolNotFoundException if no tool with the given name is registered
     * @throws Exception             if the tool itself throws during execution
     */
    public String execute(String name, JSONObject params) throws Exception {
        CopilotTool tool = tools.get(name);
        if (tool == null) {
            throw new ToolNotFoundException("Unknown tool: '" + name + "'");
        }
        return tool.execute(params);
    }

    /**
     * Generates the tools documentation block for injection into the system prompt.
     *
     * <p>Format:</p>
     * <pre>
     * ## Available Tools
     *
     * ### read_file
     * Description: Reads the content of a file.
     * Requires confirmation: No
     * Parameters:
     * { "path": { "type": "string", "description": "..." } }
     * ...
     * </pre>
     *
     * @return formatted tool documentation string, or empty string if no tools registered
     */
    public String buildSystemPromptBlock() {
        if (tools.isEmpty()) return "";

        StringBuilder sb = new StringBuilder();
        sb.append("## Available Tools\n\n");
        sb.append("You must call tools using the following XML format:\n\n");
        sb.append("<tool_call>\n");
        sb.append("  <name>tool_name</name>\n");
        sb.append("  <params>{\"key\": \"value\"}</params>\n");
        sb.append("</tool_call>\n\n");
        sb.append("Wait for the tool result before continuing. ");
        sb.append("You may call multiple tools sequentially. ");
        sb.append("Only call tools when necessary to answer the user's request.\n\n");
        sb.append("### Tools\n\n");

        for (CopilotTool tool : tools.values()) {
            sb.append("**").append(tool.getName()).append("**\n");
            sb.append("- Description: ").append(tool.getDescription()).append("\n");
            sb.append("- Requires confirmation: ").append(tool.requiresConfirmation() ? "Yes" : "No").append("\n");
            sb.append("- Parameters:\n```json\n").append(tool.getParameterSchema()).append("\n```\n\n");
        }

        return sb.toString();
    }

    public String getToolStatusMessage(String toolName) {
        for (CopilotTool tool : tools.values()) {
            if (tool.getName().equals(toolName)) return tool.getStatusMessage();
        }
        ResourceBundle bundle = ResourceBundle.getBundle("org/rawedit/unitseditor/bundle/components",
                Language.getLocale(), getClass().getClassLoader());
        return bundle.getString("copilot.tool.not_found").formatted("%s", toolName);
    }

    // ----------------
    // Exceptions -----
    // ----------------

    public static class ToolNotFoundException extends RuntimeException {
        public ToolNotFoundException(String message) {
            super(message);
        }
    }
}