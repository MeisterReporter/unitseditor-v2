package org.rawedit.unitseditor.components.editors.form;

import org.rawedit.unitseditor.docs.DocEntry;
import org.rawedit.unitseditor.docs.EnumDefinition;
import org.rawedit.unitseditor.docs.TagValidator;

import java.util.List;

/**
 * One tag of the shown objects.
 *
 * @param tag       its name as written, or as documented if it is not set
 * @param doc       its documentation, or null
 * @param values    the documented values, or null
 * @param context   the id of the context the documentation is for
 * @param value     the value, empty if it is not set; the name or type of a block
 * @param set       whether the tag is there, in at least one of the objects
 * @param mixed     whether the objects have different values
 * @param inherited what the tag has in the object this one is a variant of, or null
 * @param findings  what is wrong with the value
 * @param children  the tags of a block
 */
public record Field(Place place, String tag, FieldKind kind, DocEntry doc, EnumDefinition values, String context,
                    String value, boolean set, boolean mixed, Inheritance.Value inherited,
                    List<TagValidator.Finding> findings, List<Field> children) {

    /** Whether it is another one of a tag that was already there. */
    public boolean isRepeated() {
        return place.steps().getLast().index() > 0;
    }
}
