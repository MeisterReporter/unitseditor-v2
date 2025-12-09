package org.rawedit.javafx;

import javafx.scene.Parent;

import java.util.ResourceBundle;

/**
 * The result of a FXML loading operation which contains the loaded FXML layout and the specified controller.
 *
 * @param parent     The FXML layout
 * @param controller The controller specified in the FXML
 *
 * @author Meister Reporter
 * @version 1.0
 */
public record FXMLLoadResult(Parent parent, Object controller, ResourceBundle bundle) {
}
