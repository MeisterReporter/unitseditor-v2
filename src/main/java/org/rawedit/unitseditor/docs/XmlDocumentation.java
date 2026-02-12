package org.rawedit.unitseditor.docs;

import org.apache.commons.io.FileUtils;
import org.apache.commons.io.FilenameUtils;
import org.rawedit.unitseditor.Instance;
import org.rawedit.unitseditor.docs.core.AbstractDocumentationProvider;
import org.rawedit.unitseditor.docs.core.DocumentationEntry;
import org.rawedit.unitseditor.docs.core.DocumentationLookup;
import org.rawedit.unitseditor.util.file.FileUtil;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Provider that indexes XML file comments as documentation entries. Extracts comments before tags with name attributes,
 * using the name attribute value as documentation key. Uses parallel processing and regex-based parsing for improved
 * performance.
 */
public class XmlDocumentation extends AbstractDocumentationProvider {

    public static final String KEY_TAG = "tag";
    public static final String KEY_TAG_VALUE = "tag_value";
    public static final String KEY_ATTRIBUTE = "attribute";
    public static final String KEY_ATTRIBUTE_VALUE = "attribute_value";
    public static final String KEY_COMMENT = "comment";

    /**
     * Regex to match: comment block followed by opening tag with name attribute. Captures: (1) comment text, (2) tag
     * name, (3) name attribute value
     */
    private static final Pattern COMMENT_WITH_NAMED_TAG = Pattern.compile(
            "<!--\\s*(.+?)\\s*-->\\s*<([a-zA-Z_][a-zA-Z0-9_:-]*)(?:[^>]*?name\\s*=\\s*[\"']([^\"']+)[\"'][^>]*)?",
            Pattern.DOTALL
    );

    @Override
    public void indexProjectFiles() {
        index.init();
        File xmlDir = FileUtil.findSubFile(Instance.project.data(), "XML");
        if (!xmlDir.exists()) return;
        List<File> xmlFiles = FileUtil.listFilesRecursively(xmlDir, "xml");
        indexFiles(xmlFiles);
        index.endInit();
    }

    @Override
    protected List<DocumentationEntry> indexFile(File file) throws IOException {
        List<DocumentationEntry> entries = new ArrayList<>();
        String text = FileUtils.readFileToString(file, StandardCharsets.UTF_8);

        Matcher matcher = COMMENT_WITH_NAMED_TAG.matcher(text);
        while (matcher.find()) {
            String comment = matcher.group(1).trim();
            String tagName = matcher.group(2);
            String nameValue = matcher.group(3);


            // Only add entry if name attribute exists
            if (nameValue != null && !nameValue.isEmpty()) {
                // Clean up comment text
                comment = comment
                        .replaceAll("-->", "")
                        .replaceAll("[ \\t]*<!--", "")
                        .trim();
                String[] lines = comment.split("\\r?\\n");
                StringBuilder cleanedComment = new StringBuilder();
                for (String line : lines) {
                    cleanedComment.append(line.startsWith(" ") ? line.substring(1) : line).append("\n");
                }
                entries.add(new DocumentationEntry(
                        nameValue,
                        KEY_ATTRIBUTE_VALUE,
                        cleanedComment.toString(),
                        file,
                        -1
                ));
            }
        }

        return entries;
    }

    @Override
    public DocumentationLookup getLookup(String text, int pos) {
        int len = text.length();
        if (pos < 0) pos = 0;
        if (pos > len) pos = len;

        // find word start
        int start = pos;
        while (start > 0) {
            char c = text.charAt(start - 1);
            if (isDelimiter(c)) break;
            start--;
        }

        // find word end
        int end = pos;
        while (end < len) {
            char c = text.charAt(end);
            if (isDelimiter(c)) break;
            end++;
        }

        // immediate relevant characters
        char left = '\0';
        int li = start;
        while (li > 0 && (!isDelimiter(text.charAt(li)) || Character.isWhitespace(text.charAt(li)))) {
            li--;
        }
        if (li >= 0) left = text.charAt(li);

        char right = '\0';
        int ri = end;
        while (ri < len && (!isDelimiter(text.charAt(ri)) || Character.isWhitespace(text.charAt(ri)))) {
            ri++;
        }
        if (ri < len) right = text.charAt(ri);

        String word = text.substring(start, end).trim();
        if (word.isEmpty()) return null;

        // rules:
        // - between two quotes -> attribute value
        // - between '>' and '<' -> text content between tags
        // - left is '<' or right is '>' -> inside tag markup
        // Case 1: Attribute Value
        if ((left == '"' && right == '"') || (left == '\'' && right == '\'')) {
            return new DocumentationLookup(word.trim(), KEY_ATTRIBUTE_VALUE);
        }
        // Case 2: Attribute Name
        if (left == '<' && right == '=') {
            // The case that in <tag attribute=""> either tag or attribute the position is in.
            // Now we must decide which one it is.
            // We can split by the space and calculate the index and compare it with the position.
            String tag = text.substring(li + 1, ri).trim();
            int index = tag.indexOf(' ');
            if (li + 1 + index <= start) {
                return new DocumentationLookup(word.trim(), KEY_ATTRIBUTE);
            } else {
                return new DocumentationLookup(word.trim(), KEY_TAG);
            }
        }
        // Case 3: Tag Value (text content between tags)
        if (left == '>' || right == '<') {
            return new DocumentationLookup(word.trim(), KEY_TAG_VALUE);
        }
        // Case 4: Comment
        if (left == '<' && right == '>') {
            String possibleComment = text.substring(li, ri + 1).trim();
            if (possibleComment.startsWith("<!--") && possibleComment.endsWith("-->")) {
                return new DocumentationLookup(
                        possibleComment.substring(4, possibleComment.length() - 3).trim(),
                        KEY_COMMENT
                );
            }
        }
        // Case 5: Tag Name
        if (left == '<' || right == '>') {
            return new DocumentationLookup(word.trim().replaceAll("/", ""), KEY_TAG);
        }

        // fallback
        return null;
    }

    private boolean isDelimiter(char c) {
        // Delimiters:
        // - Open and Closing Tags are delimiters in XML
        // - Quotes delimit attribute values
        // - Equal sign delimits attribute names from values
        // - Comma delimits lists of values (Game Specific)
        return Character.isWhitespace(c) || c == '<' || c == '>' || c == '"' || c == '\'' || c == '=' || c == ',';
    }

    @Override
    public boolean acceptsFile(File file) {
        return FilenameUtils.getExtension(file.getAbsolutePath()).equalsIgnoreCase("xml");
    }
}
