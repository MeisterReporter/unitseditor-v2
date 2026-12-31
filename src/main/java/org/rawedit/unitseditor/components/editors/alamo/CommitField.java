package org.rawedit.unitseditor.components.editors.alamo;

import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;

import java.util.function.Consumer;

/**
 * A text field that hands over its text on Enter or when it loses the focus. Escape brings the last text back.
 */
public class CommitField extends TextField {

    private final Consumer<String> onCommit;
    private String committed;

    public CommitField(String text, Consumer<String> onCommit) {
        super(text);
        this.committed = text;
        this.onCommit = onCommit;
        setMinWidth(40);

        setOnAction(event -> commit());
        focusedProperty().addListener((obs, old, focused) -> {
            if (!focused) commit();
        });
        addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            if (event.getCode() == KeyCode.ESCAPE && isEdited()) {
                setText(committed);
                selectAll();
                event.consume();
            }
        });
    }

    /**
     * Whether the text was changed and not handed over yet.
     */
    public boolean isEdited() {
        return !committed.equals(getText());
    }

    /**
     * Shows another text without handing it over.
     */
    public void showText(String text) {
        committed = text;
        setText(text);
    }

    /**
     * Hands over the text now.
     */
    public void commit() {
        if (!isEdited()) return;
        String accepted = accept(getText());
        if (accepted == null) {
            setText(committed);
            return;
        }
        showText(accepted);
        onCommit.accept(accepted);
    }

    /**
     * Checks a text that was typed in.
     *
     * @return the text to use, or null to go back to the last one
     */
    protected String accept(String text) {
        return text;
    }
}
