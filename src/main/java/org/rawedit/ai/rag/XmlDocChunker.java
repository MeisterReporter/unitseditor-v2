package org.rawedit.ai.rag;

import org.rawedit.logging.Logger;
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

/**
 * Chunks EaW XML documentation files into {@link DocumentChunk}s.
 *
 * <p>Handles the EaW documentation format where an XML file contains
 * {@code <entry>} elements with embedded Markdown content:</p>
 *
 * <pre>{@code
 * <docs>
 *   <entry for="Fire_Bone" type="tag" caseSensitive="true">
 *     **Description in Markdown**
 *     ...
 *   </entry>
 * </docs>
 * }</pre>
 *
 * <p>Each {@code <entry>} becomes exactly one {@link DocumentChunk}. The chunk
 * title is the {@code for} attribute value (the tag/function name), making it highly searchable by exact
 * identifier.</p>
 *
 * <p>The chunk text is enriched with a header line so the LLM always knows
 * which tag/function the chunk describes, even without surrounding context.</p>
 */
public class XmlDocChunker {

    private static final Logger log = Logger.getClientInstance();

    /**
     * Maximum characters per chunk before truncation.
     */
    private static final int MAX_CHARS = 2000;

    /**
     * Parses an EaW XML documentation file and returns one chunk per {@code <entry>}.
     *
     * @param filePath the XML documentation file to parse
     * @param category {@code "builtin"} or {@code "user"}
     *
     * @return list of chunks, never null, may be empty
     */
    public List<DocumentChunk> chunk(Path filePath, String category) throws IOException {
        String relativePath = filePath.toString().replace("\\", "/");

        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            // Disable external entity resolution for security
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", false);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            DocumentBuilder builder = factory.newDocumentBuilder();

            Document doc = builder.parse(filePath.toFile());
            doc.getDocumentElement().normalize();

            // Read root-level context comment if present (e.g. "Context: GameObjectType")
            String fileContext = extractFileContext(doc, filePath);

            NodeList entries = doc.getElementsByTagName("entry");
            List<DocumentChunk> chunks = new ArrayList<>();

            for (int i = 0; i < entries.getLength(); i++) {
                Element entry = (Element) entries.item(i);
                DocumentChunk chunk = parseEntry(entry, i, relativePath, category, fileContext);
                if (chunk != null) {
                    chunks.add(chunk);
                }
            }

            log.info("XmlDocChunker: Parsed %d entries from %s".formatted(chunks.size(), filePath.getFileName()));
            return chunks;

        } catch (Exception e) {
            throw new IOException("Failed to parse XML doc file: " + filePath + " – " + e.getMessage(), e);
        }
    }

    // ----------------
    // Internal -------
    // ----------------

    private DocumentChunk parseEntry(Element entry, int index,
                                     String sourcePath, String category,
                                     String fileContext) {
        String forAttr = entry.getAttribute("for").trim();
        String type = entry.getAttribute("type").trim();       // "tag", "function", etc.
        String caseSensitive = entry.getAttribute("caseSensitive").trim();

        if (forAttr.isEmpty()) {
            log.warning("XmlDocChunker: Entry #%d has no 'for' attribute, skipping.".formatted(index));
            return null;
        }

        // Extract and clean the Markdown content
        String rawContent = entry.getTextContent();
        String content = cleanMarkdown(rawContent);

        if (content.isBlank()) {
            log.warning("XmlDocChunker: Entry '%s' has no content, skipping.".formatted(forAttr));
            return null;
        }

        // Build enriched chunk text: header + metadata + markdown body
        StringBuilder text = new StringBuilder();
        text.append("# ").append(forAttr).append("\n");
        if (!type.isEmpty()) {
            text.append("**Type:** ").append(type).append("  \n");
        }
        if (!fileContext.isEmpty()) {
            text.append("**File Context:** ").append(fileContext).append("  \n");
        }
        if ("true".equalsIgnoreCase(caseSensitive)) {
            text.append("**Case Sensitive:** Yes  \n");
        }
        text.append("\n").append(content);

        String chunkText = text.toString();
        if (chunkText.length() > MAX_CHARS) {
            chunkText = chunkText.substring(0, MAX_CHARS) + "\n\n*(documentation truncated)*";
        }

        String id = sourcePath + "#" + forAttr;
        return new DocumentChunk(id, chunkText, forAttr, sourcePath, category);
    }

    /**
     * Cleans up raw XML text content: normalizes whitespace and indentation while preserving Markdown code blocks.
     */
    private String cleanMarkdown(String raw) {
        if (raw == null) return "";

        // Split into lines, detect minimum indentation, strip it
        String[] lines = raw.split("\n");
        int minIndent = Integer.MAX_VALUE;

        for (String line : lines) {
            if (!line.isBlank()) {
                int indent = 0;
                while (indent < line.length() && line.charAt(indent) == ' ') indent++;
                minIndent = Math.min(minIndent, indent);
            }
        }
        if (minIndent == Integer.MAX_VALUE) minIndent = 0;

        StringBuilder sb = new StringBuilder();
        for (String line : lines) {
            if (line.isBlank()) {
                sb.append("\n");
            } else {
                sb.append(line.length() > minIndent ? line.substring(minIndent) : line).append("\n");
            }
        }

        // Collapse runs of 3+ blank lines into 2
        return sb.toString()
                .replaceAll("\n{3,}", "\n\n")
                .strip();
    }

    /**
     * Tries to extract a context description from the file's XML comment header. Looks for patterns like
     * {@code Context: GameObjectType}.
     */
    private String extractFileContext(Document doc, Path filePath) {
        try {
            // Try to read the raw file for the comment
            String raw = Files.readString(filePath);
            java.util.regex.Matcher m = java.util.regex.Pattern
                    .compile("Context:\\s*([A-Za-z0-9_]+)")
                    .matcher(raw);
            if (m.find()) return m.group(1).trim();
        } catch (IOException ignored) {
        }
        return "";
    }
}