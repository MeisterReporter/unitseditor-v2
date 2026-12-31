package org.rawedit.unitseditor.agent;

import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.docs.DocEntry;
import org.rawedit.unitseditor.docs.DocKind;
import org.rawedit.unitseditor.docs.DocsService;
import org.rawedit.unitseditor.docs.TagContext;
import org.rawedit.unitseditor.docs.TagValidator.Finding;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.ResourceBundle;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * The documentation in the short form a model can use, and the guides, of which it only gets the fitting sections.
 */
public final class AgentDocs {

    private static final Logger log = Logger.getClientInstance();
    private static final String FOLDER = "/org/rawedit/unitseditor/docs/";
    private static final int ENTRIES = 5;
    private static final int GUIDE_LENGTH = 2500;
    /** Words that say nothing about the topic of a question. */
    private static final Set<String> FILLERS = Set.of("the", "and", "for", "how", "what", "can", "does", "with", "unit",
            "xml", "lua", "tag", "tags", "that", "this", "eaw", "example", "create", "make", "add", "from", "into");

    private static final String CONCEPT = "How it works";

    private record Section(String title, String text) {
    }

    private static List<Section> guides;

    private AgentDocs() {
    }

    /**
     * @param kind {@code xml}, {@code lua}, {@code guide} or {@code any}
     */
    public static String lookup(String query, String kind) {
        DocsService docs = DocsService.getInstance();
        String name = query.strip();
        if (!kind.equals("guide")) {
            // One entry that is meant beyond doubt, and the ways it differs by place
            List<DocEntry> exact = docs.get(name, null).filter(e -> fits(e, kind)).map(e -> {
                List<DocEntry> same = new ArrayList<>(docs.lookupAll(e.name()).stream().filter(x -> fits(x, kind)).toList());
                if (!same.contains(e)) same.addFirst(e);
                return same;
            }).orElse(List.of());
            if (!exact.isEmpty()) {
                // A kind of object is explained by how it works together with others
                Section concept = kind.equals("lua") ? null : concept(name);
                return entries(docs, exact) + (concept == null ? "" : "\n\n" + text(concept));
            }
        }
        StringBuilder b = new StringBuilder();
        if (!kind.equals("guide")) {
            List<DocEntry> found = docs.search(name, ENTRIES * 4).stream().filter(e -> fits(e, kind)).toList();
            b.append(entries(docs, found));
        }
        if (kind.equals("guide") || kind.equals("any")) {
            Section guide = guide(name);
            if (guide != null) {
                if (!b.isEmpty()) b.append("\n\n");
                b.append(text(guide));
            }
        }
        return b.isEmpty() ? "Nothing is documented for '%s'. It probably does not exist in the game.".formatted(query)
                : b.toString();
    }

    private static String entries(DocsService docs, List<DocEntry> entries) {
        return String.join("\n\n", entries.stream().limit(ENTRIES).map(docs::toCompactText).toList());
    }

    private static boolean fits(DocEntry entry, String kind) {
        boolean lua = entry.kind().isLua();
        return switch (kind) {
            case "lua" -> lua;
            case "xml" -> !lua;
            default -> true;
        };
    }

    /** Whether objects of a type can have a tag. A type whose tags a mod chooses freely takes any. */
    public static boolean isKnownTag(String tag, String type) {
        DocsService docs = DocsService.getInstance();
        TagContext context = docs.contextOf(List.of("Objects", type));
        if (context == null || context.isOpen(1)) return true;
        return docs.find(tag, context.id()).isPresent();
    }

    public static List<String> tagsOf(String type) {
        DocsService docs = DocsService.getInstance();
        TagContext context = docs.contextOf(List.of("Objects", type));
        return context == null ? List.of() : docs.tagsIn(context.id()).stream().map(DocEntry::name).distinct().toList();
    }

    /** Findings as lines {@code Line 12: message}, always in English like everything the tools say. */
    public static List<String> lines(List<Finding> findings, String text) {
        ResourceBundle messages = ResourceBundle.getBundle("org/rawedit/unitseditor/bundle/editors/docs", Locale.US,
                AgentDocs.class.getClassLoader());
        return findings.stream()
                .map(f -> "Line %d: %s".formatted(XmlOutline.lineOf(text, f.offset()), f.message(messages))).toList();
    }

    // ---------
    // Guides --
    // ---------

    private static String text(Section guide) {
        return "Guide: " + guide.title + '\n' + (guide.text.length() <= GUIDE_LENGTH
                ? guide.text : guide.text.substring(0, GUIDE_LENGTH) + "\n...");
    }

    /** The explanation whose title names a kind of object, however it is spelled. */
    private static Section concept(String name) {
        String wanted = name.toLowerCase(Locale.ROOT).replaceAll("[^a-z]|s$", "");
        if (wanted.length() < 5) return null;
        return guides().stream().filter(s -> s.title.startsWith(CONCEPT)
                && s.title.toLowerCase(Locale.ROOT).contains(wanted)).findFirst().orElse(null);
    }

    private static Section guide(String query) {
        List<String> words = Pattern.compile("[^\\p{L}\\d]+").splitAsStream(query.toLowerCase(Locale.ROOT))
                .filter(w -> w.length() > 2 && !FILLERS.contains(w)).map(w -> w.replaceFirst("(e?s)$", "")).toList();
        if (words.isEmpty()) return null;
        return guides().stream().max(Comparator.comparingDouble(s -> score(s, words)))
                .filter(s -> score(s, words) >= 1).orElse(null);
    }

    private static double score(Section section, List<String> words) {
        String title = section.title.toLowerCase(Locale.ROOT), text = section.text.toLowerCase(Locale.ROOT);
        double score = 0;
        for (String word : words) {
            if (title.contains(word)) score += 2;
            else if (text.contains(word)) score += 0.5;
        }
        return score / Math.sqrt(words.size());
    }

    private static synchronized List<Section> guides() {
        if (guides != null) return guides;
        List<Section> sections = new ArrayList<>();
        for (String file : List.of("concepts.md", "examples.md", "eaw-advanced-modding.md")) {
            try (InputStream in = AgentDocs.class.getResourceAsStream(FOLDER + file)) {
                if (in == null) throw new IOException("not found");
                String chapter = "";
                for (String part : new String(in.readAllBytes(), StandardCharsets.UTF_8).split("(?m)^(?=#{1,2} )")) {
                    if (!part.startsWith("#")) continue;
                    String title = part.lines().findFirst().orElse("").replaceFirst("^#+\\s*", "");
                    if (part.startsWith("# ")) chapter = title;
                    String body = part.substring(part.indexOf('\n') + 1).strip();
                    if (!body.isEmpty()) {
                        sections.add(new Section(chapter.equals(title) ? title : chapter + " / " + title, body));
                    }
                }
            } catch (IOException e) {
                log.error("The guide " + file + " cannot be read: " + e.getMessage());
            }
        }
        return guides = sections;
    }
}
