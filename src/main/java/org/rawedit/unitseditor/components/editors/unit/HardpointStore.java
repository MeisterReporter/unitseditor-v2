package org.rawedit.unitseditor.components.editors.unit;

import org.fxmisc.richtext.CodeArea;
import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.Instance;
import org.rawedit.unitseditor.agent.XmlOutline;
import org.rawedit.unitseditor.agent.XmlOutline.Element;
import org.rawedit.unitseditor.components.editor.EditorArea;
import org.rawedit.unitseditor.components.editor.EditorTab;
import org.rawedit.unitseditor.components.editor.GameFiles;
import org.rawedit.unitseditor.components.editors.form.ObjectForm;
import org.rawedit.unitseditor.editor.Editor;
import org.rawedit.unitseditor.unit.XmlEdits;
import org.rawedit.unitseditor.unit.XmlEdits.Edit;
import org.rawedit.unitseditor.util.file.TextFile;
import org.rawedit.unitseditor.vfs.ResourceLocation;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The hardpoints of the units in an editor. They come from other files, so they are collected in a text of their own,
 * which a form can edit like any other. Saving puts each changed one back into its file.
 */
public final class HardpointStore {

    private static final Logger log = Logger.getClientInstance();
    private static final String START = "<HardPoints>\n", END = "</HardPoints>\n";

    /**
     * Where a hardpoint comes from.
     *
     * @param file null if it is new
     * @param name its name there
     * @param text what it was there
     */
    public record Origin(File file, String name, String text) {
    }

    private final CodeArea area = new CodeArea();
    /** By the index of the hardpoint in the text. Hardpoints are only added at the end. */
    private final List<Origin> origins = new ArrayList<>();

    public HardpointStore() {
        area.replaceText(START + END);
        area.getUndoManager().forgetHistory();
    }

    public CodeArea area() {
        return area;
    }

    public List<Element> hardpoints() {
        return XmlOutline.of(area.getText()).objects();
    }

    /** Whether there are hardpoints without a file. */
    public boolean hasNew() {
        return origins.stream().anyMatch(o -> o.file == null);
    }

    public Origin origin(int index) {
        return origins.get(index);
    }

    /** The index of a hardpoint, or -1. */
    public static int indexOf(List<Element> hardpoints, String name) {
        for (int i = 0; i < hardpoints.size(); i++) if (hardpoints.get(i).name().equalsIgnoreCase(name)) return i;
        return -1;
    }

    // ----------
    // Reading --
    // ----------

    /**
     * Finds hardpoints in the files of the project. Runs in the background.
     *
     * @param open the texts of files that have unsaved changes in another editor
     */
    public static List<Origin> find(Collection<String> names, Map<File, String> open) {
        Map<File, XmlOutline> outlines = new HashMap<>();
        Map<File, String> texts = new HashMap<>(open);
        List<Origin> result = new ArrayList<>();
        for (String name : names) {
            for (File file : Instance.lookupHardpointIdentifier(name)) {
                try {
                    if (!texts.containsKey(file)) texts.put(file, TextFile.read(file).text());
                } catch (IOException e) {
                    log.error(e);
                    continue;
                }
                String text = texts.get(file);
                Element object = outlines.computeIfAbsent(file, f -> XmlOutline.of(text)).object(name);
                if (object == null) continue;
                result.add(new Origin(file, object.name(), text.substring(object.start(), object.end())));
                break;
            }
        }
        return result;
    }

    /**
     * Adds hardpoints that were found and shows a new state of those that were not edited here.
     *
     * @return whether the text has changed
     */
    public boolean add(List<Origin> found) {
        String text = area.getText();
        List<Element> known = XmlOutline.of(text).objects();
        List<Edit> edits = new ArrayList<>();
        StringBuilder added = new StringBuilder();
        for (Origin origin : found) {
            int index = indexOf(known, origin.name);
            if (index < 0) {
                if (origins.stream().anyMatch(o -> origin.name.equalsIgnoreCase(o.name))) continue;
                origins.add(origin);
                added.append('\t').append(origin.text).append("\n\n");
                continue;
            }
            Element element = known.get(index);
            Origin old = origins.get(index);
            String current = text.substring(element.start(), element.end());
            if (!current.equals(old.text) || current.equals(origin.text)) continue;
            origins.set(index, origin);
            edits.add(new Edit(element.start(), element.end(), origin.text));
        }
        if (!added.isEmpty()) {
            int end = text.lastIndexOf(END);
            edits.add(new Edit(end, end, added.toString()));
        }
        if (edits.isEmpty()) return false;
        ObjectForm.write(area, edits, false);
        // Undo is for what the user has changed
        area.getUndoManager().forgetHistory();
        return true;
    }

    /** Adds a new hardpoint. It is written to a file on saving. */
    public void create(String name, List<XmlEdits.Tag> tags) {
        String object = XmlEdits.object("HardPoint", name, tags, "\t");
        int end = area.getText().lastIndexOf(END);
        origins.add(new Origin(null, name, ""));
        area.insertText(end, "\t" + object.strip() + "\n\n");
        area.getUndoManager().forgetHistory();
    }

    // ---------
    // Saving --
    // ---------

    /**
     * The places of the hardpoints that have to be saved.
     *
     * @param used names of the hardpoints that the units use; new ones without a unit are left out
     */
    public List<Integer> changed(Collection<String> used) {
        String text = area.getText();
        List<Element> all = XmlOutline.of(text).objects();
        List<Integer> result = new ArrayList<>();
        for (int i = 0; i < all.size(); i++) {
            Element element = all.get(i);
            Origin origin = origins.get(i);
            boolean wanted = origin.file != null
                    ? !origin.text.equals(text.substring(element.start(), element.end()))
                    : used.stream().anyMatch(element.name()::equalsIgnoreCase);
            if (wanted) result.add(i);
        }
        return result;
    }

    /**
     * Writes hardpoints into their files, files of the game into a copy in the mod.
     *
     * @param home   the file for new ones
     * @param area   the open editors; a file that is open is changed there
     * @param editor the editor these hardpoints belong to
     */
    public void save(List<Integer> indices, File home, EditorArea area, Editor editor) throws IOException {
        String text = this.area.getText();
        List<Element> all = XmlOutline.of(text).objects();
        Map<File, List<Integer>> byFile = new LinkedHashMap<>();
        for (int index : indices) {
            File file = origins.get(index).file;
            byFile.computeIfAbsent(file == null ? home : file, f -> new ArrayList<>()).add(index);
        }
        List<File> written = new ArrayList<>();
        for (Map.Entry<File, List<Integer>> entry : byFile.entrySet()) {
            ResourceLocation location = GameFiles.locationOf(entry.getKey());
            File file = location == null ? entry.getKey() : GameFiles.copyToMod(location);
            // The user was told
            if (file == null) continue;
            Map<Integer, String> texts = new LinkedHashMap<>();
            for (int index : entry.getValue()) {
                texts.put(index, text.substring(all.get(index).start(), all.get(index).end()));
            }
            EditorTab tab = area == null ? null : area.getOpenTabs().get(file);
            Editor open = tab == null ? null : tab.getEditor();
            if (open != null && open.codeArea() != null) {
                boolean clean = !open.hasUnsavedChanges();
                String old = open.codeArea().getText();
                ObjectForm.write(open.codeArea(), List.of(new Edit(0, old.length(), put(old, texts))), false);
                if (clean && open != editor) open.save();
            } else {
                TextFile content = TextFile.read(file);
                content.with(put(content.text(), texts)).write(file);
            }
            texts.forEach((index, saved) -> origins.set(index, new Origin(file, all.get(index).name(), saved)));
            written.add(file);
        }
        if (!written.isEmpty()) Instance.updateIndexingData(written);
    }

    private String put(String text, Map<Integer, String> hardpoints) throws IOException {
        for (Map.Entry<Integer, String> entry : hardpoints.entrySet()) {
            text = put(text, origins.get(entry.getKey()), entry.getValue());
        }
        return text;
    }

    /** Replaces a hardpoint in the text of its file, or adds it if it is not there. */
    static String put(String text, Origin origin, String hardpoint) throws IOException {
        Element old = XmlOutline.of(text).object(origin.name);
        Edit edit = old != null ? new Edit(old.start(), old.end(), hardpoint)
                : XmlEdits.addObject(text, hardpoint);
        if (edit == null) throw new IOException("No root element for " + origin.name);
        return XmlEdits.apply(text, List.of(edit));
    }
}
