package org.rawedit.ai.agent.tools;

import org.json.JSONObject;
import org.rawedit.ai.agent.CopilotTool;
import org.rawedit.unitseditor.settings.Language;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ResourceBundle;

/**
 * Reads the content of a single file from the mod project.
 *
 * <p>Access is restricted to the project root to prevent the agent from reading
 * arbitrary files from the filesystem.</p>
 */
public class FileReadTool implements CopilotTool {

    /** Maximum characters returned to the LLM to stay within context budget. */
    private static final int MAX_CHARS = 6000;

    private final Path projectRoot;

    public FileReadTool(Path projectRoot) {
        this.projectRoot = projectRoot.toAbsolutePath().normalize();
    }

    @Override
    public String getName() {
        return "file_read";
    }

    @Override
    public String getDescription() {
        return "Reads the content of a file in the mod project. " +
               "Use this to inspect XML unit definitions, LUA scripts, or config files.";
    }

    @Override
    public String getParameterSchema() {
        return """
                {
                  "path": {
                    "type": "string",
                    "description": "Relative path to the file within the project (e.g. \\"XML/Units/ISD.xml\\")"
                  }
                }""";
    }

    @Override
    public String getStatusMessage() {
        ResourceBundle bundle = ResourceBundle.getBundle("org/rawedit/unitseditor/bundle/components",
                Language.getLocale(), getClass().getClassLoader());
        return bundle.getString("copilot.tool.read_file");
    }

    @Override
    public String execute(JSONObject params) throws Exception {
        String relativePath = params.optString("path", "").trim();
        if (relativePath.isEmpty()) return "Error: 'path' parameter is required.";

        Path target = resolve(relativePath);
        if (target == null) return "Error: Access denied – path is outside the project directory.";
        if (!Files.exists(target)) return "Error: File not found: " + relativePath;
        if (Files.isDirectory(target)) return "Error: '" + relativePath + "' is a directory, not a file.";

        try {
            String content = Files.readString(target);
            if (content.length() > MAX_CHARS) {
                return content.substring(0, MAX_CHARS) +
                       "\n\n... (file truncated at %d / %d characters)".formatted(MAX_CHARS, content.length());
            }
            return content;
        } catch (IOException e) {
            return "Error reading file: " + e.getMessage();
        }
    }

    /**
     * Resolves a relative path against the project root and verifies it stays within bounds.
     * Returns null if the resolved path escapes the project root (path traversal guard).
     */
    private Path resolve(String relativePath) {
        try {
            Path resolved = projectRoot.resolve(relativePath).normalize();
            if (!resolved.startsWith(projectRoot)) return null;
            return resolved;
        } catch (Exception e) {
            return null;
        }
    }
}