package org.rawedit.unitseditor.components;

import javafx.beans.property.*;
import javafx.collections.FXCollections;
import javafx.collections.ListChangeListener;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Bounds;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.chart.LineChart;
import javafx.scene.chart.NumberAxis;
import javafx.scene.chart.XYChart;
import javafx.scene.control.*;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.Pane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Rectangle;
import org.rawedit.unitseditor.settings.Language;
import org.rawedit.unitseditor.util.CustomMath;

import java.io.IOException;
import java.util.*;

public class CurveEditor extends VBox {

    public enum InterpolationType {LINEAR, SMOOTH, STEP}

    // ─────────────
    // Components ──
    // ─────────────

    @FXML
    private ComboBox<String> comboLockTo;
    @FXML
    private ToggleButton btnSelect;
    @FXML
    private ToggleButton btnAddPoint;
    @FXML
    private ToggleButton btnLinear;
    @FXML
    private ToggleButton btnSmooth;
    @FXML
    private ToggleButton btnStep;
    @FXML
    private Button btnDelete;
    @FXML
    private Spinner<Double> spinnerTime;
    @FXML
    private Spinner<Double> spinnerValue;
    @FXML
    private LineChart<Number, Number> curveChart;
    @FXML
    private NumberAxis xAxis;
    @FXML
    private NumberAxis yAxis;
    @FXML
    private Pane selectionOverlay;

    // ─────────────────────
    // Configurable Props ──
    // ─────────────────────

    private final DoubleProperty xMin = new SimpleDoubleProperty(this, "xMin", 0);
    private final DoubleProperty xMax = new SimpleDoubleProperty(this, "xMax", 100);
    private final DoubleProperty yMin = new SimpleDoubleProperty(this, "yMin", 0);
    private final DoubleProperty yMax = new SimpleDoubleProperty(this, "yMax", 1);
    private final DoubleProperty xStep = new SimpleDoubleProperty(this, "xStep", 10);
    private final DoubleProperty yStep = new SimpleDoubleProperty(this, "yStep", 0.5);

    // ─────────────
    // Attributes ──
    // ─────────────

    /**
     * Source-of-truth: the user's control points, sorted by X.
     */
    private final ObservableList<XYChart.Data<Number, Number>> points =
            FXCollections.observableArrayList();

    /**
     * Per-point interpolation type. Defines how the segment FROM this point TO the next point is drawn. The last
     * point's entry is unused.
     */
    private final Map<XYChart.Data<Number, Number>, InterpolationType> pointInterpolation =
            new HashMap<>();

    /**
     * Primary selected point — non-null only when exactly one point is selected.
     */
    private final ObjectProperty<XYChart.Data<Number, Number>> selectedPoint =
            new SimpleObjectProperty<>(null);

    /**
     * Full set of currently selected points (insertion-ordered).
     */
    private final Set<XYChart.Data<Number, Number>> selectedPoints = new LinkedHashSet<>();

    /**
     * Contains the interpolated display line. Symbols are hidden. Rebuilt on every change.
     */
    private XYChart.Series<Number, Number> curveSeries;

    /**
     * Contains only the interactive control point symbols. Line is hidden via CSS.
     */
    private XYChart.Series<Number, Number> pointSeries;

    /**
     * Toggle group for the interpolation buttons — stored to sync with selection.
     */
    private ToggleGroup interpGroup;

    /**
     * Prevents the toggle listener from firing when updating buttons programmatically.
     */
    private boolean updatingInterpToggle = false;

    // ─────────────────────────
    // Rectangle-selection state
    // ─────────────────────────

    private final Rectangle selectionRect = new Rectangle();
    private double rectDragStartX, rectDragStartY;

    /** True while a point-node drag is active — suppresses rect-selection logic. */
    private boolean isDraggingPoint = false;

    /** True if the last release ended a rect-selection — suppresses the clearing click. */
    private boolean wasRectSelection = false;

    // ─────────────────────
    // Multi-point drag state
    // ─────────────────────

    /** Chart-space start values of every selected point at drag-begin. */
    private final Map<XYChart.Data<Number, Number>, double[]> dragStartValues = new HashMap<>();

    /** Chart-space value of the *dragged* point at drag-start (for delta computation). */
    private double dragPointStartChartX, dragPointStartChartY;

    private ResourceBundle bundle;

    // ─────────────
    // Constructor ─
    // ─────────────

    public CurveEditor() {
        loadFXML();
        initialize();
    }

    // ──────────
    // Init ─────
    // ──────────

    private void initialize() {
        initAxisBindings();
        initChart();
        initSpinners();
        initToolbar();
        initSelectionBinding();
        initRectangleSelection();
    }

    private void initAxisBindings() {
        xAxis.lowerBoundProperty().bind(xMin);
        xAxis.upperBoundProperty().bind(xMax);
        xAxis.tickUnitProperty().bind(xStep);
        yAxis.lowerBoundProperty().bind(yMin);
        yAxis.upperBoundProperty().bind(yMax);
        yAxis.tickUnitProperty().bind(yStep);

        xMin.addListener((obs, old, val) -> clampAllPoints());
        xMax.addListener((obs, old, val) -> clampAllPoints());
        yMin.addListener((obs, old, val) -> clampAllPoints());
        yMax.addListener((obs, old, val) -> clampAllPoints());
    }

    private void initChart() {
        curveSeries = new XYChart.Series<>();
        curveSeries.setName("Curve");

        pointSeries = new XYChart.Series<>();
        pointSeries.setName("Points");

        // curveSeries first (index 0 = primary color), pointSeries second (index 1)
        curveChart.getData().add(curveSeries);
        curveChart.getData().add(pointSeries);

        // Hide the connecting line of pointSeries — symbols only
        pointSeries.nodeProperty().addListener((obs, old, node) -> {
            if (node != null) node.setStyle("-fx-stroke: transparent;");
        });
        if (pointSeries.getNode() != null)
            pointSeries.getNode().setStyle("-fx-stroke: transparent;");

        // Auto-hide all symbol nodes that appear in curveSeries
        curveSeries.getData().addListener((ListChangeListener<XYChart.Data<Number, Number>>) c -> {
            while (c.next()) {
                if (c.wasAdded()) {
                    for (XYChart.Data<Number, Number> d : c.getAddedSubList()) {
                        hideNodeWhenReady(d);
                    }
                }
            }
        });

        addPoint(new XYChart.Data<>(xMin.get(), yMax.get()));
        addPoint(new XYChart.Data<>(xMax.get(), yMax.get()));
    }

    private void initSpinners() {
        spinnerTime.setValueFactory(new SpinnerValueFactory.DoubleSpinnerValueFactory(
                xMin.get(), xMax.get(), xMin.get(), 0.1));
        spinnerValue.setValueFactory(new SpinnerValueFactory.DoubleSpinnerValueFactory(
                yMin.get(), yMax.get(), yMin.get(), 0.01));

        xMin.addListener((obs, old, val) -> getTimeFactory().setMin(val.doubleValue()));
        xMax.addListener((obs, old, val) -> getTimeFactory().setMax(val.doubleValue()));
        yMin.addListener((obs, old, val) -> getValueFactory().setMin(val.doubleValue()));
        yMax.addListener((obs, old, val) -> getValueFactory().setMax(val.doubleValue()));

        spinnerTime.valueProperty().addListener((obs, old, val) -> {
            XYChart.Data<Number, Number> p = selectedPoint.get();
            if (p != null) {
                p.setXValue(val);
                refreshCurveSeries();
            }
        });
        spinnerValue.valueProperty().addListener((obs, old, val) -> {
            XYChart.Data<Number, Number> p = selectedPoint.get();
            if (p != null) {
                p.setYValue(val);
                refreshCurveSeries();
            }
        });
    }

    private void initToolbar() {
        ToggleGroup modeGroup = new ToggleGroup();
        btnSelect.setToggleGroup(modeGroup);
        btnAddPoint.setToggleGroup(modeGroup);
        modeGroup.selectToggle(btnSelect);
        modeGroup.selectedToggleProperty().addListener((obs, old, val) -> {
            if (val == null) modeGroup.selectToggle(old);
        });

        interpGroup = new ToggleGroup();
        btnLinear.setToggleGroup(interpGroup);
        btnSmooth.setToggleGroup(interpGroup);
        btnStep.setToggleGroup(interpGroup);
        // No default selection — reflects selected point's type
        interpGroup.selectedToggleProperty().addListener((obs, old, val) -> {
            if (updatingInterpToggle) return;
            if (val == null) {
                interpGroup.selectToggle(old);
                return;
            }
            XYChart.Data<Number, Number> p = selectedPoint.get();
            if (p == null || p == points.getLast()) return;
            pointInterpolation.put(p, toggleToInterpolationType(val));
            refreshCurveSeries();
        });

        btnDelete.setOnAction(e -> deleteSelectedPoints());

        curveChart.setOnMouseClicked(event -> {
            if (event.getButton() == MouseButton.PRIMARY) {
                if (btnAddPoint.isSelected()) {
                    double x = CustomMath.clamp(
                            xAxis.getValueForDisplay(
                                    xAxis.sceneToLocal(event.getSceneX(), event.getSceneY()).getX()
                            ).doubleValue(), xMin.get(), xMax.get());
                    double y = CustomMath.clamp(
                            yAxis.getValueForDisplay(
                                    yAxis.sceneToLocal(event.getSceneX(), event.getSceneY()).getY()
                            ).doubleValue(), yMin.get(), yMax.get());
                    XYChart.Data<Number, Number> newPoint = new XYChart.Data<>(
                            CustomMath.round(x, 1), CustomMath.round(y, 2));
                    addPoint(newPoint);
                    setSelectedPoints(Set.of(newPoint));
                } else if (btnSelect.isSelected() && !wasRectSelection) {
                    // Click on empty chart space → clear selection
                    clearSelection();
                }
                wasRectSelection = false;
            }
        });
    }

    private void initSelectionBinding() {
        // Sync interpolation buttons whenever the primary selected point changes
        selectedPoint.addListener((obs, old, point) -> {
            boolean hasOutgoing = point != null && point != points.getLast();
            btnLinear.setDisable(!hasOutgoing);
            btnSmooth.setDisable(!hasOutgoing);
            btnStep.setDisable(!hasOutgoing);

            updatingInterpToggle = true;
            if (hasOutgoing) {
                InterpolationType type = pointInterpolation.getOrDefault(
                        point, InterpolationType.LINEAR);
                interpGroup.selectToggle(switch (type) {
                    case LINEAR -> btnLinear;
                    case SMOOTH -> btnSmooth;
                    case STEP -> btnStep;
                });
            } else {
                interpGroup.selectToggle(null);
            }
            updatingInterpToggle = false;
        });
    }

    private void initRectangleSelection() {
        selectionRect.getStyleClass().add("curve-selection-rect");
        selectionRect.setVisible(false);
        selectionRect.setMouseTransparent(true);
        selectionOverlay.getChildren().add(selectionRect);

        curveChart.setOnMousePressed(e -> {
            if (!btnSelect.isSelected() || e.getButton() != MouseButton.PRIMARY) return;
            rectDragStartX = e.getX();
            rectDragStartY = e.getY();
            selectionRect.setX(rectDragStartX);
            selectionRect.setY(rectDragStartY);
            selectionRect.setWidth(0);
            selectionRect.setHeight(0);
            selectionRect.setVisible(false);
            wasRectSelection = false;
        });

        curveChart.setOnMouseDragged(e -> {
            if (!btnSelect.isSelected() || isDraggingPoint || e.getButton() != MouseButton.PRIMARY)
                return;
            double x = e.getX();
            double y = e.getY();
            double rx = Math.min(rectDragStartX, x);
            double ry = Math.min(rectDragStartY, y);
            double rw = Math.abs(x - rectDragStartX);
            double rh = Math.abs(y - rectDragStartY);
            selectionRect.setX(rx);
            selectionRect.setY(ry);
            selectionRect.setWidth(rw);
            selectionRect.setHeight(rh);
            selectionRect.setVisible(rw > 3 || rh > 3);
        });

        curveChart.setOnMouseReleased(e -> {
            isDraggingPoint = false;
            if (selectionRect.isVisible()) {
                wasRectSelection = true;
                selectPointsInRect();
                selectionRect.setVisible(false);
            }
        });
    }

    // ─────────────────────
    // Selection Management ─
    // ─────────────────────

    private void setSelectedPoints(Collection<XYChart.Data<Number, Number>> newSelection) {
        for (XYChart.Data<Number, Number> p : selectedPoints) {
            if (p.getNode() != null)
                p.getNode().getStyleClass().remove("chart-symbol-selected");
        }
        selectedPoints.clear();
        selectedPoints.addAll(newSelection);

        for (XYChart.Data<Number, Number> p : selectedPoints) {
            if (p.getNode() != null && !p.getNode().getStyleClass().contains("chart-symbol-selected"))
                p.getNode().getStyleClass().add("chart-symbol-selected");
        }

        selectedPoint.set(selectedPoints.size() == 1 ? selectedPoints.iterator().next() : null);
        updateUIForSelection();
    }

    private void clearSelection() {
        setSelectedPoints(Collections.emptyList());
    }

    private void addToSelection(XYChart.Data<Number, Number> point) {
        Set<XYChart.Data<Number, Number>> newSel = new LinkedHashSet<>(selectedPoints);
        newSel.add(point);
        setSelectedPoints(newSel);
    }

    private void removeFromSelection(XYChart.Data<Number, Number> point) {
        Set<XYChart.Data<Number, Number>> newSel = new LinkedHashSet<>(selectedPoints);
        newSel.remove(point);
        setSelectedPoints(newSel);
    }

    private void selectPointsInRect() {
        Bounds rectInOverlay = selectionRect.getBoundsInParent();
        Bounds rectInScene = selectionOverlay.localToScene(rectInOverlay);

        Set<XYChart.Data<Number, Number>> inRect = new LinkedHashSet<>();
        for (XYChart.Data<Number, Number> p : points) {
            Node node = p.getNode();
            if (node == null) continue;
            Bounds nodeInScene = node.localToScene(node.getBoundsInLocal());
            double cx = nodeInScene.getCenterX();
            double cy = nodeInScene.getCenterY();
            if (rectInScene.contains(cx, cy)) inRect.add(p);
        }
        setSelectedPoints(inRect);
    }

    private void updateUIForSelection() {
        boolean singleSelection = selectedPoints.size() == 1;
        XYChart.Data<Number, Number> p = singleSelection ? selectedPoints.iterator().next() : null;

        spinnerTime.setDisable(!singleSelection);
        spinnerValue.setDisable(!singleSelection);

        if (singleSelection && p != null) {
            spinnerTime.getValueFactory().setValue(p.getXValue().doubleValue());
            spinnerValue.getValueFactory().setValue(p.getYValue().doubleValue());
        }

        boolean canDelete = selectedPoints.stream().anyMatch(
                pt -> pt != points.getFirst() && pt != points.getLast());
        btnDelete.setDisable(!canDelete);
    }

    // ───────────────────
    // Point Management ──
    // ───────────────────

    private void addPoint(XYChart.Data<Number, Number> point) {
        addData(point);
        if (point.getNode() != null) {
            attachNodeHandlers(point, point.getNode());
        }

        refreshCurveSeries();
    }

    private void attachNodeHandlers(XYChart.Data<Number, Number> point, Node node) {
        node.setCursor(Cursor.HAND);

        node.setOnMousePressed(e -> {
            if (!btnSelect.isSelected() || e.getButton() != MouseButton.PRIMARY) return;
            isDraggingPoint = true;

            // Ensure the clicked point is part of the selection
            if (!selectedPoints.contains(point)) {
                if (e.isShiftDown()) addToSelection(point);
                else setSelectedPoints(Set.of(point));
            }

            // Save chart-space start values of all selected points for delta-drag
            dragPointStartChartX = point.getXValue().doubleValue();
            dragPointStartChartY = point.getYValue().doubleValue();
            dragStartValues.clear();
            for (XYChart.Data<Number, Number> sp : selectedPoints) {
                dragStartValues.put(sp, new double[]{
                        sp.getXValue().doubleValue(),
                        sp.getYValue().doubleValue()
                });
            }
        });

        node.setOnMouseClicked(e -> {
            if (e.getButton() == MouseButton.PRIMARY && btnSelect.isSelected()) {
                if (e.isShiftDown()) {
                    if (selectedPoints.contains(point)) removeFromSelection(point);
                    else addToSelection(point);
                } else {
                    setSelectedPoints(Set.of(point));
                }
                e.consume();
            }
        });

        node.setOnMouseDragged(e -> {
            if (!btnSelect.isSelected()) return;

            // Current mouse position in chart space
            double currentChartX = xAxis.getValueForDisplay(
                    xAxis.sceneToLocal(e.getSceneX(), e.getSceneY()).getX()).doubleValue();
            double currentChartY = yAxis.getValueForDisplay(
                    yAxis.sceneToLocal(e.getSceneX(), e.getSceneY()).getY()).doubleValue();

            // Delta relative to the dragged point's start position
            double dx = currentChartX - dragPointStartChartX;
            double dy = currentChartY - dragPointStartChartY;

            // Apply the same delta to every selected point
            for (XYChart.Data<Number, Number> sp : selectedPoints) {
                double[] start = dragStartValues.get(sp);
                if (start == null) continue;
                boolean isEndpoint = sp == points.getFirst() || sp == points.getLast();
                if (!isEndpoint)
                    sp.setXValue(CustomMath.round(
                            CustomMath.clamp(start[0] + dx, xMin.get(), xMax.get()), 1));
                sp.setYValue(CustomMath.round(
                        CustomMath.clamp(start[1] + dy, yMin.get(), yMax.get()), 2));
            }

            // Keep spinners in sync for single-selection drags
            if (selectedPoints.size() == 1 && selectedPoints.contains(point)) {
                spinnerTime.getValueFactory().setValue(point.getXValue().doubleValue());
                spinnerValue.getValueFactory().setValue(point.getYValue().doubleValue());
            }
        });

        node.setOnMouseReleased(e -> {
            if (btnSelect.isSelected()) refreshCurveSeries();
        });
    }

    private void deleteSelectedPoints() {
        List<XYChart.Data<Number, Number>> toDelete = selectedPoints.stream()
                .filter(p -> p != points.getFirst() && p != points.getLast())
                .toList();
        for (XYChart.Data<Number, Number> p : toDelete) {
            pointSeries.getData().remove(p);
            points.remove(p);
            pointInterpolation.remove(p);
        }
        clearSelection();
        refreshCurveSeries();
    }

    private void clampAllPoints() {
        for (XYChart.Data<Number, Number> p : points) {
            p.setXValue(CustomMath.clamp(p.getXValue().doubleValue(), xMin.get(), xMax.get()));
            p.setYValue(CustomMath.clamp(p.getYValue().doubleValue(), yMin.get(), yMax.get()));
        }
        refreshCurveSeries();
    }

    // ──────────────────────
    // Curve Interpolation ──
    // ──────────────────────

    private void refreshCurveSeries() {
        curveSeries.getData().setAll(buildDisplayData());
    }

    private List<XYChart.Data<Number, Number>> buildDisplayData() {
        List<XYChart.Data<Number, Number>> result = new ArrayList<>();
        int n = points.size();
        for (int i = 0; i < n - 1; i++) {
            InterpolationType type = pointInterpolation.getOrDefault(
                    points.get(i), InterpolationType.LINEAR);
            switch (type) {
                case LINEAR -> appendLinearSegment(result, i);
                case SMOOTH -> appendSmoothSegment(result, i);
                case STEP -> appendStepSegment(result, i);
            }
        }
        if (!points.isEmpty()) {
            result.add(new XYChart.Data<>(
                    points.getLast().getXValue(), points.getLast().getYValue()));
        }
        return result;
    }

    private void appendLinearSegment(List<XYChart.Data<Number, Number>> result, int i) {
        result.add(new XYChart.Data<>(points.get(i).getXValue(), points.get(i).getYValue()));
    }

    private void appendStepSegment(List<XYChart.Data<Number, Number>> result, int i) {
        double x1 = points.get(i).getXValue().doubleValue();
        double y1 = points.get(i).getYValue().doubleValue();
        double x2 = points.get(i + 1).getXValue().doubleValue();
        result.add(new XYChart.Data<>(x1, y1));
        result.add(new XYChart.Data<>(x2, y1));
    }

    private void appendSmoothSegment(List<XYChart.Data<Number, Number>> result, int i) {
        double x1 = points.get(i).getXValue().doubleValue();
        double y1 = points.get(i).getYValue().doubleValue();
        double x2 = points.get(i + 1).getXValue().doubleValue();
        double y2 = points.get(i + 1).getYValue().doubleValue();

        // Hermite interpolation with zero tangents at both endpoints = smoothstep
        // y = y1 + (y2 - y1) * (3t² - 2t³)  where t = (x - x1) / (x2 - x1)
        int SAMPLES = 20;
        for (int j = 0; j < SAMPLES; j++) {
            double t = (double) j / SAMPLES;
            double smooth = 3 * t * t - 2 * t * t * t;
            result.add(new XYChart.Data<>(
                    x1 + (x2 - x1) * t,
                    y1 + (y2 - y1) * smooth));
        }
    }

    private void hideNodeWhenReady(XYChart.Data<Number, Number> d) {
        if (d.getNode() != null) {
            d.getNode().setVisible(false);
            return;
        }
        d.nodeProperty().addListener((obs, old, node) -> {
            if (node != null) node.setVisible(false);
        });
    }

    // ──────────────
    // Public API ───
    // ──────────────

    public ObservableList<XYChart.Data<Number, Number>> getPoints() {
        return FXCollections.unmodifiableObservableList(points);
    }

    public InterpolationType getPointInterpolationType(XYChart.Data<Number, Number> point) {
        return pointInterpolation.getOrDefault(point, InterpolationType.LINEAR);
    }

    public void setPointInterpolationType(XYChart.Data<Number, Number> point,
                                          InterpolationType type) {
        if (points.contains(point)) {
            pointInterpolation.put(point, type);
            refreshCurveSeries();
        }
    }

    public ObjectProperty<XYChart.Data<Number, Number>> selectedPointProperty() {
        return selectedPoint;
    }

    public XYChart.Data<Number, Number> getSelectedPoint() {
        return selectedPoint.get();
    }

    public void setPoints(ObservableList<XYChart.Data<Number, Number>> newPoints) {
        clearSelection();
        pointSeries.getData().clear();
        points.clear();
        pointInterpolation.clear();
        for (XYChart.Data<Number, Number> p : newPoints) {
            addData(p);
            if (p.getNode() != null) attachNodeHandlers(p, p.getNode());
        }
        refreshCurveSeries();
    }

    private void addData(XYChart.Data<Number, Number> p) {
        int insertIndex = 0;
        for (int i = 0; i < points.size(); i++) {
            if (points.get(i).getXValue().doubleValue()
                    <= p.getXValue().doubleValue()) insertIndex = i + 1;
        }
        points.add(insertIndex, p);
        pointSeries.getData().add(insertIndex, p);
        pointInterpolation.put(p, InterpolationType.LINEAR);
        p.nodeProperty().addListener((obs, old, node) -> {
            if (node != null) {
                attachNodeHandlers(p, node);
                // Restore selection style if this point is already selected
                if (selectedPoints.contains(p) && !node.getStyleClass().contains("chart-symbol-selected"))
                    node.getStyleClass().add("chart-symbol-selected");
            }
        });
    }

    public double getXMin() {
        return xMin.get();
    }

    public void setXMin(double v) {
        xMin.set(v);
    }

    public DoubleProperty xMinProperty() {
        return xMin;
    }

    public double getXMax() {
        return xMax.get();
    }

    public void setXMax(double v) {
        xMax.set(v);
    }

    public DoubleProperty xMaxProperty() {
        return xMax;
    }

    public double getYMin() {
        return yMin.get();
    }

    public void setYMin(double v) {
        yMin.set(v);
    }

    public DoubleProperty yMinProperty() {
        return yMin;
    }

    public double getYMax() {
        return yMax.get();
    }

    public void setYMax(double v) {
        yMax.set(v);
    }

    public DoubleProperty yMaxProperty() {
        return yMax;
    }

    public double getXStep() {
        return xStep.get();
    }

    public void setXStep(double v) {
        xStep.set(v);
    }

    public DoubleProperty xStepProperty() {
        return xStep;
    }

    public double getYStep() {
        return yStep.get();
    }

    public void setYStep(double v) {
        yStep.set(v);
    }

    public DoubleProperty yStepProperty() {
        return yStep;
    }

    // ───────
    // Util ──
    // ───────

    private InterpolationType toggleToInterpolationType(Toggle toggle) {
        if (toggle == btnSmooth) return InterpolationType.SMOOTH;
        if (toggle == btnStep) return InterpolationType.STEP;
        return InterpolationType.LINEAR;
    }

    private SpinnerValueFactory.DoubleSpinnerValueFactory getTimeFactory() {
        return (SpinnerValueFactory.DoubleSpinnerValueFactory) spinnerTime.getValueFactory();
    }

    private SpinnerValueFactory.DoubleSpinnerValueFactory getValueFactory() {
        return (SpinnerValueFactory.DoubleSpinnerValueFactory) spinnerValue.getValueFactory();
    }

    // ───────
    // FXML ──
    // ───────

    private void loadFXML() {
        FXMLLoader loader = new FXMLLoader(
                getClass().getClassLoader().getResource(
                        "org/rawedit/unitseditor/components/curve_editor.fxml")
        );
        bundle = ResourceBundle.getBundle(
                "org/rawedit/unitseditor/bundle/components/curve_editor",
                Language.getLocale(), getClass().getClassLoader());
        loader.setResources(bundle);
        loader.setController(this);

        try {
            VBox root = loader.load();
            getChildren().setAll(root.getChildren());
            getStyleClass().setAll(root.getStyleClass());
        } catch (IOException e) {
            throw new RuntimeException("Failed to load curve_editor.fxml", e);
        }
    }
}
