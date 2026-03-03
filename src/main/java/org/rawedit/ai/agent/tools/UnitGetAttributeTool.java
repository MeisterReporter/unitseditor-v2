package org.rawedit.ai.agent.tools;

import org.json.JSONObject;
import org.rawedit.ai.agent.CopilotTool;
import org.rawedit.unitseditor.Instance;
import org.rawedit.unitseditor.settings.Language;
import org.rawedit.unitseditor.util.FuzzySearchUtil;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.ResourceBundle;
import java.util.stream.Stream;

/**
 * Reads specific XML tag values from a named GameObject in the project.
 *
 * <p>More targeted than {@link FileReadTool} – instead of returning the whole file,
 * it extracts only the requested tag(s) from the named unit, keeping the LLM context lean.</p>
 *
 * <p>Example use: "What is the Hull_Points of the Imperial_Star_Destroyer?"</p>
 */
public class UnitGetAttributeTool implements CopilotTool {

    private final Path projectRoot;

    public UnitGetAttributeTool(Path projectRoot) {
        this.projectRoot = projectRoot.toAbsolutePath().normalize();
    }

    @Override
    public String getName() {
        return "unit_get_attribute";
    }

    @Override
    public String getDescription() {
        return "Reads specific XML tag values from a named GameObject in the project. " +
                "Use this instead of file_read when you only need one or a few attributes from a unit " +
                "(e.g. Hull_Points, Affiliation, Space_Layer, hardpoint list).";
    }

    @Override
    public String getParameterSchema() {
        return """
                {
                  "unit": {
                    "type": "string",
                    "description": "Exact or partial Name attribute of the GameObject (e.g. \\"Imperial_Star_Destroyer\\")"
                  },
                  "tags": {
                    "type": "string",
                    "description": "Comma-separated list of XML tags to retrieve (e.g. \\"Hull_Points,Affiliation,Space_Layer\\"). Use \\"*\\" for all tags."
                  },
                  "directory": {
                    "type": "string",
                    "description": "Subdirectory to search in. Defaults to entire project.",
                    "default": ""
                  }
                }""";
    }

    @Override
    public String getStatusMessage() {
        ResourceBundle bundle = ResourceBundle.getBundle("org/rawedit/unitseditor/bundle/components",
                Language.getLocale(), getClass().getClassLoader());
        return bundle.getString("copilot.tool.unit_get_attributes");
    }

    @Override
    public String execute(JSONObject params) throws Exception {
        String unitQuery = params.optString("unit", "").trim();
        String tagsParam = params.optString("tags", "*").trim();
        String directory = params.optString("directory", "").trim();

        if (unitQuery.isEmpty()) return "Error: 'unit' parameter is required.";

        List<String> requestedTags = tagsParam.equals("*")
                ? List.of()
                : List.of(tagsParam.split("\\s*,\\s*"));

        Path searchRoot = projectRoot;
        if (!directory.isEmpty()) {
            searchRoot = resolve(directory);
            if (searchRoot == null) return "Error: Access denied.";
            if (!Files.exists(searchRoot)) return "Error: Directory not found: " + directory;
        }

        List<String> results = new ArrayList<>();
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
        DocumentBuilder builder = factory.newDocumentBuilder();
        builder.setErrorHandler(null);

        try (Stream<Path> paths = Files.walk(searchRoot)) {
            List<File> xmlFiles = paths
                    .filter(Files::isRegularFile)
                    .filter(p -> p.toString().endsWith(".xml"))
                    .map(Path::toFile)
                    .toList();
            List<File> visited = new ArrayList<>();

            List<String> matches = FuzzySearchUtil.findMatches(
                    new ArrayList<>(Instance.getUnitIdentifier().keySet()),
                    unitQuery,
                    s -> s,
                    0.4
            );
            for (String match : matches) {
                List<File> files = Instance.lookupUnitIdentifier(match);
                ArrayList<File> difference = new ArrayList<>(xmlFiles);
                difference.removeAll(files);
                // Match!
                if (difference.size() != xmlFiles.size()) {
                    for (File file : files) {
                        if (xmlFiles.contains(file) && !visited.contains(file)) {
                            try {
                                Document doc = builder.parse(file);
                                doc.getDocumentElement().normalize();

                                Element unit = findUnit(doc, match);
                                if (unit == null) continue;

                                String relPath = projectRoot.relativize(file.toPath()).toString().replace("\\", "/");
                                results.add(formatUnit(unit, relPath, requestedTags));
                                visited.add(file);
                            } catch (Exception ignored) {
                                // Skip unparseable XML files silently
                            }
                        }
                    }
                }
            }
        }

        if (results.isEmpty()) {
            return "No GameObject found with name matching: \"" + unitQuery + "\"";
        }

        StringBuilder sb = new StringBuilder();
        sb.append("Found %d result(s):\n\n".formatted(results.size()));
        for (String r : results) sb.append(r).append("\n");
        return sb.toString().trim();
    }

    private Element findUnit(Document doc, String query) {
        NodeList children = doc.getDocumentElement().getChildNodes();
        String lowerQuery = query.toLowerCase();

        for (int i = 0; i < children.getLength(); i++) {
            if (!(children.item(i) instanceof Element el)) continue;
            String name = el.getAttribute("Name");
            if (name.toLowerCase().contains(lowerQuery)) return el;
        }
        return null;
    }

    private String formatUnit(Element unit, String sourceFile, List<String> requestedTags) {
        StringBuilder sb = new StringBuilder();
        sb.append("GameObject: %s\n".formatted(unit.getAttribute("Name")));
        sb.append("Source: %s\n\n".formatted(sourceFile));

        if (requestedTags.isEmpty()) {
            // Return all direct child tags
            NodeList children = unit.getChildNodes();
            List<String> lines = new ArrayList<>();
            for (int i = 0; i < children.getLength(); i++) {
                if (!(children.item(i) instanceof Element child)) continue;
                String value = child.getTextContent().trim();
                if (!value.isEmpty()) {
                    lines.add("  <%s>%s</%s>".formatted(child.getTagName(), value, child.getTagName()));
                }
            }
            if (lines.isEmpty()) {
                sb.append("(no child tags found)");
            } else {
                lines.forEach(l -> sb.append(l).append("\n"));
            }
        } else {
            // Return only requested tags
            for (String tag : requestedTags) {
                NodeList nodes = unit.getElementsByTagName(tag.trim());
                if (nodes.getLength() == 0) {
                    sb.append("  <%s>  (not found)\n".formatted(tag));
                } else {
                    for (int i = 0; i < nodes.getLength(); i++) {
                        String value = nodes.item(i).getTextContent().trim();
                        sb.append("  <%s>%s</%s>\n".formatted(tag, value, tag));
                    }
                }
            }
        }

        return sb.toString().trim();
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