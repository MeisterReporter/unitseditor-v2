package org.rawedit.unitseditor.docs;

import org.apache.commons.io.FileUtils;
import org.apache.commons.io.FilenameUtils;
import org.rawedit.unitseditor.agent.XmlOutline;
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
import org.rawedit.unitseditor.util.file.FileUtil;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Documentation for XML files: the built-in texts about tags and values from {@link DocsService}, and the comments of
 * the project. A comment directly above an element with a name attribute documents that name.
 */
public class XmlDocumentation extends AbstractDocumentationProvider {

    public static final String KEY_TAG = "tag";
    public static final String KEY_TAG_VALUE = "tag_value";
    public static final String KEY_ATTRIBUTE = "attribute";
    public static final String KEY_ATTRIBUTE_VALUE = "attribute_value";
    public static final String KEY_COMMENT = "comment";

    private static final int MAX_COMPLETIONS = 200;
    private static final Pattern NAME_ATTRIBUTE = Pattern.compile(
            "\\bname\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)')", Pattern.CASE_INSENSITIVE);

    private final Supplier<ReferenceSource> names;

    public XmlDocumentation() {
        this(References::current);
    }

    /**
     * @param names what the values of tags can name. It gives null as long as that is not known.
     */
    XmlDocumentation(Supplier<ReferenceSource> names) {
        this.names = names;
    }

    @Override
    public void indexProjectFiles() {
        index.clear();
        File xmlDir = FileUtil.findSubFile(Instance.project.data(), "XML");
        if (xmlDir == null || !xmlDir.exists()) return;
        indexFiles(FileUtil.listFilesRecursively(xmlDir, "xml"));
    }

    @Override
    protected List<DocumentationEntry> indexFile(File file) throws IOException {
        return indexText(FileUtils.readFileToString(file, StandardCharsets.UTF_8), file);
    }

    /**
     * Collects the comments that stand directly above an element with a name attribute.
     */
    List<DocumentationEntry> indexText(String text, File file) {
        List<DocumentationEntry> entries = new ArrayList<>();
        int line = 1, counted = 0;
        int open = text.indexOf("<!--");
        while (open >= 0) {
            int close = text.indexOf("-->", open + 4);
            if (close < 0) break;
            int next = close + 3;
            while (next < text.length() && Character.isWhitespace(text.charAt(next))) next++;
            if (next + 1 < text.length() && text.charAt(next) == '<' && Character.isLetter(text.charAt(next + 1))) {
                int end = text.indexOf('>', next);
                Matcher name = NAME_ATTRIBUTE.matcher(text).region(next, end < 0 ? text.length() : end);
                String comment = text.substring(open + 4, close);
                if (name.find() && isDescription(comment)) {
                    for (; counted < next; counted++) {
                        if (text.charAt(counted) == '\n') line++;
                    }
                    entries.add(new DocumentationEntry(
                            (name.group(1) != null ? name.group(1) : name.group(2)).strip(),
                            KEY_ATTRIBUTE_VALUE, clean(comment), file, line));
                }
            }
            open = text.indexOf("<!--", close + 3);
        }
        return entries;
    }

    /**
     * Whether a comment says something. Separator lines and elements that were commented out do not.
     */
    private static boolean isDescription(String comment) {
        String text = comment.strip();
        return !text.startsWith("<") && text.chars().anyMatch(Character::isLetter);
    }

    private static String clean(String comment) {
        StringBuilder sb = new StringBuilder();
        for (String line : comment.strip().split("\\r?\\n")) {
            sb.append(line.strip().replace("<", "&lt;")).append('\n');
        }
        return sb.toString().strip();
    }

    @Override
    public DocumentationLookup getLookup(String text, int pos) {
        if (text == null || text.isEmpty()) return null;
        XmlScanner.Location location = XmlScanner.locate(text, pos);
        String type = switch (location.place()) {
            case TAG_NAME, CLOSING_TAG -> KEY_TAG;
            case ATTRIBUTE_NAME -> KEY_ATTRIBUTE;
            case ATTRIBUTE_VALUE -> KEY_ATTRIBUTE_VALUE;
            case TEXT -> KEY_TAG_VALUE;
            case COMMENT -> KEY_COMMENT;
            case OTHER -> null;
        };
        boolean tag = KEY_TAG.equals(type);
        String word = tag ? location.element() : location.word();
        if (type == null || word == null || word.isBlank()) return null;
        return new DocumentationLookup(word, type);
    }

    /**
     * Finds entries of the project and the built-in ones. Prefer {@link #describe}, which knows the context of a tag.
     */
    @Override
    public List<DocumentationEntry> find(String name, String type) {
        List<DocumentationEntry> entries = new ArrayList<>(super.find(name, type));
        if (KEY_TAG.equals(type)) {
            DocsService.getInstance().lookup(name, null).ifPresent(e -> entries.add(builtIn(e, null)));
        }
        return entries;
    }

    @Override
    public List<DocumentationEntry> describe(String text, int pos, File file) {
        DocumentationLookup lookup = getLookup(text, pos);
        if (lookup == null) return List.of();
        DocsService docs = DocsService.getInstance();
        XmlScanner.Location location = XmlScanner.locate(text, pos);
        List<String> path = location.path();
        switch (lookup.type()) {
            case KEY_TAG -> {
                if (location.place() == XmlScanner.Place.CLOSING_TAG && !path.isEmpty()) {
                    path = path.subList(0, path.size() - 1);
                }
                TagContext context = docs.contextOf(path);
                if (context == null && path.size() == 1) {
                    // The name of an object definition is free, so there is only something to say about the place
                    TagContext object = docs.context("GameObject");
                    return List.of(new DocumentationEntry(lookup.name(), KEY_TAG,
                            "**" + object.title() + "**\n\n" + object.description().replace("<", "&lt;"), null, -1,
                            false));
                }
                String id = context == null ? null : context.id();
                return docs.lookup(lookup.name(), id).map(e -> List.of(builtIn(e, id))).orElse(List.of());
            }
            case KEY_TAG_VALUE -> {
                List<DocumentationEntry> entries = new ArrayList<>(reference(text, location));
                EnumDefinition.Value value = value(docs, location, lookup.name());
                if (value != null) {
                    docs.entries().stream()
                            .filter(e -> e.kind() == DocKind.ENUM_VALUE && e.name().equals(value.name())
                                    && e.owner().equals(enumOf(docs, location).id()))
                            .findFirst().ifPresent(e -> entries.add(new DocumentationEntry(e.name(), KEY_TAG_VALUE,
                                    docs.toLinkedMarkdown(e, null), null, -1, false)));
                }
                entries.addAll(preferFile(super.find(lookup.name(), KEY_ATTRIBUTE_VALUE), file));
                return entries;
            }
            case KEY_ATTRIBUTE_VALUE -> {
                return preferFile(super.find(lookup.name(), KEY_ATTRIBUTE_VALUE), file);
            }
            default -> {
                return List.of();
            }
        }
    }

    private static DocumentationEntry builtIn(DocEntry entry, String context) {
        return new DocumentationEntry(entry.name(), KEY_TAG, DocLinks.page(entry, context), null, -1, false);
    }

    /**
     * What the name at a position stands for, or that there is nothing of that name.
     */
    private List<DocumentationEntry> reference(String text, XmlScanner.Location location) {
        ReferenceSource source = names.get();
        String name = location.word();
        if (source == null || !Reference.isName(name)) return List.of();
        RefKind kind = ReferenceLookup.kindAt(text, location);
        boolean expected = kind != null;
        if (!expected || !source.exists(kind, name)) {
            RefKind other = ReferenceLookup.guess(source, name);
            if (other != null) kind = other;
        }
        if (kind == null) return List.of();
        ReferenceDocs docs = new ReferenceDocs(source);
        String description = docs.describe(kind, name);
        if (description == null && expected && source.canCheck(kind)) description = docs.missing(kind);
        return description == null ? List.of()
                : List.of(new DocumentationEntry(name, KEY_TAG_VALUE, description, null, -1, false));
    }

    /**
     * The tag whose value the position is in.
     */
    private static DocEntry valueTag(DocsService docs, XmlScanner.Location location) {
        List<String> path = location.path();
        if (path.size() < 2) return null;
        TagContext context = docs.contextOf(path.subList(0, path.size() - 1));
        return context == null ? null : docs.lookup(path.getLast(), context.id()).orElse(null);
    }

    private static EnumDefinition enumOf(DocsService docs, XmlScanner.Location location) {
        DocEntry tag = valueTag(docs, location);
        if (tag == null) return null;
        TagContext context = docs.contextOf(location.path().subList(0, location.path().size() - 1));
        return docs.enumOf(tag, context.id());
    }

    private static EnumDefinition.Value value(DocsService docs, XmlScanner.Location location, String name) {
        EnumDefinition definition = enumOf(docs, location);
        return definition == null ? null : definition.find(name);
    }

    // -------------
    // Completion --
    // -------------

    @Override
    public List<Completion> complete(String text, int pos) {
        XmlScanner.Location location = XmlScanner.locate(text, pos);
        return switch (location.place()) {
            case TAG_NAME -> completeTag(text, pos, location);
            case CLOSING_TAG -> completeClosingTag(text, pos, location);
            case TEXT -> completeValue(text, pos, location);
            default -> List.of();
        };
    }

    private static List<Completion> completeTag(String text, int pos, XmlScanner.Location location) {
        DocsService docs = DocsService.getInstance();
        TagContext context = docs.contextOf(location.path());
        if (context == null) return List.of();
        String key = DocsSearch.key(location.prefix(pos));
        // The element is complete when a bracket or an attribute follows. Then only its name changes.
        int next = location.end();
        while (next < text.length() && (text.charAt(next) == ' ' || text.charAt(next) == '\t')) next++;
        boolean complete = next < text.length() && (text.charAt(next) == '>' || text.charAt(next) == '/'
                || next > location.end() && Character.isLetter(text.charAt(next)));

        List<Completion> starting = new ArrayList<>(), containing = new ArrayList<>();
        for (DocEntry entry : docs.tagsIn(context.id())) {
            String name = DocsSearch.key(entry.name());
            boolean starts = name.startsWith(key);
            if (!starts && (key.length() < 2 || !name.contains(key))) continue;
            String insert = complete ? entry.name() : entry.name() + "></" + entry.name() + ">";
            (starts ? starting : containing).add(new Completion(entry.name(), insert, entry.name().length()
                    + (complete ? 0 : 1), detail(entry), location.start(), location.end(),
                    () -> docs.toMarkdown(entry, context.id()), entry.isEawAdvancedOnly()));
        }
        starting.addAll(containing);
        return limit(starting);
    }

    private static String detail(DocEntry entry) {
        return entry.unit() == null ? entry.type() : entry.type() + ", " + entry.unit();
    }

    private static List<Completion> completeClosingTag(String text, int pos, XmlScanner.Location location) {
        if (location.path().isEmpty()) return List.of();
        String name = location.path().getLast();
        int start = pos;
        while (start > 0 && text.charAt(start - 1) != '/' && text.charAt(start - 1) != '<') start--;
        boolean bracket = location.end() < text.length() && text.charAt(location.end()) == '>';
        String insert = bracket ? name : name + ">";
        return List.of(new Completion(name, insert, insert.length(), "", start, Math.max(start, location.end()), null,
                false));
    }

    private List<Completion> completeValue(String text, int pos, XmlScanner.Location location) {
        DocsService docs = DocsService.getInstance();
        DocEntry tag = valueTag(docs, location);
        if (tag == null) return List.of();
        String prefix = location.prefix(pos).toLowerCase(Locale.ROOT);
        List<Completion> result = new ArrayList<>();
        if (tag.valueKind() == ValueKind.BOOL) {
            for (String value : List.of("Yes", "No")) {
                if (value.toLowerCase(Locale.ROOT).startsWith(prefix)) {
                    result.add(new Completion(value, location.start(), location.end()));
                }
            }
            return result;
        }
        EnumDefinition definition = enumOf(docs, location);
        List<Completion> containing = new ArrayList<>();
        if (definition != null) {
            Set<String> present = definition.isMultiple() ? otherItems(text, location) : Set.of();
            for (EnumDefinition.Value value : definition.values()) {
                String name = value.name().toLowerCase(Locale.ROOT);
                if (value.ignored() || !name.contains(prefix) || present.contains(name)) continue;
                (name.startsWith(prefix) ? result : containing).add(new Completion(value.name(), value.name(),
                        value.name().length(), value.modes() == null ? "" : value.modes(), location.start(),
                        location.end(), value::text, value.isEawAdvancedOnly()));
            }
        } else {
            ReferenceSource source = names.get();
            RefKind kind = source == null ? null : ReferenceLookup.kindAt(text, location);
            if (kind != null) {
                Set<String> without = new HashSet<>(otherItems(text, location));
                String element = null;
                if (tag.name().equalsIgnoreCase("Variant_Of_Existing_Type")) {
                    // An object is based on one of the same type, and never on itself
                    element = location.path().get(location.path().size() - 2);
                    XmlOutline.Element object = XmlOutline.of(text).objects().stream()
                            .filter(o -> o.start() <= pos && pos <= o.end()).findFirst().orElse(null);
                    if (object != null && object.name() != null) without.add(object.name().toLowerCase(Locale.ROOT));
                } else if (tag.name().toLowerCase(Locale.ROOT).contains("projectile")) {
                    element = "Projectile";
                }
                return ReferenceLookup.complete(source, kind, prefix, element, without, location.start(),
                        location.end());
            }
        }
        result.addAll(containing);
        return limit(result);
    }

    /**
     * The other names in the value, which need not be offered again.
     */
    private static Set<String> otherItems(String text, XmlScanner.Location location) {
        int start = text.lastIndexOf('>', Math.max(0, location.start() - 1)) + 1;
        int end = text.indexOf('<', location.end());
        Set<String> items = new HashSet<>();
        for (String item : (text.substring(Math.min(start, location.start()), location.start()) + " "
                + (end < 0 ? "" : text.substring(location.end(), end))).split("[\\s,|]+")) {
            items.add(item.toLowerCase(Locale.ROOT));
        }
        return items;
    }

    private static List<Completion> limit(List<Completion> completions) {
        return completions.size() > MAX_COMPLETIONS ? completions.subList(0, MAX_COMPLETIONS) : completions;
    }

    @Override
    public boolean acceptsFile(File file) {
        return FilenameUtils.getExtension(file.getAbsolutePath()).equalsIgnoreCase("xml");
    }
}
