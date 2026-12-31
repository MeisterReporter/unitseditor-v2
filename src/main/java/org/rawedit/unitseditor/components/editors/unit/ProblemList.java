package org.rawedit.unitseditor.components.editors.unit;

import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.VBox;

import java.util.List;
import java.util.function.Consumer;

/**
 * What is wrong with the unit and its hardpoints. A click goes to the place.
 */
public final class ProblemList extends ListView<UnitProblem> {

    private final Consumer<UnitProblem> onOpen;

    public ProblemList(String none, Consumer<UnitProblem> onOpen) {
        this.onOpen = onOpen;
        getStyleClass().add("unit-problems");
        setPlaceholder(new Label(none));
        setCellFactory(view -> new Cell());
        setOnKeyPressed(event -> {
            if (event.getCode() == KeyCode.ENTER) open();
        });
    }

    public void show(List<UnitProblem> problems) {
        if (!getItems().equals(problems)) getItems().setAll(problems);
    }

    private void open() {
        UnitProblem problem = getSelectionModel().getSelectedItem();
        if (problem != null) onOpen.accept(problem);
    }

    private final class Cell extends ListCell<UnitProblem> {

        private final Label object = new Label();
        private final Label message = new Label();
        private final VBox box = new VBox(object, message);

        private Cell() {
            object.getStyleClass().add("muted");
            message.setWrapText(true);
            message.maxWidthProperty().bind(ProblemList.this.widthProperty().subtract(40));
            message.prefWidthProperty().bind(message.maxWidthProperty());
            object.maxWidthProperty().bind(message.maxWidthProperty());
            setPrefWidth(0);
            setOnMouseClicked(event -> {
                if (!isEmpty()) open();
            });
        }

        @Override
        protected void updateItem(UnitProblem problem, boolean empty) {
            super.updateItem(problem, empty);
            if (empty || problem == null) {
                setGraphic(null);
                return;
            }
            object.setText(problem.object());
            message.setText(problem.message());
            setGraphic(box);
        }
    }
}
