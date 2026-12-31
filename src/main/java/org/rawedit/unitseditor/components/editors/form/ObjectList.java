package org.rawedit.unitseditor.components.editors.form;

import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.SelectionMode;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import org.rawedit.unitseditor.components.editors.common.EditorUi;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/**
 * A searchable list of objects.
 */
public final class ObjectList extends VBox {

    /**
     * An entry.
     *
     * @param detail  a second line, e.g. the type
     * @param warning whether the entry needs attention
     */
    public record Item(String name, String detail, int index, boolean warning) {
    }

    private final TextField search = new TextField();
    private final Label count = new Label();
    private final ListView<Item> list = new ListView<>();
    private List<Item> items = List.of();
    private Consumer<List<Item>> onSelected = selected -> {
    };
    private boolean updating;

    public ObjectList(String searchPrompt, boolean multiple) {
        getStyleClass().add("object-list");
        search.setPromptText(searchPrompt);
        search.getStyleClass().add("search-field");
        search.textProperty().addListener((obs, old, text) -> filter());
        count.getStyleClass().add("form-note");
        count.setMinWidth(USE_PREF_SIZE);
        HBox.setHgrow(search, Priority.ALWAYS);
        HBox bar = new HBox(8, search, count);
        bar.setAlignment(Pos.CENTER_LEFT);
        bar.getStyleClass().add("form-bar");
        if (multiple) list.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);
        list.setCellFactory(view -> new Cell());
        list.getSelectionModel().getSelectedItems().addListener((javafx.collections.ListChangeListener<Item>) change -> {
            if (!updating) onSelected.accept(selected());
        });
        VBox.setVgrow(list, Priority.ALWAYS);
        getChildren().addAll(bar, list);
    }

    public void setOnSelected(Consumer<List<Item>> onSelected) {
        this.onSelected = onSelected;
    }

    public void setPrompt(String prompt) {
        search.setPromptText(prompt);
    }

    public ListView<Item> view() {
        return list;
    }

    public List<Item> items() {
        return items;
    }

    public List<Item> selected() {
        // The list of the view contains null while it changes
        return list.getSelectionModel().getSelectedItems().stream().filter(i -> i != null).toList();
    }

    /** Shows other entries. The ones that are selected stay selected by their place or name. */
    public void show(List<Item> items) {
        if (items.equals(this.items)) return;
        this.items = List.copyOf(items);
        filter();
    }

    private void filter() {
        List<Item> selected = selected();
        String wanted = search.getText().trim().toLowerCase(Locale.ROOT);
        List<Item> shown = items.stream().filter(i -> i.name.toLowerCase(Locale.ROOT).contains(wanted)
                || i.detail.toLowerCase(Locale.ROOT).contains(wanted)).toList();
        count.setText(shown.size() == items.size() ? String.valueOf(items.size())
                : shown.size() + " / " + items.size());
        updating = true;
        list.getItems().setAll(shown);
        select(selected.stream().map(Item::index).toList());
        updating = false;
    }

    /** Selects entries by their index without telling the listener. */
    public void select(List<Integer> indices) {
        boolean before = updating;
        updating = true;
        List<Integer> places = new ArrayList<>();
        for (int i = 0; i < list.getItems().size(); i++) {
            if (indices.contains(list.getItems().get(i).index)) places.add(i);
        }
        if (!places.equals(list.getSelectionModel().getSelectedIndices())) {
            list.getSelectionModel().clearSelection();
            places.forEach(list.getSelectionModel()::select);
        }
        updating = before;
    }

    private final class Cell extends ListCell<Item> {

        private final Label name = new Label();
        private final Label detail = new Label();
        private final VBox texts = new VBox(name, detail);
        private final HBox box = new HBox(6, texts);

        private Cell() {
            detail.getStyleClass().add("muted");
            HBox.setHgrow(texts, Priority.ALWAYS);
            texts.setMinWidth(0);
            box.setAlignment(Pos.CENTER_LEFT);
            setPrefWidth(0);
            // Long names take several lines
            name.setWrapText(true);
            name.maxWidthProperty().bind(list.widthProperty().subtract(44));
            name.prefWidthProperty().bind(name.maxWidthProperty());
        }

        @Override
        protected void updateItem(Item item, boolean empty) {
            super.updateItem(item, empty);
            if (empty || item == null) {
                setGraphic(null);
                setTooltip(null);
                return;
            }
            name.setText(item.name);
            detail.setText(item.detail);
            EditorUi.setShown(detail, !item.detail.isEmpty());
            name.getStyleClass().remove("warning");
            if (item.warning) name.getStyleClass().add("warning");
            setTooltip(new Tooltip(item.name));
            setGraphic(box);
        }
    }
}
