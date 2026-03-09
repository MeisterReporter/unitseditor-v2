package org.rawedit.javafx;

import javafx.concurrent.Worker;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.image.Image;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.stage.Stage;
import javafx.stage.Window;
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

    public static String DEFAULT_CSS = "/org/rawedit/unitseditor/assets/css/islands-dark.css";

    private boolean isResizable = false;

    private Alert.AlertType alertType = Alert.AlertType.NONE;

    private Node content = null;

    private String title = "";
    private String headerText = "";
    private String contentText = "";
    private String[] styleFiles;

    private Window owner;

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
            alert.setContentText(contentText);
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

        // Add Default Style
        String defaultPath = loadCSS(DEFAULT_CSS);
        if (defaultPath != null) {
            alert.getDialogPane().getStylesheets().add(defaultPath);
        }
        // Add Custom Styles
        if (styleFiles != null) {
            for (String style : styleFiles) {
                String path = loadCSS(style);
                if (path != null) {
                    alert.getDialogPane().getStylesheets().add(path);
                }
            }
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

        if (owner != null) alert.initOwner(owner);

        return alert;
    }

    /**
     * Build a {@link ProgressDialog} and return a reference to it. Use {@link ProgressDialog#show()} or
     * {@link ProgressDialog#showAndWait()} to show the dialog.
     *
     * @param worker The {@link Worker} that is used to track & update the progress.
     * @return The reference to the {@link ProgressDialog} Dialog.
     */
    public ProgressDialog buildProgressDialog(Worker<?> worker) {
        ProgressDialog dialog = new ProgressDialog(worker);

        if (!title.isEmpty()) dialog.setTitle(title);
        if (!headerText.isEmpty()) dialog.setHeaderText(headerText);
        if (!contentText.isEmpty()) {
            dialog.setContentText(contentText);
        } else if (content != null) dialog.getDialogPane().setContent(content);

        // Add Default Style
        String defaultPath = loadCSS(DEFAULT_CSS);
        if (defaultPath != null) {
            dialog.getDialogPane().getStylesheets().add(defaultPath);
        }
        // Add Custom Styles
        if (styleFiles != null) {
            for (String style : styleFiles) {
                String path = loadCSS(style);
                if (path != null) {
                    dialog.getDialogPane().getStylesheets().add(path);
                }
            }
        }

        // Set Icon
        Stage stage = (Stage) dialog.getDialogPane().getScene().getWindow();
        try {
            stage.getIcons().add(new Image(WindowBuilder.ICON_PATH));
        } catch (Exception e) {
            Logger.getClientInstance().warning(e);
        }

        if (owner != null) dialog.initOwner(owner);

        return dialog;
    }

    /**
     * Build a generic {@link javafx.scene.control.Dialog} for custom dialogs with custom content and button types.
     * This is useful for creating dialogs with input fields or other custom controls.
     * Use {@link javafx.scene.control.Dialog#show()} or {@link javafx.scene.control.Dialog#showAndWait()} to show the dialog.
     *
     * @param <T> The result type of the dialog
     * @return The reference to the generic {@link javafx.scene.control.Dialog}.
     */
    public <T> Dialog<T> buildGenericDialog() {
        Dialog<T> dialog = new Dialog<>();
        dialog.getDialogPane().setMinHeight(Region.USE_PREF_SIZE);
        dialog.getDialogPane().setMinWidth(Region.USE_PREF_SIZE);

        // Apply properties
        if (!title.isEmpty()) dialog.setTitle(title);
        if (!headerText.isEmpty()) dialog.setHeaderText(headerText);
        if (!contentText.isEmpty()) {
            dialog.setContentText(contentText);
        } else if (content != null) {
            dialog.getDialogPane().setContent(content);
        }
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
            dialog.getDialogPane().setContent(exceptionContent);
        }

        // Add Default Style
        String defaultPath = loadCSS(DEFAULT_CSS);
        if (defaultPath != null) {
            dialog.getDialogPane().getStylesheets().add(defaultPath);
        }
        // Add Custom Styles
        if (styleFiles != null) {
            for (String style : styleFiles) {
                String path = loadCSS(style);
                if (path != null) {
                    dialog.getDialogPane().getStylesheets().add(path);
                }
            }
        }
        dialog.getDialogPane().setStyle(dialog.getDialogPane().getStyle() + "; -primary-color: "
                + WindowBuilder.PRIMARY_ACCENT_COLOR + "; -secondary-color: " + WindowBuilder.SECONDARY_ACCENT_COLOR + ";");

        // Set Icon (delayed until dialog is shown because stage isn't created yet)
        dialog.setOnShowing(event -> {
            Stage stage = (Stage) dialog.getDialogPane().getScene().getWindow();
            stage.setResizable(isResizable);
            try {
                stage.getIcons().add(new Image(WindowBuilder.ICON_PATH));
            } catch (Exception e) {
                Logger.getClientInstance().warning(e);
            }
        });

        if (owner != null) dialog.initOwner(owner);

        return dialog;
    }

    ////////////
    // Setter //
    ////////////

    /**
     * Set if the dialog is resizable.
     *
     * @param resizable If the dialog is resizable.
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
     * @return A reference to the {@link DialogBuilder}.
     */
    public DialogBuilder setException(Exception exception) {
        this.exception = exception;
        return this;
    }

    /**
     * Set additional style files with a resource relative path.
     *
     * @param styleFiles The style files, with leading '/'.
     * @return A reference of the builder to chain functions.
     */
    public DialogBuilder setStyleFiles(String... styleFiles) {
        this.styleFiles = styleFiles;
        return this;
    }

    public DialogBuilder setOwner(Window owner) {
        this.owner = owner;
        return this;
    }

    /////////////////////
    // Private Methods //
    /////////////////////

    /**
     * Load a CSS file from the resource folder.
     *
     * @param css The path with extension. e.g. "/com/mycompany/myapp/style.css"
     * @return The external path to the CSS file
     */
    private String loadCSS(String css) {
        // Resource folder relative
        URL cssResource = getClass().getClassLoader().getResource(css.substring(1));
        return cssResource != null ? cssResource.toExternalForm() : null;
    }
}
