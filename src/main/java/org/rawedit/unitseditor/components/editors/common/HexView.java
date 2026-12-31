package org.rawedit.unitseditor.components.editors.common;

import javafx.geometry.Orientation;
import javafx.scene.Cursor;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.ScrollBar;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.Text;

/**
 * Shows bytes as offset, hexadecimal values and characters. Only the visible rows are drawn, so the size of the file does
 * not matter.
 */
public class HexView extends Region {

    private static final int COLUMNS = 16;
    private static final double PADDING = 12;

    private static final Color BACKGROUND = Color.web("#1E1F22");
    private static final Color HEADER = Color.web("#2B2D30");
    private static final Color LINE = Color.web("#43454A");
    private static final Color MUTED = Color.web("#6C707E");
    private static final Color TEXT = Color.web("#BCBEC4");
    private static final Color ZERO = Color.web("#4C5052");
    private static final Color CHARACTERS = Color.web("#98C379");
    private static final Color SELECTION = Color.web("#2C5096");

    private final Canvas canvas = new Canvas();
    private final ScrollBar scrollBar = new ScrollBar();
    private final Font font = Font.font(monospacedFamily(), 13);
    private final double characterWidth;
    private final double rowHeight = 20;

    private byte[] data = new byte[0];
    private int selectionStart = 0;
    private int selectionEnd = 0;
    private int anchor = 0;
    private Runnable onSelectionChanged = () -> {
    };

    public HexView() {
        Text measure = new Text("0000000000");
        measure.setFont(font);
        characterWidth = measure.getLayoutBounds().getWidth() / 10;
        scrollBar.setOrientation(Orientation.VERTICAL);
        scrollBar.valueProperty().addListener((obs, old, value) -> requestLayout());
        getChildren().addAll(canvas, scrollBar);
        setMinSize(0, 0);
        setFocusTraversable(true);
        canvas.setCursor(Cursor.TEXT);
        canvas.addEventHandler(MouseEvent.MOUSE_PRESSED, event -> {
            requestFocus();
            int offset = offsetAt(event.getX(), event.getY());
            if (offset < 0 || event.getButton() != MouseButton.PRIMARY) return;
            if (event.isShiftDown()) {
                select(Math.min(anchor, offset), Math.max(anchor, offset) + 1);
            } else {
                anchor = offset;
                select(offset, offset + 1);
            }
        });
        canvas.addEventHandler(MouseEvent.MOUSE_DRAGGED, event -> {
            int offset = offsetAt(event.getX(), event.getY());
            if (offset >= 0 && event.getButton() == MouseButton.PRIMARY) {
                select(Math.min(anchor, offset), Math.max(anchor, offset) + 1);
            }
        });
        addEventHandler(ScrollEvent.SCROLL, event -> {
            scrollTo(scrollBar.getValue() - Math.signum(event.getDeltaY()) * 3);
            event.consume();
        });
        addEventHandler(KeyEvent.KEY_PRESSED, this::handleKey);
    }

    /**
     * The best installed font with characters of the same width; style sheets of JavaFX cannot list alternatives.
     */
    public static String monospacedFamily() {
        for (String family : new String[]{"JetBrains Mono", "Consolas", "DejaVu Sans Mono", "Liberation Mono"}) {
            if (Font.getFamilies().contains(family)) {
                return family;
            }
        }
        return "monospace";
    }

    public void setData(byte[] data) {
        this.data = data;
        anchor = 0;
        scrollBar.setValue(0);
        select(0, Math.min(1, data.length));
    }

    public void setOnSelectionChanged(Runnable listener) {
        onSelectionChanged = listener;
    }

    public void select(int start, int end) {
        selectionStart = start;
        selectionEnd = end;
        requestLayout();
        onSelectionChanged.run();
    }

    public int getSelectionStart() {
        return selectionStart;
    }

    public int getSelectionEnd() {
        return selectionEnd;
    }

    /**
     * Selects a range and scrolls to it.
     */
    public void reveal(int start, int end) {
        anchor = start;
        select(start, end);
        int row = start / COLUMNS;
        double visible = visibleRows();
        if (row < scrollBar.getValue() || row >= scrollBar.getValue() + visible - 1) {
            scrollTo(row - visible / 3);
        }
    }

    private void handleKey(KeyEvent event) {
        int page = (int) visibleRows() * COLUMNS;
        int change = switch (event.getCode()) {
            case LEFT -> -1;
            case RIGHT -> 1;
            case UP -> -COLUMNS;
            case DOWN -> COLUMNS;
            case PAGE_UP -> -page;
            case PAGE_DOWN -> page;
            case HOME -> -data.length;
            case END -> data.length;
            default -> 0;
        };
        if (change != 0 && data.length > 0) {
            int offset = (int) Math.max(0, Math.min(data.length - 1, (long) selectionStart + change));
            reveal(offset, offset + 1);
            event.consume();
        } else if (event.isShortcutDown() && event.getCode() == KeyCode.A) {
            select(0, data.length);
            event.consume();
        }
    }

    private double visibleRows() {
        return Math.max(1, Math.floor((getHeight() - rowHeight) / rowHeight));
    }

    private void scrollTo(double row) {
        scrollBar.setValue(Math.max(0, Math.min(scrollBar.getMax(), row)));
    }

    // Positions of the columns
    private double hexX(int column) {
        return PADDING + (10 + column * 3 + (column >= 8 ? 1 : 0)) * characterWidth;
    }

    private double textX(int column) {
        return hexX(COLUMNS) + (1 + column) * characterWidth;
    }

    private int offsetAt(double x, double y) {
        int row = (int) (scrollBar.getValue() + Math.floor((y - rowHeight) / rowHeight));
        int column = -1;
        for (int i = 0; i < COLUMNS; i++) {
            if (x >= hexX(i) - characterWidth / 2 && x < hexX(i) + characterWidth * 2.5
                    || x >= textX(i) && x < textX(i) + characterWidth) {
                column = i;
            }
        }
        long offset = (long) row * COLUMNS + column;
        return column < 0 || row < 0 || offset >= data.length ? -1 : (int) offset;
    }

    // -----------
    // Drawing  --
    // -----------

    @Override
    protected void layoutChildren() {
        double width = getWidth();
        double height = getHeight();
        double barWidth = scrollBar.prefWidth(-1);
        scrollBar.resizeRelocate(width - barWidth, 0, barWidth, height);
        int rows = (data.length + COLUMNS - 1) / COLUMNS;
        double visible = visibleRows();
        scrollBar.setMax(Math.max(0, rows - visible));
        scrollBar.setVisibleAmount(scrollBar.getMax() * visible / Math.max(rows, 1));
        scrollBar.setUnitIncrement(1);
        scrollBar.setBlockIncrement(visible);
        scrollBar.setVisible(rows > visible);
        canvas.setWidth(width);
        canvas.setHeight(height);
        GraphicsContext graphics = canvas.getGraphicsContext2D();
        graphics.setFill(BACKGROUND);
        graphics.fillRect(0, 0, width, height);
        graphics.setFont(font);

        int first = (int) scrollBar.getValue();
        for (int line = 0; line <= visible + 1 && first + line < rows; line++) {
            drawRow(graphics, first + line, rowHeight * (line + 1));
        }

        // The header last, so that it covers half visible rows
        graphics.setFill(HEADER);
        graphics.fillRect(0, 0, width, rowHeight);
        graphics.setStroke(LINE);
        graphics.strokeLine(0, rowHeight - 0.5, width, rowHeight - 0.5);
        graphics.setFill(MUTED);
        graphics.fillText("Offset", PADDING, 14);
        for (int column = 0; column < COLUMNS; column++) {
            graphics.fillText("%02X".formatted(column), hexX(column), 14);
        }
    }

    private void drawRow(GraphicsContext graphics, int row, double top) {
        double baseline = top + 14;
        int start = row * COLUMNS;
        graphics.setFill(MUTED);
        graphics.fillText("%08X".formatted(start), PADDING, baseline);
        for (int column = 0; column < COLUMNS && start + column < data.length; column++) {
            int offset = start + column;
            int value = data[offset] & 0xFF;
            boolean selected = offset >= selectionStart && offset < selectionEnd;
            if (selected) {
                graphics.setFill(SELECTION);
                boolean continues = offset + 1 < selectionEnd && column < COLUMNS - 1;
                double end = continues ? hexX(column + 1) : hexX(column) + characterWidth * 2 + 3;
                graphics.fillRect(hexX(column) - 3, top, end - hexX(column) + (continues ? 0 : 3), rowHeight);
                graphics.fillRect(textX(column), top, characterWidth, rowHeight);
            }
            graphics.setFill(selected ? Color.WHITE : value == 0 ? ZERO : TEXT);
            graphics.fillText("%02X".formatted(value), hexX(column), baseline);
            boolean printable = value >= 0x20 && value < 0x7F || value >= 0xA0;
            graphics.setFill(selected ? Color.WHITE : printable ? CHARACTERS : ZERO);
            graphics.fillText(printable ? String.valueOf((char) value) : "·", textX(column), baseline);
        }
    }
}
