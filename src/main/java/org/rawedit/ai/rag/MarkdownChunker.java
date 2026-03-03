package org.rawedit.ai.rag;

import org.rawedit.logging.Logger;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Splits Markdown documents into {@link DocumentChunk}s suitable for indexing.
 *
 * <h2>Chunking Strategy</h2>
 * <ol>
 *   <li>Split on Markdown headings (H1–H3). Each heading + its content = one chunk.</li>
 *   <li>If a chunk exceeds {@link #MAX_CHARS}, it is split further on double newlines
 *       (paragraph boundaries) with {@link #OVERLAP_CHARS} overlap between adjacent pieces.</li>
 *   <li>If no headings exist, the whole file is treated as one chunk (or split by paragraphs).</li>
 * </ol>
 *
 * <p>Optimized for EaW documentation which uses headings to separate XML attributes,
 * LUA functions, and guide sections.</p>
 */
public class MarkdownChunker {

    private static final Logger log = Logger.getClientInstance();

    /**
     * Maximum characters per chunk (~500 tokens at ~4 chars/token).
     */
    private static final int MAX_CHARS = 2000;

    /**
     * Overlap between adjacent oversized chunks to preserve context.
     */
    private static final int OVERLAP_CHARS = 200;

    /**
     * Regex matching Markdown H1–H3 headings.
     */
    private static final Pattern HEADING_PATTERN = Pattern.compile(
            "^(#{1,3})\\s+(.+)$", Pattern.MULTILINE
    );

    /**
     * Chunks a single Markdown file into a list of {@link DocumentChunk}s.
     *
     * @param filePath relative path used as the source identifier
     * @param category {@code "builtin"} or {@code "user"}
     *
     * @return list of chunks, never null, may be empty for blank files
     */
    public List<DocumentChunk> chunk(Path filePath, String category) throws IOException {
        String content = Files.readString(filePath);
        String relativePath = filePath.toString().replace("\\", "/");
        String fileName = filePath.getFileName().toString();
        List<DocumentChunk> chunks = chunkContent(content, relativePath, fileName, category);
        log.info("MarkdownChunker: Parsed %d chunks from %s".formatted(chunks.size(), filePath.getFileName()));
        return chunks;
    }

    /**
     * Chunks raw Markdown content (useful for testing or in-memory documents).
     */
    public List<DocumentChunk> chunkContent(String content, String sourcePath,
                                            String defaultTitle, String category) {
        if (content == null || content.isBlank()) return List.of();

        List<DocumentChunk> chunks = new ArrayList<>();
        List<Section> sections = splitIntoSections(content, defaultTitle);

        int chunkIndex = 0;
        for (Section section : sections) {
            if (section.content.isBlank()) continue;

            if (section.content.length() <= MAX_CHARS) {
                String id = sourcePath + "#" + chunkIndex;
                chunks.add(new DocumentChunk(id, section.content.strip(),
                        section.title, sourcePath, category));
                chunkIndex++;
            } else {
                // Section too large – split by paragraphs with overlap
                List<String> pieces = splitWithOverlap(section.content);
                for (int i = 0; i < pieces.size(); i++) {
                    String id = sourcePath + "#" + chunkIndex;
                    String title = pieces.size() > 1
                            ? section.title + " (" + (i + 1) + "/" + pieces.size() + ")"
                            : section.title;
                    chunks.add(new DocumentChunk(id, pieces.get(i).strip(),
                            title, sourcePath, category));
                    chunkIndex++;
                }
            }
        }

        return chunks;
    }

    // ----------------
    // Internal -------
    // ----------------

    private List<Section> splitIntoSections(String content, String defaultTitle) {
        List<Section> sections = new ArrayList<>();
        Matcher matcher = HEADING_PATTERN.matcher(content);

        int lastEnd = 0;
        String lastTitle = defaultTitle;

        while (matcher.find()) {
            // Everything before this heading belongs to the previous section
            String prevContent = content.substring(lastEnd, matcher.start());
            if (!prevContent.isBlank()) {
                sections.add(new Section(lastTitle, prevContent));
            }
            lastTitle = matcher.group(2).trim();
            lastEnd = matcher.end();
        }

        // Remaining content after the last heading
        String remaining = content.substring(lastEnd);
        if (!remaining.isBlank()) {
            sections.add(new Section(lastTitle, remaining));
        }

        // Edge case: no headings found at all
        if (sections.isEmpty() && !content.isBlank()) {
            sections.add(new Section(defaultTitle, content));
        }

        return sections;
    }

    private List<String> splitWithOverlap(String text) {
        List<String> result = new ArrayList<>();
        String[] paragraphs = text.split("\n\n+");

        StringBuilder current = new StringBuilder();
        String overlap = "";

        for (String para : paragraphs) {
            if (current.length() + para.length() + 2 > MAX_CHARS && !current.isEmpty()) {
                result.add(current.toString());
                // Start next chunk with overlap from end of current
                String currentStr = current.toString();
                overlap = currentStr.length() > OVERLAP_CHARS
                        ? currentStr.substring(currentStr.length() - OVERLAP_CHARS)
                        : currentStr;
                current = new StringBuilder(overlap).append("\n\n");
            }
            current.append(para).append("\n\n");
        }

        if (!current.isEmpty()) {
            result.add(current.toString());
        }

        return result.isEmpty() ? List.of(text) : result;
    }

    private record Section(String title, String content) {
    }
}