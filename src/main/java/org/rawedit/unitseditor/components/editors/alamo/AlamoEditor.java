package org.rawedit.unitseditor.components.editors.alamo;

import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.SplitPane;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import org.rawedit.javafx.DialogBuilder;
import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.components.editor.GameFiles;
import org.rawedit.unitseditor.editor.Editor;
import org.rawedit.unitseditor.editor.EditorDestination;
import org.rawedit.unitseditor.notifications.ProgressNotification;
import org.rawedit.unitseditor.notifications.ProgressNotificationManager;
import org.rawedit.unitseditor.settings.Language;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.ResourceBundle;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * What the editors for models, particle systems and animations have in common: a large 3D view on the left, and on the
 * right a list of the elements of the file with the properties of the selected one below. It also loads and saves the
 * file, and keeps track of the edits.
 *
 * @param <T> the parsed file
 */
public abstract class AlamoEditor<T> extends StackPane implements Editor {

    private static final Logger log = Logger.getClientInstance();

    protected final ResourceBundle bundle = ResourceBundle.getBundle(
            "org/rawedit/unitseditor/bundle/editors/alamo_editors", Language.getLocale(),
            AlamoEditor.class.getClassLoader());

    protected final EditHistory history = new EditHistory();
    protected final AlamoViewport viewport = new AlamoViewport(bundle);
    protected final PropertyPane properties = new PropertyPane();

    /**
     * Holds the view and what an editor puts below it.
     */
    protected final VBox viewBox = new VBox(viewport);
    private final VBox elements = new VBox(4);

    private final List<Consumer<Boolean>> unsavedListeners = new ArrayList<>();
    private final Button undoButton;
    private final Button redoButton;
    private boolean wasDirty = false;

    private File file;
    private T content;
    /**
     * The file is backed up before it is overwritten for the first time.
     */
    private boolean backedUp = false;
    private boolean disposed = false;

    protected AlamoEditor() {
        undoButton = EditorButtons.button("undo", text("edit.undo"), history::undo);
        redoButton = EditorButtons.button("redo", text("edit.redo"), history::redo);
        viewport.addTools(undoButton, redoButton);
        VBox.setVgrow(viewport, Priority.ALWAYS);
        viewBox.setMinSize(0, 0);

        elements.setPadding(new Insets(8));
        elements.setMinHeight(80);
        SplitPane side = new SplitPane(elements, properties);
        side.setOrientation(Orientation.VERTICAL);
        side.setDividerPositions(0.35);
        side.getStyleClass().addAll("no-padding", "light");
        side.setMinWidth(320);
        side.setPrefWidth(360);

        SplitPane split = new SplitPane(viewBox, side);
        split.getStyleClass().add("no-padding");
        split.setDividerPositions(0.65);
        // Only the view grows with the window
        SplitPane.setResizableWithParent(side, false);
        setMinSize(0, 0);
        getChildren().add(split);

        history.setOnChanged(this::updateEditState);
        history.setOnReverted(this::onReverted);
        updateEditState();
        addEventFilter(KeyEvent.KEY_PRESSED, this::onKeyPressed);
    }

    // ---------------
    // For editors  --
    // ---------------

    /**
     * Reads the file. Runs in the background.
     */
    protected abstract T parse(File file, byte[] bytes) throws IOException;

    protected abstract byte[] write(T content);

    /**
     * Shows a file that was just loaded.
     */
    protected abstract void onLoaded(T content);

    @Override
    public boolean canUndo() {
        return history.canUndo();
    }

    @Override
    public boolean canRedo() {
        return history.canRedo();
    }

    @Override
    public void undo() {
        history.undo();
    }

    @Override
    public void redo() {
        history.redo();
    }

    /**
     * Shows all values again after an undo or redo.
     */
    protected abstract void onReverted();

    protected final T getContent() {
        return content;
    }

    protected final boolean isDisposed() {
        return disposed;
    }

    protected final String text(String key) {
        return bundle.getString(key);
    }

    /**
     * Sets the list of elements.
     *
     * @param tools buttons beside the title
     */
    protected final void setElements(String title, Node list, Node... tools) {
        Label label = new Label(title);
        label.getStyleClass().add("semibold");
        Region space = new Region();
        HBox.setHgrow(space, Priority.ALWAYS);
        HBox header = new HBox(2, label, space);
        header.setAlignment(Pos.CENTER_LEFT);
        header.setMinHeight(28);
        header.getChildren().addAll(tools);
        VBox.setVgrow(list, Priority.ALWAYS);
        elements.getChildren().setAll(header, list);
    }

    // ----------
    // Editing --
    // ----------

    private void onKeyPressed(KeyEvent event) {
        if (!event.isShortcutDown()) return;
        boolean undo = event.getCode() == KeyCode.Z && !event.isShiftDown();
        boolean redo = event.getCode() == KeyCode.Y || event.getCode() == KeyCode.Z && event.isShiftDown();
        if (!undo && !redo) return;
        // While something is being typed, the text field undoes that
        if (getScene().getFocusOwner() instanceof CommitField field && field.isEdited()) return;
        if (undo) {
            history.undo();
        } else {
            history.redo();
        }
        event.consume();
    }

    private void updateEditState() {
        undoButton.setDisable(!history.canUndo());
        redoButton.setDisable(!history.canRedo());
        if (wasDirty != history.isDirty()) {
            wasDirty = history.isDirty();
            unsavedListeners.forEach(listener -> listener.accept(wasDirty));
        }
    }

    protected final void showError(String message) {
        Alert alert = new DialogBuilder()
                .setAlertType(Alert.AlertType.ERROR)
                .setTitle(text("name"))
                .setContentText(message)
                .build();
        alert.show();
    }

    // -------------------
    // Editor Functions --
    // -------------------

    @Override
    public void loadFile(File file) {
        this.file = file;
        this.backedUp = false;
        viewport.showMessage(text("load.running").formatted(file.getName()));

        ProgressNotificationManager manager = ProgressNotificationManager.getInstance();
        String id = UUID.randomUUID().toString();
        ProgressNotification notification = manager.createNotification(id,
                text("load.running").formatted(file.getName()));
        notification.setIndeterminate(true);

        Thread thread = new Thread(() -> {
            T parsed = null;
            Exception error = null;
            try {
                parsed = parse(file, Files.readAllBytes(file.toPath()));
            } catch (IOException | RuntimeException e) {
                log.error(e);
                error = e;
            }
            T result = parsed;
            Exception reason = error;
            Platform.runLater(() -> {
                notification.setCompleted(true);
                manager.removeNotification(id);
                // The tab may be closed by now
                if (disposed) return;
                if (result == null) {
                    viewport.showMessage(text("load.failed").formatted(file.getName(), reason.getMessage()));
                    return;
                }
                viewport.showMessage(null);
                content = result;
                history.clear();
                onLoaded(result);
            });
        }, "Alamo loader");
        thread.setDaemon(true);
        thread.start();
    }

    @Override
    public void save() {
        commitField();
        if (content == null || !history.isDirty() || GameFiles.save(this)) return;
        writeTo(file);
    }

    @Override
    public void saveAs(File file) {
        if (content == null) return;
        File previous = this.file;
        if (writeTo(file) && !file.equals(previous)) {
            this.file = file;
            this.backedUp = false;
        }
    }

    /**
     * A value may still be in a text field that was not left yet.
     */
    private void commitField() {
        if (getScene() != null && getScene().getFocusOwner() instanceof CommitField field) field.commit();
    }

    private boolean writeTo(File target) {
        commitField();
        try {
            AlamoFiles.write(target, write(content), !backedUp || !target.equals(file));
            if (target.equals(file)) backedUp = true;
            history.markSaved();
            return true;
        } catch (IOException | RuntimeException e) {
            log.error(e);
            showError(text("save.failed").formatted(target.getName(), e.getMessage()));
            return false;
        }
    }

    @Override
    public Node getNode() {
        return this;
    }

    @Override
    public boolean hasUnsavedChanges() {
        return history.isDirty();
    }

    @Override
    public File getCurrentFile() {
        return file;
    }

    @Override
    public void dispose() {
        disposed = true;
        viewport.dispose();
        properties.clear();
        content = null;
    }

    @Override
    public void gotoDestination(EditorDestination<?> destination) {
        // There is no line to go to
    }

    @Override
    public void addOnUnsavedChangesListener(Consumer<Boolean> listener) {
        unsavedListeners.add(listener);
    }
}
