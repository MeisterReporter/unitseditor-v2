package org.rawedit.unitseditor.docs;

import org.apache.commons.io.FileUtils;
import org.apache.commons.io.FilenameUtils;
import org.rawedit.unitseditor.references.LuaReferences;
import org.rawedit.unitseditor.references.RefKind;
import org.rawedit.unitseditor.references.Reference;
import org.rawedit.unitseditor.references.ReferenceDocs;
import org.rawedit.unitseditor.references.ReferenceLookup;
import org.rawedit.unitseditor.references.ReferenceSource;
import org.rawedit.unitseditor.references.References;
import org.rawedit.unitseditor.Instance;
import org.rawedit.unitseditor.docs.core.AbstractDocumentationProvider;
import org.rawedit.unitseditor.docs.core.Completion;
import org.rawedit.unitseditor.docs.core.DocumentationEntry;
import org.rawedit.unitseditor.docs.core.DocumentationLookup;
import org.rawedit.unitseditor.util.StringUtil;
import org.rawedit.unitseditor.util.file.FileUtil;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Documentation for Lua files: the built-in texts about the functions of the game from {@link DocsService}, and the
 * comments of the project. A comment directly above a function or an assignment documents it.
 */
public class LuaDocumentation extends AbstractDocumentationProvider {

    public static final String KEY_FUNCTION = "function";
    public static final String KEY_VARIABLE = "variable";

    private static final int MAX_COMPLETIONS = 200;
    private static final Pattern REQUIRE = Pattern.compile("([A-Za-z_]\\w*)\\s*=\\s*require\\s*\\(?\\s*[\"']([^\"']+)[\"']");
    private static final Pattern FUNCTION_DEFINITION = Pattern.compile(
            "(?:local\\s+)?function\\s+([\\w.:]+)\\s*\\(|(?:local\\s+)?([\\w.]+)\\s*=\\s*function\\b");
    private static final Pattern VARIABLE_DEFINITION = Pattern.compile("(?:local\\s+)?([\\w.]+)\\s*=(?!=)");

    private final Supplier<ReferenceSource> names;

    public LuaDocumentation() {
        this(References::current);
    }

    LuaDocumentation(Supplier<ReferenceSource> names) {
        this.names = names;
    }

    @Override
    public void indexProjectFiles() {
        index.clear();
        File scriptsDir = FileUtil.findSubFile(Instance.project.data(), "Scripts");
        if (scriptsDir == null || !scriptsDir.exists()) return;
        indexFiles(FileUtil.listFilesRecursively(scriptsDir, "lua"));
    }

    @Override
    protected List<DocumentationEntry> indexFile(File file) throws IOException {
        return indexText(FileUtils.readFileToString(file, StandardCharsets.UTF_8), file);
    }

    /**
     * Collects the comments that stand directly above a function or an assignment.
     */
    List<DocumentationEntry> indexText(String text, File file) {
        List<DocumentationEntry> entries = new ArrayList<>();
        String[] lines = text.split("\\r?\\n");
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].strip();
            if (!line.startsWith("--")) continue;
            int start = i;
            List<String> comment = new ArrayList<>();
            while (i < lines.length && (line = lines[i].strip()).startsWith("--")) {
                if (line.startsWith("--[[")) {
                    line = line.substring(4);
                    while (!line.contains("]]") && i + 1 < lines.length) {
                        comment.add(line);
                        line = lines[++i].strip();
                    }
                    int end = line.indexOf("]]");
                    comment.add(end < 0 ? line : line.substring(0, end));
                } else {
                    comment.add(line.replaceFirst("^-+", ""));
                }
                i++;
            }
            if (i >= lines.length) break;
            String doc = clean(comment);
            if (doc.isEmpty()) continue;
            String definition = lines[i].strip();
            Matcher function = FUNCTION_DEFINITION.matcher(definition);
            Matcher variable = VARIABLE_DEFINITION.matcher(definition);
            if (function.lookingAt()) {
                String name = function.group(1) != null ? function.group(1) : function.group(2);
                entries.add(new DocumentationEntry(name, KEY_FUNCTION, doc, file, start + 1));
            } else if (variable.lookingAt()) {
                entries.add(new DocumentationEntry(variable.group(1), KEY_VARIABLE, doc, file, start + 1));
            }
        }
        return entries;
    }

    /**
     * Text of a comment without the decoration around it. Empty when nothing is left.
     */
    private static String clean(List<String> comment) {
        StringBuilder sb = new StringBuilder();
        for (String line : comment) {
            // Separator lines and the frame of a comment box
            String text = StringUtil.stripUnknownCharacters(line).strip().replaceAll("^[-*/=#]{2,}|[-*/=#]{2,}$", "")
                    .strip().replaceAll("--$", "").strip();
            if (text.isEmpty() || text.chars().noneMatch(Character::isLetterOrDigit)) continue;
            if (!sb.isEmpty()) sb.append("\n\n");
            sb.append(text.replace("<", "&lt;"));
        }
        return sb.toString();
    }

    /**
     * Finds the name at a position with everything in front of it, such as {@code Find_Player.Get_Credits} for the
     * second name in {@code Find_Player("Empire").Get_Credits()}. A variable that holds a module is replaced by the
     * name of the module.
     */
    @Override
    public DocumentationLookup getLookup(String text, int pos) {
        int[] word = wordAt(text, pos);
        if (word == null) return null;
        StringBuilder name = new StringBuilder(text.substring(word[0], word[1]));
        int i = word[0];
        while (i > 0 && (text.charAt(i - 1) == '.' || text.charAt(i - 1) == ':')) {
            char separator = text.charAt(i - 1);
            int end = skipCalls(text, i - 1);
            int start = end;
            while (start > 0 && LuaTypes.isNamePart(text.charAt(start - 1))) start--;
            if (start == end) break;
            name.insert(0, text.substring(start, end) + separator);
            i = start;
        }
        String result = name.toString();
        Matcher first = Pattern.compile("^\\w+(?=[.:])").matcher(result);
        if (first.find()) {
            Matcher require = REQUIRE.matcher(text);
            while (require.find()) {
                if (require.group(1).equals(first.group())) {
                    result = require.group(2) + result.substring(first.end());
                    break;
                }
            }
        }
        return new DocumentationLookup(result, isCalled(text, word[1]) ? KEY_FUNCTION : KEY_VARIABLE);
    }

    private static boolean isCalled(String text, int end) {
        while (end < text.length() && Character.isWhitespace(text.charAt(end))) end++;
        return end < text.length() && text.charAt(end) == '(';
    }

    /**
     * Skips brackets in front of a position: {@code name(a, b)[1]} becomes {@code name}.
     */
    private static int skipCalls(String text, int end) {
        while (end > 0 && (text.charAt(end - 1) == ')' || text.charAt(end - 1) == ']')) {
            int depth = 0, i = end - 1;
            for (; i >= 0; i--) {
                char c = text.charAt(i);
                if (c == ')' || c == ']') depth++;
                if ((c == '(' || c == '[') && --depth == 0) break;
            }
            if (i < 0) return end;
            end = i;
        }
        return end;
    }

    /**
     * Start and end of the name at a position, or null.
     */
    private static int[] wordAt(String text, int pos) {
        if (text == null || pos < 0 || pos > text.length()) return null;
        int start = pos, end = pos;
        while (start > 0 && LuaTypes.isNamePart(text.charAt(start - 1))) start--;
        while (end < text.length() && LuaTypes.isNamePart(text.charAt(end))) end++;
        return start == end || Character.isDigit(text.charAt(start)) ? null : new int[]{start, end};
    }

    /**
     * Whether a position is inside a comment or a string.
     */
    private static boolean isCommentOrString(String text, int pos) {
        int i = 0;
        while (i < pos) {
            char c = text.charAt(i);
            int end;
            if (text.startsWith("--[[", i) || text.startsWith("[[", i)) {
                end = text.indexOf("]]", i);
                end = end < 0 ? text.length() + 1 : end + 2;
            } else if (text.startsWith("--", i)) {
                end = text.indexOf('\n', i);
                end = end < 0 ? text.length() + 1 : end + 1;
            } else if (c == '"' || c == '\'') {
                end = i + 1;
                while (end < text.length() && text.charAt(end) != c && text.charAt(end) != '\n') {
                    end += text.charAt(end) == '\\' ? 2 : 1;
                }
                end++;
            } else {
                i++;
                continue;
            }
            if (pos < end) return true;
            i = end;
        }
        return false;
    }

    @Override
    public List<DocumentationEntry> describe(String text, int pos, File file) {
        if (isCommentOrString(text, pos)) return reference(text, pos);
        int[] word = wordAt(text, pos);
        if (word == null) return List.of();
        String name = text.substring(word[0], word[1]);
        if (LuaTypes.isKeyword(name)) return List.of();
        DocsService docs = DocsService.getInstance();

        if (word[0] > 0 && (text.charAt(word[0] - 1) == '.' || text.charAt(word[0] - 1) == ':')) {
            String type = new LuaTypes(docs, text).typeBefore(word[0] - 1);
            if (type != null) {
                for (String single : type.split("\\|")) {
                    DocEntry method = docs.lookupMethod(single, name).orElse(null);
                    if (method != null) return List.of(builtIn(method));
                }
            }
            DocumentationLookup lookup = getLookup(text, pos);
            List<DocumentationEntry> own = preferFile(super.find(lookup.name(), lookup.type()), file);
            if (!own.isEmpty()) return own;
            // The class is not known or a wrong guess, so every class with such a method is possible
            return docs.methodsNamed(name).stream().map(LuaDocumentation::builtIn).toList();
        }

        String type = isCalled(text, word[1]) ? KEY_FUNCTION : KEY_VARIABLE;
        List<DocumentationEntry> own = preferFile(super.find(name, type), file);
        DocEntry entry = docs.lookupLua(name).orElse(null);
        if (entry == null) return own;
        List<DocumentationEntry> result = new ArrayList<>(own);
        // What the script says about its own function is more precise than the general text
        boolean ownFirst = !own.isEmpty() && file != null && file.equals(own.getFirst().sourceFile());
        result.add(ownFirst ? 1 : 0, builtIn(entry));
        return result;
    }

    private static DocumentationEntry builtIn(DocEntry entry) {
        return new DocumentationEntry(entry.qualifiedName(), KEY_FUNCTION, DocLinks.page(entry, null), null, -1);
    }

    /**
     * What a string names: an object, text, sound or script.
     */
    private List<DocumentationEntry> reference(String text, int pos) {
        ReferenceSource source = names.get();
        if (source == null) return List.of();
        LuaReferences.Use use = LuaReferences.at(text, pos);
        String name = use != null ? use.reference().name() : stringAt(text, pos);
        if (name == null || !Reference.isName(name)) return List.of();
        RefKind kind = use == null ? null : use.reference().kind();
        if (kind == null || !source.exists(kind, name)) {
            RefKind other = ReferenceLookup.guess(source, name);
            if (other != null) kind = other;
        }
        if (kind == null) return List.of();
        ReferenceDocs docs = new ReferenceDocs(source);
        String description = docs.describe(kind, name);
        if (description == null && !use.mixed() && source.canCheck(kind)) description = docs.missing(kind);
        return description == null ? List.of() : List.of(new DocumentationEntry(name, KEY_VARIABLE, description, null, -1));
    }

    /** The content of the string around a position, or null in a comment. */
    private static String stringAt(String text, int pos) {
        int start = pos, end = pos;
        while (start > 0 && "\"'\n".indexOf(text.charAt(start - 1)) < 0) start--;
        while (end < text.length() && "\"'\n".indexOf(text.charAt(end)) < 0) end++;
        boolean quoted = start > 0 && end < text.length() && text.charAt(end) != '\n'
                && text.charAt(start - 1) == text.charAt(end);
        return quoted ? text.substring(start, end) : null;
    }

    // -------------
    // Completion --
    // -------------

    @Override
    public List<Completion> complete(String text, int pos) {
        if (isCommentOrString(text, pos)) {
            ReferenceSource source = names.get();
            LuaReferences.Use use = source == null ? null : LuaReferences.at(text, pos);
            if (use == null) return List.of();
            Reference reference = use.reference();
            return ReferenceLookup.complete(source, reference.kind(), text.substring(reference.offset(), pos), null,
                    Set.of(), reference.offset(), reference.offset() + reference.name().length());
        }
        int start = pos, end = pos;
        while (start > 0 && LuaTypes.isNamePart(text.charAt(start - 1))) start--;
        while (end < text.length() && LuaTypes.isNamePart(text.charAt(end))) end++;
        if (start < end && Character.isDigit(text.charAt(start))) return List.of();
        String prefix = text.substring(start, pos).toLowerCase(Locale.ROOT);
        DocsService docs = DocsService.getInstance();
        LuaTypes types = new LuaTypes(docs, text);
        boolean called = end < text.length() && text.charAt(end) == '(';

        char before = start > 0 ? text.charAt(start - 1) : ' ';
        boolean concatenation = start > 1 && before == '.' && text.charAt(start - 2) == '.';
        if ((before == '.' || before == ':') && !concatenation) {
            String type = types.typeBefore(start - 1);
            Map<String, DocEntry> methods = new LinkedHashMap<>();
            if (type != null) {
                for (String single : type.split("\\|")) {
                    docs.methodsOf(single).forEach(m -> methods.putIfAbsent(m.name(), m));
                }
            } else if (prefix.length() >= 2) {
                docs.entries().stream().filter(e -> e.kind() == DocKind.METHOD)
                        .forEach(m -> methods.putIfAbsent(m.name(), m));
            }
            return filter(methods.values(), prefix, start, end, called);
        }

        List<Completion> result = new ArrayList<>();
        for (Map.Entry<String, String> own : types.declaredNames(pos).entrySet()) {
            String name = own.getKey();
            if (!name.toLowerCase(Locale.ROOT).startsWith(prefix)) continue;
            boolean function = types.declaresFunction(name);
            result.add(new Completion(name, function && !called ? name + "()" : name,
                    name.length() + (function ? 1 : 0), own.getValue() == null ? "" : own.getValue(), start, end, null,
                    false));
        }
        List<String> names = result.stream().map(Completion::label).toList();
        result.addAll(filter(docs.luaGlobals().stream().filter(e -> !names.contains(e.name())).toList(), prefix,
                start, end, called));
        return result.size() > MAX_COMPLETIONS ? result.subList(0, MAX_COMPLETIONS) : result;
    }

    private static List<Completion> filter(Collection<DocEntry> entries, String prefix, int start, int end,
                                           boolean called) {
        List<Completion> starting = new ArrayList<>(), containing = new ArrayList<>();
        for (DocEntry entry : entries.stream().sorted((a, b) -> a.name().compareToIgnoreCase(b.name())).toList()) {
            String name = entry.name().toLowerCase(Locale.ROOT);
            if (!name.contains(prefix)) continue;
            boolean call = entry.kind() != DocKind.VARIABLE && entry.kind() != DocKind.OBJECT
                    && entry.kind() != DocKind.EVENT;
            // The caret goes between the brackets when there is something to fill in
            String insert = call && !called ? entry.name() + "()" : entry.name();
            int caret = call && !entry.parameters().isEmpty() ? entry.name().length() + 1 : insert.length();
            String signature = entry.signature();
            int bracket = signature.indexOf('(');
            String detail = (call && bracket >= 0 ? signature.substring(bracket) + " " : "")
                    + (entry.returns() == null || entry.returns().equals("nil") ? "" : entry.returns());
            (name.startsWith(prefix) ? starting : containing).add(new Completion(entry.name(), insert, caret,
                    detail.strip(), start, end, () -> DocsService.getInstance().toMarkdown(entry, null),
                    entry.isEawAdvancedOnly()));
        }
        starting.addAll(containing);
        return starting.size() > MAX_COMPLETIONS ? starting.subList(0, MAX_COMPLETIONS) : starting;
    }

    @Override
    public boolean acceptsFile(File file) {
        return FilenameUtils.getExtension(file.getAbsolutePath()).equalsIgnoreCase("lua");
    }
}
