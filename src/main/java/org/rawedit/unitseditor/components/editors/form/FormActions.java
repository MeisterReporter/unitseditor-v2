package org.rawedit.unitseditor.components.editors.form;

import org.rawedit.unitseditor.components.editors.form.ProjectNames.Option;

import java.util.List;
import java.util.ResourceBundle;

/**
 * What the controls of a form can do. The form carries it out in the text of the file.
 */
interface FormActions {

    ResourceBundle texts();

    /** The localized texts the form shows. */
    Translations translations();

    /** Sets a value while the user is typing or after a choice. */
    void set(Field field, String value);

    void setItems(Field field, List<String> items);

    void remove(Field field);

    /** Whether there are possible values for a tag that is only text in the documentation. */
    boolean hasOwnOptions(Field field);

    /** The possible values, called in the background. */
    List<Option> options(Field field);

    /** Lets the user look at the models of the mod and choose one. */
    void chooseModel(Field field);

    /** Lets the user add an image to the icons of the mod and uses it. */
    void importIcon(Field field);

    /** Opens what a value names. */
    void open(Field field, String name);
}
