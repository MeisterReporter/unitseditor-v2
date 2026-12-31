package org.rawedit.unitseditor.components.editors.common;

import javafx.scene.Cursor;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import javafx.scene.shape.StrokeLineCap;
import javafx.scene.text.Font;
import org.rawedit.unitseditor.petroglyph.files.tec.TecFile;
import org.rawedit.unitseditor.petroglyph.files.tec.TecKey;
import org.rawedit.unitseditor.petroglyph.files.tec.TecPath;

import java.util.List;

/**
 * Draws a camera path from above or from the side: the ways of the camera and its look-at point, their keys and the
 * camera at the current time. Keys can be selected and dragged.
 */
public class CameraPathView extends Region {

    /**
     * The two axes that are visible (0 = X, 1 = Y, 2 = Z).
     */
    public enum Projection {
        TOP(0, 1), FRONT(0, 2), SIDE(1, 2);

        private final int horizontal;
        private final int vertical;

        Projection(int horizontal, int vertical) {
            this.horizontal = horizontal;
            this.vertical = vertical;
        }
    }

    /**
     * Reactions to the mouse.
     */
    public interface Listener {

        void keySelected(TecFile.Track track, int index);

        /**
         * A key was dragged to another place; the third axis is unchanged.
         */
        void keyMoved(TecFile.Track track, int index, double[] point);
    }

    private static final Color BACKGROUND = Color.web("#1E1F22");
    private static final Color GRID = Color.web("#2B2D30");
    private static final Color AXIS = Color.web("#43454A");
    private static final Color TEXT = Color.web("#6C707E");
    private static final Color CAMERA = Color.web("#548AF7");
    private static final Color TARGET = Color.web("#EAC26D");
    private static final Color CURRENT = Color.web("#8CEA6D");

    private final Canvas canvas = new Canvas();
    private TecFile file;
    private TecPath path;
    private Projection projection = Projection.TOP;
    private Listener listener;
    private double time = 0;
    private TecFile.Track selectedTrack = TecFile.Track.CAMERA;
    private int selectedIndex = -1;

    private double scale = 1;
    private double centerX;
    private double centerY;
    private boolean fitting = true;

    private double lastX;
    private double lastY;
    /** The dragged point, null while the view is panned. */
    private double[] dragged;
    private boolean moved;

    private String cameraName = "";
    private String targetName = "";

    public CameraPathView() {
        getChildren().add(canvas);
        setMinSize(0, 0);
        addEventHandler(MouseEvent.MOUSE_PRESSED, event -> {
            if (file == null) return;
            lastX = event.getX();
            lastY = event.getY();
            moved = false;
            dragged = null;
            if (event.getButton() == MouseButton.PRIMARY && selectAt(event.getX(), event.getY())) {
                dragged = file.keys(selectedTrack).get(selectedIndex).point();
            }
        });
        addEventHandler(MouseEvent.MOUSE_DRAGGED, event -> {
            if (file == null) return;
            double x = event.getX() - lastX;
            double y = event.getY() - lastY;
            if (!moved && Math.hypot(x, y) < 3) return;
            moved = true;
            lastX = event.getX();
            lastY = event.getY();
            if (dragged != null) {
                dragged[projection.horizontal] += x / scale;
                dragged[projection.vertical] -= y / scale;
            } else {
                fitting = false;
                centerX -= x / scale;
                centerY += y / scale;
                setCursor(Cursor.CLOSED_HAND);
            }
            requestLayout();
        });
        addEventHandler(MouseEvent.MOUSE_RELEASED, event -> {
            setCursor(Cursor.DEFAULT);
            double[] point = dragged;
            dragged = null;
            if (point != null && moved && listener != null) {
                listener.keyMoved(selectedTrack, selectedIndex, point);
            }
        });
        addEventHandler(ScrollEvent.SCROLL, event -> {
            if (event.getDeltaY() == 0) return;
            double factor = Math.pow(1.2, Math.signum(event.getDeltaY()));
            double x = (event.getX() - getWidth() / 2) / scale;
            double y = (getHeight() / 2 - event.getY()) / scale;
            centerX += x - x / factor;
            centerY += y - y / factor;
            scale *= factor;
            fitting = false;
            requestLayout();
            event.consume();
        });
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    public void setFile(TecFile file) {
        this.file = file;
        this.path = new TecPath(file);
        requestLayout();
    }

    public void setProjection(Projection projection) {
        this.projection = projection;
        fit();
    }

    /**
     * Shows the camera at a time in steps.
     */
    public void setTime(double time) {
        this.time = time;
        requestLayout();
    }

    public void setSelection(TecFile.Track track, int index) {
        selectedTrack = track;
        selectedIndex = index;
        requestLayout();
    }

    /**
     * Moves the whole path into the view.
     */
    public void fit() {
        fitting = true;
        requestLayout();
    }

    private void applyFit() {
        double minimumX = Double.MAX_VALUE, minimumY = Double.MAX_VALUE;
        double maximumX = -Double.MAX_VALUE, maximumY = -Double.MAX_VALUE;
        for (int time = 0; time <= file.duration(); time += Math.max(file.duration() / 200, 1)) {
            for (double[] point : List.of(path.camera(time), path.target(time))) {
                minimumX = Math.min(minimumX, point[projection.horizontal]);
                maximumX = Math.max(maximumX, point[projection.horizontal]);
                minimumY = Math.min(minimumY, point[projection.vertical]);
                maximumY = Math.max(maximumY, point[projection.vertical]);
            }
        }
        centerX = (minimumX + maximumX) / 2;
        centerY = (minimumY + maximumY) / 2;
        double width = Math.max(maximumX - minimumX, 10);
        double height = Math.max(maximumY - minimumY, 10);
        scale = Math.max(1e-4, Math.min((getWidth() - 80) / width, (getHeight() - 80) / height));
    }

    private double viewX(double[] point) {
        return getWidth() / 2 + (point[projection.horizontal] - centerX) * scale;
    }

    private double viewY(double[] point) {
        return getHeight() / 2 - (point[projection.vertical] - centerY) * scale;
    }

    private double[] keyPoint(TecFile.Track track, int index) {
        if (dragged != null && track == selectedTrack && index == selectedIndex) {
            return dragged;
        }
        return file.keys(track).get(index).point();
    }

    private boolean selectAt(double x, double y) {
        double best = 9;
        TecFile.Track bestTrack = null;
        int bestIndex = -1;
        for (TecFile.Track track : List.of(TecFile.Track.CAMERA, TecFile.Track.TARGET)) {
            for (int i = 0; i < file.keys(track).size(); i++) {
                double[] point = keyPoint(track, i);
                double distance = Math.hypot(viewX(point) - x, viewY(point) - y);
                if (distance < best) {
                    best = distance;
                    bestTrack = track;
                    bestIndex = i;
                }
            }
        }
        if (bestTrack == null) {
            return false;
        }
        setSelection(bestTrack, bestIndex);
        if (listener != null) {
            listener.keySelected(bestTrack, bestIndex);
        }
        return true;
    }

    // -----------
    // Drawing  --
    // -----------

    @Override
    protected double computePrefHeight(double width) {
        return 300;
    }

    @Override
    protected void layoutChildren() {
        double width = getWidth();
        double height = getHeight();
        canvas.setWidth(width);
        canvas.setHeight(height);
        GraphicsContext graphics = canvas.getGraphicsContext2D();
        graphics.setFill(BACKGROUND);
        graphics.fillRect(0, 0, width, height);
        if (file == null || width < 20 || height < 20) {
            return;
        }
        if (fitting) {
            applyFit();
        }
        drawGrid(graphics, width, height);
        drawPath(graphics, TecFile.Track.TARGET);
        drawPath(graphics, TecFile.Track.CAMERA);
        drawCamera(graphics);
        drawKeys(graphics, TecFile.Track.TARGET, TARGET);
        drawKeys(graphics, TecFile.Track.CAMERA, CAMERA);
        drawLegend(graphics, height);
    }

    private void drawGrid(GraphicsContext graphics, double width, double height) {
        double step = 1;
        while (step * scale < 50) {
            step *= 2;
            if (step * scale < 50) step *= 2.5;
            if (step * scale < 50) step *= 2;
        }
        graphics.setLineWidth(1);
        graphics.setFont(Font.font(10));
        graphics.setFill(TEXT);
        double left = centerX - width / 2 / scale;
        double bottom = centerY - height / 2 / scale;
        for (double value = Math.ceil(left / step) * step; ; value += step) {
            double x = Math.floor(width / 2 + (value - centerX) * scale) + 0.5;
            if (x > width) break;
            graphics.setStroke(Math.abs(value) < step / 2 ? AXIS : GRID);
            graphics.strokeLine(x, 0, x, height);
            graphics.fillText(label(value), x + 3, 12);
        }
        for (double value = Math.ceil(bottom / step) * step; ; value += step) {
            double y = Math.floor(height / 2 - (value - centerY) * scale) + 0.5;
            if (y < 0) break;
            graphics.setStroke(Math.abs(value) < step / 2 ? AXIS : GRID);
            graphics.strokeLine(0, y, width, y);
            if (y > 24) graphics.fillText(label(value), 3, y - 3);
        }
    }

    private static String label(double value) {
        return Math.abs(value) < 1e-9 ? "0" : String.valueOf((long) Math.rint(value));
    }

    private void drawPath(GraphicsContext graphics, TecFile.Track track) {
        List<TecKey> keys = file.keys(track);
        graphics.setStroke((track == TecFile.Track.CAMERA ? CAMERA : TARGET).deriveColor(0, 1, 1, 0.75));
        graphics.setLineWidth(2);
        graphics.setLineCap(StrokeLineCap.ROUND);
        for (int i = 0; i + 1 < keys.size(); i++) {
            // A hold is a jump to the next key, not a movement
            if (keys.get(i).mode() == TecKey.Mode.HOLD) continue;
            double from = keys.get(i).time();
            double to = keys.get(i + 1).time();
            int steps = 48;
            graphics.beginPath();
            for (int step = 0; step <= steps; step++) {
                // Just before the next key, which belongs to the next segment
                double time = Math.min(from + (to - from) * step / steps, to - 0.001);
                double[] point = track == TecFile.Track.CAMERA ? path.camera(time) : path.target(time);
                if (step == 0) {
                    graphics.moveTo(viewX(point), viewY(point));
                } else {
                    graphics.lineTo(viewX(point), viewY(point));
                }
            }
            graphics.stroke();
        }
    }

    private void drawKeys(GraphicsContext graphics, TecFile.Track track, Color color) {
        graphics.setFont(Font.font(11));
        for (int i = 0; i < file.keys(track).size(); i++) {
            double[] point = keyPoint(track, i);
            double x = viewX(point);
            double y = viewY(point);
            boolean selected = track == selectedTrack && i == selectedIndex;
            double radius = selected ? 7 : 5;
            graphics.setFill(selected ? Color.WHITE : color);
            graphics.setStroke(BACKGROUND);
            graphics.setLineWidth(1.5);
            if (track == TecFile.Track.CAMERA) {
                graphics.fillOval(x - radius, y - radius, radius * 2, radius * 2);
                graphics.strokeOval(x - radius, y - radius, radius * 2, radius * 2);
            } else {
                double[] xs = {x, x + radius, x, x - radius};
                double[] ys = {y - radius, y, y + radius, y};
                graphics.fillPolygon(xs, ys, 4);
                graphics.strokePolygon(xs, ys, 4);
            }
            if (selected) {
                graphics.setFill(Color.WHITE);
                graphics.fillText(String.valueOf(i + 1), x + 9, y - 7);
            }
        }
    }

    private void drawCamera(GraphicsContext graphics) {
        double[] camera = path.camera(time);
        double[] target = path.target(time);
        double x = viewX(camera);
        double y = viewY(camera);
        double angle = Math.atan2(viewY(target) - y, viewX(target) - x);
        double half = Math.toRadians(path.value(TecFile.Track.FIELD_OF_VIEW, time, 55)) / 2;
        graphics.setFill(CURRENT.deriveColor(0, 1, 1, 0.12));
        double length = Math.max(Math.hypot(viewX(target) - x, viewY(target) - y), 24);
        graphics.fillPolygon(
                new double[]{x, x + Math.cos(angle - half) * length, x + Math.cos(angle + half) * length},
                new double[]{y, y + Math.sin(angle - half) * length, y + Math.sin(angle + half) * length}, 3);
        graphics.setStroke(CURRENT);
        graphics.setLineWidth(1);
        graphics.setLineDashes(4, 4);
        graphics.strokeLine(x, y, viewX(target), viewY(target));
        graphics.setLineDashes();
        graphics.setLineWidth(2);
        graphics.strokeOval(x - 10, y - 10, 20, 20);
    }

    /**
     * Sets the texts of the legend.
     */
    public void setNames(String camera, String target) {
        cameraName = camera;
        targetName = target;
    }

    private void drawLegend(GraphicsContext graphics, double height) {
        graphics.setFont(Font.font(11));
        double y = height - 14;
        graphics.setFill(CAMERA);
        graphics.fillOval(12, y - 8, 8, 8);
        graphics.setFill(TEXT);
        graphics.fillText(cameraName, 26, y);
        double x = 26 + cameraName.length() * 6.5 + 18;
        graphics.setFill(TARGET);
        graphics.fillPolygon(new double[]{x, x + 5, x, x - 5}, new double[]{y - 9, y - 4, y + 1, y - 4}, 4);
        graphics.setFill(TEXT);
        graphics.fillText(targetName, x + 10, y);
    }
}
