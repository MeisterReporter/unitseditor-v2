package org.rawedit.unitseditor.data;

import javafx.scene.control.ButtonBar.ButtonData;
import javafx.scene.control.ButtonType;
import org.rawedit.unitseditor.settings.Language;

import java.util.ResourceBundle;

public class CustomButtonTypes {

    private static final ResourceBundle bundle = ResourceBundle.getBundle(
            "org/rawedit/unitseditor/bundle/dialogs",
            Language.getLocale(),
            CustomButtonTypes.class.getClassLoader()
    );

    public static final ButtonType SAVE = new ButtonType(bundle.getString("dialogs.button.save"), ButtonData.YES);
    public static final ButtonType DO_NOT_SAVE = new ButtonType(bundle.getString("dialogs.button.dont_save"),
            ButtonData.NO);

}
