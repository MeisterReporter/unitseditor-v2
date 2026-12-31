package org.rawedit.unitseditor.agent;

import org.json.JSONArray;
import org.json.JSONObject;
import org.rawedit.logging.Logger;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Runs tools for an assistant and reports what happened, so that the user can follow it.
 */
public final class ToolBox {

    private static final Logger log = Logger.getClientInstance();

    /**
     * @param ok      whether the tool did what it was asked
     * @param text    the result or the error for the model
     * @param picture a PNG that belongs to the result, or {@code null}
     */
    public record Result(boolean ok, String text, byte[] picture) {

        public Result(boolean ok, String text) {
            this(ok, text, null);
        }
    }

    /** A call that is done, for the display. */
    public record Event(String caller, AgentTool tool, JSONObject arguments, Result result) {
    }

    private final Map<String, AgentTool> tools = new LinkedHashMap<>();
    private final List<Consumer<Event>> listeners = new java.util.concurrent.CopyOnWriteArrayList<>();

    public ToolBox(List<AgentTool> tools) {
        for (AgentTool tool : tools) this.tools.put(tool.name(), tool);
    }

    public List<AgentTool> tools() {
        return List.copyOf(tools.values());
    }

    /**
     * Finds a tool, also if its name is slightly wrong: {@code readFile} or {@code tools.read_file}.
     *
     * @return the tool or {@code null}
     */
    public AgentTool find(String name) {
        AgentTool exact = tools.get(name);
        if (exact != null) return exact;
        String last = name.substring(name.lastIndexOf('.') + 1);
        return tools.get(String.valueOf(NameMatcher.match(last, tools.keySet()).match()));
    }

    /**
     * Runs a tool. Never throws: errors are results the model can react to.
     */
    public Result run(String caller, String name, JSONObject arguments) {
        AgentTool tool = find(name);
        if (tool == null) {
            return new Result(false, "There is no tool '%s'. Tools: %s".formatted(name, String.join(", ", tools.keySet())));
        }
        Result result;
        try {
            AgentTool.Output output = tool.call(arguments);
            result = new Result(true, output.text(), output.picture());
        } catch (ToolException e) {
            result = new Result(false, e.getMessage());
        } catch (Exception e) {
            log.error("Tool " + name + " failed with " + arguments);
            log.error(e);
            result = new Result(false, "The tool failed: " + e.getMessage());
        }
        Event event = new Event(caller, tool, arguments, result);
        for (Consumer<Event> listener : listeners) listener.accept(event);
        return result;
    }

    public void addListener(Consumer<Event> listener) {
        listeners.add(listener);
    }

    /**
     * The tools in the form of Ollama and OpenAI.
     */
    public JSONArray functions() {
        JSONArray result = new JSONArray();
        for (AgentTool tool : tools.values()) {
            result.put(new JSONObject().put("type", "function").put("function", new JSONObject()
                    .put("name", tool.name()).put("description", tool.description())
                    .put("parameters", tool.schema())));
        }
        return result;
    }
}
