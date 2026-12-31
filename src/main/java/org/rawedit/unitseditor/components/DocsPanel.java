package org.rawedit.unitseditor.components;

import javafx.application.Platform;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.SplitPane;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import org.rawedit.javafx.FXMLUtils;
import org.rawedit.unitseditor.components.copilot.MarkdownView;
import org.rawedit.unitseditor.docs.DocEntry;
import org.rawedit.unitseditor.docs.DocsService;
import org.rawedit.unitseditor.settings.Language;

import java.util.ResourceBundle;

/**
 * Looks up XML tags, their values and Lua functions.
 */
public final class DocsPanel extends VBox {

    private static final int RESULTS = 60;

    private final TextField query = new TextField();
    private final ListView<DocEntry> results = new ListView<>();

    public DocsPanel() {
        ResourceBundle texts = ResourceBundle.getBundle("org/rawedit/unitseditor/bundle/components",
                Language.getLocale(), DocsPanel.class.getClassLoader());
        getStyleClass().add("docs-panel");
        getStylesheets().add(FXMLUtils.loadCSS("/org/rawedit/unitseditor/assets/css/copilot.css"));
        setMinWidth(280);
        Label title = new Label(texts.getString("docs.title"));
        title.getStyleClass().add("settings-label");
        query.setPromptText(texts.getString("docs.query"));
        Label empty = new Label(texts.getString("docs.empty"));
        empty.setWrapText(true);
        empty.getStyleClass().add("settings-hint");
        results.setPlaceholder(empty);
        results.setCellFactory(list -> new ListCell<>() {
            @Override
            protected void updateItem(DocEntry entry, boolean none) {
                super.updateItem(entry, none);
                if (none || entry == null) {
                    setGraphic(null);
                    return;
                }
                Label kind = new Label(entry.kind().label());
                kind.getStyleClass().add("settings-hint");
                setGraphic(new VBox(new Label(entry.name()), kind));
            }
        });
        MarkdownView text = new MarkdownView();
        ScrollPane page = new ScrollPane(text);
        page.setFitToWidth(true);
        page.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        page.getStyleClass().add("settings-content");
        SplitPane split = new SplitPane(results, page);
        split.setOrientation(javafx.geometry.Orientation.VERTICAL);
        split.setDividerPositions(0.35);
        split.getStyleClass().add("no-padding");
        VBox.setVgrow(split, Priority.ALWAYS);
        getChildren().addAll(title, query, split);

        query.textProperty().addListener((obs, old, value) -> search(value));
        query.setOnKeyPressed(e -> {
            if (e.getCode() != KeyCode.DOWN || results.getItems().isEmpty()) return;
            results.requestFocus();
            results.getSelectionModel().selectFirst();
        });
        results.getSelectionModel().selectedItemProperty().addListener((obs, old, entry) -> {
            if (entry == null) return;
            text.setMarkdown(DocsService.getInstance().toMarkdown(entry, null));
            page.setVvalue(0);
        });
    }

    /** Shows what is known about a word. */
    public void show(String word) {
        if (word != null && !word.isBlank()) query.setText(word.strip());
        Platform.runLater(() -> {
            query.requestFocus();
            query.selectAll();
        });
    }

    private void search(String text) {
        if (text.isBlank()) results.getItems().clear();
        else results.getItems().setAll(DocsService.getInstance().search(text.strip(), RESULTS));
        results.getSelectionModel().selectFirst();
    }
}
