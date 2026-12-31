package org.rawedit.unitseditor.docs;

import org.rawedit.unitseditor.references.RefKind;
import org.rawedit.unitseditor.settings.Language;

import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Optional;
import java.util.ResourceBundle;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Links inside documentation texts: to another entry, to its page in the handbook, and to the definition of a name.
 */
public final class DocLinks {

    private static final String ENTRY = "ue:doc/";
    private static final String HANDBOOK = "ue:handbook/";
    private static final String DEFINITION = "ue:go/";
    private static final Pattern CODE = Pattern.compile("`<?/?([A-Za-z_][\\w.:]*(?:/[A-Za-z_]\\w*)?)(?:\\(\\))?>?`");

    /** Where a link leads. */
    public sealed interface Target {
        /** An entry that is shown in place of the current one. */
        record Entry(String id) implements Target {
        }

        record Handbook(String id) implements Target {
        }

        record Definition(RefKind kind, String name) implements Target {
        }
    }

    private DocLinks() {
    }

    /**
     * An id that {@link DocsService#get} understands: a tag with its context, a method with its class.
     */
    public static String idOf(DocEntry entry, String context) {
        if (entry.kind() != DocKind.TAG) return entry.qualifiedName();
        String place = context != null && entry.contexts().contains(context) ? context
                : entry.contexts().stream().findFirst().orElse(null);
        return place == null ? entry.name() : place + "/" + entry.name();
    }

    public static String toEntry(String id) {
        return ENTRY + encode(id);
    }

    public static String toHandbook(String id) {
        return HANDBOOK + encode(id);
    }

    public static String toDefinition(RefKind kind, String name) {
        return DEFINITION + kind.name() + "/" + encode(name);
    }

    /** What a link of a text means, or null for one that is not from here. */
    public static Target parse(String url) {
        if (url == null) return null;
        if (url.startsWith(ENTRY)) return new Target.Entry(decode(url.substring(ENTRY.length())));
        if (url.startsWith(HANDBOOK)) return new Target.Handbook(decode(url.substring(HANDBOOK.length())));
        if (!url.startsWith(DEFINITION)) return null;
        String[] parts = url.substring(DEFINITION.length()).split("/", 2);
        try {
            return parts.length < 2 ? null : new Target.Definition(RefKind.valueOf(parts[0]), decode(parts[1]));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** The text of an entry for a tooltip, with links to related entries and to the handbook. */
    public static String page(DocEntry entry, String context) {
        String handbook = ResourceBundle.getBundle("org/rawedit/unitseditor/bundle/editors/docs", Language.getLocale(),
                DocLinks.class.getClassLoader()).getString("tooltip.handbook");
        return DocsService.getInstance().toLinkedMarkdown(entry, context) + "\n[" + handbook + "]("
                + toHandbook(idOf(entry, context)) + ")\n";
    }

    /**
     * Turns names in backticks into links when there is an entry for them.
     *
     * @param self    the entry the text belongs to, which needs no link
     * @param context context in which a tag is looked up first
     */
    static String addTo(String markdown, DocsService docs, DocEntry self, String context) {
        StringBuilder result = new StringBuilder();
        boolean block = false;
        for (String line : markdown.split("\n", -1)) {
            if (line.startsWith("```")) block = !block;
            if (block || line.startsWith("```")) {
                result.append(line).append('\n');
                continue;
            }
            Matcher matcher = CODE.matcher(line);
            while (matcher.find()) {
                // The parameters of a function are called like ordinary words, and some tags as well
                boolean parameter = self != null && self.kind() != DocKind.TAG && line.startsWith("- ") && matcher.start() == 2
                        && matcher.group(1).equals(matcher.group(1).toLowerCase(Locale.ROOT));
                Optional<DocEntry> entry = parameter ? Optional.empty() : docs.exact(matcher.group(1), context);
                String code = matcher.group();
                matcher.appendReplacement(result, Matcher.quoteReplacement(entry.isEmpty() || entry.get() == self ? code
                        : "[" + code + "](" + toEntry(idOf(entry.get(), context)) + ")"));
            }
            matcher.appendTail(result);
            result.append('\n');
        }
        return result.toString();
    }

    private static String encode(String text) {
        return URLEncoder.encode(text, StandardCharsets.UTF_8).replace("+", "%20");
    }

    private static String decode(String text) {
        return URLDecoder.decode(text, StandardCharsets.UTF_8);
    }
}
