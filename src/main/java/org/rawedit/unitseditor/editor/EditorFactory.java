package org.rawedit.unitseditor.editor;

import org.apache.commons.io.FilenameUtils;
import org.apache.tika.Tika;
import org.rawedit.unitseditor.Instance;
import org.rawedit.unitseditor.components.editors.AlamoObjectViewer;
import org.rawedit.unitseditor.components.editors.AlamoParticleEditor;
import org.rawedit.unitseditor.components.editors.DATEditor;
import org.rawedit.unitseditor.components.editors.LuaEditor;
import org.rawedit.unitseditor.components.editors.MTDEditor;
import org.rawedit.unitseditor.components.editors.TextEditor;
import org.rawedit.unitseditor.components.editors.UnitEditor;
import org.rawedit.unitseditor.components.editors.XMLEditor;
import org.rawedit.unitseditor.error.problems.WrongAlamoFormatProblem;
import org.rawedit.unitseditor.petroglyph.files.alamo.parse.AlamoParser;
import org.rawedit.unitseditor.unit.UnitParser;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.List;

public final class EditorFactory {

    public static final Tika tika = Instance.tika;

    private final File file;

    public EditorFactory(File file) {
        this.file = file;
    }

    public Editor build() {
        boolean isBinary = isBinary(file);
        String ext = FilenameUtils.getExtension(file.getAbsolutePath());
        Editor editor;
        if (isBinary) {
            editor = switch (ext.toLowerCase()) {
                case "alo" -> {
                    try {
                        String header = AlamoParser.getHeader(file);
                        if (List.of(AlamoParser.SKELETON, AlamoParser.MESH, AlamoParser.LIGHTS,
                                AlamoParser.OBJECTS_AND_PROXIES).contains(header)) {
                            yield new AlamoObjectViewer();
                        } else {
                            yield new AlamoParticleEditor();
                        }
                    } catch (IOException e) {
                        yield null;
                    }
                }
                case "mtd" -> new MTDEditor();
                case "dat" -> new DATEditor();
                default -> null;
            };
        } else {
            editor = switch (ext.toLowerCase()) {
                case "xml" -> {
                    boolean isUnitFile = UnitParser.isUnitFile(file);
                    yield isUnitFile ? new UnitEditor() : new XMLEditor();
                }
                case "lua" -> new LuaEditor();
                default -> new TextEditor();
            };
        }
        return editor;
    }

    private boolean isBinary(File file) {
        try {
            String type = Files.probeContentType(file.toPath());
            if (type == null) {
                String mimeType = tika.detect(file);
                return mimeType == null || !isTextMimeType(mimeType);
            } else {
                return !isTextMimeType(type);
            }
        } catch (IOException e) {
            return true;
        }
    }

    private boolean isTextMimeType(String mimeType) {
        return mimeType.startsWith("text") || mimeType.endsWith("xml")
                || mimeType.endsWith("plain");
    }
}
