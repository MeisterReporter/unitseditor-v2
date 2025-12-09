package org.rawedit.javafx.window;

import javafx.scene.Scene;
import javafx.stage.Stage;

/**
 * This interface is used to provide a callback for the creation of a window.
 *
 * @author Meister Reporter
 * @version 1.0
 */
public interface WindowCreationCallback {

    /**
     * This method is typically called after the window has been created and the controller has been set.
     *
     * @param controller The controller of the window
     * @param scene      The scene
     * @param stage      The stage
     */
    void setSceneAndStage(Object controller, Scene scene, Stage stage);
}
