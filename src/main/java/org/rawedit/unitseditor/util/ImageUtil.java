package org.rawedit.unitseditor.util;

import javafx.scene.SnapshotParameters;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.image.Image;
import javafx.scene.image.WritableImage;
import javafx.scene.paint.Color;
import javafx.scene.shape.StrokeLineCap;
import javafx.scene.shape.StrokeLineJoin;

import java.awt.Paint;

public final class ImageUtil {

    private ImageUtil() {
        ErrorUtil.throwUtilityClass(this);
    }

    public static Image generateFlightPathImage(
            int imageWidth,
            int imageHeight,
            double maxSpeed,
            double turnRate,
            double startX,
            double startY,
            double lineWidth,
            double scale,
            Color color) {
        Canvas canvas = new Canvas(imageWidth, imageHeight);
        GraphicsContext gc = canvas.getGraphicsContext2D();

        // Calculate starting position in pixels
        double startPosX = imageWidth * startX;
        double startPosY = imageHeight * startY;

        // Configure line appearance
        gc.setStroke(color);
        gc.setLineWidth(lineWidth);
        gc.setLineCap(StrokeLineCap.ROUND);
        gc.setLineJoin(StrokeLineJoin.ROUND);

        if (Math.abs(turnRate) < 0.001) {
            // Straight line when turn rate is near zero
            double pathLength = Math.min(imageWidth * 0.8, maxSpeed * 50.0 * scale);
            double endX = startPosX;
            double endY = startPosY - pathLength;

            gc.strokeLine(startPosX, startPosY, endX, endY);
        } else {
            // Calculate arc parameters
            double turnDirection = Math.signum(turnRate);

            // Scale radius based on image size and turn rate
            double radiusPixels = Math.min(imageWidth, imageHeight) / (2.0 * Math.abs(turnRate));

            // Arc length based on speed
            double arcLengthPixels = maxSpeed * 50.0 * scale;

            // Calculate arc angle from arc length and radius
            double arcAngleRadians = arcLengthPixels / radiusPixels;
            double arcAngleDegrees = Math.toDegrees(arcAngleRadians);

            // Limit to reasonable range
            // arcAngleDegrees = Math.min(135.0, Math.max(15.0, arcAngleDegrees));
            arcAngleDegrees %= 360.0;

            // Starting angle - 0° points upward in our coordinate system
            double startAngle = -90.0;
            double startAngleRad = Math.toRadians(startAngle);

            // Calculate arc center based on start angle and radius
            // The center is perpendicular to the start direction
            double centerX = startPosX - Math.sin(startAngleRad) * radiusPixels * turnDirection;
            double centerY = startPosY + Math.cos(startAngleRad) * radiusPixels * turnDirection;

            // Draw the arc path
            drawSmoothArc(gc, startPosX, startPosY, centerX, centerY, radiusPixels,
                    arcAngleDegrees, turnDirection);
        }

        // Create snapshot with transparent background
        SnapshotParameters params = new SnapshotParameters();
        params.setFill(Color.TRANSPARENT);

        return canvas.snapshot(params, null);
    }

    private static void drawSmoothArc(GraphicsContext gc,
                                      double startX, double startY,
                                      double centerX, double centerY,
                                      double radius,
                                      double arcAngleDeg,
                                      double direction) {

        // Calculate the starting angle from the center to the start point
        double startAngleRad = Math.atan2(startX - centerX, centerY - startY);

        int segments = Math.max(30, (int) (arcAngleDeg / 3.0));
        double angleStep = Math.toRadians(arcAngleDeg / segments);

        gc.beginPath();
        gc.moveTo(startX, startY);

        // Draw arc segments
        for (int i = 1; i <= segments; i++) {
            double currentAngle = startAngleRad + (angleStep * i * direction);
            double x = centerX + Math.sin(currentAngle) * radius;
            double y = centerY - Math.cos(currentAngle) * radius;
            gc.lineTo(x, y);
        }

        double finalAngle = startAngleRad + (Math.toRadians(arcAngleDeg) * direction);
        double endX = centerX + Math.sin(finalAngle) * radius;
        double endY = centerY - Math.cos(finalAngle) * radius;

        gc.stroke();
    }
}
