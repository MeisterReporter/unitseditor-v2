package org.rawedit.unitseditor.components.editors.form;

import javafx.application.Platform;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.VBox;
import javafx.stage.Popup;
import org.rawedit.javafx.FXMLUtils;
import org.rawedit.unitseditor.docs.DocEntry;
import org.rawedit.unitseditor.util.FXUtil;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.ResourceBundle;
import java.util.function.Consumer;

/**
 * The list of all tags that can be added at a place, searchable by their names and descriptions.
 */
final class AddTagPopup {

    private static final double WIDTH = 460;

    /** A tag to add. Without documentation it is what the user typed. */
    private record Choice(String tag, DocEntry doc) {
    }

    private final List<DocEntry> tags;
    private final ResourceBundle texts;
    private final Consumer<String> onChoice;
    private final TextField search = new TextField();
    private final ListView<Choice> list = new ListView<>();
    private Popup popup;

    /**
     * @param tags the documented tags, the most used first
     */
    AddTagPopup(List<DocEntry> tags, ResourceBundle texts, Consumer<String> onChoice) {
        this.tags = tags;
        this.texts = texts;
        this.onChoice = onChoice;
        search.setPromptText(texts.getString("add.search"));
        search.textProperty().addListener((obs, old, text) -> filter());
        search.addEventFilter(KeyEvent.KEY_PRESSED, this::handleKey);
        list.setPrefSize(WIDTH, 320);
        list.setFocusTraversable(false);
        list.setPlaceholder(new Label(texts.getString("add.none")));
        list.setCellFactory(view -> new Cell());
        filter();
    }

    void show(Node owner) {
        VBox content = new VBox(6, search, list);
        content.getStylesheets().add(FXMLUtils.loadCSS("/org/rawedit/unitseditor/assets/css/editors.css"));
        content.getStyleClass().add("add-tag");
        Bounds bounds = owner.localToScreen(owner.getBoundsInLocal());
        popup = FXUtil.showPopup(owner, bounds.getMaxX() - WIDTH - 18, bounds.getMaxY() + 4, content);
        Platform.runLater(search::requestFocus);
    }

    private void filter() {
        String typed = search.getText().trim();
        String wanted = key(typed);
        List<Choice> named = new ArrayList<>(), described = new ArrayList<>();
        for (DocEntry tag : tags) {
            if (key(tag.name()).contains(wanted)) named.add(new Choice(tag.name(), tag));
            else if (tag.text().toLowerCase(Locale.ROOT).contains(typed.toLowerCase(Locale.ROOT))) {
                described.add(new Choice(tag.name(), tag));
            }
        }
        named.addAll(described);
        // The game may know more than the documentation
        if (typed.matches("[A-Za-z_][\\w.-]*") && tags.stream().noneMatch(t -> t.name().equalsIgnoreCase(typed))) {
            named.add(new Choice(typed, null));
        }
        list.getItems().setAll(named);
        if (!named.isEmpty()) {
            list.getSelectionModel().selectFirst();
            list.scrollTo(0);
        }
    }

    /** Names are found whether they are written with spaces, underscores or none of them. */
    private static String key(String name) {
        return name.toLowerCase(Locale.ROOT).replaceAll("[\\s_]+", "");
    }

    private void handleKey(KeyEvent event) {
        int index = list.getSelectionModel().getSelectedIndex(), size = list.getItems().size();
        switch (event.getCode()) {
            case DOWN -> select(Math.min(size - 1, index + 1));
            case UP -> select(Math.max(0, index - 1));
            case ENTER -> choose(list.getSelectionModel().getSelectedItem());
            case ESCAPE -> popup.hide();
            default -> {
                return;
            }
        }
        event.consume();
    }

    private void select(int index) {
        list.getSelectionModel().select(index);
        list.scrollTo(Math.max(0, index - 3));
    }

    private void choose(Choice choice) {
        if (choice == null) return;
        popup.hide();
        onChoice.accept(choice.tag);
    }

    private final class Cell extends ListCell<Choice> {

        private final Label name = new Label();
        private final Label text = new Label();
        private final VBox box = new VBox(name, text);

        private Cell() {
            text.getStyleClass().add("muted");
            setPrefWidth(0);
            setOnMouseClicked(event -> choose(getItem()));
        }

        @Override
        protected void updateItem(Choice choice, boolean empty) {
            super.updateItem(choice, empty);
            if (empty || choice == null) {
                setGraphic(null);
                return;
            }
            name.setText(choice.doc == null ? texts.getString("add.unknown").formatted(choice.tag) : choice.tag);
            text.setText(choice.doc == null ? texts.getString("add.unknown_text")
                    : choice.doc.text().replaceAll("[*`]", "").replaceAll("\\s+", " "));
            setGraphic(box);
        }
    }
}
