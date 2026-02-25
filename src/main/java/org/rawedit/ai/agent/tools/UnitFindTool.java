package org.rawedit.ai.agent.tools;

import org.json.JSONObject;
import org.rawedit.ai.agent.CopilotTool;
import org.rawedit.unitseditor.settings.Language;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.ResourceBundle;
import java.util.stream.Stream;

/**
 * Searches for GameObjects (units, buildings, projectiles, etc.) across all XML files
 * in the project by name or by the value of a specific XML tag.
 *
 * <p>EaW XML files define GameObjects as top-level elements with a {@code Name} attribute.
 * This tool scans all XMLs and returns matching entries with their source file.</p>
 */
public class UnitFindTool implements CopilotTool {

    private static final int MAX_RESULTS = 20;

    private final Path projectRoot;

    public UnitFindTool(Path projectRoot) {
        this.projectRoot = projectRoot.toAbsolutePath().normalize();
    }

    @Override
    public String getName() {
        return "unit_find";
    }

    @Override
    public String getDescription() {
        return "Searches for GameObjects (units, buildings, heroes, projectiles) across all XML files in the project. " +
               "Can search by unit name or by the value of a specific XML tag (e.g. find all units with Faction=EMPIRE).";
    }

    @Override
    public String getParameterSchema() {
        return """
                {
                  "name": {
                    "type": "string",
                    "description": "Partial unit name to search for (e.g. \\"StarDestroyer\\", \\"ISD\\"). Case-insensitive."
                  },
                  "tag": {
                    "type": "string",
                    "description": "XML tag to filter by (e.g. \\"Affiliation\\", \\"Space_Layer\\"). Used together with 'value'."
                  },
                  "value": {
                    "type": "string",
                    "description": "Value the tag must contain (e.g. \\"EMPIRE\\", \\"CAPITAL\\"). Case-insensitive."
                  },
                  "directory": {
                    "type": "string",
                    "description": "Subdirectory to search in (e.g. \\"XML/Units\\"). Defaults to entire project.",
                    "default": ""
                  }
                }""";
    }

    @Override
    public String getStatusMessage() {
        ResourceBundle bundle = ResourceBundle.getBundle("org/rawedit/unitseditor/bundle/components",
                Language.getLocale(), getClass().getClassLoader());
        return bundle.getString("copilot.tool.unit_find");
    }

    @Override
    public String execute(JSONObject params) throws Exception {
        String nameQuery = params.optString("name", "").trim().toLowerCase();
        String tagFilter = params.optString("tag", "").trim();
        String valFilter = params.optString("value", "").trim().toLowerCase();
        String directory = params.optString("directory", "").trim();

        if (nameQuery.isEmpty() && tagFilter.isEmpty()) {
            return "Error: Provide at least 'name' or 'tag'+'value' to search.";
        }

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
        builder.setErrorHandler(null); // suppress parse warnings

        try (Stream<Path> paths = Files.walk(searchRoot)) {
            List<Path> xmlFiles = paths
                    .filter(Files::isRegularFile)
                    .filter(p -> p.toString().endsWith(".xml"))
                    .toList();

            for (Path xmlFile : xmlFiles) {
                if (results.size() >= MAX_RESULTS) break;
                try {
                    Document doc = builder.parse(xmlFile.toFile());
                    doc.getDocumentElement().normalize();
                    scanDocument(doc, xmlFile, nameQuery, tagFilter, valFilter, results);
                } catch (Exception ignored) {
                    // Skip unparseable XML files silently
                }
            }
        }

        if (results.isEmpty()) {
            return "No units found matching the given criteria.";
        }

        StringBuilder sb = new StringBuilder();
        sb.append("Found %d result(s)%s:\n\n".formatted(
                results.size(),
                results.size() >= MAX_RESULTS ? " (limit reached, refine your search)" : ""
        ));
        for (String r : results) sb.append(r).append("\n");
        return sb.toString().trim();
    }

    private void scanDocument(Document doc, Path file, String nameQuery,
                              String tagFilter, String valFilter, List<String> results) {
        // EaW GameObjects are direct children of the root element with a Name attribute
        NodeList children = doc.getDocumentElement().getChildNodes();
        String relPath = projectRoot.relativize(file).toString().replace("\\", "/");

        for (int i = 0; i < children.getLength(); i++) {
            if (results.size() >= MAX_RESULTS) return;
            if (!(children.item(i) instanceof Element unit)) continue;

            String unitName = unit.getAttribute("Name");
            if (unitName.isEmpty()) continue;

            // Name filter
            if (!nameQuery.isEmpty() && !unitName.toLowerCase().contains(nameQuery)) continue;

            // Tag+value filter
            if (!tagFilter.isEmpty()) {
                NodeList tagNodes = unit.getElementsByTagName(tagFilter);
                if (tagNodes.getLength() == 0) continue;
                String tagValue = tagNodes.item(0).getTextContent().trim();
                if (!valFilter.isEmpty() && !tagValue.toLowerCase().contains(valFilter)) continue;
            }

            results.add("  %s  →  %s".formatted(unitName, relPath));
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