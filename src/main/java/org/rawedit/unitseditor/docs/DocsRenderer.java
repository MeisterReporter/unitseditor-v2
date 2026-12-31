package org.rawedit.unitseditor.docs;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Turns documentation entries into Markdown for the editors and into short plain text for language models.
 */
final class DocsRenderer {

    /**
     * About 120 tokens.
     */
    private static final int COMPACT_LENGTH = 460;
    private static final int COMPACT_VALUES = 8;
    private static final int MARKDOWN_VALUES = 30;

    private DocsRenderer() {
    }

    // -----------
    // Markdown --
    // -----------

    static String markdown(DocsService docs, DocEntry e, String context) {
        StringBuilder sb = new StringBuilder();
        if (e.isEawAdvancedOnly()) {
            sb.append("> **EAW Advanced only.** The original game ignores this.\n\n");
        } else if (e.isIgnored()) {
            sb.append("> **The original game ignores this.**")
                    .append(e.hasEffectInEawAdvanced() ? " It works in EAW Advanced." : "").append("\n\n");
        } else if (e.hasNoEffect()) {
            sb.append("> **Has no effect in the original game.**\n\n");
        }
        if (e.kind().isLua()) {
            luaHead(sb, e);
        } else if (e.kind() == DocKind.TAG) {
            List<String> facts = facts(docs, e, context);
            if (!facts.isEmpty()) sb.append(String.join(" · ", facts)).append("\n\n");
        } else if (e.kind() == DocKind.ENUM_VALUE) {
            sb.append(e.group()).append(e.modes() == null ? "" : " · " + e.modes()).append("\n\n");
        }
        sb.append(escape(e.text().isEmpty() ? "No description known." : e.text())).append("\n\n");
        if (e.note() != null) sb.append(escape(e.note())).append("\n\n");
        if (e.mainContext() != null && context != null && !context.equals(e.mainContext())
                && !(context.equals("Planet") && e.mainContext().equals("GameObject"))) {
            TagContext main = docs.context(e.mainContext());
            sb.append("*This text describes the tag in: ").append(main == null ? e.mainContext() : main.title())
                    .append(".*\n\n");
        }
        if (e.kind().isLua()) luaBody(sb, e);
        else if (e.kind() == DocKind.TAG) tagBody(docs, sb, e, context);
        if (!e.related().isEmpty()) {
            sb.append("**See also:** ")
                    .append(e.related().stream().map(r -> "`" + r + "`").collect(Collectors.joining(", ")))
                    .append("\n\n");
        }
        sb.append("*").append(certainty(e)).append("*\n");
        return sb.toString();
    }

    private static void tagBody(DocsService docs, StringBuilder sb, DocEntry e, String context) {
        EnumDefinition definition = docs.enumOf(e, context);
        if (definition != null) {
            sb.append("**").append(definition.closed() ? "Allowed values" : "Values of the original game")
                    .append("** (").append(definition.title()).append("): ")
                    .append(values(definition, MARKDOWN_VALUES, "`")).append("\n\n");
        }
        DocEntry.Usage usage = usage(e, context);
        if (usage != null && usage.total() > 0) {
            sb.append("**In the game's data:** ").append(usage.total()).append(" times");
            if (usage.min() != null) sb.append(", ").append(usage.min()).append(" to ").append(usage.max());
            if (!usage.files().isEmpty()) sb.append(", in ").append(String.join(", ", usage.files()));
            if (DocEntry.ENGINE_UNUSED.equals(e.engine())) sb.append(", never used");
            sb.append("\n\n");
            if (usage.example() != null) {
                sb.append("```xml\n<").append(e.name()).append('>').append(usage.example()).append("</")
                        .append(e.name()).append(">\n```\n\n");
            }
        } else if (DocEntry.ENGINE_UNUSED.equals(e.engine())) {
            sb.append("Not used in the game's data.\n\n");
        } else if (usage != null && !usage.files().isEmpty()) {
            sb.append("**File:** ").append(String.join(", ", usage.files())).append("\n\n");
        }
        if ("FoC".equals(e.engine())) sb.append("Used by Forces of Corruption only.\n\n");
    }

    private static void luaHead(StringBuilder sb, DocEntry e) {
        sb.append("```lua\n").append(e.signature());
        if (!e.returns().isEmpty() && !e.returns().equals("nil")) sb.append(" -> ").append(e.returns());
        sb.append("\n```\n\n");
    }

    private static void luaBody(StringBuilder sb, DocEntry e) {
        if (!e.parameters().isEmpty()) {
            for (DocEntry.Parameter p : e.parameters()) {
                sb.append("- `").append(p.name()).append("` ").append(escape(p.type()))
                        .append(p.optional() ? ", optional" : "");
                if (!p.text().isEmpty()) sb.append(": ").append(escape(p.text()));
                sb.append('\n');
            }
            sb.append('\n');
        }
        List<String> facts = new ArrayList<>();
        if (e.returnsBlock()) facts.add("Returns a command: wait for it with `BlockOnCommand`");
        if (e.isBlocking()) facts.add("Blocks the running thread");
        if (e.isHandler()) facts.add("Called by the game or the library");
        if (e.isDebugOnly()) facts.add("For debugging, invisible in the release game");
        if (e.modes() != null) facts.add("Where: " + e.modes());
        if (e.file() != null) facts.add("Library: " + e.file());
        if (e.eawAdvanced() != null && !e.eawAdvanced().equals("works")) facts.add("EAW Advanced: " + e.eawAdvanced());
        if (!facts.isEmpty()) sb.append(String.join(" · ", facts)).append("\n\n");
        if (e.example() != null) sb.append("```lua\n").append(e.example()).append("\n```\n\n");
    }

    // ---------------
    // Compact text --
    // ---------------

    static String compact(DocsService docs, DocEntry e, String context) {
        StringBuilder head = new StringBuilder();
        head.append(e.kind().isLua() ? e.signature() : e.name());
        if (e.kind().isLua() && !e.returns().isEmpty() && !e.returns().equals("nil")) {
            head.append(" -> ").append(e.returns());
        }
        head.append(" [").append(e.kind().label());
        if (e.kind() == DocKind.TAG && !e.contexts().isEmpty()) {
            head.append(" in ").append(context != null && e.contexts().contains(context) ? context
                    : e.contexts().stream().limit(3).collect(Collectors.joining(", ")));
        } else if (e.kind() == DocKind.ENUM_VALUE) {
            head.append(" of ").append(e.owner());
        }
        head.append(']');

        List<String> facts = new ArrayList<>();
        if (e.isEawAdvancedOnly()) facts.add("EAW Advanced only, no effect in the original game");
        else if (e.isIgnored()) {
            facts.add("ignored by the original game" + (e.hasEffectInEawAdvanced() ? ", works in EAW Advanced" : ""));
        }
        if (e.kind() == DocKind.TAG) {
            facts.addAll(facts(docs, e, context).stream().skip(1).toList());
            EnumDefinition definition = docs.enumOf(e, context);
            if (definition != null) facts.add("values: " + values(definition, COMPACT_VALUES, ""));
            DocEntry.Usage usage = usage(e, context);
            if (usage != null && usage.min() != null) facts.add("game uses " + usage.min() + ".." + usage.max());
            else if (usage != null && usage.example() != null) facts.add("e.g. " + usage.example());
        } else {
            if (e.returnsBlock()) facts.add("returns a command, wait with BlockOnCommand");
            if (e.isBlocking()) facts.add("blocks");
            if (e.modes() != null) facts.add(e.modes());
            if (e.file() != null) facts.add(e.file());
        }
        StringBuilder sb = new StringBuilder(head);
        if (!facts.isEmpty()) sb.append(' ').append(String.join("; ", facts)).append('.');
        String certainty = e.certainty() == Certainty.INFERRED ? " (inferred)" : "";
        String text = (e.text().isEmpty() ? "No description known." : e.text()) + (e.note() == null ? "" : " " + e.note());
        sb.append('\n').append(shorten(text.replace("`", "").replace("**", ""),
                Math.max(120, COMPACT_LENGTH - sb.length() - certainty.length()))).append(certainty);
        return sb.toString();
    }

    /**
     * Cuts a text after the last sentence that fits, or inside the first one.
     */
    static String shorten(String text, int length) {
        if (text.length() <= length) return text;
        int end = -1;
        for (int i = 20; i < length; i++) {
            if (text.charAt(i) == '.' && text.charAt(i + 1) == ' ' && Character.isLetterOrDigit(text.charAt(i - 1))
                    && !text.startsWith("e.g", i - 3) && !text.startsWith("i.e", i - 3)) {
                end = i + 1;
            }
        }
        if (end > 0) return text.substring(0, end);
        int space = text.lastIndexOf(' ', length - 3);
        return text.substring(0, space > 0 ? space : length - 3) + "...";
    }

    // ---------
    // Shared --
    // ---------

    /**
     * Context, type, unit, default and range of a tag.
     */
    private static List<String> facts(DocsService docs, DocEntry e, String context) {
        List<String> facts = new ArrayList<>();
        TagContext shown = docs.context(context != null && e.contexts().contains(context) ? context
                : e.contexts().stream().findFirst().orElse(null));
        facts.add(shown == null ? "Context unknown" : shown.title());
        if (!e.type().isEmpty()) facts.add(e.type());
        if (e.unit() != null) facts.add(e.unit());
        if (e.defaultValue() != null) facts.add("default " + e.defaultValue());
        if (e.min() != null) facts.add(e.max() == null ? "at least " + e.min() : e.min() + " to " + e.max());
        return facts;
    }

    private static DocEntry.Usage usage(DocEntry e, String context) {
        if (context != null && e.contexts().contains(context)) return e.usage(context);
        return e.contexts().stream().findFirst().map(e::usage).orElse(null);
    }

    private static String values(EnumDefinition definition, int limit, String quote) {
        List<EnumDefinition.Value> values = definition.values().stream().filter(v -> !v.ignored()).toList();
        String text = values.stream().limit(limit).map(v -> quote + v.name() + quote).collect(Collectors.joining(", "));
        return values.size() > limit ? text + ", ... (" + values.size() + ")" : text;
    }

    private static String certainty(DocEntry e) {
        return switch (e.certainty()) {
            case OBSERVED -> "Observed in the original game.";
            case IMPLEMENTED -> e.isEawAdvancedOnly() ? "Taken from EAW Advanced."
                    : "Checked by the implementation in EAW Advanced.";
            case INFERRED -> "Inferred from the game's data and names, not confirmed.";
            case UNKNOWN -> "Meaning not known.";
        };
    }

    /**
     * Keeps tag names such as {@code <HardPoint>} from being read as HTML. Text in backticks is left alone.
     */
    private static String escape(String text) {
        StringBuilder sb = new StringBuilder(text.length() + 16);
        boolean code = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '`') code = !code;
            if (c == '<' && !code) sb.append("&lt;");
            else sb.append(c);
        }
        return sb.toString();
    }
}
