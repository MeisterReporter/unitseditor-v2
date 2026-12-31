package org.rawedit.unitseditor.components.editors.form;

import org.rawedit.unitseditor.agent.XmlOutline.Element;
import org.rawedit.unitseditor.unit.XmlEdits;

import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * The values an object takes over from the ones it is a variant of.
 */
public final class Inheritance {

    public static final String TAG = "Variant_Of_Existing_Type";
    private static final int MAXIMUM_DEPTH = 8;

    /**
     * An inherited value.
     *
     * @param tag    the tag as written there
     * @param origin the object that has it
     */
    public record Value(String tag, String value, String origin) {
    }

    /** An object and the text it is in. */
    public record Source(String text, Element object) {
    }

    private Inheritance() {
    }

    /** The object this one is a variant of, or null. */
    public static String baseOf(String text, Element object) {
        List<Element> variant = object.childrenNamed(TAG);
        String base = variant.isEmpty() ? "" : XmlEdits.valueOf(text, variant.getLast());
        return base.isEmpty() ? null : base;
    }

    /**
     * Collects the values of all objects in the chain, the nearest ones first.
     *
     * @param objects finds an object by its name, or returns null
     *
     * @return the values by tag in lower case, in the order of the files
     */
    public static Map<String, Value> of(String text, Element object, Function<String, Source> objects) {
        Map<String, Value> result = new LinkedHashMap<>();
        Set<String> seen = new HashSet<>();
        String base = baseOf(text, object);
        while (base != null && seen.size() < MAXIMUM_DEPTH && seen.add(base.toLowerCase(Locale.ROOT))) {
            Source source = objects.apply(base);
            if (source == null) break;
            Map<String, Value> own = new HashMap<>();
            for (Element tag : source.object.children()) {
                if (!tag.children().isEmpty() || tag.tag().equalsIgnoreCase(TAG)) continue;
                String key = tag.tag().toLowerCase(Locale.ROOT);
                Value value = new Value(tag.tag(), XmlEdits.valueOf(source.text, tag), source.object.name());
                // The last one of several counts
                if (!result.containsKey(key) || own.containsKey(key)) {
                    result.put(key, value);
                    own.put(key, value);
                }
            }
            base = baseOf(source.text, source.object);
        }
        return result;
    }
}
