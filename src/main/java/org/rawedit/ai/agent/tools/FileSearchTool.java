package org.rawedit.ai.agent.tools;

import org.json.JSONObject;
import org.rawedit.ai.agent.CopilotTool;
import org.rawedit.unitseditor.settings.Language;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.ResourceBundle;
import java.util.stream.Stream;

/**
 * Lists files in the project directory, optionally filtered by name pattern.
 *
 * <p>Supports two modes:</p>
 * <ul>
 *   <li><strong>List</strong> – lists all files in a directory (shallow or recursive)</li>
 *   <li><strong>Search</strong> – finds files whose name contains a search term</li>
 * </ul>
 */
public class FileSearchTool implements CopilotTool {

    private static final int MAX_RESULTS = 50;

    private final Path projectRoot;

    public FileSearchTool(Path projectRoot) {
        this.projectRoot = projectRoot.toAbsolutePath().normalize();
    }

    @Override
    public String getName() {
        return "file_search";
    }

    @Override
    public String getDescription() {
        return "Searches for files in the mod project by name. " +
               "Use this to find XML unit files, LUA scripts, or any project file. " +
               "Can also list the contents of a specific directory.";
    }

    @Override
    public String getParameterSchema() {
        return """
                {
                  "query": {
                    "type": "string",
                    "description": "File name or partial name to search for (e.g. \\"StarDestroyer\\", \\"ISD\\"). Leave empty to list all files."
                  },
                  "directory": {
                    "type": "string",
                    "description": "Subdirectory to search in (e.g. \\"XML/Units\\"). Defaults to project root.",
                    "default": ""
                  },
                  "recursive": {
                    "type": "boolean",
                    "description": "Whether to search subdirectories recursively. Default: true.",
                    "default": true
                  }
                }""";
    }

    @Override
    public String getStatusMessage() {
        ResourceBundle bundle = ResourceBundle.getBundle("org/rawedit/unitseditor/bundle/components",
                Language.getLocale(), getClass().getClassLoader());
        return bundle.getString("copilot.tool.search_file");
    }

    @Override
    public String execute(JSONObject params) throws Exception {
        String query     = params.optString("query", "").trim().toLowerCase();
        String directory = params.optString("directory", "").trim();
        boolean recursive = params.optBoolean("recursive", true);

        Path searchRoot = projectRoot;
        if (!directory.isEmpty()) {
            searchRoot = resolve(directory);
            if (searchRoot == null) return "Error: Access denied – path is outside the project directory.";
            if (!Files.exists(searchRoot)) return "Error: Directory not found: " + directory;
            if (!Files.isDirectory(searchRoot)) return "Error: '" + directory + "' is not a directory.";
        }

        try {
            List<Path> matches = findFiles(searchRoot, query, recursive);

            if (matches.isEmpty()) {
                return query.isEmpty()
                        ? "No files found in: " + (directory.isEmpty() ? "(project root)" : directory)
                        : "No files found matching: \"" + query + "\"";
            }

            StringBuilder sb = new StringBuilder();
            sb.append("Found %d file(s)%s:\n".formatted(
                    Math.min(matches.size(), MAX_RESULTS),
                    matches.size() > MAX_RESULTS ? " (showing first " + MAX_RESULTS + ")" : ""
            ));

            for (Path match : matches.subList(0, Math.min(matches.size(), MAX_RESULTS))) {
                String rel = projectRoot.relativize(match).toString().replace("\\", "/");
                sb.append("  ").append(rel).append("\n");
            }

            return sb.toString().trim();

        } catch (IOException e) {
            return "Error searching files: " + e.getMessage();
        }
    }

    private List<Path> findFiles(Path root, String query, boolean recursive) throws IOException {
        try (Stream<Path> stream = recursive ? Files.walk(root) : Files.list(root)) {
            return stream
                    .filter(Files::isRegularFile)
                    .filter(p -> query.isEmpty() || p.getFileName().toString().toLowerCase().contains(query))
                    .sorted(Comparator.comparing(p -> p.getFileName().toString()))
                    .toList();
        }
    }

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