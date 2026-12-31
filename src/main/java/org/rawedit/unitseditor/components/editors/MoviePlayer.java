package org.rawedit.unitseditor.components.editors;

import javafx.animation.AnimationTimer;
import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Slider;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import org.rawedit.unitseditor.components.editors.common.AssetEditor;
import org.rawedit.unitseditor.components.editors.common.EditorUi;
import org.rawedit.unitseditor.components.editors.common.ImageCanvas;
import org.rawedit.unitseditor.petroglyph.files.audio.AudioData;
import org.rawedit.unitseditor.petroglyph.files.audio.PcmPlayer;
import org.rawedit.unitseditor.petroglyph.files.audio.WavCodec;
import org.rawedit.unitseditor.petroglyph.files.bink.BinkAudioDecoder;
import org.rawedit.unitseditor.petroglyph.files.bink.BinkFile;
import org.rawedit.unitseditor.petroglyph.files.bink.BinkVideoDecoder;
import org.rawedit.unitseditor.petroglyph.files.texture.TextureContainer;
import org.rawedit.unitseditor.petroglyph.files.texture.TextureFile;
import org.rawedit.unitseditor.petroglyph.files.texture.TextureFormat;
import org.rawedit.unitseditor.petroglyph.files.texture.TextureImage;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Locale;

/**
 * Plays Bink movies ({@code .bik}) and exports single frames and the sound. A movie can be replaced by another file but
 * not changed, because no encoder exists.
 */
public class MoviePlayer extends AssetEditor<MoviePlayer.Movie> {

    /**
     * An opened movie with its decoded sound (null without one).
     */
    protected record Movie(BinkFile file, AudioData audio) {
    }

    /** A decoded frame. */
    private record Frame(int index, TextureImage image) {
    }

    private final ImageCanvas canvas = new ImageCanvas();
    private final Button playButton;
    private final Slider seekBar = new Slider();
    private final Label positionLabel = new Label();
    private final Label durationLabel = new Label();
    private final HBox volumeBox;
    private final Slider volume = new Slider(0, 1, 0.8);

    private final Label formatValue;
    private final Label sizeValue;
    private final Label rateValue;
    private final Label lengthValue;
    private final Label alphaValue;
    private final Label audioValue;
    private final Label fileSizeValue;
    private final Button exportAudioButton;

    private final AnimationTimer timer = new AnimationTimer() {
        @Override
        public void handle(long now) {
            update();
        }
    };

    private Movie movie;
    private PcmPlayer player;
    private boolean updatingSeekBar = false;
    private boolean playAfterSeek = false;

    // The decoder thread always works on the newest wanted frame
    private final Object lock = new Object();
    private Thread decoderThread;
    private int wantedFrame = -1;
    private Frame shownFrame;

    public MoviePlayer() {
        super("asset_editors", true);
        toolbar.getChildren().addAll(
                EditorUi.textButton("1:1", text("common.zoom_original"), () -> canvas.setZoom(1)),
                EditorUi.iconButton("editor/fit", text("common.zoom_fit"), canvas::fit),
                EditorUi.separator(),
                EditorUi.iconButton("editor/camera", text("movie.export_frame"), this::exportFrame)
        );

        playButton = EditorUi.iconButton("editor/play", text("common.play"), this::togglePlayback);
        playButton.getStyleClass().add("play-button");
        positionLabel.getStyleClass().add("time-label");
        durationLabel.getStyleClass().addAll("time-label", "muted");
        volume.setPrefWidth(90);
        volume.setFocusTraversable(false);
        volumeBox = new HBox(8, EditorUi.icon("editor/volume", 16), volume);
        volumeBox.setAlignment(Pos.CENTER_LEFT);
        seekBar.setFocusTraversable(false);
        HBox.setHgrow(seekBar, Priority.ALWAYS);
        HBox transport = new HBox(playButton,
                EditorUi.iconButton("editor/skip_previous", text("movie.previous_frame"), () -> step(-1)),
                EditorUi.iconButton("editor/skip_next", text("movie.next_frame"), () -> step(1)),
                positionLabel, seekBar, durationLabel, volumeBox);
        transport.getStyleClass().add("transport-bar");
        BorderPane center = new BorderPane(canvas);
        center.setBottom(transport);
        content.getChildren().add(center);

        volume.valueProperty().addListener((obs, old, value) -> {
            if (player != null) player.setVolume(value.doubleValue());
        });
        // Pause while the user drags the slider
        seekBar.addEventFilter(MouseEvent.MOUSE_PRESSED, event -> {
            playAfterSeek = player != null && player.isPlaying();
            if (playAfterSeek) player.pause();
        });
        seekBar.addEventFilter(MouseEvent.MOUSE_RELEASED, event -> {
            if (playAfterSeek) player.play();
            updatePlayback();
        });
        seekBar.valueProperty().addListener((obs, old, value) -> {
            if (!updatingSeekBar && player != null) {
                player.seek(value.doubleValue());
                update();
            }
        });

        GridPane info = EditorUi.fields();
        formatValue = EditorUi.addValue(info, text("texture.format"));
        sizeValue = EditorUi.addValue(info, text("texture.size"));
        rateValue = EditorUi.addValue(info, text("movie.frame_rate"));
        lengthValue = EditorUi.addValue(info, text("audio.length"));
        alphaValue = EditorUi.addValue(info, text("movie.alpha"));
        audioValue = EditorUi.addValue(info, text("movie.audio"));
        fileSizeValue = EditorUi.addValue(info, text("common.file_size"));
        exportAudioButton = EditorUi.actionButton("editor/export", text("movie.export_audio"), this::exportAudio);
        VBox files = EditorUi.section(text("common.file"),
                EditorUi.actionButton("editor/import", text("common.replace"), this::replace),
                EditorUi.actionButton("editor/camera", text("movie.export_frame"), this::exportFrame),
                exportAudioButton,
                EditorUi.hint(text("movie.hint")));
        files.getStyleClass().add("last");
        files.disableProperty().bind(busyProperty());
        sidePanel.getChildren().addAll(EditorUi.section(text("common.info"), info), files);

        setFocusTraversable(true);
        addEventFilter(MouseEvent.MOUSE_PRESSED, event -> requestFocus());
        addEventHandler(KeyEvent.KEY_PRESSED, event -> {
            if (event.getCode() == KeyCode.SPACE) {
                togglePlayback();
            } else if (event.getCode() == KeyCode.LEFT) {
                step(-1);
            } else if (event.getCode() == KeyCode.RIGHT) {
                step(1);
            } else {
                return;
            }
            event.consume();
        });
        finishLayout();
    }

    // ----------
    // Content --
    // ----------

    @Override
    protected Movie read(byte[] data, String fileName) throws IOException {
        BinkFile file = BinkFile.parse(data);
        return new Movie(file, decodeAudio(file));
    }

    /**
     * Decodes the first sound track completely, which takes only a fraction of its length.
     */
    private static AudioData decodeAudio(BinkFile file) throws IOException {
        if (file.audioTracks().isEmpty()) {
            return null;
        }
        BinkFile.AudioTrack track = file.audioTracks().getFirst();
        BinkAudioDecoder decoder = new BinkAudioDecoder(track, file.revision());
        int channels = track.channels();
        float[][] samples = new float[channels][(int) (track.sampleRate() * (file.duration() + 2))];
        int count = 0;
        for (int frame = 0; frame < file.frameCount(); frame++) {
            float[] packet = decoder.decodePacket(file.data(), file.audioPacket(frame, 0));
            int frames = packet.length / channels;
            for (int channel = 0; channel < channels; channel++) {
                if (count + frames > samples[channel].length) {
                    samples[channel] = Arrays.copyOf(samples[channel], (count + frames) * 2);
                }
                for (int i = 0; i < frames; i++) {
                    samples[channel][count + i] = packet[i * channels + channel];
                }
            }
            count += frames;
        }
        if (count == 0) {
            return null;
        }
        // The movie plays along the sound, so both get the same length
        int length = (int) Math.round(track.sampleRate() * file.duration());
        for (int channel = 0; channel < channels; channel++) {
            samples[channel] = Arrays.copyOf(samples[channel], length);
            Arrays.fill(samples[channel], Math.min(count, length), length, 0);
        }
        return new AudioData(track.sampleRate(), samples);
    }

    @Override
    protected void show(Movie movie) {
        stopDecoder();
        if (player != null) {
            player.close();
        }
        this.movie = movie;
        BinkFile file = movie.file();
        player = new PcmPlayer(movie.audio(), file.duration());
        player.setVolume(volume.getValue());
        player.setOnFinished(() -> Platform.runLater(this::updatePlayback));

        formatValue.setText("Bink 1, Revision " + file.revision());
        sizeValue.setText("%d × %d".formatted(file.width(), file.height()));
        rateValue.setText(text("movie.frames_per_second", file.framesPerSecond()));
        lengthValue.setText(text("movie.length", EditorUi.formatTime(file.duration()), file.frameCount()));
        alphaValue.setText(text(file.hasAlpha() ? "common.yes" : "common.no"));
        audioValue.setText(file.audioTracks().isEmpty() ? text("movie.no_audio")
                : "%d Hz, %s".formatted(file.audioTracks().getFirst().sampleRate(),
                text(file.audioTracks().getFirst().channels() == 1 ? "audio.mono" : "audio.stereo")));
        fileSizeValue.setText(EditorUi.formatSize(file.data().length));
        EditorUi.setShown(exportAudioButton, movie.audio() != null);
        EditorUi.setShown(volumeBox, movie.audio() != null);
        durationLabel.setText(EditorUi.formatTime(file.duration()));
        updatingSeekBar = true;
        seekBar.setMax(file.duration());
        seekBar.setBlockIncrement(1);
        updatingSeekBar = false;
        shownFrame = null;
        canvas.setChannels(ImageCanvas.Channels.RGBA);
        startDecoder(file);
        updatePlayback();
    }

    @Override
    protected byte[] write() {
        return movie.file().data();
    }

    // -----------
    // Decoding --
    // -----------

    private void startDecoder(BinkFile file) {
        wantedFrame = 0;
        decoderThread = new Thread(() -> {
            BinkVideoDecoder decoder = new BinkVideoDecoder(file);
            int last = -1;
            while (true) {
                int index;
                synchronized (lock) {
                    while (wantedFrame == last && Thread.currentThread() == decoderThread) {
                        try {
                            lock.wait();
                        } catch (InterruptedException e) {
                            return;
                        }
                    }
                    if (Thread.currentThread() != decoderThread) {
                        return;
                    }
                    index = wantedFrame;
                }
                last = index;
                try {
                    int[] pixels = new int[file.width() * file.height()];
                    decoder.decodeFrame(index, pixels);
                    Frame frame = new Frame(index, new TextureImage(file.width(), file.height(), pixels));
                    Platform.runLater(() -> {
                        if (movie != null && movie.file() == file) {
                            shownFrame = frame;
                            canvas.setImage(frame.image());
                        }
                    });
                } catch (IOException e) {
                    log.error(e);
                    Platform.runLater(() -> setStatus(e.getMessage()));
                }
            }
        }, "Bink decoder");
        decoderThread.setDaemon(true);
        decoderThread.start();
    }

    private void stopDecoder() {
        synchronized (lock) {
            decoderThread = null;
            lock.notifyAll();
        }
    }

    // -----------
    // Playback --
    // -----------

    private int frameAt(double seconds) {
        int frame = (int) (seconds * movie.file().framesPerSecond() + 1e-6);
        return Math.max(0, Math.min(movie.file().frameCount() - 1, frame));
    }

    private void togglePlayback() {
        if (player == null) {
            return;
        }
        if (player.isPlaying()) {
            player.pause();
        } else {
            player.play();
        }
        updatePlayback();
    }

    private void step(int frames) {
        if (player == null) {
            return;
        }
        player.pause();
        int frame = Math.max(0, Math.min(movie.file().frameCount() - 1, frameAt(player.position()) + frames));
        // Slightly behind the start of the frame, so that rounding does not lead to the previous one
        player.seek((frame + 0.01) / movie.file().framesPerSecond());
        updatePlayback();
    }

    /**
     * Moves to a time in seconds.
     */
    public void seek(double seconds) {
        if (player != null) {
            player.seek(seconds);
            update();
        }
    }

    private void updatePlayback() {
        boolean playing = player.isPlaying();
        playButton.setGraphic(EditorUi.icon(playing ? "editor/pause" : "editor/play", 18));
        playButton.getTooltip().setText(text(playing ? "common.pause" : "common.play"));
        if (playing) {
            timer.start();
        } else {
            timer.stop();
        }
        update();
    }

    private void update() {
        if (player == null) {
            return;
        }
        double position = player.position();
        int frame = frameAt(position);
        synchronized (lock) {
            if (wantedFrame != frame) {
                wantedFrame = frame;
                lock.notifyAll();
            }
        }
        positionLabel.setText(EditorUi.formatTime(position));
        updatingSeekBar = true;
        seekBar.setValue(position);
        updatingSeekBar = false;
        setStatus(text("movie.frame", frame + 1, movie.file().frameCount()));
    }

    // --------
    // Files --
    // --------

    private void replace() {
        File file = chooseOpenFile(text("common.replace"), filter(text("movie.files"), "bik"));
        if (file == null) {
            return;
        }
        Movie before = movie;
        runInBackground(() -> read(Files.readAllBytes(file.toPath()), file.getName()), after -> {
            show(after);
            pushEdit(Edit.of(() -> show(before), () -> show(after)));
        });
    }

    private void exportFrame() {
        if (shownFrame == null) {
            return;
        }
        player.pause();
        updatePlayback();
        File target = chooseSaveFile(text("movie.export_frame"),
                "%s_%05d".formatted(baseName(), shownFrame.index() + 1), "png", filter("PNG", "png"));
        if (target != null) {
            exportFrame(target);
        }
    }

    /**
     * Writes the shown frame as PNG.
     */
    public void exportFrame(File target) {
        TextureImage image = shownFrame.image();
        TextureFormat format = movie.file().hasAlpha() ? TextureFormat.ARGB8 : TextureFormat.RGB8;
        runInBackground(() -> {
            Files.write(target.toPath(), TextureFile.write(image,
                    new TextureFile.WriteOptions(TextureContainer.PNG, format, false)));
            return target;
        }, file -> setStatus(text("common.exported", file.getName())));
    }

    private void exportAudio() {
        File target = chooseSaveFile(text("movie.export_audio"), baseName().toLowerCase(Locale.ROOT), "wav",
                filter("WAV", "wav"));
        if (target != null) {
            AudioData audio = movie.audio();
            runInBackground(() -> {
                Files.write(target.toPath(), WavCodec.write(audio));
                return target;
            }, file -> setStatus(text("common.exported", file.getName())));
        }
    }

    @Override
    protected void release() {
        timer.stop();
        stopDecoder();
        if (player != null) {
            player.close();
        }
    }
}
