package org.rawedit.unitseditor.components.editors.form;

import org.rawedit.unitseditor.agent.XmlOutline.Element;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Where a tag is inside of an object: the names of the tags around it and which one of several with the same name it is.
 * It stays valid while other values change.
 */
public record Place(List<Step> steps) {

    /** The object itself. */
    public static final Place OBJECT = new Place(List.of());

    public record Step(String tag, int index) {
    }

    public Place child(String tag, int index) {
        List<Step> steps = new ArrayList<>(this.steps);
        steps.add(new Step(tag.toLowerCase(Locale.ROOT), index));
        return new Place(List.copyOf(steps));
    }

    public Place parent() {
        return new Place(steps.subList(0, steps.size() - 1));
    }

    /** The tag at this place, or null if the object does not have it. */
    public Element find(Element object) {
        Element element = object;
        for (Step step : steps) {
            List<Element> same = element.childrenNamed(step.tag);
            if (step.index >= same.size()) return null;
            element = same.get(step.index);
        }
        return element;
    }
}
