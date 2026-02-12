package org.rawedit.unitseditor.animation;

import javafx.animation.Animation;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.beans.value.WritableValue;
import javafx.util.Duration;

import java.lang.reflect.InvocationTargetException;

public class SizeTransition {

    private final Object node;
    private final Duration duration;
    private final Interpolator interpolator;
    private Timeline timeline;

    public SizeTransition(Object node, Duration duration) {
        this(node, duration, Interpolator.EASE_OUT);
    }

    public SizeTransition(Object node, Duration duration, Interpolator interpolator) {
        this.node = node;
        this.duration = duration;
        this.interpolator = interpolator;
    }

    @SuppressWarnings("unchecked")
    public void playFromTo(double fromWidth, double fromHeight, double toWidth, double toHeight) {
        if (fromWidth == toWidth && fromHeight == toHeight) {
            try {
                node.getClass().getMethod("setPrefWidth", double.class).invoke(node, toWidth);
                node.getClass().getMethod("setPrefHeight", double.class).invoke(node, toHeight);
            } catch (IllegalAccessException | InvocationTargetException | NoSuchMethodException e) {
                throw new RuntimeException(e);
            }
            return;
        }

        stop();

        try {
            timeline = new Timeline(
                    new KeyFrame(Duration.ZERO,
                            new KeyValue((WritableValue<? super Double>) node.getClass().getMethod("prefWidthProperty")
                                    .invoke(node), fromWidth),
                            new KeyValue((WritableValue<? super Double>) node.getClass().getMethod("prefHeightProperty")
                                    .invoke(node), fromHeight)
                    ),
                    new KeyFrame(duration,
                            new KeyValue((WritableValue<? super Double>) node.getClass().getMethod("prefWidthProperty")
                                    .invoke(node), toWidth, interpolator),
                            new KeyValue((WritableValue<? super Double>) node.getClass().getMethod("prefHeightProperty")
                                    .invoke(node), toHeight, interpolator)
                    )
            );
        } catch (IllegalAccessException | InvocationTargetException | NoSuchMethodException e) {
            throw new RuntimeException(e);
        }
        timeline.play();
    }

    public void playTo(double toWidth, double toHeight) {
        try {
            playFromTo(
                    (Double) node.getClass().getMethod("getPrefWidth").invoke(node),
                    (Double) node.getClass().getMethod("getPrefHeight").invoke(node),
                    toWidth,
                    toHeight
            );
        } catch (IllegalAccessException | InvocationTargetException | NoSuchMethodException e) {
            throw new RuntimeException(e);
        }
    }

    public void stop() {
        if (timeline != null) {
            timeline.stop();
            timeline = null;
        }
    }

    public Timeline getTimeline() {
        return timeline;
    }

    public boolean isRunning() {
        return timeline != null && timeline.getStatus().equals(Animation.Status.RUNNING);
    }
}
