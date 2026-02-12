package org.rawedit.unitseditor.docs;

import org.apache.commons.io.FileUtils;
import org.apache.commons.io.FilenameUtils;
import org.rawedit.unitseditor.Instance;
import org.rawedit.unitseditor.docs.core.AbstractDocumentationProvider;
import org.rawedit.unitseditor.docs.core.DocumentationEntry;
import org.rawedit.unitseditor.docs.core.DocumentationLookup;
import org.rawedit.unitseditor.util.StringUtil;
import org.rawedit.unitseditor.util.file.FileUtil;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Provider that indexes Lua comments (comment blocks before definition) as documentation entries.
 */
public class LuaDocumentation extends AbstractDocumentationProvider {

    private static final Pattern REQUIRE_PATTERN = Pattern.compile(
            "(?:local\\s+)?([A-Za-z_][A-Za-z0-9_]*)\\s*=\\s*require\\s*\\(?\\s*[\"']([^\"']+)[\"']"
    );

    @Override
    public void indexProjectFiles() {
        index.init();
        File scriptsDir = FileUtil.findSubFile(Instance.project.data(), "Scripts");
        if (!scriptsDir.exists()) return;
        List<File> luaFiles = FileUtil.listFilesRecursively(scriptsDir, "lua");
        indexFiles(luaFiles);
        index.endInit();
    }

    @Override
    protected List<DocumentationEntry> indexFile(File file) throws IOException {
        ArrayList<DocumentationEntry> entries = new ArrayList<>();
        String text = FileUtils.readFileToString(file, StandardCharsets.UTF_8);
        String[] lines = text.split("\\r?\\n");
        for (int i = 0; i < lines.length; i++) {
            String ln = lines[i];
            if (ln.trim().startsWith("--")) {
                StringBuilder sb = new StringBuilder();
                int startLine = i;
                int j = i;
                while (j < lines.length && lines[j].trim().startsWith("--")) {
                    String str = lines[j].trim().replaceFirst("^--+\\s?", "");
                    sb.append(StringUtil.stripUnknownCharacters(str)).append("\n\n");
                    j++;
                }
                // Replace last two newlines added in the loop with nothing
                if (sb.length() >= 2) sb.setLength(sb.length() - 2);
                int defLine = j;
                if (defLine < lines.length) {
                    String def = lines[defLine].trim();
                    if (def.startsWith("function ")) {
                        int p = def.indexOf('(');
                        if (p > 9) {
                            String name = def.substring(9, p).trim();
                            if (!name.isEmpty())
                                entries.add(new DocumentationEntry(
                                        name, "function", sb.toString().trim(), file, startLine + 1
                                ));
                        }
                    } else if (def.startsWith("local function ")) {
                        int p = def.indexOf('(');
                        if (p > -1) {
                            String name = def.substring("local function".length(), p).trim();
                            if (!name.isEmpty())
                                entries.add(new DocumentationEntry(
                                        name, "function", sb.toString().trim(), file, startLine + 1
                                ));
                        }
                    } else {
                        // Tries to store variable documentation
                        // Note: local var = ... is different from var = ...
                        int eq = def.indexOf('=');
                        if (eq > 0) {
                            String left = def.substring(0, eq).trim();
                            if (left.matches("(local( )+)?[A-Za-z0-9_.]+"))
                                entries.add(new DocumentationEntry(
                                        left, "variable", sb.toString().trim(), file, startLine + 1
                                ));
                        }
                    }
                }
                i = j;
            }
        }

        return entries;
    }

    public DocumentationLookup getLookup(String text, int pos, boolean includeBraces) {
        if (text == null || text.isEmpty()) return null;
        int len = text.length();
        if (pos < 0) pos = 0;
        if (pos > len) pos = len;

        int s = pos;
        boolean inFunctionCall = false;
        while (s > 0 && (isNameChar(text.charAt(s - 1))
                // Allow brackets for chained function calls e.g. func1().func2()
                || (inFunctionCall && text.charAt(s - 1) == '(') || text.charAt(s - 1) == ')'
                // Allow quotes for string parameters e.g. func1("param").func2()
                || inFunctionCall && text.charAt(s - 1) == '"'
                // Allow multiple parameters e.g. func1(param1, param2).func2()
                || inFunctionCall && text.charAt(s - 1) == ','
                || inFunctionCall && Character.isWhitespace(text.charAt(s - 1)))) {
            s--;
            if (text.charAt(s) == ')') {
                inFunctionCall = true;
            } else if (text.charAt(s) == '(') {
                inFunctionCall = false;
            }
        }
        int e = pos;
        while (e < len && isNameChar(text.charAt(e))) e++;
        if (s >= e) return null;
        String word = text.substring(s, e);
        if (e <= pos) {
            return null;
        }

        // Resolve variable name if it's a require assignment
        String resolveRequire = resolveRequireVariable(text, word);
        // Check for local keyword before the variable
        String checkLocal = checkForLocalKeyword(text, s, e);
        // Choose the most specific version
        if (!resolveRequire.equals(word)) {
            word = resolveRequire;
        } else if (!checkLocal.equals(word)) {
            word = checkLocal;
        }
        // If it is a chained function call remove the parameters and brackets
        int bracketCount = 0;
        inFunctionCall = false;
        StringBuilder cleanedWord = new StringBuilder();
        for (int i = 0; i < word.length(); i++) {
            char c = word.charAt(i);
            if (c == '(') {
                if (includeBraces && bracketCount == 0) cleanedWord.append(c);
                bracketCount++;
                inFunctionCall = true;
            } else if (c == ')') {
                bracketCount--;
                if (bracketCount == 0) inFunctionCall = false;
                if (includeBraces && bracketCount == 0) cleanedWord.append(c);
            } else if (!inFunctionCall) {
                cleanedWord.append(c);
            }
        }
        word = cleanedWord.toString();

        // decide if it is a function: look after word for '(' skipping whitespace
        int after = e;
        while (after < len && Character.isWhitespace(text.charAt(after))) after++;
        String type;
        if (after < len && text.charAt(after) == '(') type = "function";
        else type = "variable";
        return new DocumentationLookup(word, type);
    }

    @Override
    public DocumentationLookup getLookup(String text, int pos) {
        return getLookup(text, pos, false);
    }

    /**
     * Resolves a variable name to its require() module name. If word is "myObj:functionCall" or "myObj.functionCall"
     * and myObj is assigned from require("moduleName"), returns "moduleName:functionCall" or
     * "moduleName.functionCall".
     */
    private String resolveRequireVariable(String text, String word) {
        // Extract the first part (before : or .)
        int colonIdx = word.indexOf(':');
        int dotIdx = word.indexOf('.');
        int splitIdx = -1;
        char splitChar = ' ';

        if (colonIdx >= 0) {
            splitIdx = colonIdx;
            splitChar = ':';
        } else if (dotIdx >= 0) {
            splitIdx = dotIdx;
            splitChar = '.';
        }

        if (splitIdx < 0) {
            // No : or . found, return as-is
            return word;
        }

        String varName = word.substring(0, splitIdx);
        String remainder = word.substring(splitIdx);

        // Search for require assignment in text
        Matcher m = REQUIRE_PATTERN.matcher(text);
        while (m.find()) {
            String assignedVar = m.group(1);
            String moduleName = m.group(2);
            if (assignedVar.equals(varName)) {
                // Found the require() assignment, replace var with module name
                return moduleName + remainder;
            }
        }

        // No require() assignment found, return original word
        return word;
    }

    /**
     * Checks if the word is preceded by 'local' keyword and includes it in the returned string.
     * <p>
     * This check only works for variables, not functions. It is limited to a single line.
     *
     * @param text  the full text
     * @param start starting index of the word
     * @param end   ending index of the word
     *
     * @return the word possibly prefixed with 'local'
     */
    private String checkForLocalKeyword(String text, int start, int end) {
        // Check if the word is preceded by 'local' keyword
        int li = start;
        while (li > 0 && Character.isWhitespace(text.charAt(li - 1))) li--;
        if (li < start) {
            String localCheck = text.substring(li - 5, li).trim();
            if (localCheck.equals("local")) {
                return "local" + " ".repeat(start - li) + text.substring(start, end);
            }
        }
        return text.substring(start, end);
    }

    @Override
    public boolean acceptsFile(File file) {
        return FilenameUtils.getExtension(file.getAbsolutePath()).equalsIgnoreCase("lua");
    }

    private boolean isNameChar(char c) {
        return Character.isLetterOrDigit(c) || c == '_' || c == '.' || c == ':';
    }
}
