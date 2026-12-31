package org.rawedit.unitseditor.components.editors.form;

import org.rawedit.unitseditor.agent.XmlOutline.Element;
import org.rawedit.unitseditor.docs.TagTopics;
import org.rawedit.unitseditor.docs.DocEntry;
import org.rawedit.unitseditor.docs.DocsService;
import org.rawedit.unitseditor.docs.EnumDefinition;
import org.rawedit.unitseditor.docs.TagContext;
import org.rawedit.unitseditor.docs.TagValidator;
import org.rawedit.unitseditor.unit.XmlEdits;
import org.rawedit.unitseditor.unit.XmlEdits.Edit;
import org.rawedit.unitseditor.unit.XmlEdits.Tag;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * What the form shows for one object, or for several of the same kind at once: their tags in sections. The model is
 * read from the text and never changed. An edit is a change of the text, after which the model is read again.
 *
 * @param objects   names of the shown objects
 * @param type      their tag
 * @param context   id of the documentation context of their tags, or null
 * @param base      the object they are a variant of, or null
 * @param sections  the tags by section, without empty sections
 * @param inherited all inherited values, also those the form does not show
 */
public record FormModel(List<String> objects, String type, String context, String base,
                        Map<String, List<Field>> sections, Map<String, Inheritance.Value> inherited) {

    /**
     * What a model is made from.
     *
     * @param text      the text of the file
     * @param root      the tag of the root element
     * @param objects   the objects to show
     * @param inherited values of the object they are a variant of, see {@link Inheritance#of}
     * @param showAll   whether inherited values without a tag of their own are shown too
     * @param added     places the user wants to fill in, with the tag as it is to be written
     * @param findings  problems with their place in the text
     */
    public record Input(String text, String root, List<Element> objects, Map<String, Inheritance.Value> inherited,
                        boolean showAll, Map<Place, String> added, List<TagValidator.Finding> findings) {
    }

    public static FormModel of(DocsService docs, Input input) {
        Element first = input.objects.getFirst();
        List<String> path = List.of(input.root, first.tag());
        TagContext context = docs.contextOf(path);
        String id = context == null ? null : context.id();
        List<Element> types = first.childrenNamed("Type");
        List<String> important = FormSections.important(docs, first.tag(), id,
                types.isEmpty() ? null : XmlEdits.valueOf(input.text, types.getFirst()));

        Set<String> optional = new LinkedHashSet<>(important);
        if (input.showAll) input.inherited.values().forEach(v -> optional.add(v.tag()));
        List<Field> fields = new Reader(docs, input).read(Place.OBJECT, input.objects, path, optional);

        Map<String, List<Field>> sections = new LinkedHashMap<>();
        for (String section : TagTopics.ORDER) {
            List<Field> own = new ArrayList<>(fields.stream()
                    .filter(f -> TagTopics.of(f.tag(), f.doc()).equals(section)).toList());
            // The sort is stable, so tags with the same name stay together and all others in the order of the file
            Map<String, Integer> position = new HashMap<>();
            for (Field field : own) position.putIfAbsent(field.tag().toLowerCase(Locale.ROOT), position.size());
            own.sort(Comparator.comparingInt((Field f) -> FormSections.rank(f.tag(), important))
                    .thenComparingInt(f -> position.get(f.tag().toLowerCase(Locale.ROOT))));
            if (!own.isEmpty()) sections.put(section, own);
        }
        return new FormModel(input.objects.stream().map(Element::name).toList(), first.tag(), id,
                Inheritance.baseOf(input.text, first), sections, input.inherited);
    }

    /** Reads the tags of a block or object with everything that is known about them. */
    private record Reader(DocsService docs, Input input) {

        List<Field> read(Place parent, List<Element> elements, List<String> path, Set<String> optional) {
            TagContext context = docs.contextOf(path);
            String id = context == null ? null : context.id();
            List<Field> fields = new ArrayList<>();
            Set<Place> places = new HashSet<>();
            for (Element element : elements) {
                Map<String, Integer> count = new HashMap<>();
                for (Element child : element.children()) {
                    int index = count.merge(child.tag().toLowerCase(Locale.ROOT), 1, Integer::sum) - 1;
                    Place place = parent.child(child.tag(), index);
                    if (places.add(place)) fields.add(field(place, child.tag(), elements, path, id));
                }
            }
            for (String tag : optional) {
                Place place = parent.child(tag, 0);
                if (places.add(place)) fields.add(field(place, tag, elements, path, id));
            }
            for (Place place : input.added.keySet()) {
                if (place.steps().size() != parent.steps().size() + 1 || !place.parent().equals(parent)) continue;
                String tag = input.added.get(place);
                if (places.add(place)) fields.add(field(place, tag, elements, path, id));
            }
            return fields;
        }

        private Field field(Place place, String tag, List<Element> parents, List<String> path, String context) {
            DocEntry doc = docs.find(tag, context).orElse(null);
            EnumDefinition values = doc == null ? null : docs.enumOf(doc, context);
            Place.Step step = place.steps().getLast();
            List<Element> found = new ArrayList<>();
            String value = null;
            boolean mixed = false;
            for (Element parent : parents) {
                List<Element> same = parent.childrenNamed(step.tag());
                Element element = step.index() < same.size() ? same.get(step.index()) : null;
                if (element != null) found.add(element);
                String own = element == null || !element.children().isEmpty() ? ""
                        : XmlEdits.valueOf(input.text, element);
                mixed |= value != null && !value.equals(own);
                value = value == null ? own : value;
            }
            mixed |= !found.isEmpty() && found.size() < parents.size();
            boolean filled = found.stream().anyMatch(e -> !e.children().isEmpty());
            FieldKind kind = filled ? FieldKind.BLOCK : FieldKind.of(tag, doc, values, context, mixed ? null : value);
            if (!filled && kind == FieldKind.BLOCK && !value.isEmpty()) kind = FieldKind.TEXT;
            List<Field> children = List.of();
            if (kind == FieldKind.BLOCK && !found.isEmpty()) {
                value = titleOf(found.getFirst());
                List<String> inner = new ArrayList<>(path);
                inner.add(tag);
                children = read(place, found, inner, optional(inner, found));
            }
            List<TagValidator.Finding> findings = input.findings.stream().filter(f -> found.stream()
                    .anyMatch(e -> f.offset() >= e.start() && f.offset() < e.end()
                            && (e.children().isEmpty() || f.offset() < e.contentStart()))).toList();
            Inheritance.Value inherited = place.steps().size() > 1 || step.index() > 0 ? null
                    : input.inherited.get(step.tag());
            String name = !found.isEmpty() ? found.getFirst().tag() : doc != null ? doc.name() : tag;
            return new Field(place, name, kind, doc, values, context, mixed ? "" : value, !found.isEmpty(), mixed,
                    inherited, findings, children);
        }

        /** What tells a block from others with the same tag. */
        private String titleOf(Element block) {
            List<Element> types = block.childrenNamed("Type");
            return block.name() != null ? block.name()
                    : types.isEmpty() ? "" : XmlEdits.valueOf(input.text, types.getFirst());
        }

        private Set<String> optional(List<String> path, List<Element> blocks) {
            TagContext context = docs.contextOf(path);
            // Only the ability itself, not the list around it
            if (context == null || !path.getLast().equalsIgnoreCase("Unit_Ability") || blocks.size() != 1) {
                return Set.of();
            }
            return new LinkedHashSet<>(FormSections.important(docs, path.getLast(), context.id(), null));
        }
    }

    public List<Field> fields() {
        return sections.values().stream().flatMap(List::stream).toList();
    }

    // --------
    // Edits --
    // --------

    /** Sets a value in all objects. A tag that an object does not have is added. */
    public static List<Edit> set(String text, List<Element> objects, Place place, String tag, String value) {
        List<Edit> edits = new ArrayList<>();
        for (Element object : objects) {
            Element element = place.find(object);
            if (element == null) edits.addAll(add(text, object, place, tag, value));
            else if (!XmlEdits.valueOf(text, element).equals(value)) edits.add(XmlEdits.setValue(text, element, value));
        }
        return edits;
    }

    /** Sets the names of a list in all objects. */
    public static List<Edit> setItems(String text, List<Element> objects, Place place, String tag, List<String> items,
                                      String separator) {
        List<Edit> edits = new ArrayList<>();
        for (Element object : objects) {
            Element element = place.find(object);
            if (element == null) edits.addAll(add(text, object, place, tag, String.join(separator, items)));
            else edits.add(XmlEdits.setItems(text, element, items, separator));
        }
        return edits;
    }

    private static List<Edit> add(String text, Element object, Place place, String tag, String value) {
        Element parent = place.parent().find(object);
        return parent == null ? List.of() : XmlEdits.addTags(text, parent, List.of(new Tag(tag, value)));
    }

    /** Adds an element for other tags, with the ones every such element needs. */
    public static List<Edit> addBlock(String text, List<Element> objects, Place parent, String tag) {
        List<Edit> edits = new ArrayList<>();
        for (Element object : objects) {
            Element element = parent.find(object);
            if (element == null) continue;
            String indent = XmlEdits.childIndent(text, element);
            edits.add(XmlEdits.addContent(text, element, "\n" + indent + switch (tag.toLowerCase(Locale.ROOT)) {
                case "unit_abilities_data" -> "<" + tag + " SubObjectList=\"Yes\">\n" + indent + "\t"
                        + ability("Unit_Ability", indent + "\t") + "\n" + indent + "</" + tag + ">";
                case "abilities" -> "<" + tag + " SubObjectList=\"Yes\">\n" + indent + "</" + tag + ">";
                case "unit_ability" -> ability(tag, indent);
                default -> "<" + tag + ">\n" + indent + "</" + tag + ">";
            }));
        }
        return edits;
    }

    private static String ability(String tag, String indent) {
        return "<" + tag + ">\n" + indent + "\t<Type></Type>\n" + indent + "</" + tag + ">";
    }

    public static List<Edit> remove(String text, List<Element> objects, Place place) {
        List<Edit> edits = new ArrayList<>();
        for (Element object : objects) {
            Element element = place.find(object);
            if (element != null) edits.add(XmlEdits.remove(text, element));
        }
        return edits;
    }
}
