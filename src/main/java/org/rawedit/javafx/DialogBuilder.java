package org.rawedit.javafx;

import javafx.concurrent.Worker;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.image.Image;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Priority;
import javafx.scene.text.Text;
import javafx.scene.text.TextAlignment;
import javafx.stage.Stage;
import org.controlsfx.dialog.ProgressDialog;
import org.rawedit.javafx.window.WindowBuilder;
import org.rawedit.logging.Logger;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.net.URL;

/**
 * A builder for creating {@link Alert} Dialogs. Every option can be chained together to achieve configuration in a
 * single instruction.
 *
 * @author Meister Reporter
 * @version 1.1
 */
public class DialogBuilder {

    private static final String DIALOG_STYLE = "/org/rawedit/gameslauncher/src/css/dialog.css";
    private static final String MAIN_STYLE = "/org/rawedit/gameslauncher/src/css/main.css";

    private boolean isResizable = false;

    private Alert.AlertType alertType = Alert.AlertType.NONE;

    private Node content = null;

    private String title = "";
    private String headerText = "";
    private String contentText = "";

    private Exception exception = null;

    /**
     * Build the {@link Alert} Dialog and return a reference to it. Use {@link Alert#show()} or
     * {@link Alert#showAndWait()} to show the dialog.
     *
     * @return The reference to the {@link Alert} Dialog.
     */
    public Alert build() {
        Alert alert = new Alert(alertType);
        alert.setResizable(isResizable);
        // Apply properties
        if (!title.isEmpty()) alert.setTitle(title);
        if (!headerText.isEmpty()) alert.setHeaderText(headerText);
        if (!contentText.isEmpty()) {
            Text text = new Text(contentText);
            text.setWrappingWidth(alert.getWidth());
            text.getStyleClass().add("label");
            text.setTextAlignment(TextAlignment.CENTER);
            alert.getDialogPane().setContent(text);
            // Change the wrapping width
            alert.widthProperty().addListener((observable, oldValue, newValue) -> {
                text.setWrappingWidth(newValue.doubleValue() - 20);
            });
        } else if (content != null) alert.getDialogPane().setContent(content);
        if (exception != null) {
            // Get Stack trace from exception
            StringWriter sw = new StringWriter();
            PrintWriter pw = new PrintWriter(sw);
            exception.printStackTrace(pw);
            String exceptionText = sw.toString();
            // Create expandable Exception.
            Label label = new Label("The exception stacktrace was:");
            TextArea textArea = new TextArea(exceptionText);
            textArea.setEditable(false);
            textArea.setWrapText(true);
            textArea.setMaxWidth(Double.MAX_VALUE);
            textArea.setMaxHeight(Double.MAX_VALUE);
            GridPane.setVgrow(textArea, Priority.ALWAYS);
            GridPane.setHgrow(textArea, Priority.ALWAYS);
            GridPane exceptionContent = new GridPane();
            exceptionContent.setMaxWidth(Double.MAX_VALUE);
            exceptionContent.add(label, 0, 0);
            exceptionContent.add(textArea, 0, 1);
            // Set expandable Exception into the dialog pane.
            alert.getDialogPane().setContent(exceptionContent);
        }

        // Add Style
        String dialogPath = loadCSS(DIALOG_STYLE);
        String mainPath = loadCSS(MAIN_STYLE);
        if (dialogPath != null && mainPath != null) {
            alert.getDialogPane().getStylesheets().add(mainPath);
            alert.getDialogPane().getStylesheets().add(dialogPath);
            alert.getDialogPane().getStyleClass().add("dark-dialog");
        }
        alert.getDialogPane().setStyle(alert.getDialogPane().getStyle() + "; -primary-color: "
                + WindowBuilder.PRIMARY_ACCENT_COLOR + "; -secondary-color: " + WindowBuilder.SECONDARY_ACCENT_COLOR + ";");

        // Set Icon
        Stage stage = (Stage) alert.getDialogPane().getScene().getWindow();
        try {
            stage.getIcons().add(new Image(WindowBuilder.ICON_PATH));
        } catch (Exception e) {
            Logger.getClientInstance().warning(e);
        }

        return alert;
    }

    /**
     * Build a {@link ProgressDialog} and return a reference to it. Use {@link ProgressDialog#show()} or
     * {@link ProgressDialog#showAndWait()} to show the dialog.
     *
     * @param worker The {@link Worker} that is used to track & update the progress.
     *
     * @return The reference to the {@link ProgressDialog} Dialog.
     */
    public ProgressDialog buildProgressDialog(Worker<?> worker) {
        ProgressDialog dialog = new ProgressDialog(worker);

        if (!title.isEmpty()) dialog.setTitle(title);
        if (!headerText.isEmpty()) dialog.setHeaderText(headerText);
        if (!contentText.isEmpty()) {
            Text text = new Text(contentText);
            text.setWrappingWidth(dialog.getWidth());
            text.getStyleClass().add("label");
            text.setTextAlignment(TextAlignment.CENTER);
            dialog.getDialogPane().setContent(text);
            // Change the wrapping width
            dialog.widthProperty().addListener((observable, oldValue, newValue) -> {
                text.setWrappingWidth(newValue.doubleValue() - 20);
            });
        } else if (content != null) dialog.getDialogPane().setContent(content);

        // Add Style
        String dialogPath = loadCSS(DIALOG_STYLE);
        String mainPath = loadCSS(MAIN_STYLE);
        if (dialogPath != null && mainPath != null) {
            dialog.getDialogPane().getStylesheets().add(mainPath);
            dialog.getDialogPane().getStylesheets().add(dialogPath);
            dialog.getDialogPane().getStyleClass().add("dark-dialog");
        }

        // Set Icon
        Stage stage = (Stage) dialog.getDialogPane().getScene().getWindow();
        try {
            stage.getIcons().add(new Image(WindowBuilder.ICON_PATH));
        } catch (Exception e) {
            Logger.getClientInstance().warning(e);
        }

        return dialog;
    }

    ////////////
    // Setter //
    ////////////

    /**
     * Set if the dialog is resizable.
     *
     * @param resizable If the dialog is resizable.
     *
     * @return A reference to the {@link DialogBuilder}.
     */
    public DialogBuilder setResizable(boolean resizable) {
        isResizable = resizable;
        return this;
    }

    /**
     * Set the {@link Alert.AlertType} of the dialog.
     *
     * @param alertType The {@link Alert.AlertType}.
     *
     * @return A reference to the {@link DialogBuilder}.
     */
    public DialogBuilder setAlertType(Alert.AlertType alertType) {
        this.alertType = alertType;
        return this;
    }

    /**
     * Set custom content for the dialog.
     *
     * @param content The new custom content.
     *
     * @return A reference to the {@link DialogBuilder}.
     */
    public DialogBuilder setContent(Node content) {
        this.content = content;
        return this;
    }

    /**
     * Set the title of the dialog.
     *
     * @param title The dialog title.
     *
     * @return A reference to the {@link DialogBuilder}.
     */
    public DialogBuilder setTitle(String title) {
        this.title = title;
        return this;
    }

    /**
     * Set the header text of the dialog.
     *
     * @param headerText The dialogs header text.
     *
     * @return A reference to the {@link DialogBuilder}.
     */
    public DialogBuilder setHeaderText(String headerText) {
        this.headerText = headerText;
        return this;
    }

    /**
     * Set the content Text of the dialog.
     *
     * @param contentText The new content text.
     *
     * @return A reference to the {@link DialogBuilder}.
     */
    public DialogBuilder setContentText(String contentText) {
        this.contentText = contentText;
        return this;
    }

    /**
     * Set the exception that caused the dialog to be shown.
     *
     * @param exception The exception that caused the dialog to be shown.
     *
     * @return A reference to the {@link DialogBuilder}.
     */
    public DialogBuilder setException(Exception exception) {
        this.exception = exception;
        return this;
    }

    /////////////////////
    // Private Methods //
    /////////////////////

    /**
     * Load a CSS file from the resource folder.
     *
     * @param css The path with extension. e.g. "/com/mycompany/myapp/style.css"
     *
     * @return The external path to the CSS file
     */
    private String loadCSS(String css) {
        // Resource folder relative
        URL cssResource = getClass().getClassLoader().getResource(css.substring(1));
        return cssResource != null ? cssResource.toExternalForm() : null;
    }
}
