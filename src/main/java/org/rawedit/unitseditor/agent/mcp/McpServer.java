package org.rawedit.unitseditor.agent.mcp;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.agent.AgentTool;
import org.rawedit.unitseditor.agent.AgentTool.Effect;
import org.rawedit.unitseditor.agent.ToolBox;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Supplier;

/**
 * Offers the editor's tools to agents such as Claude Code through the Model Context Protocol (Streamable HTTP).
 * <p>
 * Only programs on this computer that know the token can connect. Web pages cannot: requests with a foreign origin or
 * host are refused.
 */
public final class McpServer {

    private static final Logger log = Logger.getClientInstance();
    private static final List<String> VERSIONS = List.of("2025-11-25", "2025-06-18", "2025-03-26", "2024-11-05");
    private static final int MAX_REQUEST = 8 << 20;

    private static final String INSTRUCTIONS = """
            Units Editor is an editor for mods of Star Wars: Empire at War and Forces of Corruption. The tools work on \
            the mod that is open in the editor. Paths are relative to the mod's Data folder. Edits appear in the editor \
            as unsaved changes the user can review and undo; save_file writes them to disk. Read and change files with \
            these tools rather than directly, otherwise unsaved changes in the editor are missed. Look up XML tags and \
            Lua functions with lookup_docs instead of relying on memory: many published lists are wrong. Objects such as \
            units are found with find_object, read with get_object and changed with set_tag and remove_tag. A file of the mod replaces \
            the game's file with the same path completely. list_problems shows what is wrong in the whole mod, unit_stats \
            calculates health and damage. screenshot shows the editor or a file such as a model. Everything without a \
            tool of its own can be reached like the user does it: list_ui, then click, set_value, press_key and drag. \
            File dialogs of the system cannot be operated.""";

    private final Supplier<ToolBox> tools;
    private final McpAccess access;
    private final String version;
    private HttpServer server;
    private ExecutorService executor;

    /**
     * @param tools the tools of the open project, or {@code null} while there is none
     */
    public McpServer(Supplier<ToolBox> tools, McpAccess access, String version) {
        this.tools = tools;
        this.access = access;
        this.version = version;
    }

    /**
     * @throws IOException if the port is taken
     */
    public synchronized void start() throws IOException {
        if (server != null) return;
        HttpServer created = HttpServer.create(
                new InetSocketAddress(InetAddress.getByName("127.0.0.1"), access.port()), 0);
        executor = Executors.newFixedThreadPool(4, r -> {
            Thread thread = new Thread(r, "Agent interface");
            thread.setDaemon(true);
            return thread;
        });
        created.setExecutor(executor);
        created.createContext("/mcp", this::handle);
        created.start();
        server = created;
        log.info("Agent interface listens on " + access.url());
    }

    public synchronized void stop() {
        if (server == null) return;
        server.stop(0);
        executor.shutdownNow();
        server = null;
    }

    public synchronized boolean isRunning() {
        return server != null;
    }

    public int port() {
        return server == null ? access.port() : server.getAddress().getPort();
    }

    private void handle(HttpExchange exchange) {
        try (exchange) {
            if (!isLocal(exchange)) {
                send(exchange, 403, null);
                return;
            }
            String given = exchange.getRequestHeaders().getFirst("Authorization");
            if (given == null || !MessageDigest.isEqual(given.getBytes(StandardCharsets.UTF_8),
                    ("Bearer " + access.token()).getBytes(StandardCharsets.UTF_8))) {
                exchange.getResponseHeaders().add("WWW-Authenticate", "Bearer");
                send(exchange, 401, null);
                return;
            }
            if (!exchange.getRequestMethod().equals("POST")) {
                // There are no messages of our own to listen to and no sessions to end
                exchange.getResponseHeaders().add("Allow", "POST");
                send(exchange, 405, null);
                return;
            }
            byte[] body = exchange.getRequestBody().readNBytes(MAX_REQUEST + 1);
            if (body.length > MAX_REQUEST) {
                send(exchange, 413, null);
                return;
            }
            String answer = answer(new String(body, StandardCharsets.UTF_8));
            send(exchange, answer == null ? 202 : 200, answer);
        } catch (IOException e) {
            log.debug("Agent disconnected: " + e.getMessage());
        } catch (RuntimeException e) {
            log.error(e);
        }
    }

    private static boolean isLocal(HttpExchange exchange) {
        String host = exchange.getRequestHeaders().getFirst("Host");
        if (host == null || !host.replaceFirst(":\\d+$", "").matches("127\\.0\\.0\\.1|localhost|\\[::1]")) return false;
        String origin = exchange.getRequestHeaders().getFirst("Origin");
        if (origin == null) return true;
        try {
            String name = URI.create(origin).getHost();
            return "localhost".equals(name) || "127.0.0.1".equals(name);
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    private static void send(HttpExchange exchange, int status, String json) throws IOException {
        if (json == null) {
            exchange.sendResponseHeaders(status, -1);
            return;
        }
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, bytes.length);
        exchange.getResponseBody().write(bytes);
    }

    /**
     * Answers a JSON-RPC message.
     *
     * @return the answer, or {@code null} if there is none to a notification
     */
    String answer(String message) {
        try {
            if (message.stripLeading().startsWith("[")) {
                JSONArray answers = new JSONArray();
                for (Object part : new JSONArray(message)) {
                    JSONObject answer = part instanceof JSONObject o ? answer(o) : error(null, -32600, "Not a request");
                    if (answer != null) answers.put(answer);
                }
                return answers.isEmpty() ? null : answers.toString();
            }
            JSONObject answer = answer(new JSONObject(message));
            return answer == null ? null : answer.toString();
        } catch (JSONException e) {
            return error(null, -32700, "Not valid JSON: " + e.getMessage()).toString();
        }
    }

    private JSONObject answer(JSONObject request) {
        Object id = request.opt("id");
        if (id == null) return null;
        JSONObject params = request.optJSONObject("params");
        if (params == null) params = new JSONObject();
        return switch (request.optString("method")) {
            case "initialize" -> {
                String wanted = params.optString("protocolVersion");
                yield result(id, new JSONObject()
                        .put("protocolVersion", VERSIONS.contains(wanted) ? wanted : VERSIONS.getFirst())
                        .put("capabilities", new JSONObject().put("tools", new JSONObject()))
                        .put("serverInfo", new JSONObject().put("name", "units-editor").put("title", "Units Editor")
                                .put("version", version))
                        .put("instructions", INSTRUCTIONS));
            }
            case "ping" -> result(id, new JSONObject());
            case "tools/list" -> result(id, new JSONObject().put("tools", definitions()));
            case "tools/call" -> result(id, call(params));
            default -> error(id, -32601, "Unknown method " + request.optString("method"));
        };
    }

    private JSONArray definitions() {
        JSONArray list = new JSONArray();
        ToolBox box = tools.get();
        if (box == null) return list;
        for (AgentTool tool : box.tools()) {
            list.put(new JSONObject().put("name", tool.name()).put("description", tool.description())
                    .put("inputSchema", tool.schema())
                    .put("annotations", new JSONObject().put("readOnlyHint", tool.effect() == Effect.READ)
                            .put("destructiveHint", tool.effect() == Effect.COMMIT).put("openWorldHint", false)));
        }
        return list;
    }

    private JSONObject call(JSONObject params) {
        ToolBox box = tools.get();
        JSONObject arguments = params.optJSONObject("arguments");
        ToolBox.Result result = box == null ? new ToolBox.Result(false, "No mod is open in Units Editor.")
                : box.run("Agent", params.optString("name"), arguments == null ? new JSONObject() : arguments);
        JSONArray content = new JSONArray().put(new JSONObject().put("type", "text").put("text", result.text()));
        if (result.picture() != null) {
            content.put(new JSONObject().put("type", "image").put("mimeType", "image/png")
                    .put("data", Base64.getEncoder().encodeToString(result.picture())));
        }
        return new JSONObject().put("isError", !result.ok()).put("content", content);
    }

    private static JSONObject result(Object id, JSONObject result) {
        return new JSONObject().put("jsonrpc", "2.0").put("id", id).put("result", result);
    }

    static JSONObject error(Object id, int code, String message) {
        return new JSONObject().put("jsonrpc", "2.0").put("id", id == null ? JSONObject.NULL : id)
                .put("error", new JSONObject().put("code", code).put("message", message));
    }
}
