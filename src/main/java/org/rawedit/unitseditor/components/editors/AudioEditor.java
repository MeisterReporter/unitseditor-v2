package org.rawedit.unitseditor.components.editors;

import javafx.animation.AnimationTimer;
import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.Slider;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.util.StringConverter;
import org.rawedit.unitseditor.components.editors.common.AssetEditor;
import org.rawedit.unitseditor.components.editors.common.EditorUi;
import org.rawedit.unitseditor.components.editors.common.WaveformView;
import org.rawedit.unitseditor.petroglyph.files.audio.AudioData;
import org.rawedit.unitseditor.petroglyph.files.audio.AudioEdits;
import org.rawedit.unitseditor.petroglyph.files.audio.AudioFile;
import org.rawedit.unitseditor.petroglyph.files.audio.PcmPlayer;
import org.rawedit.unitseditor.petroglyph.files.audio.WavCodec;

import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.util.List;
import java.util.Locale;
import java.util.TreeSet;
import java.util.function.UnaryOperator;

/**
 * Editor for sounds ({@code .wav} and {@code .mp3}): waveform, playback and simple edits of the whole sound or a
 * selection.
 * <p>
 * Edited sounds are always written as WAV with 16-bit PCM, the format of the original games. MP3 cannot be encoded; an
 * edited MP3 is saved as WAV file next to it.
 */
public class AudioEditor extends AssetEditor<AudioEditor.State> {

    private static final List<Integer> SAMPLE_RATES = List.of(11025, 22050, 44100, 48000);

    /**
     * A version of the sound.
     *
     * @param file     codec and samples
     * @param peaks    prepared data of the waveform
     * @param original the content of the file, null after an edit
     */
    protected record State(AudioFile file, WaveformView.Peaks peaks, byte[] original) {

        AudioData audio() {
            return file.audio();
        }

        long fileSize() {
            return original != null ? original.length
                    : 44 + 2L * file.audio().channelCount() * file.audio().frameCount();
        }
    }

    private final WaveformView waveform = new WaveformView();
    private final Button playButton;
    private final Label positionLabel = new Label();
    private final Label durationLabel = new Label();
    private final Label selectionLabel = new Label();
    private final Slider volume = new Slider(0, 1, 0.8);

    private final Label codecValue;
    private final Label rateValue;
    private final Label channelsValue;
    private final Label lengthValue;
    private final Label peakValue;
    private final Label sizeValue;
    private final Label formatHint = EditorUi.hint("");

    private final Label scopeHint = EditorUi.hint("");
    private final VBox selectionSection;
    private final VBox editSection;
    private final TextField gainField = new TextField("0.0");
    private final ComboBox<Integer> rateSelection = new ComboBox<>();
    private final ComboBox<Integer> channelSelection = new ComboBox<>();

    private final AnimationTimer timer = new AnimationTimer() {
        @Override
        public void handle(long now) {
            updatePosition();
        }
    };
    private PcmPlayer player;
    private State state;
    /** The file edits of an MP3 are saved to. */
    private File wavTarget;
    private boolean updating = false;

    public AudioEditor() {
        super("asset_editors", true);
        toolbar.getChildren().addAll(
                EditorUi.iconButton("editor/zoom_out", text("common.zoom_out"), () -> waveform.zoom(0.5)),
                EditorUi.iconButton("editor/zoom_in", text("common.zoom_in"), () -> waveform.zoom(2)),
                EditorUi.iconButton("editor/fit", text("audio.show_all"), waveform::showAll)
        );

        // Playback below the waveform
        playButton = EditorUi.iconButton("editor/play", text("common.play"), this::togglePlayback);
        playButton.getStyleClass().add("play-button");
        positionLabel.getStyleClass().add("time-label");
        durationLabel.getStyleClass().addAll("time-label", "muted");
        selectionLabel.getStyleClass().addAll("time-label", "muted");
        volume.setPrefWidth(110);
        volume.setFocusTraversable(false);
        HBox transport = new HBox(playButton,
                EditorUi.iconButton("editor/skip_previous", text("common.to_start"), () -> seek(0)),
                positionLabel, durationLabel, EditorUi.spacer(), selectionLabel, EditorUi.spacer(),
                EditorUi.icon("editor/volume", 16), volume);
        transport.getStyleClass().add("transport-bar");
        BorderPane center = new BorderPane(waveform);
        center.setBottom(transport);
        content.getChildren().add(center);
        waveform.setOnSeek(this::seek);
        waveform.setOnSelectionChanged(this::updateSelection);
        volume.valueProperty().addListener((obs, old, value) -> {
            if (player != null) player.setVolume(value.doubleValue());
        });

        // Information
        GridPane info = EditorUi.fields();
        codecValue = EditorUi.addValue(info, text("audio.codec"));
        rateValue = EditorUi.addValue(info, text("audio.rate"));
        channelsValue = EditorUi.addValue(info, text("audio.channels"));
        lengthValue = EditorUi.addValue(info, text("audio.length"));
        peakValue = EditorUi.addValue(info, text("audio.peak"));
        sizeValue = EditorUi.addValue(info, text("common.file_size"));
        sidePanel.getChildren().add(EditorUi.section(text("common.info"), info, formatHint));

        // Only with a selection
        selectionSection = EditorUi.section(text("audio.selection"),
                EditorUi.row(
                        EditorUi.actionButton("editor/crop", text("audio.trim"), () -> edit((audio, from, to) ->
                                AudioEdits.trim(audio, from, to))),
                        EditorUi.actionButton("delete", text("audio.delete"), this::deleteSelection)
                ));
        sidePanel.getChildren().add(selectionSection);

        // Volume and fades of the selection or the whole sound
        gainField.setPrefColumnCount(5);
        gainField.setOnAction(event -> applyGain());
        Label decibels = new Label("dB");
        decibels.getStyleClass().add("field-name");
        Button applyGain = new Button(text("common.apply"));
        applyGain.setOnAction(event -> applyGain());
        HBox gainRow = new HBox(6, gainField, decibels, EditorUi.spacer(), applyGain);
        gainRow.setAlignment(Pos.CENTER_LEFT);
        editSection = EditorUi.section(text("audio.volume"), scopeHint, gainRow,
                EditorUi.actionButton(null, text("audio.normalize"), () -> edit((audio, from, to) ->
                        AudioEdits.normalize(audio, from, to, -1))),
                EditorUi.row(
                        EditorUi.actionButton("editor/fade_in", text("audio.fade_in"), () -> edit((audio, from, to) ->
                                AudioEdits.fade(audio, from, to, true))),
                        EditorUi.actionButton("editor/fade_out", text("audio.fade_out"), () -> edit((audio, from, to) ->
                                AudioEdits.fade(audio, from, to, false)))
                ));
        sidePanel.getChildren().add(editSection);

        // Conversion
        GridPane conversion = EditorUi.fields();
        channelSelection.setConverter(converter());
        EditorUi.addField(conversion, text("audio.channels"), channelSelection);
        EditorUi.addField(conversion, text("audio.rate"), rateSelection);
        rateSelection.setConverter(new StringConverter<>() {
            @Override
            public String toString(Integer rate) {
                return rate == null ? "" : rate + " Hz";
            }

            @Override
            public Integer fromString(String string) {
                return null;
            }
        });
        channelSelection.valueProperty().addListener((obs, old, count) -> {
            if (!updating && count != null) {
                convert(count == 1 ? AudioEdits::toMono : AudioEdits::toStereo);
            }
        });
        rateSelection.valueProperty().addListener((obs, old, rate) -> {
            if (!updating && rate != null) {
                convert(audio -> AudioEdits.resample(audio, rate));
            }
        });
        VBox conversionSection = EditorUi.section(text("audio.conversion"), conversion,
                EditorUi.hint(text("audio.conversion.hint")));
        sidePanel.getChildren().add(conversionSection);

        Button replace = EditorUi.actionButton("editor/import", text("common.replace"), this::replace);
        VBox files = EditorUi.section(text("common.file"), replace,
                EditorUi.actionButton("editor/export", text("audio.export"), this::export));
        files.getStyleClass().add("last");
        sidePanel.getChildren().add(files);
        for (var section : List.of(selectionSection, editSection, conversionSection)) {
            section.disableProperty().bind(busyProperty());
        }
        replace.disableProperty().bind(busyProperty());

        addEventHandler(KeyEvent.KEY_PRESSED, event -> {
            if (event.getCode() == KeyCode.SPACE && !(event.getTarget() instanceof TextField)) {
                togglePlayback();
                event.consume();
            }
        });
        setFocusTraversable(true);
        waveform.setOnMouseClicked(event -> requestFocus());
        finishLayout();
    }

    private StringConverter<Integer> converter() {
        return new StringConverter<>() {
            @Override
            public String toString(Integer count) {
                return count == null ? "" : channelName(count);
            }

            @Override
            public Integer fromString(String string) {
                return null;
            }
        };
    }

    private String channelName(int count) {
        return switch (count) {
            case 1 -> text("audio.mono");
            case 2 -> text("audio.stereo");
            default -> String.valueOf(count);
        };
    }

    // ----------
    // Content --
    // ----------

    @Override
    protected State read(byte[] data, String fileName) throws IOException {
        AudioFile file = AudioFile.read(data);
        return new State(file, WaveformView.Peaks.of(file.audio()), data);
    }

    private static State edited(AudioData audio) {
        int bitRate = audio.sampleRate() * audio.channelCount() * 16;
        return new State(new AudioFile(AudioFile.Type.WAV, "PCM 16 bit", bitRate, audio, true),
                WaveformView.Peaks.of(audio), null);
    }

    @Override
    protected void show(State state) {
        this.state = state;
        AudioData audio = state.audio();
        waveform.setAudio(audio, state.peaks());
        if (player == null) {
            player = new PcmPlayer(audio, 0);
            player.setVolume(volume.getValue());
            player.setOnFinished(() -> Platform.runLater(this::updatePlayback));
        } else {
            player.setAudio(audio);
        }
        updating = true;
        codecValue.setText(state.file().codec());
        rateValue.setText("%d Hz".formatted(audio.sampleRate()));
        channelsValue.setText(channelName(audio.channelCount()));
        lengthValue.setText(EditorUi.formatTime(audio.duration()));
        float peak = audio.peak();
        peakValue.setText(peak == 0 ? "−∞ dB" : "%.1f dB".formatted(20 * Math.log10(peak) + 0.0));
        sizeValue.setText("%s (%d kbit/s)".formatted(EditorUi.formatSize(state.fileSize()),
                state.file().bitRate() / 1000));
        String hint = "";
        if (getCurrentFile() != null && getCurrentFile().getName().toLowerCase(Locale.ROOT).endsWith(".mp3")) {
            hint = text("audio.mp3_hint");
        } else if (!state.file().readyForGame()) {
            hint = text("audio.format_hint", state.file().codec());
        }
        formatHint.setText(hint);
        EditorUi.setShown(formatHint, !hint.isEmpty());

        TreeSet<Integer> rates = new TreeSet<>(SAMPLE_RATES);
        rates.add(audio.sampleRate());
        rateSelection.getItems().setAll(rates);
        rateSelection.setValue(audio.sampleRate());
        TreeSet<Integer> counts = new TreeSet<>(List.of(1, 2));
        counts.add(audio.channelCount());
        channelSelection.getItems().setAll(counts);
        channelSelection.setValue(audio.channelCount());
        updating = false;
        durationLabel.setText("/ " + EditorUi.formatTime(audio.duration()));
        updateSelection();
        updatePlayback();
    }

    @Override
    protected byte[] write() {
        return state.original() != null && state.file().type() == AudioFile.Type.WAV
                ? state.original() : WavCodec.write(state.audio());
    }

    /**
     * An edited MP3 is saved as WAV next to it, without overwriting another file.
     */
    @Override
    protected File saveTarget(File file) {
        if (!file.getName().toLowerCase(Locale.ROOT).endsWith(".mp3")) {
            return file;
        }
        if (wavTarget == null) {
            wavTarget = new File(file.getParentFile(), baseName() + ".wav");
            for (int i = 2; wavTarget.exists(); i++) {
                wavTarget = new File(file.getParentFile(), "%s_%d.wav".formatted(baseName(), i));
            }
        }
        return wavTarget;
    }

    // -----------
    // Playback --
    // -----------

    private void togglePlayback() {
        if (player == null) {
            return;
        }
        if (player.isPlaying()) {
            player.pause();
        } else if (waveform.hasSelection()) {
            double rate = state.audio().sampleRate();
            player.play(waveform.getSelectionStart() / rate, waveform.getSelectionEnd() / rate);
        } else {
            player.play();
        }
        updatePlayback();
    }

    private void seek(double seconds) {
        if (player != null) {
            player.seek(seconds);
            updatePosition();
        }
    }

    private void updatePlayback() {
        boolean playing = player != null && player.isPlaying();
        playButton.setGraphic(EditorUi.icon(playing ? "editor/pause" : "editor/play", 18));
        playButton.getTooltip().setText(text(playing ? "common.pause" : "common.play"));
        if (playing) {
            timer.start();
        } else {
            timer.stop();
        }
        updatePosition();
    }

    private void updatePosition() {
        if (player != null) {
            double position = player.position();
            positionLabel.setText(EditorUi.formatTime(position));
            waveform.setPosition(position, player.isPlaying());
        }
    }

    private void updateSelection() {
        boolean selected = waveform.hasSelection();
        EditorUi.setShown(selectionSection, selected);
        scopeHint.setText(text(selected ? "audio.scope.selection" : "audio.scope.all"));
        if (state == null || !selected) {
            selectionLabel.setText("");
            return;
        }
        double rate = state.audio().sampleRate();
        double from = waveform.getSelectionStart() / rate;
        double to = waveform.getSelectionEnd() / rate;
        selectionLabel.setText("%s – %s (%s)".formatted(EditorUi.formatTime(from), EditorUi.formatTime(to),
                EditorUi.formatTime(to - from)));
    }

    // --------
    // Edits --
    // --------

    /** An edit of a range of frames. */
    private interface RangeEdit {
        AudioData apply(AudioData audio, int from, int to);
    }

    private void edit(RangeEdit edit) {
        int from = waveform.hasSelection() ? waveform.getSelectionStart() : 0;
        int to = waveform.hasSelection() ? waveform.getSelectionEnd() : state.audio().frameCount();
        convert(audio -> edit.apply(audio, from, to));
    }

    private void deleteSelection() {
        if (waveform.getSelectionEnd() - waveform.getSelectionStart() < state.audio().frameCount()) {
            edit(AudioEdits::delete);
        }
    }

    private void applyGain() {
        try {
            double decibels = Double.parseDouble(gainField.getText().trim().replace(',', '.').replace('−', '-'));
            if (decibels != 0) {
                edit((audio, from, to) ->
                        AudioEdits.gain(audio, from, to, (float) AudioEdits.decibelsToFactor(decibels)));
            }
        } catch (NumberFormatException e) {
            setStatus(text("common.invalid_number", gainField.getText()));
        }
    }

    private void convert(UnaryOperator<AudioData> edit) {
        State before = state;
        runInBackground(() -> {
            AudioData result = edit.apply(before.audio());
            return result == before.audio() ? before : edited(result);
        }, after -> {
            if (after == before) return;
            show(after);
            pushEdit(new Edit() {
                @Override
                public void undo() {
                    show(before);
                }

                @Override
                public void redo() {
                    show(after);
                }

                @Override
                public long memory() {
                    return before.audio().memory();
                }
            });
        });
    }

    private void replace() {
        File file = chooseOpenFile(text("common.replace"), filter(text("audio.files"), "wav", "mp3"));
        if (file != null) {
            replace(file);
        }
    }

    /**
     * Replaces the sound by that of another file.
     */
    public void replace(File file) {
        convert(audio -> {
            try {
                return AudioFile.read(Files.readAllBytes(file.toPath())).audio();
            } catch (IOException e) {
                throw new UncheckedIOException(e.getMessage(), e);
            }
        });
    }

    private void export() {
        File target = chooseSaveFile(text("audio.export"), baseName(), "wav", filter("WAV", "wav"));
        if (target != null) {
            AudioData audio = state.audio();
            runInBackground(() -> {
                Files.write(target.toPath(), WavCodec.write(audio));
                return target;
            }, file -> setStatus(text("common.exported", file.getName())));
        }
    }

    @Override
    protected void release() {
        timer.stop();
        if (player != null) {
            player.close();
        }
    }
}
