package org.rawedit.unitseditor.components.editors;

import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;
import org.fxmisc.richtext.CodeArea;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.rawedit.unitseditor.components.editors.common.AssetEditor;
import org.rawedit.unitseditor.editor.Editor;
import org.rawedit.unitseditor.editor.EditorDestination;
import org.rawedit.unitseditor.petroglyph.GameData;
import org.rawedit.unitseditor.petroglyph.files.audio.AudioFile;
import org.rawedit.unitseditor.petroglyph.files.dat.file.DATFile;
import org.rawedit.unitseditor.petroglyph.files.mtd.file.MTDFile;
import org.rawedit.unitseditor.petroglyph.files.tec.TecFile;
import org.rawedit.unitseditor.petroglyph.files.texture.TextureFile;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Edits, saves and undoes with the real editors. Runs only if the variable {@code UE_UI_TESTS} is set, because windows
 * are opened; use a private display.
 */
class EditorUiTest {

    private static Stage stage;
    private Editor editor;

    @BeforeAll
    static void startToolkit() throws Exception {
        assumeTrue(System.getenv("UE_UI_TESTS") != null, "UE_UI_TESTS is not set");
        Locale.setDefault(Locale.US);
        CompletableFuture<Void> started = new CompletableFuture<>();
        Platform.startup(() -> started.complete(null));
        started.get(20, TimeUnit.SECONDS);
        Platform.setImplicitExit(false);
        onFx(() -> {
            stage = new Stage();
            stage.setScene(new Scene(new StackPane(), 1200, 700));
            stage.show();
            return null;
        });
    }

    @AfterEach
    void close() throws Exception {
        if (editor != null) {
            onFx(() -> {
                editor.dispose();
                return null;
            });
        }
    }

    private static <T> T onFx(Callable<T> work) throws Exception {
        CompletableFuture<T> result = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                result.complete(work.call());
            } catch (Throwable e) {
                result.completeExceptionally(e);
            }
        });
        return result.get(30, TimeUnit.SECONDS);
    }

    private static void run(Runnable work) throws Exception {
        onFx(() -> {
            work.run();
            return null;
        });
    }

    private static void waitFor(BooleanSupplier condition) throws Exception {
        for (int i = 0; i < 400; i++) {
            if (onFx(condition::getAsBoolean)) {
                return;
            }
            Thread.sleep(50);
        }
        throw new AssertionError("Timeout");
    }

    private static File copy(String target, String... names) throws Exception {
        for (String name : names) {
            var found = GameData.find(entry -> entry.fileName().equalsIgnoreCase(name));
            if (!found.isEmpty()) {
                Path file = GameData.workFolder("editors").resolve(target);
                Files.write(file, found.getFirst().read());
                return file.toFile();
            }
        }
        assumeTrue(false, "No data: " + String.join(", ", names));
        return null;
    }

    private <E extends Editor> E open(Callable<E> constructor, File file) throws Exception {
        E created = onFx(() -> {
            E each = constructor.call();
            stage.getScene().setRoot(new StackPane(each.getNode()));
            each.loadFile(file);
            return each;
        });
        editor = created;
        waitFor(() -> created instanceof AssetEditor<?> asset ? asset.isLoaded()
                : ((CodeArea) created.getNode().lookup(".code-area")).isEditable());
        Thread.sleep(300);
        assertFalse(onFx(created::hasUnsavedChanges));
        return created;
    }

    private void press(String name) throws Exception {
        run(() -> {
            for (Node node : editor.getNode().lookupAll(".button")) {
                if (node instanceof ButtonBase button && (name.equals(button.getText())
                        || button.getTooltip() != null && button.getTooltip().getText().startsWith(name))) {
                    assertFalse(button.isDisabled(), name + " is disabled");
                    button.fire();
                    return;
                }
            }
            throw new AssertionError("No button " + name);
        });
        Thread.sleep(100);
        if (editor instanceof AssetEditor<?> asset) {
            waitFor(() -> !asset.busyProperty().get());
        }
    }

    /** Undoes and redoes everything and compares the saved files. */
    private void checkUndo(File file, byte[] original, int edits) throws Exception {
        AssetEditor<?> asset = (AssetEditor<?>) editor;
        assertTrue(onFx(asset::hasUnsavedChanges));
        run(asset::save);
        assertFalse(onFx(asset::hasUnsavedChanges));
        byte[] edited = Files.readAllBytes(file.toPath());
        for (int i = 0; i < edits; i++) {
            run(asset::undo);
            assertTrue(onFx(asset::hasUnsavedChanges));
        }
        assertFalse(onFx(asset::canUndo));
        run(asset::save);
        assertArrayEquals(original, Files.readAllBytes(file.toPath()), "undone");
        for (int i = 0; i < edits; i++) {
            run(asset::redo);
        }
        run(asset::save);
        assertArrayEquals(edited, Files.readAllBytes(file.toPath()), "redone");
    }

    @Test
    void texture() throws Exception {
        File file = copy("texture.dds", "Assassin_corvette.dds", "W_Planet_Alderaan.dds");
        byte[] original = Files.readAllBytes(file.toPath());
        open(TextureEditor::new, file);
        press("Rotate right");
        press("Flip horizontally");
        checkUndo(file, original, 2);
        TextureFile before = TextureFile.read(original);
        TextureFile after = TextureFile.read(Files.readAllBytes(file.toPath()));
        assertEquals(before.width(), after.height());
        assertEquals(before.formatName(), after.formatName());
    }

    @Test
    void audio() throws Exception {
        var sounds = GameData.find(entry -> entry.fileName().toLowerCase().endsWith("_eng.wav"));
        assumeTrue(!sounds.isEmpty());
        File file = GameData.workFolder("editors").resolve("sound.wav").toFile();
        byte[] original = sounds.getFirst().read();
        Files.write(file.toPath(), original);
        open(AudioEditor::new, file);
        press("Fade in");
        press("Normalise to −1 dB");
        checkUndo(file, original, 2);
        assertEquals(0.891, AudioFile.read(Files.readAllBytes(file.toPath())).audio().peak(), 0.002);
    }

    @Test
    void editedMp3IsSavedAsWave() throws Exception {
        var sounds = GameData.find(entry -> entry.fileName().toLowerCase().endsWith("_eng.mp3"));
        assumeTrue(!sounds.isEmpty());
        Path folder = GameData.workFolder("editors");
        File file = folder.resolve("speech.mp3").toFile();
        Files.deleteIfExists(folder.resolve("speech.wav"));
        byte[] original = sounds.getFirst().read();
        Files.write(file.toPath(), original);
        open(AudioEditor::new, file);
        press("Fade out");
        run(editor::save);
        assertFalse(onFx(editor::hasUnsavedChanges));
        assertArrayEquals(original, Files.readAllBytes(file.toPath()));
        assertEquals(AudioFile.Type.WAV, AudioFile.read(Files.readAllBytes(folder.resolve("speech.wav"))).type());
    }

    @Test
    void cameraPath() throws Exception {
        File file = copy("camera.tec", "CAM_SDESTROYER_GLORY01.TEC");
        byte[] original = Files.readAllBytes(file.toPath());
        open(CameraPathEditor::new, file);
        press("Duplicate key");
        press("Move later");
        press("Delete key");
        checkUndo(file, original, 3);
        assertEquals(TecFile.read(original).keys(TecFile.Track.CAMERA).size(),
                TecFile.read(Files.readAllBytes(file.toPath())).keys(TecFile.Track.CAMERA).size());
    }

    @Test
    void localisation() throws Exception {
        File file = copy("mastertextfile_german.dat", "mastertextfile_german.dat", "mastertextfile_english.dat");
        byte[] original = Files.readAllBytes(file.toPath());
        DATEditor dat = open(DATEditor::new, file);
        DATFile content = DATFile.read(original);
        String key = content.getKey(1000);
        run(() -> dat.gotoDestination(EditorDestination.of(key)));
        TextArea area = (TextArea) onFx(() -> dat.lookup(".text-area"));
        // Typing is one edit
        run(() -> area.setText("Ä"));
        run(() -> area.setText("Ärger …"));
        press("Add entry");
        TextField keyField = (TextField) onFx(() -> dat.getScene().getFocusOwner());
        run(() -> {
            keyField.setText("TEXT_BRAND_NEW");
            area.requestFocus();
        });
        run(() -> area.setText("New"));
        checkUndo(file, original, 4);
        DATFile saved = DATFile.read(Files.readAllBytes(file.toPath()));
        assertEquals("Ärger …", saved.getValue(key));
        assertEquals("New", saved.getValue("TEXT_BRAND_NEW"));
        assertTrue(saved.isSorted());
        assertEquals(content.getTextItemCount() + 1, saved.getTextItemCount());
        // Searching keeps working while the table is sorted and filtered
        TableView<?> table = (TableView<?>) onFx(() -> dat.lookup(".table-view"));
        TextField search = (TextField) onFx(() -> dat.lookup(".search-field"));
        run(() -> search.setText("text_brand_new"));
        Thread.sleep(400);
        assertEquals(1, onFx(() -> table.getItems().size()));
        run(() -> table.getSelectionModel().select(0));
        press("Delete entries");
        run(editor::save);
        assertEquals(content.getTextItemCount(), DATFile.read(Files.readAllBytes(file.toPath())).getTextItemCount());
    }

    @Test
    void atlas() throws Exception {
        copy("Mt_test.tga", "Mt_commandbar.tga");
        File file = copy("mt_test.mtd", "Mt_commandbar.mtd");
        byte[] original = Files.readAllBytes(file.toPath());
        MTDEditor atlas = open(MTDEditor::new, file);
        File image = GameData.workFolder("editors").resolve("i_new.png").toFile();
        javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(40, 30,
                java.awt.image.BufferedImage.TYPE_INT_ARGB), "png", image);
        run(() -> atlas.importImages(List.of(image)));
        waitFor(() -> atlas.hasUnsavedChanges());
        waitFor(() -> !atlas.busyProperty().get());
        press("Delete");
        long started = System.nanoTime();
        run(atlas::save);
        System.out.printf("Atlas saved in %d ms%n", (System.nanoTime() - started) / 1_000_000);
        assertEquals(MTDFile.read(original).getRecords().size(),
                MTDFile.read(Files.readAllBytes(file.toPath())).getRecords().size());
        run(atlas::undo);
        run(atlas::save);
        assertNotNull(MTDFile.read(Files.readAllBytes(file.toPath())).getRecord("i_new"));
        run(atlas::undo);
        run(atlas::save);
        assertArrayEquals(original, Files.readAllBytes(file.toPath()));
        // The texture keeps the spelling it has on disk
        assertFalse(Files.exists(file.toPath().resolveSibling("mt_test.tga")));
    }

    @Test
    void text() throws Exception {
        File file = GameData.workFolder("editors").resolve("windows.txt").toFile();
        byte[] original = "Gr\u00FC\u00DFe\r\nzwei\r\n\tdrei\r\n".getBytes("windows-1252");
        Files.write(file.toPath(), original);
        TextEditor text = open(TextEditor::new, file);
        CodeArea area = (CodeArea) onFx(() -> text.lookup(".code-area"));
        assertFalse(onFx(area::isUndoAvailable));
        run(() -> area.appendText("ä"));
        assertTrue(onFx(text::hasUnsavedChanges));
        run(text::save);
        assertArrayEquals("Gr\u00FC\u00DFe\r\nzwei\r\n\tdrei\r\nä".getBytes("windows-1252"),
                Files.readAllBytes(file.toPath()));
        run(area::undo);
        assertTrue(onFx(text::hasUnsavedChanges));
        run(text::save);
        assertArrayEquals(original, Files.readAllBytes(file.toPath()));
        // Replacing all matches is a single step
        run(() -> {
            text.getFindBar().open(true);
            var fields = text.getFindBar().getChildren().stream().filter(TextField.class::isInstance).toList();
            ((TextField) fields.get(0)).setText("e");
            ((TextField) fields.get(1)).setText("EE");
        });
        press("Replace all");
        assertEquals("GrüßEE\nzwEEi\n\tdrEEi\n", onFx(area::getText));
        run(area::undo);
        assertFalse(onFx(text::hasUnsavedChanges));
        // A character the encoding does not know
        run(() -> area.insertText(0, "ж"));
        run(text::save);
        assertEquals("жGrüße\r\nzwei\r\n\tdrei\r\n",
                new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8));
    }

    @Test
    void movieAndHex() throws Exception {
        var movies = GameData.find("bik");
        assumeTrue(!movies.isEmpty());
        File file = GameData.workFolder("editors").resolve("movie.bik").toFile();
        Files.write(file.toPath(), movies.getFirst().read());
        MoviePlayer movie = open(MoviePlayer::new, file);
        press("Play");
        Thread.sleep(1000);
        press("Pause");
        press("Next frame");
        File picture = GameData.workFolder("editors").resolve("frame.png").toFile();
        Files.deleteIfExists(picture.toPath());
        run(() -> movie.exportFrame(picture));
        waitFor(picture::exists);
        run(movie::dispose);
        open(HexViewer::new, file);
    }
}
