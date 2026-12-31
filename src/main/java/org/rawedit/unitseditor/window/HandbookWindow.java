package org.rawedit.unitseditor.window;

import javafx.fxml.FXML;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import org.rawedit.javafx.window.BaseWindow;
import org.rawedit.javafx.window.WindowBuilder;
import org.rawedit.unitseditor.components.HandbookView;
import org.rawedit.unitseditor.components.IslandsTitleBar;

import java.util.ResourceBundle;

/**
 * The handbook next to the main window, with room for the tree of chapters.
 */
public final class HandbookWindow extends BaseWindow {

    public static final String LAYOUT = "org/rawedit/unitseditor/window/handbook_window.fxml";
    public static final String BUNDLE = "org.rawedit.unitseditor.bundle.editors.docs";

    @FXML
    private VBox root;
    private HandbookView view;

    public static HandbookWindow open(String id) {
        HandbookWindow window = (HandbookWindow) new WindowBuilder().setLayoutFile(LAYOUT).setTitle("Units Editor")
                .setResourceBundle(BUNDLE).setCustomTitleBar(true).setMinHeight(480).setMinWidth(720).create();
        window.view.open(id);
        return window;
    }

    /** Shows a page if the window is still open. */
    boolean show(String id) {
        if (!stage.isShowing()) return false;
        view.open(id);
        stage.toFront();
        return true;
    }

    void close() {
        stage.close();
    }

    @Override
    public void windowOpened() {
        super.windowOpened();
        new IslandsTitleBar.Builder(root, stage).setTitle(ResourceBundle.getBundle(BUNDLE).getString("handbook.title"))
                .install();
        view = new HandbookView(null);
        VBox.setVgrow(view, Priority.ALWAYS);
        root.getChildren().add(view);
    }
}
