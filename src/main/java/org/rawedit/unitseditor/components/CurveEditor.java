package org.rawedit.unitseditor.components;

import javafx.beans.property.*;
import javafx.collections.FXCollections;
import javafx.collections.ListChangeListener;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.chart.LineChart;
import javafx.scene.chart.NumberAxis;
import javafx.scene.chart.XYChart;
import javafx.scene.control.*;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.VBox;
import org.rawedit.unitseditor.settings.Language;
import org.rawedit.unitseditor.util.CustomMath;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.ResourceBundle;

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

    private final ObjectProperty<XYChart.Data<Number, Number>> selectedPoint =
            new SimpleObjectProperty<>(null);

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
        initSelectedPointBinding();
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

        btnDelete.setOnAction(e -> deleteSelectedPoint());

        curveChart.setOnMouseClicked(event -> {
            if (event.getButton() == MouseButton.PRIMARY && btnAddPoint.isSelected()) {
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
                selectedPoint.set(newPoint);
            }
        });
    }

    private void initSelectedPointBinding() {
        selectedPoint.addListener((obs, old, point) -> {
            if (old != null && old.getNode() != null)
                old.getNode().getStyleClass().remove("chart-symbol-selected");

            if (point != null) {
                if (point.getNode() != null)
                    point.getNode().getStyleClass().add("chart-symbol-selected");
                spinnerTime.getValueFactory().setValue(point.getXValue().doubleValue());
                spinnerValue.getValueFactory().setValue(point.getYValue().doubleValue());
            }

            btnDelete.setDisable(
                    point == null
                            || point == points.getFirst()
                            || point == points.getLast()
            );

            // Sync interpolation buttons to selected point's outgoing segment type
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

    // ──────────────────
    // Point Management ─
    // ──────────────────

    private void addPoint(XYChart.Data<Number, Number> point) {
        int insertIndex = 0;
        for (int i = 0; i < points.size(); i++) {
            if (points.get(i).getXValue().doubleValue()
                    <= point.getXValue().doubleValue()) insertIndex = i + 1;
        }
        points.add(insertIndex, point);
        pointSeries.getData().add(insertIndex, point);
        pointInterpolation.put(point, InterpolationType.LINEAR);

        point.nodeProperty().addListener((obs, old, node) -> {
            if (node != null) attachNodeHandlers(point, node);
        });
        if (point.getNode() != null) {
            attachNodeHandlers(point, point.getNode());
        }

        refreshCurveSeries();
    }

    private void attachNodeHandlers(XYChart.Data<Number, Number> point, Node node) {
        node.setCursor(Cursor.HAND);
        node.setOnMouseClicked(e -> {
            if (e.getButton() == MouseButton.PRIMARY && btnSelect.isSelected()) {
                selectedPoint.set(point);
                e.consume();
            }
        });
        node.setOnMouseDragged(e -> {
            if (!btnSelect.isSelected()) return;
            boolean isEndpoint = point == points.getFirst() || point == points.getLast();
            double x = CustomMath.clamp(
                    xAxis.getValueForDisplay(
                            xAxis.sceneToLocal(e.getSceneX(), e.getSceneY()).getX()
                    ).doubleValue(), xMin.get(), xMax.get());
            double y = CustomMath.clamp(
                    yAxis.getValueForDisplay(
                            yAxis.sceneToLocal(e.getSceneX(), e.getSceneY()).getY()
                    ).doubleValue(), yMin.get(), yMax.get());
            if (!isEndpoint) point.setXValue(CustomMath.round(x, 1));
            point.setYValue(CustomMath.round(y, 2));
            if (selectedPoint.get() == point) {
                spinnerTime.getValueFactory().setValue(point.getXValue().doubleValue());
                spinnerValue.getValueFactory().setValue(point.getYValue().doubleValue());
            }
        });
        node.setOnMouseReleased(e -> {
            if (btnSelect.isSelected()) refreshCurveSeries();
        });
    }

    private void deleteSelectedPoint() {
        XYChart.Data<Number, Number> p = selectedPoint.get();
        if (p == null) return;
        pointSeries.getData().remove(p);
        points.remove(p);
        pointInterpolation.remove(p);
        selectedPoint.set(null);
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
        pointSeries.getData().clear();
        points.clear();
        pointInterpolation.clear();
        selectedPoint.set(null);
        for (XYChart.Data<Number, Number> p : newPoints) {
            int insertIndex = 0;
            for (int i = 0; i < points.size(); i++) {
                if (points.get(i).getXValue().doubleValue()
                        <= p.getXValue().doubleValue()) insertIndex = i + 1;
            }
            points.add(insertIndex, p);
            pointSeries.getData().add(insertIndex, p);
            pointInterpolation.put(p, InterpolationType.LINEAR);
            p.nodeProperty().addListener((obs, old, node) -> {
                if (node != null) attachNodeHandlers(p, node);
            });
            if (p.getNode() != null) attachNodeHandlers(p, p.getNode());
        }
        refreshCurveSeries();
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
