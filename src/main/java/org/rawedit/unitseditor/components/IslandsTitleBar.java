package org.rawedit.unitseditor.components;

import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Background;
import javafx.scene.layout.BackgroundFill;
import javafx.scene.layout.CornerRadii;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import javafx.stage.WindowEvent;
import org.rawedit.unitseditor.settings.Language;

import java.io.IOException;
import java.util.ResourceBundle;

/**
 * A modern, reusable title bar for JavaFX windows with the Islands Dark Theme.
 * <p>
 * Features:
 * <ul>
 * <li>Window icon and title</li>
 * <li>Custom content area (HBox)</li>
 * <li>Window control buttons (Minimize, Maximize, Close)</li>
 * <li>Context menu on right-click (different for icon and the rest)</li>
 * <li>Window dragging</li>
 * <li>Modern styling according to the Islands Dark Theme</li>
 * </ul>
 *
 * @author Meister Reporter
 * @version 1.0
 */
public class IslandsTitleBar extends VBox {

    public interface CustomContextMenuProvider {
        ContextMenu build(IslandsTitleBar titleBar);
    }

    @FXML
    private ImageView windowIcon;
    @FXML
    private Label windowTitle;
    @FXML
    private HBox customContentArea;
    @FXML
    private HBox windowControls;
    @FXML
    private Button minimizeButton;
    @FXML
    private Button maximizeButton;
    @FXML
    private Button closeButton;

    private final Stage stage;
    private double dragStartX;
    private double dragStartY;
    private CustomContextMenuProvider customContextMenu;

    private ContextMenu lastContextMenu;

    private ResourceBundle bundle;

    public static class Builder {
        private final double topRightRadius;
        private final Pane container;
        private final Stage stage;

        private boolean dragging = true;
        private boolean minimize = true;
        private boolean maximize = true;
        private boolean close = true;

        private String title = "";
        private Image icon = null;

        private Node[] customContent;
        private CustomContextMenuProvider contextMenuProvider;

        public Builder(Pane container, Stage stage) {
            this.stage = stage;
            this.container = container;
            // Extract radius from container's background
            Background bg = container.getBackground();
            if (bg != null && !bg.getFills().isEmpty()) {
                BackgroundFill fill = bg.getFills().getFirst();
                CornerRadii radii = fill.getRadii();
                topRightRadius = radii.getTopRightHorizontalRadius();
            } else {
                topRightRadius = 0;
            }
        }

        public Builder setTitle(String title) {
            this.title = title;
            return this;
        }

        public Builder setIcon(Image icon) {
            this.icon = icon;
            return this;
        }

        public Builder enableDragging(boolean enabled) {
            this.dragging = enabled;
            return this;
        }

        public Builder enableMinimize(boolean enable) {
            this.minimize = enable;
            return this;
        }

        public Builder enableMaximize(boolean enable) {
            this.maximize = enable;
            return this;
        }

        public Builder enableClose(boolean enable) {
            this.close = enable;
            return this;
        }

        public Builder setCustomContent(Node... content) {
            this.customContent = content;
            return this;
        }

        public Builder setCustomContextMenu(CustomContextMenuProvider provider) {
            this.contextMenuProvider = provider;
            return this;
        }

        public IslandsTitleBar install() {
            IslandsTitleBar titleBar = new IslandsTitleBar(stage);
            titleBar.setWindowTitle(title);
            if (icon != null) {
                titleBar.setWindowIcon(icon);
            } else {
                if (!stage.getIcons().isEmpty())
                    titleBar.setWindowIcon(stage.getIcons().getLast());
            }
            titleBar.setDraggingEnabled(dragging);
            titleBar.setMinimizeButtonVisible(minimize);
            titleBar.setMaximizeButtonVisible(maximize);
            titleBar.setCloseButtonVisible(close);
            titleBar.closeButton.setStyle("-fx-background-radius: 0 " + topRightRadius + " 0 0;");
            if (customContent != null) {
                titleBar.getCustomContentArea().getChildren().addAll(customContent);
            }
            if (contextMenuProvider != null) {
                titleBar.setCustomContextMenu(contextMenuProvider);
            }
            container.getChildren().addFirst(titleBar);
            return titleBar;
        }
    }

    public IslandsTitleBar(Stage stage) {
        this.stage = stage;
        initializeFXML();
        setupEventHandlers();
    }

    public void updateCloseButtonCorner(double radius) {
        closeButton.setStyle("-fx-background-radius: 0 " + radius + " 0 0;");
    }

    /**
     * Load the FXML layout with a ResourceBundle
     */
    private void initializeFXML() {
        FXMLLoader loader = new FXMLLoader(
                getClass().getClassLoader().getResource("org/rawedit/unitseditor/components/islands_titlebar.fxml")
        );
        this.bundle = ResourceBundle.getBundle("org/rawedit/unitseditor/bundle/components",
                Language.getLocale(), getClass().getClassLoader());
        loader.setResources(this.bundle);
        loader.setController(this);
        try {
            VBox root = loader.load();
            getChildren().setAll(root.getChildren());
            getStyleClass().setAll(root.getStyleClass());
        } catch (IOException e) {
            throw new RuntimeException("Failed to load IslandsTitleBar.fxml", e);
        }
    }

    /**
     * Set up event handlers for window controls
     */
    private void setupEventHandlers() {
        // Minimize Button
        minimizeButton.setOnAction(event -> {
            stage.setIconified(true);
        });

        // Maximize Button
        maximizeButton.setOnAction(event -> {
            stage.setMaximized(!stage.isMaximized());
            updateMaximizeButtonState();
        });

        // Close Button
        closeButton.setOnAction(event -> {
            requestClose();
        });

        // Window dragging
        this.addEventFilter(MouseEvent.MOUSE_PRESSED, this::onMousePressed);
        this.addEventFilter(MouseEvent.MOUSE_DRAGGED, this::onMouseDragged);

        // Right-click handler
        this.addEventFilter(MouseEvent.MOUSE_CLICKED, this::onMouseClicked);
    }

    /** Like closing a window by the system: whoever listens can keep it open. */
    private void requestClose() {
        WindowEvent request = new WindowEvent(stage, WindowEvent.WINDOW_CLOSE_REQUEST);
        stage.fireEvent(request);
        if (stage.isShowing() && !request.isConsumed()) stage.close();
    }

    /**
     * Set up the default context menu
     */
    private ContextMenu createContextMenu() {
        ContextMenu controlContextMenu = new ContextMenu();

        MenuItem restoreItem = new MenuItem(bundle.getString("title_bar.restore"));
        restoreItem.setOnAction(e -> {
            if (stage.isMaximized()) {
                stage.setMaximized(false);
            }
            if (stage.isIconified()) {
                stage.setIconified(false);
            }
        });
        restoreItem.setDisable(!stage.isMaximized());

        MenuItem minimizeItem = new MenuItem(bundle.getString("title_bar.minimize"));
        minimizeItem.setOnAction(e -> stage.setIconified(true));

        MenuItem maximizeItem = new MenuItem(bundle.getString("title_bar.maximize"));
        maximizeItem.setOnAction(e -> {
            stage.setMaximized(!stage.isMaximized());
            updateMaximizeButtonState();
        });
        boolean enableMaximize = stage.isResizable() && !stage.isFullScreen() && !stage.isMaximized()
                && maximizeButton.isVisible();
        maximizeItem.setDisable(!enableMaximize);

        MenuItem closeItem = new MenuItem(bundle.getString("title_bar.close"));
        closeItem.setOnAction(e -> requestClose());

        controlContextMenu.getItems().addAll(restoreItem, minimizeItem, maximizeItem, closeItem);
        return controlContextMenu;
    }

    /**
     * Mouse-Pressed handler for window dragging
     */
    private void onMousePressed(MouseEvent event) {
        // Hide last context menu if open
        if (lastContextMenu != null) lastContextMenu.hide();

        if (event.getButton() == MouseButton.PRIMARY) {
            dragStartX = event.getScreenX() - stage.getX();
            dragStartY = event.getScreenY() - stage.getY();
        }
    }

    /**
     * Mouse-Dragged handler for moving the window
     */
    private void onMouseDragged(MouseEvent event) {
        if (event.getButton() == MouseButton.PRIMARY) {
            // Only drag when not on buttons
            if (!isClickOnButton(event)) {
                if (stage.isMaximized() && maximizeButton.isVisible()) stage.setMaximized(false);
                stage.setX(event.getScreenX() - dragStartX);
                stage.setY(event.getScreenY() - dragStartY);

                // WindowSnapHelper.enableSnapping(stage);
            }
        }
    }

    /**
     * Mouse-Clicked handler for context menu
     */
    private void onMouseClicked(MouseEvent event) {
        if (event.getButton() == MouseButton.PRIMARY && event.getClickCount() == 2 && maximizeButton.isVisible()) {
            stage.setMaximized(!stage.isMaximized());
        }

        if (event.getButton() == MouseButton.SECONDARY) {
            event.consume();

            // Ignore clicks on buttons
            if (isClickOnButton(event)) return;

            // Check whether the icon was clicked
            if (isClickOnIcon(event)) {
                showControlContextMenu(event);
            } else if (customContextMenu != null) {
                // Show custom menu if specified
                showCustomContextMenu(event);
            } else {
                // Show default control menu
                showControlContextMenu(event);
            }
        }
    }

    /**
     * Check whether the click was on a button
     */
    private boolean isClickOnButton(MouseEvent event) {
        return event.getTarget() == minimizeButton ||
                event.getTarget() == maximizeButton ||
                event.getTarget() == closeButton;
    }

    /**
     * Check whether the click was on the icon
     */
    private boolean isClickOnIcon(MouseEvent event) {
        return event.getTarget() == windowIcon;
    }

    /**
     * Show the window control menu
     */
    private void showControlContextMenu(MouseEvent event) {
        lastContextMenu = createContextMenu();
        lastContextMenu.show(this, event.getScreenX(), event.getScreenY());
    }

    /**
     * Show the custom context menu
     */
    private void showCustomContextMenu(MouseEvent event) {
        if (customContextMenu != null) {
            lastContextMenu = this.customContextMenu.build(this);
            if (lastContextMenu != null)
                lastContextMenu.show(this, event.getScreenX(), event.getScreenY());
        }
    }

    /**
     * Update the maximize button according to state
     */
    private void updateMaximizeButtonState() {
        if (stage.isMaximized()) {
            maximizeButton.getStyleClass().remove("restore-button");
            maximizeButton.getStyleClass().add("restore-button");
        } else {
            maximizeButton.getStyleClass().remove("restore-button");
        }
    }

    // ==================== Public API ====================

    /**
     * Return the root node of the title bar
     */
    public VBox getRoot() {
        return this;
    }

    /**
     * Set the window icon
     */
    public void setWindowIcon(javafx.scene.image.Image icon) {
        windowIcon.setImage(icon);
    }

    /**
     * Set the window title
     */
    public void setWindowTitle(String title) {
        windowTitle.setText(title);
    }

    /**
     * Return the custom content area (HBox) for adding custom content
     */
    public HBox getCustomContentArea() {
        return customContentArea;
    }

    /**
     * Set a custom context menu for right-click outside the icon
     */
    public void setCustomContextMenu(CustomContextMenuProvider contextMenu) {
        this.customContextMenu = contextMenu;
    }

    /**
     * Enable or disable window dragging
     */
    public void setDraggingEnabled(boolean enabled) {
        this.setOnMousePressed(enabled ? this::onMousePressed : null);
        this.setOnMouseDragged(enabled ? this::onMouseDragged : null);
    }

    /**
     * Enable or disable the minimize button
     */
    public void setMinimizeButtonVisible(boolean visible) {
        minimizeButton.setVisible(visible);
        minimizeButton.setManaged(visible);
    }

    /**
     * Enable or disable the maximize button
     */
    public void setMaximizeButtonVisible(boolean visible) {
        maximizeButton.setVisible(visible);
        maximizeButton.setManaged(visible);
    }

    /**
     * Enable or disable the close button
     */
    public void setCloseButtonVisible(boolean visible) {
        closeButton.setVisible(visible);
        closeButton.setManaged(visible);
    }

    /**
     * Set all window control buttons visible/invisible
     */
    public void setWindowControlsVisible(boolean visible) {
        windowControls.setVisible(visible);
        windowControls.setManaged(visible);
    }
}

