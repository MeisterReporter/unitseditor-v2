package org.rawedit.unitseditor.components.editors.alamo;

import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;

import java.util.function.IntConsumer;

/**
 * Shows how the numbers of an animation channel change over time, X in red, Y in green and Z in blue. A click or drag
 * goes to a frame.
 */
public class TrackGraph extends Region {

    private static final Color[] COLORS = {Color.rgb(230, 90, 90), Color.rgb(100, 200, 100), Color.rgb(100, 145, 245)};
    private static final Color TEXT = Color.gray(0.65);
    private static final Color AXIS = Color.gray(0.3);
    private static final Color PLAYHEAD = Color.rgb(255, 180, 60);
    private static final double PADDING = 10;
    private static final double TITLE_HEIGHT = 14;
    private static final double LABEL_WIDTH = 48;

    private final Canvas canvas = new Canvas();
    /**
     * One row per component with a value per frame.
     */
    private float[][] values = new float[0][];
    private String title = "";
    private int frameCount;
    private double frame;

    public TrackGraph(IntConsumer onFrameSelected) {
        getChildren().add(canvas);
        setMinHeight(60);
        setPrefHeight(110);
        setOnMousePressed(event -> onFrameSelected.accept(frameAt(event.getX())));
        setOnMouseDragged(event -> onFrameSelected.accept(frameAt(event.getX())));
    }

    /**
     * @param values one row per component with a value per frame, or a single one if it never changes
     */
    public void setValues(String title, float[][] values, int frameCount) {
        this.title = title;
        this.values = values;
        this.frameCount = frameCount;
        redraw();
    }

    public void setFrame(double frame) {
        this.frame = frame;
        redraw();
    }

    @Override
    protected void layoutChildren() {
        canvas.setWidth(getWidth());
        canvas.setHeight(getHeight());
        redraw();
    }

    private int frameAt(double x) {
        double t = (x - LABEL_WIDTH) / Math.max(1, getWidth() - LABEL_WIDTH - PADDING);
        return (int) Math.round(Math.clamp(t, 0, 1) * Math.max(0, frameCount - 1));
    }

    private double xOf(double frame) {
        return LABEL_WIDTH + frame / Math.max(1, frameCount - 1) * (getWidth() - LABEL_WIDTH - PADDING);
    }

    private void redraw() {
        GraphicsContext g = canvas.getGraphicsContext2D();
        double width = canvas.getWidth();
        double height = canvas.getHeight();
        g.clearRect(0, 0, width, height);
        if (values.length == 0 || width < LABEL_WIDTH + PADDING * 2 || height < PADDING * 2 + TITLE_HEIGHT) return;

        float min = Float.MAX_VALUE;
        float max = -Float.MAX_VALUE;
        for (float[] row : values) {
            for (float value : row) {
                min = Math.min(min, value);
                max = Math.max(max, value);
            }
        }
        // Tiny changes must not look like large ones
        double middle = (min + max) / 2.0;
        double range = Math.max(max - min, 0.1);
        double top = middle + range / 2;
        double plotTop = PADDING + TITLE_HEIGHT;
        double plotHeight = height - PADDING - plotTop;

        g.setFont(Font.font(10));
        g.setFill(TEXT);
        g.setStroke(AXIS);
        g.setLineWidth(1);
        g.strokeLine(LABEL_WIDTH, plotTop, width - PADDING, plotTop);
        g.strokeLine(LABEL_WIDTH, height - PADDING, width - PADDING, height - PADDING);
        g.fillText("%.1f".formatted(top), 4, plotTop + 4);
        g.fillText("%.1f".formatted(top - range), 4, height - PADDING + 4);
        g.fillText(title, LABEL_WIDTH, TITLE_HEIGHT);

        for (int i = 0; i < values.length; i++) {
            float[] row = values[i];
            g.setStroke(COLORS[i % COLORS.length]);
            g.setLineWidth(1.5);
            g.beginPath();
            for (int f = 0; f < Math.max(2, row.length); f++) {
                double x = row.length > 1 ? xOf(f) : f == 0 ? LABEL_WIDTH : width - PADDING;
                double y = plotTop + (top - row[Math.min(f, row.length - 1)]) / range * plotHeight;
                if (f == 0) g.moveTo(x, y);
                else g.lineTo(x, y);
            }
            g.stroke();
        }
        g.setStroke(PLAYHEAD);
        g.setLineWidth(1);
        g.strokeLine(xOf(frame), plotTop - 4, xOf(frame), height - 4);
    }
}
