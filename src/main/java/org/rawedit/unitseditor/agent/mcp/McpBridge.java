package org.rawedit.unitseditor.agent.mcp;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

/**
 * Connects agents that can only start a program and talk to it through its input and output. Started with {@code --mcp};
 * passes every message on to the running editor.
 */
public final class McpBridge {

    private McpBridge() {
    }

    public static void run() throws IOException {
        BufferedReader in = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8));
        PrintStream out = new PrintStream(new java.io.FileOutputStream(java.io.FileDescriptor.out), true,
                StandardCharsets.UTF_8);
        HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
        String line;
        while ((line = in.readLine()) != null) {
            if (line.isBlank()) continue;
            String answer = forward(client, line);
            if (answer != null && !answer.isBlank()) out.println(answer);
        }
    }

    private static String forward(HttpClient client, String line) {
        String problem;
        // Read every time, the editor may have been started with another port since
        McpAccess access = McpAccess.load();
        if (access == null) {
            problem = "The agent interface of Units Editor was never switched on (Settings > External agents).";
        } else {
            try {
                HttpResponse<String> response = client.send(HttpRequest.newBuilder(URI.create(access.url()))
                                .header("Authorization", "Bearer " + access.token())
                                .header("Content-Type", "application/json")
                                .header("Accept", "application/json, text/event-stream")
                                .POST(HttpRequest.BodyPublishers.ofString(line)).build(),
                        HttpResponse.BodyHandlers.ofString());
                if (response.statusCode() == 202) return null;
                if (response.statusCode() == 200) return response.body();
                problem = "Units Editor answered with HTTP " + response.statusCode();
            } catch (IOException e) {
                problem = "Units Editor is not running, or its agent interface is switched off (Settings > External agents).";
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return null;
            }
        }
        try {
            Object id = new JSONObject(line).opt("id");
            return id == null ? null : McpServer.error(id, -32000, problem).toString();
        } catch (JSONException e) {
            return McpServer.error(null, -32700, "Not valid JSON").toString();
        }
    }
}
