package org.rawedit.unitseditor.docs;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Place of an XML element that decides what its name means: {@code Type} in a hard point is something else than
 * {@code Type} in a command bar component.
 *
 * @param open   {@code all} when a mod may choose element names freely, {@code first} when that is so directly below
 *               the root, else null
 * @param parent context whose tags work here too, or null
 */
public record TagContext(String id, String title, String group, String description, List<String> elements,
                         List<String> suffixes, List<String> roots, String open, String parent) {

    /**
     * Whether an element with that many ancestors may have any name.
     */
    public boolean isOpen(int depth) {
        return "all".equals(open) || "first".equals(open) && depth <= 1;
    }

    /**
     * Finds the context of an element by its ancestors. The rules are the same as in tools/docs/mine_usage.py.
     */
    static final class Resolver {

        private final Map<String, TagContext> elements = new HashMap<>();
        private final Map<String, TagContext> roots = new HashMap<>();
        private final List<Map.Entry<String, TagContext>> suffixes = new ArrayList<>();
        private final Map<String, TagContext> byId = new HashMap<>();

        Resolver(List<TagContext> contexts) {
            for (TagContext context : contexts) {
                byId.put(context.id(), context);
                context.elements().forEach(e -> elements.put(e.toLowerCase(Locale.ROOT), context));
                context.roots().forEach(r -> roots.put(r.toLowerCase(Locale.ROOT), context));
                context.suffixes().forEach(s -> suffixes.add(Map.entry(s.toLowerCase(Locale.ROOT), context)));
            }
        }

        TagContext byId(String id) {
            return id == null ? null : byId.get(id);
        }

        /**
         * @param path names of the enclosing elements, the root first
         *
         * @return the context of a child of the last element, or null for the root and for the definitions of game
         *         objects, which may have any name
         */
        TagContext of(List<String> path) {
            for (int depth = path.size() - 1; depth > 0; depth--) {
                String name = path.get(depth).toLowerCase(Locale.ROOT);
                TagContext context = elements.get(name);
                if (context != null) return context;
                if (depth > 1) {
                    for (Map.Entry<String, TagContext> suffix : suffixes) {
                        if (name.endsWith(suffix.getKey())) return suffix.getValue();
                    }
                }
            }
            if (path.isEmpty()) return null;
            TagContext root = roots.get(path.getFirst().toLowerCase(Locale.ROOT));
            if (root != null) return root;
            return path.size() > 1 ? byId.get("GameObject") : null;
        }
    }
}
