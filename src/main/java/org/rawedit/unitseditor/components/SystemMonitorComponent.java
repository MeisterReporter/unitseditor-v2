package org.rawedit.unitseditor.components;

import com.sun.management.OperatingSystemMXBean;
import javafx.animation.AnimationTimer;
import javafx.beans.value.ChangeListener;
import javafx.scene.chart.LineChart;
import javafx.scene.chart.NumberAxis;
import javafx.scene.chart.XYChart;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.VBox;
import org.rawedit.unitseditor.petroglyph.files.alamo.renderer.GLContext;
import org.rawedit.unitseditor.settings.Language;

import java.lang.management.ManagementFactory;
import java.util.ResourceBundle;
import java.util.concurrent.TimeUnit;

public class SystemMonitorComponent extends ScrollPane {

    private static final int MAX_DATA_POINTS = 60; // 60 seconds history
    private static final long UPDATE_INTERVAL_NS = TimeUnit.MILLISECONDS.toNanos(1000); // 1 second

    private ResourceBundle bundle;

    private VBox container;
    
    private LineChart<Number, Number> ramChart;
    private LineChart<Number, Number> cpuChart;
    private LineChart<Number, Number> gpuChart;

    private XYChart.Series<Number, Number> ramSeries;
    private XYChart.Series<Number, Number> cpuSeries;
    private XYChart.Series<Number, Number> gpuSeries;

    private Runtime runtime;
    private OperatingSystemMXBean osBean;
    private GLContext glContext;

    private long startTime;
    private long lastUpdate = 0;
    private int timeCounter = 0;

    private AnimationTimer updateTimer;
    private boolean isMonitoring = false;

    private ChangeListener<Boolean> visibilityListener;
    private ChangeListener<Boolean> sceneVisibilityListener;

    public SystemMonitorComponent() {
        super(); // Spacing between charts
        
        this.container = new VBox(10);
        this.container.setPrefHeight(600);
        this.setContent(container);
        this.setHbarPolicy(ScrollBarPolicy.NEVER);
        this.setFitToWidth(true);

        this.bundle = ResourceBundle.getBundle("org/rawedit/unitseditor/bundle/components",
                Language.getLocale(), getClass().getClassLoader());

        glContext = GLContext.getInstance();
        glContext.init();

        runtime = Runtime.getRuntime();
        osBean = ManagementFactory.getPlatformMXBean(OperatingSystemMXBean.class);
        startTime = System.currentTimeMillis();

        initializeCharts();
        initializeVisibilityListeners();
    }

    private void initializeCharts() {
        Label title = new Label(bundle.getString("system_monitor.title"));
        title.setMaxWidth(Double.MAX_VALUE);
        title.setStyle("-fx-padding: 8;");
        title.getStyleClass().add("page-header");

        // RAM Chart
        NumberAxis ramXAxis = new NumberAxis();
        ramXAxis.setLabel(bundle.getString("system_monitor.time"));
        ramXAxis.setAutoRanging(false);
        ramXAxis.setLowerBound(0);
        ramXAxis.setUpperBound(MAX_DATA_POINTS);
        ramXAxis.setTickUnit(10);

        NumberAxis ramYAxis = new NumberAxis();
        ramYAxis.setLabel(bundle.getString("system_monitor.ram_usage"));
        ramYAxis.setAutoRanging(true);

        ramChart = new LineChart<>(ramXAxis, ramYAxis);
        ramChart.setTitle(bundle.getString("system_monitor.ram_usage_title"));
        ramChart.setCreateSymbols(false);
        ramChart.setLegendVisible(false);
        ramChart.setAnimated(false);

        ramSeries = new XYChart.Series<>();
        ramSeries.setName(bundle.getString("system_monitor.ram"));
        ramChart.getData().add(ramSeries);

        // CPU Chart
        NumberAxis cpuXAxis = new NumberAxis();
        cpuXAxis.setLabel(bundle.getString("system_monitor.time"));
        cpuXAxis.setAutoRanging(false);
        cpuXAxis.setLowerBound(0);
        cpuXAxis.setUpperBound(MAX_DATA_POINTS);
        cpuXAxis.setTickUnit(10);

        NumberAxis cpuYAxis = new NumberAxis();
        cpuYAxis.setLabel(bundle.getString("system_monitor.cpu_usage"));
        cpuYAxis.setAutoRanging(false);
        cpuYAxis.setLowerBound(0);
        cpuYAxis.setUpperBound(100);
        cpuYAxis.setTickUnit(25);

        cpuChart = new LineChart<>(cpuXAxis, cpuYAxis);
        cpuChart.setTitle(bundle.getString("system_monitor.cpu_usage_title"));
        cpuChart.setCreateSymbols(false);
        cpuChart.setLegendVisible(false);
        cpuChart.setAnimated(false);

        cpuSeries = new XYChart.Series<>();
        cpuSeries.setName(bundle.getString("system_monitor.cpu"));
        cpuChart.getData().add(cpuSeries);

        // GPU Chart
        NumberAxis gpuXAxis = new NumberAxis();
        gpuXAxis.setLabel(bundle.getString("system_monitor.time"));
        gpuXAxis.setAutoRanging(false);
        gpuXAxis.setLowerBound(0);
        gpuXAxis.setUpperBound(MAX_DATA_POINTS);
        gpuXAxis.setTickUnit(10);

        double maxGPU = glContext.getGpuMaxMB();
        NumberAxis gpuYAxis = new NumberAxis();
        gpuYAxis.setLabel(bundle.getString("system_monitor.gpu_usage"));
        gpuYAxis.setAutoRanging(false);
        gpuYAxis.setLowerBound(0);
        gpuYAxis.setUpperBound(maxGPU);
        gpuYAxis.setTickUnit(maxGPU / 4.0);

        gpuChart = new LineChart<>(gpuXAxis, gpuYAxis);
        gpuChart.setTitle(bundle.getString("system_monitor.gpu_usage_title"));
        gpuChart.setCreateSymbols(false);
        gpuChart.setLegendVisible(false);
        gpuChart.setAnimated(false);

        gpuSeries = new XYChart.Series<>();
        gpuSeries.setName(bundle.getString("system_monitor.gpu"));
        gpuChart.getData().add(gpuSeries);

        // Add all charts to VBox
        this.container.getChildren().addAll(title, ramChart, cpuChart, gpuChart);
    }

    private void initializeVisibilityListeners() {
        // Listen to visibility changes
        visibilityListener = (observable, oldValue, newValue) -> {
            updateMonitoringState();
        };

        // Listen to scene changes
        sceneVisibilityListener = (observable, oldValue, newValue) -> {
            updateMonitoringState();
        };

        // Attach listeners
        this.visibleProperty().addListener(visibilityListener);
        this.sceneProperty().addListener((observable, oldScene, newScene) -> {
            if (oldScene != null && oldScene.getWindow() != null) {
                oldScene.getWindow().showingProperty().removeListener(sceneVisibilityListener);
            }
            if (newScene != null && newScene.getWindow() != null) {
                newScene.getWindow().showingProperty().addListener(sceneVisibilityListener);
            }
            updateMonitoringState();
        });

        // Check initial state
        updateMonitoringState();
    }

    private void updateMonitoringState() {
        boolean shouldMonitor = isVisible() &&
                getScene() != null &&
                getScene().getWindow() != null &&
                getScene().getWindow().isShowing();

        if (shouldMonitor && !isMonitoring) {
            startMonitoring();
        } else if (!shouldMonitor && isMonitoring) {
            stopMonitoring();
        }
    }

    private void startMonitoring() {
        if (isMonitoring) {
            return;
        }

        isMonitoring = true;

        updateTimer = new AnimationTimer() {
            @Override
            public void handle(long now) {
                if (now - lastUpdate >= UPDATE_INTERVAL_NS) {
                    updateCharts();
                    lastUpdate = now;
                }
            }
        };
        updateTimer.start();
    }

    private void stopMonitoring() {
        if (!isMonitoring) {
            return;
        }

        isMonitoring = false;

        if (updateTimer != null) {
            updateTimer.stop();
            updateTimer = null;
        }
    }

    private void updateCharts() {
        // RAM calculation
        long totalMemory = runtime.totalMemory();
        long freeMemory = runtime.freeMemory();
        long usedMemory = totalMemory - freeMemory;
        double ramUsageMB = usedMemory / (1024.0 * 1024.0);

        // CPU calculation
        double cpuUsagePercent = osBean.getProcessCpuLoad() * 100;
        if (cpuUsagePercent < 0) {
            cpuUsagePercent = 0; // First measurement can return -1
        }

        // GPU calculation (placeholder - see below for LWJGL integration)
        double gpuUsageMB = getGPUUsage();

        // Add data to series
        ramSeries.getData().add(new XYChart.Data<>(timeCounter, ramUsageMB));
        cpuSeries.getData().add(new XYChart.Data<>(timeCounter, cpuUsagePercent));
        gpuSeries.getData().add(new XYChart.Data<>(timeCounter, gpuUsageMB));

        // Remove old data points
        if (ramSeries.getData().size() > MAX_DATA_POINTS) {
            ramSeries.getData().removeFirst();
            cpuSeries.getData().removeFirst();
            gpuSeries.getData().removeFirst();

            // Shift X-axis
            NumberAxis ramXAxis = (NumberAxis) ramChart.getXAxis();
            NumberAxis cpuXAxis = (NumberAxis) cpuChart.getXAxis();
            NumberAxis gpuXAxis = (NumberAxis) gpuChart.getXAxis();

            ramXAxis.setLowerBound(timeCounter - MAX_DATA_POINTS);
            ramXAxis.setUpperBound(timeCounter);
            cpuXAxis.setLowerBound(timeCounter - MAX_DATA_POINTS);
            cpuXAxis.setUpperBound(timeCounter);
            gpuXAxis.setLowerBound(timeCounter - MAX_DATA_POINTS);
            gpuXAxis.setUpperBound(timeCounter);
        }

        timeCounter++;
    }

    /**
     * Query GPU usage with LWJGL This method must be called from OpenGL context
     */
    private double getGPUUsage() {
        return glContext.getGpuUsageMB();
    }

    /**
     * Stop monitoring and release resources
     */
    public void dispose() {
        stopMonitoring();

        // Remove listeners
        this.visibleProperty().removeListener(visibilityListener);
        if (getScene() != null && getScene().getWindow() != null) {
            getScene().getWindow().showingProperty().removeListener(sceneVisibilityListener);
        }
    }

    /**
     * Manually resume monitoring (if component is visible)
     */
    public void resume() {
        updateMonitoringState();
    }

    /**
     * Check if currently monitoring
     */
    public boolean isMonitoring() {
        return isMonitoring;
    }
}