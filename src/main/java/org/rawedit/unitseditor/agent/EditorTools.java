package org.rawedit.unitseditor.agent;

import org.fxmisc.richtext.CodeArea;
import org.rawedit.unitseditor.agent.AgentTool.Effect;
import org.rawedit.unitseditor.agent.AgentTool.Type;
import org.rawedit.unitseditor.components.HandbookView;
import org.rawedit.unitseditor.components.editor.EditorArea;
import org.rawedit.unitseditor.components.editor.EditorTab;
import org.rawedit.unitseditor.docs.Handbook;
import org.rawedit.unitseditor.editor.Editor;

import java.io.File;
import java.io.IOException;
import java.util.List;

/**
 * Tools for external agents that go beyond what the Copilot needs: working with the open tabs and reading the handbook.
 */
public final class EditorTools {

    private static final int MAX_CHILDREN = 200;

    private final EditorArea area;
    private final ProjectTools project;

    public EditorTools(EditorArea area, ProjectTools project) {
        this.area = area;
        this.project = project;
    }

    public List<AgentTool> all() {
        return List.of(
                new AgentTool("browse_handbook", Effect.READ, "Read a page of the handbook and see the pages below it: "
                        + "guides, all XML tags by kind of object and topic, allowed values, Lua and the files of the game.")
                        .optional("page", Type.STRING, "", "Id of a page as listed by this tool, or the name of a tag. "
                                + "Empty for the first page.")
                        .does(a -> page(a.line("page"))),

                new AgentTool("undo", Effect.EDIT, "Undo or redo the last change in the editor of an open file.")
                        .required("path", Type.STRING, "Path of the file")
                        .optional("redo", Type.BOOLEAN, false, "true to redo what was undone")
                        .does(a -> undo(a.line("path"), a.flag("redo"))),

                new AgentTool("save_all", Effect.COMMIT, "Save all files with unsaved changes to disk.")
                        .does(a -> EditorWorkspace.onFx(() -> {
                            List<String> names = area.getOpenTabs().values().stream()
                                    .filter(t -> t.getEditor() != null && t.getEditor().hasUnsavedChanges())
                                    .map(t -> t.getFile().getName()).toList();
                            area.saveAll();
                            if (area.hasUnsavedChanges()) throw new ToolException("Not all files could be saved.");
                            return names.isEmpty() ? "Nothing to save." : "Saved " + String.join(", ", names) + ".";
                        })),

                new AgentTool("close_file", Effect.COMMIT, "Close the tab of a file.")
                        .required("path", Type.STRING, "Path of the file")
                        .optional("discard", Type.BOOLEAN, false, "true to give up unsaved changes for good")
                        .does(a -> close(a.line("path"), a.flag("discard")))
        );
    }

    private static String page(String id) throws ToolException {
        Handbook handbook = HandbookView.handbook();
        Handbook.Page page = id.isEmpty() ? handbook.start() : handbook.find(id);
        if (page == null) {
            List<String> close = handbook.search(id, 8).stream().map(Handbook.Page::id).toList();
            throw new ToolException("There is no page '%s'.%s".formatted(id, close.isEmpty() ? ""
                    : " Similar: " + String.join(", ", close)));
        }
        StringBuilder b = new StringBuilder();
        b.append(String.join(" > ", page.path().stream().map(Handbook.Page::title).toList())).append("\n\n");
        b.append(page.markdown().strip()).append('\n');
        if (!page.children().isEmpty()) b.append("\nPages below, with their ids:\n");
        page.children().stream().limit(MAX_CHILDREN).forEach(child -> b.append("- ").append(child.id()).append(": ")
                .append(child.title()).append(child.summary().isBlank() ? "" : " - " + child.summary()).append('\n'));
        if (page.children().size() > MAX_CHILDREN) {
            b.append("... ").append(page.children().size() - MAX_CHILDREN).append(" more\n");
        }
        return b.toString().strip();
    }

    private String undo(String path, boolean redo) throws Exception {
        File file = project.any(path);
        return EditorWorkspace.onFx(() -> {
            EditorTab tab = area.getOpenTabs().get(file);
            if (tab == null || tab.getEditor() == null) throw new ToolException(file.getName() + " is not open.");
            Editor editor = tab.getEditor();
            CodeArea code = editor.codeArea();
            if (code != null && !(redo ? code.isRedoAvailable() : code.isUndoAvailable())) {
                throw new ToolException("There is nothing to %s.".formatted(redo ? "redo" : "undo"));
            }
            if (redo) editor.redo();
            else editor.undo();
            return (redo ? "Redone in " : "Undone in ") + file.getName() + ".";
        });
    }

    private String close(String path, boolean discard) throws Exception {
        File file = project.any(path);
        return EditorWorkspace.onFx(() -> {
            EditorTab tab = area.getOpenTabs().get(file);
            if (tab == null) throw new ToolException(file.getName() + " is not open.");
            if (!discard && tab.getEditor() != null && tab.getEditor().hasUnsavedChanges()) {
                throw new IOException(file.getName() + " has unsaved changes. Save it first, or set discard.");
            }
            area.close(tab);
            return "Closed " + file.getName() + ".";
        });
    }
}
