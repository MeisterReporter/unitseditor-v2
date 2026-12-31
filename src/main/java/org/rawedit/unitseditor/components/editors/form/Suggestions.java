package org.rawedit.unitseditor.components.editors.form;

import javafx.application.Platform;
import javafx.geometry.Bounds;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.stage.Popup;
import org.rawedit.javafx.FXMLUtils;
import org.rawedit.unitseditor.components.editors.form.ProjectNames.Option;
import org.rawedit.unitseditor.util.FXUtil;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Suggestions below a text field while typing. The arrow keys select, Enter takes over, Escape closes.
 */
final class Suggestions {

    private static final int ROW_HEIGHT = 24, PADDING = 10;
    private static final int VISIBLE_ROWS = 9;
    private static final int MAXIMUM = 200;

    private final TextField field;
    private final Supplier<List<Option>> source;
    private final Consumer<String> onPick;
    private final ListView<Option> list = new ListView<>();
    /** Loaded when the field gets the focus, as the project may have changed since the last time. */
    private List<Option> options = List.of();
    private Popup popup;

    /**
     * @param source finds the options, called in the background
     * @param onPick called with the chosen one
     */
    Suggestions(TextField field, Supplier<List<Option>> source, Consumer<String> onPick) {
        this.field = field;
        this.source = source;
        this.onPick = onPick;
        // The popup does not know the style sheet of the editor
        list.getStylesheets().add(FXMLUtils.loadCSS("/org/rawedit/unitseditor/assets/css/editors.css"));
        list.getStyleClass().add("suggestions");
        list.setFocusTraversable(false);
        list.setFixedCellSize(ROW_HEIGHT);
        list.setCellFactory(view -> new Cell());
        field.focusedProperty().addListener((obs, old, focused) -> {
            if (focused) load(() -> {
            });
            else hide();
        });
        field.textProperty().addListener((obs, old, text) -> {
            // Only what is typed, not what the form shows
            if (field.isFocused()) Platform.runLater(() -> {
                if (field.isFocused() && !text.isBlank() && text.equals(field.getText())) show(false);
                else hide();
            });
        });
        field.addEventFilter(KeyEvent.KEY_PRESSED, this::handleKey);
    }

    private void load(Runnable then) {
        FormThread.run(source, found -> {
            options = found;
            then.run();
        });
    }

    /** Shows all options, or closes the list if it is open. */
    void toggle() {
        if (popup != null) {
            hide();
            return;
        }
        field.requestFocus();
        load(() -> show(true));
    }

    private void show(boolean all) {
        String wanted = all ? "" : field.getText().trim().toLowerCase(Locale.ROOT);
        List<Option> starting = new ArrayList<>(), containing = new ArrayList<>(), described = new ArrayList<>();
        for (Option option : options) {
            String name = option.name().toLowerCase(Locale.ROOT);
            if (name.startsWith(wanted)) starting.add(option);
            else if (name.contains(wanted)) containing.add(option);
            else if (option.detail().toLowerCase(Locale.ROOT).contains(wanted)) described.add(option);
        }
        starting.addAll(containing);
        starting.addAll(described);
        Bounds bounds = field.localToScreen(field.getBoundsInLocal());
        boolean finished = !all && starting.size() == 1 && starting.getFirst().name().equals(field.getText());
        if (starting.isEmpty() || finished || bounds == null) {
            hide();
            return;
        }
        list.getItems().setAll(starting.size() > MAXIMUM ? starting.subList(0, MAXIMUM) : starting);
        double height = Math.min(VISIBLE_ROWS, starting.size()) * ROW_HEIGHT + PADDING;
        list.setMinHeight(height);
        list.setPrefHeight(height);
        list.setPrefWidth(Math.max(bounds.getWidth(), 340));
        list.getSelectionModel().clearSelection();
        list.scrollTo(0);
        if (popup != null) {
            popup.sizeToScene();
            return;
        }
        Popup shown = FXUtil.showPopup(field, bounds.getMinX(), bounds.getMaxY() + 2, list);
        popup = shown;
        shown.setHideOnEscape(false);
        shown.setOnHidden(event -> {
            shown.getContent().clear();
            if (popup == shown) popup = null;
        });
    }

    void hide() {
        if (popup != null) popup.hide();
        popup = null;
    }

    private void handleKey(KeyEvent event) {
        if (popup == null) {
            if (event.getCode() != KeyCode.DOWN && !(event.getCode() == KeyCode.SPACE && event.isControlDown())) return;
            load(() -> show(field.getText().isBlank()));
            event.consume();
            return;
        }
        int index = list.getSelectionModel().getSelectedIndex(), size = list.getItems().size();
        switch (event.getCode()) {
            case ESCAPE -> hide();
            case DOWN -> select((index + 1) % size);
            case UP -> select(index <= 0 ? size - 1 : index - 1);
            case PAGE_DOWN -> select(Math.min(size - 1, index + VISIBLE_ROWS));
            case PAGE_UP -> select(Math.max(0, index - VISIBLE_ROWS));
            case ENTER -> {
                if (index < 0) {
                    hide();
                    return;
                }
                pick(list.getItems().get(index));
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

    private void pick(Option option) {
        onPick.accept(option.name());
        hide();
        Platform.runLater(this::hide);
    }

    private final class Cell extends ListCell<Option> {

        private final Label name = new Label();
        private final Label detail = new Label();
        private final HBox box = new HBox(12, name, detail);

        private Cell() {
            name.setMinWidth(Region.USE_PREF_SIZE);
            HBox.setHgrow(detail, Priority.ALWAYS);
            detail.getStyleClass().add("muted");
            // As wide as the list, the detail is cut off
            setPrefWidth(0);
            setOnMousePressed(event -> {
                if (getItem() != null) pick(getItem());
            });
        }

        @Override
        protected void updateItem(Option option, boolean empty) {
            super.updateItem(option, empty);
            if (empty || option == null) {
                setGraphic(null);
                return;
            }
            name.setText(option.name());
            detail.setText(option.detail());
            setGraphic(box);
        }
    }
}
