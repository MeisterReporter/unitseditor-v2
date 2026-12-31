package org.rawedit.unitseditor.agent.mcp;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * Where the agent interface is and the secret that opens it. Kept in {@code ~/.ue/mcp.json}, so that an agent has to be
 * set up only once.
 */
public record McpAccess(int port, String token) {

    public static File file() {
        return new File(new File(System.getProperty("user.home"), ".ue"), "mcp.json");
    }

    public String url() {
        return "http://127.0.0.1:%d/mcp".formatted(port);
    }

    /** The command that connects Claude Code. */
    public String claudeCommand() {
        return "claude mcp add --transport http units-editor %s --header \"Authorization: Bearer %s\""
                .formatted(url(), token);
    }

    /** The entry for the configuration file most other agents use. */
    public String json() {
        return new JSONObject().put("mcpServers", new JSONObject().put("units-editor", new JSONObject()
                .put("type", "http").put("url", url())
                .put("headers", new JSONObject().put("Authorization", "Bearer " + token)))).toString(2);
    }

    /** @return the access that was saved last, or {@code null} */
    public static McpAccess load() {
        try {
            JSONObject json = new JSONObject(Files.readString(file().toPath()));
            return new McpAccess(json.getInt("port"), json.getString("token"));
        } catch (IOException | JSONException e) {
            return null;
        }
    }

    /**
     * The access for a port, with the known token or a new one.
     */
    public static McpAccess forPort(int port) throws IOException {
        McpAccess known = load();
        if (known != null && known.port == port) return known;
        String token;
        if (known != null) {
            token = known.token;
        } else {
            byte[] random = new byte[24];
            new SecureRandom().nextBytes(random);
            token = Base64.getUrlEncoder().withoutPadding().encodeToString(random);
        }
        McpAccess access = new McpAccess(port, token);
        Path path = file().toPath();
        Files.createDirectories(path.getParent());
        if (!Files.exists(path) && path.getFileSystem().supportedFileAttributeViews().contains("posix")) {
            Files.createFile(path, PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")));
        }
        Files.writeString(path, new JSONObject().put("port", port).put("token", token).toString(2));
        return access;
    }
}
