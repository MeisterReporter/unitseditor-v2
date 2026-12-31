package org.rawedit.unitseditor.components.editors.common;

import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.SplitPane;
import javafx.scene.control.TextInputControl;
import javafx.scene.control.ToggleButton;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.util.Duration;
import org.jetbrains.annotations.Nullable;
import org.rawedit.javafx.DialogBuilder;
import org.rawedit.javafx.FXMLUtils;
import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.components.editor.GameFiles;
import org.rawedit.unitseditor.editor.Editor;
import org.rawedit.unitseditor.editor.EditorDestination;
import org.rawedit.unitseditor.settings.Language;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.ResourceBundle;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/**
 * Base of the editors for binary files. It provides the common layout - a slim toolbar on top, the content in the centre
 * and one side panel with titled sections -, loading and long edits in the background, undo and redo, the unsaved state
 * and saving.
 * <p>
 * An editor implements {@link #read} (runs in the background), {@link #show} and {@link #write}, and reports each change
 * with {@link #pushEdit}.
 *
 * @param <T> the parsed content of a file
 */
public abstract class AssetEditor<T> extends BorderPane implements Editor {

    protected static final Logger log = Logger.getClientInstance();

    private static final String CSS = "/org/rawedit/unitseditor/assets/css/editors.css";
    private static final int MAXIMUM_EDITS = 100;

    /**
     * A change that was already made and can be undone.
     */
    public interface Edit {

        void undo();

        void redo();

        /**
         * Memory in bytes that is kept only for this edit; the oldest edits are dropped when it gets too much.
         */
        default long memory() {
            return 0;
        }

        static Edit of(Runnable undo, Runnable redo) {
            return new Edit() {
                @Override
    public void undo() {
                    undo.run();
                }

                @Override
    public void redo() {
                    redo.run();
                }
            };
        }
    }

    protected final ResourceBundle bundle;
    /** Centre of the editor. */
    protected final StackPane content = new StackPane();
    /** Sections with details and actions on the right. */
    protected final VBox sidePanel = new VBox();
    protected final HBox toolbar = new HBox();

    private final SplitPane splitPane = new SplitPane();
    private final ScrollPane sideScroll = new ScrollPane(sidePanel);
    private final ToggleButton sidePanelToggle;
    private final Button saveButton;
    private final Button undoButton;
    private final Button redoButton;
    private final Label statusLabel = new Label();
    private final StackPane overlay = new StackPane();
    private final ProgressBar busyBar = new ProgressBar(ProgressBar.INDETERMINATE_PROGRESS);
    private double sidePanelWidth = 300;

    private final ExecutorService executor;
    private final BooleanProperty busy = new SimpleBooleanProperty(false);
    private int runningTasks = 0;
    private boolean disposed = false;
    /** Increased by every load: results of older background work are ignored. */
    private int generation = 0;

    private File file;
    private boolean loaded = false;
    private boolean dirty = false;
    private EditorDestination<?> pendingDestination;
    private final List<Consumer<Boolean>> unsavedListeners = new ArrayList<>();
    private Runnable onLoaded = () -> {
    };

    private final Deque<Edit> undoStack = new ArrayDeque<>();
    private final Deque<Edit> redoStack = new ArrayDeque<>();
    /** The newest edit contained in the saved file, null if there was none. */
    private Edit savedEdit;
    /** False if the saved state cannot be reached by undo any more. */
    private boolean savedReachable = true;

    /**
     * @param bundleName name of the resource bundle below {@code bundle/editors}
     * @param editable   whether the editor shows the buttons to save, undo and redo
     */
    protected AssetEditor(String bundleName, boolean editable) {
        bundle = ResourceBundle.getBundle(
                "org/rawedit/unitseditor/bundle/editors/" + bundleName, Language.getLocale(),
                AssetEditor.class.getClassLoader()
        );
        ResourceBundle common = bundleName.equals("asset_editors") ? bundle : ResourceBundle.getBundle(
                "org/rawedit/unitseditor/bundle/editors/asset_editors", Language.getLocale(),
                AssetEditor.class.getClassLoader()
        );
        executor = Executors.newSingleThreadExecutor(task -> {
            Thread thread = new Thread(task, getClass().getSimpleName());
            thread.setDaemon(true);
            return thread;
        });
        getStyleClass().add("asset-editor");
        getStylesheets().add(FXMLUtils.loadCSS(CSS));

        toolbar.getStyleClass().add("editor-toolbar");
        saveButton = EditorUi.iconButton("save", common.getString("common.save"), this::save);
        undoButton = EditorUi.iconButton("editor/undo", common.getString("common.undo"), this::undo);
        redoButton = EditorUi.iconButton("editor/redo", common.getString("common.redo"), this::redo);
        if (editable) {
            toolbar.getChildren().addAll(saveButton, undoButton, redoButton, EditorUi.separator());
        }
        sidePanelToggle = EditorUi.iconToggle("editor/side_panel", common.getString("common.side_panel"));
        sidePanelToggle.setSelected(true);
        sidePanelToggle.selectedProperty().addListener((obs, old, shown) -> updateSidePanel());

        sidePanel.getStyleClass().add("side-panel");
        sideScroll.getStyleClass().add("side-panel-scroll");
        sideScroll.setFitToWidth(true);
        sideScroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        sideScroll.setMinWidth(220);
        SplitPane.setResizableWithParent(sideScroll, false);
        content.setMinSize(0, 0);
        splitPane.getItems().add(content);
        splitPane.widthProperty().addListener((obs, old, width) -> {
            if (old.doubleValue() == 0 && width.doubleValue() > 0) {
                restoreDivider();
            }
        });

        busyBar.getStyleClass().addAll("small", "busy-bar");
        busyBar.setMaxWidth(Double.MAX_VALUE);
        busyBar.setVisible(false);
        StackPane.setAlignment(busyBar, Pos.TOP_CENTER);
        overlay.setVisible(false);
        overlay.setPickOnBounds(true);
        setCenter(new StackPane(splitPane, overlay, busyBar));
        setTop(toolbar);

        statusLabel.getStyleClass().add("small");
        busy.addListener((obs, old, value) -> updateButtons());
        addEventFilter(KeyEvent.KEY_PRESSED, this::handleShortcut);
        updateButtons();
    }

    /**
     * Completes the toolbar and shows the side panel; to be called at the end of the constructor of an editor.
     */
    protected void finishLayout() {
        if (sidePanel.getChildren().isEmpty()) {
            return;
        }
        toolbar.getChildren().addAll(EditorUi.spacer(), sidePanelToggle);
        updateSidePanel();
    }

    private void updateSidePanel() {
        boolean shown = splitPane.getItems().contains(sideScroll);
        if (sidePanelToggle.isSelected() && !shown) {
            splitPane.getItems().add(sideScroll);
            restoreDivider();
        } else if (!sidePanelToggle.isSelected() && shown) {
            sidePanelWidth = sideScroll.getWidth();
            splitPane.getItems().remove(sideScroll);
        }
    }

    private void restoreDivider() {
        if (splitPane.getItems().size() > 1 && splitPane.getWidth() > 0) {
            splitPane.setDividerPositions(1 - sidePanelWidth / splitPane.getWidth());
        }
    }

    /**
     * Width of the side panel at the start.
     */
    protected void setSidePanelWidth(double width) {
        sidePanelWidth = width;
    }

    protected String text(String key, Object... arguments) {
        String text = bundle.getString(key);
        return arguments.length == 0 ? text : text.formatted(arguments);
    }

    // ----------------------
    // Parts of an editor  --
    // ----------------------

    /**
     * Parses the content. Runs in the background and must not touch the user interface.
     */
    protected abstract T read(byte[] data, String fileName) throws Exception;

    /**
     * Reads a file, for formats that should not be in memory as a whole. Runs in the background like {@link #read}.
     */
    protected T readFile(File file) throws Exception {
        return read(Files.readAllBytes(file.toPath()), file.getName());
    }

    /**
     * Shows a loaded file.
     */
    protected abstract void show(T data);

    /**
     * The current content as file. Called on the FX thread, so it has to be fast.
     */
    protected abstract byte[] write() throws IOException;

    /**
     * Writes the content to a file; for formats that consist of several files.
     */
    protected void writeFiles(File target) throws IOException {
        Files.write(target.toPath(), write());
    }

    /**
     * Goes to a place in the file; called after loading has finished.
     */
    protected void navigate(EditorDestination<?> destination) {
    }

    /**
     * Frees resources when the editor closes.
     */
    protected void release() {
    }

    /**
     * Called after the content was written to a file.
     */
    protected void onSaved(File file) {
    }

    // -----------
    // Loading  --
    // -----------

    @Override
    public final void loadFile(File file) {
        this.file = file;
        load(() -> readFile(file), file.getName());
    }

    /**
     * Shows content that is no file on disk, e.g. an entry of an archive. It can be stored with
     * {@link #saveAs(File)} only.
     */
    public final void loadContent(byte[] data, String fileName) {
        this.file = null;
        load(() -> read(data, fileName), fileName);
    }

    private void load(Callable<T> source, String fileName) {
        int own = ++generation;
        loaded = false;
        clearEdits();
        PauseTransition delay = new PauseTransition(Duration.millis(150));
        delay.setOnFinished(event -> {
            if (own == generation && !loaded && !disposed) {
                ProgressIndicator indicator = new ProgressIndicator();
                indicator.setMaxSize(40, 40);
                showOverlay(indicator);
            }
        });
        delay.play();
        executor.submit(() -> {
            try {
                T data = source.call();
                Platform.runLater(() -> {
                    if (own != generation || disposed) return;
                    loaded = true;
                    overlay.setVisible(false);
                    splitPane.setVisible(true);
                    show(data);
                    updateButtons();
                    if (pendingDestination != null) {
                        navigate(pendingDestination);
                        pendingDestination = null;
                    }
                    onLoaded.run();
                });
            } catch (Exception | OutOfMemoryError e) {
                log.error("Failed to load file: " + fileName);
                log.error(e instanceof Exception exception ? exception : new Exception(e));
                Platform.runLater(() -> {
                    if (own != generation || disposed) return;
                    showMessage(common("common.load_failed").formatted(fileName), String.valueOf(e.getMessage()));
                    onLoaded.run();
                });
            }
        });
    }

    private String common(String key) {
        return bundle.containsKey(key) ? bundle.getString(key) : ResourceBundle.getBundle(
                "org/rawedit/unitseditor/bundle/editors/asset_editors", Language.getLocale(),
                AssetEditor.class.getClassLoader()
        ).getString(key);
    }

    private void showOverlay(Node node) {
        splitPane.setVisible(false);
        overlay.getChildren().setAll(node);
        overlay.setVisible(true);
    }

    /**
     * Replaces the content by a message.
     */
    protected void showMessage(String title, String message) {
        Label titleLabel = new Label(title);
        titleLabel.getStyleClass().add("message-title");
        Label messageLabel = new Label(message);
        messageLabel.getStyleClass().add("message-text");
        messageLabel.setWrapText(true);
        VBox box = new VBox(8, titleLabel, messageLabel);
        box.setAlignment(Pos.CENTER);
        box.setMaxWidth(500);
        showOverlay(box);
    }

    /**
     * Runs after a file was loaded or loading failed.
     */
    public void setOnLoaded(Runnable onLoaded) {
        this.onLoaded = onLoaded;
    }

    public boolean isLoaded() {
        return loaded;
    }

    // -------------------
    // Background work  --
    // -------------------

    /**
     * True while a file is edited in the background; controls that edit should be disabled then.
     */
    public BooleanProperty busyProperty() {
        return busy;
    }

    /**
     * Computes something in the background and passes the result on the FX thread. Errors are shown to the user.
     */
    protected <R> void runInBackground(Callable<R> work, Consumer<R> onResult) {
        int own = generation;
        setRunning(1);
        executor.submit(() -> {
            try {
                R result = work.call();
                Platform.runLater(() -> {
                    setRunning(-1);
                    if (own == generation && !disposed) {
                        onResult.accept(result);
                    }
                });
            } catch (Exception | OutOfMemoryError e) {
                Platform.runLater(() -> {
                    setRunning(-1);
                    if (!disposed) {
                        showError(e);
                    }
                });
            }
        });
    }

    /**
     * Like {@link #runInBackground}, but the editor stays usable meanwhile and errors are only logged; for checks.
     */
    protected <R> void runQuietly(Callable<R> work, Consumer<R> onResult) {
        int own = generation;
        if (disposed) {
            return;
        }
        executor.submit(() -> {
            try {
                R result = work.call();
                Platform.runLater(() -> {
                    if (own == generation && !disposed) {
                        onResult.accept(result);
                    }
                });
            } catch (Exception e) {
                log.error(e);
            }
        });
    }

    private void setRunning(int change) {
        runningTasks += change;
        busy.set(runningTasks > 0);
        busyBar.setVisible(runningTasks > 0);
    }

    protected void showError(Throwable error) {
        log.error(error instanceof Exception exception ? exception : new Exception(error));
        String message = error.getMessage() == null ? error.toString() : error.getMessage();
        setStatus(message);
        if (getScene() == null || getScene().getWindow() == null) {
            return;
        }
        new DialogBuilder().setAlertType(Alert.AlertType.ERROR).setTitle(common("common.error"))
                .setHeaderText(common("common.error")).setContentText(message)
                .setOwner(getScene().getWindow()).build().show();
    }

    // ----------------
    // Undo & Redo   --
    // ----------------

    /**
     * Records a change that was just made.
     */
    protected void pushEdit(Edit edit) {
        if (!redoStack.isEmpty()) {
            if (savedEdit != null && redoStack.contains(savedEdit)) {
                savedReachable = false;
            }
            redoStack.clear();
        }
        undoStack.push(edit);
        long memory = 0;
        int count = 0;
        for (Edit each : undoStack) {
            memory += each.memory();
            count++;
            // The newest edit can always be undone
            if (count > 1 && (count > MAXIMUM_EDITS || memory > maximumUndoMemory())) {
                while (undoStack.size() >= count) {
                    undoStack.removeLast();
                }
                // Without its edit the saved state cannot be reached by undo any more
                savedReachable &= savedEdit != null && undoStack.contains(savedEdit);
                break;
            }
        }
        updateDirty();
    }

    /**
     * Memory all edits together may use.
     */
    protected long maximumUndoMemory() {
        return Math.min(Runtime.getRuntime().maxMemory() / 4, 512L * 1024 * 1024);
    }

    @Override
    public boolean canUndo() {
        return !undoStack.isEmpty() && !busy.get();
    }

    @Override
    public boolean canRedo() {
        return !redoStack.isEmpty() && !busy.get();
    }

    public void undo() {
        if (canUndo()) {
            Edit edit = undoStack.pop();
            edit.undo();
            redoStack.push(edit);
            updateDirty();
        }
    }

    public void redo() {
        if (canRedo()) {
            Edit edit = redoStack.pop();
            edit.redo();
            undoStack.push(edit);
            updateDirty();
        }
    }

    /** Forgets all edits; the content counts as saved. */
    protected void clearEdits() {
        undoStack.clear();
        redoStack.clear();
        savedEdit = null;
        savedReachable = true;
        updateDirty();
    }

    private void updateDirty() {
        setDirty(!savedReachable || undoStack.peek() != savedEdit);
        updateButtons();
    }

    private void setDirty(boolean dirty) {
        if (this.dirty != dirty) {
            this.dirty = dirty;
            unsavedListeners.forEach(listener -> listener.accept(dirty));
        }
    }

    private void updateButtons() {
        undoButton.setDisable(!canUndo());
        redoButton.setDisable(!canRedo());
        saveButton.setDisable(!dirty || busy.get() || file == null);
    }

    /**
     * Handles undo and redo unless a text field has the focus, which has its own.
     */
    private void handleShortcut(KeyEvent event) {
        if (!event.isShortcutDown() || getScene() == null
                || getScene().getFocusOwner() instanceof TextInputControl) {
            return;
        }
        if (event.getCode() == KeyCode.Y || event.getCode() == KeyCode.Z && event.isShiftDown()) {
            redo();
            event.consume();
        } else if (event.getCode() == KeyCode.Z) {
            undo();
            event.consume();
        }
    }

    // ----------
    // Saving  --
    // ----------

    @Override
    public void save() {
        if (file != null && loaded && dirty && !GameFiles.save(this)) {
            writeTo(saveTarget(file));
        }
    }

    /**
     * Where a file is saved: normally the file itself, another one if its type cannot be written.
     */
    protected File saveTarget(File file) {
        return file;
    }

    @Override
    public void saveAs(File file) {
        if (file != null && loaded && writeTo(file)) {
            this.file = file;
            updateButtons();
        }
    }

    private boolean writeTo(File target) {
        try {
            writeFiles(target);
        } catch (IOException | RuntimeException e) {
            log.error("Failed to save file: " + target.getAbsolutePath());
            showError(e);
            return false;
        }
        savedEdit = undoStack.peek();
        savedReachable = true;
        updateDirty();
        setStatus(common("common.saved").formatted(target.getName()));
        onSaved(target);
        return true;
    }

    // ---------------
    // Files        --
    // ---------------

    private FileChooser fileChooser(String title, FileChooser.ExtensionFilter... filters) {
        FileChooser chooser = new FileChooser();
        chooser.setTitle(title);
        chooser.getExtensionFilters().addAll(filters);
        if (file != null && file.getAbsoluteFile().getParentFile().isDirectory()) {
            chooser.setInitialDirectory(file.getAbsoluteFile().getParentFile());
        }
        return chooser;
    }

    protected @Nullable File chooseOpenFile(String title, FileChooser.ExtensionFilter... filters) {
        return fileChooser(title, filters).showOpenDialog(getScene().getWindow());
    }

    /**
     * @param extension the extension (without dot) that is added if the user enters none
     */
    protected @Nullable File chooseSaveFile(String title, String name, String extension,
                                            FileChooser.ExtensionFilter... filters) {
        FileChooser chooser = fileChooser(title, filters);
        chooser.setInitialFileName(name + "." + extension);
        File target = chooser.showSaveDialog(getScene().getWindow());
        if (target != null && !target.getName().contains(".")) {
            target = new File(target.getParentFile(), target.getName() + "." + extension);
        }
        return target;
    }

    /**
     * An extension filter that accepts upper and lower case.
     */
    protected static FileChooser.ExtensionFilter filter(String description, String... extensions) {
        List<String> patterns = new ArrayList<>();
        for (String extension : extensions) {
            patterns.add("*." + extension.toLowerCase());
            patterns.add("*." + extension.toUpperCase());
        }
        return new FileChooser.ExtensionFilter(description, patterns);
    }

    /**
     * The name of the current file without extension.
     */
    protected String baseName() {
        String name = file == null ? "export" : file.getName();
        int dot = name.lastIndexOf('.');
        return dot > 0 ? name.substring(0, dot) : name;
    }

    // ---------
    // Editor --
    // ---------

    protected void setStatus(String status) {
        statusLabel.setText(status);
    }

    @Override
    public Node getNode() {
        return this;
    }

    @Override
    public Node[] bottomBarItems() {
        return new Node[]{statusLabel};
    }

    @Override
    public boolean hasUnsavedChanges() {
        return dirty;
    }

    @Override
    public File getCurrentFile() {
        return file;
    }

    @Override
    public void dispose() {
        disposed = true;
        generation++;
        executor.shutdownNow();
        undoStack.clear();
        redoStack.clear();
        release();
    }

    @Override
    public void gotoDestination(EditorDestination<?> destination) {
        if (loaded) {
            navigate(destination);
        } else {
            pendingDestination = destination;
        }
    }

    @Override
    public void addOnUnsavedChangesListener(Consumer<Boolean> listener) {
        if (listener != null) {
            unsavedListeners.add(listener);
        }
    }
}
