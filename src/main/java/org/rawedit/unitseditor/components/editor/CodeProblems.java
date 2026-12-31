package org.rawedit.unitseditor.components.editor;

import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.input.KeyCode;
import javafx.stage.Popup;
import org.fxmisc.richtext.CodeArea;
import org.rawedit.unitseditor.docs.TagValidator.Finding;
import org.rawedit.unitseditor.docs.TagValidator.Severity;

import java.util.List;
import java.util.ResourceBundle;
import java.util.function.IntPredicate;

/**
 * The number of problems of an XML file for the status bar. A click lists them, a click on one goes to its place.
 */
public final class CodeProblems {

    private static final int ROW_HEIGHT = 28;

    private final CodeArea area;
    private final ResourceBundle texts;
    private final Button button = new Button();
    private final ListView<Finding> list = new ListView<>();
    private final Popup popup = new Popup();
    /** Shows a place elsewhere than in the text, or returns false. */
    private IntPredicate onOpen = offset -> false;

    public CodeProblems(CodeArea area, ResourceBundle texts) {
        this.area = area;
        this.texts = texts;
        button.getStyleClass().addAll("status-button");
        button.setFocusTraversable(false);
        button.setOnAction(e -> toggle());
        list.getStyleClass().add("problem-list");
        list.setFixedCellSize(ROW_HEIGHT);
        list.setPrefWidth(620);
        list.setCellFactory(view -> new ListCell<>() {
            @Override
            protected void updateItem(Finding finding, boolean empty) {
                super.updateItem(finding, empty);
                setText(empty || finding == null ? null : "%d: %s".formatted(lineOf(finding), finding.message(texts)));
            }
        });
        list.setOnMouseClicked(e -> open());
        list.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ENTER) open();
        });
        popup.setAutoHide(true);
        popup.getContent().add(list);
        show(List.of());
    }

    public void setOnOpen(IntPredicate onOpen) {
        this.onOpen = onOpen;
    }

    public Node node() {
        return button;
    }

    public void show(List<Finding> findings) {
        list.getItems().setAll(findings);
        boolean errors = findings.stream().anyMatch(f -> f.severity() == Severity.ERROR);
        boolean warnings = findings.stream().anyMatch(f -> f.severity() == Severity.WARNING);
        button.setText(findings.isEmpty() ? texts.getString("problems.none")
                : texts.getString("problems.count").formatted(findings.size()));
        button.getStyleClass().removeAll("status-error", "status-warning", "status-ok");
        button.getStyleClass().add(errors ? "status-error" : warnings ? "status-warning" : "status-ok");
        button.setMouseTransparent(findings.isEmpty());
        if (findings.isEmpty()) popup.hide();
    }

    private int lineOf(Finding finding) {
        return area.offsetToPosition(Math.clamp(finding.offset(), 0, area.getLength()),
                org.fxmisc.richtext.model.TwoDimensional.Bias.Forward).getMajor() + 1;
    }

    private void toggle() {
        if (popup.isShowing()) {
            popup.hide();
            return;
        }
        double height = Math.min(list.getItems().size(), 12) * ROW_HEIGHT + 12;
        list.setPrefHeight(height);
        list.getStylesheets().setAll(button.getScene().getRoot().getStylesheets());
        list.getStylesheets().addAll(button.getScene().getStylesheets());
        var place = button.localToScreen(0, 0);
        popup.show(button, place.getX(), place.getY() - height - 6);
        list.requestFocus();
    }

    private void open() {
        Finding finding = list.getSelectionModel().getSelectedItem();
        if (finding == null || finding.offset() < 0) return;
        popup.hide();
        if (onOpen.test(finding.offset())) return;
        int start = Math.clamp(finding.offset(), 0, area.getLength());
        area.selectRange(start, Math.clamp(start + finding.length(), start, area.getLength()));
        area.showParagraphAtCenter(area.getCurrentParagraph());
        area.requestFocus();
    }

    public void dispose() {
        popup.hide();
    }
}
