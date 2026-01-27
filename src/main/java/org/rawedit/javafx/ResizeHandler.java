package org.rawedit.javafx;

import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;
import javafx.stage.Stage;

public class ResizeHandler {

    private final Stage stage;
    private final Region container;

    private final int resizeMargin;
    private final double headerHeight;
    private final double minWidth;
    private final double minHeight;
    private final double maxWidth;
    private final double maxHeight;

    private boolean enableDrag;

    public ResizeHandler(Stage stage, Region container) {
        this(stage, container, 10, 50, 0, 0, Double.MAX_VALUE, Double.MAX_VALUE);
    }

    public ResizeHandler(Stage stage, Region container,
                         double minWidth, double minHeight,
                         double maxWidth, double maxHeight) {
        this(stage, container, 10, 50, minWidth, minHeight, maxWidth, maxHeight);
    }

    public ResizeHandler(Stage stage, Region container, int resizeMargin, double headerHeight,
                         double minWidth, double minHeight,
                         double maxWidth, double maxHeight) {
        this.stage = stage;
        this.container = container;
        this.resizeMargin = resizeMargin;
        this.headerHeight = headerHeight;
        this.minWidth = minWidth;
        this.minHeight = minHeight;
        this.maxWidth = maxWidth;
        this.maxHeight = maxHeight;
        this.enableDrag = true;
    }

    /**
     * Installs resize and drag handlers for the stage.
     */
    public void install() {
        final double[] lastX = {0};
        final double[] lastY = {0};

        // State tracking
        final boolean[] isDragging = {false};
        final boolean[] isResizing = {false};
        final String[] resizeDirection = {""};

        container.addEventFilter(MouseEvent.MOUSE_MOVED, event -> {
            if (isDragging[0] || isResizing[0]) {
                return;
            }

            double x = event.getX();
            double y = event.getY();
            double containerWidth = container.getWidth();
            double containerHeight = container.getHeight();

            boolean nearLeft = x < resizeMargin;
            boolean nearRight = x > containerWidth - resizeMargin;
            boolean nearTop = y < resizeMargin;
            boolean nearBottom = y > containerHeight - resizeMargin;
            boolean inHeader = y < headerHeight && enableDrag;

            if (stage.isMaximized()) {
                if (inHeader) {
                    container.setCursor(javafx.scene.Cursor.OPEN_HAND);
                } else {
                    container.setCursor(javafx.scene.Cursor.DEFAULT);
                }
            } else {
                if ((nearLeft || nearRight) && (nearTop || nearBottom)) {
                    if ((nearLeft && nearTop) || (nearRight && nearBottom)) {
                        container.setCursor(javafx.scene.Cursor.NW_RESIZE);
                    } else {
                        container.setCursor(javafx.scene.Cursor.NE_RESIZE);
                    }
                } else if (nearLeft || nearRight) {
                    container.setCursor(javafx.scene.Cursor.H_RESIZE);
                } else if (nearTop || nearBottom) {
                    container.setCursor(javafx.scene.Cursor.V_RESIZE);
                } else if (inHeader) {
                    container.setCursor(javafx.scene.Cursor.OPEN_HAND);
                } else {
                    container.setCursor(javafx.scene.Cursor.DEFAULT);
                }
            }
        });

        container.addEventFilter(MouseEvent.MOUSE_PRESSED, event -> {
            lastX[0] = event.getScreenX();
            lastY[0] = event.getScreenY();

            double x = event.getX();
            double y = event.getY();
            double containerWidth = container.getWidth();
            double containerHeight = container.getHeight();

            boolean nearLeft = x < resizeMargin;
            boolean nearRight = x > containerWidth - resizeMargin;
            boolean nearTop = y < resizeMargin;
            boolean nearBottom = y > containerHeight - resizeMargin;
            boolean inHeader = y < headerHeight && enableDrag;

            if (nearLeft || nearRight || nearTop || nearBottom) {
                isResizing[0] = true;

                resizeDirection[0] = "";
                if (nearTop) resizeDirection[0] += "TOP";
                if (nearBottom) resizeDirection[0] += "BOTTOM";
                if (nearLeft) resizeDirection[0] += "LEFT";
                if (nearRight) resizeDirection[0] += "RIGHT";
            } else if (inHeader) {
                isDragging[0] = true;
                container.setCursor(javafx.scene.Cursor.CLOSED_HAND);
            }
        });

        container.addEventFilter(MouseEvent.MOUSE_DRAGGED, event -> {
            double x = event.getScreenX();
            double y = event.getScreenY();
            double deltaX = x - lastX[0];
            double deltaY = y - lastY[0];

            if (isResizing[0] && !stage.isMaximized()) {
                double newWidth = stage.getWidth();
                double newHeight = stage.getHeight();
                double newX = stage.getX();
                double newY = stage.getY();

                String direction = resizeDirection[0];

                if (direction.contains("LEFT")) {
                    newWidth = Math.max(minWidth, Math.min(maxWidth, stage.getWidth() - deltaX));
                    newX = stage.getX() + (stage.getWidth() - newWidth);
                } else if (direction.contains("RIGHT")) {
                    newWidth = Math.max(minWidth, Math.min(maxWidth, stage.getWidth() + deltaX));
                }

                if (direction.contains("TOP")) {
                    newHeight = Math.max(minHeight, Math.min(maxHeight, stage.getHeight() - deltaY));
                    newY = stage.getY() + (stage.getHeight() - newHeight);
                } else if (direction.contains("BOTTOM")) {
                    newHeight = Math.max(minHeight, Math.min(maxHeight, stage.getHeight() + deltaY));
                }

                stage.setWidth(newWidth);
                stage.setHeight(newHeight);
                stage.setX(newX);
                stage.setY(newY);
            } else if (isDragging[0]) {
                stage.setX(stage.getX() + deltaX);
                stage.setY(stage.getY() + deltaY);
            }

            lastX[0] = x;
            lastY[0] = y;
        });

        container.addEventFilter(MouseEvent.MOUSE_RELEASED, event -> {
            isDragging[0] = false;
            isResizing[0] = false;
            resizeDirection[0] = "";

            double y = event.getY();

            if (y < headerHeight && enableDrag) {
                container.setCursor(javafx.scene.Cursor.OPEN_HAND);
            } else {
                container.setCursor(javafx.scene.Cursor.DEFAULT);
            }
        });
    }

    // ---------
    // Setter --
    // ---------

    public void setEnableDrag(boolean enableDrag) {
        this.enableDrag = enableDrag;
    }
}
