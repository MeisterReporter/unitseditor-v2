package org.rawedit.unitseditor.docs;

import org.rawedit.logging.Logger;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.ResourceBundle;
import java.util.TreeMap;
import java.util.function.Supplier;

/**
 * The documentation as a book: guides, then all tags by the kind of object and topic, allowed values, Lua and the data
 * files. Every place has a page, those above others list what is below them.
 */
public final class Handbook {

    /** Topics are only worth it for places with many tags. */
    private static final int MIN_TAGS_FOR_TOPICS = 40;
    private static final int MAX_TAGS_ON_PAGE = 150;
    private static final int SUMMARY_LENGTH = 130;
    private static final String FOLDER = "/org/rawedit/unitseditor/docs/";
    private static final Map<String, String> GUIDES = new LinkedHashMap<>();

    static {
        GUIDES.put("concepts.md", "concepts");
        GUIDES.put("examples.md", "examples");
        GUIDES.put("eaw-advanced-modding.md", "advanced");
    }

    /** A page and the pages below it. */
    public static final class Page {
        private final String id;
        private final String title;
        private final String summary;
        private final Page parent;
        private final DocEntry entry;
        private final Supplier<String> text;
        private final List<Page> children = new ArrayList<>();

        private Page(String id, String title, String summary, Page parent, DocEntry entry, Supplier<String> text) {
            this.id = id;
            this.title = title;
            this.summary = summary;
            this.parent = parent;
            this.entry = entry;
            this.text = text;
        }

        public String id() {
            return id;
        }

        public String title() {
            return title;
        }

        /** One sentence, may be empty. */
        public String summary() {
            return summary;
        }

        /** The page above, null for the first one. */
        public Page parent() {
            return parent;
        }

        public List<Page> children() {
            return children;
        }

        /** What the page describes, or null for a chapter. */
        public DocEntry entry() {
            return entry;
        }

        /** The pages from the first one to this. */
        public List<Page> path() {
            List<Page> path = new ArrayList<>();
            for (Page page = this; page != null; page = page.parent) path.addFirst(page);
            return path;
        }

        /** The text of the page as Markdown with links, see {@link DocLinks}. */
        public String markdown() {
            StringBuilder b = new StringBuilder("# ").append(title).append("\n\n");
            String own = text == null ? "" : text.get();
            if (!own.isBlank()) b.append(own.strip()).append("\n\n");
            for (Page child : children) {
                b.append("- [").append(child.entry == null ? child.title : "`" + child.title + "`").append("](")
                        .append(DocLinks.toHandbook(child.id)).append(')');
                if (!child.summary.isEmpty()) b.append(" – ").append(child.summary);
                b.append('\n');
            }
            return b.toString();
        }

        @Override
        public String toString() {
            return title;
        }
    }

    private final DocsService docs;
    private final ResourceBundle texts;
    private final ResourceBundle topics;
    private final Map<String, Page> pages = new LinkedHashMap<>();
    private final Page start;

    public Handbook(DocsService docs, Locale language) {
        this.docs = docs;
        texts = bundle("editors/docs", language);
        topics = bundle("editors/object_form", language);
        start = add(null, "start", texts.getString("handbook.title"), "", null, () -> texts.getString("handbook.start"));
        addGuides();
        addTags();
        addValues();
        addLua();
        addFiles();
    }

    private static ResourceBundle bundle(String name, Locale language) {
        return ResourceBundle.getBundle("org/rawedit/unitseditor/bundle/" + name, language,
                Handbook.class.getClassLoader());
    }

    public Page start() {
        return start;
    }

    /**
     * Finds a page by its id. Also takes the names of entries, such as {@code Max_Speed}, and values, which are on the
     * page of their list.
     *
     * @return null if there is none
     */
    public Page find(String id) {
        Page page = pages.get(key(id));
        if (page != null) return page;
        DocEntry entry = docs.exact(id, null).orElse(null);
        return entry == null ? null : pageOf(entry);
    }

    /** The page an entry is on, or null. */
    public Page pageOf(DocEntry entry) {
        if (entry.kind() == DocKind.ENUM_VALUE) {
            for (EnumDefinition list : docs.enums()) {
                if (list.title().equals(entry.group()) && list.find(entry.name()) != null) {
                    return pages.get(key("values/" + list.id()));
                }
            }
            return null;
        }
        return pages.get(key(DocLinks.idOf(entry, entry.mainContext())));
    }

    /** Pages for a search, chapters whose title fits first. An entry comes only once. */
    public List<Page> search(String query, int limit) {
        String wanted = query.strip().toLowerCase(Locale.ROOT);
        if (wanted.isEmpty()) return List.of();
        List<Page> result = new ArrayList<>();
        List<DocEntry> entries = docs.search(query, limit);
        boolean exact = !entries.isEmpty() && entries.getFirst().name().equalsIgnoreCase(wanted);
        if (wanted.length() > 2) {
            pages.values().stream().filter(p -> p.entry == null && p != start
                    && p.title.toLowerCase(Locale.ROOT).contains(wanted)).limit(8).forEach(result::add);
        }
        int position = 0;
        for (DocEntry entry : entries) {
            Page page = pageOf(entry);
            if (page == null || result.contains(page)) continue;
            if (exact) result.add(position++, page);
            else result.add(page);
        }
        return result.size() > limit ? result.subList(0, limit) : result;
    }

    // ------------
    // Structure --
    // ------------

    private static String key(String id) {
        return id.toLowerCase(Locale.ROOT);
    }

    private Page add(Page parent, String id, String title, String summary, DocEntry entry, Supplier<String> text) {
        Page page = new Page(id, title, summary, parent, entry, text);
        if (parent != null) parent.children.add(page);
        pages.putIfAbsent(key(id), page);
        return page;
    }

    private Page chapter(String id) {
        return add(start, id, texts.getString("handbook." + id), texts.getString("handbook." + id + ".summary"), null,
                () -> texts.getString("handbook." + id + ".summary"));
    }

    private Page entry(Page parent, DocEntry entry, String context) {
        String id = DocLinks.idOf(entry, context);
        return add(parent, id, entry.qualifiedName(), summary(entry), entry, () -> docs.toLinkedMarkdown(entry, context));
    }

    /** The first sentence. */
    private static String summary(DocEntry entry) {
        String text = entry.text().replace('\n', ' ');
        int end = 0;
        do {
            end = text.indexOf(". ", end + 1);
        } while (end > 0 && end < 12);
        if (end > 0) text = text.substring(0, end + 1);
        if (text.length() <= SUMMARY_LENGTH) return text;
        text = text.substring(0, text.lastIndexOf(' ', SUMMARY_LENGTH));
        // A cut through code would turn the rest of the line into code
        return (text.chars().filter(c -> c == '`').count() % 2 == 0 ? text : text + "`") + " …";
    }

    private void addGuides() {
        Page guides = chapter("guides");
        GUIDES.forEach((file, id) -> {
            try (InputStream in = Handbook.class.getResourceAsStream(FOLDER + file)) {
                if (in == null) throw new IOException("not found");
                String text = new String(in.readAllBytes(), StandardCharsets.UTF_8);
                Page group = add(guides, "guides/" + id, texts.getString("handbook.guides." + id), "", null, null);
                // Several guides in a file have headings of the first level, a single one has some of the second
                String[] parts = text.split("(?m)^(?=# )");
                boolean single = List.of(parts).stream().filter(p -> p.startsWith("# ")).count() == 1;
                for (String part : single ? text.split("(?m)^(?=## )") : parts) {
                    if (!part.startsWith("#")) continue;
                    String title = part.lines().findFirst().orElse("").replaceFirst("^#+\\s*", "")
                            .replaceFirst("^(How it works|Examples): ", "");
                    String body = part.substring(part.indexOf('\n') + 1).strip();
                    if (body.isEmpty()) continue;
                    add(group, "guides/" + id + "/" + title, title, "", null, () -> DocLinks.addTo(body, docs, null, null));
                }
            } catch (IOException e) {
                Logger.getClientInstance().error("The guide " + file + " cannot be read: " + e.getMessage());
            }
        });
    }

    private void addTags() {
        Page xml = chapter("xml");
        Map<String, List<TagContext>> groups = new LinkedHashMap<>();
        for (TagContext context : docs.contexts()) {
            if (!docs.tagsIn(context.id()).isEmpty()) {
                groups.computeIfAbsent(context.group(), k -> new ArrayList<>()).add(context);
            }
        }
        groups.forEach((name, contexts) -> {
            Page group = contexts.size() == 1 ? xml : add(xml, "xml/group/" + name, name, "", null, null);
            for (TagContext context : contexts) addContext(group, context);
        });
        List<DocEntry> others = docs.entries().stream()
                .filter(e -> e.kind() == DocKind.TAG && e.contexts().isEmpty()).toList();
        if (others.isEmpty()) return;
        Page page = add(xml, "xml/other", texts.getString("handbook.lua.other"), "", null, null);
        for (DocEntry tag : others) entry(page, tag, null);
    }

    private void addContext(Page parent, TagContext context) {
        List<DocEntry> tags = docs.tagsIn(context.id());
        Page page = add(parent, "xml/" + context.id(), context.title(),
                texts.getString("handbook.tags").formatted(tags.size()), null, () -> context.description());
        if (tags.size() < MIN_TAGS_FOR_TOPICS) {
            for (DocEntry tag : tags) entry(page, tag, context.id());
            return;
        }
        Map<String, List<DocEntry>> byTopic = new LinkedHashMap<>();
        TagTopics.ORDER.forEach(topic -> byTopic.put(topic, new ArrayList<>()));
        for (DocEntry tag : tags) byTopic.get(TagTopics.of(tag.name(), tag)).add(tag);
        byTopic.forEach((topic, own) -> {
            if (own.isEmpty()) return;
            Page section = add(page, "xml/" + context.id() + "/" + topic, topics.getString("section." + topic),
                    texts.getString("handbook.tags").formatted(own.size()), null, null);
            if (own.size() <= MAX_TAGS_ON_PAGE) {
                // The most used ones first, as in the list of all
                for (DocEntry tag : own) entry(section, tag, context.id());
                return;
            }
            Map<String, Page> letters = new TreeMap<>();
            own.sort(Comparator.comparing(DocEntry::name, String.CASE_INSENSITIVE_ORDER));
            for (DocEntry tag : own) {
                String letter = tag.name().substring(0, 1).toUpperCase(Locale.ROOT);
                entry(letters.computeIfAbsent(letter, l -> add(section, section.id + "/" + l, l, "", null, null)), tag,
                        context.id());
            }
        });
    }

    private void addValues() {
        Page values = chapter("values");
        docs.enums().stream().sorted(Comparator.comparing(EnumDefinition::title)).forEach(list ->
                add(values, "values/" + list.id(), list.title(),
                        texts.getString("handbook.values_count").formatted(list.values().size()), null, () -> text(list)));
    }

    private String text(EnumDefinition list) {
        StringBuilder b = new StringBuilder(texts.getString(list.closed() ? "handbook.closed" : "handbook.open"))
                .append("\n\n");
        List<String> uses = docs.entries().stream().filter(e -> e.kind() == DocKind.TAG
                && e.contexts().stream().anyMatch(c -> list.id().equals(e.enumId(c)))).map(e -> "`" + e.name() + "`")
                .distinct().limit(30).toList();
        if (!uses.isEmpty()) {
            b.append(texts.getString("handbook.used_by")).append(' ').append(String.join(", ", uses)).append("\n\n");
        }
        for (EnumDefinition.Value value : list.values()) {
            b.append("- `").append(value.name()).append('`');
            if (value.text() != null && !value.text().isEmpty()) b.append(" – ").append(value.text().replace('\n', ' '));
            if (value.isEawAdvancedOnly()) b.append(" *(").append(texts.getString("handbook.advanced_only")).append(")*");
            else if (value.ignored()) b.append(" *(").append(texts.getString("handbook.ignored")).append(")*");
            b.append('\n');
        }
        return DocLinks.addTo(b.toString(), docs, null, null);
    }

    private void addLua() {
        Page lua = chapter("lua");
        Map<String, Map<String, DocEntry>> groups = new LinkedHashMap<>();
        for (String group : List.of("functions", "variables", "events")) groups.put(group, new TreeMap<>());
        Map<String, Map<String, DocEntry>> classes = new TreeMap<>(), libraries = new TreeMap<>();
        for (DocEntry entry : docs.entries()) {
            Map<String, DocEntry> target = switch (entry.kind()) {
                case FUNCTION -> groups.get("functions");
                case OBJECT, VARIABLE -> groups.get("variables");
                case EVENT -> groups.get("events");
                case METHOD -> classes.computeIfAbsent(entry.owner(), k -> new TreeMap<>());
                case LIBRARY -> libraries.computeIfAbsent(entry.file() == null ? "" : entry.file(), k -> new TreeMap<>());
                default -> null;
            };
            if (target != null) target.put(entry.name(), entry);
        }
        groups.forEach((id, entries) -> {
            Page group = add(lua, "lua/" + id, texts.getString("handbook.lua." + id), count(entries), null, null);
            entries.values().forEach(e -> entry(group, e, null));
        });
        addAll(lua, "lua/classes", classes);
        addAll(lua, "lua/library", libraries);
    }

    private void addAll(Page lua, String id, Map<String, Map<String, DocEntry>> groups) {
        Page parent = add(lua, id, texts.getString("handbook." + id.replace('/', '.')), "", null, null);
        groups.forEach((name, entries) -> {
            Page group = add(parent, id + "/" + name, name.isEmpty() ? texts.getString("handbook.lua.other")
                    : name.substring(name.lastIndexOf('/') + 1), count(entries), null, null);
            entries.values().forEach(e -> entry(group, e, null));
        });
    }

    private String count(Map<String, DocEntry> entries) {
        return texts.getString("handbook.entries").formatted(entries.size());
    }

    private void addFiles() {
        Page files = chapter("files");
        Map<String, Page> folders = new LinkedHashMap<>();
        for (DocEntry entry : docs.entries()) {
            if (entry.kind() != DocKind.FILE) continue;
            String folder = entry.name().contains("/") ? entry.name().substring(0, entry.name().indexOf('/')) : "Data";
            entry(folders.computeIfAbsent(folder, f -> add(files, "files/" + f, f, "", null, null)), entry, null);
        }
        Page components = add(files, "files/components", texts.getString("handbook.files.components"), "", null, null);
        docs.entries().stream().filter(e -> e.kind() == DocKind.COMPONENT).forEach(e -> entry(components, e, null));
    }
}
