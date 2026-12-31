package org.rawedit.unitseditor.agent.mcp;

import org.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.rawedit.unitseditor.agent.AgentTool;
import org.rawedit.unitseditor.agent.AgentTool.Effect;
import org.rawedit.unitseditor.agent.AgentTool.Type;
import org.rawedit.unitseditor.agent.ToolBox;
import org.rawedit.unitseditor.agent.ToolException;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class McpServerTest {

    private McpServer server;

    @BeforeEach
    void start() throws IOException {
        ToolBox box = new ToolBox(List.of(new AgentTool("echo", Effect.READ, "Says it again")
                .required("text", Type.STRING, "What to say").does(a -> {
                    if (a.text("text").equals("bad")) throw new ToolException("Say something nice.");
                    return a.text("text");
                }), new AgentTool("look", Effect.READ, "Shows a picture")
                .shows(a -> new AgentTool.Output("A picture", new byte[]{1, 2, 3}))));
        server = new McpServer(() -> box, new McpAccess(0, "secret"), "2.0");
        server.start();
    }

    @AfterEach
    void stop() {
        server.stop();
    }

    private HttpResponse<String> post(String body, String token, String origin) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:%d/mcp".formatted(server.port())))
                .header("Authorization", "Bearer " + token).POST(HttpRequest.BodyPublishers.ofString(body));
        if (origin != null) request.header("Origin", origin);
        return HttpClient.newHttpClient().send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private JSONObject ask(String method, String params) throws Exception {
        HttpResponse<String> response = post("{\"jsonrpc\":\"2.0\",\"id\":7,\"method\":\"%s\",\"params\":%s}"
                .formatted(method, params), "secret", null);
        assertEquals(200, response.statusCode());
        JSONObject answer = new JSONObject(response.body());
        assertEquals(7, answer.getInt("id"));
        return answer;
    }

    @Test
    void speaksTheProtocol() throws Exception {
        JSONObject hello = ask("initialize", "{\"protocolVersion\":\"2025-06-18\"}").getJSONObject("result");
        assertEquals("2025-06-18", hello.getString("protocolVersion"));
        assertTrue(hello.getJSONObject("capabilities").has("tools"));
        assertEquals(202, post("{\"jsonrpc\":\"2.0\",\"method\":\"notifications/initialized\"}", "secret", null).statusCode());

        JSONObject tool = ask("tools/list", "{}").getJSONObject("result").getJSONArray("tools").getJSONObject(0);
        assertEquals("text", tool.getJSONObject("inputSchema").getJSONArray("required").getString(0));

        JSONObject good = ask("tools/call", "{\"name\":\"echo\",\"arguments\":{\"text\":\"Größe\"}}").getJSONObject("result");
        assertFalse(good.getBoolean("isError"));
        assertEquals("Größe", good.getJSONArray("content").getJSONObject(0).getString("text"));
        assertTrue(ask("tools/call", "{\"name\":\"echo\",\"arguments\":{\"text\":\"bad\"}}").getJSONObject("result")
                .getBoolean("isError"));
        assertEquals(-32601, ask("nonsense", "{}").getJSONObject("error").getInt("code"));
    }

    @Test
    void refusesStrangers() throws Exception {
        assertEquals(401, post("{}", "wrong", null).statusCode());
        assertEquals(403, post("{}", "secret", "https://example.com").statusCode());
        assertEquals(403, post("{}", "secret", "https://localhost.example.com").statusCode());
    }

    @Test
    void sendsPictures() throws Exception {
        var content = ask("tools/call", "{\"name\":\"look\"}").getJSONObject("result").getJSONArray("content");
        assertEquals("A picture", content.getJSONObject(0).getString("text"));
        assertEquals("image", content.getJSONObject(1).getString("type"));
        assertEquals("image/png", content.getJSONObject(1).getString("mimeType"));
        assertEquals("AQID", content.getJSONObject(1).getString("data"));
    }
}
