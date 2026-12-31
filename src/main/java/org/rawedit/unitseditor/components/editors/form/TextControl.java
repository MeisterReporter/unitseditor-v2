package org.rawedit.unitseditor.components.editors.form;

import javafx.embed.swing.SwingFXUtils;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.image.ImageView;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import org.rawedit.unitseditor.Instance;
import org.rawedit.unitseditor.components.editors.common.EditorUi;
import org.rawedit.unitseditor.petroglyph.files.mtd.MegaTextureDirectory;

import java.awt.image.BufferedImage;
import java.util.Locale;

/**
 * A line of text with suggestions and, depending on the tag, buttons to choose and open what it names.
 */
final class TextControl extends FieldControl {

    private static final double ICON_SIZE = 26;

    private final TextField input = new TextField();
    private final HBox box = new HBox(input);
    private final HBox outer = new HBox(8, box);
    private final ImageView preview = new ImageView();
    private boolean updating;
    /** Whether the tag was not there when the user began to type. */
    private boolean added;

    TextControl(FormActions actions, Field field) {
        super(actions, field);
        box.getStyleClass().add("form-input");
        box.setAlignment(Pos.CENTER_LEFT);
        outer.setAlignment(Pos.CENTER_LEFT);
        // Not higher next to a name with several lines
        outer.setMaxHeight(Region.USE_PREF_SIZE);
        HBox.setHgrow(input, Priority.ALWAYS);
        FieldKind kind = field.kind();
        if (kind == FieldKind.NUMBER) {
            box.setPrefWidth(140);
            if (field.doc() != null && field.doc().unit() != null) {
                Label unit = new Label(field.doc().unit());
                unit.getStyleClass().addAll("form-note", "form-unit");
                outer.getChildren().add(unit);
            }
        } else {
            HBox.setHgrow(box, Priority.ALWAYS);
            Suggestions suggestions = new Suggestions(input, () -> actions.options(this.field), this::choose);
            if (kind == FieldKind.TEXTURE) {
                preview.setFitWidth(ICON_SIZE);
                preview.setFitHeight(ICON_SIZE);
                preview.setPreserveRatio(true);
                HBox frame = new HBox(preview);
                frame.getStyleClass().add("form-icon");
                box.getChildren().addFirst(frame);
            }
            if (kind != FieldKind.TEXT || actions.hasOwnOptions(field)) {
                box.getChildren().add(button("keyboard_arrow_down", "action.choose", suggestions::toggle));
            }
            if (kind == FieldKind.MODEL) {
                box.getChildren().add(button("search", "action.browse", () -> actions.chooseModel(this.field)));
            } else if (kind == FieldKind.TEXTURE && field.tag().toLowerCase(Locale.ROOT).contains("icon")) {
                box.getChildren().add(button("image_import", "action.import_icon",
                        () -> actions.importIcon(this.field)));
            }
            if (kind == FieldKind.REFERENCE || kind == FieldKind.MODEL || kind == FieldKind.TEXT_KEY) {
                box.getChildren().add(button("editor/open_external", "action.open",
                        () -> actions.open(this.field, shownValue())));
            }
        }
        input.textProperty().addListener((obs, old, text) -> {
            if (!updating) actions.set(this.field, text);
            showPreview();
        });
        input.focusedProperty().addListener((obs, old, focused) -> {
            if (focused) added = !this.field.set();
            else finish();
        });
        input.addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            if (event.getCode() == KeyCode.ENTER) input.selectAll();
        });
        update();
    }

    private Button button(String icon, String tooltip, Runnable action) {
        return EditorUi.iconButton(icon, text(tooltip), action);
    }

    private void choose(String value) {
        input.setText(value);
        input.end();
    }

    /** A tag that was only added to type something is not left behind empty. */
    private void finish() {
        if (added && input.getText().isBlank() && field.set()) actions.remove(field);
        added = false;
    }

    private String shownValue() {
        String text = input.getText().trim();
        return text.isEmpty() && field.inherited() != null ? field.inherited().value() : text;
    }

    @Override
    protected void update() {
        // While typing, the space at the end is still missing in the value
        if (!input.getText().trim().equals(field.value()) || field.value().isEmpty() && !input.isFocused()) {
            updating = true;
            int caret = input.getCaretPosition();
            input.setText(field.value());
            input.positionCaret(Math.min(caret, input.getLength()));
            updating = false;
        }
        input.setPromptText(prompt());
        showPreview();
    }

    private void showPreview() {
        if (field.kind() != FieldKind.TEXTURE) return;
        MegaTextureDirectory icons = Instance.getMegaTextureDirectory();
        BufferedImage image = icons == null || !icons.isLoaded() || shownValue().isEmpty() ? null
                : icons.getTexture(shownValue());
        preview.setImage(image == null ? null : SwingFXUtils.toFXImage(image, null));
        if (image == null) {
            Tooltip.uninstall(preview.getParent(), null);
            return;
        }
        ImageView large = new ImageView(preview.getImage());
        Tooltip tooltip = new Tooltip("%d x %d".formatted(image.getWidth(), image.getHeight()));
        tooltip.setGraphic(large);
        tooltip.setContentDisplay(ContentDisplay.TOP);
        Tooltip.install(preview.getParent(), tooltip);
    }

    @Override
    Region node() {
        return outer;
    }

    @Override
    void focus() {
        input.requestFocus();
    }
}
