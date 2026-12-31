package org.rawedit.ai.llm;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Tool calls in the text of an answer.
 * <p>
 * Some good small models, such as Gemma 3, have no interface for tools, and others sometimes write a call as text
 * instead of using it. Both can be read here: a JSON object with the name of a known tool, wherever it is.
 */
final class TextCalls {

    private TextCalls() {
    }

    /**
     * Describes the tools for a model that cannot be given them directly.
     */
    static String instructions(JSONArray tools) {
        StringBuilder b = new StringBuilder("""
                
                
                # Tools
                To use a tool, answer with nothing but a JSON object in this form, and wait for the result:
                {"tool": "tool_name", "arguments": {"argument": "value"}}
                You may write several objects, each on its own line. Never invent a result. Arguments with ? are optional.
                """);
        for (int i = 0; i < tools.length(); i++) {
            JSONObject f = tools.getJSONObject(i).getJSONObject("function");
            JSONObject schema = f.getJSONObject("parameters");
            JSONObject properties = schema.getJSONObject("properties");
            List<Object> required = schema.getJSONArray("required").toList();
            List<String> names = new ArrayList<>();
            for (String name : properties.keySet()) {
                JSONObject p = properties.getJSONObject(name);
                names.add("%s%s: %s".formatted(name, required.contains(name) ? "" : "?", p.has("enum")
                        ? p.getJSONArray("enum").join("|") : p.getString("description")));
            }
            b.append("- ").append(f.getString("name")).append('(').append(String.join("; ", names)).append("): ")
                    .append(f.getString("description")).append('\n');
        }
        return b.toString();
    }

    static Set<String> names(JSONArray tools) {
        Set<String> result = new HashSet<>();
        for (int i = 0; i < tools.length(); i++) {
            result.add(tools.getJSONObject(i).getJSONObject("function").getString("name"));
        }
        return result;
    }

    /**
     * Splits an answer into its words and the calls in it.
     */
    static ChatModel.Reply parse(String text, Set<String> tools) {
        List<ChatModel.Call> calls = new ArrayList<>();
        StringBuilder rest = new StringBuilder();
        int i = 0;
        while (i < text.length()) {
            int start = text.indexOf('{', i);
            if (start < 0) break;
            int end = endOfObject(text, start);
            ChatModel.Call call = end < 0 ? null : read(text.substring(start, end), tools);
            if (call == null) {
                rest.append(text, i, start + 1);
                i = start + 1;
            } else {
                rest.append(text, i, start);
                calls.add(call);
                i = end;
            }
        }
        rest.append(text.substring(Math.min(i, text.length())));
        if (calls.isEmpty()) return new ChatModel.Reply(text, calls);
        // What is left of the wrapping
        String words = rest.toString().replaceAll("</?(tool_call|function_call|tool)[^>]*>", "")
                .replaceAll("```(json|tool_code|tool_call)?\\s*```", "").replaceAll("(?m)^\\s*[\\[\\],]+\\s*$", "").strip();
        return new ChatModel.Reply(words, calls);
    }

    private static ChatModel.Call read(String json, Set<String> tools) {
        try {
            JSONObject o = new JSONObject(json);
            JSONObject f = o.optJSONObject("function");
            if (f != null) o = f;
            for (String key : new String[]{"tool", "name", "tool_name", "function"}) {
                String name = o.optString(key);
                if (!tools.contains(name)) continue;
                Object arguments = o.opt("arguments");
                if (arguments == null) arguments = o.opt("parameters");
                if (arguments == null) arguments = o.opt("params");
                if (arguments == null) {
                    // The arguments next to the name
                    o.remove(key);
                    arguments = o;
                }
                return new ChatModel.Call("", name, HttpModel.arguments(arguments), null);
            }
        } catch (JSONException e) {
            // Just text with braces
        }
        return null;
    }

    private static int endOfObject(String text, int start) {
        int depth = 0;
        boolean quoted = false;
        for (int i = start; i < text.length(); i++) {
            char c = text.charAt(i);
            if (quoted) {
                if (c == '\\') i++;
                else if (c == '"') quoted = false;
            } else if (c == '"') {
                quoted = true;
            } else if (c == '{') {
                depth++;
            } else if (c == '}' && --depth == 0) {
                return i + 1;
            }
        }
        return -1;
    }
}
