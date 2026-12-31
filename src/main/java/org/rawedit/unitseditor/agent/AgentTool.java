package org.rawedit.unitseditor.agent;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;

/**
 * Something an assistant can do in the editor. The built-in Copilot and external agents use the same tools.
 */
public final class AgentTool {

    /** What a tool does to the outside, which decides whether the user is asked first. */
    public enum Effect {
        /** Only reads. */
        READ,
        /** Changes a document in its editor. It is not saved and can be undone there. */
        EDIT,
        /** Writes to disk or starts a program. */
        COMMIT
    }

    public enum Type {STRING, INTEGER, BOOLEAN}

    /**
     * @param fallback the value if the argument is missing, {@code null} for none
     * @param values   the allowed values, empty for any
     */
    public record Parameter(String name, Type type, String description, boolean required, Object fallback,
                            List<String> values) {
    }

    /**
     * @param text    the result for the model
     * @param picture a PNG that belongs to it, or {@code null}
     */
    public record Output(String text, byte[] picture) {
    }

    /** An action with a picture as its result. */
    public interface Viewer {
        Output run(Arguments arguments) throws Exception;
    }

    public interface Action {
        /**
         * @return the result for the model
         *
         * @throws ToolException if the arguments make no sense; the model may correct them
         */
        String run(Arguments arguments) throws Exception;
    }

    private final String name;
    private final String description;
    private final Effect effect;
    private final List<Parameter> parameters = new ArrayList<>();
    private Viewer action;

    public AgentTool(String name, Effect effect, String description) {
        this.name = name;
        this.effect = effect;
        this.description = description;
    }

    public AgentTool required(String name, Type type, String description, String... values) {
        parameters.add(new Parameter(name, type, description, true, null, List.of(values)));
        return this;
    }

    public AgentTool optional(String name, Type type, Object fallback, String description, String... values) {
        parameters.add(new Parameter(name, type, description, false, fallback, List.of(values)));
        return this;
    }

    public AgentTool does(Action action) {
        this.action = arguments -> new Output(action.run(arguments), null);
        return this;
    }

    public AgentTool shows(Viewer viewer) {
        this.action = viewer;
        return this;
    }

    public String name() {
        return name;
    }

    public String description() {
        return description;
    }

    public Effect effect() {
        return effect;
    }

    /**
     * The parameters as JSON schema, as Ollama, OpenAI, Anthropic and MCP expect it.
     */
    public JSONObject schema() {
        JSONObject properties = new JSONObject();
        JSONArray required = new JSONArray();
        for (Parameter p : parameters) {
            JSONObject property = new JSONObject()
                    .put("type", p.type.name().toLowerCase(Locale.ROOT)).put("description", p.description);
            if (!p.values.isEmpty()) property.put("enum", new JSONArray(p.values));
            properties.put(p.name, property);
            if (p.required) required.put(p.name);
        }
        return new JSONObject().put("type", "object").put("properties", properties).put("required", required);
    }

    /**
     * Checks and converts the arguments and runs the tool.
     */
    public String run(JSONObject raw) throws Exception {
        return call(raw).text;
    }

    /** Like {@link #run}, with the picture. */
    public Output call(JSONObject raw) throws Exception {
        return action.run(prepare(raw));
    }

    /**
     * Small models send numbers as text, leave out optional values or write a parameter's name slightly differently.
     * All of that is repaired, only what is really missing is an error.
     */
    Arguments prepare(JSONObject raw) throws ToolException {
        JSONObject given = new JSONObject();
        List<String> unknown = new ArrayList<>();
        for (Iterator<String> it = raw.keys(); it.hasNext(); ) {
            String key = it.next();
            Parameter p = byName(key);
            if (p == null) unknown.add(key);
            else given.put(p.name, raw.get(key));
        }
        List<Parameter> missing = parameters.stream().filter(p -> p.required && blank(given, p.name)).toList();
        // If a tool needs only one value, it is clear which one a wrongly named argument is
        if (missing.size() == 1 && unknown.size() == 1 && parameters.stream().filter(p -> p.required).count() == 1) {
            given.put(missing.getFirst().name, raw.get(unknown.getFirst()));
        }

        JSONObject result = new JSONObject();
        List<String> errors = new ArrayList<>();
        for (Parameter p : parameters) {
            // An empty string is a value for text parameters such as new_text
            if (!given.has(p.name) || given.isNull(p.name) || p.type != Type.STRING && blank(given, p.name)) {
                if (p.required) errors.add("Missing argument '%s': %s".formatted(p.name, p.description));
                else if (p.fallback != null) result.put(p.name, p.fallback);
                continue;
            }
            try {
                result.put(p.name, convert(p, given.get(p.name)));
            } catch (IllegalArgumentException e) {
                errors.add("Argument '%s' must be %s.".formatted(p.name, p.values.isEmpty()
                        ? "of type " + p.type.name().toLowerCase(Locale.ROOT) : "one of " + p.values));
            }
        }
        if (!errors.isEmpty()) throw new ToolException(String.join(" ", errors));
        return new Arguments(result);
    }

    private static boolean blank(JSONObject json, String key) {
        return !json.has(key) || json.isNull(key) || json.get(key).toString().isBlank();
    }

    private Parameter byName(String key) {
        String wanted = key.toLowerCase(Locale.ROOT).replaceAll("[^a-z]", "");
        for (Parameter p : parameters) if (p.name.replace("_", "").equals(wanted)) return p;
        return null;
    }

    private static Object convert(Parameter p, Object value) {
        switch (p.type) {
            case INTEGER -> {
                return (int) Double.parseDouble(value.toString().trim());
            }
            case BOOLEAN -> {
                return switch (value.toString().trim().toLowerCase(Locale.ROOT)) {
                    case "true", "yes", "1", "ja" -> true;
                    case "false", "no", "0", "nein" -> false;
                    default -> throw new IllegalArgumentException();
                };
            }
            default -> {
                String text = value instanceof JSONArray array ? array.toList().stream().map(String::valueOf)
                        .collect(java.util.stream.Collectors.joining(", ")) : value.toString();
                if (p.values.isEmpty()) return text;
                for (String allowed : p.values) if (allowed.equalsIgnoreCase(text.trim())) return allowed;
                if (text.isBlank() && p.fallback != null) return p.fallback;
                throw new IllegalArgumentException();
            }
        }
    }

    /**
     * Checked arguments.
     */
    public record Arguments(JSONObject values) {

        public String text(String name) {
            return values.optString(name, "");
        }

        public String line(String name) {
            return text(name).trim();
        }

        public int number(String name) {
            return values.optInt(name, 0);
        }

        public boolean flag(String name) {
            return values.optBoolean(name, false);
        }

        public boolean has(String name) {
            return values.has(name) && !text(name).isBlank();
        }
    }
}
