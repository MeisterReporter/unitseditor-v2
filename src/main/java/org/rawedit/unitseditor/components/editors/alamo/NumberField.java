package org.rawedit.unitseditor.components.editors.alamo;

import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.ScrollEvent;

import java.math.BigDecimal;
import java.util.function.DoubleConsumer;

/**
 * A text field for a number. The arrow keys, and the mouse wheel while the field has the focus, change it in steps, with
 * Shift ten times as fast.
 */
public class NumberField extends CommitField {

    private final boolean isInteger;
    private final double min;
    private final double max;
    private final double step;
    private final DoubleConsumer onChange;

    public NumberField(double value, boolean isInteger, double min, double max, double step, DoubleConsumer onChange) {
        super(format(value, isInteger), text -> onChange.accept(Double.parseDouble(text)));
        this.isInteger = isInteger;
        this.min = min;
        this.max = max;
        this.step = step;
        this.onChange = onChange;
        setPrefColumnCount(5);

        addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            if (event.getCode() != KeyCode.UP && event.getCode() != KeyCode.DOWN) return;
            add(event.getCode() == KeyCode.UP ? 1 : -1, event.isShiftDown());
            event.consume();
        });
        addEventFilter(ScrollEvent.SCROLL, event -> {
            // Shift turns the wheel sideways
            double delta = event.getDeltaY() != 0 ? event.getDeltaY() : event.getDeltaX();
            if (!isFocused() || delta == 0) return;
            add(delta > 0 ? 1 : -1, event.isShiftDown());
            event.consume();
        });
    }

    /**
     * Shows another number without handing it over.
     */
    public void showValue(double value) {
        showText(format(value, isInteger));
    }

    private void add(int direction, boolean fast) {
        String current = accept(getText());
        if (current == null) return;
        // Decimal numbers, otherwise 0.1 + 0.2 shows up as 0.30000000000000004
        BigDecimal sum = new BigDecimal(current).add(BigDecimal.valueOf(step * direction * (fast ? 10 : 1)));
        String text = accept(sum.toPlainString());
        if (text == null || text.equals(current)) return;
        showText(text);
        onChange.accept(Double.parseDouble(text));
    }

    @Override
    protected String accept(String text) {
        try {
            double value = Double.parseDouble(text.trim().replace(',', '.'));
            if (!Double.isFinite(value)) return null;
            return format(Math.clamp(value, min, max), isInteger);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /**
     * Writes a number with as many digits as a float needs, and without an exponent.
     */
    public static String format(double value, boolean isInteger) {
        if (isInteger) return Long.toString(Math.round(value));
        if (!Double.isFinite(value)) return "0";
        BigDecimal number = new BigDecimal(Float.toString((float) value)).stripTrailingZeros();
        return number.signum() == 0 ? "0" : number.toPlainString();
    }
}
