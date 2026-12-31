package org.rawedit.javafx.window;

import javafx.animation.AnimationTimer;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.image.Image;
import javafx.scene.paint.Color;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import javafx.stage.Window;
import javafx.util.Pair;
import org.rawedit.javafx.DialogBuilder;
import org.rawedit.javafx.FXMLLoadResult;
import org.rawedit.javafx.FXMLUtils;
import org.rawedit.logging.Logger;

import java.awt.Toolkit;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedList;
import java.util.List;
import java.util.Queue;
import java.util.ResourceBundle;

/**
 * This is class is responsible for loading and constructing JavaFX windows. You can specify things like the title,
 * layout and style files. Add additional arguments which get passed to the inheriting {@link BaseWindow} class or
 * specify the min. and max. Dimensions.
 * <p>
 * <b>It is very important that the required layout file has a controller assigned which is a children of
 * {@link BaseWindow}</b>
 * </p>
 *
 * @author Meister Reporter
 * @version 1.0
 */
public class WindowBuilder {

    /**
     * The path to the icon file which is used for all windows. With a leading "/".
     */
    public static String ICON_PATH = "";
    /**
     * The default CSS file which is applied to all windows. With a leading "/".
     */
    public static String DEFAULT_CSS = "/org/rawedit/unitseditor/assets/css/islands-dark.css";
    /**
     * The primary color accent of the application. This color can be a hex value, rgba or CSS color name. It will only
     * affect windows created after changing.
     */
    public static String PRIMARY_ACCENT_COLOR = "#bda065";
    /**
     * The secondary color accent of the application. This color can be a hex value, rgba or CSS color name.It will only
     * affect windows created after changing.
     */
    public static String SECONDARY_ACCENT_COLOR = "#8F7A4D";

    private static final List<Object> CONTROLLER = new ArrayList<>();
    private static Stage LAST_STAGE;

    private WindowCreationCallback callback;

    private String title = "Unknown";
    private String layoutFile;
    private String[] styleFiles;
    private String resourceBundle;

    private Object[] args;

    private double minHeight = 0;
    private double maxHeight = Toolkit.getDefaultToolkit().getScreenSize().getHeight();
    private double minWidth = 0;
    private double maxWidth = Toolkit.getDefaultToolkit().getScreenSize().getWidth();

    private double stageX = -1;
    private double stageY = -1;

    private boolean launchAtPreviousPosition = true;
    private boolean openMaximized = false;
    private boolean customTitleBar = false;
    private boolean allowResizing = true;
    private boolean removeRootStylesheets = true;

    /**
     * Removes a controller from the list of created controllers. This method is useful when a controller is no longer
     * needed and should be removed from memory.
     *
     * @param controller The controller object to be removed.
     */
    public static void removeController(Object controller) {
        CONTROLLER.remove(controller);
    }

    /**
     * Returns a list of all created controllers. This method is useful when you need to access all controllers that
     * have been created so far.
     *
     * @return A new list containing all created controllers.
     */
    public static List<Object> getCreatedControllers() {
        return new ArrayList<>(CONTROLLER);
    }

    /**
     * Returns the center position of the screen for a window with the specified width and height.
     *
     * @param width  The width of the window
     * @param height The height of the window
     * @return The center position of the screen as an array with the x and y coordinates.
     */
    public static double[] centerWindow(double width, double height) {
        return new double[]{Toolkit.getDefaultToolkit().getScreenSize().getWidth() / 2d - width / 2d,
                Toolkit.getDefaultToolkit().getScreenSize().getHeight() / 2d - height / 2d};
    }

    /**
     * Gets the last created stage.
     *
     * @return The last created stage or null if no stage was created yet.
     */
    public static Stage getLastStage() {
        return LAST_STAGE;
    }

    //////////////
    // Creating //
    //////////////

    /**
     * Create and show the window.
     *
     * @return The controller as object or null if the creation failed.
     * @throws IllegalArgumentException If the provided layout file is empty or null
     */
    public Object create() {
        if (layoutFile == null || layoutFile.isEmpty()) {
            throw new IllegalArgumentException("The layout file path is empty");
        }
        // Load the FXML (Design) file
        Scene scene;
        Object controller;
        ResourceBundle bundle;
        try {
            FXMLLoadResult result = FXMLUtils.loadFXML(layoutFile, resourceBundle);
            controller = result.controller();
            CONTROLLER.add(controller);
            scene = new Scene(result.parent());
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
        scene.getStylesheets().add(FXMLUtils.loadCSS(DEFAULT_CSS));
        // Load optional style files
        if (styleFiles != null) {
            for (String style : styleFiles) {
                String path = FXMLUtils.loadCSS(style);
                if (path != null) {
                    scene.getStylesheets().add(path);
                }
            }
        }
        scene.getRoot()
                .setStyle(scene.getRoot().getStyle() + "; -primary-color: " + WindowBuilder.PRIMARY_ACCENT_COLOR +
                        "; -secondary-color: " + WindowBuilder.SECONDARY_ACCENT_COLOR + ";");
        if (removeRootStylesheets) {
            scene.getRoot().getStylesheets().clear();
        }

        // Create a new Stage and set the properties
        Stage stage = new Stage();
        LAST_STAGE = stage;
        stage.setTitle(title);
        try {
            stage.getIcons().add(new Image(ICON_PATH));
        } catch (Exception e) {
            Logger.getClientInstance().warning(e);
        }
        stage.setScene(scene);
        stage.setMinHeight(minHeight);
        stage.setMinWidth(minWidth);
        stage.setMaxHeight(maxHeight);
        stage.setMaxWidth(maxWidth);
        if (launchAtPreviousPosition) {
            Window previousWindow = Stage.getWindows().stream().filter(Window::isShowing).findFirst().orElse(null);
            if (previousWindow != null) {
                double previousMiddleX = previousWindow.getX() + (previousWindow.getWidth() / 2d);
                double previousMiddleY = previousWindow.getY() + (previousWindow.getHeight() / 2d);
                stage.setX(Math.clamp(previousMiddleX - (minWidth / 2d), 0,
                        Toolkit.getDefaultToolkit().getScreenSize().getWidth()));
                stage.setY(Math.clamp(previousMiddleY - (minHeight / 2d), 0,
                        Toolkit.getDefaultToolkit().getScreenSize().getHeight()));
            }
        } else if (stageX >= 0 && stageY >= 0) {
            stage.setX(stageX);
            stage.setY(stageY);
        }

        // Put arguments into the Window
        if (controller instanceof BaseWindow window) {
            // Construct argument queue
            Queue<Object> arguments = new LinkedList<>();
            arguments.add(scene);
            arguments.add(stage);
            arguments.add(bundle);
            if (args != null) {
                arguments.addAll(Arrays.asList(args));
            }
            // Transfer the arguments to the window
            window.putArguments(arguments);
        }

        if (openMaximized) {
            stage.setMaximized(true);
        }
        if (customTitleBar) {
            stage.initStyle(StageStyle.TRANSPARENT);
            scene.setFill(Color.TRANSPARENT);
        }
        stage.setResizable(allowResizing);

        if (callback != null) callback.setSceneAndStage(controller, scene, stage);

        // Setting up the content takes a moment and needs a window that is shown already. Keep it invisible until the
        // first complete picture is there, otherwise an empty black area appears first.
        stage.setOpacity(0);
        stage.show();
        try {
            // Notify the window was opened
            if (controller instanceof BaseWindow window) {
                window.windowOpened();
            }
        } finally {
            revealWhenDrawn(stage);
        }

        return controller;
    }

    private static void revealWhenDrawn(Stage stage) {
        new AnimationTimer() {
            private int frames;

            @Override
            public void handle(long now) {
                // The first pulse lays the content out, the second one has drawn it
                if (++frames < 3) return;
                stop();
                stage.setOpacity(1);
            }
        }.start();
    }

    public static Pair<Scene, Stage> empty(Parent p, int minWidth, int minHeight) {
        Scene scene = new Scene(p, minWidth, minHeight);
        // Add Default Style
        scene.getStylesheets().add(FXMLUtils.loadCSS(DEFAULT_CSS));
        scene.getRoot()
                .setStyle(scene.getRoot().getStyle() + "; -primary-color: " + WindowBuilder.PRIMARY_ACCENT_COLOR +
                        "; -secondary-color: " + WindowBuilder.SECONDARY_ACCENT_COLOR + ";");
        Stage stage = new Stage();
        stage.setScene(scene);
        stage.setMinHeight(minHeight);
        stage.setMinWidth(minWidth);
        try {
            stage.getIcons().add(new Image(ICON_PATH));
        } catch (Exception e) {
            Logger.getClientInstance().warning(e);
        }
        return new Pair<>(scene, stage);
    }

    ////////////
    // Setter //
    ////////////

    /**
     * Modify the title of the window.
     *
     * @param title The new title of the window
     * @return A reference of the builder to chain functions.
     */
    public WindowBuilder setTitle(String title) {
        this.title = title;
        return this;
    }

    /**
     * Set the layout file, which is required.
     *
     * @param layoutFile The new layout file. No leading "/".
     * @return A reference of the builder to chain functions.
     */
    public WindowBuilder setLayoutFile(String layoutFile) {
        this.layoutFile = layoutFile;
        return this;
    }

    /**
     * Set additional style files with a resource relative path.
     *
     * @param styleFiles The style files, with leading '/'.
     * @return A reference of the builder to chain functions.
     */
    public WindowBuilder setStyleFiles(String... styleFiles) {
        this.styleFiles = styleFiles;
        return this;
    }

    /**
     * Set additional arguments which the {@link BaseWindow} class can read.
     *
     * @param args The arguments
     * @return A reference of the builder to chain functions.
     */
    public WindowBuilder setArgs(Object... args) {
        this.args = args;
        return this;
    }

    /**
     * Set the minimum height of the window.
     *
     * @param minHeight The new minimum height.
     * @return A reference of the builder to chain functions.
     */
    public WindowBuilder setMinHeight(double minHeight) {
        this.minHeight = minHeight;
        return this;
    }

    /**
     * Set the maximum height of the window.
     *
     * @param maxHeight The new maximum height.
     * @return A reference of the builder to chain functions.
     */
    public WindowBuilder setMaxHeight(double maxHeight) {
        this.maxHeight = maxHeight;
        return this;
    }

    /**
     * Set the minimum height of the window.
     *
     * @param minWidth The new minimum width.
     * @return A reference of the builder to chain functions.
     */
    public WindowBuilder setMinWidth(double minWidth) {
        this.minWidth = minWidth;
        return this;
    }

    /**
     * Set the maximum height of the window.
     *
     * @param maxWidth The new maximum width.
     * @return A reference of the builder to chain functions.
     */
    public WindowBuilder setMaxWidth(double maxWidth) {
        this.maxWidth = maxWidth;
        return this;
    }

    /**
     * Sets whether the window should be opened maximized.
     *
     * @param openMaximized If true the window will be opened maximized.
     * @return A reference of the builder to chain functions.
     */
    public WindowBuilder setOpenMaximized(boolean openMaximized) {
        this.openMaximized = openMaximized;
        return this;
    }

    /**
     * Sets the flag for the window to launch at the previous window position. The default value is {@code true}.
     *
     * @param launchAtPreviousPosition If true the new window will launch at the previous position.
     * @return A reference of the builder to chain functions.
     */
    public WindowBuilder setLaunchAtPreviousPosition(boolean launchAtPreviousPosition) {
        this.launchAtPreviousPosition = launchAtPreviousPosition;
        return this;
    }

    /**
     * Sets the flag for the window to use a custom title bar. The default value is {@code false}.
     *
     * @param customTitleBar If true the window will have no title bar and you have to add it yourself.
     * @return A reference of the builder to chain functions.
     */
    public WindowBuilder setCustomTitleBar(boolean customTitleBar) {
        this.customTitleBar = customTitleBar;
        return this;
    }

    /**
     * Sets whether the window should be resizable.
     *
     * @param allowResizing If true the window will be resizable.
     * @return A reference of the builder to chain functions.
     */
    public WindowBuilder setAllowResizing(boolean allowResizing) {
        this.allowResizing = allowResizing;
        return this;
    }

    /**
     * Set the resource bundle for the window file.
     *
     * @param resourceBundle The path to the resource bundle.
     * @return A reference of the builder to chain functions.
     */
    public WindowBuilder setResourceBundle(String resourceBundle) {
        this.resourceBundle = resourceBundle;
        return this;
    }

    /**
     * Set the callback for the window creation. The callback is executed when the window is created and will pass the
     * controller, scene and stage references.
     *
     * @param callback The callback
     * @return A reference of the builder to chain functions.
     */
    public WindowBuilder setCallback(WindowCreationCallback callback) {
        this.callback = callback;
        return this;
    }

    /**
     * Set the initial position of the window.
     *
     * @param x The x position from the top left corner
     * @param y The y position from the top left corner
     * @return A reference of the builder to chain functions.
     */
    public WindowBuilder setStagePosition(double x, double y) {
        this.stageX = x;
        this.stageY = y;
        return this;
    }

    /**
     * Sets whether to remove all stylesheets from the root node of the scene. The default value is {@code true}.
     *
     * @param removeRootStylesheets If true all stylesheets from the root node will be removed.
     * @return A reference of the builder to chain functions.
     */
    public WindowBuilder setRemoveRootStylesheets(boolean removeRootStylesheets) {
        this.removeRootStylesheets = removeRootStylesheets;
        return this;
    }
}
