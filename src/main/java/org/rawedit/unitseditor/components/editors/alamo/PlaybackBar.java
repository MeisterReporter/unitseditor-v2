package org.rawedit.unitseditor.components.editors.alamo;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.Slider;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;

import java.util.ResourceBundle;

/**
 * Plays an animation: play and pause, loop, speed, and a slider to go to any frame. Time is counted in frames.
 */
public class PlaybackBar extends HBox {

    private static final double[] SPEEDS = {0.1, 0.25, 0.5, 1, 2, 4};

    private final Button playButton;
    private final Slider slider = new Slider();
    private final Label frameLabel = new Label();
    private final ResourceBundle bundle;

    private int frameCount;
    private float framesPerSecond = 30;
    private double frame;
    private double speed = 1;
    private boolean playing;
    private boolean looping = true;
    private boolean updatingSlider;

    private Runnable onFrameChanged = () -> {
    };
    private Runnable onPlayingChanged = () -> {
    };

    public PlaybackBar(ResourceBundle bundle) {
        this.bundle = bundle;
        setSpacing(4);
        setAlignment(Pos.CENTER_LEFT);
        setPadding(new Insets(4, 8, 4, 8));

        Button rewind = EditorButtons.button("skip_previous", bundle.getString("play.rewind"), () -> setFrame(0));
        playButton = EditorButtons.button("play_arrow", bundle.getString("play.play"), () -> setPlaying(!playing));
        ToggleButton loop = EditorButtons.toggle("repeat", bundle.getString("play.loop"), true,
                value -> looping = value);

        slider.setMin(0);
        slider.setMinWidth(60);
        HBox.setHgrow(slider, Priority.ALWAYS);
        slider.valueProperty().addListener((obs, old, value) -> {
            if (updatingSlider) return;
            setPlaying(false);
            // Only whole frames can be edited
            setFrame(Math.round(value.doubleValue()));
        });

        frameLabel.getStyleClass().add("muted");
        frameLabel.setMinWidth(90);
        frameLabel.setAlignment(Pos.CENTER_RIGHT);

        ComboBox<String> speedBox = new ComboBox<>();
        for (double value : SPEEDS) {
            speedBox.getItems().add(NumberField.format(value, false) + "x");
        }
        speedBox.getSelectionModel().select("1x");
        speedBox.setTooltip(new Tooltip(bundle.getString("play.speed")));
        speedBox.setOnAction(event -> speed = SPEEDS[speedBox.getSelectionModel().getSelectedIndex()]);
        speedBox.setMinWidth(80);

        getChildren().addAll(rewind, playButton, loop, slider, frameLabel, speedBox);
        setAnimation(0, 30);
    }

    /**
     * Prepares the bar for another animation and goes to its first frame.
     */
    public void setAnimation(int frameCount, float framesPerSecond) {
        this.frameCount = frameCount;
        setFramesPerSecond(framesPerSecond);
        setPlaying(false);
        updatingSlider = true;
        slider.setMax(Math.max(0, frameCount - 1));
        updatingSlider = false;
        setDisable(frameCount == 0);
        setFrame(0);
    }

    public void setFramesPerSecond(float framesPerSecond) {
        this.framesPerSecond = framesPerSecond;
    }

    public void setOnFrameChanged(Runnable onFrameChanged) {
        this.onFrameChanged = onFrameChanged;
    }

    public void setOnPlayingChanged(Runnable onPlayingChanged) {
        this.onPlayingChanged = onPlayingChanged;
    }

    public boolean isPlaying() {
        return playing;
    }

    public void setPlaying(boolean playing) {
        if (this.playing == playing || playing && frameCount < 2) return;
        this.playing = playing;
        playButton.setGraphic(EditorButtons.icon(playing ? "pause" : "play_arrow"));
        playButton.getTooltip().setText(bundle.getString(playing ? "play.pause" : "play.play"));
        if (playing && frame >= frameCount - 1) {
            frame = 0;
        } else if (!playing) {
            setFrame(Math.round(frame));
        }
        onPlayingChanged.run();
    }

    /**
     * The time in frames. It lies between two frames while the animation is playing.
     */
    public double getFrame() {
        return frame;
    }

    public void setFrame(double frame) {
        this.frame = Math.clamp(frame, 0, Math.max(0, frameCount - 1));
        updatingSlider = true;
        slider.setValue(this.frame);
        updatingSlider = false;
        frameLabel.setText("%d / %d".formatted((int) this.frame, Math.max(0, frameCount - 1)));
        onFrameChanged.run();
    }

    /**
     * Moves the time on while the animation is playing.
     *
     * @param seconds time since the last call
     */
    public void advance(double seconds) {
        if (!playing) return;
        double end = frameCount - 1;
        double next = frame + seconds * speed * framesPerSecond;
        if (next < end) {
            setFrame(next);
        } else if (looping) {
            setFrame(next % end);
        } else {
            setFrame(end);
            setPlaying(false);
        }
    }
}
