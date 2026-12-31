package org.rawedit.unitseditor.components;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ToggleButton;
import javafx.scene.input.KeyCode;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Line;
import javafx.scene.shape.Polyline;
import javafx.scene.shape.Rectangle;
import org.rawedit.unitseditor.components.editors.alamo.EditorButtons;
import org.rawedit.unitseditor.components.editors.alamo.NumberField;
import org.rawedit.unitseditor.settings.Language;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.ResourceBundle;
import java.util.TreeSet;

/**
 * Edits a value that changes over time as a curve through points. The time goes from 0 to 1 and is shown in percent.
 * The first and the last point always exist and only move up and down.
 * <p>
 * A double click adds a point, dragging moves the selected points, dragging on the empty area selects with a rectangle,
 * and Delete removes the selected points.
 */
public class CurveEditor extends VBox {

    public enum InterpolationType {LINEAR, SMOOTH, STEP}

    /**
     * A point of the curve.
     *
     * @param time  from 0 to 1
     * @param value the value at that time
     */
    public record Point(double time, double value) {
    }

    private static final double POINT_RADIUS = 5;
    private static final double PADDING = 14;
    private static final double LABEL_WIDTH = 44;
    private static final int GRID_ROWS = 4;
    private static final int GRID_COLUMNS = 10;
    private static final int SMOOTH_STEPS = 20;

    private final Pane plot = new Pane();
    private final Group gridLayer = new Group();
    private final Polyline curve = new Polyline();
    private final Group pointLayer = new Group();
    private final Rectangle selectionRectangle = new Rectangle();

    private final NumberField timeField;
    private final NumberField valueField;
    private final ToggleButton[] interpolationButtons = new ToggleButton[InterpolationType.values().length];
    private final Button addButton;
    private final Button deleteButton;

    // The curve
    private List<Point> points = new ArrayList<>(List.of(new Point(0, 0), new Point(1, 0)));
    private InterpolationType interpolation = InterpolationType.LINEAR;
    private double minimum = -Float.MAX_VALUE;
    private double maximum = Float.MAX_VALUE;
    private boolean integers = false;

    // The visible range
    private double viewMin = 0;
    private double viewMax = 1;

    private final TreeSet<Integer> selection = new TreeSet<>();
    private List<Point> dragStart;
    private double pressX;
    private double pressY;
    private boolean updating = false;

    private Runnable onEdited = () -> {
    };

    public CurveEditor() {
        ResourceBundle bundle = ResourceBundle.getBundle("org/rawedit/unitseditor/bundle/components/curve_editor",
                Language.getLocale(), getClass().getClassLoader());

        HBox toolBar = new HBox(4);
        toolBar.setAlignment(Pos.CENTER_LEFT);
        toolBar.setPadding(new Insets(4, 8, 4, 8));
        for (InterpolationType type : InterpolationType.values()) {
            String name = type.name().toLowerCase();
            ToggleButton button = EditorButtons.toggle("curve_interpolate_" + name, bundle.getString(name), false,
                    selected -> selectInterpolation(type));
            interpolationButtons[type.ordinal()] = button;
        }
        toolBar.getChildren().addAll(interpolationButtons);
        addButton = EditorButtons.button("add", bundle.getString("add"), this::addBehindSelection);
        deleteButton = EditorButtons.button("delete", bundle.getString("delete"), this::deleteSelection);
        timeField = new NumberField(0, false, 0, 100, 1, value -> setSelected(value / 100, null));
        timeField.setPrefWidth(70);
        valueField = new NumberField(0, false, -Float.MAX_VALUE, Float.MAX_VALUE, 1, value -> setSelected(null, value));
        valueField.setPrefWidth(80);
        Region space = new Region();
        HBox.setHgrow(space, Priority.ALWAYS);
        toolBar.getChildren().addAll(addButton, deleteButton, space, new Label(bundle.getString("time")), timeField,
                new Label("%"), new Label(bundle.getString("value")), valueField);

        curve.setStyle("-fx-stroke: -color-accent-blue; -fx-stroke-width: 2;");
        curve.setMouseTransparent(true);
        gridLayer.setMouseTransparent(true);
        selectionRectangle.getStyleClass().add("curve-selection-rect");
        selectionRectangle.setMouseTransparent(true);
        selectionRectangle.setVisible(false);
        plot.getChildren().addAll(gridLayer, curve, pointLayer, selectionRectangle);
        for (Node layer : plot.getChildren()) layer.setManaged(false);
        plot.setMinSize(0, 60);
        plot.setPrefHeight(160);
        plot.setFocusTraversable(true);
        plot.widthProperty().addListener((obs, old, value) -> redraw());
        plot.heightProperty().addListener((obs, old, value) -> redraw());
        plot.setOnMousePressed(this::onPressed);
        plot.setOnMouseDragged(this::onDragged);
        plot.setOnMouseReleased(this::onReleased);
        plot.setOnKeyPressed(event -> {
            if (event.getCode() == KeyCode.DELETE || event.getCode() == KeyCode.BACK_SPACE) {
                deleteSelection();
                event.consume();
            }
        });
        VBox.setVgrow(plot, Priority.ALWAYS);
        getChildren().addAll(toolBar, plot);
        updateControls();
    }

    // -------------
    // Public API --
    // -------------

    /**
     * Shows a curve. This does not count as an edit.
     *
     * @param points        at least two points, sorted by time. The first one is at 0 and the last one at 1.
     * @param interpolation how the value gets from one point to the next
     * @param minimum       lowest value allowed
     * @param maximum       highest value allowed
     * @param integers      whether only whole numbers are allowed
     */
    public void setCurve(List<Point> points, InterpolationType interpolation, double minimum, double maximum,
                         boolean integers) {
        if (points.size() < 2) throw new IllegalArgumentException("A curve needs a first and a last point");
        boolean sameSize = this.points.size() == points.size();
        this.points = new ArrayList<>(points);
        this.interpolation = interpolation;
        this.minimum = minimum;
        this.maximum = maximum;
        this.integers = integers;
        if (!sameSize) selection.clear();
        fitView();
        updateControls();
        redraw();
    }

    public void clearSelection() {
        selection.clear();
        updateControls();
        redraw();
    }

    public List<Point> getPoints() {
        return List.copyOf(points);
    }

    public InterpolationType getInterpolation() {
        return interpolation;
    }

    /**
     * @param onEdited runs after every change the user makes, many times while a point is being dragged
     */
    public void setOnEdited(Runnable onEdited) {
        this.onEdited = onEdited;
    }

    // ----------
    // Editing --
    // ----------

    private void selectInterpolation(InterpolationType type) {
        if (updating) return;
        boolean changed = interpolation != type;
        interpolation = type;
        updateControls();
        if (changed) {
            redraw();
            onEdited.run();
        }
    }

    private double limit(double value) {
        double clamped = Math.clamp(value, minimum, maximum);
        return integers ? Math.round(clamped) : clamped;
    }

    private boolean isInner(int index) {
        return index > 0 && index < points.size() - 1;
    }

    /**
     * Changes the selected point. It keeps its place between its neighbors.
     */
    private void setSelected(Double time, Double value) {
        if (selection.size() != 1) return;
        int index = selection.first();
        Point point = points.get(index);
        double newTime = time == null || !isInner(index) ? point.time()
                : Math.clamp(time, points.get(index - 1).time(), points.get(index + 1).time());
        points.set(index, new Point(newTime, value == null ? point.value() : limit(value)));
        fitView();
        finishEdit();
    }

    private void addPoint(double time, double value) {
        int index = 1;
        while (index < points.size() - 1 && points.get(index).time() <= time) index++;
        points.add(index, new Point(Math.clamp(time, 0, 1), limit(value)));
        selection.clear();
        selection.add(index);
        finishEdit();
    }

    /**
     * Adds a point between the selected one and the next.
     */
    private void addBehindSelection() {
        int from = selection.isEmpty() ? 0 : Math.min(selection.first(), points.size() - 2);
        double time = (points.get(from).time() + points.get(from + 1).time()) / 2;
        addPoint(time, valueAt(from, 0.5));
    }

    private void deleteSelection() {
        List<Integer> inner = selection.descendingSet().stream().filter(this::isInner).toList();
        if (inner.isEmpty()) return;
        for (int index : inner) points.remove(index);
        selection.clear();
        fitView();
        finishEdit();
    }

    private void finishEdit() {
        updateControls();
        redraw();
        onEdited.run();
    }

    private void updateControls() {
        updating = true;
        for (InterpolationType type : InterpolationType.values()) {
            interpolationButtons[type.ordinal()].setSelected(type == interpolation);
        }
        updating = false;
        boolean single = selection.size() == 1;
        timeField.setDisable(!single || !isInner(selection.first()));
        valueField.setDisable(!single);
        if (single) {
            Point point = points.get(selection.first());
            timeField.showValue(round(point.time() * 100, 3));
            valueField.showValue(point.value());
        }
        deleteButton.setDisable(selection.stream().noneMatch(this::isInner));
    }

    private static double round(double value, int decimals) {
        double factor = Math.pow(10, decimals);
        return Math.round(value * factor) / factor;
    }

    // --------
    // Mouse --
    // --------

    private void onPressed(MouseEvent event) {
        if (event.getButton() != MouseButton.PRIMARY) return;
        plot.requestFocus();
        pressX = event.getX();
        pressY = event.getY();
        int index = pointAt(pressX, pressY);
        if (index < 0) {
            dragStart = null;
            if (event.getClickCount() == 2) {
                addPoint(round(timeOf(pressX), 3), roundValue(valueOf(pressY)));
                return;
            }
            if (!event.isShiftDown()) selection.clear();
        } else {
            if (event.isShiftDown() && selection.contains(index)) {
                selection.remove(index);
            } else {
                if (!event.isShiftDown() && !selection.contains(index)) selection.clear();
                selection.add(index);
            }
            dragStart = List.copyOf(points);
        }
        updateControls();
        redraw();
    }

    private void onDragged(MouseEvent event) {
        if (event.getButton() != MouseButton.PRIMARY) return;
        if (dragStart != null) {
            dragSelection(event.getX(), event.getY());
            return;
        }
        selectionRectangle.setX(Math.min(pressX, event.getX()));
        selectionRectangle.setY(Math.min(pressY, event.getY()));
        selectionRectangle.setWidth(Math.abs(event.getX() - pressX));
        selectionRectangle.setHeight(Math.abs(event.getY() - pressY));
        selectionRectangle.setVisible(true);
    }

    private void dragSelection(double x, double y) {
        // A shaky click is not a drag
        if (Math.hypot(x - pressX, y - pressY) < 3 && points.equals(dragStart)) return;
        double deltaTime = timeOf(x) - timeOf(pressX);
        double deltaValue = valueOf(y) - valueOf(pressY);

        // No point gets past one that is not moved, so the order stays
        for (int index : selection) {
            if (!isInner(index)) continue;
            int previous = index - 1;
            while (selection.contains(previous) && isInner(previous)) previous--;
            int next = index + 1;
            while (selection.contains(next) && isInner(next)) next++;
            double time = dragStart.get(index).time();
            deltaTime = Math.clamp(deltaTime, Math.min(0, dragStart.get(previous).time() - time),
                    Math.max(0, dragStart.get(next).time() - time));
        }
        for (int index : selection) {
            Point start = dragStart.get(index);
            double time = isInner(index) && deltaTime != 0
                    ? Math.clamp(round(start.time() + deltaTime, 3), 0, 1) : start.time();
            points.set(index, new Point(time, limit(roundValue(start.value() + deltaValue))));
        }
        finishEdit();
    }

    private void onReleased(MouseEvent event) {
        if (selectionRectangle.isVisible()) {
            for (int i = 0; i < points.size(); i++) {
                if (selectionRectangle.contains(xOf(points.get(i).time()), yOf(points.get(i).value()))) {
                    selection.add(i);
                }
            }
            selectionRectangle.setVisible(false);
            updateControls();
        }
        if (dragStart != null) fitView();
        dragStart = null;
        redraw();
    }

    private int pointAt(double x, double y) {
        for (int i = points.size() - 1; i >= 0; i--) {
            double distance = Math.hypot(xOf(points.get(i).time()) - x, yOf(points.get(i).value()) - y);
            if (distance <= POINT_RADIUS + 3) return i;
        }
        return -1;
    }

    /**
     * Rounds a value to what can be told apart in the view.
     */
    private double roundValue(double value) {
        int decimals = Math.clamp((int) Math.ceil(3 - Math.log10(Math.max(1e-6, viewMax - viewMin))), 0, 6);
        return round(value, decimals);
    }

    // -------
    // View --
    // -------

    private void fitView() {
        if (integers && maximum - minimum < 1000) {
            viewMin = minimum;
            viewMax = maximum;
            return;
        }
        double low = Collections.min(points.stream().map(Point::value).toList());
        double high = Collections.max(points.stream().map(Point::value).toList());
        double range = high - low;
        if (range == 0) range = Math.max(Math.abs(high), 1);
        viewMin = Math.max(minimum, low - range * 0.1);
        viewMax = Math.min(maximum, high + range * 0.1);
    }

    private double plotWidth() {
        return Math.max(1, plot.getWidth() - LABEL_WIDTH - PADDING);
    }

    private double plotHeight() {
        return Math.max(1, plot.getHeight() - PADDING * 2);
    }

    private double xOf(double time) {
        return LABEL_WIDTH + time * plotWidth();
    }

    private double yOf(double value) {
        return PADDING + (viewMax - value) / (viewMax - viewMin) * plotHeight();
    }

    private double timeOf(double x) {
        return (x - LABEL_WIDTH) / plotWidth();
    }

    private double valueOf(double y) {
        return viewMax - (y - PADDING) / plotHeight() * (viewMax - viewMin);
    }

    /**
     * The value on the way from a point to the next one.
     *
     * @param t from 0 at the point to 1 at the next one
     */
    private double valueAt(int index, double t) {
        double from = points.get(index).value();
        double to = points.get(index + 1).value();
        return switch (interpolation) {
            case LINEAR -> from + (to - from) * t;
            case SMOOTH -> from + (to - from) * (3 * t * t - 2 * t * t * t);
            case STEP -> from;
        };
    }

    private void redraw() {
        if (plot.getWidth() <= 0 || plot.getHeight() <= 0) return;
        gridLayer.getChildren().clear();
        for (int i = 0; i <= GRID_ROWS; i++) {
            double value = viewMin + (viewMax - viewMin) * i / GRID_ROWS;
            double y = yOf(value);
            addGridLine(LABEL_WIDTH, y, LABEL_WIDTH + plotWidth(), y);
            Label label = new Label(NumberField.format(roundLabel(value), false));
            label.getStyleClass().add("caption");
            label.setAlignment(Pos.CENTER_RIGHT);
            label.resizeRelocate(0, y - 8, LABEL_WIDTH - 6, 16);
            label.setManaged(false);
            gridLayer.getChildren().add(label);
        }
        for (int i = 0; i <= GRID_COLUMNS; i++) {
            double x = xOf((double) i / GRID_COLUMNS);
            addGridLine(x, PADDING, x, PADDING + plotHeight());
        }

        List<Double> line = new ArrayList<>();
        for (int i = 0; i < points.size() - 1; i++) {
            Point from = points.get(i);
            Point to = points.get(i + 1);
            int steps = interpolation == InterpolationType.SMOOTH ? SMOOTH_STEPS : 1;
            for (int step = 0; step <= steps; step++) {
                double t = (double) step / steps;
                line.add(xOf(from.time() + (to.time() - from.time()) * t));
                line.add(yOf(valueAt(i, t)));
            }
        }
        line.add(xOf(points.getLast().time()));
        line.add(yOf(points.getLast().value()));
        curve.getPoints().setAll(line);

        pointLayer.getChildren().clear();
        for (int i = 0; i < points.size(); i++) {
            boolean selected = selection.contains(i);
            Circle circle = new Circle(xOf(points.get(i).time()), yOf(points.get(i).value()),
                    selected ? POINT_RADIUS + 1 : POINT_RADIUS);
            circle.setStyle(selected ? "-fx-fill: -color-warning; -fx-stroke: white;"
                    : "-fx-fill: -color-accent-blue; -fx-stroke: white;");
            circle.setCursor(Cursor.HAND);
            pointLayer.getChildren().add(circle);
        }
    }

    private double roundLabel(double value) {
        double range = viewMax - viewMin;
        return round(value, range >= 100 ? 0 : range >= 10 ? 1 : 2);
    }

    private void addGridLine(double startX, double startY, double endX, double endY) {
        Line line = new Line(startX, startY, endX, endY);
        line.setStyle("-fx-stroke: -color-border-standard;");
        gridLayer.getChildren().add(line);
    }
}
