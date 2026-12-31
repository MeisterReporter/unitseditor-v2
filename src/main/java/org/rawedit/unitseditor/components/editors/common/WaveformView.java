package org.rawedit.unitseditor.components.editors.common;

import javafx.scene.Cursor;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import org.rawedit.unitseditor.petroglyph.files.audio.AudioData;

import java.util.function.DoubleConsumer;

/**
 * Draws a sound as waveform with a time scale, the playback position and a selection.
 * <p>
 * Click to move the position, drag to select, turn the mouse wheel to zoom and hold shift while turning it to scroll.
 */
public class WaveformView extends Region {

    private static final int BLOCK = 256;
    private static final double RULER_HEIGHT = 22;

    private static final Color BACKGROUND = Color.web("#1E1F22");
    private static final Color RULER = Color.web("#2B2D30");
    private static final Color LINE = Color.web("#43454A");
    private static final Color TEXT = Color.web("#6C707E");
    private static final Color WAVE = Color.web("#548AF7");
    private static final Color WAVE_SELECTED = Color.web("#A9C6FF");
    private static final Color CLIPPED = Color.web("#EA6D6D");
    private static final Color SELECTION = Color.web("#3574F0", 0.22);
    private static final Color PLAYHEAD = Color.web("#EAC26D");

    /**
     * The lowest and highest sample of every block of {@value #BLOCK} frames, which makes drawing long sounds fast.
     */
    public record Peaks(float[][] minimum, float[][] maximum) {

        public static Peaks of(AudioData audio) {
            int blocks = (audio.frameCount() + BLOCK - 1) / BLOCK;
            float[][] minimum = new float[audio.channelCount()][blocks];
            float[][] maximum = new float[audio.channelCount()][blocks];
            for (int channel = 0; channel < audio.channelCount(); channel++) {
                float[] samples = audio.channels()[channel];
                for (int block = 0; block < blocks; block++) {
                    float low = 1e9f;
                    float high = -1e9f;
                    for (int i = block * BLOCK; i < Math.min((block + 1) * BLOCK, samples.length); i++) {
                        low = Math.min(low, samples[i]);
                        high = Math.max(high, samples[i]);
                    }
                    minimum[channel][block] = low;
                    maximum[channel][block] = high;
                }
            }
            return new Peaks(minimum, maximum);
        }
    }

    private final Canvas canvas = new Canvas();
    private AudioData audio;
    private Peaks peaks;

    /** First visible frame and frames per pixel; 0 shows the whole sound. */
    private double firstFrame = 0;
    private double framesPerPixel = 0;
    private double position = 0;
    private int selectionStart = 0;
    private int selectionEnd = 0;
    private double pressX;
    private boolean selecting = false;

    private DoubleConsumer onSeek = seconds -> {
    };
    private Runnable onSelectionChanged = () -> {
    };

    public WaveformView() {
        getStyleClass().add("waveform");
        getChildren().add(canvas);
        setMinSize(0, 0);
        setCursor(Cursor.TEXT);
        addEventHandler(MouseEvent.MOUSE_PRESSED, event -> {
            if (audio == null || event.getButton() != MouseButton.PRIMARY) return;
            pressX = event.getX();
            selecting = false;
        });
        addEventHandler(MouseEvent.MOUSE_DRAGGED, event -> {
            if (audio == null || event.getButton() != MouseButton.PRIMARY) return;
            if (selecting || Math.abs(event.getX() - pressX) > 3) {
                selecting = true;
                select(frameAt(Math.min(pressX, event.getX())), frameAt(Math.max(pressX, event.getX())));
            }
        });
        addEventHandler(MouseEvent.MOUSE_RELEASED, event -> {
            if (audio == null || event.getButton() != MouseButton.PRIMARY) return;
            if (!selecting) {
                select(0, 0);
                onSeek.accept(frameAt(event.getX()) / (double) audio.sampleRate());
            } else {
                onSeek.accept(selectionStart / (double) audio.sampleRate());
            }
        });
        addEventHandler(ScrollEvent.SCROLL, event -> {
            if (audio == null) return;
            // Shift turns the wheel into a horizontal movement
            if (event.getDeltaX() != 0) {
                scroll(-event.getDeltaX() * scale());
            } else if (event.getDeltaY() != 0) {
                zoomAt(event.getX(), Math.pow(0.8, Math.signum(event.getDeltaY())));
            }
            event.consume();
        });
    }

    public void setAudio(AudioData audio, Peaks peaks) {
        boolean sameLength = this.audio != null && this.audio.frameCount() == audio.frameCount();
        this.audio = audio;
        this.peaks = peaks;
        if (!sameLength) {
            framesPerPixel = 0;
            firstFrame = 0;
            select(0, 0);
        }
        requestLayout();
    }

    public void setOnSeek(DoubleConsumer onSeek) {
        this.onSeek = onSeek;
    }

    public void setOnSelectionChanged(Runnable listener) {
        onSelectionChanged = listener;
    }

    /**
     * Selects frames; nothing is selected if both values are equal.
     */
    public void select(int start, int end) {
        selectionStart = start;
        selectionEnd = end;
        onSelectionChanged.run();
        requestLayout();
    }

    public boolean hasSelection() {
        return selectionEnd > selectionStart;
    }

    public int getSelectionStart() {
        return selectionStart;
    }

    public int getSelectionEnd() {
        return selectionEnd;
    }

    /**
     * Moves the playback position; the view follows if it is zoomed.
     *
     * @param follow whether to scroll to the position
     */
    public void setPosition(double seconds, boolean follow) {
        position = seconds;
        if (follow && audio != null && framesPerPixel > 0) {
            double x = xOf(seconds * audio.sampleRate());
            if (x < 0 || x > getWidth()) {
                firstFrame = seconds * audio.sampleRate() - getWidth() * 0.1 * framesPerPixel;
                limit();
            }
        }
        requestLayout();
    }

    private double scale() {
        return framesPerPixel > 0 ? framesPerPixel : audio.frameCount() / Math.max(getWidth(), 1);
    }

    private int frameAt(double x) {
        return (int) Math.max(0, Math.min(audio.frameCount(), firstFrame + x * scale()));
    }

    private double xOf(double frame) {
        return (frame - firstFrame) / scale();
    }

    private void zoomAt(double x, double factor) {
        double frame = firstFrame + x * scale();
        double whole = audio.frameCount() / Math.max(getWidth(), 1);
        double changed = Math.max(0.05, scale() * factor);
        framesPerPixel = changed >= whole ? 0 : changed;
        firstFrame = framesPerPixel == 0 ? 0 : frame - x * framesPerPixel;
        limit();
        requestLayout();
    }

    public void zoom(double factor) {
        if (audio != null) {
            zoomAt(getWidth() / 2, 1 / factor);
        }
    }

    public void showAll() {
        framesPerPixel = 0;
        firstFrame = 0;
        requestLayout();
    }

    private void scroll(double frames) {
        firstFrame += frames;
        limit();
        requestLayout();
    }

    private void limit() {
        firstFrame = Math.max(0, Math.min(firstFrame, audio.frameCount() - getWidth() * scale()));
    }

    // -----------
    // Drawing  --
    // -----------

    @Override
    protected double computePrefHeight(double width) {
        return 240;
    }

    @Override
    protected double computePrefWidth(double height) {
        return 600;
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
        if (audio == null || width <= 0 || height <= RULER_HEIGHT) {
            return;
        }
        double selectionX = xOf(selectionStart);
        double selectionWidth = xOf(selectionEnd) - selectionX;
        if (hasSelection()) {
            graphics.setFill(SELECTION);
            graphics.fillRect(selectionX, RULER_HEIGHT, Math.max(selectionWidth, 1), height - RULER_HEIGHT);
        }
        double channelHeight = (height - RULER_HEIGHT) / audio.channelCount();
        for (int channel = 0; channel < audio.channelCount(); channel++) {
            double top = RULER_HEIGHT + channel * channelHeight;
            double middle = top + channelHeight / 2;
            if (channel > 0) {
                graphics.setStroke(LINE);
                graphics.strokeLine(0, Math.floor(top) + 0.5, width, Math.floor(top) + 0.5);
            }
            graphics.setStroke(LINE);
            graphics.strokeLine(0, Math.floor(middle) + 0.5, width, Math.floor(middle) + 0.5);
            drawChannel(graphics, channel, middle, channelHeight / 2 - 6, width);
        }
        drawRuler(graphics, width);
        double x = xOf(position * audio.sampleRate());
        if (x >= 0 && x <= width) {
            graphics.setStroke(PLAYHEAD);
            graphics.strokeLine(Math.floor(x) + 0.5, 0, Math.floor(x) + 0.5, height);
        }
    }

    private void drawChannel(GraphicsContext graphics, int channel, double middle, double amplitude, double width) {
        float[] samples = audio.channels()[channel];
        double scale = scale();
        for (int x = 0; x < width; x++) {
            int from = (int) (firstFrame + x * scale);
            int to = (int) Math.max(from + 1, firstFrame + (x + 1) * scale);
            if (from >= samples.length) {
                break;
            }
            to = Math.min(to, samples.length);
            float low = 1e9f;
            float high = -1e9f;
            if (to - from >= BLOCK * 2) {
                for (int block = from / BLOCK; block < (to + BLOCK - 1) / BLOCK; block++) {
                    low = Math.min(low, peaks.minimum[channel][block]);
                    high = Math.max(high, peaks.maximum[channel][block]);
                }
            } else {
                for (int i = from; i < to; i++) {
                    low = Math.min(low, samples[i]);
                    high = Math.max(high, samples[i]);
                }
                if (from > 0 && scale < 2) {
                    // Connect neighbouring pixels when zoomed in
                    low = Math.min(low, samples[from - 1]);
                    high = Math.max(high, samples[from - 1]);
                }
            }
            boolean clipped = low < -1 || high > 1;
            boolean selected = from >= selectionStart && from < selectionEnd;
            graphics.setFill(clipped ? CLIPPED : selected ? WAVE_SELECTED : WAVE);
            double top = middle - Math.min(high, 1) * amplitude;
            double bottom = middle - Math.max(low, -1) * amplitude;
            graphics.fillRect(x, top - 0.5, 1, bottom - top + 1);
        }
    }

    private void drawRuler(GraphicsContext graphics, double width) {
        graphics.setFill(RULER);
        graphics.fillRect(0, 0, width, RULER_HEIGHT);
        double secondsPerPixel = scale() / audio.sampleRate();
        double step = 0.001;
        double[] factors = {2, 2.5, 2};
        for (int i = 0; step / secondsPerPixel < 80; i++) {
            step *= factors[i % 3];
        }
        graphics.setFont(Font.font(11));
        double first = Math.floor(firstFrame / audio.sampleRate() / step) * step;
        for (double time = first; xOf(time * audio.sampleRate()) < width; time += step) {
            double x = Math.floor(xOf(time * audio.sampleRate())) + 0.5;
            graphics.setStroke(LINE);
            graphics.strokeLine(x, RULER_HEIGHT - 6, x, RULER_HEIGHT);
            graphics.setFill(TEXT);
            int minutes = (int) (time / 60 + 1e-6);
            double seconds = Math.max(time - minutes * 60, 0);
            String pattern = step >= 1 ? "%d:%02.0f" : step >= 0.01 ? "%d:%05.2f" : "%d:%06.3f";
            graphics.fillText(pattern.formatted(minutes, seconds), x + 4, 14);
        }
    }
}
