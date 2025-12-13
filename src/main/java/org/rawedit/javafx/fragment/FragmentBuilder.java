package org.rawedit.javafx.fragment;

import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.control.Alert;
import org.rawedit.javafx.DialogBuilder;
import org.rawedit.javafx.FXMLLoadResult;
import org.rawedit.javafx.window.BaseWindow;
import org.rawedit.javafx.window.WindowBuilder;
import org.rawedit.logging.Logger;

import java.io.IOException;
import java.net.URL;
import java.util.Arrays;
import java.util.LinkedList;
import java.util.Locale;
import java.util.Queue;
import java.util.ResourceBundle;

/**
 * This is class is responsible for loading and constructing JavaFX Fragments. You can specify things like the layout
 * and style files. Add additional arguments which get passed to the inheriting {@link BaseFragment} class.
 *
 * @author Meister Reporter
 * @version 1.1
 */
public class FragmentBuilder {

    /**
     * The default CSS file which is applied to all windows. With a leading "/".
     */
    public static String DEFAULT_CSS = "/org/rawedit/unitseditor/assets/css/islands-dark.css";

    private String layoutFile;
    private String[] styleFiles;
    private String resourceBundle;

    private Object[] args;

    private FragmentRemoveRequest removeRequest;

    private boolean removeRootStylesheets = true;

    //////////////
    // Creating //
    //////////////

    /**
     * Create and return the fragment and the controller.
     *
     * @return The controller as object or null if the creation failed.
     * @throws IllegalArgumentException If the provided layout file is empty or null
     */
    public FragmentBuilderResult create() {
        if (layoutFile == null || layoutFile.isEmpty()) {
            throw new IllegalArgumentException("The layout file path is empty");
        }
        // Load the FXML (Design) file
        Parent parent;
        Object controller;
        ResourceBundle bundle;
        try {
            FXMLLoadResult result = loadFXML(layoutFile, resourceBundle);
            controller = result.controller();
            parent = result.parent();
            bundle = result.bundle();
        } catch (IOException e) {
            Logger.getNeutralInstance().error(e);
            DialogBuilder builder = new DialogBuilder()
                    .setAlertType(Alert.AlertType.ERROR)
                    .setTitle("Internal Error")
                    .setHeaderText("Failed to create %s window.".formatted(getClass().getSimpleName()))
                    .setContentText(e.getMessage());
            Alert errorDialog = builder.build();
            errorDialog.showAndWait();
            return null;
        }

        // Add Default Style
        if (removeRootStylesheets) {
            parent.getStylesheets().clear();
        }
        parent.getStylesheets().add(loadCSS(DEFAULT_CSS));
        // Load optional style files
        if (styleFiles != null) {
            for (String style : styleFiles) {
                String path = loadCSS(style);
                if (path != null) {
                    parent.getStylesheets().add(path);
                }
            }
        }
        parent.setStyle(parent.getStyle() + "; -primary-color: " + WindowBuilder.PRIMARY_ACCENT_COLOR +
                "; -secondary-color: " + WindowBuilder.SECONDARY_ACCENT_COLOR + ";");

        // Put arguments into the Window
        if (controller instanceof BaseFragment window) {
            // Construct argument queue
            Queue<Object> arguments = new LinkedList<>();
            arguments.add(parent);
            arguments.add(bundle);
            if (args != null) {
                arguments.addAll(Arrays.asList(args));
            }
            // Transfer the arguments to the window
            window.putArguments(arguments);
            window.setRemoveRequest(removeRequest);
        }

        return new FragmentBuilderResult(parent, controller);
    }

    ////////////
    // Setter //
    ////////////

    /**
     * Set the layout file, which is required.
     *
     * @param layoutFile The new layout file.
     * @return A reference of the builder to chain functions.
     */
    public FragmentBuilder setLayoutFile(String layoutFile) {
        this.layoutFile = layoutFile;
        return this;
    }

    /**
     * Set additional style files with a resource relative path.
     *
     * @param styleFiles The style files
     * @return A reference of the builder to chain functions.
     */
    public FragmentBuilder setStyleFiles(String... styleFiles) {
        this.styleFiles = styleFiles;
        return this;
    }

    /**
     * Set additional arguments which the {@link BaseWindow} class can read.
     *
     * @param args The arguments
     * @return A reference of the builder to chain functions.
     */
    public FragmentBuilder setArgs(Object... args) {
        this.args = args;
        return this;
    }

    /**
     * Set the resource bundle for the window file.
     *
     * @param resourceBundle The path to the resource bundle.
     * @return A reference of the builder to chain functions.
     */
    public FragmentBuilder setResourceBundle(String resourceBundle) {
        this.resourceBundle = resourceBundle;
        return this;
    }

    public FragmentBuilder setRemoveRequest(FragmentRemoveRequest removeRequest) {
        this.removeRequest = removeRequest;
        return this;
    }

    /**
     * Sets whether to remove all stylesheets from the root node of the scene. The default value is {@code true}.
     *
     * @param removeRootStylesheets If true all stylesheets from the root node will be removed.
     * @return A reference of the builder to chain functions.
     */
    public FragmentBuilder setRemoveRootStylesheets(boolean removeRootStylesheets) {
        this.removeRootStylesheets = removeRootStylesheets;
        return this;
    }

    /////////////////////
    // Private Methods //
    /////////////////////

    /**
     * Load the FXML Layout file from the resource folder.
     *
     * @param fxml The path to the layout file with extension
     * @return The {@link FXMLLoadResult} constructed from the FXML file.
     * @throws IOException If the file could not be found.
     */
    private FXMLLoadResult loadFXML(String fxml, String bundle) throws IOException {
        FXMLLoader fxmlLoader = new FXMLLoader(getClass().getClassLoader().getResource(fxml));
        if (bundle != null && !bundle.isEmpty()) {
            fxmlLoader.setResources(ResourceBundle.getBundle(bundle, Locale.getDefault(), getClass().getClassLoader()));
        }
        return new FXMLLoadResult(fxmlLoader.load(), fxmlLoader.getController(), fxmlLoader.getResources());
    }

    /**
     * Load a CSS file from the resource folder.
     *
     * @param css The path with extension
     * @return The external path to the CSS file
     */
    private String loadCSS(String css) {
        // Resource folder relative
        URL cssResource = getClass().getClassLoader().getResource(css.substring(1));
        return cssResource != null ? cssResource.toExternalForm() : null;
    }
}
