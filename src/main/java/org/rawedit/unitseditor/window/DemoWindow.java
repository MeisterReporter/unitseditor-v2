package org.rawedit.unitseditor.window;

import javafx.fxml.FXML;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import org.rawedit.javafx.DialogBuilder;
import org.rawedit.javafx.window.BaseWindow;
import org.scenicview.ScenicView;

import java.util.Optional;

public class DemoWindow extends BaseWindow {

    public static final String LAYOUT = "org/rawedit/unitseditor/window/demo_window.fxml";
    public static final String TITLE = "Islands Dark";

    @Override
    public void windowOpened() {
        super.windowOpened();
        // Debug the window with ScenicView
        ScenicView.show(scene);
    }

    // Information Dialog
    @FXML
    private void showInformationDialog() {
        Alert alert = new DialogBuilder()
                .setAlertType(Alert.AlertType.INFORMATION)
                .setTitle("Information")
                .setHeaderText("Information Dialog")
                .setContentText("This is an information dialog with Islands Dark styling. " +
                        "It provides useful information to the user.")
                .build();

        alert.showAndWait();
    }

    // Warning Dialog
    @FXML
    private void showWarningDialog() {
        Alert alert = new DialogBuilder()
                .setAlertType(Alert.AlertType.WARNING)
                .setTitle("Warning")
                .setHeaderText("Warning Dialog")
                .setContentText("This is a warning dialog. Please pay attention to this message. " +
                        "Something might require your attention.")
                .build();

        alert.showAndWait();
    }

    // Error Dialog
    @FXML
    private void showErrorDialog() {
        Alert alert = new DialogBuilder()
                .setAlertType(Alert.AlertType.ERROR)
                .setTitle("Error")
                .setHeaderText("Error Dialog")
                .setContentText("An error has occurred. This is an error dialog with detailed information. " +
                        "The operation could not be completed.")
                .build();

        alert.showAndWait();
    }

    // Confirmation Dialog
    @FXML
    private void showConfirmationDialog() {
        Alert alert = new DialogBuilder()
                .setAlertType(Alert.AlertType.CONFIRMATION)
                .setTitle("Confirmation")
                .setHeaderText("Confirmation Dialog")
                .setContentText("Are you sure you want to proceed with this action? " +
                        "This operation cannot be undone.")
                .build();

        Optional<ButtonType> result = alert.showAndWait();

        if (result.isPresent() && result.get() == ButtonType.OK) {
            System.out.println("User clicked OK");
        } else {
            System.out.println("User clicked Cancel or closed the dialog");
        }
    }

    // Custom Dialog with input
    @FXML
    private void showCustomDialog() {
        // Create input fields
        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(10);
        grid.setPadding(new javafx.geometry.Insets(20, 20, 10, 20));

        TextField nameField = new TextField();
        nameField.setPromptText("Name");
        TextField emailField = new TextField();
        emailField.setPromptText("Email");

        grid.add(new Label("Name:"), 0, 0);
        grid.add(nameField, 1, 0);
        grid.add(new Label("Email:"), 0, 1);
        grid.add(emailField, 1, 1);

        // Create dialog using buildGenericDialog
        Dialog<ButtonType> dialog = new DialogBuilder()
                .setTitle("Custom Dialog")
                .setHeaderText("Enter Your Information")
                .setContent(grid)
                .buildGenericDialog();

        // Set button types
        ButtonType submitButtonType = new ButtonType("Submit", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(submitButtonType, ButtonType.CANCEL);

        // Request focus on name field
        javafx.application.Platform.runLater(nameField::requestFocus);

        Optional<ButtonType> result = dialog.showAndWait();

        if (result.isPresent() && result.get() == submitButtonType) {
            String data = "Name: " + nameField.getText() + ", Email: " + emailField.getText();
            System.out.println("User data: " + data);

            // Show result using DialogBuilder
            Alert resultAlert = new DialogBuilder()
                    .setAlertType(Alert.AlertType.INFORMATION)
                    .setTitle("Result")
                    .setHeaderText("Form Submitted")
                    .setContentText(data)
                    .build();

            resultAlert.showAndWait();
        }
    }
}
