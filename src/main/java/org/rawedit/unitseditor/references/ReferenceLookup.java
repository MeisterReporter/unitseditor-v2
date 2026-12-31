package org.rawedit.unitseditor.references;

import org.rawedit.unitseditor.docs.DocEntry;
import org.rawedit.unitseditor.docs.DocsService;
import org.rawedit.unitseditor.docs.TagContext;
import org.rawedit.unitseditor.docs.XmlScanner;
import org.rawedit.unitseditor.docs.core.Completion;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * What a position of a text refers to, for tooltips and suggestions.
 */
public final class ReferenceLookup {

    private static final int MAX_COMPLETIONS = 200;
    /** Kinds whose names are ordinary words, so that a word in any tag does not count as one. */
    private static final Set<RefKind> WORDS = Set.of(RefKind.ABILITY, RefKind.SCRIPT, RefKind.DECAL, RefKind.TRACK,
            RefKind.BLOB_MATERIAL, RefKind.LIGHTNING, RefKind.SURFACE_FX, RefKind.TRADE_ROUTE);

    private ReferenceLookup() {
    }

    /** The kind of name the value at a position holds according to the documentation of its tag, or null. */
    public static RefKind kindAt(String xml, XmlScanner.Location location) {
        List<String> path = location.path();
        if (location.place() != XmlScanner.Place.TEXT || path.size() < 2) return null;
        DocsService docs = DocsService.getInstance();
        TagContext context = docs.contextOf(path.subList(0, path.size() - 1));
        if (context == null) return null;
        DocEntry tag = docs.find(path.getLast(), context.id()).orElse(null);
        if (tag == null) return null;
        int index = 0;
        for (XmlScanner.Item item : XmlScanner.items(xml, valueStart(xml, location.start()))) {
            if (item.offset() < location.start()) index++;
        }
        return Reference.kindAt(tag, context.id(), index);
    }

    /** The position behind the start tag of the value a position is in. */
    private static int valueStart(String xml, int position) {
        int i = position;
        while (true) {
            i = xml.lastIndexOf('>', i - 1);
            if (i < 0) return 0;
            if (i < 2 || !xml.startsWith("-->", i - 2)) return i + 1;
            i = xml.lastIndexOf("<!--", i);
            if (i <= 0) return 0;
        }
    }

    /**
     * What a word names whose tag says nothing about it: only something that cannot be meant otherwise.
     */
    public static RefKind guess(ReferenceSource source, String word) {
        if (!Reference.isName(word) || word.length() < 4) return null;
        for (RefKind kind : source.kindsOf(word)) if (!WORDS.contains(kind)) return kind;
        return null;
    }

    /**
     * Names that fit what was typed so far, those that begin with it first. Texts are also found by their content.
     *
     * @param element names defined by this element come first, e.g. {@code SpaceUnit}; may be null
     */
    public static List<Completion> complete(ReferenceSource source, RefKind kind, String prefix, String element,
                                            Set<String> without, int start, int end) {
        String typed = prefix.toLowerCase(Locale.ROOT);
        List<List<Completion>> groups = List.of(new ArrayList<>(), new ArrayList<>(), new ArrayList<>(),
                new ArrayList<>());
        for (ReferenceSource.Option option : source.options(kind, ReferenceDocs.language())) {
            String name = option.name().toLowerCase(Locale.ROOT);
            int group;
            if (name.startsWith(typed)) group = 0;
            else if (name.contains(typed)) group = 2;
            else if (kind == RefKind.TEXT && typed.length() > 2
                    && option.detail().toLowerCase(Locale.ROOT).contains(typed)) group = 3;
            else continue;
            if (without.contains(name)) continue;
            if (group == 0 && element != null && !option.detail().equalsIgnoreCase(element)) group = 1;
            if (groups.get(group).size() >= MAX_COMPLETIONS) continue;
            String detail = option.detail();
            groups.get(group).add(new Completion(option.name(), option.name(), option.name().length(),
                    detail.length() > 60 ? detail.substring(0, 57) + "..." : detail, start, end,
                    kind == RefKind.TEXT ? option::detail : null, false));
        }
        List<Completion> result = new ArrayList<>();
        groups.forEach(result::addAll);
        return result.size() > MAX_COMPLETIONS ? result.subList(0, MAX_COMPLETIONS) : result;
    }
}
