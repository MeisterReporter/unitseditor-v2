package org.rawedit.unitseditor.docs.ui;

import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.geometry.Bounds;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Popup;
import org.fxmisc.richtext.CodeArea;
import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.Instance;
import org.rawedit.unitseditor.docs.core.AbstractDocumentationProvider;
import org.rawedit.unitseditor.docs.core.Completion;
import org.rawedit.unitseditor.settings.Language;
import org.rawedit.unitseditor.util.FXUtil;

import java.util.List;
import java.util.ResourceBundle;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Predicate;

/**
 * Suggestions while writing in a code area. They appear after certain characters and with Ctrl+Space. The arrow keys
 * select, Enter and Tab insert, Escape closes.
 * <p>
 * The code area keeps the focus. A list that opened by itself before anything was typed has no selection, so that Enter
 * still starts a new line.
 */
public final class CompletionPopup {

    private static final Logger log = Logger.getClientInstance();

    private static final double WIDTH = 460;
    private static final double ROW_HEIGHT = 24;
    private static final int VISIBLE_ROWS = 10;
    private static final int DOC_LENGTH = 400;

    /**
     * One thread for all editors. Only one of them is written in at a time.
     */
    private static final ExecutorService executor = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "completion");
        t.setDaemon(true);
        return t;
    });

    private final CodeArea codeArea;
    private final String language;
    private final ResourceBundle bundle = ResourceBundle.getBundle("org/rawedit/unitseditor/bundle/editors/docs",
            Language.getLocale(), getClass().getClassLoader());
    private final ListView<Completion> list = new ListView<>();
    private final Label documentation = new Label();
    private final VBox content = new VBox(4, list, documentation);
    private Popup popup;
    /**
     * Number of the latest request. Results of older ones are dropped.
     */
    private volatile int request = 0;
    /**
     * The request the visible suggestions belong to.
     */
    private int shownRequest = -1;
    /**
     * Position the suggestions were made for.
     */
    private int position = -1;

    /**
     * @param language  language of the documentation provider
     * @param automatic decides from the text up to the caret whether the suggestions open by themselves
     */
    public CompletionPopup(CodeArea codeArea, String language, Predicate<String> automatic) {
        this.codeArea = codeArea;
        this.language = language;

        list.setFocusTraversable(false);
        list.setPrefWidth(WIDTH);
        list.setFixedCellSize(ROW_HEIGHT);
        list.setCellFactory(v -> new Cell());
        list.getSelectionModel().selectedItemProperty().addListener((obs, old, item) -> showDocumentation(item));
        documentation.setWrapText(true);
        documentation.setMaxWidth(WIDTH);
        documentation.setMinHeight(Region.USE_PREF_SIZE);
        documentation.setStyle("-fx-text-fill: -color-text-primary; -fx-padding: 4px;");

        codeArea.addEventFilter(KeyEvent.KEY_PRESSED, this::handleKey);
        codeArea.plainTextChanges().subscribe(change -> {
            boolean typed = change.getInserted().length() == 1 || change.getInserted().isEmpty() && isShowing();
            // The caret moves after the text has changed
            Platform.runLater(() -> {
                if (!typed || !codeArea.isFocused()) {
                    hide();
                    return;
                }
                int caret = codeArea.getCaretPosition();
                String before = codeArea.getText(Math.max(0, caret - 100), caret);
                if (automatic.test(before)) open(false);
                else hide();
            });
        });
        codeArea.caretPositionProperty().addListener((obs, old, caret) -> Platform.runLater(() -> {
            if (isShowing() && codeArea.getCaretPosition() != position && request == shownRequest) hide();
        }));
        codeArea.focusedProperty().addListener((obs, old, focused) -> {
            if (!focused) hide();
        });
    }

    public boolean isShowing() {
        return popup != null;
    }

    /**
     * Looks for suggestions at the caret and shows them.
     *
     * @param explicit whether the user asked for them
     */
    public void open(boolean explicit) {
        AbstractDocumentationProvider provider = Instance.getDocsForLanguage(language);
        if (provider == null || !codeArea.isEditable()) return;
        int current = ++request;
        int caret = codeArea.getCaretPosition();
        String text = codeArea.getText();
        executor.execute(() -> {
            // Someone types faster than the suggestions are found
            if (current != request) return;
            List<Completion> found;
            try {
                found = provider.complete(text, caret);
            } catch (RuntimeException e) {
                log.error(e);
                found = List.of();
            }
            List<Completion> completions = found;
            Platform.runLater(() -> {
                if (current == request) show(completions, caret, explicit);
            });
        });
    }

    private void show(List<Completion> completions, int caret, boolean explicit) {
        boolean finished = completions.size() == 1 && completions.getFirst().label().equals(completions.getFirst()
                .insert()) && codeArea.getText(completions.getFirst().start(), completions.getFirst().end())
                .equals(completions.getFirst().label());
        Bounds bounds = codeArea.getCaretBounds().orElse(null);
        if (completions.isEmpty() || finished || bounds == null || codeArea.getCaretPosition() != caret) {
            hide();
            return;
        }
        position = caret;
        shownRequest = request;
        list.getItems().setAll(completions);
        double height = Math.min(VISIBLE_ROWS, completions.size()) * ROW_HEIGHT + 4;
        list.setMinHeight(height);
        list.setPrefHeight(height);
        list.scrollTo(0);
        boolean select = explicit || completions.getFirst().start() < caret;
        if (select) list.getSelectionModel().selectFirst();
        else list.getSelectionModel().clearSelection();
        showDocumentation(list.getSelectionModel().getSelectedItem());

        if (popup == null) {
            Popup shown = FXUtil.showPopup(codeArea, bounds.getMinX(), bounds.getMaxY() + 2, content);
            popup = shown;
            shown.setHideOnEscape(false);
            shown.setOnHidden(e -> {
                shown.getContent().clear();
                if (popup == shown) popup = null;
            });
        } else {
            popup.setX(bounds.getMinX());
            popup.setY(bounds.getMaxY() + 2);
            popup.sizeToScene();
        }
    }

    public void hide() {
        request++;
        if (popup != null) popup.hide();
        popup = null;
    }

    private void handleKey(KeyEvent event) {
        if (event.getCode() == KeyCode.SPACE && event.isControlDown()) {
            open(true);
            event.consume();
            return;
        }
        if (!isShowing()) return;
        int index = list.getSelectionModel().getSelectedIndex(), size = list.getItems().size();
        switch (event.getCode()) {
            case ESCAPE -> hide();
            case DOWN -> select((index + 1) % size);
            case UP -> select(index <= 0 ? size - 1 : index - 1);
            case PAGE_DOWN -> select(Math.min(size - 1, index + VISIBLE_ROWS));
            case PAGE_UP -> select(Math.max(0, index - VISIBLE_ROWS));
            case TAB -> insert(list.getItems().get(Math.max(0, index)));
            case ENTER -> {
                if (index < 0) {
                    hide();
                    return;
                }
                insert(list.getItems().get(index));
            }
            default -> {
                return;
            }
        }
        event.consume();
    }

    private void select(int index) {
        list.getSelectionModel().select(index);
        list.scrollTo(Math.max(0, index - VISIBLE_ROWS / 2));
    }

    private void insert(Completion completion) {
        // The text may have changed in the moment before new suggestions are there
        boolean current = codeArea.getCaretPosition() == position && request == shownRequest
                && completion.end() <= codeArea.getLength();
        hide();
        if (!current) return;
        codeArea.replaceText(completion.start(), completion.end(), completion.insert());
        codeArea.moveTo(completion.start() + completion.caret());
        // Behind the start tag come the values of the tag
        if (completion.caret() > 0 && completion.insert().charAt(completion.caret() - 1) == '>') {
            Platform.runLater(() -> open(false));
        }
    }

    private void showDocumentation(Completion completion) {
        String text = completion == null || completion.doc() == null ? "" : completion.doc().get();
        // A label shows no formatting
        text = text.replaceAll("(?s)```.*?```", "").replaceAll("[*`>]", "").replace("&lt;", "<")
                .replaceAll("\\n{2,}", "\n").strip();
        if (text.length() > DOC_LENGTH) text = text.substring(0, DOC_LENGTH).strip() + " ...";
        documentation.setText(text);
        documentation.setVisible(!text.isEmpty());
        documentation.setManaged(!text.isEmpty());
        if (popup != null) popup.sizeToScene();
    }

    private final class Cell extends ListCell<Completion> {

        private final Label name = new Label();
        private final Label detail = new Label();
        private final HBox box = new HBox(12, name, detail);

        private Cell() {
            HBox.setHgrow(name, Priority.ALWAYS);
            name.setMinWidth(Region.USE_PREF_SIZE);
            name.setMaxWidth(Double.MAX_VALUE);
            name.setStyle("-fx-text-fill: -color-text-primary;");
            // The muted color cannot be read on the selection
            detail.styleProperty().bind(Bindings.when(selectedProperty())
                    .then("-fx-text-fill: -color-text-primary;").otherwise("-fx-text-fill: -color-text-muted;"));
            setPrefWidth(0);
            setOnMouseClicked(e -> {
                if (getItem() != null) insert(getItem());
            });
        }

        @Override
        protected void updateItem(Completion item, boolean empty) {
            super.updateItem(item, empty);
            setText(null);
            if (empty || item == null) {
                setGraphic(null);
                return;
            }
            name.setText(item.label());
            detail.setText(item.special() ? bundle.getString("completion.eaw_advanced") : item.detail());
            setGraphic(box);
        }
    }
}
