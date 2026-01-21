package org.rawedit.javafx;

import javafx.fxml.FXMLLoader;
import org.rawedit.unitseditor.settings.Language;

import java.io.IOException;
import java.net.URL;
import java.util.ResourceBundle;

public final class FXMLUtils {

    /**
     * Load the FXML Layout file from the resource folder.
     *
     * @param fxml The path to the layout file with extension
     * @param bundle The path to the bundle file separated by dots.
     *
     * @return The {@link FXMLLoadResult} constructed from the FXML file.
     *
     * @throws IOException If the file could not be found.
     */
    public static FXMLLoadResult loadFXML(String fxml, String bundle) throws IOException {
        FXMLLoader fxmlLoader = new FXMLLoader(FXMLUtils.class.getClassLoader().getResource(fxml));
        if (bundle != null && !bundle.isEmpty()) {
            fxmlLoader.setResources(
                    ResourceBundle.getBundle(bundle, Language.getLocale(), FXMLUtils.class.getClassLoader()));
        }
        return new FXMLLoadResult(fxmlLoader.load(), fxmlLoader.getController(), fxmlLoader.getResources());
    }

    /**
     * Load a CSS file from the resource folder.
     *
     * @param css The path with extension
     *
     * @return The external path to the CSS file
     */
    public static String loadCSS(String css) {
        // Resource folder relative
        URL cssResource = FXMLUtils.class.getClassLoader().getResource(css.substring(1));
        return cssResource != null ? cssResource.toExternalForm() : null;
    }
}
