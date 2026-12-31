package org.rawedit.unitseditor.components.editors.unit;

import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.VBox;
import javafx.stage.Window;
import org.rawedit.javafx.DialogBuilder;
import org.rawedit.unitseditor.components.editors.common.EditorUi;

import java.util.List;
import java.util.Optional;
import java.util.ResourceBundle;
import java.util.function.Predicate;

/**
 * The small dialogs for hardpoints.
 */
public final class HardpointDialogs {

    /** The tag to copy and the one that gets its value. */
    public record Copy(String from, String to) {
    }

    private HardpointDialogs() {
    }

    /** Asks for the name of a new hardpoint. */
    public static Optional<String> askName(Window owner, ResourceBundle texts, Predicate<String> exists) {
        TextField name = new TextField();
        Alert alert = dialog(owner, texts.getString("create.title"), texts.getString("create.header"),
                new VBox(name));
        Node ok = alert.getDialogPane().lookupButton(ButtonType.OK);
        ok.setDisable(true);
        name.textProperty().addListener((obs, old, text) -> ok.setDisable(text.isBlank() || exists.test(text.trim())));
        Platform.runLater(name::requestFocus);
        return alert.showAndWait().filter(b -> b == ButtonType.OK).map(b -> name.getText().trim());
    }

    /** Asks which tag is to be copied into which other one. */
    public static Optional<Copy> askCopy(Window owner, ResourceBundle texts, int hardpoints, List<String> tags) {
        ComboBox<String> from = new ComboBox<>(), to = new ComboBox<>();
        GridPane fields = EditorUi.fields();
        for (ComboBox<String> box : List.of(from, to)) {
            box.getItems().setAll(tags);
            box.setPrefWidth(280);
        }
        EditorUi.addField(fields, texts.getString("copy.from"), from);
        EditorUi.addField(fields, texts.getString("copy.to"), to);
        Alert alert = dialog(owner, texts.getString("copy.title"), texts.getString("copy.header").formatted(hardpoints),
                fields);
        Node ok = alert.getDialogPane().lookupButton(ButtonType.OK);
        ok.setDisable(true);
        Runnable check = () -> ok.setDisable(from.getValue() == null || to.getValue() == null
                || from.getValue().equals(to.getValue()));
        from.setOnAction(event -> check.run());
        to.setOnAction(event -> check.run());
        return alert.showAndWait().filter(b -> b == ButtonType.OK).map(b -> new Copy(from.getValue(), to.getValue()));
    }

    public static void showError(Window owner, ResourceBundle texts, String message) {
        new DialogBuilder().setAlertType(Alert.AlertType.ERROR).setTitle(texts.getString("save.failed"))
                .setHeaderText(texts.getString("save.failed")).setContentText(message).setOwner(owner)
                .build().showAndWait();
    }

    private static Alert dialog(Window owner, String title, String header, Node content) {
        Alert alert = new DialogBuilder().setTitle(title).setHeaderText(header).setContent(content).setOwner(owner)
                .build();
        alert.getButtonTypes().setAll(ButtonType.OK, ButtonType.CANCEL);
        alert.getDialogPane().setMinWidth(380);
        return alert;
    }
}
