package org.rawedit.unitseditor.components.editors;

import javafx.application.Platform;
import javafx.geometry.Side;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.CheckMenuItem;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.TextInputDialog;
import javafx.scene.control.ToggleButton;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import org.fxmisc.flowless.VirtualizedScrollPane;
import org.fxmisc.richtext.CodeArea;
import org.fxmisc.richtext.LineNumberFactory;
import org.fxmisc.richtext.model.StyleSpans;
import org.fxmisc.richtext.model.StyleSpansBuilder;
import org.jetbrains.annotations.Nullable;
import org.rawedit.javafx.DialogBuilder;
import org.rawedit.javafx.FXMLUtils;
import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.components.editor.GameFiles;
import org.rawedit.unitseditor.components.editors.common.EditorUi;
import org.rawedit.unitseditor.components.editors.common.FindBar;
import org.rawedit.unitseditor.components.editors.common.HexView;
import org.rawedit.unitseditor.components.editors.common.TextContent;
import org.rawedit.unitseditor.editor.Editor;
import org.rawedit.unitseditor.editor.EditorDestination;
import org.rawedit.unitseditor.settings.Language;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.ResourceBundle;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Editor for text files. Encoding, byte order mark and line endings of a file are kept.
 * <p>
 * Subclasses colour the text through {@link #highlight(String)}.
 */
public class TextEditor extends BorderPane implements Editor {

    protected static final Logger log = Logger.getClientInstance();

    private static final String CSS = "/org/rawedit/unitseditor/assets/css/editors.css";
    /** Longer texts are not coloured. */
    private static final int MAXIMUM_HIGHLIGHTED = 3_000_000;

    protected final CodeArea codeArea = new CodeArea();
    protected final ResourceBundle bundle;
    private final HBox toolbar = new HBox();
    private final FindBar findBar;
    private final Button saveButton;
    private final Button undoButton;
    private final Button redoButton;

    private final Label statusLabel = statusItem();
    private final Label positionLabel = statusItem();
    private final Label endingLabel = statusItem();
    private final Label encodingLabel = statusItem();

    private final List<Consumer<Boolean>> unsavedChangesListeners = new ArrayList<>();
    private final ExecutorService executor = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "Text editor");
        thread.setDaemon(true);
        return thread;
    });

    private File file;
    private TextContent content;
    private EditorDestination<?> pendingDestination;
    private StyleSpans<Collection<String>> syntax;
    private boolean loading = false;
    private boolean dirty = false;
    /** The encoding or the line endings were changed. */
    private boolean formatChanged = false;

    public TextEditor() {
        bundle = ResourceBundle.getBundle("org/rawedit/unitseditor/bundle/editors/asset_editors",
                Language.getLocale(), TextEditor.class.getClassLoader());
        getStyleClass().add("asset-editor");
        getStylesheets().add(FXMLUtils.loadCSS(CSS));
        codeArea.setParagraphGraphicFactory(LineNumberFactory.get(codeArea));
        codeArea.setStyle("-fx-font-family: \"%s\";".formatted(HexView.monospacedFamily()));
        codeArea.setEditable(false);
        findBar = new FindBar(codeArea, bundle, this::applyStyles);

        toolbar.getStyleClass().add("editor-toolbar");
        saveButton = EditorUi.iconButton("save", bundle.getString("common.save"), this::save);
        undoButton = EditorUi.iconButton("editor/undo", bundle.getString("common.undo"), codeArea::undo);
        redoButton = EditorUi.iconButton("editor/redo", bundle.getString("common.redo"), codeArea::redo);
        ToggleButton wrap = EditorUi.iconToggle("wrap_text", bundle.getString("text.wrap"));
        wrap.selectedProperty().addListener((obs, old, value) -> codeArea.setWrapText(value));
        toolbar.getChildren().addAll(saveButton, undoButton, redoButton, EditorUi.separator(),
                EditorUi.iconButton("search", bundle.getString("find.open"), () -> findBar.open(true)),
                EditorUi.iconButton("editor/line", bundle.getString("text.go_to_line"), this::askForLine),
                wrap);
        setTop(toolbar);
        BorderPane center = new BorderPane(new VirtualizedScrollPane<>(codeArea));
        center.setTop(findBar);
        setCenter(center);

        codeArea.getUndoManager().atMarkedPositionProperty().addListener((obs, old, value) -> updateDirty());
        codeArea.undoAvailableProperty().addListener((obs, old, value) -> updateButtons());
        codeArea.redoAvailableProperty().addListener((obs, old, value) -> updateButtons());
        codeArea.multiPlainChanges().successionEnds(Duration.ofMillis(200)).subscribe(changes -> updateSyntax());
        codeArea.caretPositionProperty().addListener((obs, old, value) -> updatePosition());
        codeArea.selectionProperty().addListener((obs, old, value) -> updatePosition());
        codeArea.addEventFilter(KeyEvent.KEY_PRESSED, this::keepIndentation);
        addEventFilter(KeyEvent.KEY_PRESSED, this::handleShortcut);

        makeMenu(encodingLabel, () -> {
            List<CheckMenuItem> items = new ArrayList<>();
            for (TextContent.Encoding encoding : TextContent.Encoding.values()) {
                CheckMenuItem item = new CheckMenuItem(encoding.label());
                item.setSelected(content.encoding() == encoding);
                item.setDisable(!encoding.canEncode(codeArea.getText()));
                item.setOnAction(event -> changeFormat(() -> content.setEncoding(encoding)));
                items.add(item);
            }
            return items;
        });
        makeMenu(endingLabel, () -> {
            List<CheckMenuItem> items = new ArrayList<>();
            for (TextContent.LineEnding ending : TextContent.LineEnding.values()) {
                CheckMenuItem item = new CheckMenuItem(ending.name());
                item.setSelected(!content.isMixed() && content.lineEnding() == ending);
                item.setOnAction(event -> changeFormat(() -> content.setLineEnding(ending)));
                items.add(item);
            }
            return items;
        });
        updateButtons();
    }

    private static Label statusItem() {
        Label label = new Label();
        label.getStyleClass().add("small");
        return label;
    }

    private void makeMenu(Label label, Supplier<List<CheckMenuItem>> items) {
        label.setCursor(Cursor.HAND);
        label.setOnMouseClicked(event -> {
            if (content != null) {
                ContextMenu menu = new ContextMenu();
                menu.getItems().addAll(items.get());
                menu.show(label, Side.TOP, 0, 0);
            }
        });
    }

    private void changeFormat(Runnable change) {
        change.run();
        formatChanged = true;
        updateFormat();
        updateDirty();
    }

    // ---------------
    // Highlighting --
    // ---------------

    /**
     * Computes the styles of the text. Runs in the background; null leaves the text plain.
     */
    protected @Nullable StyleSpans<Collection<String>> highlight(String text) {
        return null;
    }

    private void updateSyntax() {
        String text = codeArea.getText();
        if (text.length() > MAXIMUM_HIGHLIGHTED) {
            return;
        }
        try {
            executor.submit(() -> {
                StyleSpans<Collection<String>> styles;
                try {
                    styles = highlight(text);
                } catch (RuntimeException | StackOverflowError e) {
                    log.error("Highlighting failed: " + e);
                    return;
                }
                if (styles != null) {
                    Platform.runLater(() -> {
                        // Another run follows if the text was changed meanwhile
                        if (codeArea.getLength() == styles.length()) {
                            syntax = styles;
                            applyStyles();
                        }
                    });
                }
            });
        } catch (RejectedExecutionException e) {
            // The editor was closed
        }
    }

    /**
     * Applies the colours and marks the search results.
     */
    private void applyStyles() {
        int length = codeArea.getLength();
        if (length == 0) {
            return;
        }
        boolean hasSyntax = syntax != null && syntax.length() == length;
        if (syntax != null && !hasSyntax) {
            // The colours are updated in a moment, together with the search results
            return;
        }
        StyleSpansBuilder<Collection<String>> builder = new StyleSpansBuilder<>();
        int position = 0;
        int index = 0;
        for (FindBar.Match match : findBar.getMatches()) {
            builder.add(List.of(), match.start() - position);
            builder.add(List.of(index == findBar.getCurrent() ? "found-current" : "found"),
                    match.end() - match.start());
            position = match.end();
            index++;
        }
        builder.add(List.of(), length - position);
        StyleSpans<Collection<String>> found = builder.create();
        codeArea.setStyleSpans(0, !hasSyntax ? found : syntax.overlay(found, (first, second) -> {
            if (second.isEmpty()) return first;
            if (first.isEmpty()) return second;
            List<String> both = new ArrayList<>(first);
            both.addAll(second);
            return both;
        }));
    }

    // -----------
    // Keyboard --
    // -----------

    private void handleShortcut(KeyEvent event) {
        if (event.getCode() == KeyCode.F3) {
            findBar.move(event.isShiftDown() ? -1 : 1);
        } else if (event.isShortcutDown() && event.getCode() == KeyCode.F) {
            findBar.open(false);
        } else if (event.isShortcutDown() && (event.getCode() == KeyCode.H || event.getCode() == KeyCode.R)) {
            findBar.open(true);
        } else if (event.isShortcutDown() && (event.getCode() == KeyCode.G || event.getCode() == KeyCode.L)) {
            askForLine();
        } else {
            return;
        }
        event.consume();
    }

    /**
     * A new line starts below the text of the current one.
     */
    private void keepIndentation(KeyEvent event) {
        if (event.getCode() != KeyCode.ENTER || event.isShortcutDown() || event.isAltDown()
                || !codeArea.isEditable()) {
            return;
        }
        String line = codeArea.getParagraph(codeArea.getCurrentParagraph()).getText();
        int limit = Math.min(codeArea.getCaretColumn(), line.length());
        int indentation = 0;
        while (indentation < limit && (line.charAt(indentation) == ' ' || line.charAt(indentation) == '\t')) {
            indentation++;
        }
        if (indentation > 0) {
            codeArea.replaceSelection("\n" + line.substring(0, indentation));
            codeArea.requestFollowCaret();
            event.consume();
        }
    }

    private void askForLine() {
        TextInputDialog dialog = new TextInputDialog(String.valueOf(codeArea.getCurrentParagraph() + 1));
        dialog.initOwner(getScene().getWindow());
        dialog.setTitle(bundle.getString("text.go_to_line"));
        dialog.setHeaderText(null);
        dialog.setGraphic(null);
        dialog.setContentText(bundle.getString("text.line").formatted(codeArea.getParagraphs().size()));
        dialog.getDialogPane().getStylesheets().addAll(getScene().getStylesheets());
        dialog.showAndWait().ifPresent(input -> {
            String[] parts = input.trim().split("[:, ]+");
            try {
                goTo(Integer.parseInt(parts[0]), parts.length > 1 ? Integer.parseInt(parts[1]) - 1 : 0);
            } catch (NumberFormatException e) {
                statusLabel.setText(bundle.getString("common.invalid_number").formatted(input));
            }
        });
    }

    /**
     * Moves the caret; places outside the text are limited to it.
     *
     * @param line   the line, starting with 1
     * @param column the column, starting with 0
     */
    private void goTo(int line, int column) {
        int paragraph = Math.max(0, Math.min(line - 1, codeArea.getParagraphs().size() - 1));
        codeArea.moveTo(paragraph, Math.max(0, Math.min(column, codeArea.getParagraphLength(paragraph))));
        // After the layout, the visible lines are unknown before
        Platform.runLater(() -> {
            codeArea.showParagraphAtCenter(paragraph);
            codeArea.requestFocus();
        });
    }

    // -------------
    // Status     --
    // -------------

    private void updatePosition() {
        int selected = codeArea.getSelection().getLength();
        String position = "%d:%d".formatted(codeArea.getCurrentParagraph() + 1, codeArea.getCaretColumn() + 1);
        positionLabel.setText(selected == 0 ? position
                : position + " (" + bundle.getString("text.selected").formatted(selected) + ")");
    }

    private void updateFormat() {
        encodingLabel.setText(content.encoding().label());
        endingLabel.setText(content.isMixed() ? bundle.getString("text.mixed") : content.lineEnding().name());
    }

    private void updateButtons() {
        saveButton.setDisable(!dirty || file == null);
        undoButton.setDisable(!codeArea.isUndoAvailable());
        redoButton.setDisable(!codeArea.isRedoAvailable());
    }

    private void updateDirty() {
        if (loading) {
            return;
        }
        boolean changed = content != null && (formatChanged || !codeArea.getUndoManager().isAtMarkedPosition());
        if (dirty != changed) {
            dirty = changed;
            unsavedChangesListeners.forEach(listener -> listener.accept(changed));
        }
        updateButtons();
    }

    // ---------
    // Editor --
    // ---------

    @Override
    public void loadFile(File file) {
        this.file = file;
        loadInBackground(() -> Files.readAllBytes(file.toPath()), file.getName());
    }

    /**
     * Shows content that is no file on disk, e.g. an entry of an archive.
     */
    public void loadContent(byte[] data, String fileName) {
        this.file = null;
        loadInBackground(() -> data, fileName);
    }

    private void loadInBackground(Callable<byte[]> source, String fileName) {
        executor.submit(() -> {
            try {
                TextContent loaded = TextContent.read(source.call());
                Platform.runLater(() -> show(loaded));
            } catch (Exception e) {
                log.error("Failed to load file: " + fileName);
                log.error(e);
                Platform.runLater(() -> {
                    Label message = new Label(bundle.getString("common.load_failed").formatted(fileName));
                    message.getStyleClass().add("message-title");
                    setCenter(message);
                });
            }
        });
    }

    private void show(TextContent loaded) {
        loading = true;
        content = loaded;
        syntax = null;
        formatChanged = false;
        codeArea.replaceText(loaded.text());
        // The loaded text is the first state, it cannot be undone
        codeArea.getUndoManager().forgetHistory();
        codeArea.getUndoManager().mark();
        codeArea.setEditable(true);
        loading = false;
        updateFormat();
        updateDirty();
        goTo(1, 0);
        if (pendingDestination != null) {
            gotoDestination(pendingDestination);
            pendingDestination = null;
        }
    }

    @Override
    public void save() {
        if (file != null && content != null && dirty && !GameFiles.save(this)) {
            writeTo(file);
        }
    }

    @Override
    public void saveAs(File file) {
        if (file != null && content != null && writeTo(file)) {
            this.file = file;
            updateButtons();
        }
    }

    private boolean writeTo(File target) {
        String text = codeArea.getText();
        String message = bundle.getString("common.saved").formatted(target.getName());
        if (!content.encoding().canEncode(text)) {
            // Nothing may get lost, e.g. a Cyrillic letter in a Windows-1252 file
            message = bundle.getString("text.encoding_changed").formatted(content.encoding().label());
            content.setEncoding(TextContent.Encoding.UTF_8);
            updateFormat();
        }
        try {
            Files.write(target.toPath(), content.write(text));
        } catch (IOException e) {
            log.error("Failed to save file: " + target.getAbsolutePath());
            log.error(e);
            if (getScene() != null && getScene().getWindow() != null) {
                new DialogBuilder().setAlertType(Alert.AlertType.ERROR).setTitle(bundle.getString("common.error"))
                        .setHeaderText(bundle.getString("common.error")).setContentText(String.valueOf(e.getMessage()))
                        .setOwner(getScene().getWindow()).build().show();
            }
            return false;
        }
        formatChanged = false;
        codeArea.getUndoManager().mark();
        updateDirty();
        statusLabel.setText(message);
        return true;
    }

    @Override
    public CodeArea codeArea() {
        return codeArea;
    }

    @Override
    public void find(boolean replace) {
        findBar.open(replace);
    }

    @Override
    public Node getNode() {
        return this;
    }

    @Override
    public Node[] bottomBarItems() {
        return new Node[]{statusLabel, positionLabel, endingLabel, encodingLabel};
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
        executor.shutdownNow();
        codeArea.dispose();
    }

    @Override
    public void gotoDestination(EditorDestination<?> destination) {
        if (content == null) {
            pendingDestination = destination;
        } else if (destination.is(Integer[].class)) {
            Integer[] position = (Integer[]) destination.get();
            if (position.length > 0) {
                goTo(position[0], position.length > 1 ? position[1] : 0);
            }
        }
    }

    @Override
    public void addOnUnsavedChangesListener(Consumer<Boolean> listener) {
        if (listener != null) {
            unsavedChangesListeners.add(listener);
        }
    }

    /**
     * The bar for finding and replacing.
     */
    public FindBar getFindBar() {
        return findBar;
    }
}
