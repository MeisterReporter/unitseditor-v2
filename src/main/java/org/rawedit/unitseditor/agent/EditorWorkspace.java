package org.rawedit.unitseditor.agent;

import javafx.application.Platform;
import org.fxmisc.richtext.CodeArea;
import org.fxmisc.richtext.model.TwoDimensional;
import org.rawedit.unitseditor.Instance;
import org.rawedit.unitseditor.components.editor.EditorArea;
import org.rawedit.unitseditor.components.editor.EditorTab;
import org.rawedit.unitseditor.editor.Editor;
import org.rawedit.unitseditor.editor.EditorDestination;
import org.rawedit.unitseditor.petroglyph.files.dat.DATLanguageCollection;
import org.rawedit.unitseditor.util.file.TextFile;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Works on the tabs of the main window. Can be used from any thread.
 */
public final class EditorWorkspace implements Workspace {

    private final EditorArea area;

    public EditorWorkspace(EditorArea area) {
        this.area = area;
    }

    static <T> T onFx(Callable<T> action) throws IOException {
        try {
            if (Platform.isFxApplicationThread()) return action.call();
            CompletableFuture<T> result = new CompletableFuture<>();
            Platform.runLater(() -> {
                try {
                    result.complete(action.call());
                } catch (Throwable e) {
                    result.completeExceptionally(e);
                }
            });
            return result.get(60, TimeUnit.SECONDS);
        } catch (ExecutionException e) {
            if (e.getCause() instanceof IOException io) throw io;
            if (e.getCause() instanceof ToolException tool) throw new IOException(tool.getMessage());
            throw new IOException(String.valueOf(e.getCause().getMessage()), e.getCause());
        } catch (TimeoutException e) {
            throw new IOException("The editor is busy, probably with a dialog that waits for the user.", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Interrupted", e);
        } catch (IOException e) {
            throw e;
        } catch (Exception e) {
            throw new IOException(e.getMessage(), e);
        }
    }

    private Editor editor(File file) {
        EditorTab tab = area.getOpenTabs().get(file);
        return tab == null ? null : tab.getEditor();
    }

    @Override
    public String read(File file) throws IOException {
        String open = onFx(() -> {
            Editor editor = editor(file);
            CodeArea code = editor == null ? null : editor.codeArea();
            return code == null ? null : code.getText();
        });
        return open != null ? open : TextFile.read(file).text();
    }

    @Override
    public void replace(File file, String expected, int start, int end, String text) throws IOException {
        onFx(() -> {
            if (editor(file) == null) Instance.openEditor(file, 0, 0);
            Editor editor = editor(file);
            if (editor == null || !editor.showText() || editor.codeArea() == null) {
                throw new IOException(("The user has unsaved changes in the form of %s, or it has no text view. "
                        + "Ask the user to save first.").formatted(file.getName()));
            }
            CodeArea code = editor.codeArea();
            if (!code.getText().equals(expected)) {
                throw new IOException("The document was changed in the meantime. Read it again.");
            }
            // An edit of its own in the undo history
            code.getUndoManager().preventMerge();
            code.replaceText(start, end, text);
            code.getUndoManager().preventMerge();
            // Also works for a tab that was just opened and has no size yet
            var place = code.offsetToPosition(start, TwoDimensional.Bias.Forward);
            editor.gotoDestination(EditorDestination.of(new Integer[]{place.getMajor() + 1, place.getMinor()}));
            return null;
        });
    }

    @Override
    public void save(File file) throws IOException {
        onFx(() -> {
            Editor editor = editor(file);
            if (editor != null) {
                editor.save();
                if (editor.hasUnsavedChanges()) throw new IOException("The editor could not save " + file.getName());
                area.getOpenTabs().get(file).updateUnsaved(false);
                return null;
            }
            DATLanguageCollection texts = Instance.getLanguageCollection();
            if (file.getName().toLowerCase().endsWith(".dat") && texts != null) texts.saveToFile(null);
            return null;
        });
    }

    @Override
    public void open(File file, int line) throws IOException {
        onFx(() -> {
            Instance.openEditor(file, Math.max(0, line), 0);
            return null;
        });
    }

    @Override
    public void textChanged(String language, String key) {
        Platform.runLater(() -> area.getOpenTabs().values().forEach(t -> t.getEditor().textChanged(language, key)));
    }

    private Editor currentEditor() {
        return area.getSelectionModel().getSelectedItem() instanceof EditorTab tab ? tab.getEditor() : null;
    }

    private <T> T ask(Callable<T> question, T fallback) {
        try {
            return onFx(question);
        } catch (IOException e) {
            return fallback;
        }
    }

    @Override
    public File current() {
        return ask(() -> currentEditor() == null ? null : currentEditor().getCurrentFile(), null);
    }

    @Override
    public String selection() {
        return ask(() -> {
            CodeArea code = currentEditor() == null ? null : currentEditor().codeArea();
            return code == null ? "" : code.getSelectedText();
        }, "");
    }

    @Override
    public int line() {
        return ask(() -> {
            CodeArea code = currentEditor() == null ? null : currentEditor().codeArea();
            return code == null ? -1 : code.getCurrentParagraph() + 1;
        }, -1);
    }

    @Override
    public List<File> openFiles() {
        return ask(() -> new ArrayList<>(area.getOpenTabs().keySet()), List.of());
    }

    @Override
    public boolean unsaved(File file) {
        return ask(() -> editor(file) != null && editor(file).hasUnsavedChanges(), false);
    }
}
