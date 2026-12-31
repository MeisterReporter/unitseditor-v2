package org.rawedit.unitseditor.components.editors;

import javafx.geometry.Insets;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import org.rawedit.unitseditor.Instance;
import org.rawedit.unitseditor.components.editors.common.AssetEditor;
import org.rawedit.unitseditor.components.editors.common.EditorUi;
import org.rawedit.unitseditor.components.editors.common.FileSignature;
import org.rawedit.unitseditor.components.editors.common.HexView;
import org.rawedit.unitseditor.components.editors.common.SystemOpener;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.Locale;

/**
 * Read-only view of binary files without an editor of their own: the bytes, the meaning of the selected ones as numbers
 * and a search for text or byte sequences.
 */
public class HexViewer extends AssetEditor<byte[]> {

    private final HexView view = new HexView();
    private final TextField searchField = new TextField();
    private final Label typeValue;
    private final Label sizeValue;
    private final Label changedValue;
    private final Label offsetValue;
    private final Label selectedValue;
    private final Label int8Value;
    private final Label int16Value;
    private final Label int32Value;
    private final Label floatValue;
    private final Label textValue;

    private byte[] data = new byte[0];
    private Runnable openAsText = () -> Instance.forceOpenEditor(getCurrentFile(), "txt");

    public HexViewer() {
        super("asset_editors", false);
        content.getChildren().add(view);

        searchField.setPromptText(text("hex.search.prompt"));
        searchField.getStyleClass().add("search-field");
        searchField.setPrefWidth(260);
        searchField.setOnAction(event -> search(1));
        toolbar.getChildren().addAll(
                EditorUi.icon("search", 16), searchField,
                EditorUi.iconButton("keyboard_arrow_up", text("find.previous"), () -> search(-1)),
                EditorUi.iconButton("keyboard_arrow_down", text("find.next"), () -> search(1))
        );
        HBox.setMargin(searchField, new Insets(0, 2, 0, 4));

        GridPane info = EditorUi.fields();
        typeValue = EditorUi.addValue(info, text("hex.type"));
        sizeValue = EditorUi.addValue(info, text("common.file_size"));
        changedValue = EditorUi.addValue(info, text("hex.changed"));
        GridPane values = EditorUi.fields();
        offsetValue = EditorUi.addValue(values, text("hex.offset"));
        selectedValue = EditorUi.addValue(values, text("hex.length"));
        int8Value = EditorUi.addValue(values, "Int8");
        int16Value = EditorUi.addValue(values, "Int16");
        int32Value = EditorUi.addValue(values, "Int32");
        floatValue = EditorUi.addValue(values, "Float");
        textValue = EditorUi.addValue(values, "Text");
        VBox actions = EditorUi.section(text("common.file"),
                EditorUi.actionButton("editor/text", text("hex.open_as_text"), () -> openAsText.run()),
                EditorUi.actionButton("editor/open_external", text("hex.open_externally"),
                        () -> SystemOpener.open(getCurrentFile())));
        actions.getStyleClass().add("last");
        sidePanel.getChildren().addAll(EditorUi.section(text("common.info"), info, EditorUi.hint(text("hex.hint"))),
                EditorUi.section(text("hex.selection"), values), actions);
        view.setOnSelectionChanged(this::updateSelection);

        addEventHandler(KeyEvent.KEY_PRESSED, event -> {
            if (event.isShortcutDown() && event.getCode() == KeyCode.F) {
                find(false);
                event.consume();
            } else if (event.getCode() == KeyCode.F3) {
                search(event.isShiftDown() ? -1 : 1);
                event.consume();
            }
        });
        finishLayout();
    }

    /**
     * Replaces the action behind "open as text".
     */
    public void setOnOpenAsText(Runnable action) {
        openAsText = action;
    }

    @Override
    public boolean canFind(boolean replace) {
        return !replace;
    }

    @Override
    public void find(boolean replace) {
        searchField.requestFocus();
        searchField.selectAll();
    }

    @Override
    protected byte[] read(byte[] data, String fileName) {
        return data;
    }

    @Override
    protected void show(byte[] data) {
        this.data = data;
        view.setData(data);
        String type = FileSignature.detect(data);
        typeValue.setText(type == null ? text("hex.type.unknown") : type);
        sizeValue.setText("%s (%,d Bytes)".formatted(EditorUi.formatSize(data.length), data.length));
        changedValue.setText(getCurrentFile() == null ? "–" : DateTimeFormatter
                .ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT).withLocale(bundle.getLocale())
                .withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(getCurrentFile().lastModified())));
    }

    @Override
    protected byte[] write() {
        return data;
    }

    private void updateSelection() {
        int start = view.getSelectionStart();
        int length = view.getSelectionEnd() - start;
        offsetValue.setText("%d (0x%X)".formatted(start, start));
        selectedValue.setText(String.valueOf(length));
        ByteBuffer buffer = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);
        int available = data.length - start;
        int8Value.setText(available < 1 ? "–" : "%d / %d".formatted(buffer.get(start), buffer.get(start) & 0xFF));
        int16Value.setText(available < 2 ? "–"
                : "%d / %d".formatted(buffer.getShort(start), buffer.getShort(start) & 0xFFFF));
        int32Value.setText(available < 4 ? "–" : buffer.getInt(start) < 0
                ? "%d / %d".formatted(buffer.getInt(start), buffer.getInt(start) & 0xFFFFFFFFL)
                : String.valueOf(buffer.getInt(start)));
        floatValue.setText(available < 4 ? "–" : String.valueOf(buffer.getFloat(start)));
        int end = start;
        int limit = Math.min(data.length, start + (length > 1 ? Math.min(length, 64) : 64));
        while (end < limit && data[end] >= 0x20 && data[end] < 0x7F) {
            end++;
        }
        textValue.setText(end == start ? "–" : new String(data, start, end - start, StandardCharsets.US_ASCII));
    }

    // -----------
    // Search   --
    // -----------

    /**
     * The searched bytes: {@code 0x..} or pairs of hexadecimal digits separated by spaces are a byte sequence, anything
     * else is text.
     */
    private static byte[] pattern(String input) {
        String hex = input.startsWith("0x") || input.startsWith("0X") ? input.substring(2) : input;
        boolean prefixed = hex.length() != input.length();
        if (hex.matches(prefixed ? "[0-9a-fA-F ]+" : "[0-9a-fA-F]{2}( [0-9a-fA-F]{2})+")) {
            hex = hex.replace(" ", "");
            if (hex.length() % 2 == 0) {
                byte[] bytes = new byte[hex.length() / 2];
                for (int i = 0; i < bytes.length; i++) {
                    bytes[i] = (byte) Integer.parseInt(hex.substring(i * 2, i * 2 + 2), 16);
                }
                return bytes;
            }
        }
        return input.toLowerCase(Locale.ROOT).getBytes(StandardCharsets.ISO_8859_1);
    }

    private void search(int direction) {
        String input = searchField.getText().trim();
        if (input.isEmpty() || data.length == 0) {
            return;
        }
        if (input.startsWith("@")) {
            try {
                long offset = Long.decode(input.substring(1).trim());
                if (offset >= 0 && offset < data.length) {
                    view.reveal((int) offset, (int) offset + 1);
                    setStatus("");
                    return;
                }
            } catch (NumberFormatException e) {
                // Falls through to the message
            }
            setStatus(text("common.invalid_number", input.substring(1)));
            return;
        }
        byte[] wanted = pattern(input);
        boolean isText = !input.startsWith("0x") && wanted.length == input.length();
        int positions = data.length - wanted.length + 1;
        for (int i = 1; i <= positions; i++) {
            int offset = Math.floorMod((long) view.getSelectionStart() + (long) direction * i, positions);
            if (matches(wanted, offset, isText)) {
                view.reveal(offset, offset + wanted.length);
                setStatus("");
                return;
            }
        }
        setStatus(text("find.no_match", input));
    }

    private boolean matches(byte[] wanted, int offset, boolean ignoreCase) {
        for (int i = 0; i < wanted.length; i++) {
            byte value = data[offset + i];
            if (ignoreCase && value >= 'A' && value <= 'Z') {
                value += 32;
            }
            if (value != wanted[i]) {
                return false;
            }
        }
        return true;
    }
}
